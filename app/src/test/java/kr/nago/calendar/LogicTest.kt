package kr.nago.calendar

import kr.nago.calendar.data.Backup
import kr.nago.calendar.data.Cat
import kr.nago.calendar.data.Event
import kr.nago.calendar.data.Holidays
import kr.nago.calendar.data.QuickParse
import kr.nago.calendar.data.Recur
import kr.nago.calendar.data.Rep
import kr.nago.calendar.data.Scope
import kr.nago.calendar.data.Store
import kr.nago.calendar.ui.saved
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LogicTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun ev(start: String, rep: Rep? = null, end: String? = null, until: String? = null, skip: Map<String, Boolean> = emptyMap()) = Event("x", "t", start = d(start), end = end?.let(::d), repeat = rep, until = until?.let(::d), skip = skip)
    private fun days(e: Event, a: String, b: String) = Recur.occ(e, d(a), d(b)).map { it.s.toString() }

    @Test fun monthlyClampsToMonthEnd() = assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"), days(ev("2027-01-31", Rep.MONTHLY), "2027-01-01", "2027-04-30"))
    @Test fun weeklyFarAhead() = assertEquals(listOf("2027-12-03", "2027-12-10"), days(ev("2026-12-25", Rep.WEEKLY), "2027-12-01", "2027-12-10"))
    @Test fun yearlyLeapDay() = assertEquals(listOf("2027-02-28", "2028-02-29"), days(ev("2024-02-29", Rep.YEARLY), "2027-01-01", "2028-12-31"))
    @Test fun untilAndSkip() = assertEquals(listOf("2027-01-10", "2027-03-10"), days(ev("2027-01-10", Rep.MONTHLY, until = "2027-03-31", skip = mapOf("2027-02-10" to true)), "2027-01-01", "2027-12-31"))
    @Test fun spanReachesIntoRange() {
        assertEquals(listOf("2026-12-25"), days(ev("2026-12-25", end = "2026-12-27"), "2026-12-27", "2026-12-31"))
        assertEquals(emptyList<String>(), days(ev("2026-12-25", end = "2026-12-27"), "2026-12-28", "2026-12-31"))
        assertEquals(listOf("2027-01-30"), days(ev("2026-12-30", Rep.MONTHLY, end = "2027-01-02"), "2027-02-01", "2027-02-02"))
    }

    /** 웹앱에 손으로 넣어 둔 2027년 표와 같은지 */
    @Test fun holidays2027() {
        val web = mapOf("02-06" to "설연휴", "02-07" to "설날", "02-08" to "설연휴", "02-09" to "대체휴일", "05-03" to "대체휴일", "05-13" to "석탄일", "07-19" to "대체휴일", "08-16" to "대체휴일", "09-14" to "추석연휴", "09-15" to "추석", "09-16" to "추석연휴", "10-04" to "대체휴일", "10-11" to "대체휴일", "12-27" to "대체휴일",
            "01-01" to "신정", "03-01" to "삼일절", "05-01" to "노동절", "05-05" to "어린이날", "06-06" to "현충일", "07-17" to "제헌절", "08-15" to "광복절", "10-03" to "개천절", "10-09" to "한글날", "12-25" to "성탄절")
        assertEquals(web.mapKeys { d("2027-" + it.key) }.toSortedMap(), Holidays.year(2027).toSortedMap())
    }
    @Test fun knownSubstitutes() {
        assertEquals("대체휴일", Holidays.of(d("2025-05-06"))) // 어린이날과 부처님오신날이 겹친 해
        assertEquals("대체휴일", Holidays.of(d("2025-10-08"))); assertEquals("대체휴일", Holidays.of(d("2025-03-03"))); assertEquals("대체휴일", Holidays.of(d("2028-10-05")))
        assertNull(Holidays.of(d("2027-06-07")))
    }

    private val today = d("2026-12-24") // 목요일
    private fun q(s: String) = QuickParse.parse(s, today)
    private fun check(s: String, title: String, start: String, rep: Rep? = null, time: String? = null, end: String? = null) {
        val r = q(s); assertEquals(s, listOf(title, start, rep, time, end), listOf(r?.title, r?.start.toString(), r?.repeat, r?.time?.toString(), r?.end?.toString()))
    }
    @Test fun quickInput() {
        check("내일 세탁소", "세탁소", "2026-12-25"); check("1/5 병원", "병원", "2027-01-05"); check("금요일 약속", "약속", "2026-12-25"); check("매월 10일 보험", "보험", "2027-01-10", Rep.MONTHLY)
        check("1월 5일 병원", "병원", "2027-01-05"); check("20일 회비", "회비", "2027-01-20"); check("그냥 할일", "그냥 할일", "2026-12-24"); check("목요일 회의", "회의", "2026-12-24")
        check("내일 병원 10시", "병원", "2026-12-25", time = "10:00"); check("오후 3시 반 회의", "회의", "2026-12-24", time = "15:30"); check("3시 회의", "회의", "2026-12-24", time = "15:00"); check("모레 19:20 영화", "영화", "2026-12-26", time = "19:20")
        check("매주 화 운동 저녁 7시", "운동", "2026-12-29", Rep.WEEKLY, "19:00"); check("12/25~27 캠핑", "캠핑", "2026-12-25", end = "2026-12-27"); check("12/30~1/2 여행", "여행", "2026-12-30", end = "2027-01-02")
        check("다음주 월요일 출근", "출근", "2026-12-28"); check("3일 뒤 반납", "반납", "2026-12-27"); check("매년 3월 5일 생일", "생일", "2027-03-05", Rep.YEARLY); check("밤 12시 불꽃놀이", "불꽃놀이", "2026-12-24", time = "00:00")
        check("2027-02-28 이사", "이사", "2027-02-28"); check("내일 7일차 확인", "7일차 확인", "2026-12-25")
        assertNull(q("13/5 병원")); assertNull(q("  ")); assertNull(q("매월 40일 보험")); assertEquals("내일", q("내일")?.title)
        assertEquals(Cat.MONEY, q("내일 카드값")?.cat); assertEquals(Cat.WORK, q("내일 회의")?.cat); assertEquals(Cat.ME, q("내일 산책")?.cat)
    }
    @Test fun monthlyOnMissingDay() {
        val r = QuickParse.parse("매월 31일 정산", d("2027-02-10"))!!
        val e = Event("a", r.title, start = r.start, repeat = r.repeat, skip = r.skip)
        assertEquals(listOf("2027-02-28", "2027-03-31", "2027-04-30"), days(e, "2027-01-01", "2027-04-30"))
    }

    @Test fun webDocumentRoundTrip() {
        val o = JSONObject("""{"title":"관리비","cat":"money","start":"2026-12-27","end":null,"time":null,"repeat":"monthly","until":null,"memo":"","done":{"2026-12-27":true,"2027-01-27":false},"skip":{},"n":9}""")
        val e = Event.fromJson(o, "abc")!!
        assertEquals(mapOf("2026-12-27" to true), e.done); assertEquals("abc", e.id); assertEquals(e, Event.fromJson(e.toJson()))
        assertEquals(1, Backup.read("""{"abc":$o}""").size); assertEquals("abc", Backup.read("""[{"id":"abc","data":$o}]""")[0].id); assertEquals(2, Backup.read("""{"id":"a","data":$o}${"\n"}{"id":"b","data":$o}""").size)
    }
    @Test fun icsRoundTrip() {
        val a = Event("id1", "캠핑, 가족; 모임", Cat.ME, d("2026-12-25"), d("2026-12-27"), memo = "준비물\n텐트", scope = Scope.SHARED)
        val b = Event("id2", "아주 긴 제목의 병원 예약을 잊지 말고 꼭 챙겨서 다녀와야 하는 날입니다 정말로", Cat.WORK, d("2027-01-31"), time = LocalTime.of(10, 30), repeat = Rep.MONTHLY, until = d("2027-12-31"), skip = mapOf("2027-03-31" to true), scope = Scope.SHARED)
        val s = Backup.toIcs(listOf(a, b)); assertTrue(s.split("\r\n").all { it.toByteArray().size <= 75 })
        assertEquals(listOf(a, b), Backup.fromIcs(s).map { it.copy(n = 0) })
    }

    @Test fun editMovesChecks() {
        Store.init(org.robolectric.RuntimeEnvironment.getApplication())
        val old = ev("2027-01-10", Rep.MONTHLY).copy(done = mapOf("2027-01-10" to true, "2027-02-10" to true)); Store.put(old)
        assertEquals(setOf("2027-01-31", "2027-02-28"), saved(old.copy(start = d("2027-01-31")), old, d("2027-01-10")).done.keys)
        assertEquals(mapOf("once" to true), saved(old.copy(repeat = null), old, d("2027-02-10")).done)
        Store.toggle("mine|x|2027-03-10"); assertEquals(3, saved(old.copy(title = "새 이름"), old, d("2027-01-10")).done.size)
    }
    @Test fun storePersists() {
        val app = org.robolectric.RuntimeEnvironment.getApplication(); Store.init(app)
        val e = ev("2026-12-24").copy(id = "p1", remind = 10); Store.put(e); Store.toggle("mine|p1|2026-12-24"); Store.toggle("phone|77|2026-12-24"); Store.init(app)
        assertEquals(mapOf("once" to true), Store.find("p1")!!.done); assertEquals(10, Store.find("p1")!!.remind); assertTrue("77|2026-12-24" in Store.phoneDone)
        Store.toggle("mine|p1|2026-12-24"); assertTrue(Store.find("p1")!!.done.isEmpty())
    }
}
