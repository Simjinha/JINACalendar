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
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.theme.Style
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.theme.Wall
import kr.nago.calendar.widget.Skin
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

/** 위젯마다 테마, 강조색, 유리 진하기, 밝기, 시계 모양. 고르는 대로 저장하고 홈 화면에 바로 반영한다 */
class WidgetConfigActivity : Base() {
    // 이름이 id이면 화면 상자 안에서 View.id와 섞인다(1.0에서 설정이 저장되지 않던 까닭)
    private var wid = AppWidgetManager.INVALID_APPWIDGET_ID
    private var kind: Widgets.Kind? = null
    private lateinit var box: LinearLayout; private lateinit var foot: FrameLayout; private lateinit var show: WidgetPreview

    override fun onCreate(s: Bundle?) {
        wid = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid)
        // 완료를 누르지 않고 나가도 고른 것이 남고, 처음 놓을 때도 위젯이 사라지지 않게
        setResult(if (wid == AppWidgetManager.INVALID_APPWIDGET_ID) Activity.RESULT_CANCELED else Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
        super.onCreate(s)
        if (wid == AppWidgetManager.INVALID_APPWIDGET_ID) finish()
    }

    private fun put(style: String = Prefs.widgetStyle(wid), mode: String = Prefs.widgetMode(wid), glass: Int = Prefs.widgetAlpha(wid, style), analog: Boolean = Prefs.widgetAnalog(wid), accent: Int = Prefs.widgetAccent(wid), last: Boolean = true) {
        Prefs.setWidget(wid, style, mode, glass, analog, accent); show.refresh(); if (last) Widgets.refresh(this)
    }

    override fun build() {
        val cls = AppWidgetManager.getInstance(this).getAppWidgetInfo(wid)?.provider?.className; kind = Widgets.ALL.firstOrNull { it.cls.name == cls }
        show = WidgetPreview(kit, kind ?: Widgets.ALL[0], wid)
        box = kit.column(); foot = FrameLayout(this).apply { clipChildren = false; clipToPadding = false; addView(kit.button("완료", true) { finish() }, FILL, WRAP) }
        stage.addView(kit.column { clipChildren = true; add(ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(box, FILL, WRAP) }, FILL, 0, 1f); add(foot, FILL, WRAP) }, FILL, FILL)
        box.add(kit.title("Widget", 32f)); box.add(show, FILL, WRAP, t = kit.dp(14))
        val rest = kit.column(); box.add(rest); paint(rest, cls == null || Widgets.hasClock(cls))
    }
    override fun onInsets() {
        val side = maxOf(kit.dp(18), (resources.displayMetrics.widthPixels - kit.dp(600)) / 2)
        box.setPadding(side, insetTop + kit.dp(18), side, kit.dp(14)); foot.setPadding(side, kit.dp(6), side, insetBottom + kit.dp(14))
    }

    private fun paint(rest: LinearLayout, clock: Boolean): Unit = rest.run {
        removeAllViews(); val p = kit.p; val style = Prefs.widgetStyle(wid); val glass = Prefs.widgetAlpha(wid); val again = { paint(rest, clock) }
        kind?.takeIf { it.music }?.let { k ->
            val skins = if (k.clock) listOf(Skin.LP, Skin.TAPE) else listOf(Skin.LP, Skin.WHEEL, Skin.TAPE)
            add(kit.head("플레이어 모양"), t = kit.dp(20))
            add(kit.seg(skins.map { it to it.label }, Skin.of(Prefs.widgetDeck(wid)) ?: k.skin) { Prefs.setWidgetDeck(wid, it.key); show.refresh(); Widgets.refresh(this@WidgetConfigActivity) }, t = kit.dp(10))
        }
        add(kit.head("위젯 테마"), t = kit.dp(20))
        add(kit.widgetStrip(wid) { put(style = it); again() }, t = kit.dp(10))
        add(kit.head("강조색"), t = kit.dp(18))
        add(kit.accentRow(Prefs.widgetAccent(wid), Theme.widget(this@WidgetConfigActivity, style, Prefs.widgetMode(wid), glass, -1).pri) { put(accent = it); again() }, t = kit.dp(4))
        fun words(v: Int) = "유리 진하기 $v%" + if (v == 0) " · 바탕 없음" else if (v == 100) " · 비치지 않음" else ""
        val label = kit.head(words(glass)); add(label, t = kit.dp(16))
        add(Slider(kit, glass / 100f) { v, end -> val n = Math.round(v * 20) * 5; label.text = words(n); if (n != Prefs.widgetAlpha(wid) || end) put(glass = n, last = end); if (end) rest.post(again) }.apply { // 터치가 끝나기 전에 화면을 갈아 끼우지 않는다
            contentDescription = "유리 진하기" }, FILL, kit.dp(40), t = kit.dp(4))
        add(kit.text("왼쪽으로 갈수록 배경화면이 더 비쳐요.", 13f, 400, p.soft), l = kit.dp(4))
        if (!Prefs.widgetWhite(style)) { // 화이트는 늘 하얗다
            add(kit.head(if (style.isEmpty()) "글자색" else "밝기"), t = kit.dp(20))
            add(kit.seg(if (style.isEmpty()) listOf("" to "배경에 맞춤", "light" to "어두운 글자", "dark" to "밝은 글자") else listOf("" to if (style == "app") "앱과 같게" else "배경에 맞춤", "light" to "라이트", "dark" to "다크"), Prefs.widgetMode(wid)) { put(mode = it); again() }, t = kit.dp(10))
        }
        if (clock) {
            add(kit.head("시계"), t = kit.dp(20))
            add(kit.seg(listOf(false to "숫자 시계", true to "바늘 시계"), Prefs.widgetAnalog(wid)) { put(analog = it) }, t = kit.dp(10))
        }
        add(kit.button("모든 위젯에 이 테마 적용", height = 46, size = 14.5f) {
            val m = AppWidgetManager.getInstance(this@WidgetConfigActivity); val all = Widgets.ALL.flatMap { k -> m.getAppWidgetIds(android.content.ComponentName(this@WidgetConfigActivity, k.cls)).toList() }
            val back = Prefs.copyWidget(wid, all + 0); Widgets.refresh(this@WidgetConfigActivity)
            toast("모든 위젯에 적용했어요. 새로 놓는 위젯도 이 테마예요.") { back(); Widgets.refresh(this@WidgetConfigActivity) }
        }, t = kit.dp(22))
        add(kit.text("고르는 대로 저장돼요.", 13f, 400, p.soft), t = kit.dp(14), l = kit.dp(4), b = kit.dp(6))
    }
}

/** 지금 배경화면과 비슷한 색 위에 진짜 위젯을 그대로 줄여 보여준다 */
@android.annotation.SuppressLint("ViewConstructor")
class WidgetPreview(private val k: Kit, private val kind: Widgets.Kind, private val wid: Int) : android.view.ViewGroup(k.ctx) {
    private val size = Widgets.size(k.ctx, kind, wid); private val d = k.pen.d; private val pad = k.dp(18); private var scale = 1f; private var queued = false
    private val back = wallColors(k)
    init { setWillNotDraw(false); clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: android.view.View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, k.pen.dp(26f)) }; contentDescription = "위젯 미리보기"; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; fill() }

    /** 막대를 끄는 동안에는 그릴 수 있을 때만 */
    fun refresh() { if (queued) return; queued = true; post { queued = false; fill() } }

    private fun fill() {
        val v = kr.nago.calendar.widget.Scene(context, kind, wid, size).build().apply(context, this)
        if (kind.todo) v.findViewById<android.widget.ListView>(kr.nago.calendar.R.id.todo_list)?.let { l ->
            val f = kr.nago.calendar.widget.TodoFactory(context, wid, kind).apply { onDataSetChanged() }
            l.adapter = object : android.widget.BaseAdapter() {
                override fun getCount() = minOf(f.count, 12); override fun getItem(p: Int) = p; override fun getItemId(p: Int) = p.toLong()
                override fun getView(p: Int, c: android.view.View?, g: android.view.ViewGroup) = f.getViewAt(p)!!.apply(context, g)
            }
        }
        removeAllViews(); addView(v)
    }

    override fun onMeasure(w: Int, h: Int) {
        val room = MeasureSpec.getSize(w); val vw = Math.round(size.width * d); val vh = Math.round(size.height * d)
        scale = minOf(1f, (room - 2f * pad) / vw, k.dp(250f).toFloat() / vh)
        getChildAt(0)?.measure(MeasureSpec.makeMeasureSpec(vw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(vh, MeasureSpec.EXACTLY))
        setMeasuredDimension(room, Math.round(vh * scale) + 2 * pad)
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { getChildAt(0)?.apply { layout(0, 0, measuredWidth, measuredHeight); pivotX = 0f; pivotY = 0f; scaleX = scale; scaleY = scale; translationX = (width0() - measuredWidth * scale) / 2; translationY = pad.toFloat() } }
    private fun width0() = this.width
    override fun onInterceptTouchEvent(e: android.view.MotionEvent) = true

    override fun onDraw(c: android.graphics.Canvas) = wallpaper(c, k.pen, back, width.toFloat(), height.toFloat(), k.pen.dp(26f))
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

private fun wallColors(k: Kit) = Wall.colors(k.ctx).ifEmpty { if (Wall.dark(k.ctx) ?: k.p.dark) listOf(0xFF1B1D21.toInt(), 0xFF4A4743.toInt()) else listOf(0xFFC9D3DD.toInt(), 0xFFE9E4DA.toInt()) }

/** 배경화면에서 뽑은 색으로 비슷한 분위기만 낸다 */
private fun wallpaper(c: android.graphics.Canvas, pen: kr.nago.calendar.theme.Pen, back: List<Int>, w: Float, h: Float, rad: Float) {
    val a = back[0]; val b = back.getOrElse(1) { a }; val q = pen.fill(a); val clamp = android.graphics.Shader.TileMode.CLAMP
    q.shader = android.graphics.LinearGradient(0f, 0f, w * .4f, h, a, Theme.mix(a, b, .8f), clamp); c.drawRoundRect(0f, 0f, w, h, rad, rad, q)
    for ((x, y, s) in listOf(Triple(.82f, .15f, .5f), Triple(.12f, .95f, .6f))) { val col = back.last(); q.shader = android.graphics.RadialGradient(x * w, y * h, s * w, Theme.alpha(Theme.mix(col, -1, .25f), .55f), Theme.alpha(col, 0f), clamp); c.drawRoundRect(0f, 0f, w, h, rad, rad, q) }
    q.shader = null
}

/** 위젯 테마 견본: 배경화면 위의 작은 위젯 */
@android.annotation.SuppressLint("ViewConstructor")
class WidgetThumb(private val k: Kit, private val th: kr.nago.calendar.theme.Palette, private val on: Boolean) : android.view.View(k.ctx) {
    private val pen = kr.nago.calendar.theme.Pen(k.ctx, th).apply { depth = .55f }
    override fun onDraw(c: android.graphics.Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val rad = pen.dp(22f); fun dp(v: Float) = pen.dp(v)
        wallpaper(c, k.pen, wallColors(k), w, h, rad)
        val b = android.graphics.RectF(dp(12f), dp(14f), w - dp(12f), h - dp(14f)); pen.body(c, b, minOf(dp(th.radius * .75f), dp(18f)))
        val x = b.left + dp(10f); val day = LocalDate.now()
        pen.text(c, Fmt.en(day).substring(5, 8), x, b.top + dp(17f), dp(14.5f), kr.nago.calendar.theme.Fonts.TITLE, th.ink)
        val r = android.graphics.RectF(b.right - dp(27f), b.top + dp(8f), b.right - dp(9f), b.top + dp(26f)); pen.primary(c, r, dp(9f), false)
        pen.text(c, "${day.dayOfMonth}", r.centerX(), r.centerY(), dp(9f), 700, th.onPri, android.graphics.Paint.Align.CENTER)
        listOf(th.money, th.me).forEachIndexed { i, q ->
            val t = b.top + dp(34f) + i * dp(21f); r.set(b.left + dp(7f), t, b.right - dp(7f), t + dp(17f))
            pen.panel(c, r, dp(7f), if (th.soft3d) kr.nago.calendar.theme.Look.BUTTON else kr.nago.calendar.theme.Look.FLAT)
            pen.check(c, r.left + dp(9f), r.centerY(), dp(9f), q, i == 0); c.drawRoundRect(r.left + dp(18f), r.centerY() - dp(2f), r.left + dp(if (i == 0) 44f else 56f), r.centerY() + dp(2f), dp(2f), dp(2f), pen.fill(Theme.alpha(th.ink, .55f)))
        }
        val s = dp(if (on) 3f else 1f); c.drawRoundRect(s / 2, s / 2, w - s / 2, h - s / 2, rad - s / 2, rad - s / 2, k.pen.stroke(if (on) k.p.ink else Theme.alpha(k.p.ink, .22f), s))
    }
}
