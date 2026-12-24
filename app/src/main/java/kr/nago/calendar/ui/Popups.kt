package kr.nago.calendar.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kr.nago.calendar.data.Event
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.theme.Style
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.widget.Widgets
import java.io.File
import java.time.LocalDate

/** 홈 화면 위에 바로 뜨는 창: 한 줄로 적기, 그날의 할일 */
class PopupActivity : Base() {
    override val floating = true
    override fun build() { if (android.os.Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0) }

    override fun onCreate(s: Bundle?) { super.onCreate(s); show() }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i) }

    private fun show() {
        val day = intent.getStringExtra("day")?.let(Event::day) ?: LocalDate.now()
        val end = { ui.postDelayed({ if (topSheet == null) finish() }, 260); Unit }
        if (intent.getBooleanExtra("list", false)) daySheet(day, end) else quickSheet(day, end)
    }

    override fun onData() { refillSheets() }
}

/** 위젯마다 테마, 밝기, 투명도, 시계 모양 */
class WidgetConfigActivity : Base() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID
    private var style = ""; private var mode = ""; private var fade = 88; private var analog = false
    private lateinit var box: LinearLayout

    override fun onCreate(s: Bundle?) {
        id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { super.onCreate(s); finish(); return }
        style = Prefs.widgetStyle(id); mode = Prefs.widgetMode(id); fade = Prefs.widgetAlpha(id); analog = Prefs.widgetAnalog(id)
        super.onCreate(s)
    }

    override fun build() {
        box = kit.column()
        stage.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; clipToPadding = false; addView(box, FILL, WRAP) }, FILL, FILL)
        paint()
    }
    override fun onInsets() { box.setPadding(kit.dp(18), insetTop + kit.dp(20), kit.dp(18), insetBottom + kit.dp(24)) }

    private fun paint(): Unit = box.run {
        removeAllViews(); val p = kit.p
        val dark = when (mode.ifEmpty { Prefs.mode }) { "dark" -> true; "light" -> false; else -> Theme.isNight(context) }
        add(kit.text("위젯 꾸미기", 27f, 700))
        add(kit.head("테마"), t = kit.dp(22))
        add(kit.seg(listOf(true to "앱과 같게", false to "따로 고르기"), style.isEmpty()) { same -> style = if (same) "" else Prefs.style; paint() }, t = kit.dp(10))
        if (style.isNotEmpty()) add(kit.styleStrip(style, dark, -1) { s: Style -> style = s.key; paint() }, t = kit.dp(16))
        add(kit.head("밝기"), t = kit.dp(22))
        add(kit.seg(listOf("" to "앱과 같게", "light" to "라이트", "dark" to "다크"), mode) { mode = it; paint() }, t = kit.dp(10))
        val label = kit.head("바탕 진하기 $fade%"); add(label, t = kit.dp(22))
        add(Slider(kit, fade / 100f) { v, _ -> fade = (v * 20).toInt() * 5; label.text = "바탕 진하기 $fade%" }.apply { contentDescription = "바탕 진하기" }, FILL, kit.dp(40), t = kit.dp(4))
        add(kit.text("낮출수록 배경화면이 더 비쳐요. 뉴모피즘 테마는 100%가 가장 예뻐요.", 13f, 400, p.soft))
        val kind = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider?.className
        if (kind == null || Widgets.hasClock(kind)) {
            add(kit.head("시계"), t = kit.dp(22))
            add(kit.seg(listOf(false to "숫자 시계", true to "바늘 시계"), analog) { analog = it }, t = kit.dp(10))
        }
        add(kit.button("저장", true) {
            Prefs.setWidget(id, style, mode, fade, analog); Widgets.refresh(context)
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)); finish()
        }, t = kit.dp(30))
    }
}

/** 보낼 파일을 다른 앱에 잠깐 열어 주는 통로 */
class ShareProvider : ContentProvider() {
    private fun file(u: Uri) = File(dir(context!!), File(u.lastPathSegment ?: "").name)
    override fun onCreate() = true
    override fun getType(u: Uri) = "text/calendar"
    override fun query(u: Uri, cols: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { val f = file(u); addRow(arrayOf<Any>(f.name, f.length())) }
    override fun openFile(u: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("읽기만 돼요")
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object {
        private fun dir(c: Context) = File(c.cacheDir, "share").apply { mkdirs() }
        fun put(c: Context, name: String, text: String): Uri {
            File(dir(c), name).writeText(text)
            return Uri.Builder().scheme("content").authority("${c.packageName}.share").appendPath(name).build()
        }
    }
}
