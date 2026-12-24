package kr.nago.calendar

import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import kr.nago.calendar.data.*
import kr.nago.calendar.music.Music
import kr.nago.calendar.music.MusicService
import kr.nago.calendar.remind.AlarmReceiver
import kr.nago.calendar.remind.Reminder
import kr.nago.calendar.ui.MainActivity
import kr.nago.calendar.ui.PopupActivity
import kr.nago.calendar.ui.ShareProvider
import kr.nago.calendar.weather.Weather
import kr.nago.calendar.widget.Scene
import kr.nago.calendar.widget.TodoFactory
import kr.nago.calendar.widget.WidgetActions
import kr.nago.calendar.widget.Widgets
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowMediaController
import org.robolectric.shadows.ShadowMediaSessionManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 누르고 받는 흐름: 추가, 체크, 위젯, 알림, 음악, 폰 캘린더, 날씨 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = App::class, qualifiers = "ko-rKR-w400dp-h860dp-420dpi")
class FlowTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val today get() = LocalDate.now()
    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(800))
    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun Activity.views() = all(window.decorView)
    private fun Activity.press(label: String) { views().last { it.contentDescription == label && it.hasOnClickListeners() }.performClick(); idle() }
    /** 오늘 화면에는 앞으로의 회차도 같은 이름으로 있으니 맨 위 것 */
    private fun Activity.pressFirst(label: String) { views().first { it.contentDescription == label && it.hasOnClickListeners() }.performClick(); idle() }
    private fun Activity.says(s: String) = views().any { it is TextView && it.text.contains(s) }
    private fun ev(id: String, day: LocalDate, time: String? = null, remind: Int? = null, rep: Rep? = null) = Event(id, "일정 $id", start = day, time = time?.let(LocalTime::parse), remind = remind, repeat = rep)

    @Test fun addEditDelete() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle()
        a.press("할일 추가"); a.views().filterIsInstance<EditText>().last().setText("매월 10일 보험 9시"); a.press("추가")
        val e = Store.events.single(); assertEquals("보험", e.title); assertEquals(Rep.MONTHLY, e.repeat); assertEquals(LocalTime.of(9, 0), e.time)
        a.press("되돌리기"); assertTrue(Store.events.isEmpty())
        Store.put(ev("m", today, rep = Rep.WEEKLY)); idle(); assertTrue(a.says("일정 m"))
        a.pressFirst("일정 m 완료하기"); assertTrue(Store.find("m")!!.done[today.toString()] == true)
        a.pressFirst("일정 m 열기"); a.views().filterIsInstance<EditText>().first().setText("요가"); a.press("저장"); assertEquals("요가", Store.find("m")!!.title); assertEquals(1, Store.find("m")!!.done.size)
        a.pressFirst("요가 열기"); a.press("이 날부터 그만하기"); assertTrue(Store.events.isEmpty()); a.press("되돌리기"); assertEquals(1, Store.events.size)
        a.pressFirst("요가 열기"); a.press("이 날만 빼기"); assertTrue(Agenda.day(today).isEmpty()); assertEquals(1, Agenda.day(today.plusDays(7)).size)
        for (t in listOf("달력", "통계", "설정", "오늘")) a.press(t)
        a.recreate(); idle()
    }

    /** 시간이 있는 일정을 적으면 알림 권한을 묻는다 */
    @Test fun asksForNotify() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(); assertFalse(Prefs.askedNotify)
        a.press("할일 추가"); a.views().filterIsInstance<EditText>().last().setText("내일 병원 10시"); a.press("추가")
        assertTrue(Prefs.askedNotify); assertEquals(0, Store.events.single().remind); assertEquals(android.Manifest.permission.POST_NOTIFICATIONS, shadowOf(a).lastRequestedPermission.requestedPermissions.single())
    }

    @Test fun popupAdds() {
        val a = Robolectric.buildActivity(PopupActivity::class.java, Intent().putExtra("day", today.plusDays(3).toString())).setup().get(); idle()
        a.views().filterIsInstance<EditText>().last().setText("장보기"); a.press("추가"); assertEquals(today.plusDays(3), Store.events.single().start); assertTrue(a.isFinishing)
    }

    private fun place(i: Int): Int {
        val m = shadowOf(AppWidgetManager.getInstance(app)); val k = Widgets.ALL[i]
        val id = m.createWidget(k.cls, k.layout); m.addBoundWidget(id, AppWidgetManager.getInstance(app).getInstalledProvidersForPackage("kr.nago.calendar", null).firstOrNull { it.provider.className == k.cls.name } ?: android.appwidget.AppWidgetProviderInfo().apply { provider = ComponentName(app, k.cls) })
        return id
    }
    private fun act(what: String, id: Int, arg: String = "", ref: String? = null) { WidgetActions().onReceive(app, Intent(what).putExtra("id", id).putExtra("arg", arg).putExtra("ref", ref)) }

    @Test fun widgetTaps() {
        Store.put(ev("a|b", today)); Store.put(ev("w", today, rep = Rep.WEEKLY)); Store.put(ev("t", today.plusDays(1)))
        val f = TodoFactory(app, 9); f.onDataSetChanged(); assertTrue(f.count >= 3)
        for (n in 0 until f.count) assertNotNull(f.getViewAt(n))
        act("check", 9, ref = "mine|a|b|$today"); assertTrue(Store.find("a|b")!!.done["once"] == true)
        act("check", 9, ref = "mine|w|$today"); assertEquals(setOf(today.toString()), Store.find("w")!!.done.keys)
        act("check", 9, ref = "mine|w|$today"); assertTrue(Store.find("w")!!.done.isEmpty())
        act("month", 9, "2027-02"); assertEquals("2027-02", Widgets.month(9).toString())
        act("day", 9, today.plusDays(1).toString()); assertEquals(today.plusDays(1), Widgets.day(9)); f.onDataSetChanged(); assertEquals(2, f.count.coerceAtLeast(2))
        act("day", 9, ""); assertEquals(today, Widgets.day(9))
        listOf("", "|", "||", "mine|w").forEach { act("check", 9, ref = it) }
    }

    /** 그림이 위젯 한도(화면 1.5장 분량)를 넘으면 위젯이 통째로 안 보인다 */
    private fun memory(w: Int, h: Int) {
        repeat(3) { Store.put(ev("x$it", today)) }
        val dm = app.resources.displayMetrics; val max = 6L * dm.widthPixels * dm.heightPixels
        for (k in Widgets.ALL) for (box in listOf(SizeF(k.w.toFloat(), k.h.toFloat()), SizeF(w.toFloat(), h.toFloat()), SizeF(180f, 60f), SizeF(130f, 240f))) for (analog in listOf(false, true)) {
            Prefs.setWidget(3, "neu", "light", 100, analog)
            val v = Scene(app, k, 3, box).build(); val used = v.javaClass.getMethod("estimateMemoryUsage").invoke(v) as Int
            assertTrue("${k.title} $box: $used / $max", used < max * 8 / 10); assertNotNull(v.apply(app, android.widget.FrameLayout(app)))
        }
    }
    @Test @Config(qualifiers = "ko-rKR-w360dp-h640dp-xhdpi") fun memorySmall() = memory(340, 600)
    @Test @Config(qualifiers = "ko-rKR-w412dp-h915dp-560dpi") fun memoryLarge() = memory(400, 820)
    @Test @Config(qualifiers = "ko-rKR-w880dp-h720dp-420dpi") fun memoryFold() = memory(840, 640)

    private fun notes() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
    @Test fun reminders() {
        val now = today.atTime(10, 0); shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Prefs.digest = false
        Store.put(ev("a", today, "10:30", 30)); Store.put(ev("b", today.plusDays(1), "09:00", 1440)); Store.put(ev("c", today, "11:00", 0)); Store.put(ev("d", today.plusDays(7), null, 10080)); Store.put(ev("e", today, "10:00", null))
        assertEquals(listOf("a"), Reminder.due(now.minusMinutes(1), now).map { it.o.ev.id })
        assertEquals(listOf("b", "d"), Reminder.due(now.minusHours(2), now.minusMinutes(1)).map { it.o.ev.id }.sorted())
        assertEquals(today.atTime(11, 0), Reminder.next(now)); assertEquals(today.plusDays(1).atStartOfDay(), Reminder.next(today.atTime(12, 0)))
        Store.toggle("mine|c|$today"); assertEquals(today.plusDays(1).atStartOfDay(), Reminder.next(now))
        fun ms(t: LocalDateTime) = t.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        Prefs.lastCheck = ms(now.minusMinutes(5)); Reminder.fire(app, now); assertEquals(1, notes().size); assertEquals("일정 a", shadowOf(notes()[0]).contentTitle)
        Reminder.fire(app, now.plusSeconds(20)); assertEquals(1, notes().size) // 두 번 울리지 않는다
        shadowOf(notes()[0].actions[0].actionIntent).savedIntent.let { AlarmReceiver().onReceive(app, it) }
        assertTrue(Store.find("a")!!.done["once"] == true); assertTrue(notes().isEmpty())
        Prefs.digest = true; assertEquals(today.atTime(9, 0), Reminder.next(today.atTime(8, 0)))
        Prefs.lastCheck = ms(today.atTime(8, 50)); Reminder.fire(app, today.atTime(9, 0)); assertEquals("오늘 할일 1개", shadowOf(notes().single { it.channelId == "digest" }).contentTitle)
    }

    /** 이미 지난 시각의 일정을 새로 적으면 나중에 뒤늦게 울리지 않는다 */
    @Test fun noLateRing() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS); Prefs.digest = false
        Prefs.lastCheck = System.currentTimeMillis() - 6 * 3600_000; Prefs.nextAlarm = System.currentTimeMillis() + 3600_000
        val t = LocalDateTime.now().minusHours(1); Store.put(Event("p", "지난 것", start = t.toLocalDate(), time = t.toLocalTime(), remind = 0))
        Reminder.fire(app, LocalDateTime.now().plusMinutes(1)); assertTrue(notes().isEmpty())
    }

    @Test fun musicWithoutPermission() {
        assertFalse(Music.allowed()); Music.send(Music.Cmd.TOGGLE)
        assertEquals(2, shadowOf(app.getSystemService(AudioManager::class.java)).dispatchedMediaKeyEvents.size)
    }

    /** 폰에서 바로 설치하는 기본 버전: 알림 접근을 아예 선언하지 않는다 */
    @Test fun musicBasic() {
        shadowOf(app.packageManager).removeService(ComponentName(app, MusicService::class.java))
        assertFalse(Music.readable); assertFalse(Music.allowed()); Music.start()
        val am = shadowOf(app.getSystemService(AudioManager::class.java)); var told = 0; val f = { told++; Unit }; Music.listen(f)
        am.setIsMusicActive(true); am.setActivePlaybackConfigurationsFor(listOf(android.media.AudioAttributes.Builder().build()), true); idle(); assertTrue(told > 0); Music.unlisten(f)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle()
        assertTrue(a.says("음악 재생 중")); assertFalse(a.views().any { it.contentDescription == "알림 접근 켜기" })
        a.press("일시정지"); assertEquals(2, am.dispatchedMediaKeyEvents.size)
        a.press("음악 앱 열기"); assertEquals(Intent.CATEGORY_APP_MUSIC, shadowOf(a).nextStartedActivity.selector!!.categories.single())
        a.press("설정"); assertTrue(a.says("이 버전은 곡 제목과"))
        act("music", 9, "NEXT"); assertEquals(4, am.dispatchedMediaKeyEvents.size); assertNotNull(Scene(app, Widgets.ALL[4], 9, SizeF(330f, 84f)).build().apply(app, android.widget.FrameLayout(app)))
    }

    @Test fun musicWithPermission() {
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java)); nm.setNotificationListenerAccessGranted(ComponentName(app, MusicService::class.java), true)
        assertTrue(Music.allowed())
        val s = MediaSession(app, "t"); val c = MediaController(app, s.sessionToken); val sc = Shadow.extract<ShadowMediaController>(c)
        val art = Bitmap.createBitmap(500, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }
        fun meta(t: String) = MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, t).putString(MediaMetadata.METADATA_KEY_ARTIST, "가수").putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).putLong(MediaMetadata.METADATA_KEY_DURATION, 180000).build()
        fun state(x: Int) = PlaybackState.Builder().setState(x, 1000, 1f).setActions(PlaybackState.ACTION_SEEK_TO).build()
        sc.setMetadata(meta("첫 곡")); sc.setPlaybackState(state(PlaybackState.STATE_PLAYING)); sc.setPackageName("kr.nago.calendar")
        Shadow.extract<ShadowMediaSessionManager>(app.getSystemService(MediaSessionManager::class.java)).addController(c)
        Music.start(); idle()
        val t = Music.track!!; assertEquals("첫 곡", t.title); assertEquals("가수", t.artist); assertTrue(t.playing); assertEquals(256, t.art!!.width); assertTrue(Music.canSeek())
        var told = 0; val f = { told++; Unit }; Music.listen(f)
        sc.executeOnMetadataChanged(meta("첫 곡")); idle(); assertEquals(0, told) // 같은 곡이면 위젯을 다시 그리지 않는다
        sc.executeOnMetadataChanged(meta("둘째 곡")); idle(); assertEquals("둘째 곡", Music.track!!.title); assertTrue(told > 0)
        sc.setPlaybackState(state(PlaybackState.STATE_PAUSED)); sc.executeOnPlaybackStateChanged(state(PlaybackState.STATE_PAUSED)); idle(); assertFalse(Music.track!!.playing)
        Music.unlisten(f); MusicService().onListenerDisconnected(); assertNull(Music.track)
    }

    class FakeCalendar : ContentProvider() {
        override fun onCreate() = true
        override fun query(u: Uri, cols: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor {
            val c = MatrixCursor(cols!!); val z = java.time.ZoneId.systemDefault(); val d = LocalDate.now()
            fun at(day: LocalDate, h: Int) = day.atTime(h, 0).atZone(z).toInstant().toEpochMilli()
            if (u.path!!.startsWith("/calendars")) { c.addRow(arrayOf<Any>("1", "내 캘린더", "나", 0x336699)); return c }
            c.addRow(arrayOf<Any?>("11", "치과", at(d, 15), at(d, 16), 0, 0x3366AA, "1", null))
            c.addRow(arrayOf<Any?>("12", "여행", d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), d.plusDays(3).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), 1, 0xAA3366, "2", null))
            return c
        }
        override fun getType(u: Uri) = ""; override fun insert(u: Uri, v: ContentValues?) = null; override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0; override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
    }
    @Test fun phoneCalendar() {
        assertTrue(Agenda.day(today).isEmpty())
        Robolectric.buildContentProvider(FakeCalendar::class.java).create("com.android.calendar")
        shadowOf(app).grantPermissions(android.Manifest.permission.READ_CALENDAR); Prefs.phoneCal = true; PhoneCal.clear()
        val l = Agenda.day(today); assertEquals(listOf("여행", "치과"), l.map { it.ev.title }); assertEquals(today.plusDays(2), l[0].e); assertEquals(LocalTime.of(15, 0), l[1].ev.time)
        Store.toggle(l[1].ref); assertTrue(Agenda.day(today)[1].done); Store.init(app); assertTrue(Agenda.day(today)[1].done)
        Prefs.hiddenCals = setOf("2"); assertEquals(1, Agenda.day(today).size); assertEquals(0, Agenda.late(today).size); assertEquals("내 캘린더", PhoneCal.calendars().single().name)
    }

    @Test fun weatherParse() {
        val o = JSONObject("""{"timezone":"Asia/Seoul","current":{"time":"2026-12-24T14:15","interval":900,"temperature_2m":-3.6,"apparent_temperature":-8.2,"relative_humidity_2m":41,"weather_code":71,"is_day":1,"wind_speed_10m":12.4},
            "hourly":{"time":["2026-12-24T00:00","2026-12-24T01:00"],"temperature_2m":[-5.5,null],"weather_code":[3,71],"precipitation_probability":[0,null]},
            "daily":{"time":["2026-12-24","2026-12-25"],"weather_code":[71,0],"temperature_2m_max":[-1.4,2.5],"temperature_2m_min":[-9.6,-7.0],"precipitation_probability_max":[88,3]}}""")
        val w = Weather.parse(o, "서울", 1)
        assertEquals(listOf(-4, -8, 41, 12), listOf(w.temp, w.feels, w.humidity, w.wind)); assertEquals("눈", w.label); assertEquals(2, w.hours.size); assertEquals(LocalDate.parse("2026-12-25"), w.days[1].d); assertEquals(-10, w.days[0].lo); assertEquals(88, w.days[0].rain)
    }

    /** 실제 날씨 서버. LIVE=1 일 때만 */
    @Test fun weatherLive() {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1")
        val repo = kr.nago.calendar.weather.WeatherRepo; var ok = false
        repo.now = null; var tries = 0
        while (!ok && tries++ < 3) { val l = java.util.concurrent.CountDownLatch(1); repo.refresh(true) { ok = it; l.countDown() }; l.await(30, java.util.concurrent.TimeUnit.SECONDS) }
        val w = repo.now; assertNotNull(repo.error, w); println("실제 날씨: ${w!!.place} ${w.temp}° ${w.label} 체감 ${w.feels}° 습도 ${w.humidity}% 바람 ${w.wind} 오늘 ${w.today()} 시간 ${w.hours.size} 날 ${w.days.size}")
        assertEquals(7, w.days.size); assertEquals(168, w.hours.size); assertNotNull(w.today(w.days[0].d)); assertTrue(w.temp in -40..45)
        repo.now = null; repo.init(app); assertEquals(w.temp, repo.now!!.temp) // 저장했다가 다시 읽기
        for (q in listOf("수원", "속초", "Tokyo")) { val r = repo.search(q); println("$q → " + r.joinToString { "${it.name}(${it.area})" }); assertTrue(q, r.isNotEmpty()) }
    }

    /** 보낸 파일을 그대로 다시 열어 가져온다 */
    @Test fun shareAndImport() {
        Store.put(ev("s", today.plusDays(2), "18:30", rep = Rep.WEEKLY).copy(scope = Scope.SHARED, memo = "2번 출구, 우산"))
        val ics = Backup.toIcs(Store.events); val u = ShareProvider.put(app, "a.ics", ics); assertEquals("content", u.scheme)
        Store.delete("s"); shadowOf(app.contentResolver).registerInputStream(Uri.parse("content://x/a.ics"), ics.byteInputStream())
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_VIEW, Uri.parse("content://x/a.ics"))).setup().get(); idle()
        assertTrue(a.says("일정 1개 가져오기")); a.press("가져오기")
        val e = Store.events.single(); assertEquals("2번 출구, 우산", e.memo); assertEquals(Rep.WEEKLY, e.repeat); assertEquals(LocalTime.of(18, 30), e.time)
    }

    @Test fun brokenFileIsKept() {
        java.io.File(app.filesDir, "events.json").writeText("{깨진"); Store.init(app); assertTrue(Store.events.isEmpty())
        assertTrue(java.io.File(app.filesDir, "events.broken.json").readText().startsWith("{깨진")); Store.put(ev("n", today)); Store.init(app); assertEquals(1, Store.events.size)
    }
}
