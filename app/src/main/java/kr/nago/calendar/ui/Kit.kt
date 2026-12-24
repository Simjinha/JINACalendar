package kr.nago.calendar.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kr.nago.calendar.R
import kr.nago.calendar.data.Cat
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.Occ
import kr.nago.calendar.data.Scope
import kr.nago.calendar.theme.Fonts
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.Palette
import kr.nago.calendar.theme.Pen
import kr.nago.calendar.theme.Theme
import kotlin.math.roundToInt

const val FILL = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** 판을 그리는 배경. 단추로 쓰면 누르는 동안 오목해진다 */
class PanelBg(private val pen: Pen, private val look: Look, private val radius: Float, private val color: Int? = null, private val press: Boolean = false, private val primary: Boolean = false) : Drawable() {
    private val r = RectF()
    private var down = false
    override fun draw(c: Canvas) {
        r.set(bounds)
        if (primary) {
            pen.primary(c, r, radius, shadow = !down)
            if (down) c.drawRoundRect(r, minOf(radius, r.height() / 2), minOf(radius, r.height() / 2), pen.fill(0x26000000))
        } else pen.panel(c, r, radius, if (down) Look.PRESSED else look, color)
    }
    override fun isStateful() = press
    override fun onStateChange(s: IntArray): Boolean { val v = press && android.R.attr.state_pressed in s; if (v == down) return false; down = v; invalidateSelf(); return true }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** 그리기 함수를 그대로 쓰는 뷰 */
@SuppressLint("ViewConstructor")
open class Draw(ctx: Context, private val f: Draw.(Canvas) -> Unit) : View(ctx) { override fun onDraw(c: Canvas) = f(c) }

fun LinearLayout.add(v: View, w: Int = FILL, h: Int = WRAP, weight: Float = 0f, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0, g: Int = -1): View {
    addView(v, LinearLayout.LayoutParams(w, h, weight).apply { setMargins(l, t, r, b); if (g != -1) gravity = g }); return v
}

/** 화면 부품 상자 */
class Kit(val ctx: Context, val p: Palette) {
    val pen = Pen(ctx, p)
    fun dp(v: Number) = (v.toFloat() * pen.d).roundToInt()
    /** 큰 글자 설정을 따라 넓어지는 칸 */
    fun sp(v: Number) = dp(v.toFloat() * ctx.resources.configuration.fontScale.coerceIn(1f, 1.6f))
    val bigFont get() = ctx.resources.configuration.fontScale > 1.2f

    fun column(f: LinearLayout.() -> Unit = {}) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; f() }
    fun row(f: LinearLayout.() -> Unit = {}) = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; clipChildren = false; clipToPadding = false; f() }

    fun text(s: CharSequence, size: Float = 15f, weight: Int = 400, color: Int = p.ink, lines: Int = 0): TextView = TextView(ctx).apply {
        text = s; textSize = size; typeface = Fonts.get(ctx, weight); setTextColor(color); includeFontPadding = false
        letterSpacing = if (size >= 22) -.03f else -.012f; setLineSpacing(0f, 1.22f)
        if (lines > 0) { maxLines = lines; ellipsize = TextUtils.TruncateAt.END }
    }

    /** 큰 제목: 영어와 숫자 */
    fun title(s: CharSequence, size: Float, color: Int = p.ink, lines: Int = 0): TextView = text(s, size, Fonts.TITLE, color, lines).apply { letterSpacing = -.012f }

    fun panel(look: Look = Look.RAISED, radius: Float = p.radius, color: Int? = null) = PanelBg(pen, look, pen.dp(radius), color)

    fun card(pad: Int = 18, f: LinearLayout.() -> Unit) = column { background = panel(); setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); f() }

    fun <V : View> V.hit(label: String? = null, f: (View) -> Unit): V = apply {
        isClickable = true; isFocusable = true; if (label != null) contentDescription = label
        setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); f(it) }
    }
    fun <V : View> tap(v: V, label: String? = null, f: (View) -> Unit): V = v.hit(label, f)

    fun icon(res: Int, size: Int = 22, color: Int = p.ink) = ImageView(ctx).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(color); scaleType = ImageView.ScaleType.FIT_CENTER; layoutParams = ViewGroup.LayoutParams(dp(size), dp(size))
    }

    /** 둥근 아이콘 단추 */
    fun iconBtn(res: Int, label: String, size: Int = 44, primary: Boolean = false, f: (View) -> Unit): View = ImageView(ctx).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(if (primary) p.onPri else p.ink); scaleType = ImageView.ScaleType.CENTER_INSIDE
        val k = dp(size * .27f); setPadding(k, k, k, k)
        background = PanelBg(pen, Look.BUTTON, pen.dp(size / 2f), press = true, primary = primary)
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size)); hit(label, f)
    }

    fun button(s: String, primary: Boolean = false, icon: Int? = null, height: Int = 50, size: Float = 15.5f, f: (View) -> Unit): View = row {
        gravity = Gravity.CENTER; minimumHeight = dp(height); setPadding(dp(18), 0, dp(18), 0)
        background = PanelBg(pen, Look.BUTTON, pen.dp(height / 2f), press = true, primary = primary)
        val ink = if (primary) p.onPri else p.ink
        if (icon != null) add(icon(icon, 18, ink), dp(18), dp(18), r = dp(7))
        add(text(s, size, 600, ink, 1), WRAP, WRAP)
        hit(s, f)
    }

    /** 글자만 있는 단추 */
    fun link(s: String, color: Int = p.ink, size: Float = 14f, f: (View) -> Unit): View = text(s, size, 600, color).apply { gravity = Gravity.CENTER; minHeight = dp(44); setPadding(dp(6), 0, dp(6), 0); hit(s, f) }

    /** 하나 고르기 */
    fun <T> seg(items: List<Pair<T, String>>, now: T, tint: ((T) -> kr.nago.calendar.theme.CatInk)? = null, pick: (T) -> Unit): View = Seg(this, items, now, tint, pick)

    fun toggle(on: Boolean, label: String, f: (Boolean) -> Unit): View = Toggle(this, on, label, f)

    fun field(hint: String, value: String = "", size: Float = 16f, lines: Int = 1): EditText = EditText(ctx).apply {
        setText(value); this.hint = hint; textSize = size; typeface = Fonts.get(ctx, 400); setTextColor(p.ink); setHintTextColor(Theme.alpha(p.soft, .8f)); includeFontPadding = false
        background = panel(if (p.soft3d) Look.PRESSED else Look.FLAT, 14f); setPadding(dp(14), dp(13), dp(14), dp(13)); minHeight = dp(48)
        highlightColor = Theme.alpha(p.pri, .3f)
        if (Build.VERSION.SDK_INT >= 29) textCursorDrawable = android.graphics.drawable.GradientDrawable().apply { setColor(p.ink); setSize(dp(2), dp(20)) }
        if (lines == 1) { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; isSingleLine = true }
        else { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; minLines = lines; gravity = Gravity.TOP }
    }

    /** 라벨과 값이 있는 고르기 칸 */
    fun picker(label: String, value: String, f: (View) -> Unit): View = column {
        background = PanelBg(pen, if (p.soft3d) Look.PRESSED else Look.FLAT, pen.dp(14f)); setPadding(dp(14), dp(9), dp(10), dp(9)); minimumHeight = dp(54); gravity = Gravity.CENTER_VERTICAL
        add(text(label, 12f, 400, p.soft, 1)); add(text(value, 15.5f, 600, p.ink, 1), t = dp(3)); hit("$label $value", f)
    }

    fun gap(h: Int) = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    fun line() = View(ctx).apply { setBackgroundColor(p.line); layoutParams = LinearLayout.LayoutParams(FILL, maxOf(1, dp(1))) }
    fun head(s: String, color: Int = p.soft) = text(s, 13.5f, 600, color).apply { setPadding(dp(4), 0, 0, 0) }

    /** 설정 한 줄 */
    fun item(icon: Int?, title: String, sub: String? = null, right: View? = null, f: ((View) -> Unit)? = null): View = row {
        minimumHeight = dp(56); setPadding(0, dp(8), 0, dp(8))
        if (icon != null) add(FrameLayout(ctx).apply { background = panel(if (p.soft3d) Look.BUTTON else Look.FLAT, 12f); addView(icon(icon, 19), FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER)) }, dp(38), dp(38), r = dp(13))
        add(column { add(text(title, 15.5f, 600)); if (sub != null) add(text(sub, 13f, 400, p.soft), t = dp(3)) }, 0, WRAP, 1f)
        if (right != null) add(right, right.layoutParams?.width ?: WRAP, right.layoutParams?.height ?: WRAP, l = dp(10))
        else if (f != null) add(icon(R.drawable.ic_right, 18, p.soft), dp(18), dp(18), l = dp(8))
        if (f != null) hit(title, f)
    }

    fun bitmap(b: Bitmap, label: String? = null) = ImageView(ctx).apply { setImageBitmap(b); contentDescription = label }

    /** 할일 한 줄 */
    fun todo(o: Occ, late: Boolean, check: () -> Unit, open: () -> Unit): View = row {
        val k = p.cat(o.ev.cat); val on = o.done
        if (!on) background = panel(if (p.soft3d) Look.BUTTON else Look.FLAT, 16f)
        add(Draw(ctx) { c ->
            val ink = if (o.ev.scope == Scope.PHONE) kr.nago.calendar.theme.CatInk(Theme.alpha(o.ev.color!!, .25f), p.ink, o.ev.color, if (Theme.lum(o.ev.color) > .4) 0xFF14172F.toInt() else -1) else k
            pen.check(c, width / 2f, height / 2f, pen.dp(26f), ink, on)
        }.hit("${o.ev.title} ${if (on) "완료됨" else "완료하기"}") { check() }, dp(54), dp(56))
        add(column {
            gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), dp(12), dp(10)); minimumHeight = dp(56)
            add(text(o.ev.title, 16f, if (on) 400 else 600, if (on) p.soft else p.ink).apply { if (on) paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG })
            val sub = Fmt.sub(o, late); if (sub.isNotEmpty()) add(text(sub, 13f, 400, p.soft, 2), t = dp(3))
            hit("${o.ev.title} 열기") { open() }
        }, 0, WRAP, 1f)
        if (o.ev.scope != Scope.PHONE) add(tag(o.ev.cat), WRAP, WRAP, r = dp(12))
    }

    fun tag(c: Cat): View = text(c.label, 11.5f, 600, p.cat(c).text).apply { background = panelTag(p.cat(c).tint); setPadding(dp(8), dp(4), dp(8), dp(4)) }
    private fun panelTag(color: Int) = android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = pen.dp(8f) }
}

@SuppressLint("ViewConstructor")
private class Seg<T>(k: Kit, items: List<Pair<T, String>>, private var now: T, tint: ((T) -> kr.nago.calendar.theme.CatInk)?, pick: (T) -> Unit) : LinearLayout(k.ctx) {
    init {
        clipChildren = false; clipToPadding = false
        val views = ArrayList<Pair<T, TextView>>()
        val p = k.p
        fun paint() = views.forEach { (v, t) ->
            val on = v == now; val c = tint?.invoke(v)
            t.background = when {
                on && c != null -> PanelBg(k.pen, Look.FLAT, k.pen.dp(13f), c.solid)
                on -> PanelBg(k.pen, Look.BUTTON, k.pen.dp(13f), primary = true)
                else -> PanelBg(k.pen, if (p.soft3d) Look.BUTTON else Look.FLAT, k.pen.dp(13f), if (p.soft3d) null else c?.tint)
            }
            t.setTextColor(if (on) c?.onSolid ?: p.onPri else c?.text?.takeIf { !p.soft3d } ?: p.ink); t.isSelected = on
            if (on && c != null) t.foreground = android.graphics.drawable.GradientDrawable().apply { cornerRadius = k.pen.dp(13f); setStroke(k.dp(2), p.ink) } else t.foreground = null
        }
        items.forEachIndexed { i, (v, s) ->
            val t = k.text(s, 14.5f, 600, p.ink, 1).apply { gravity = Gravity.CENTER; minHeight = k.dp(44); setPadding(k.dp(4), 0, k.dp(4), 0) }
            k.tap(t, s) { now = v; paint(); pick(v) }
            views += v to t; add(t, 0, k.dp(44), 1f, l = if (i == 0) 0 else k.dp(9))
        }
        paint()
    }
}

@SuppressLint("ViewConstructor")
private class Toggle(private val k: Kit, private var on: Boolean, label: String, f: (Boolean) -> Unit) : View(k.ctx) {
    private var t = if (on) 1f else 0f
    private val r = RectF()
    init {
        layoutParams = ViewGroup.LayoutParams(k.dp(54), k.dp(32)); isClickable = true; isFocusable = true; contentDescription = label
        setOnClickListener {
            on = !on; performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); announce()
            ValueAnimator.ofFloat(t, if (on) 1f else 0f).setDuration(170).apply { addUpdateListener { t = it.animatedValue as Float; invalidate() } }.start(); f(on)
        }
        announce()
    }
    private fun announce() { if (Build.VERSION.SDK_INT >= 30) stateDescription = if (on) "켜짐" else "꺼짐" }
    override fun onDraw(c: Canvas) {
        val pen = k.pen; val h = height.toFloat(); r.set(0f, 0f, width.toFloat(), h)
        pen.panel(c, r, h / 2, if (k.p.soft3d) Look.PRESSED else Look.FLAT)
        if (t > 0) c.drawRoundRect(r, h / 2, h / 2, pen.fill(Theme.alpha(k.p.pri, t)))
        val m = pen.dp(4f); val s = h - 2 * m; val x = m + (width - 2 * m - s) * t
        r.set(x, m, x + s, m + s)
        if (t > .5f) c.drawOval(r, pen.fill(-1)) else pen.panel(c, r, s, Look.BUTTON, if (k.p.soft3d) null else -1)
    }
}

/** 끌어서 값을 고르는 막대. 0~1 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Slider(private val k: Kit, value: Float, private val enabledDrag: Boolean = true, private val change: (Float, Boolean) -> Unit) : View(k.ctx) {
    var value = value.coerceIn(0f, 1f); set(v) { if (!drag) { field = v.coerceIn(0f, 1f); invalidate() } }
    private var drag = false
    private val r = RectF()
    init { minimumHeight = k.dp(36) }
    override fun onDraw(c: Canvas) {
        val pen = k.pen; val knob = pen.dp(9f); val h = pen.dp(6f); val cy = height / 2f
        r.set(knob, cy - h / 2, width - knob, cy + h / 2); pen.bar(c, r, value)
        val x = knob + (width - 2 * knob) * value
        if (enabledDrag) { r.set(x - knob, cy - knob, x + knob, cy + knob); pen.panel(c, r, knob, Look.BUTTON, if (k.p.soft3d) null else -1) }
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!enabledDrag) return false
        val pad = k.pen.dp(9f); val v = ((e.x - pad) / (width - 2 * pad)).coerceIn(0f, 1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { drag = true; parent.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_UP -> { if (drag) { drag = false; value = v; change(v, true) }; return true }
            // 끊긴 터치의 좌표는 뜻이 없으니 마지막 값을 남긴다. 놓은 뒤 화면을 다시 그리면 지워지는 막대에도 이것이 오는데, 그때는 이미 끝났으므로 무시한다
            MotionEvent.ACTION_CANCEL -> { if (drag) { drag = false; change(value, true) }; return true }
        }
        drag = false; value = v; drag = true; change(v, false); return true
    }
}

/** 바탕 하늘 */
@SuppressLint("ViewConstructor")
class SkyView(ctx: Context, private val pen: Pen) : View(ctx) {
    private var b: Bitmap? = null
    private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG)
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w <= 0 || h <= 0) return
        b = pen.bitmap(w / 6, h / 6) { c -> c.scale(1 / 6f, 1 / 6f); pen.sky(c, w.toFloat(), h.toFloat()) }
    }
    /** 아래쪽 [fade]px만, 위로 갈수록 투명하게 그린다. 하단 메뉴 뒤로 글자가 비치지 않게 */
    var fade = 0f
    private val mask = android.graphics.Paint()
    override fun onDraw(c: Canvas) {
        val bmp = b ?: return; val w = width.toFloat(); val h = height.toFloat()
        if (fade <= 0f) { c.drawBitmap(bmp, null, RectF(0f, 0f, w, h), paint); return }
        val n = c.saveLayer(0f, h - fade, w, h, null)
        c.drawBitmap(bmp, null, RectF(0f, 0f, w, h), paint)
        mask.shader = android.graphics.LinearGradient(0f, h - fade, 0f, h - fade * .45f, 0, -1, android.graphics.Shader.TileMode.CLAMP); mask.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        c.drawRect(0f, h - fade, w, h, mask); c.restoreToCount(n)
    }
}
