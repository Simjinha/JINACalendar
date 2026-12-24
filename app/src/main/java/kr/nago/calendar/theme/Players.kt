package kr.nago.calendar.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.cos
import kotlin.math.sin

/** 플레이어 그림에 필요한 것. [playing]이 null이면 재생 중인지 알 수 없다. [at]은 얼마나 들었는지(0~1) */
class MusicNow(val title: String, val sub: String, val art: Bitmap?, val cover: Int, val playing: Boolean?, val volume: Float = 0f, val at: Float = .3f) {
    val tone by lazy { if (art != null) Covers.tone(art) else Covers.tone(cover) }
}

/** 카세트와 LP. 위젯과 앱 화면이 함께 쓴다. 단위는 px */
object Players {
    /** 카세트의 가로세로 비 */
    const val TAPE = 1.56f
    /** 라벨 종이와 그 위의 글자. 위젯이 어떤 배경에 있어도 늘 읽힌다 */
    const val PAPER = 0xFFFAF7F0.toInt()
    const val INK = 0xFF1C1E25.toInt()
    const val INK2 = 0xFF565963.toInt()

    private fun round(b: RectF, r: Float) = Path().apply { addRoundRect(b, r, r, Path.Direction.CW) }

    /** 커버의 가운데를 잘라 [r]을 채운다 */
    fun art(c: Canvas, pen: Pen, r: RectF, n: MusicNow) {
        val b = n.art ?: return Covers.paint(c, r, n.cover)
        val k = minOf(b.width / r.width(), b.height / r.height()); val sw = r.width() * k; val sh = r.height() * k
        c.drawBitmap(b, Rect(((b.width - sw) / 2).toInt(), ((b.height - sh) / 2).toInt(), ((b.width + sw) / 2).toInt(), ((b.height + sh) / 2).toInt()), r, pen.fill(-1))
    }

    // ── 카세트 ──

    /** 카세트 라벨: 위에는 적는 칸, 아래에는 커버와 릴이 보이는 창. [ts]가 0이면 글자 대신 줄만 긋는다. 창의 자리를 돌려준다 */
    fun label(c: Canvas, pen: Pen, b: RectF, rad: Float, n: MusicNow, head: Float, ts: Float = 0f, ss: Float = 0f, lift: Boolean = true): RectF {
        val q = pen.fill(PAPER); if (lift) q.setShadowLayer(pen.dp(6f), 0f, pen.dp(2f), if (pen.p.dark) 0x66000000 else 0x29303844); c.drawRoundRect(b, rad, rad, q); q.clearShadowLayer()
        val band = RectF(b.left, b.top + head, b.right, b.bottom)
        c.save(); c.clipPath(round(b, rad)); art(c, pen, band, n); c.restore()
        val y = b.top + head / 2; val deep = n.tone.deep
        if (ts > 0f) {
            val k = head * .27f; val x = b.left + maxOf(rad * .55f, head * .2f) + k; val end = b.right - maxOf(rad * .7f, head * .3f)
            c.drawCircle(x, y, k, pen.fill(deep)); pen.text(c, "A", x, y, k * 1.12f, Fonts.TITLE, PAPER, Paint.Align.CENTER)
            val tx = x + k + head * .22f; val side = b.width() > head * 6f
            val used = if (side) pen.text(c, "C-60", end, y, ss * .95f, Fonts.TITLE, INK2, Paint.Align.RIGHT) + head * .3f else 0f
            val latin = n.title.all { it.code < 0x250 }
            pen.text(c, n.title, tx, y - ss * .62f, if (latin) ts * 1.05f else ts, if (latin) Fonts.TITLE else 700, INK, max = end - used - tx); pen.text(c, n.sub, tx, y + ts * .62f, ss, 500, INK2, max = end - used - tx)
        } else {
            val x = b.left + b.width() * .07f; val k = head * .2f; c.drawCircle(x + k, y, k, pen.fill(deep))
            c.drawLine(x + k * 3.4f, y, b.right - b.width() * .08f, y, pen.stroke(Theme.alpha(INK, .22f), maxOf(1f, head * .07f)))
        }
        val wh = minOf(band.height() * .62f, b.width() * .30f); val ww = minOf(b.width() * .62f, wh * 4.2f)
        val win = RectF(b.centerX() - ww / 2, band.centerY() - wh / 2, b.centerX() + ww / 2, band.centerY() + wh / 2)
        c.drawRoundRect(win, wh / 2, wh / 2, pen.fill(Theme.alpha(Theme.mix(deep, Color.BLACK, .35f), .78f)))
        return win
    }

    /** 창 안의 테이프와 릴. 돌아가는 동안 이것만 다시 그린다 */
    fun reels(c: Canvas, pen: Pen, win: RectF, at: Float, angle: Float = 14f) {
        val h = win.height(); val hub = h * .29f; val far = win.width() / 2 - h * .5f; val lw = maxOf(1f, h * .025f)
        c.save(); c.clipPath(round(win, h / 2))
        val span = 2 * far - hub * 2; for ((s, k) in listOf(-1 to 1 - at, 1 to at)) { // 왼쪽 릴에서 오른쪽 릴로 감긴다
            val x = win.centerX() + s * far; val r = hub * 1.25f + (minOf(span, h * 1.5f) - hub * .55f).coerceAtLeast(hub * .3f) * k
            c.drawCircle(x, win.centerY(), r, pen.fill(0xFF17151A.toInt())); c.drawCircle(x, win.centerY(), r, pen.stroke(0x38FFFFFF, lw))
        }
        for (s in listOf(-1, 1)) {
            val x = win.centerX() + s * far; val y = win.centerY()
            c.drawCircle(x, y, hub, pen.fill(PAPER)); c.drawCircle(x, y, hub * .62f, pen.fill(0xFF26242A.toInt()))
            val w = hub * .19f; for (i in 0..5) { val a = Math.toRadians(angle * 1.0 + i * 60); val dx = cos(a).toFloat(); val dy = sin(a).toFloat(); c.drawLine(x + dx * hub * .66f, y + dy * hub * .66f, x + dx * hub * .38f, y + dy * hub * .38f, pen.stroke(PAPER, w)) }
        }
        c.restore()
        val i = lw / 2; c.drawRoundRect(win.left + i, win.top + i, win.right - i, win.bottom - i, h / 2, h / 2, pen.stroke(0x47FFFFFF, lw))
    }

    /** 카세트 한 개 */
    fun tape(c: Canvas, pen: Pen, b: RectF, n: MusicNow) {
        val p = pen.p; val w = b.width(); val h = b.height(); val rad = h * .115f; val tint = if (p.tinted && !p.plain) p.pri else n.tone.main
        val top = if (p.dark) Theme.mix(0xFF565A63.toInt(), tint, .22f) else Theme.mix(-1, tint, .16f); val low = if (p.dark) Theme.mix(0xFF34373E.toInt(), tint, .18f) else Theme.mix(0xFFE6E8ED.toInt(), tint, .26f)
        val q = pen.fill(low); q.setShadowLayer(h * .10f, 0f, h * .045f, if (p.dark) 0x80000000.toInt() else 0x40303844); c.drawRoundRect(b, rad, rad, q); q.clearShadowLayer()
        q.shader = LinearGradient(0f, b.top, 0f, b.bottom, top, low, Shader.TileMode.CLAMP); c.drawRoundRect(b, rad, rad, q); q.shader = null
        val lw = maxOf(1f, h * .012f); val dent = if (p.dark) 0x40000000 else 0x1A20242C
        // 테이프가 드러나는 아래쪽 사다리꼴
        c.drawPath(Path().apply { moveTo(b.left + w * .20f, b.bottom); lineTo(b.left + w * .235f, b.top + h * .815f); lineTo(b.right - w * .235f, b.top + h * .815f); lineTo(b.right - w * .20f, b.bottom); close() }, pen.fill(dent))
        for (x in listOf(.33f, .43f, .57f, .67f)) c.drawCircle(b.left + w * x, b.top + h * .91f, h * if (x < .4f || x > .6f) .026f else .019f, pen.fill(if (p.dark) 0x8C000000.toInt() else 0x4020242C))
        for (x in listOf(.045f, .955f)) for (y in listOf(.075f, .925f)) c.drawCircle(b.left + w * x, b.top + h * y, h * .021f, pen.fill(if (p.dark) 0x73000000 else 0x3320242C))
        val l = RectF(b.left + w * .085f, b.top + h * .10f, b.right - w * .085f, b.top + h * .745f); reels(c, pen, label(c, pen, l, h * .065f, n, l.height() * .23f), n.at)
        c.drawRoundRect(b.left + lw / 2, b.top + lw / 2, b.right - lw / 2, b.bottom - lw / 2, rad, rad, pen.stroke(Theme.alpha(-1, if (p.dark) .22f else .85f), lw))
    }

    // ── LP ──

    /** 판. 테마를 입히면 비치는 컬러 바이닐, 아니면 커버 빛이 도는 검은 판 */
    fun disc(c: Canvas, pen: Pen, x: Float, y: Float, r: Float, n: MusicNow) {
        val p = pen.p; val color = if (p.tinted && !p.plain) p.pri else 0; val glow = n.tone.main; val base = if (color != 0) Theme.mix(color, if (p.dark) Color.BLACK else -1, .10f) else 0xFF17181C.toInt()
        val q = pen.fill(base); q.setShadowLayer(r * .13f, 0f, r * .05f, 0x59000000); c.drawCircle(x, y, r, q); q.clearShadowLayer()
        if (color != 0) { q.shader = RadialGradient(x, y, r, intArrayOf(Theme.mix(color, Color.BLACK, .22f), Theme.mix(color, -1, .20f), Theme.mix(color, Color.BLACK, .06f)), floatArrayOf(.40f, .74f, 1f), Shader.TileMode.CLAMP); c.drawCircle(x, y, r, q); q.shader = null }
        val hi = if (color != 0) 0x73FFFFFF else Theme.alpha(Theme.mix(glow, -1, .25f), .46f); q.color = Color.BLACK
        q.shader = SweepGradient(x, y, intArrayOf(0, hi, 0, 0, Theme.alpha(hi, .75f), 0, 0), floatArrayOf(.03f, .125f, .22f, .53f, .625f, .72f, 1f)); c.drawCircle(x, y, r, q); q.shader = null
        val line = pen.stroke(if (color != 0) 0x1F20242C else 0x17FFFFFF, maxOf(1f, r * .008f)); var g = r * .58f; while (g < r * .97f) { c.drawCircle(x, y, g, line); g += r * .075f }
        val l = r * .47f; c.save(); c.clipPath(Path().apply { addCircle(x, y, l, Path.Direction.CW) }); art(c, pen, RectF(x - l, y - l, x + l, y + l), n); c.restore()
        c.drawCircle(x, y, l, pen.stroke(0x33000000, maxOf(1f, r * .014f))); c.drawCircle(x, y, r * .055f, pen.fill(PAPER)); c.drawCircle(x, y, r * .022f, pen.fill(0xFF2A2B30.toInt()))
    }

    /** 가는 톤암. [u]는 받침 한 변이고 판의 가운데는 (u/2, u/2). [rest]면 판 밖에 내려놓는다 */
    fun arm(c: Canvas, pen: Pen, x0: Float, y0: Float, u: Float, rest: Boolean) {
        val x = x0 + u * .985f; val y = y0 + u * .235f; val s = u * .028f; val metal = if (pen.p.dark) 0xFFE3E6EB.toInt() else 0xFFFDFDFE.toInt()
        c.save(); if (rest) c.rotate(-25f, x, y)
        val way = Path().apply { moveTo(x + u * .03f, y - u * .085f); lineTo(x - u * .075f, y + u * .27f); quadTo(x - u * .105f, y + u * .365f, x - u * .21f, y + u * .395f) }
        val q = pen.stroke(metal, s); q.setShadowLayer(u * .022f, 0f, u * .014f, 0x73000000); c.drawPath(way, q); q.clearShadowLayer()
        c.drawPath(way, pen.stroke(0x2E30343C, s)); c.drawPath(way, pen.stroke(metal, s * .72f))
        val k = pen.fill(metal); k.setShadowLayer(u * .03f, 0f, u * .014f, 0x59000000); c.drawCircle(x, y, u * .066f, k); k.clearShadowLayer(); c.drawCircle(x, y, u * .026f, pen.fill(0xFF6B7079.toInt()))
        c.rotate(-17f, x - u * .25f, y + u * .405f); val hx = x - u * .255f; val hy = y + u * .403f; c.drawRoundRect(hx - u * .062f, hy - u * .030f, hx + u * .050f, hy + u * .030f, u * .022f, u * .022f, pen.fill(if (pen.p.tinted && !pen.p.plain) Theme.mix(pen.p.pri, 0xFF20242C.toInt(), .62f) else pen.p.pri)); c.restore()
    }
}
