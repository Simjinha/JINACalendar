package kr.nago.calendar.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kr.nago.calendar.R
import kr.nago.calendar.data.Agenda
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.Occ
import kr.nago.calendar.data.Scope
import kr.nago.calendar.music.Music
import kr.nago.calendar.theme.CatInk
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.MonthModel
import kr.nago.calendar.theme.MonthPainter
import kr.nago.calendar.theme.Pen
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.theme.WeatherArt
import kr.nago.calendar.ui.ClockArt
import kr.nago.calendar.weather.WeatherRepo
import java.time.LocalDate

/** 위젯 구역별 그림. 크기는 dp로 받는다 */
class WidgetArt(private val pen: Pen) {
    private val p = pen.p
    init { pen.depth = .55f }
    private fun dp(v: Float) = pen.dp(v)

    /** 구역 판. 그림자가 잘리지 않게 안쪽으로 살짝 들인다 */
    private fun panel(c: Canvas, w: Float, h: Float): RectF {
        val m = dp(if (p.soft3d) 5f else 1f)
        return RectF(m, m, dp(w) - m, dp(h) - m).also { pen.panel(c, it, dp(minOf(p.radius, 20f)), if (p.soft3d) Look.BUTTON else Look.FLAT, if (p.soft3d) null else p.panel) }
    }

    fun button(size: Float, icon: Int, primary: Boolean = false): Bitmap = pen.bitmap(dp(size).toInt(), dp(size).toInt()) { c ->
        val s = c.width.toFloat(); val m = dp(if (primary) 5f else 6f); val r = RectF(m, m, s - m, s - m)
        if (primary) pen.primary(c, r, s, true) else pen.panel(c, r, s, Look.BUTTON)
        pen.icon(c, icon, s / 2, s / 2, (s - 2 * m) * .50f, if (primary) p.onPri else p.ink)
    }

    fun note(w: Float, s: String): Bitmap = pen.bitmap(dp(w).toInt(), dp(40f).toInt()) { c -> pen.text(c, s, c.width / 2f, c.height / 2f, dp(13.5f), 400, p.soft, Paint.Align.CENTER) }

    fun clock(c: Canvas, w: Float, h: Float, zone: Float, analog: Boolean) {
        val box = panel(c, w, h); val now = WeatherRepo.now; val today = LocalDate.now()
        if (analog) ClockArt.dial(c, pen, dp(14f + 34f), dp(zone / 2), dp(34f))
        // 오른쪽: 지금 날씨. 레이아웃의 1.12 : 1 비율과 맞춘다
        val x0 = dp(w * 1.12f / 2.12f); val right = box.right - dp(14f); val cy = dp(zone / 2)
        if (now == null) pen.text(c, WeatherRepo.error?.let { "날씨를 못 받았어요" } ?: "날씨 받는 중", right, cy, dp(13f), 400, p.soft, Paint.Align.RIGHT, right - x0)
        else {
            val temp = "${now.temp}°"; val big = dp(if (zone >= 96) 36f else if (zone < 62) 24f else 30f)
            val d = now.today(today); val sub = listOfNotNull(now.label, d?.let { "${it.lo}°/${it.hi}°" }).joinToString(" ")
            val room = maxOf(pen.width(temp, big, 700), minOf(pen.width(sub, dp(12f), 600) + dp(1f), dp(104f)), minOf(pen.width(now.place, dp(12f), 400), dp(80f)))
            // 그림은 시계 쪽을 침범하지 않는 만큼만
            val s = minOf(dp(zone * .86f), dp(82f), right - room - x0 - dp(2f)).coerceAtLeast(dp(20f))
            val small = zone < 62; val ix = right - room - s - dp(2f)
            c.drawBitmap(WeatherArt.bitmap(pen, now.code, now.day, s.toInt()), ix, cy - s / 2, null)
            pen.text(c, temp, right, cy - dp(if (small) 9f else 15f), big, 700, p.ink, Paint.Align.RIGHT)
            pen.text(c, sub, right, cy + dp(if (small) 12f else 12f), dp(12f), 600, p.ink, Paint.Align.RIGHT, right - ix - s)
            if (!small) pen.text(c, now.place, right, cy + dp(28f), dp(11.5f), 400, p.soft, Paint.Align.RIGHT, right - ix - s)
        }
        if (h - zone < 40f || now == null) return
        c.drawLine(box.left + dp(14f), dp(zone), box.right - dp(14f), dp(zone), pen.stroke(p.line, dp(1f)))
        val days = now.from(today).take(if (w >= 300) 6 else 5); if (days.isEmpty()) return
        val cw = (box.width() - dp(12f)) / days.size; val top = dp(zone)
        days.forEachIndexed { i, x ->
            val cx = box.left + dp(6f) + cw * (i + .5f); val s = dp(30f)
            pen.text(c, if (x.d == today) "오늘" else Fmt.dow(x.d), cx, top + dp(14f), dp(11.5f), 600, p.soft, Paint.Align.CENTER)
            c.drawBitmap(WeatherArt.bitmap(pen, x.code, true, s.toInt()), cx - s / 2, top + dp(22f), null)
            val hi = "${x.hi}°"; val lo = " ${x.lo}°"; val a = pen.width(hi, dp(12f), 700); val b = pen.width(lo, dp(11f), 400)
            pen.text(c, hi, cx - (a + b) / 2, top + dp(63f), dp(12f), 700, p.ink); pen.text(c, lo, cx - (a + b) / 2 + a, top + dp(63f), dp(11f), 400, p.soft)
        }
    }

    fun month(c: Canvas, w: Float, h: Float, m: MonthModel, today: LocalDate, sel: LocalDate?) {
        val box = panel(c, w, h); val x = box.left + dp(12f); val cy = dp(6f + 20f)
        val a = pen.text(c, "${m.month.monthValue}월", x, cy, dp(19f), 700, p.ink)
        val b = pen.text(c, "${m.month.year}", x + a + dp(7f), cy + dp(1.5f), dp(12f), 400, p.soft)
        val t = Agenda.tally(m.occs.filter { it.s.month == m.month.month && it.s.year == m.month.year })
        if (t.total > 0) pen.text(c, "${t.done}/${t.total} 완료", x + a + b + dp(17f), cy + dp(1.5f), dp(12f), 600, p.soft)
        val l = dp(6f); val r = dp(w - 6f)
        MonthPainter.dow(c, pen, RectF(l, dp(46f), r, dp(64f)), dp(11f))
        MonthPainter.grid(c, pen, m, RectF(l, dp(64f), r, dp(h - 6f)), today, sel, .92f)
    }

    fun todoPanel(c: Canvas, w: Float, h: Float, today: LocalDate, day: LocalDate, t: Agenda.Tally) {
        val box = panel(c, w, h); val x = box.left + dp(12f); val cy = dp(6f + 22f)
        val title = if (day == today) "오늘 할일" else "${day.monthValue}월 ${day.dayOfMonth}일 ${Fmt.dow(day)}"
        val a = pen.text(c, title, x, cy, dp(16.5f), 700, p.ink)
        val s = when { t.total == 0 -> if (day == today) "비었어요" else ""; t.done == t.total -> "다 했어요"; else -> "${t.total - t.done}개 남음" }
        val bw = pen.text(c, s, x + a + dp(9f), cy + dp(1f), dp(12.5f), 600, p.soft)
        if (day != today) pen.text(c, "오늘로", x + a + bw + dp(18f), cy + dp(1f), dp(12.5f), 700, p.sat)
    }

    fun row(w: Float, o: Occ, late: Boolean): Bitmap = pen.bitmap(dp(w).toInt(), dp(48f).toInt()) { c ->
        val k = if (o.ev.scope == Scope.PHONE) CatInk(Theme.alpha(o.ev.color!!, .25f), p.ink, o.ev.color, if (Theme.lum(o.ev.color) > .4) 0xFF14172F.toInt() else -1) else p.cat(o.ev.cat)
        val on = o.done; val cy = c.height / 2f
        val r = RectF(dp(4f), dp(4f), c.width - dp(4f), c.height - dp(4f))
        if (!on) pen.panel(c, r, dp(13f), if (p.soft3d) Look.BUTTON else Look.FLAT)
        pen.check(c, dp(24f), cy, dp(21f), k, on)
        val sub = Fmt.sub(o, late); val x = dp(43f); val max = c.width - x - dp(14f)
        if (sub.isEmpty()) pen.text(c, o.ev.title, x, cy, dp(14.5f), if (on) 400 else 600, if (on) p.soft else p.ink, max = max, strike = on)
        else {
            pen.text(c, o.ev.title, x, cy - dp(7.5f), dp(14f), if (on) 400 else 600, if (on) p.soft else p.ink, max = max, strike = on)
            pen.text(c, sub, x, cy + dp(9f), dp(11f), 400, p.soft, max = max)
        }
    }

    fun head(w: Float, s: String): Bitmap = pen.bitmap(dp(w).toInt(), dp(28f).toInt()) { c -> pen.text(c, s, dp(8f), c.height * .58f, dp(12f), 600, p.soft, max = c.width - dp(16f)) }

    fun music(c: Canvas, w: Float, h: Float, t: Music.Track?, ok: Boolean, readable: Boolean) {
        val box = panel(c, w, h); val s = minOf(dp(46f), box.height() - dp(12f)); val cy = box.centerY()
        val r = RectF(box.left + dp(8f), cy - s / 2, box.left + dp(8f) + s, cy + s / 2); val rad = dp(12f)
        pen.panel(c, r, rad, if (p.soft3d) Look.PRESSED else Look.FLAT)
        if (t?.art != null) { c.save(); c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }); c.drawBitmap(t.art, null, r, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); c.restore() }
        else pen.icon(c, R.drawable.ic_music, r.centerX(), r.centerY(), s * .44f, p.soft)
        val x = r.right + dp(11f); val max = dp(w - 6 - 140) - x - dp(6f)
        pen.text(c, t?.title ?: if (ok) "재생 중 아님" else "뮤직", x, cy - dp(8.5f), dp(14f), 700, p.ink, max = max)
        pen.text(c, t?.artist ?: if (ok) "음악을 틀면 보여요" else if (readable) "눌러서 곡 정보 켜기" else "눌러서 음악 앱 열기", x, cy + dp(9f), dp(11.5f), 400, p.soft, max = max)
    }
}
