package kr.nago.calendar.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit.DAYS

/** 반복 계산. 웹앱의 규칙을 그대로 옮겼다 */
object Recur {
    /** 그 달에 없는 날짜(31일 등)는 말일로 */
    fun clamp(y: Int, m: Int, d: Int): LocalDate = YearMonth.of(y, m).let { it.atDay(minOf(d, it.lengthOfMonth())) }

    fun occ(ev: Event, from: LocalDate, to: LocalDate): List<Occ> {
        val len = ev.end?.let { maxOf(0, DAYS.between(ev.start, it)) } ?: 0L
        val lo = from.minusDays(len)
        val out = ArrayList<Occ>()
        fun push(s: LocalDate) {
            if (s < ev.start || s < lo || s > to) return
            if (ev.repeat != null && ev.until != null && s > ev.until) return
            if (ev.skip[s.toString()] == true) return
            out += Occ(ev, s, s.plusDays(len))
        }
        when (ev.repeat) {
            null -> push(ev.start)
            Rep.WEEKLY -> {
                var s = ev.start.plusDays(maxOf(0, Math.floorDiv(DAYS.between(ev.start, lo), 7L)) * 7)
                while (s <= to) { push(s); s = s.plusDays(7) }
            }
            Rep.MONTHLY -> {
                var m = YearMonth.from(maxOf(lo, ev.start)); val last = YearMonth.from(to)
                while (m <= last) { push(clamp(m.year, m.monthValue, ev.start.dayOfMonth)); m = m.plusMonths(1) }
            }
            Rep.YEARLY -> for (y in maxOf(lo, ev.start).year..to.year) push(clamp(y, ev.start.monthValue, ev.start.dayOfMonth))
        }
        return out
    }

    /** 반복 시작일을 옮기면 회차별 기록(done, skip)의 날짜도 같이 옮긴다 */
    fun rekey(m: Map<String, Boolean>, rep: Rep, a: LocalDate, b: LocalDate): Map<String, Boolean> {
        val gap = Math.floorMod(DAYS.between(a, b) + 3, 7L) - 3
        return m.entries.associate { (k, v) ->
            val d = Event.day(k)
            when {
                d == null -> k to v
                rep == Rep.WEEKLY -> d.plusDays(gap).toString() to v
                else -> clamp(d.year, if (rep == Rep.YEARLY) b.monthValue else d.monthValue, b.dayOfMonth).toString() to v
            }
        }
    }

    /** 여러 날 일정이 먼저, 그다음 시간, 종류, 적은 순서 */
    private val catOrder = mapOf(Cat.ME to 0, Cat.WORK to 1, Cat.MONEY to 2)
    val order: Comparator<Occ> = compareByDescending<Occ> { it.multi }
        .thenBy { if (it.multi) it.s else LocalDate.MIN }
        .thenBy { it.ev.time?.toSecondOfDay() ?: Int.MAX_VALUE }
        .thenBy { catOrder[it.ev.cat] }
        .thenBy { it.ev.n }
}
