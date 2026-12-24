package kr.nago.calendar.data

import java.time.LocalDate
import java.time.LocalTime

/**
 * 한 줄 입력 읽기: "내일 세탁소", "1/5 병원", "금요일 약속", "매월 10일 보험", "매주 화 운동 오후 7시", "12/25~27 캠핑".
 * 날짜가 없으면 [base] (보고 있던 날), 상대 날짜는 [today] 기준.
 */
object QuickParse {
    data class Result(
        val title: String, val start: LocalDate, val end: LocalDate? = null,
        val time: LocalTime? = null, val repeat: Rep? = null, val cat: Cat = Cat.ME,
        val skip: Map<String, Boolean> = emptyMap(),
    )

    private const val WEEK = "월화수목금토일"
    private val MONEY = Regex("월세|이자|적금|카드|보험|관리비|요금|청약|대출|세금|통신비|구독|회비|납부|입금|송금|연금|공과금|환급|결제")
    private val WORK = Regex("회의|출근|연차|미팅|보고서|출장|업무|마감|면접|발표|워크숍|근무|거래처|회식")

    fun cat(t: String) = when { MONEY.containsMatchIn(t) -> Cat.MONEY; WORK.containsMatchIn(t) -> Cat.WORK; else -> Cat.ME }

    private fun date(y: Int, m: Int, d: Int): LocalDate? = runCatching { LocalDate.of(y, m, d) }.getOrNull()

    /** 올해 또는 다가오는 해의 그 날짜. 2월 29일은 다음 윤년까지 */
    private fun next(m: Int, d: Int, today: LocalDate): LocalDate? =
        (today.year..today.year + 8).firstNotNullOfOrNull { y -> date(y, m, d)?.takeIf { it >= today } }

    private fun nextDom(d: Int, today: LocalDate): LocalDate? =
        (0L..12L).firstNotNullOfOrNull { k -> today.plusMonths(k).let { date(it.year, it.monthValue, d) }?.takeIf { it >= today } }

    private fun weekday(c: String, today: LocalDate): LocalDate =
        today.plusDays(Math.floorMod(WEEK.indexOf(c) + 1 - today.dayOfWeek.value, 7).toLong())

    private val TIME = Regex("""(?:^|\s)(?:(오전|오후|아침|저녁|밤|낮)\s?)?(\d{1,2})(?::(\d{2})|시(?:\s?(\d{1,2})분|\s?(반))?)(?:에|까지)?(?=\s|$)""")

    fun parse(text: String, today: LocalDate, base: LocalDate = today): Result? {
        var t = text.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) return null
        var time: LocalTime? = null
        TIME.find(t)?.let { m ->
            var h = m.groupValues[2].toInt()
            val min = m.groupValues[3].toIntOrNull() ?: m.groupValues[4].toIntOrNull() ?: if (m.groupValues[5].isNotEmpty()) 30 else 0
            val half = m.groupValues[1]
            val clock = m.groupValues[3].isNotEmpty()
            when (half) {
                "오후", "저녁", "밤", "낮" -> if (h in 1..11 && !(half == "낮" && h == 11)) h += 12 else if (half == "밤" && h == 12) h = 0
                "오전", "아침" -> if (h == 12) h = 0
                // 오전/오후를 안 적은 1~6시는 오후로 본다
                else -> if (!clock && h in 1..6) h += 12
            }
            if (h in 0..23 && min in 0..59) {
                val rest = t.removeRange(m.range).trim().replace(Regex("\\s+"), " ")
                if (rest.isNotEmpty()) { time = LocalTime.of(h, min); t = rest }
            }
        }
        var start: LocalDate? = null
        var end: LocalDate? = null
        var rep: Rep? = null
        var bad = false
        var skip = emptyMap<String, Boolean>()

        /** 앞머리가 맞으면 떼어낸다 */
        fun eat(re: String, f: (List<String>) -> Unit): Boolean {
            val m = Regex("^(?:$re)(?:\\s+|$)").find("$t ") ?: return false
            val rest = "$t ".substring(m.range.last + 1).trim()
            // "내일"처럼 날짜만 적었으면 그 말이 곧 제목이다
            if (rest.isEmpty()) return false
            f(m.groupValues); t = rest; return true
        }
        val sp = "\\s?"
        val hit = eat("(?:매월|매달)$sp(\\d{1,2})일?") { g ->
            rep = Rep.MONTHLY
            val d = g[1].toInt()
            val first = if (d in 1..31) (0L..1L).map { today.plusMonths(it) }.map { Recur.clamp(it.year, it.monthValue, d) }.first { it >= today } else null
            // 이번 달에 없는 날짜(31일 등)면 지난달부터 시작해 원래 날짜를 지키고, 지나간 첫 회차는 뺀다
            start = first?.let { if (it.dayOfMonth == d) it else it.minusMonths(1).let { p -> date(p.year, p.monthValue, d) } }
            if (start != null && start != first) skip = mapOf(start.toString() to true)
            bad = start == null
        } || eat("매주$sp([$WEEK])(?:요일)?") { g -> rep = Rep.WEEKLY; start = weekday(g[1], today)
        } || eat("매년$sp(\\d{1,2})(?:/|월$sp)(\\d{1,2})일?") { g -> rep = Rep.YEARLY; start = next(g[1].toInt(), g[2].toInt(), today); bad = start == null
        } || eat("(\\d{4})[-./](\\d{1,2})[-./](\\d{1,2})") { g -> start = date(g[1].toInt(), g[2].toInt(), g[3].toInt()); bad = start == null
        } || eat("(\\d{1,2})(?:/|월$sp)(\\d{1,2})일?$sp[~\\-]$sp(?:(\\d{1,2})(?:/|월$sp))?(\\d{1,2})일?") { g ->
            start = next(g[1].toInt(), g[2].toInt(), today)
            val m2 = g[3].toIntOrNull() ?: g[1].toInt()
            end = start?.let { s -> date(s.year, m2, g[4].toInt())?.let { if (it < s) it.plusYears(1) else it } }
            bad = start == null || end == null
        } || eat("(\\d{1,2})(?:/|월$sp)(\\d{1,2})일?") { g -> start = next(g[1].toInt(), g[2].toInt(), today); bad = start == null
        } || eat("(\\d{1,2})일$sp(?:뒤|후)") { g -> start = today.plusDays(g[1].toLong())
        } || eat("(\\d{1,2})일") { g -> start = nextDom(g[1].toInt(), today); bad = start == null
        } || eat("(오늘|내일|모레|글피)") { g -> start = today.plusDays(listOf("오늘", "내일", "모레", "글피").indexOf(g[1]).toLong())
        } || eat("(이번$sp|다음$sp|다다음$sp)주$sp([$WEEK])(?:요일)?") { g ->
            val monday = today.minusDays(today.dayOfWeek.value - 1L)
            val w = when { g[1].startsWith("다다음") -> 2L; g[1].startsWith("다음") -> 1L; else -> 0L }
            start = monday.plusWeeks(w).plusDays(WEEK.indexOf(g[2]).toLong())
        } || eat("([$WEEK])요일") { g -> start = weekday(g[1], today) }
        if (bad || t.isEmpty()) return null
        return Result(t, if (hit) start!! else base, end?.takeIf { it > start!! }, time, rep, cat(t), skip)
    }
}
