package kr.nago.calendar.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.theme.Fonts
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.MonthModel
import kr.nago.calendar.theme.MonthPainter
import kr.nago.calendar.theme.MusicNow
import kr.nago.calendar.theme.Palette
import kr.nago.calendar.theme.Pen
import kr.nago.calendar.theme.Players
import kr.nago.calendar.theme.Theme
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 좌우로 넘기는 월 달력 */
@SuppressLint("ViewConstructor")
class MonthView(private val k: Kit, month: YearMonth, var sel: LocalDate?, private val plain: Boolean = false, private val onMonth: (YearMonth) -> Unit, private val onPick: (LocalDate) -> Unit) : View(k.ctx) {
    var month = month; private set
    private val models = HashMap<YearMonth, MonthModel>()
    private var shift = 0f
    private var anim: ValueAnimator? = null
    private val slop = ViewConfiguration.get(k.ctx).scaledTouchSlop
    private var x0 = 0f; private var y0 = 0f; private var dragging = false
    private var vt: VelocityTracker? = null
    private val head = k.pen.dp(30f)

    init { isClickable = true; describe() }

    private fun model(m: YearMonth) = models.getOrPut(m) { if (plain) MonthModel(m) { _, _ -> emptyList() } else MonthModel(m) }
    fun reload() { models.clear(); invalidate() }
    fun show(m: YearMonth, s: LocalDate? = sel) { sel = s; if (m != month) { month = m; shift = 0f; describe() }; invalidate() }
    private fun describe() { contentDescription = "${month.year}년 ${month.monthValue}월 달력" + (sel?.let { ", ${Fmt.nice(it)} 선택됨" } ?: "") }

    fun move(n: Int) { anim?.cancel(); settle(-n * width.toFloat(), n) }

    private fun settle(to: Float, n: Int) {
        anim = ValueAnimator.ofFloat(shift, to).apply {
            duration = 240; interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { shift = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { if (n != 0) { month = month.plusMonths(n.toLong()); describe(); onMonth(month) }; shift = 0f; anim = null; models.keys.retainAll { abs(it.compareTo(month)) < 24 }; invalidate() }
            }); start()
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        MonthPainter.dow(c, k.pen, RectF(0f, 0f, w, head), k.pen.dp(12.5f))
        c.save(); c.clipRect(-k.pen.dp(4f), 0f, w + k.pen.dp(4f), height.toFloat() + k.pen.dp(4f))
        val today = LocalDate.now()
        for (n in -1..1) {
            val x = shift + n * w; if (x <= -w || x >= w) continue
            c.save(); c.translate(x, 0f)
            MonthPainter.grid(c, k.pen, model(month.plusMonths(n.toLong())), RectF(0f, head, w, height.toFloat()), today, sel)
            c.restore()
        }
        c.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (anim != null) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; dragging = false; vt = VelocityTracker.obtain().also { it.addMovement(e) } }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e)
                if (!dragging && abs(e.x - x0) > slop && abs(e.x - x0) > abs(e.y - y0)) { dragging = true; parent.requestDisallowInterceptTouchEvent(true) }
                if (dragging) { shift = e.x - x0; invalidate() }
            }
            MotionEvent.ACTION_UP -> {
                val v = vt?.run { addMovement(e); computeCurrentVelocity(1000); xVelocity } ?: 0f; vt?.recycle(); vt = null
                if (dragging) {
                    val n = if (shift < -width * .28f || v < -k.pen.dp(500f)) 1 else if (shift > width * .28f || v > k.pen.dp(500f)) -1 else 0
                    settle(-n * width.toFloat(), n)
                } else if (abs(e.x - x0) < slop && abs(e.y - y0) < slop) model(month).at(e.x, e.y - head, width.toFloat(), height - head)?.let {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); sel = it; describe(); invalidate(); onPick(it); performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> { vt?.recycle(); vt = null; if (dragging) settle(0f, 0) }
        }
        return true
    }
}

object ClockArt {
    /** 시계판 */
    fun dial(c: Canvas, pen: Pen, cx: Float, cy: Float, rad: Float) {
        val p = pen.p; val r = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
        pen.panel(c, r, rad, if (p.soft3d) Look.RAISED else Look.FLAT)
        if (p.soft3d) { r.inset(rad * .13f, rad * .13f); pen.panel(c, r, rad, Look.PRESSED) }
        for (i in 0 until 60) {
            val big = i % 5 == 0; if (!big && rad < pen.dp(36f)) continue
            val a = i * Math.PI / 30; val o = rad * (if (p.soft3d) .80f else .90f); val l = if (big) rad * .10f else rad * .045f
            val s = sin(a).toFloat(); val k = -cos(a).toFloat()
            c.drawLine(cx + s * o, cy + k * o, cx + s * (o - l), cy + k * (o - l), pen.stroke(if (big) p.ink else Theme.alpha(p.soft, .5f), pen.dp(if (big) 1.6f else .9f)))
        }
    }

    fun hand(c: Canvas, pen: Pen, cx: Float, cy: Float, len: Float, deg: Float, w: Float, color: Int, tail: Float = 0f) {
        val a = Math.toRadians(deg.toDouble()); val s = sin(a).toFloat(); val k = -cos(a).toFloat()
        c.drawLine(cx - s * tail, cy - k * tail, cx + s * len, cy + k * len, pen.stroke(color, w))
    }
}

@SuppressLint("ViewConstructor")
class ClockView(private val k: Kit) : View(k.ctx) {
    private val tick = object : Runnable { override fun run() { invalidate(); postDelayed(this, 1000 - System.currentTimeMillis() % 1000) } }
    init { contentDescription = "시계" }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) {
        val t = LocalTime.now(); val cx = width / 2f; val cy = height / 2f; val r = minOf(cx, cy); val p = k.p; val pen = k.pen
        ClockArt.dial(c, pen, cx, cy, r)
        ClockArt.hand(c, pen, cx, cy, r * .42f, (t.hour % 12) * 30f + t.minute * .5f, pen.dp(3.6f), p.ink)
        ClockArt.hand(c, pen, cx, cy, r * .64f, t.minute * 6f + t.second * .1f, pen.dp(2.6f), p.ink)
        ClockArt.hand(c, pen, cx, cy, r * .70f, t.second * 6f, pen.dp(1.2f), p.mark, r * .14f)
        c.drawCircle(cx, cy, pen.dp(3.4f), pen.fill(p.ink))
    }
}

/** 매 초(또는 [every]) 불리는 뷰. 화면에 붙어 있는 동안만 돈다 */
@SuppressLint("ViewConstructor")
class Ticker(k: Kit, private val every: Long, private val f: () -> Unit) : View(k.ctx) {
    private val tick = object : Runnable { override fun run() { f(); postDelayed(this, every) } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
}

/** 테마 미리보기: 작은 휴대폰 화면 */
@SuppressLint("ViewConstructor")
class ThemeThumb(private val k: Kit, private val th: Palette, private val on: Boolean) : View(k.ctx) {
    private val pen = Pen(k.ctx, th)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val rad = pen.dp(20f); val r = RectF(0f, 0f, w, h)
        val path = android.graphics.Path().apply { addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW) }
        c.save(); c.clipPath(path); pen.sky(c, w, h)
        val m = pen.dp(9f); val d = LocalDate.now()
        pen.text(c, Fmt.en(d).substring(5, 8), m + pen.dp(2f), pen.dp(20f), pen.dp(16f), kr.nago.calendar.theme.Fonts.TITLE, th.ink)
        r.set(w - m - pen.dp(18f), pen.dp(11f), w - m, pen.dp(29f)); pen.panel(c, r, pen.dp(9f), Look.BUTTON)
        r.set(m, pen.dp(38f), w - m, h * .60f); pen.panel(c, r, pen.dp(12f))
        val cw = (r.width() - pen.dp(10f)) / 5; val rh = (r.height() - pen.dp(8f)) / 3; val x0 = r.left + pen.dp(5f); val y0 = r.top + pen.dp(4f)
        for (y in 0..2) for (x in 0..4) {
            val cx = x0 + cw * (x + .5f); val cy = y0 + rh * (y + .5f); val n = y * 5 + x + 8
            if (n == 14) { val s = pen.dp(7.5f); val b = RectF(cx - s, cy - s, cx + s, cy + s); pen.primary(c, b, pen.dp(5f), false) }
            pen.text(c, "$n", cx, cy, pen.dp(8f), 600, if (n == 14) th.onPri else th.ink, android.graphics.Paint.Align.CENTER)
        }
        listOf(th.money, th.me).forEachIndexed { i, q ->
            val t = h * .60f + pen.dp(9f) + i * pen.dp(21f); r.set(m, t, w - m, t + pen.dp(16f)); pen.panel(c, r, pen.dp(7f), if (th.soft3d) Look.BUTTON else Look.FLAT)
            pen.check(c, m + pen.dp(9f), t + pen.dp(8f), pen.dp(9f), q, i == 0); c.drawRoundRect(m + pen.dp(18f), t + pen.dp(6f), m + pen.dp(if (i == 0) 44f else 54f), t + pen.dp(10f), pen.dp(2f), pen.dp(2f), pen.fill(Theme.alpha(th.ink, .55f)))
        }
        r.set(w / 2 - pen.dp(15f), h - pen.dp(24f), w / 2 + pen.dp(15f), h - pen.dp(9f)); pen.primary(c, r, pen.dp(8f), false)
        c.restore()
        val sw = pen.dp(if (on) 3f else 1f); val i = sw / 2
        c.drawRoundRect(i, i, w - i, h - i, rad - i, rad - i, pen.stroke(if (on) k.p.ink else Theme.alpha(k.p.ink, .22f), sw))
    }
}

/** 앱 안의 플레이어 그림. 재생 중이면 카세트의 릴이나 LP가 돈다 */
@SuppressLint("ViewConstructor")
class PlayerView(private val k: Kit, private val now: MusicNow, private val tape: Boolean) : View(k.ctx) {
    private var base: Bitmap? = null; private var disc: Bitmap? = null; private var win = RectF(); private var angle = 14f; private var last = 0L
    private val turning = now.playing == true && android.animation.ValueAnimator.areAnimatorsEnabled()
    private val q = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w <= 0 || h <= 0) return
        val pen = k.pen; val big = resources.configuration.fontScale.coerceIn(1f, 1.25f); val f = h.toFloat()
        base = pen.bitmap(w, h) { c ->
            if (tape) win = Players.label(c, pen, RectF(0f, 0f, w.toFloat(), f), pen.dp(18f), now, f * .36f, pen.dp(17f) * big, pen.dp(12.5f) * big, lift = false)
            else {
                val r = RectF(0f, 0f, f, f); val rad = pen.dp(16f); c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW) }); Players.art(c, pen, r, now); c.restore()
                val x = f * 1.60f; val latin = now.title.all { it.code < 0x250 }
                pen.text(c, now.title, x, f / 2 - pen.dp(10f) * big, pen.dp(18f) * big, if (latin) Fonts.TITLE else 700, k.p.ink, max = w - x); pen.text(c, now.sub, x, f / 2 + pen.dp(12f) * big, pen.dp(13f) * big, 400, k.p.soft, max = w - x)
            }
        }
        if (!tape) disc = pen.bitmap(h, h) { c -> Players.disc(c, pen, f / 2, f / 2, f * .45f, now) }
    }

    override fun onDraw(c: Canvas) {
        val b = base ?: return
        if (turning) { val t = android.os.SystemClock.uptimeMillis(); if (last > 0) angle = (angle + (t - last).coerceAtMost(100) * .1f) % 360; last = t }
        disc?.let { d -> c.save(); c.translate(height * .52f, 0f); c.rotate(angle, height / 2f, height / 2f); c.drawBitmap(d, 0f, 0f, q); c.restore() }
        c.drawBitmap(b, 0f, 0f, q); if (tape) Players.reels(c, k.pen, win, now.at, angle)
        // 화면에 보일 때만 그려지므로 가려지면 저절로 멈춘다
        if (turning) postInvalidateOnAnimation()
    }
}
