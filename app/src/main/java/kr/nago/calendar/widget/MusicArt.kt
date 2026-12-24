package kr.nago.calendar.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kr.nago.calendar.R
import kr.nago.calendar.theme.Covers
import kr.nago.calendar.theme.Fonts
import kr.nago.calendar.theme.Pen
import kr.nago.calendar.theme.Theme
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 뮤직 위젯에서 누르는 자리 */
enum class Spot(val box: Int, val tap: Int, val label: String) {
    OPEN(R.id.sm_open, R.id.m_open, "음악 앱 열기"), DOWN(R.id.sm_down, R.id.m_down, "소리 작게"), UP(R.id.sm_up, R.id.m_up, "소리 크게"), MUTE(R.id.sm_mute, R.id.m_mute, "음소거"),
    PREV(R.id.sm_prev, R.id.m_prev, "이전 곡"), PLAY(R.id.sm_play, R.id.m_play, "재생 또는 일시정지"), HUB(R.id.sm_hub, R.id.m_hub, "재생 또는 일시정지"), NEXT(R.id.sm_next, R.id.m_next, "다음 곡"), LIST(R.id.sm_list, R.id.m_list, "음악 앱에서 목록 보기")
}

/** BAR 낮은 띠, TURN 턴테이블, STACK 단추를 아래에 둔 턴테이블, 나머지는 클릭휠: 세로로 긴 것, 네모난 것, 가로로 긴 것 */
enum class Form { BAR, TURN, STACK, TALL, SQUARE, WIDE }

/** 그림에 필요한 것. [playing]이 null이면 재생 중인지 알 수 없다 */
class MusicNow(val title: String, val sub: String, val art: Bitmap?, val cover: Int, val playing: Boolean?, val volume: Float)

/** 뮤직 위젯의 자리 계산과 그림. 그림과 누르는 칸이 같은 계산을 쓴다. 단위는 dp */
class MusicArt(private val pen: Pen, private val w: Float, private val h: Float, val form: Form, private val corner: Float) {
    private val p = pen.p
    val spots = LinkedHashMap<Spot, RectF>()
    /** 흐르는 시간을 놓을 자리 */
    var clock: RectF? = null; private set
    private val cover = RectF(); private var titleS = 14f; private var subS = 11f
    val subSize get() = subS
    private var tx = 0f; private var tw = 0f; private var titleY = 0f; private var subY = 0f; private var center = false
    private var wheelX = 0f; private var wheelY = 0f; private var wheelR = 0f; private var slider: RectF? = null
    /** 턴테이블의 크기와 왼쪽 위 자리 */
    private var deckH = h; private var deckX = 0f; private var deckY = 0f; private var dialY = h / 2
    /** 제목 자리가 좁아 가수를 빼고 제목만 적을지 */
    val brief get() = tw < 170f
    private fun dp(v: Float) = pen.dp(v)
    private fun around(x: Float, y: Float, s: Float) = RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2)

    init { when (form) { Form.BAR -> bar(); Form.TURN -> turn(); Form.STACK -> stack(); else -> wheel() } }

    private fun bar() {
        val b = minOf(38f, h - 14f); val big = minOf(46f, h - 10f); val y = h / 2; var x = w - maxOf(10f, h * .17f)
        x -= b / 2; spots[Spot.NEXT] = around(x, y, b); x -= b / 2 + 7f + big / 2; spots[Spot.PLAY] = around(x, y, big); x -= big / 2 + 7f + b / 2; spots[Spot.PREV] = around(x, y, b)
        tx = h * 1.26f; tw = x - b / 2 - 8f - tx; titleS = 14.5f; subS = 11.5f; titleY = y - 8f; subY = y + 9.5f
        spots[Spot.OPEN] = RectF(0f, 0f, maxOf(h, tx + tw), h)
    }

    private fun turn() {
        val u = minOf(h, w * .37f); val r = h / 2; deckH = u; deckY = (h - u) / 2; deckX = deckY * .6f; tx = deckX + u * 1.25f
        titleS = (h * .155f).coerceIn(13.5f, 21f); subS = (h * .115f).coerceIn(10.5f, 14f)
        val rx = w - r; var end = rx + h * .03f; var keys = listOf(Spot.PREV, Spot.PLAY, Spot.NEXT, Spot.LIST)
        // 좁으면 소리 막대와 목록을 빼고 단추를 누르기 좋은 크기로 둔다
        val dial = end - tx >= 4 * 33f + 21f; if (!dial) { end = w - h * .20f; keys = keys.take(3) }
        val room = end - tx; val n = keys.size; val side = (h * .48f).coerceIn(34f, 52f); val row = n * side + (n - 1) * 9f
        if (dial && h < 104f && room - row >= 116f) { // 아주 넓으면 제목 옆에 단추
            var x = end - row + side / 2; tw = room - row - 12f; titleY = r - 9f; subY = r + 10f
            for (s in keys) { spots[s] = around(x, r, side); x += side + 9f }
        } else {
            val gapY = (h * .055f).coerceIn(3f, 14f); val b = minOf(h * .46f, (room - (n - 1) * 7f) / n, 56f, h - 12f - titleS * 1.2f - subS * 1.2f - 2 * gapY).coerceAtLeast(26f)
            val g = ((room - n * b) / (n - 1)).coerceIn(5f, b * .42f); val all = titleS * 1.2f + b + subS * 1.2f + 2 * gapY
            var y = r - all / 2; titleY = y + titleS * .6f; y += titleS * 1.2f + gapY + b / 2; val by = y; y += b / 2 + gapY; subY = y + subS * .6f
            var x = tx + b / 2; for (s in keys) { spots[s] = around(x, by, b); x += b + g }
            tw = (if (dial) rx - 6f else end) - tx // 위쪽 글자는 소리 막대 끝에 닿기 전까지
        }
        if (dial) volume(rx, h * .375f, end + 1f, 0f, h)
        clock = RectF(tx, subY - 9f, tx + tw, subY + 9f); spots[Spot.OPEN] = RectF(0f, 0f, tx - 4f, h)
    }

    /** 위에는 판과 제목과 소리, 아래에는 단추 넉 줄 */
    private fun stack() {
        val b = minOf((h * .29f).coerceIn(38f, 60f), (w - 46f) / 4); val u = minOf(h - b - 14f, w * .46f); deckH = u; deckX = 4f; deckY = 3f; val m = 14f
        titleS = (u * .15f).coerceIn(14f, 21f); subS = (u * .11f).coerceIn(11f, 14f); val rx = w - u / 2 - 4f; val cy = deckY + u / 2
        tx = deckX + u * 1.22f; val dial = u >= 84f && rx - 4f - tx >= 84f; tw = if (dial) rx - 4f - tx else w - 14f - tx; titleY = cy - titleS * .62f; subY = cy + subS * .95f; if (dial) volume(rx, u * .375f, rx + 6f, 0f, deckY + u + 2f); dialY = cy
        val keys = listOf(Spot.PREV, Spot.PLAY, Spot.NEXT, Spot.LIST); val y = (deckY + u + h) / 2 - 1f; val g = minOf((w - 2 * m - 4 * b) / 3, b * .62f); var x = w / 2 - (4 * b + 3 * g) / 2 + b / 2
        for (s in keys) { spots[s] = around(x, y, b); x += b + g }
        clock = RectF(tx, subY - 9f, tx + tw, subY + 9f); spots[Spot.OPEN] = RectF(0f, 0f, tx + tw, deckY + u)
    }

    private fun volume(x: Float, r: Float, left: Float, top: Float, bottom: Float) {
        wheelX = x; wheelR = r; val mid = (top + bottom) / 2; spots[Spot.UP] = RectF(left, top, w, mid); spots[Spot.DOWN] = RectF(left, mid, w, bottom)
    }

    private fun wheel() {
        val m = if (minOf(w, h) < 190f) 11f else 16f; val iw = w - 2 * m; val ih = h - 2 * m
        fun put(cx: Float, cy: Float, r: Float) {
            wheelX = cx; wheelY = cy; wheelR = r; val k = r * .67f; val s = r * .62f
            spots[Spot.LIST] = around(cx, cy - k, s * 1.15f); spots[Spot.PREV] = around(cx - k, cy, s); spots[Spot.NEXT] = around(cx + k, cy, s); spots[Spot.PLAY] = around(cx, cy + k, s * 1.15f); spots[Spot.HUB] = around(cx, cy, r * .62f)
        }
        fun slide(x: Float, y: Float, width: Float) { slider = RectF(x, y - 14f, x + width, y + 14f); spots[Spot.DOWN] = RectF(x, y - 14f, x + width / 2, y + 14f); spots[Spot.UP] = RectF(x + width / 2, y - 14f, x + width, y + 14f) }
        // 아주 작으면 누르기 좋게 휠만 크게 둔다
        fun solo() = put(w / 2, h / 2, minOf(iw, ih) / 2)
        when (form) {
            Form.TALL -> {
                titleS = (w * .092f).coerceIn(14f, 23f); subS = (w * .066f).coerceIn(11f, 15f)
                val text = titleS * 1.2f + 3f + subS * 1.2f; var d = minOf(iw * .94f, maxOf(ih * .46f, 82f), 210f)
                var bar = 26f; var room = ih - d - text - bar - 18f
                if (room < 56f) { d = maxOf(minOf(d, 104f), d - (56f - room)); room = ih - d - text - bar - 18f }
                if (room < 44f) { bar = 0f; room = ih - d - text - 18f }
                val ch = minOf(room, iw).coerceAtLeast(0f); var y = m + (room - ch) / 2
                cover.set(m, y, m + iw, y + ch); y += ch + 9f; center = true; tx = m; tw = iw
                titleY = y + titleS * .6f; y += titleS * 1.2f + 3f; subY = y + subS * .6f; y += subS * 1.2f
                if (bar > 0) { slide(m, y + bar / 2 + 1f, iw); y += bar }
                put(w / 2, h - m - d / 2, d / 2)
            }
            Form.SQUARE -> {
                val cs = (h * .27f).coerceIn(42f, 116f)
                if (minOf(ih - cs - 10f, iw) < 80f) solo() else {
                cover.set(m, m, m + cs, m + cs); tx = m + cs + 12f; tw = w - m - tx
                titleS = (cs * .20f).coerceIn(13.5f, 20f); subS = (cs * .14f).coerceIn(10.5f, 14f)
                val bar = cs >= 70f; val mid = m + cs / 2 - if (bar) 13f else 0f; titleY = mid - subS * .75f; subY = mid + titleS * .72f
                if (bar) slide(tx, m + cs - 13f, tw)
                val d = minOf(ih - cs - 10f, iw, 230f); put(w / 2, h - m - (ih - cs - 10f) / 2, d / 2)
                }
            }
            else -> {
                val d = minOf(ih, iw * .56f)
                if (d < 80f) solo() else {
                put(w - m - d / 2, h / 2, d / 2)
                tx = m; tw = w - 3 * m - d; titleS = (h * .085f).coerceIn(13.5f, 20f); subS = (h * .06f).coerceIn(10.5f, 14f)
                val text = titleS * 1.2f + 2f + subS * 1.2f; var bar = 26f; var ch = ih - text - 8f - bar; if (ch < 50f) { bar = 0f; ch = ih - text - 8f }
                cover.set(m, m, m + tw, m + ch); var y = m + ch + 8f; titleY = y + titleS * .6f; y += titleS * 1.2f + 2f; subY = y + subS * .6f; y += subS * 1.2f
                if (bar > 0) slide(m, y + bar / 2, tw)
                }
            }
        }
        if (!cover.isEmpty) spots[Spot.OPEN] = RectF(cover.left, cover.top, maxOf(cover.right, if (form == Form.SQUARE) w - m else 0f), if (form == Form.SQUARE) subY + subS else cover.bottom)
    }

    // ── 그림 ──
    fun draw(c: Canvas, now: MusicNow, ticking: Boolean) {
        body(c)
        when (form) {
            Form.BAR, Form.TURN, Form.STACK -> {
                deck(c, now); words(c, now, ticking)
                for ((s, i) in listOf(Spot.PREV to R.drawable.ic_prev, Spot.PLAY to play(now), Spot.NEXT to R.drawable.ic_next, Spot.LIST to R.drawable.ic_queue)) spots[s]?.let { key(c, it, i, s == Spot.PLAY) }
                if (Spot.UP in spots) dial(c, now.volume)
            }
            else -> { sleeve(c, now); words(c, now, false); slider?.let { slide(c, it, now.volume) }; wheel(c, now) }
        }
    }

    private fun play(n: MusicNow) = when (n.playing) { true -> R.drawable.ic_pause; false -> R.drawable.ic_play; null -> R.drawable.ic_playpause }

    /** 비치는 몸체. 위에서 아래로 은은한 금속 빛 */
    private fun body(c: Canvas) {
        val m = if (p.raised) 5f else .5f; val r = RectF(dp(m), dp(m), dp(w - m), dp(h - m)); val rad = dp(when (form) { Form.TURN -> h / 2; Form.STACK -> minOf(deckH / 2, 44f); else -> corner })
        pen.body(c, r, rad); val a = (p.panel ushr 24) / 255f; val rr = minOf(rad, r.height() / 2); val q = pen.fill(-1)
        if (p.tinted && !p.plain) { // 테마를 입히면 몸체도 그 빛깔의 금속
            q.shader = LinearGradient(r.left, r.top, r.right, r.bottom, Theme.alpha(p.wash, a), Theme.alpha(p.wash, a * .6f), Shader.TileMode.CLAMP); c.drawRoundRect(r, rr, rr, q)
        }
        q.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Theme.alpha(-1, .05f + .10f * a), Theme.alpha(-1, .01f), Theme.alpha(Color.BLACK, .03f + .07f * a)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rr, rr, q); q.shader = null
    }

    private fun words(c: Canvas, n: MusicNow, ticking: Boolean) {
        if (tw < 26f) return
        val latin = n.title.all { it.code < 0x250 }; val x = dp(if (center) tx + tw / 2 else tx); val al = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        pen.text(c, n.title, x, dp(titleY), dp(if (latin) titleS * 1.06f else titleS), if (latin) Fonts.TITLE else 700, p.ink, al, dp(tw))
        if (!ticking) pen.text(c, n.sub, x, dp(subY), dp(subS), 500, p.soft, al, dp(tw))
    }

    /** 가운데를 잘라 [r]을 채운다 */
    private fun art(c: Canvas, r: RectF, n: MusicNow) {
        val b = n.art ?: return Covers.paint(c, r, n.cover)
        val k = minOf(b.width / r.width(), b.height / r.height()); val sw = r.width() * k; val sh = r.height() * k
        c.drawBitmap(b, Rect(((b.width - sw) / 2).toInt(), ((b.height - sh) / 2).toInt(), ((b.width + sw) / 2).toInt(), ((b.height + sh) / 2).toInt()), r, pen.fill(-1))
    }

    /** 턴테이블: 받침, 판, 커버로 만든 라벨, 바늘 팔 */
    private fun deck(c: Canvas, n: MusicNow) {
        c.save(); c.translate(dp(deckX), dp(deckY)); val u = dp(deckH); val cx = u * .5f; val cy = u * .5f; val r = u * .385f; val dark = p.dark
        // 받침
        val q = pen.fill(Color.BLACK); q.setShadowLayer(u * .05f, 0f, u * .02f, 0x66000000); c.drawCircle(cx, cy, r + u * .022f, q); q.clearShadowLayer()
        q.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, if (dark) 0xFF9CA0A7.toInt() else 0xFFFFFFFF.toInt(), if (dark) 0xFF4B4E54.toInt() else 0xFFB9BDC4.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, r + u * .024f, q); q.shader = null
        // 판과 홈
        q.color = 0xFF17181A.toInt(); c.drawCircle(cx, cy, r, q)
        q.shader = SweepGradient(cx, cy, intArrayOf(0, 0x3DFFFFFF, 0, 0, 0x2EFFFFFF, 0, 0), floatArrayOf(.02f, .125f, .23f, .52f, .625f, .73f, 1f)); c.drawCircle(cx, cy, r, q); q.shader = null
        val line = pen.stroke(0x14FFFFFF, maxOf(1f, u * .004f)); var g = r * .50f; while (g < r * .98f) { c.drawCircle(cx, cy, g, line); g += r * .058f }
        // 라벨
        val l = r * .43f; val box = RectF(cx - l, cy - l, cx + l, cy + l)
        c.save(); c.clipPath(Path().apply { addCircle(cx, cy, l, Path.Direction.CW) }); art(c, box, n); c.restore()
        c.drawCircle(cx, cy, l, pen.stroke(0x40000000, maxOf(1f, u * .008f))); c.drawCircle(cx, cy, r * .045f, pen.fill(if (dark) 0xFF2A2B2E.toInt() else 0xFFF4F5F6.toInt()))
        // 바늘 팔. 멈춘 것을 알 때만 판 밖에 내려놓는다
        val ax = u * .985f; val ay = u * .245f
        c.save(); if (n.playing == false) c.rotate(-27f, ax, ay)
        q.setShadowLayer(u * .03f, 0f, u * .015f, 0x59000000); q.color = Color.BLACK; q.style = Paint.Style.FILL; c.drawCircle(ax, ay, u * .098f, q); q.clearShadowLayer()
        q.shader = LinearGradient(ax - u * .08f, ay - u * .1f, ax + u * .08f, ay + u * .1f, 0xFFD9DCE1.toInt(), 0xFF7E838B.toInt(), Shader.TileMode.CLAMP); c.drawCircle(ax, ay, u * .098f, q)
        q.shader = LinearGradient(ax - u * .05f, ay - u * .06f, ax + u * .05f, ay + u * .06f, 0xFF8B9098.toInt(), 0xFFC9CDD3.toInt(), Shader.TileMode.CLAMP); c.drawCircle(ax, ay, u * .058f, q); q.shader = null
        val arm = Path().apply { moveTo(u * 1.085f, u * .10f); lineTo(u * .885f, u * .49f); quadTo(u * .835f, u * .585f, u * .70f, u * .615f) }
        c.save(); c.translate(u * .012f, u * .022f); c.drawPath(arm, pen.stroke(0x4D000000, u * .03f)); c.restore()
        c.drawPath(arm, pen.stroke(0xFF8F949C.toInt(), u * .030f)); c.drawPath(arm, pen.stroke(0xFFD8DBE0.toInt(), u * .017f))
        c.drawLine(u * 1.068f, u * .133f, u * 1.104f, u * .063f, pen.stroke(0xFF7B8088.toInt(), u * .066f)); c.drawLine(u * 1.072f, u * .121f, u * 1.098f, u * .070f, pen.stroke(0xFFC4C8CE.toInt(), u * .030f))
        c.save(); c.rotate(-13f, u * .665f, u * .625f); val hx = u * .655f; val hy = u * .628f
        c.drawRoundRect(hx - u * .055f, hy - u * .032f, hx + u * .055f, hy + u * .032f, u * .012f, u * .012f, pen.fill(0xFF6E737B.toInt())); c.drawRoundRect(hx - u * .04f, hy - u * .018f, hx + u * .04f, hy + u * .006f, u * .008f, u * .008f, pen.fill(0xFFC9CDD3.toInt())); c.restore()
        c.drawCircle(ax, ay, u * .026f, pen.fill(0xFFE4E6EA.toInt())); c.restore(); c.restore()
    }

    /** 테마를 입혔을 때 단추와 휠에 도는 강조색 */
    private fun skin(color: Int, t: Float) = if (p.tinted && !p.plain) Theme.mix(color, p.pri, t) else color

    /** 살짝 볼록한 둥근 단추 */
    private fun key(c: Canvas, b: RectF, icon: Int, main: Boolean) {
        val x = dp(b.centerX()); val y = dp(b.centerY()); val r = dp(b.width() / 2 - 2.5f); val base = if (main) p.pri else skin(if (p.dark) 0xFFB4B8BF.toInt() else 0xFFF6F7F9.toInt(), .22f)
        val q = pen.fill(base); q.setShadowLayer(r * .18f, 0f, r * .09f, if (p.dark) 0x73000000 else 0x4D20242C); c.drawCircle(x, y, r, q); q.clearShadowLayer()
        q.shader = LinearGradient(x, y - r, x, y + r, Theme.mix(base, -1, if (main) .28f else .30f), Theme.mix(base, 0xFF000000.toInt(), if (main) .07f else .13f), Shader.TileMode.CLAMP); c.drawCircle(x, y, r, q)
        q.shader = LinearGradient(x, y - r, x, y + r, base, Theme.mix(base, -1, .22f), Shader.TileMode.CLAMP); c.drawCircle(x, y, r * .86f, q); q.shader = null
        pen.icon(c, icon, x, y, r * .92f, if (main) p.onPri else 0xFF2B2E34.toInt())
    }

    /** 오른쪽 끝을 따라 도는 소리 크기. 아래에서 위로 차오른다 */
    private fun dial(c: Canvas, v: Float) {
        val x = dp(wheelX); val y = dp(dialY); val r = dp(wheelR); val box = RectF(x - r, y - r, x + r, y + r); val s = dp((wheelR * .054f).coerceIn(2.2f, 4f))
        c.drawArc(box, -90f, 180f, false, pen.stroke(Theme.alpha(if (p.dark) -1 else 0xFF17191D.toInt(), .30f), s))
        if (v > 0f) c.drawArc(box, 90f, -180f * v, false, pen.stroke(p.pri, s * 1.35f))
        val a = Math.toRadians(90.0 - 180.0 * v); val k = dp((wheelR * .2f).coerceIn(8.5f, 12f)); val kx = x + r * cos(a).toFloat(); val ky = y + r * sin(a).toFloat()
        knob(c, kx, ky, k); pen.icon(c, if (v <= 0f) R.drawable.ic_mute else R.drawable.ic_volume, kx, ky, k * 1.25f, 0xFF2B2E34.toInt())
    }

    private fun knob(c: Canvas, x: Float, y: Float, r: Float) {
        val q = pen.fill(-1); q.setShadowLayer(r * .4f, 0f, r * .18f, 0x73000000); c.drawCircle(x, y, r, q); q.clearShadowLayer()
        q.shader = LinearGradient(x, y - r, x, y + r, 0xFFFFFFFF.toInt(), 0xFFCDD1D7.toInt(), Shader.TileMode.CLAMP); c.drawCircle(x, y, r, q); q.shader = null
    }

    private fun sleeve(c: Canvas, n: MusicNow) {
        if (cover.height() < 20f) return
        val r = RectF(dp(cover.left), dp(cover.top), dp(cover.right), dp(cover.bottom)); val rad = dp((minOf(cover.width(), cover.height()) * .17f).coerceIn(9f, 20f))
        val q = pen.fill(0xFF808080.toInt()); q.setShadowLayer(dp(7f), 0f, dp(3f), if (p.dark) 0x80000000.toInt() else 0x4030343C); c.drawRoundRect(r, rad, rad, q); q.clearShadowLayer()
        c.save(); c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }); art(c, r, n); c.restore()
        r.inset(dp(.5f), dp(.5f)); c.drawRoundRect(r, rad, rad, pen.stroke(Theme.alpha(-1, .35f), dp(1f)))
    }

    private fun slide(c: Canvas, b: RectF, v: Float) {
        val y = dp(b.centerY()); val i = dp(13f); val l = dp(b.left) + i * 1.5f; val r = dp(b.right) - i * 1.5f; val s = dp(3f)
        pen.icon(c, R.drawable.ic_quiet, dp(b.left) + i / 2, y, i, p.soft); pen.icon(c, R.drawable.ic_volume, dp(b.right) - i / 2, y, i, p.soft)
        c.drawLine(l, y, r, y, pen.stroke(Theme.alpha(if (p.dark) -1 else 0xFF17191D.toInt(), .24f), s)); val x = l + (r - l) * v
        if (v > 0f) c.drawLine(l, y, x, y, pen.stroke(p.pri, s * 1.25f)); knob(c, x, y, dp(6.5f))
    }

    private fun wheel(c: Canvas, n: MusicNow) {
        val x = dp(wheelX); val y = dp(wheelY); val r = dp(wheelR) - dp(3f); val dark = p.dark
        val a = skin(if (dark) 0xFF43464B.toInt() else -1, if (dark) .16f else .10f); val b = skin(if (dark) 0xFF1D1E21.toInt() else 0xFFE6E8EB.toInt(), if (dark) .10f else .34f)
        val q = pen.fill(a); q.setShadowLayer(dp(8f), 0f, dp(3f), if (dark) 0x8C000000.toInt() else 0x4030343C); c.drawCircle(x, y, r, q); q.clearShadowLayer()
        q.shader = LinearGradient(x - r * .6f, y - r, x + r * .6f, y + r, a, b, Shader.TileMode.CLAMP); c.drawCircle(x, y, r, q); q.shader = null
        c.drawCircle(x, y, r - dp(.5f), pen.stroke(Theme.alpha(-1, if (dark) .16f else .9f), dp(1f)))
        // 가운데 단추는 강조색
        val h0 = r * .345f; c.drawCircle(x, y, h0 + dp(1.5f), pen.fill(if (dark) 0x59000000 else 0x1F30343C))
        val k = pen.fill(p.pri); k.shader = LinearGradient(x, y - h0, x, y + h0, Theme.mix(p.pri, 0xFF000000.toInt(), .06f), Theme.mix(p.pri, -1, .30f), Shader.TileMode.CLAMP); c.drawCircle(x, y, h0, k); k.shader = null
        val ink = if (dark) 0xFFECEEF1.toInt() else 0xFF565A62.toInt(); val o = r * .67f; val s = r * .27f; val halo = pen.halo; pen.halo = 0
        pen.text(c, "MENU", x, y - o, r * .165f, Fonts.TITLE, ink, Paint.Align.CENTER); pen.halo = halo
        pen.icon(c, R.drawable.ic_prev, x - o, y, s, ink); pen.icon(c, R.drawable.ic_next, x + o, y, s, ink); pen.icon(c, play(n), x, y + o, s * 1.05f, ink)
    }

    companion object {
        /** 크기에 어울리는 모양. [wheel]은 클릭휠 위젯인지 */
        fun form(wheel: Boolean, w: Float, h: Float): Form = when {
            h < 76f -> Form.BAR
            w / h >= 2.25f -> Form.TURN
            !wheel && w / h >= 1.25f -> Form.STACK
            h / w >= 1.32f -> Form.TALL
            h / w >= .82f -> Form.SQUARE
            else -> Form.WIDE
        }
    }
}
