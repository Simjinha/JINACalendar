package kr.nago.calendar.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

enum class Cat(val key: String, val label: String) {
    MONEY("money", "돈"), ME("me", "개인"), WORK("work", "일");

    companion object {
        fun of(k: String?) = entries.firstOrNull { it.key == k } ?: ME
    }
}

enum class Rep(val key: String, val label: String) {
    WEEKLY("weekly", "매주"), MONTHLY("monthly", "매월"), YEARLY("yearly", "매년");

    companion object {
        fun of(k: String?) = entries.firstOrNull { it.key == k }
    }
}

/** 나만 보는 일정, 함께 보는 일정, 폰 캘린더에서 읽어 온 일정 */
enum class Scope(val key: String) { MINE("mine"), SHARED("shared"), PHONE("phone") }

/**
 * 일정 하나. 필드 이름과 뜻은 웹앱 "체크 달력"의 문서와 같아서 백업 파일을 그대로 주고받을 수 있다.
 * 반복 일정의 done/skip 열쇠는 회차 시작일, 단발 일정의 done 열쇠는 "once".
 */
data class Event(
    val id: String,
    val title: String,
    val cat: Cat = Cat.ME,
    val start: LocalDate,
    val end: LocalDate? = null,
    val time: LocalTime? = null,
    val repeat: Rep? = null,
    val until: LocalDate? = null,
    val memo: String = "",
    val done: Map<String, Boolean> = emptyMap(),
    val skip: Map<String, Boolean> = emptyMap(),
    val n: Long = 0,
    val scope: Scope = Scope.MINE,
    /** 몇 분 전에 알릴지. null이면 알리지 않는다. 시간이 없는 일정은 아침 알림 시각이 기준 */
    val remind: Int? = null,
    /** 폰 캘린더 일정의 원래 색 */
    val color: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("cat", cat.key); put("start", start.toString())
        put("end", end?.toString() ?: JSONObject.NULL)
        put("time", time?.let { "%02d:%02d".format(it.hour, it.minute) } ?: JSONObject.NULL)
        put("repeat", repeat?.key ?: JSONObject.NULL); put("until", until?.toString() ?: JSONObject.NULL)
        put("memo", memo); put("done", marks(done)); put("skip", marks(skip)); put("n", n)
        put("scope", scope.key); put("remind", remind ?: JSONObject.NULL)
    }

    companion object {
        private fun marks(m: Map<String, Boolean>) = JSONObject().apply { m.forEach { (k, v) -> if (v) put(k, true) } }
        private fun JSONObject.str(k: String) = if (isNull(k)) null else optString(k).ifBlank { null }
        private fun marks(o: JSONObject?): Map<String, Boolean> =
            o?.keys()?.asSequence()?.filter { o.optBoolean(it) }?.associateWith { true } ?: emptyMap()

        fun day(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        /** 필수 칸(제목, 시작일)이 없으면 null */
        fun fromJson(o: JSONObject, fallbackId: String? = null): Event? {
            val title = o.str("title") ?: return null
            val start = day(o.str("start")) ?: return null
            val id = o.str("id") ?: fallbackId ?: return null
            return Event(
                id, title, Cat.of(o.str("cat")), start,
                day(o.str("end"))?.takeIf { it > start },
                o.str("time")?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
                Rep.of(o.str("repeat")), day(o.str("until")), o.str("memo") ?: "",
                marks(o.optJSONObject("done")), marks(o.optJSONObject("skip")), o.optLong("n"),
                if (o.str("scope") == Scope.SHARED.key) Scope.SHARED else Scope.MINE,
                if (o.isNull("remind")) null else o.optInt("remind"),
            )
        }
    }
}

/** 일정의 한 회차 */
data class Occ(val ev: Event, val s: LocalDate, val e: LocalDate) {
    val key: String get() = if (ev.scope == Scope.PHONE || ev.repeat != null) s.toString() else "once"
    val done: Boolean get() = ev.done[key] == true
    val multi: Boolean get() = e > s

    /** 화면과 위젯이 회차를 가리킬 때 쓰는 주소 */
    val ref: String get() = "${ev.scope.key}|${ev.id}|$s"
}
