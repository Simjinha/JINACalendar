package kr.nago.calendar.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kr.nago.calendar.R
import kr.nago.calendar.theme.Fonts
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.MusicNow
import kr.nago.calendar.theme.Pen
import kr.nago.calendar.theme.Players
import kr.nago.calendar.theme.Theme
import kotlin.math.cos
import kotlin.math.sin

/** 뮤직 위젯에서 누르는 자리 */
enum class Spot(val box: Int, val tap: Int, val label: String) {
    OPEN(R.id.sm_open, R.id.m_open, "음악 앱 열기"), DOWN(R.id.sm_down, R.id.m_down, "소리 작게"), UP(R.id.sm_up, R.id.m_up, "소리 크게"), MUTE(R.id.sm_mute, R.id.m_mute, "음소거"),
    PREV(R.id.sm_prev, R.id.m_prev, "이전 곡"), PLAY(R.id.sm_play, R.id.m_play, "재생 또는 일시정지"), HUB(R.id.sm_hub, R.id.m_hub, "재생 또는 일시정지"), NEXT(R.id.sm_next, R.id.m_next, "다음 곡"), LIST(R.id.sm_list, R.id.m_list, "음악 앱에서 목록 보기")
}

/** 플레이어의 모양 */
enum class Skin(val key: String, val label: String) {
    LP("lp", "턴테이블"), TAPE("tape", "카세트"), WHEEL("wheel", "클릭휠");
    companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } }
}

/** BAR 낮은 띠, ROW 왼쪽에 판이나 카세트가 있는 한 줄, STACK 단추를 아래에 둔 턴테이블, HERO 그림을 위에 크게, DECK 위젯 전체가 카세트, POD 화면 아래 클릭휠, WIDE 화면 옆 클릭휠 */
enum class Form { BAR, ROW, STACK, HERO, DECK, POD, WIDE }

/** 뮤직 위젯의 자리 계산과 그림. 그림과 누르는 칸이 같은 계산을 쓴다. 단위는 dp */
class MusicArt(private val pen: Pen, private val skin: Skin, private val w: Float, private val h: Float, val form: Form, private val corner: Float) {
    private val p = pen.p
    private val tape = skin == Skin.TAPE
    val spots = LinkedHashMap<Spot, RectF>()
    /** 흐르는 시간을 놓을 자리 */
    var clock: RectF? = null; private set
    /** 카세트, 라벨, 클릭휠의 화면이 놓이는 자리 */
    private val cover = RectF(); private var titleS = 14f; private var subS = 11f; private var head = 0f
    val subSize get() = subS
    private var tx = 0f; private var tw = 0f; private var titleY = 0f; private var subY = 0f; private var center = false
    private var wheelX = 0f; private var wheelY = 0f; private var wheelR = 0f; private var slider: RectF? = null
    /** 턴테이블의 크기와 왼쪽 위 자리 */
    private var bare = false
    private var deckH = h; private var deckX = 0f; private var deckY = 0f; private var dialY = h / 2
    /** 제목 자리가 좁아 가수를 빼고 제목만 적을지 */
    val brief get() = tw < 170f
    private fun dp(v: Float) = pen.dp(v)
    private fun dp(r: RectF) = RectF(dp(r.left), dp(r.top), dp(r.right), dp(r.bottom))
    private fun around(x: Float, y: Float, s: Float) = RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2)

    init { when (form) { Form.BAR -> bar(); Form.ROW -> row(); Form.STACK -> stack(); Form.HERO -> hero(); Form.DECK -> deck(); else -> wheel() } }

    /** 단추 한 줄. 재생은 자리가 되면 [wide]배로 넓은 알약. [from]은 왼쪽 끝, null이면 가운데 맞춤. 줄의 폭을 돌려준다 */
    private fun keys(list: List<Spot>, b: Float, room: Float, y: Float, from: Float? = null, wide: Float = 1.55f, least: Float = 6f, most: Float = b * .30f): Float {
        val n = list.size; val pw = minOf(b * wide, room - (n - 1) * (b + least)).coerceAtLeast(b); val g = if (n < 2) 0f else ((room - pw - (n - 1) * b) / (n - 1)).coerceIn(minOf(least, 4f), maxOf(least, most))
        val all = pw + (n - 1) * (b + g); var x = from ?: ((w - all) / 2)
        for (s in list) { val k = if (s == Spot.PLAY) pw else b; spots[s] = RectF(x, y - b / 2, x + k, y + b / 2); x += k + g }
        return all
    }

    private fun bar() {
        val m = maxOf(10f, h * .17f); val b = minOf(if (tape) 36f else 38f, h - 14f, (w - 2 * m - 12f) / 3); val th = minOf(h, 76f) * .70f; val left = if (tape) (h - th) / 2 + th * Players.TAPE + 11f else h * 1.26f
        bare = w - m - 3 * b - 12f - left < 8f // 그림까지 놓을 자리가 없으면 단추만
        val room = if (bare) w - 2 * m else minOf(if (tape) 3.35f * b + 10f else 3.7f * b + 14f, w - m - left).coerceAtLeast(3 * b + 10f); val used = keys(listOf(Spot.PREV, Spot.PLAY, Spot.NEXT), b, room, h / 2, 0f, least = 5f, most = 7f)
        val x = if (bare) (w - used) / 2 else w - m - used; for (r in spots.values) r.offset(x, 0f); if (bare) { tw = 0f; return }
        if (tape) { val i = (h - th) / 2; cover.set(i + 1f, i, i + 1f + th * Players.TAPE, i + th) }
        tx = left; tw = x - 8f - tx; titleS = 14.5f; subS = if (tape) 11f else 11.5f; titleY = h / 2 - 8f; subY = h / 2 + 9.5f
        spots[Spot.OPEN] = RectF(0f, 0f, x - 3f, h)
    }

    private fun row() {
        val r = h / 2; val small = listOf(Spot.PREV, Spot.PLAY, Spot.NEXT); titleS = (h * .165f).coerceIn(13.5f, 21f); subS = (h * .118f).coerceIn(10.5f, 14f)
        val rx = w - r; var end: Float; var list = small; var dial = false
        if (tape) {
            val cw = minOf(h * .76f * Players.TAPE, w * .37f); val ch = cw / Players.TAPE; val x = ((h - ch) / 2).coerceAtMost(14f); cover.set(x, r - ch / 2, x + cw, r + ch / 2); tx = cover.right + (h * .15f).coerceIn(10f, 18f); end = w - maxOf(12f, h * .13f)
            if (end - tx >= 5 * 30f + 34f) list = listOf(Spot.DOWN) + small + Spot.UP
        } else {
            val u = minOf(h, w * .37f); deckH = u; deckY = (h - u) / 2; deckX = deckY * .6f; tx = deckX + u * 1.25f; end = rx + h * .03f
            // 좁으면 소리 막대와 목록을 빼고 단추를 누르기 좋은 크기로 둔다
            dial = end - tx >= 4 * 33f + 36f; if (dial) list = small + Spot.LIST else end = w - h * .20f
        }
        val room = end - tx; val side = (h * .48f).coerceIn(34f, 52f); fun need(n: Int) = n * side + side * .55f + (n - 1) * 8f
        if (list.size == 5 && h < 104f && room - need(5) < 116f && room - need(3) >= 116f) list = small // 제목 옆에 놓을 수 있으면 소리 단추는 뺀다
        val n = list.size; val need = need(n)
        if (h < 104f && room - need >= 116f) { // 아주 넓으면 제목 옆에 단추
            val used = keys(list, side, need, r, end - need, least = 8f); tw = room - used - 12f; titleY = r - titleS * .62f; subY = r + subS * .95f
        } else {
            val text = titleS * 1.2f + subS * 1.25f; val gap = (h * .06f).coerceIn(3f, 16f); val b = minOf(h * .42f, if (n == 5) (room - 16f) / 5.15f else (room - (n - 1) * 5f) / (n + .5f), 54f, h - 12f - text - gap).coerceAtLeast(24.5f)
            val y = r - (text + gap + b) / 2; titleY = y + titleS * .6f; subY = y + titleS * 1.2f + subS * .62f; keys(list, b, room, y + text + gap + b / 2, tx)
            tw = (if (dial) rx - 6f else end) - tx // 위쪽 글자는 소리 막대 끝에 닿기 전까지
        }
        if (dial) volume(rx, h * .375f, end + 1f, 0f, h)
        clock = RectF(tx, subY - 9f, tx + tw, subY + 9f); spots[Spot.OPEN] = RectF(0f, 0f, tx - 4f, h)
    }

    /** 위에는 판과 제목과 소리, 아래에는 단추 한 줄 */
    private fun stack() {
        val b = minOf((h * .28f).coerceIn(38f, 58f), (w - 58f) / 4.5f); val u = minOf(h - b - 14f, w * .46f); deckH = u; deckX = 4f; deckY = 3f
        titleS = (u * .15f).coerceIn(14f, 21f); subS = (u * .11f).coerceIn(11f, 14f); val rx = w - u / 2 - 4f; val cy = deckY + u / 2
        tx = deckX + u * 1.22f; val dial = u >= 84f && rx - 4f - tx >= 84f; tw = if (dial) rx - 4f - tx else w - 14f - tx; titleY = cy - titleS * .62f; subY = cy + subS * .95f; if (dial) volume(rx, u * .375f, rx + 6f, 0f, deckY + u + 2f); dialY = cy
        keys(listOf(Spot.PREV, Spot.PLAY, Spot.NEXT, Spot.LIST), b, w - 28f, (deckY + u + h) / 2 - 1f, most = b * .42f)
        clock = RectF(tx, subY - 9f, tx + tw, subY + 9f); spots[Spot.OPEN] = RectF(0f, 0f, tx + tw, deckY + u)
    }

    /** 그림을 위에 크게 두고 아래로 제목, 소리, 단추 */
    private fun hero() {
        val m = if (minOf(w, h) < 190f) 12f else 16f; val iw = w - 2 * m; val b = minOf((h * .155f).coerceIn(34f, 56f), (iw - 12f) / 3.3f); keys(listOf(Spot.PREV, Spot.PLAY, Spot.NEXT), b, iw, h - m - b / 2 + 1f, most = b * .4f)
        titleS = (w * .092f).coerceIn(14f, 22f); subS = (w * .066f).coerceIn(11f, 14.5f); val text = titleS * 1.2f + 2f + subS * 1.2f; val ratio = if (tape) Players.TAPE else 1.38f
        val free = h - 2 * m - b - 10f; val full = iw / ratio; val words = free - text - 8f >= minOf(full, 62f); val bar = words && free - text - 8f - 36f >= minOf(full, 84f)
        val room = free - (if (words) text + 8f else 0f) - if (bar) 36f else 0f; val ch = minOf(room, full); val cw = ch * ratio; val spare = room - ch
        val y = m + spare * .42f; cover.set(w / 2 - cw / 2, y, w / 2 + cw / 2, y + ch)
        if (!tape) { deckH = ch / .80f; deckX = cover.left; deckY = cover.top - deckH * .10f }
        center = true; tx = m; tw = if (words) iw else 0f; var at = cover.bottom + 9f + spare * .22f; titleY = at + titleS * .6f; subY = at + titleS * 1.2f + 2f + subS * .6f; at += text
        if (bar) slide(m, at + 6f + (h - m - b - at - 6f) / 2 - 2f, iw)
        spots[Spot.OPEN] = RectF(m, m, w - m, if (words) subY + subS * .7f else m + free)
    }

    /** 위젯 전체가 카세트 한 개. 위에는 라벨, 아래 사다리꼴에는 단추 */
    private fun deck() {
        val m = 12f; val iw = w - 2 * m; val five = iw >= 5 * 36f + 24f + 4 * 7f; val n = if (five) 5 else 3; val b = minOf((h * .25f).coerceIn(38f, 58f), (iw - 8f - (n - 1) * 7f) / (n + .6f)); val y = h - 10f - b / 2
        cover.set(m, m, w - m, y - b / 2 - 10f); head = (cover.height() * .36f).coerceIn(28f, 54f); titleS = (head * .40f).coerceAtMost(iw * .085f); subS = (head * .28f).coerceIn(9.5f, 14f); tx = m; tw = iw
        keys(if (five) listOf(Spot.DOWN, Spot.PREV, Spot.PLAY, Spot.NEXT, Spot.UP) else listOf(Spot.PREV, Spot.PLAY, Spot.NEXT), b, iw - 8f, y, most = b * .42f); spots[Spot.OPEN] = RectF(cover)
    }

    private fun volume(x: Float, r: Float, left: Float, top: Float, bottom: Float) {
        wheelX = x; wheelR = r; val mid = (top + bottom) / 2; spots[Spot.UP] = RectF(left, top, w, mid); spots[Spot.DOWN] = RectF(left, mid, w, bottom)
    }
    private fun slide(x: Float, y: Float, width: Float) { slider = RectF(x, y - 14f, x + width, y + 14f); spots[Spot.DOWN] = RectF(x, y - 14f, x + width / 2, y + 14f); spots[Spot.UP] = RectF(x + width / 2, y - 14f, x + width, y + 14f) }

    private fun wheel() {
        val m = if (minOf(w, h) < 190f) 11f else 16f; val iw = w - 2 * m; val ih = h - 2 * m
        fun put(cx: Float, cy: Float, r: Float) {
            wheelX = cx; wheelY = cy; wheelR = r; val k = r * .67f; val s = r * .62f
            spots[Spot.LIST] = around(cx, cy - k, s * 1.15f); spots[Spot.PREV] = around(cx - k, cy, s); spots[Spot.NEXT] = around(cx + k, cy, s); spots[Spot.PLAY] = around(cx, cy + k, s * 1.15f); spots[Spot.HUB] = around(cx, cy, r * .62f)
        }
        // 아주 작으면 누르기 좋게 휠만 크게 둔다
        fun solo() = put(w / 2, h / 2, minOf(iw, ih) / 2)
        if (form == Form.POD) {
            val d = minOf(iw * .94f, maxOf(ih * .52f, 82f), 230f); var bar = 34f; var ch = ih - d - 9f - bar; if (ch < 58f) { bar = 0f; ch = ih - d - 11f }
            if (ch < 34f) return solo()
            ch = minOf(ch, iw * 1.05f); val top = m + (ih - d - 9f - bar - ch) * .4f; cover.set(m, top, m + iw, top + ch); put(w / 2, h - m - d / 2, d / 2); if (bar > 0) slide(m, (cover.bottom + h - m - d) / 2, iw)
        } else {
            val d = minOf(ih, iw * .54f); if (d < 80f) return solo()
            put(w - m - d / 2, h / 2, d / 2); val cw = w - 3 * m - d; var bar = 36f; if (ih - bar < 60f) bar = 0f
            cover.set(m, m, m + cw, h - m - bar); if (bar > 0) slide(m, h - m - 13f, cw)
        }
        val k = minOf(cover.width() * .11f, cover.height() * .17f); titleS = k.coerceIn(12.5f, 20f); subS = (titleS * .76f).coerceAtLeast(10f); tx = cover.left; tw = cover.width(); spots[Spot.OPEN] = RectF(cover)
    }

    // ── 그림 ──
    fun draw(c: Canvas, now: MusicNow, ticking: Boolean) {
        body(c)
        when (form) {
            Form.DECK -> {
                Players.reels(c, pen, Players.label(c, pen, dp(cover), dp(minOf(corner - 7f, 18f)), now, dp(head), dp(titleS), dp(subS)), now.at)
            }
            Form.POD, Form.WIDE -> { if (!cover.isEmpty) screen(c, now); wheel(c, now) }
            else -> if (!bare) { if (tape) Players.tape(c, pen, dp(cover), now) else lp(c, now); words(c, now, ticking) }
        }
        slider?.let { slide(c, it, now.volume) }
        if (form != Form.POD && form != Form.WIDE) for ((s, i) in listOf(Spot.PREV to R.drawable.ic_prev, Spot.PLAY to play(now), Spot.NEXT to R.drawable.ic_next, Spot.LIST to R.drawable.ic_queue)) spots[s]?.let { key(c, it, i, s == Spot.PLAY, s == Spot.PLAY && now.playing == true) }
        if (form == Form.DECK || tape && form == Form.ROW) for ((s, i) in listOf(Spot.DOWN to R.drawable.ic_quiet, Spot.UP to R.drawable.ic_volume)) spots[s]?.let { key(c, it, i, false, false) }
        else if (form == Form.ROW || form == Form.STACK) if (Spot.UP in spots) dial(c, now.volume)
    }

    private fun play(n: MusicNow) = when (n.playing) { true -> R.drawable.ic_pause; false -> R.drawable.ic_play; null -> R.drawable.ic_playpause }

    private fun body(c: Canvas) {
        val m = if (p.raised) 5f else .5f; val r = RectF(dp(m), dp(m), dp(w - m), dp(h - m)); val rad = dp(if (tape) corner else when (form) { Form.ROW -> h / 2; Form.STACK -> minOf(deckH / 2, 44f); else -> corner })
        pen.body(c, r, rad); if (!p.tinted || p.plain) return
        // 테마를 입히면 몸체에 강조색이 한 겹 돈다
        val a = (p.panel ushr 24) / 255f; val rr = minOf(rad, r.height() / 2); val q = pen.fill(-1)
        q.shader = LinearGradient(r.left, r.top, r.right, r.bottom, Theme.alpha(p.wash, a), Theme.alpha(p.wash, a * .6f), Shader.TileMode.CLAMP); c.drawRoundRect(r, rr, rr, q); q.shader = null
    }

    private fun words(c: Canvas, n: MusicNow, ticking: Boolean) {
        if (tw < 26f) return
        val latin = n.title.all { it.code < 0x250 }; val x = dp(if (center) tx + tw / 2 else tx); val al = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        pen.text(c, n.title, x, dp(titleY), dp(if (latin) titleS * 1.08f else titleS), if (latin) Fonts.TITLE else 700, p.ink, al, dp(tw))
        if (!ticking) pen.text(c, n.sub, x, dp(subY), dp(subS), 500, p.soft, al, dp(tw))
    }

    private fun lp(c: Canvas, n: MusicNow) {
        val u = dp(deckH); val x = dp(deckX); val y = dp(deckY)
        Players.disc(c, pen, x + u * .5f, y + u * .5f, u * .40f, n); Players.arm(c, pen, x, y, u, n.playing == false)
    }

    /** 단추와 막대 바탕의 옅은 유리 */
    private val chip get() = if (p.plain && !p.dark) p.tile else Theme.alpha(-1, if (p.dark) .16f else .62f)

    /** 납작한 단추. 재생은 강조색 알약이고, 재생 중이면 모서리가 덜 둥글다 */
    private fun key(c: Canvas, b: RectF, icon: Int, main: Boolean, on: Boolean) {
        val r = dp(b).apply { inset(dp(2f), dp(2f)) }; val rad = r.height() * if (on) .34f else .5f
        if (main) { val q = pen.fill(p.pri); q.setShadowLayer(dp(5f), 0f, dp(2f), Theme.alpha(if (p.dark) Color.BLACK else Theme.mix(p.pri, Color.BLACK, .45f), .32f)); c.drawRoundRect(r, rad, rad, q); q.clearShadowLayer() }
        else if (p.raised) pen.panel(c, r, rad, Look.BUTTON) else { c.drawRoundRect(r, rad, rad, pen.fill(chip)); r.inset(dp(.5f), dp(.5f)); c.drawRoundRect(r, rad, rad, pen.stroke(Theme.alpha(-1, if (p.dark) .14f else .55f), dp(1f))) }
        pen.icon(c, icon, r.centerX(), r.centerY(), dp(b.height()) * if (main) .46f else .40f, if (main) p.onPri else p.ink)
    }

    /** 오른쪽 끝을 따라 도는 소리 크기. 아래에서 위로 차오른다 */
    private fun dial(c: Canvas, v: Float) {
        val x = dp(wheelX); val y = dp(dialY); val r = dp(wheelR); val box = RectF(x - r, y - r, x + r, y + r); val s = dp((wheelR * .13f).coerceIn(4f, 8f))
        c.drawArc(box, -80f, 160f, false, pen.stroke(Theme.alpha(p.ink, .14f), s)); if (v > 0f) c.drawArc(box, 80f, -160f * v, false, pen.stroke(p.pri, s))
        val a = Math.toRadians(80.0 - 160.0 * v); val k = dp((wheelR * .24f).coerceIn(9f, 13f)); knob(c, x + r * cos(a).toFloat(), y + r * sin(a).toFloat(), k, if (v <= 0f) R.drawable.ic_mute else R.drawable.ic_volume)
    }

    private fun knob(c: Canvas, x: Float, y: Float, r: Float, icon: Int) {
        val q = pen.fill(-1); q.setShadowLayer(r * .4f, 0f, r * .15f, 0x59000000); c.drawCircle(x, y, r, q); q.clearShadowLayer(); pen.icon(c, icon, x, y, r * 1.2f, 0xFF2B2E34.toInt())
    }

    /** 굵은 소리 막대. 왼쪽 반은 작게, 오른쪽 반은 크게 */
    private fun slide(c: Canvas, b: RectF, v: Float) {
        val hh = dp(11f); val r = RectF(dp(b.left), dp(b.centerY()) - hh, dp(b.right), dp(b.centerY()) + hh); val x = r.left + r.width() * v
        c.save(); c.clipPath(Path().apply { addRoundRect(r, hh, hh, Path.Direction.CW) }); c.drawRect(r, pen.fill(chip)); if (v > 0f) c.drawRect(r.left, r.top, x, r.bottom, pen.fill(p.pri)); c.restore()
        fun ink(at: Float) = if (at < x) p.onPri else p.ink
        val i = dp(12f); pen.icon(c, if (v <= 0f) R.drawable.ic_mute else R.drawable.ic_quiet, r.left + hh * 1.2f, r.centerY(), i, ink(r.left + hh * 1.2f)); pen.icon(c, R.drawable.ic_volume, r.right - hh * 1.2f, r.centerY(), i, ink(r.right - hh * 1.2f))
    }

    /** 클릭휠 위의 화면. 커버 아래에 카세트 라벨과 같은 종이를 대고 제목을 적는다 */
    private fun screen(c: Canvas, n: MusicNow) {
        val r = dp(cover); val rad = dp((minOf(cover.width(), cover.height()) * .17f).coerceIn(10f, 20f)); val two = cover.height() >= 62f; val i = dp(minOf(12f, cover.width() * .085f))
        val foot = dp(if (two) titleS * 1.2f + subS * 1.2f + 12f else titleS * 1.2f + 9f); val at = r.bottom - foot
        val q = pen.fill(Players.PAPER); q.setShadowLayer(dp(7f), 0f, dp(2f), if (p.dark) 0x73000000 else 0x33303844); c.drawRoundRect(r, rad, rad, q); q.clearShadowLayer()
        c.save(); c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }); Players.art(c, pen, RectF(r.left, r.top, r.right, at), n); c.restore()
        val latin = n.title.all { it.code < 0x250 }; val max = r.width() - 2 * i; val mid = (at + r.bottom) / 2
        pen.text(c, n.title, r.left + i, if (two) mid - dp(subS * .62f) else mid, dp(if (latin) titleS * 1.08f else titleS), if (latin) Fonts.TITLE else 700, Players.INK, max = max)
        if (two) pen.text(c, n.sub, r.left + i, mid + dp(titleS * .62f), dp(subS), 500, Players.INK2, max = max)
    }

    private fun wheel(c: Canvas, n: MusicNow) {
        val x = dp(wheelX); val y = dp(wheelY); val r = dp(wheelR) - dp(2f); val dark = p.dark; val tint = if (p.tinted && !p.plain) .16f else 0f
        val a = Theme.mix(if (dark) 0xFF35383E.toInt() else -1, p.pri, tint); val ink = if (dark) 0xFFF1F3F6.toInt() else Theme.mix(0xFF3A3E47.toInt(), p.ink, .5f)
        val q = pen.fill(a); q.setShadowLayer(dp(9f), 0f, dp(3f), if (dark) 0x73000000 else 0x2E303844); c.drawCircle(x, y, r, q); q.clearShadowLayer()
        c.drawCircle(x, y, r - dp(.5f), pen.stroke(Theme.alpha(-1, if (dark) .12f else .8f), dp(1f)))
        // 가운데 단추는 강조색
        c.drawCircle(x, y, r * .36f, pen.fill(p.pri))
        val o = r * .69f; val s = r * .27f; val halo = pen.halo; pen.halo = 0; pen.text(c, "MENU", x, y - o, r * .15f, Fonts.TITLE, ink, Paint.Align.CENTER); pen.halo = halo
        pen.icon(c, R.drawable.ic_prev, x - o, y, s, ink); pen.icon(c, R.drawable.ic_next, x + o, y, s, ink); pen.icon(c, play(n), x, y + o, s, ink)
    }

    companion object {
        /** 모양과 크기에 어울리는 배치 */
        fun form(skin: Skin, w: Float, h: Float): Form = when {
            h < 76f || h < 96f && w < 180f || h < 110f && w < 150f -> Form.BAR
            skin == Skin.WHEEL -> if (h < 100f) form(Skin.LP, w, h) else if (w / h >= 1.22f) Form.WIDE else Form.POD
            w / h >= 2.25f -> Form.ROW
            skin == Skin.TAPE -> if (h >= 124f && w >= 148f && h / w < 1.16f) Form.DECK else if (w / h >= 1.6f && w >= 210f) Form.ROW else Form.HERO
            w / h >= 1.25f && w >= 168f -> Form.STACK
            else -> Form.HERO
        }
    }
}
