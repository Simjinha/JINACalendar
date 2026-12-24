package kr.nago.calendar.data

import java.time.LocalDate
import java.time.YearMonth

/** 화면과 위젯이 함께 쓰는 목록 */
object Agenda {
    fun all(from: LocalDate, to: LocalDate): List<Occ> =
        (Store.events.flatMap { Recur.occ(it, from, to) } + PhoneCal.occ(from, to)).sortedWith(Recur.order)

    fun day(d: LocalDate) = all(d, d)

    /** 지난 31일에 남은 할일. 폰 캘린더에서 온 약속은 밀린 것으로 치지 않는다 */
    fun late(today: LocalDate): List<Occ> = Store.events.flatMap { Recur.occ(it, today.minusDays(31), today.minusDays(1)) }
        .filter { it.e < today && !it.done }.sortedBy { it.s }

    fun upcoming(today: LocalDate, days: Long = 60): List<Occ> = all(today.plusDays(1), today.plusDays(days)).filter { it.s > today }.sortedBy { it.s }

    data class Tally(val done: Int, val total: Int) {
        val pct get() = if (total == 0) 0 else done * 100 / total
        val frac get() = if (total == 0) 0f else done.toFloat() / total
    }

    fun tally(l: List<Occ>) = Tally(l.count { it.done }, l.size)

    fun month(m: YearMonth): List<Occ> = all(m.atDay(1), m.atEndOfMonth()).filter { it.s >= m.atDay(1) }

    /** 위젯 목록: 오늘(또는 고른 날) 것과, 오늘이면 밀린 것과 앞으로 60일까지 */
    sealed interface Line {
        data class Head(val text: String) : Line
        data class Item(val o: Occ, val late: Boolean) : Line
    }

    fun widget(today: LocalDate, day: LocalDate): List<Line> = buildList {
        val here = day(day)
        if (day != today) { here.forEach { add(Line.Item(it, false)) }; return@buildList }
        here.sortedBy { it.done }.forEach { add(Line.Item(it, false)) }
        val late = late(today)
        if (late.isNotEmpty()) { add(Line.Head("지난 할일 중 남은 것")); late.forEach { add(Line.Item(it, true)) } }
        upcoming(today).take(60).groupBy { it.s }.forEach { (d, l) -> add(Line.Head(Fmt.near(d, today))); l.forEach { add(Line.Item(it, false)) } }
    }
}

object Fmt {
    private const val W = "월화수목금토일"
    fun dow(d: LocalDate) = W[d.dayOfWeek.value - 1].toString()
    fun nice(d: LocalDate) = "${d.monthValue}월 ${d.dayOfMonth}일 ${dow(d)}요일"
    /** 큰 제목에 쓰는 영어 날짜 */
    fun en(d: LocalDate): String = java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.ENGLISH).format(d)
    fun month(m: YearMonth): String = m.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)

    fun short(d: LocalDate) = "${d.monthValue}/${d.dayOfMonth}"

    fun near(d: LocalDate, today: LocalDate): String {
        val n = d.toEpochDay() - today.toEpochDay()
        val base = "${d.monthValue}월 ${d.dayOfMonth}일 ${dow(d)}"
        return when (n) { 0L -> "오늘"; 1L -> "내일 · $base"; 2L -> "모레 · $base"; -1L -> "어제 · $base"; else -> base }
    }

    fun time(t: java.time.LocalTime): String {
        val h = t.hour % 12; return (if (t.hour < 12) "오전 " else "오후 ") + (if (h == 0) 12 else h) + ":%02d".format(t.minute)
    }

    /** 일정 줄 아래에 붙는 설명 */
    fun sub(o: Occ, late: Boolean = false): String = listOfNotNull(
        if (late) nice(o.s) else null,
        o.ev.time?.let(::time),
        if (o.multi) "${short(o.s)}~${short(o.e)}" else null,
        o.ev.repeat?.label,
        when (o.ev.scope) { Scope.SHARED -> "함께 보는 일정"; Scope.PHONE -> "폰 캘린더"; else -> null },
        o.ev.memo.takeIf { it.isNotBlank() && o.ev.scope != Scope.PHONE }?.replace('\n', ' '),
    ).joinToString(" · ")
}
