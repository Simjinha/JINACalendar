package kr.nago.calendar.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** 폰 캘린더(구글, 삼성 등) 일정을 읽어 함께 보여준다. 폰 캘린더 쪽은 고치지 않고, 체크만 앱에 남긴다 */
object PhoneCal {
    data class Cal(val id: String, val name: String, val account: String, val color: Int)

    private lateinit var app: Context
    private var watching = false
    private val cache = HashMap<String, List<Occ>>()

    fun init(ctx: Context) { app = ctx.applicationContext; watch() }

    fun allowed() = app.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    val on get() = Prefs.phoneCal && allowed()

    fun clear() = synchronized(cache) { cache.clear() }

    /** 폰 캘린더가 바뀌면 화면과 위젯도 다시 그린다 */
    fun watch() {
        if (watching || !on) return
        watching = true
        app.contentResolver.registerContentObserver(android.provider.CalendarContract.CONTENT_URI, true, object : ContentObserver(Handler(Looper.getMainLooper())) {
            private val later = Handler(Looper.getMainLooper())
            private val run = Runnable { clear(); Store.changed() }
            override fun onChange(self: Boolean) { later.removeCallbacks(run); later.postDelayed(run, 800) }
        })
    }

    fun calendars(): List<Cal> = if (!allowed()) emptyList() else query(Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.CALENDAR_COLOR), Calendars.VISIBLE + "=1") {
        Cal(it.getString(0), it.getString(1) ?: "캘린더", it.getString(2) ?: "", it.getInt(3) or (0xFF shl 24))
    }

    private fun <T> query(uri: android.net.Uri, cols: Array<String>, where: String?, f: (android.database.Cursor) -> T?): List<T> = try {
        app.contentResolver.query(uri, cols, where, null, null)?.use { c -> buildList { while (c.moveToNext()) f(c)?.let { add(it) } } } ?: emptyList()
    } catch (e: Exception) { Log.w("Nago", "폰 캘린더를 읽지 못함", e); emptyList() }

    fun occ(from: LocalDate, to: LocalDate): List<Occ> {
        if (!on) return emptyList()
        val raw = synchronized(cache) { cache["$from$to"] } ?: read(from, to).also { synchronized(cache) { if (cache.size > 40) cache.clear(); cache["$from$to"] = it } }
        val hidden = Prefs.hiddenCals; val done = Store.phoneDone
        return raw.filter { it.ev.memo !in hidden }.map { o ->
            val k = o.s.toString()
            if ("${o.ev.id}|$k" in done) o.copy(ev = o.ev.copy(done = mapOf(k to true))) else o
        }
    }

    private fun read(from: LocalDate, to: LocalDate): List<Occ> {
        val zone = ZoneId.systemDefault()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            // 하루 종일 일정은 UTC로 저장되므로 앞뒤로 하루 넉넉히 읽고 아래에서 거른다
            ContentUris.appendId(it, from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            ContentUris.appendId(it, to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli())
        }.build()
        val cols = arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.DISPLAY_COLOR, Instances.CALENDAR_ID, Instances.RRULE)
        return query(uri, cols, Instances.VISIBLE + "=1") { c ->
            val all = c.getInt(4) == 1
            val z = if (all) ZoneOffset.UTC else zone
            val b = Instant.ofEpochMilli(c.getLong(2)).atZone(z)
            val e = Instant.ofEpochMilli(maxOf(c.getLong(2), c.getLong(3) - 1)).atZone(z)
            val s = b.toLocalDate(); val end = maxOf(s, e.toLocalDate())
            if (end < from || s > to) return@query null
            // memo 칸에 캘린더 id를 담아 숨김 여부를 가린다
            Occ(Event(c.getString(0), c.getString(1)?.ifBlank { null } ?: "제목 없음", Cat.ME, s, end.takeIf { it > s }, if (all) null else b.toLocalTime().withSecond(0).withNano(0),
                memo = c.getString(6), scope = Scope.PHONE, color = c.getInt(5) or (0xFF shl 24)), s, end)
        }
    }
}
