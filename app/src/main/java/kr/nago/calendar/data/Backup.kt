package kr.nago.calendar.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** 백업(JSON)과 일정 보내기(ICS) */
object Backup {
    /** 앱 백업 {events:[…]} 또는 웹앱 문서 묶음 {id:{…}} 을 읽는다 */
    fun events(o: JSONObject): List<Event> {
        o.optJSONArray("events")?.let { return events(it) }
        return o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { Event.fromJson(it, k) } }.toList()
    }

    fun events(a: JSONArray): List<Event> = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull {
        // 웹앱 내려받기 형식 {id, data:{…}} 도 받는다
        val inner = it.optJSONObject("data")
        if (inner != null) Event.fromJson(inner, it.optString("id").ifBlank { null } ?: Store.newId()) else Event.fromJson(it, Store.newId())
    }

    /** 파일 내용이 무엇이든(JSON 객체, 배열, 줄마다 JSON, ICS) 일정 목록으로 */
    fun read(text: String): List<Event> {
        val t = text.trim().removePrefix("\uFEFF")
        return when {
            t.startsWith("BEGIN:VCALENDAR") -> fromIcs(t)
            t.startsWith("[") -> events(JSONArray(t))
            t.startsWith("{") -> {
                // 줄마다 문서 하나씩 있는 파일인지 먼저 본다
                val lines = t.lines().filter { it.isNotBlank() }
                if (lines.size > 1 && lines.all { it.startsWith("{") && it.trimEnd().endsWith("}") }) events(JSONArray(lines.map { JSONObject(it) }))
                else JSONObject(t).let { o -> if (o.has("title")) events(JSONArray(listOf(o))) else events(o) }
            }
            else -> throw IllegalArgumentException("알 수 없는 파일")
        }
    }

    private val D = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val UID = "@nago"
    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")
    private fun unesc(s: String) = Regex("\\\\(.)").replace(s) { if (it.groupValues[1] in "nN") "\n" else it.groupValues[1] }

    /** 한 줄은 75바이트까지. UTF-8 글자 중간을 자르지 않는다 */
    private fun fold(line: String): String {
        val out = StringBuilder(); var n = 0
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i); val size = String(Character.toChars(cp)).toByteArray().size
            if (n + size > 73) { out.append("\r\n "); n = 1 }
            out.appendCodePoint(cp); n += size; i += Character.charCount(cp)
        }
        return out.toString()
    }

    fun toIcs(list: List<Event>): String {
        val l = arrayListOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Nago Calendar//KO", "CALSCALE:GREGORIAN")
        for (e in list) {
            val stop = e.end ?: e.start
            l += "BEGIN:VEVENT"; l += "UID:${e.id}$UID"; l += "DTSTAMP:${e.start.format(D)}T000000Z"
            l += "SUMMARY:${esc(e.title)}"
            if (e.time == null) {
                l += "DTSTART;VALUE=DATE:${e.start.format(D)}"; l += "DTEND;VALUE=DATE:${stop.plusDays(1).format(D)}"
            } else {
                val t = "%02d%02d00".format(e.time.hour, e.time.minute)
                l += "DTSTART:${e.start.format(D)}T$t"; l += "DTEND:${stop.format(D)}T$t"
            }
            e.repeat?.let { r ->
                val u = e.until?.let { ";UNTIL=" + it.format(D) + if (e.time != null) "T235959" else "" } ?: ""
                // 29~31일 매월 반복은 짧은 달에 말일로 (다른 달력 앱에서도 같은 날에 보이게)
                val dom = if (r == Rep.MONTHLY && e.start.dayOfMonth > 28) ";BYMONTHDAY=" + (28..e.start.dayOfMonth).joinToString(",") + ";BYSETPOS=-1" else ""
                l += "RRULE:FREQ=${r.key.uppercase()}$dom$u"
            }
            e.skip.keys.sorted().mapNotNull(Event::day).forEach {
                l += if (e.time == null) "EXDATE;VALUE=DATE:${it.format(D)}" else "EXDATE:${it.format(D)}T%02d%02d00".format(e.time.hour, e.time.minute)
            }
            if (e.memo.isNotBlank()) l += "DESCRIPTION:${esc(e.memo)}"
            l += "CATEGORIES:${e.cat.key}"; l += "END:VEVENT"
        }
        l += "END:VCALENDAR"
        return l.joinToString("\r\n", postfix = "\r\n") { fold(it) }
    }

    private fun icsDay(v: String): LocalDate? = runCatching { LocalDate.parse(v.take(8), D) }.getOrNull()

    /** 받은 일정은 함께 보는 일정으로 넣는다 */
    fun fromIcs(text: String): List<Event> {
        val lines = text.replace("\r\n", "\n").replace(Regex("\n[ \t]"), "").split("\n")
        val out = ArrayList<Event>(); var cur: HashMap<String, String>? = null; val ex = ArrayList<String>()
        for (line in lines) {
            when {
                line == "BEGIN:VEVENT" -> { cur = HashMap(); ex.clear() }
                line == "END:VEVENT" -> {
                    val m = cur ?: continue; cur = null
                    val raw = m["DTSTART"] ?: continue
                    val (start, time) = moment(raw) ?: continue
                    val (e0, eTime) = m["DTEND"]?.let(::moment) ?: (start to time)
                    // 하루 종일 일정의 DTEND는 다음 날, 자정에 끝나는 일정도 전날까지로 본다
                    val end = if (time == null || eTime == LocalTime.MIDNIGHT && e0 > start) e0.minusDays(1) else e0
                    val rule = m["RRULE"]?.split(";")?.associate { it.substringBefore("=") to it.substringAfter("=") } ?: emptyMap()
                    val uid = m["UID"].orEmpty()
                    out += Event(
                        if (uid.endsWith(UID)) uid.removeSuffix(UID) else "ics" + Integer.toHexString((uid + raw).hashCode()),
                        unesc(m["SUMMARY"] ?: "제목 없음"), Cat.of(m["CATEGORIES"]), start, end.takeIf { it > start }, time,
                        Rep.of(rule["FREQ"]?.lowercase()), rule["UNTIL"]?.let(::icsDay), unesc(m["DESCRIPTION"] ?: ""),
                        skip = ex.associateWith { true }, n = System.currentTimeMillis() + out.size, scope = Scope.SHARED,
                    )
                }
                cur != null && ":" in line -> {
                    val k = line.substringBefore(":").substringBefore(";"); val v = line.substringAfter(":")
                    if (k == "EXDATE") v.split(",").mapNotNull(::icsDay).forEach { ex += it.toString() } else cur.putIfAbsent(k, v)
                }
            }
        }
        return out
    }

    private fun moment(v: String): Pair<LocalDate, LocalTime?>? {
        val d = icsDay(v) ?: return null
        val t = v.substringAfter('T', "").takeIf { it.length >= 4 } ?: return d to null
        val time = runCatching { LocalTime.of(t.substring(0, 2).toInt(), t.substring(2, 4).toInt()) }.getOrNull() ?: return d to null
        if (!v.endsWith("Z")) return d to time
        val local = d.atTime(time).atZone(java.time.ZoneOffset.UTC).withZoneSameInstant(java.time.ZoneId.systemDefault())
        return local.toLocalDate() to local.toLocalTime()
    }
}
