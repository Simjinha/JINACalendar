package kr.nago.calendar.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/** 일정 저장소. 파일 하나(events.json)에 모두 담고, 바뀔 때마다 통째로 원자적으로 쓴다 */
object Store {
    private lateinit var file: AtomicFile
    private lateinit var broken: File
    private val lock = Any()

    @Volatile var events: List<Event> = emptyList(); private set

    /** 폰 캘린더 일정의 체크 기록. "일정id|시작일" */
    @Volatile var phoneDone: Set<String> = emptySet(); private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    fun listen(f: () -> Unit) { listeners += f }
    fun unlisten(f: () -> Unit) { listeners -= f }
    fun changed() = listeners.forEach { it() }

    fun init(ctx: Context) = synchronized(lock) {
        val f = File(ctx.applicationContext.filesDir, "events.json")
        file = AtomicFile(f); broken = File(f.parentFile, "events.broken.json")
        events = emptyList(); phoneDone = emptySet()
        try {
            if (f.exists() || File(f.path + ".bak").exists()) {
                val o = JSONObject(String(file.readFully()))
                events = Backup.events(o)
                phoneDone = o.optJSONArray("phoneDone")?.let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } } ?: emptySet()
            }
        } catch (e: Exception) {
            // 읽지 못한 파일은 지우지 않고 옆에 남겨 둔다
            Log.e("Nago", "저장 파일을 읽지 못함", e)
            runCatching { f.copyTo(broken, overwrite = true) }
        }
    }

    fun json(): JSONObject = JSONObject().apply {
        put("app", "nago-calendar"); put("v", 1)
        put("events", JSONArray().apply { events.forEach { put(it.toJson()) } })
        put("phoneDone", JSONArray(phoneDone.toList()))
    }

    private fun save() {
        val out = file.startWrite()
        try { out.write(json().toString().toByteArray()); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out); throw e }
    }

    private fun edit(f: (List<Event>) -> List<Event>) {
        synchronized(lock) { events = f(events); save() }
        changed()
    }

    fun newId() = UUID.randomUUID().toString().replace("-", "").take(20)
    fun find(id: String) = events.firstOrNull { it.id == id }
    fun put(ev: Event) = edit { l -> if (l.any { it.id == ev.id }) l.map { if (it.id == ev.id) ev else it } else l + ev }
    fun delete(id: String) = edit { l -> l.filter { it.id != id } }

    /** 가져오기. 같은 id는 새것으로 바꾼다 */
    fun merge(list: List<Event>) = edit { l -> val ids = list.map { it.id }.toSet(); l.filter { it.id !in ids } + list }

    /** 회차 주소(ref)로 체크를 뒤집는다. [to]를 주면 그 값으로 맞춘다 */
    fun toggle(ref: String, to: Boolean? = null) {
        val scope = ref.substringBefore('|'); val day = ref.substringAfterLast('|')
        if (ref.length < scope.length + day.length + 3) return
        val id = ref.substring(scope.length + 1, ref.length - day.length - 1)
        if (scope == Scope.PHONE.key) {
            synchronized(lock) {
                val k = "$id|$day"
                val on = to ?: (k !in phoneDone)
                // 1년 넘게 지난 체크 기록은 정리한다
                val old = LocalDate.now().minusDays(400)
                phoneDone = (if (on) phoneDone + k else phoneDone - k).filterTo(HashSet()) { (Event.day(it.substringAfterLast('|')) ?: old) >= old }
                save()
            }
            changed(); return
        }
        edit { l ->
            l.map { ev ->
                if (ev.id != id) return@map ev
                val k = if (ev.repeat != null) day else "once"
                val on = to ?: (ev.done[k] != true)
                ev.copy(done = if (on) ev.done + (k to true) else ev.done - k)
            }
        }
    }
}
