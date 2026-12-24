package kr.nago.calendar.theme

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kr.nago.calendar.data.Agenda
import kr.nago.calendar.data.Holidays
import kr.nago.calendar.data.Occ
import kr.nago.calendar.data.Scope
import java.time.LocalDate
import java.time.YearMonth

/** 한 달 치 칸과 띠의 자리를 미리 계산해 둔 것 */
class MonthModel(val month: YearMonth, load: (LocalDate, LocalDate) -> List<Occ> = Agenda::all) {
    val first: LocalDate = month.atDay(1).let { it.minusDays((it.dayOfWeek.value % 7).toLong()) }
    val weeks: Int = ((month.atEndOfMonth().toEpochDay() - first.toEpochDay()) / 7 + 1).toInt()

    /** 한 주 안에서 [a]~[b]열, [lane]째 줄을 차지하는 띠 */
    class Chip(val o: Occ, val a: Int, val b: Int, val lane: Int, val openL: Boolean, val openR: Boolean)

    val occs: List<Occ> = load(first, first.plusDays(weeks * 7L - 1))
    val chips: List<List<Chip>> = (0 until weeks).map { w ->
        val s = first.plusDays(w * 7L); val e = s.plusDays(6)
        val busy = ArrayList<BooleanArray>()
        fun free(a: Int, b: Int): Int {
            var r = 0
            while (true) { if (r == busy.size) busy += BooleanArray(7); if ((a..b).none { busy[r][it] }) break; r++ }
            for (i in a..b) busy[r][i] = true
            return r
        }
        for (i in 0..6) if (Holidays.of(s.plusDays(i.toLong())) != null) free(i, i)
        occs.filter { it.e >= s && it.s <= e }.map { o ->
            val a = maxOf(0, (o.s.toEpochDay() - s.toEpochDay()).toInt()); val b = minOf(6, (o.e.toEpochDay() - s.toEpochDay()).toInt())
            Chip(o, a, b, free(a, b), openL = (o.s < s), openR = (o.e > e))
        }
    }

    fun date(row: Int, col: Int): LocalDate = first.plusDays(row * 7L + col)
    fun at(x: Float, y: Float, w: Float, h: Float): LocalDate? {
        if (x < 0 || y < 0 || x >= w || y >= h) return null
        return date((y / h * weeks).toInt().coerceIn(0, weeks - 1), (x / w * 7).toInt().coerceIn(0, 6))
    }
}

object MonthPainter {
    /** 요일 줄 */
    fun dow(c: Canvas, pen: Pen, box: RectF, size: Float) {
        val w = box.width() / 7
        "일월화수목금토".forEachIndexed { i, ch ->
            pen.text(c, ch.toString(), box.left + w * (i + .5f), box.centerY(), size, 600, if (i == 0) pen.p.sun else if (i == 6) pen.p.sat else pen.p.soft, Paint.Align.CENTER)
        }
    }

    /** 날짜 칸. 줄이 충분히 높으면 일정 이름 띠를, 낮으면 점을 찍는다 */
    fun grid(c: Canvas, pen: Pen, m: MonthModel, box: RectF, today: LocalDate, sel: LocalDate?, scale: Float = 1f, lines: Boolean = true) {
        val p = pen.p; val cw = box.width() / 7; val rh = box.height() / m.weeks
        fun dp(v: Float) = pen.dp(v * scale)
        val names = rh >= dp(52f)
        // 줄이 낮으면 촘촘하게 놓아 이름을 하나라도 더 보여준다
        val tight = names && rh < dp(84f)
        val numH = if (names) dp(if (tight) 22f else 27f) else minOf(rh * .66f, dp(27f)); val numS = if (names) dp(if (tight) 13f else 14.5f) else minOf(dp(14f), rh * .40f)
        val chipH = dp(if (tight) 14.5f else 17f); val gap = dp(if (tight) 1.8f else 2.5f); val top = dp(if (tight) 2f else 3f); val chipS = dp(if (tight) 9.8f else 10.5f)
        val fit = if (names) ((rh - top - numH - gap) / (chipH + gap)).toInt() else 0
        val r = RectF()
        for (w in 0 until m.weeks) {
            val y = box.top + rh * w
            if (lines && w > 0 && names) c.drawLine(box.left + dp(4f), y, box.right - dp(4f), y, pen.stroke(p.line, pen.dp(1f)))
            val hidden = IntArray(7)
            for (i in 0..6) {
                val d = m.date(w, i); val x = box.left + cw * i; val cx = x + cw / 2; val hol = Holidays.of(d)
                val off = d.month != m.month.month; val k = if (off) .42f else 1f
                val cy = if (names) y + top + numH / 2 else y + rh * .40f
                if (d == sel) { r.set(x + dp(1.5f), y + dp(1.5f), x + cw - dp(1.5f), y + rh - dp(1.5f)); pen.panel(c, r, dp(11f), if (p.soft3d) Look.PRESSED else Look.FLAT) }
                val color = if (i == 0 || hol != null) p.sun else if (i == 6) p.sat else p.ink
                if (d == today) {
                    val h = minOf(numH, dp(27f)) / 2; r.set(cx - h * 1.06f, cy - h, cx + h * 1.06f, cy + h)
                    pen.primary(c, r, dp(9f), shadow = false)
                    pen.text(c, d.dayOfMonth.toString(), cx, cy, numS, 700, p.onPri, Paint.Align.CENTER)
                } else pen.text(c, d.dayOfMonth.toString(), cx, cy, numS, if (names) 600 else 600, Theme.alpha(color, k), Paint.Align.CENTER)
                if (names && hol != null && fit > 0) pen.text(c, hol, cx, y + top + numH + chipH / 2, chipS, 600, Theme.alpha(p.sun, k), Paint.Align.CENTER, cw - dp(2f), ellipsis = false)
            }
            if (!names) { dots(c, pen, m, w, box, rh, cw, scale); continue }
            for (ch in m.chips[w]) {
                if (ch.lane >= fit) { for (i in ch.a..ch.b) hidden[i]++; continue }
                val o = ch.o; val k = p.cat(o.ev.cat); val shared = o.ev.scope == Scope.SHARED; val phone = o.ev.scope == Scope.PHONE
                val off = m.date(w, ch.a).month != m.month.month && m.date(w, ch.b).month != m.month.month
                val a = if (off) .42f else if (o.done) .55f else 1f
                val yy = y + top + numH + gap + ch.lane * (chipH + gap) - dp(1f)
                r.set(box.left + cw * ch.a + if (ch.openL) 0f else dp(1.5f), yy, box.left + cw * (ch.b + 1) - if (ch.openR) 0f else dp(1.5f), yy + chipH)
                val bg = if (phone) Theme.alpha(o.ev.color!!, if (p.dark) .42f else .24f) else if (shared) k.solid else k.tint
                // 비치는 위젯에서 끝낸 일정은 옅은 유리에 바탕 글자색으로. 어두운 배경에서도 읽히게
                val faint = p.clear && !phone && a < 1f
                c.drawRoundRect(r, dp(6f), dp(6f), pen.fill(if (faint) Theme.alpha(k.solid, if (off) .20f else .30f) else Theme.alpha(bg, a)))
                if (!p.soft3d && !shared) c.drawRoundRect(r.left + pen.dp(.5f), r.top + pen.dp(.5f), r.right - pen.dp(.5f), r.bottom - pen.dp(.5f), dp(5.5f), dp(5.5f), pen.stroke(Theme.alpha(p.edge, a * .5f), pen.dp(.8f)))
                val ink = if (phone) p.ink else if (shared) k.onSolid else k.text
                pen.text(c, o.ev.title, r.centerX(), r.centerY(), chipS, 600, if (faint) Theme.alpha(p.ink, if (off) .45f else .78f) else Theme.alpha(ink, if (o.done) a * 1.2f else a), Paint.Align.CENTER, r.width() - dp(3f), strike = o.done, ellipsis = false)
            }
            // 다 못 적은 것은 날짜 오른쪽에 개수로
            for (i in 0..6) if (hidden[i] > 0) pen.text(c, "+${hidden[i]}", box.left + cw * (i + 1) - dp(if (cw < dp(50f)) 1f else 3.5f), y + top + numH * .36f, dp(if (cw < dp(50f)) 8.6f else 9.5f), 700, p.soft, Paint.Align.RIGHT)
        }
    }

    private fun dots(c: Canvas, pen: Pen, m: MonthModel, w: Int, box: RectF, rh: Float, cw: Float, scale: Float) {
        val s = minOf(pen.dp(4.2f * scale), rh * .12f); val step = s * 1.45f
        for (i in 0..6) {
            val d = m.date(w, i); if (d.month != m.month.month) continue
            val l = m.chips[w].filter { i in it.a..it.b }.map { it.o }.sortedBy { it.done }.take(3); if (l.isEmpty()) continue
            val y = box.top + rh * w + rh * .86f; var x = box.left + cw * (i + .5f) - step * (l.size - 1) / 2
            for (o in l) {
                val color = if (o.ev.scope == Scope.PHONE) o.ev.color!! else pen.p.cat(o.ev.cat).from
                c.drawCircle(x, y, s / 2, pen.fill(Theme.alpha(color, if (o.done) .35f else 1f))); x += step
            }
        }
    }
}
