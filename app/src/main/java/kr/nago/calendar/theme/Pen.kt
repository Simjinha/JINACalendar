package kr.nago.calendar.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import kotlin.math.ceil
import kotlin.math.min

/** 판의 모양. RAISED 큰 판, BUTTON 작은 단추, PRESSED 눌린 홈, FLAT 그림자 없는 칸 */
enum class Look { RAISED, BUTTON, PRESSED, FLAT }

object Fonts {
    /** 큰 영어 제목과 숫자에 쓰는 굵기 자리(Outfit). 한글이 없으므로 영어와 숫자에만 */
    const val TITLE = 1000
    private val m = HashMap<Int, Typeface>()
    fun get(ctx: Context, w: Int): Typeface = synchronized(m) {
        val f = if (w >= TITLE) "Outfit" else if (w >= 700) "Bold" else if (w >= 500) "SemiBold" else "Regular"
        m.getOrPut(f.hashCode()) { runCatching { Typeface.createFromAsset(ctx.applicationContext.assets, if (w >= TITLE) "fonts/Outfit-SemiBold.ttf" else "fonts/Pretendard-$f.otf") }.getOrDefault(Typeface.DEFAULT) }
    }
}

/** 앱 화면과 위젯 그림이 함께 쓰는 붓. 단위는 모두 px이고 dp()로 바꿔 쓴다 */
class Pen(val ctx: Context, val p: Palette, val d: Float = ctx.resources.displayMetrics.density) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val r = RectF()

    /** 그림자 깊이. 둘레가 좁은 위젯 그림에서는 줄여서 잘리지 않게 한다 */
    var depth = 1f

    /** 비치는 위젯에서 글자 둘레에 까는 옅은 그림자 색. 0이면 없음 */
    var halo = 0

    fun dp(v: Float) = v * d
    fun dp(v: Int) = v * d

    // ── 글자 ──
    fun type(size: Float, weight: Int, color: Int = p.ink): TextPaint = tp.apply {
        reset(); isAntiAlias = true; isSubpixelText = true; typeface = Fonts.get(ctx, weight); textSize = size; this.color = color
        letterSpacing = if (weight >= Fonts.TITLE) -.01f else if (size > 20 * d) -.025f else -.015f
        if (halo != 0 && (color or (0xFF shl 24)).let { it == p.ink || it == p.soft || it == p.sun || it == p.sat }) setShadowLayer(3f * d, 0f, .5f * d, halo)
    }
    fun width(s: String, size: Float, weight: Int) = type(size, weight).measureText(s)

    /** 세로 가운데 [cy]에 맞춰 한 줄을 쓴다. [max]를 넘으면 말줄임표. 쓴 폭을 돌려준다 */
    fun text(c: Canvas, s: String, x: Float, cy: Float, size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.LEFT, max: Float = 0f, strike: Boolean = false, ellipsis: Boolean = true): Float {
        type(size, weight, color); tp.isStrikeThruText = strike
        var t = s
        if (max > 0 && tp.measureText(t) > max) t = if (ellipsis) TextUtils.ellipsize(t, tp, max, TextUtils.TruncateAt.END).toString() else t.take(tp.breakText(t, true, max, null))
        tp.textAlign = align
        val fm = tp.fontMetrics
        // 한글 글자의 눈높이 가운데에 맞춘다
        c.drawText(t, x, cy - (fm.ascent * .78f + fm.descent * .18f) / 2, tp)
        val w = tp.measureText(t); tp.isStrikeThruText = false
        return w
    }

    // ── 아이콘 ──
    fun icon(c: Canvas, res: Int, cx: Float, cy: Float, size: Float, color: Int) {
        val dr = ctx.getDrawable(res)!!.mutate(); val h = size / 2
        dr.setTint(color); dr.setBounds((cx - h).toInt(), (cy - h).toInt(), (cx + h).toInt(), (cy + h).toInt()); dr.draw(c)
    }

    fun fill(color: Int): Paint = paint.apply { reset(); isAntiAlias = true; isFilterBitmap = true; style = Paint.Style.FILL; this.color = color }
    fun stroke(color: Int, w: Float): Paint = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    // ── 바탕 ──
    fun sky(c: Canvas, w: Float, h: Float, alpha: Float = 1f) {
        val g = p.base.map { Theme.alpha(it, alpha) }.toIntArray()
        val q = fill(Color.BLACK)
        q.shader = LinearGradient(0f, 0f, w * .4f, h, g, null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, q); q.shader = null
        for (s in p.glows) {
            val rx = s.rx * w; val ry = s.ry * h
            c.save(); c.clipRect(0f, 0f, w, h); c.translate(s.x * w, s.y * h); c.scale(1f, ry / rx)
            val a = Theme.alpha(s.color, alpha)
            q.shader = RadialGradient(0f, 0f, rx, intArrayOf(a, Theme.alpha(a, .55f), Theme.alpha(a, 0f)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, rx, q); q.shader = null; c.restore()
        }
    }

    // ── 판 ──
    fun panel(c: Canvas, box: RectF, radius: Float, look: Look = Look.RAISED, color: Int? = null) {
        val rad = min(radius, min(box.width(), box.height()) / 2)
        if (box.width() < 1 || box.height() < 1) return
        if (p.soft3d) softPanel(c, box, rad, look, color ?: if (look == Look.PRESSED || look == Look.FLAT) p.tile else p.panel)
        else glassPanel(c, box, rad, look, color ?: if (look == Look.RAISED) p.panel else p.tile)
    }

    /** 위젯 바탕. 테마를 입혔으면 그 테마의 바탕빛을 통째로 비치게 깐다 */
    fun body(c: Canvas, box: RectF, radius: Float) {
        if (p.raised) return panel(c, box, radius, Look.BUTTON, p.panel)
        if (!p.tinted) return glassPanel(c, box, min(radius, min(box.width(), box.height()) / 2), Look.FLAT, p.panel)
        val rad = min(radius, min(box.width(), box.height()) / 2); if (box.width() < 1 || box.height() < 1) return
        if (p.glass > 0f) {
            val n = c.saveLayerAlpha(box, (p.glass * 255).toInt())
            c.clipPath(Path().apply { addRoundRect(box, rad, rad, Path.Direction.CW) }); c.translate(box.left, box.top); sky(c, box.width(), box.height())
            c.restoreToCount(n)
        }
        rim(c, box, rad, minOf(1f, .25f + p.glass) * .8f)
    }

    private fun softPanel(c: Canvas, box: RectF, rad: Float, look: Look, color: Int) {
        if (look == Look.FLAT) { c.drawRoundRect(box, rad, rad, fill(color)); return }
        val (off, blur) = when (look) { Look.RAISED -> 6f * depth to 12f * depth; Look.BUTTON -> 3.2f * depth to 6.4f * depth; else -> 2.5f to 5f }
        Nine.draw(c, box, rad, d, look.name + p.style + p.dark + color + p.hi + p.lo + depth, if (look == Look.PRESSED) 0f else dp(off + blur * 1.6f), if (look == Look.PRESSED) dp(off + blur * 1.8f) else 0f) { k, b, rr ->
            val q = Paint(Paint.ANTI_ALIAS_FLAG)
            if (look != Look.PRESSED) {
                q.color = color
                q.setShadowLayer(dp(blur), dp(off), dp(off), p.lo); k.drawRoundRect(b, rr, rr, q)
                q.setShadowLayer(dp(blur), -dp(off), -dp(off), p.hi); k.drawRoundRect(b, rr, rr, q)
                q.clearShadowLayer(); k.drawRoundRect(b, rr, rr, q)
                // 빛을 받는 위쪽 모서리
                q.style = Paint.Style.STROKE; q.strokeWidth = dp(1f)
                q.shader = LinearGradient(b.left, b.top, b.right, b.bottom, Theme.alpha(p.hi, if (p.dark) .5f else .95f), Theme.alpha(p.hi, 0f), Shader.TileMode.CLAMP)
                val i = dp(.5f); k.drawRoundRect(b.left + i, b.top + i, b.right - i, b.bottom - i, rr - i, rr - i, q)
            } else {
                q.color = color; k.drawRoundRect(b, rr, rr, q)
                val n = k.saveLayer(null, null)
                val ring = Path().apply { fillType = Path.FillType.EVEN_ODD; addRect(b.left - dp(60), b.top - dp(60), b.right + dp(60), b.bottom + dp(60), Path.Direction.CW); addRoundRect(b, rr, rr, Path.Direction.CW) }
                q.color = Color.BLACK
                q.setShadowLayer(dp(blur), dp(off), dp(off), p.lo); k.drawPath(ring, q)
                q.setShadowLayer(dp(blur), -dp(off), -dp(off), p.hi); k.drawPath(ring, q)
                q.clearShadowLayer()
                q.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); k.drawPath(ring, q); q.xfermode = null
                k.restoreToCount(n)
            }
        }
    }

    private fun glassPanel(c: Canvas, box: RectF, rad: Float, look: Look, color: Int) {
        if (look == Look.RAISED || look == Look.BUTTON) {
            val (off, blur) = if (look == Look.RAISED) 8f * depth to 16f * depth else 3f * depth to 7f * depth
            // 비치는 판 아래로 그림자가 비쳐 탁해지지 않게 안쪽은 비운다
            Nine.draw(c, box, rad, d, "g" + look.name + p.lo + depth, dp(off + blur * 1.3f), 0f) { k, b, rr ->
                val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = Color.BLACK
                q.setShadowLayer(dp(blur), 0f, dp(off), p.lo); k.drawRoundRect(b, rr, rr, q); q.clearShadowLayer()
                q.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); k.drawRoundRect(b, rr, rr, q)
            }
        }
        val q = fill(color)
        if (look == Look.RAISED) {
            q.shader = LinearGradient(box.left, box.top, box.right, box.bottom, Theme.mix(color, Theme.alpha(Color.WHITE, (color ushr 24) / 255f), if (p.dark) .10f else .25f), color, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(box, rad, rad, q); q.shader = null
        rim(c, box, rad, if (look == Look.PRESSED) .45f else if (look == Look.FLAT) .6f else 1f)
    }

    /** 왼쪽 위에서 빛을 받는 유리 테두리 */
    private fun rim(c: Canvas, box: RectF, rad: Float, a: Float) {
        if (a <= 0f || box.width() < 2) return
        val w = dp(1f); val i = w / 2
        val q = stroke(p.edge, w)
        q.shader = LinearGradient(box.left, box.top, box.right, box.bottom, intArrayOf(Theme.alpha(p.edge, a), Theme.alpha(p.edge, a * .35f), Theme.alpha(p.edge, a * .8f)), null, Shader.TileMode.CLAMP)
        r.set(box.left + i, box.top + i, box.right - i, box.bottom - i); c.drawRoundRect(r, rad - i, rad - i, q); q.shader = null
    }

    /** 강조색 단추 */
    fun primary(c: Canvas, box: RectF, radius: Float, shadow: Boolean = true) {
        val rad = min(radius, min(box.width(), box.height()) / 2)
        if (shadow) Nine.draw(c, box, rad, d, "p" + p.pri + p.lo + depth, dp(16f * depth), 0f) { k, b, rr ->
            val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = p.pri
            q.setShadowLayer(dp(8f * depth), 0f, dp(4f * depth), Theme.alpha(if (p.soft3d) p.pri else p.lo, if (p.soft3d) .55f else .8f)); k.drawRoundRect(b, rr, rr, q)
        }
        val q = fill(p.pri)
        if (p.pri != p.pri2) q.shader = LinearGradient(box.left, box.top, box.right, box.bottom, p.pri, Theme.mix(p.pri, p.pri2, .55f), Shader.TileMode.CLAMP)
        c.drawRoundRect(box, rad, rad, q); q.shader = null
    }

    /** 완료 동그라미 */
    fun check(c: Canvas, cx: Float, cy: Float, size: Float, k: CatInk, on: Boolean) {
        val h = size / 2; r.set(cx - h, cy - h, cx + h, cy + h)
        if (on) { c.drawCircle(cx, cy, h, fill(k.solid)); icon(c, kr.nago.calendar.R.drawable.ic_check, cx, cy, size * .62f, k.onSolid) }
        else if (p.soft3d) { panel(c, r, h, Look.PRESSED); c.drawCircle(cx, cy, h - dp(1f), stroke(k.solid, dp(1.8f))) }
        else { c.drawCircle(cx, cy, h, fill(if (p.clear) Theme.alpha(k.solid, .22f) else k.tint)); c.drawCircle(cx, cy, h - dp(1f), stroke(k.solid, dp(2f))) }
    }

    /** 진행 막대 */
    fun bar(c: Canvas, box: RectF, frac: Float, from: Int = p.pri, to: Int = p.pri2) {
        val h = box.height() / 2
        panel(c, box, h, if (p.soft3d) Look.PRESSED else Look.FLAT)
        if (frac <= 0f) return
        val w = (box.width() * frac.coerceAtMost(1f)).coerceAtLeast(box.height())
        val q = fill(from); q.shader = LinearGradient(box.left, 0f, box.left + w, 0f, from, to, Shader.TileMode.CLAMP)
        c.drawRoundRect(box.left, box.top, box.left + w, box.bottom, h, h, q); q.shader = null
    }

    /** 도넛 */
    fun ring(c: Canvas, cx: Float, cy: Float, radius: Float, w: Float, frac: Float, from: Int, to: Int) {
        val out = radius + w / 2
        if (p.soft3d) { r.set(cx - out - dp(4f), cy - out - dp(4f), cx + out + dp(4f), cy + out + dp(4f)); panel(c, r, r.width(), Look.BUTTON) }
        c.drawCircle(cx, cy, radius, stroke(if (p.soft3d) p.tile else p.line, w))
        if (frac <= 0f) return
        val q = stroke(from, w); q.shader = LinearGradient(cx - out, cy + out, cx + out, cy - out, from, to, Shader.TileMode.CLAMP)
        r.set(cx - radius, cy - radius, cx + radius, cy + radius); c.drawArc(r, -90f, 360f * frac.coerceAtMost(1f), false, q); q.shader = null
    }

    fun bitmap(w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap = Bitmap.createBitmap(maxOf(1, w), maxOf(1, h), Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
}

/** 그림자 있는 판을 작은 그림으로 만들어 두고 아홉 조각으로 늘려 그린다. 소프트웨어 캔버스에서 한 번만 흐리므로 빠르다 */
private object Nine {
    private class Tile(val b: Bitmap, val core: Int, val pad: Int)
    private val cache = object : LruCache<String, Tile>(12 * 1024 * 1024) { override fun sizeOf(k: String, v: Tile) = v.b.byteCount }
    private val q = ThreadLocal.withInitial { Paint(Paint.FILTER_BITMAP_FLAG) }

    /** [pad] 판 밖으로 번지는 폭, [inner] 판 안으로 번지는 폭 */
    fun draw(c: Canvas, box: RectF, rad: Float, d: Float, key: String, pad: Float, inner: Float, paint: (Canvas, RectF, Float) -> Unit) {
        val pd = ceil(pad).toInt(); val core = ceil(maxOf(rad, inner) + 1).toInt()
        val pq = q.get()!!
        if (box.width() < core * 2 + 2 || box.height() < core * 2 + 2) {
            // 조각으로 나누기에 작은 판은 그 크기 그대로
            val w = ceil(box.width()).toInt(); val h = ceil(box.height()).toInt()
            val t = tile("$key|$d|$rad|$w|$h", w, h, 0, pd, rad, paint)
            c.drawBitmap(t.b, null, RectF(box.left - pd, box.top - pd, box.right + pd, box.bottom + pd), pq); return
        }
        val n = core * 2 + 2
        val t = tile("$key|$d|$rad", n, n, core, pd, rad, paint)
        val e = core + pd; val all = t.b.width
        val sx = intArrayOf(0, e, all - e, all)
        val dx = floatArrayOf(box.left - pd, box.left + core, box.right - core, box.right + pd)
        val dy = floatArrayOf(box.top - pd, box.top + core, box.bottom - core, box.bottom + pd)
        // 조각 사이에 실금이 생기지 않게 경계는 정수 픽셀로
        for (i in 0..3) { dx[i] = Math.round(dx[i]).toFloat(); dy[i] = Math.round(dy[i]).toFloat() }
        val s = Rect(); val o = RectF()
        for (y in 0..2) for (x in 0..2) {
            if (dx[x + 1] <= dx[x] || dy[y + 1] <= dy[y]) continue
            s.set(sx[x], sx[y], sx[x + 1], sx[y + 1]); o.set(dx[x], dy[y], dx[x + 1], dy[y + 1]); c.drawBitmap(t.b, s, o, pq)
        }
    }

    private fun tile(key: String, w: Int, h: Int, core: Int, pd: Int, rad: Float, paint: (Canvas, RectF, Float) -> Unit): Tile {
        synchronized(cache) { cache.get(key) }?.let { return it }
        val b = Bitmap.createBitmap(w + pd * 2, h + pd * 2, Bitmap.Config.ARGB_8888)
        paint(Canvas(b), RectF(pd.toFloat(), pd.toFloat(), (pd + w).toFloat(), (pd + h).toFloat()), rad)
        return Tile(b, core, pd).also { synchronized(cache) { cache.put(key, it) } }
    }
}
