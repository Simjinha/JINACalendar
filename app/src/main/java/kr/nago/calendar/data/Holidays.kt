package kr.nago.calendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** 한국 공휴일. 음력 명절은 한국천문연구원 음양력 기준 표(2024~2050), 대체공휴일은 규칙으로 계산한다 */
object Holidays {
    /** 해마다 설날|부처님오신날|추석 */
    private val LUNAR = arrayOf(
        "2024-02-10|2024-05-15|2024-09-17",
        "2025-01-29|2025-05-05|2025-10-06",
        "2026-02-17|2026-05-24|2026-09-25",
        "2027-02-07|2027-05-13|2027-09-15",
        "2028-01-27|2028-05-02|2028-10-03",
        "2029-02-13|2029-05-20|2029-09-22",
        "2030-02-03|2030-05-09|2030-09-12",
        "2031-01-23|2031-05-28|2031-10-01",
        "2032-02-11|2032-05-16|2032-09-19",
        "2033-01-31|2033-05-06|2033-09-08",
        "2034-02-19|2034-05-25|2034-09-27",
        "2035-02-08|2035-05-15|2035-09-16",
        "2036-01-28|2036-05-03|2036-10-04",
        "2037-02-15|2037-05-22|2037-09-24",
        "2038-02-04|2038-05-11|2038-09-13",
        "2039-01-24|2039-04-30|2039-10-02",
        "2040-02-12|2040-05-18|2040-09-21",
        "2041-02-01|2041-05-07|2041-09-10",
        "2042-01-22|2042-05-26|2042-09-28",
        "2043-02-10|2043-05-16|2043-09-17",
        "2044-01-30|2044-05-05|2044-10-05",
        "2045-02-17|2045-05-24|2045-09-25",
        "2046-02-06|2046-05-13|2046-09-15",
        "2047-01-26|2047-05-02|2047-10-04",
        "2048-02-14|2048-05-20|2048-09-22",
        "2049-02-02|2049-05-09|2049-09-11",
        "2050-01-23|2050-05-28|2050-09-30",
    )
    private const val FIRST = 2024

    /** 대체공휴일을 주는 날과 조건. 설·추석 연휴는 일요일, 나머지는 토·일요일 또는 다른 공휴일과 겹칠 때 */
    private enum class Sub { NONE, SUN, WEEKEND }

    private val cache = ConcurrentHashMap<Int, Map<LocalDate, String>>()

    fun of(d: LocalDate): String? = cache.getOrPut(d.year) { year(d.year) }[d]

    fun year(y: Int): Map<LocalDate, String> {
        val all = ArrayList<Triple<LocalDate, String, Sub>>()
        fun add(m: Int, d: Int, name: String, sub: Sub) { all += Triple(LocalDate.of(y, m, d), name, sub) }
        LUNAR.getOrNull(y - FIRST)?.split('|')?.map(LocalDate::parse)?.let { (seol, buddha, chu) ->
            for (k in -1L..1L) all += Triple(seol.plusDays(k), if (k == 0L) "설날" else "설연휴", Sub.SUN)
            for (k in -1L..1L) all += Triple(chu.plusDays(k), if (k == 0L) "추석" else "추석연휴", Sub.SUN)
            all += Triple(buddha, "석탄일", Sub.WEEKEND)
        }
        add(1, 1, "신정", Sub.NONE); add(3, 1, "삼일절", Sub.WEEKEND)
        if (y >= 2026) { add(5, 1, "노동절", Sub.WEEKEND); add(7, 17, "제헌절", Sub.WEEKEND) }
        add(5, 5, "어린이날", Sub.WEEKEND); add(6, 6, "현충일", Sub.NONE); add(8, 15, "광복절", Sub.WEEKEND)
        add(10, 3, "개천절", Sub.WEEKEND); add(10, 9, "한글날", Sub.WEEKEND); add(12, 25, "성탄절", Sub.WEEKEND)

        val out = sortedMapOf<LocalDate, String>()
        all.forEach { out.putIfAbsent(it.first, it.second) }
        // 같은 날에 겹친 공휴일은 대체공휴일 하루만 준다
        val base = out.keys.toSet()
        for (day in base.sorted()) {
            val here = all.filter { it.first == day }
            val clash = here.size > 1 && here.any { it.third != Sub.NONE }
            val need = clash || here.any {
                it.third != Sub.NONE && day.dayOfWeek == DayOfWeek.SUNDAY || it.third == Sub.WEEKEND && day.dayOfWeek == DayOfWeek.SATURDAY
            }
            if (!need) continue
            var s = day.plusDays(1)
            while (s in out || s.dayOfWeek == DayOfWeek.SATURDAY || s.dayOfWeek == DayOfWeek.SUNDAY) s = s.plusDays(1)
            if (s.year == y) out[s] = "대체휴일"
        }
        return out
    }
}
