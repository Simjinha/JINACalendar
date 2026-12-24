package kr.nago.calendar

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kr.nago.calendar.data.*
import kr.nago.calendar.ui.MainActivity
import kr.nago.calendar.ui.WidgetConfigActivity
import kr.nago.calendar.widget.Widgets
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** 손가락처럼 창 전체를 거쳐 누르고 끈다. performClick으로는 드러나지 않는, 터치 도중에 화면이 바뀌는 문제를 잡는다 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = App::class, qualifiers = "ko-rKR-w400dp-h860dp-420dpi")
class TouchTest {
    @get:org.junit.Rule val settle = Settle()
    private val app get() = RuntimeEnvironment.getApplication()
    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(800))
    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun Activity.views() = all(window.decorView)
    private fun Activity.press(label: String) { if (views().none { it.contentDescription == label && it.hasOnClickListeners() }) throw AssertionError("'$label' 없음: " + views().filter { it.hasOnClickListeners() }.map { it.contentDescription })
        views().last { it.contentDescription == label && it.hasOnClickListeners() }.performClick(); idle() }
    private fun Activity.says(s: String) = views().any { it is TextView && it.text.contains(s) }
    private fun place(i: Int): Int {
        val m = shadowOf(AppWidgetManager.getInstance(app)); val k = Widgets.ALL[i]
        val id = m.createWidget(k.cls, k.layout); m.addBoundWidget(id, AppWidgetManager.getInstance(app).getInstalledProvidersForPackage("kr.nago.calendar", null).firstOrNull { it.provider.className == k.cls.name } ?: android.appwidget.AppWidgetProviderInfo().apply { provider = ComponentName(app, k.cls) })
        return id
    }

    /** 손가락처럼 창 전체를 거쳐 누른다. 화면이 터치 도중에 바뀔 때의 문제는 이렇게 해야 드러난다 */
    private fun Activity.touch(what: Int, x: Float, y: Float, down: Long) { val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), what, x, y, 0); window.decorView.dispatchTouchEvent(e); e.recycle() }
    private fun Activity.bar() = all(window.decorView).first { it.contentDescription == "유리 진하기" }.also { it.requestRectangleOnScreen(android.graphics.Rect(0, 0, it.width, it.height), true); idle() }
    /** 막대를 [stops] 자리로 차례로 끌고 놓는다(또는 도중에 끊긴다) */
    private fun Activity.slide(stops: List<Float>, cut: Boolean = false) {
        val v = bar(); val at = IntArray(2).also(v::getLocationInWindow); val pad = 9 * v.resources.displayMetrics.density; val t = android.os.SystemClock.uptimeMillis()
        fun x(f: Float) = at[0] + pad + (v.width - 2 * pad) * f
        val y = at[1] + v.height / 2f; assertTrue("막대가 화면에 보임", v.width > 0 && y > 0 && y < window.decorView.height)
        touch(android.view.MotionEvent.ACTION_DOWN, x(stops[0]), y, t)
        for (f in stops) { touch(android.view.MotionEvent.ACTION_MOVE, x(f), y, t); idle() }
        if (cut) touch(android.view.MotionEvent.ACTION_CANCEL, 0f, 0f, t) else touch(android.view.MotionEvent.ACTION_UP, x(stops.last()), y, t)
        idle(); window.decorView.let { d -> d.requestLayout(); idle(); d.draw(android.graphics.Canvas(Bitmap.createBitmap(d.width, d.height, Bitmap.Config.ARGB_8888))) }
    }

    /** 진하기 막대를 끌고 놓기를 되풀이해도 죽지 않고 놓은 값이 남는다(1.2에서 놓는 순간 죽던 문제) */
    @Test fun slideGlass() {
        for ((i, st) in listOf("", "app", "white", "kpi", "neu", "vision").withIndex()) {
            val id = place(i); Prefs.setWidget(id, st, "", 60, false)
            val c = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup().get(); idle()
            for (to in listOf(.3f, 1f, 0f, .55f)) {
                c.slide(listOf(.8f, .5f, .1f, .9f, to)); assertEquals("$st 놓은 값", Math.round(to * 20) * 5, Prefs.widgetAlpha(id))
                assertEquals("$st 화면이 겹치지 않음", 1, all(c.window.decorView).count { it.contentDescription == "유리 진하기" }); assertTrue(c.says("유리 진하기 ${Prefs.widgetAlpha(id)}%"))
            }
            c.slide(listOf(.8f, .7f), cut = true); assertEquals("$st 끊겨도 마지막 값", 70, Prefs.widgetAlpha(id))
            c.press("컬러 대시보드 위젯 테마"); c.slide(listOf(.4f, .25f)); assertEquals(25, Prefs.widgetAlpha(id)); assertEquals("kpi", Prefs.widgetStyle(id))
            c.finish(); idle()
        }
    }

    /** 아무 데나 마구 누르고 끌어도 죽지 않는다. 씨앗이 고정이라 실패하면 그대로 되풀이된다 */
    private fun mash(seed: Int, open: () -> Activity) {
        val r = java.util.Random(seed.toLong()); var a = open(); val log = ArrayDeque<String>()
        try { repeat(140) { n ->
            if (a.isFinishing || a.isDestroyed) a = open()
            val d = a.window.decorView
            fun x() = r.nextFloat() * d.width
            fun y() = r.nextFloat() * d.height
            var px = x(); var py = y(); val t = android.os.SystemClock.uptimeMillis()
            // 셋 중 하나는 보이는 단추나 막대를 골라 누른다
            if (n % 3 != 0) all(d).filter { (it.hasOnClickListeners() || it.contentDescription == "유리 진하기") && it.isShown && it.width > 0 }.let { l -> if (l.isNotEmpty()) { val v = l[r.nextInt(l.size)]; val at = IntArray(2).also(v::getLocationInWindow); px = at[0] + v.width * r.nextFloat(); py = at[1] + v.height / 2f } }
            val kind = r.nextInt(4); log.addLast("$n:$kind@${px.toInt()},${py.toInt()}"); if (log.size > 8) log.removeFirst()
            a.touch(android.view.MotionEvent.ACTION_DOWN, px, py, t)
            if (kind > 0) repeat(1 + r.nextInt(5)) { if (r.nextBoolean()) px = x() else py = y(); a.touch(android.view.MotionEvent.ACTION_MOVE, px, py, t); if (r.nextBoolean()) shadowOf(Looper.getMainLooper()).idle() }
            a.touch(if (kind == 3) android.view.MotionEvent.ACTION_CANCEL else android.view.MotionEvent.ACTION_UP, px, py, t)
            if (r.nextInt(3) > 0) shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400L * r.nextInt(3)))
            if (n % 10 == 9) { idle(); d.draw(android.graphics.Canvas(Bitmap.createBitmap(maxOf(1, d.width), maxOf(1, d.height), Bitmap.Config.ARGB_8888))) }
        } } catch (e: Throwable) { throw AssertionError("씨앗 $seed, 마지막 동작 $log", e) }
    }
    @Test fun mashConfig() { for (i in Widgets.ALL.indices) { val id = place(i); mash(i) { Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup().get().also { idle() } } } }
    @Test fun mashApp() { Store.put(Event("m", "마구 누르기", start = LocalDate.now())); place(2); for ((i, t) in MainActivity.Tab.entries.withIndex()) mash(100 + i) { Robolectric.buildActivity(MainActivity::class.java, Intent().putExtra("tab", t.name)).setup().get().also { idle() } } }
}
