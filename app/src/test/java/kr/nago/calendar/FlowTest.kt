package kr.nago.calendar

import kr.nago.calendar.theme.Wall
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.theme.Style
import kr.nago.calendar.theme.Pen
import android.graphics.RectF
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
import kr.nago.calendar.ui.WidgetConfigActivity
import kr.nago.calendar.ui.ShareProvider
import kr.nago.calendar.weather.Weather
import kr.nago.calendar.widget.Form
import kr.nago.calendar.widget.MusicArt
import kr.nago.calendar.widget.Scene
import kr.nago.calendar.widget.Skin
import kr.nago.calendar.widget.Spot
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
    @get:org.junit.Rule val settle = Settle()
    private val app get() = RuntimeEnvironment.getApplication()
    private val today get() = LocalDate.now()
    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(800))
    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun Activity.views() = all(window.decorView)
    private fun Activity.press(label: String) { if (views().none { it.contentDescription == label && it.hasOnClickListeners() }) throw AssertionError("'$label' 없음: " + views().filter { it.hasOnClickListeners() }.map { it.contentDescription })
        views().last { it.contentDescription == label && it.hasOnClickListeners() }.performClick(); idle() }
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

    /** 뮤직 위젯은 줄일 수 있는 가장 작은 크기부터 누르는 칸이 위젯 안에 있고, 단추끼리 겹치지 않고, 누르기에 너무 작지 않다 */
    @Test fun musicSpots() {
        val pen = Pen(app, Theme.clear(Theme.get(Style.PLANNER, true), .4f)); val bad = ArrayList<String>()
        for (skin in Skin.entries) for (w in 120..840 step 12) for (h in 50..640 step 10) {
            if (skin == Skin.LP && w < 180 && h < 76) continue // 놓을 수 없는 크기
            val form = MusicArt.form(skin, w.toFloat(), h.toFloat()); val m = MusicArt(pen, skin, w.toFloat(), h.toFloat(), form, 24f); val at = "$skin-$form ${w}x$h"
            for ((s, r) in m.spots) if (r.left < -.5f || r.top < -.5f || r.right > w + .5f || r.bottom > h + .5f || r.width() <= 0 || r.height() <= 0) bad += "$at $s 밖 $r"
            val keys = listOf(Spot.PREV, Spot.PLAY, Spot.NEXT, Spot.LIST, Spot.UP, Spot.DOWN).mapNotNull { s -> m.spots[s]?.let { s to it } }
            for (i in keys.indices) for (j in 0 until i) if (RectF(keys[i].second).apply { inset(1f, 1f) }.intersect(keys[j].second)) bad += "$at ${keys[i].first} ${keys[j].first} 겹침"
            for (s in listOf(Spot.PREV, Spot.PLAY, Spot.NEXT)) { val r = m.spots[s]; if (r == null || minOf(r.width(), r.height()) < 24f) bad += "$at $s 작음 ${r?.width()}" }
        }
        assertTrue("${bad.size}개 " + bad.groupBy { it.substringBefore(' ') }.values.joinToString(" ; ") { g -> "${g.size}: " + (g.take(3) + g.takeLast(3)).joinToString() }, bad.isEmpty())
    }

    /** 플레이어 모양을 바꾸면 저장되고 위젯에 바로 나타난다. 올인원에서는 턴테이블과 카세트만 */
    @Test fun playerShape() {
        for ((i, k) in Widgets.ALL.withIndex()) {
            val id = place(i); val c = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup().get(); idle()
            assertEquals(k.title, k.music, c.says("플레이어 모양")); if (k.music) {
                assertEquals(!k.clock, c.views().any { it.contentDescription == "클릭휠" || it is TextView && it.text == "클릭휠" })
                c.press("카세트"); assertEquals("tape", Prefs.widgetDeck(id)); val tape = Scene(app, k, id, SizeF(340f, 180f)); if (!k.clock) assertEquals(Form.DECK, tape.deck.form)
                c.press("턴테이블"); assertEquals("lp", Prefs.widgetDeck(id)); if (!k.clock) assertEquals(Form.STACK, Scene(app, k, id, SizeF(340f, 180f)).deck.form)
            }
            Prefs.dropWidget(id); assertEquals("", Prefs.widgetDeck(id)); c.finish()
        }
    }

    /** 앱 안 플레이어: 카세트와 LP, 곡 정보를 못 읽을 때 다음 곡을 누르면 임시 커버가 넘어간다 */
    @Test fun playerCard() {
        for (s in listOf("tape", "lp")) {
            Prefs.player = s; Prefs.cover = 4; val a = Robolectric.buildActivity(MainActivity::class.java, Intent().putExtra("tab", "TODAY")).setup().get(); idle()
            assertTrue(s, a.views().any { it is kr.nago.calendar.ui.PlayerView && it.width > 0 && it.height > 0 }); a.press("다음 곡"); assertEquals(0, Prefs.cover); a.press("이전 곡"); assertEquals(4, Prefs.cover); a.finish()
        }
    }

    /** 배경화면 밝기 판단과 글자 대비 */
    @Test fun readable() {
        assertTrue(Wall.dark(listOf(0xFF0B0A0C.toInt(), 0xFF4A413C.toInt(), 0xFF8A7A6C.toInt()))); assertFalse(Wall.dark(listOf(0xFFF2EEE6.toInt(), 0xFFD5E2EC.toInt()))); assertTrue(Wall.dark(listOf(0xFF7E8790.toInt())))
        val bad = sortedSetOf<String>()
        fun need(what: String, ink: Int, back: Int, least: Double) { val k = Theme.contrast(ink, back); if (k < least) bad += "$what ${Integer.toHexString(ink)}/${Integer.toHexString(back)} ${"%.2f".format(k)}" }
        for (s in Style.entries) for (dark in listOf(false, true)) for (a in -1..5) {
            val p = Theme.get(s, dark, a); val back = Theme.over(p.panel, p.base[p.base.size / 2])
            need("$s $dark $a 단추", p.onPri, p.pri, 4.5)
            for ((n, c) in listOf("돈" to p.money, "개인" to p.me, "일" to p.work)) { need("$s $dark $n 진한 띠", c.onSolid, c.solid, 4.5); need("$s $dark $n 옅은 띠", c.text, Theme.over(c.tint, back), 4.5) }
            for ((n, c) in listOf("일요일" to p.sun, "토요일" to p.sat, "글자" to p.ink, "작은 글자" to p.soft)) need("$s $dark $n", c, back, 4.5)
            // 테마를 입힌 위젯. 뮤직 위젯은 몸체에 강조색이 한 겹 더 돈다
            if (s != Style.WHITE) for (g in listOf(.2f, .5f, .7f, .8f, 1f)) { val q = Theme.tint(p, g); for (w in if (dark) listOf(0xFF000000.toInt(), 0xFF3A342F.toInt(), 0xFF5A5F66.toInt()) else listOf(-1, 0xFFDDE6EE.toInt(), 0xFFC9C2B4.toInt())) {
                val at = Theme.over(q.panel, w); val body = Theme.over(Theme.alpha(q.wash, g), at)
                for ((n, c) in listOf("글자" to q.ink, "작은 글자" to q.soft)) { need("$s $dark $a 테마 위젯 $g $n", c, at, 4.5); need("$s $dark $a 뮤직 몸체 $g $n", c, body, 4.5) }
                for ((n, c) in listOf("돈" to q.money, "개인" to q.me, "일" to q.work)) need("$s $dark 테마 위젯 $g $n 띠", c.text, Theme.over(c.tint, at), 4.5)
            } }
            // 위젯: 어두운 배경에는 밝은 글자, 밝은 배경에는 어두운 글자
            for (g in listOf(.2f, .4f, 1f)) { val q = Theme.clear(p, g); for (w in if (dark) listOf(0xFF000000.toInt(), 0xFF3A342F.toInt(), 0xFF5A5F66.toInt()) else listOf(-1, 0xFFDDE6EE.toInt(), 0xFFC9C2B4.toInt())) for ((n, c) in listOf("글자" to q.ink, "작은 글자" to q.soft)) need("$s $dark 위젯 $g $n", c, Theme.over(q.panel, w), 4.5) }
        }
        // 화이트: 어떤 배경화면에서도 100%면 하얗고, 비치게 해도 글자가 읽힌다
        for (a in -1..5) for (g in 0..20) for (w in listOf(0xFF000000.toInt(), 0xFF24201E.toInt(), 0xFF3A342F.toInt(), 0xFFC9C2B4.toInt(), 0xFFDDE6EE.toInt(), -1)) {
            val q = Theme.snow(g / 20f, a, w); val at = Theme.over(q.panel, w); if (g == 20) assertEquals(-1, at)
            for ((n, c) in listOf("글자" to q.ink, "작은 글자" to q.soft)) need("화이트 $a ${g * 5}% $n", c, at, 4.5)
        }
        assertTrue("${bad.size}개 " + bad.joinToString(" ; "), bad.isEmpty())
    }

    /** 배경화면이 바뀌면 자동으로 고른 위젯의 밝기도 따라간다 */
    @Test fun wallpaper() {
        val dark = listOf(0xFF24201E.toInt(), 0xFF4A413C.toInt()); val light = listOf(0xFFF2EEE6.toInt(), 0xFFD5E2EC.toInt()); Prefs.mode = "light"
        try {
            for ((w, d) in listOf(dark to true, light to false)) {
                Wall.sample = w
                assertEquals(d, Theme.widget(app, "", "", 40, -1).dark); assertEquals(d, Theme.widget(app, "frost", "", 80, -1).dark); assertFalse(Theme.widget(app, "app", "", 80, -1).dark)
                assertEquals("많이 비치면 읽히는 쪽으로", d, Theme.widget(app, "app", "", 20, -1).dark); assertEquals(d, Theme.widget(app, "white", "", 20, -1).dark); assertFalse(Theme.widget(app, "white", "", 100, -1).dark)
                assertFalse(Theme.widget(app, "", "light", 40, -1).dark); assertTrue(Theme.widget(app, "frost", "dark", 80, -1).dark)
            }
        } finally { Wall.sample = null }
    }

    /** 화이트는 다크 모드에서도 하얗고 기본이 100%다 */
    @Test fun white() {
        val id = place(2); Prefs.mode = "dark"
        val c = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup().get(); idle()
        c.press("화이트 위젯 테마"); assertEquals("white", Prefs.widgetStyle(id)); assertEquals(100, Prefs.widgetAlpha(id)); assertFalse(c.says("밝기"))
        Theme.widget(app, id).let { assertFalse(it.dark); assertEquals(-1, it.panel) }
        c.press("컬러 대시보드 위젯 테마"); assertEquals(80, Prefs.widgetAlpha(id)); assertTrue(c.says("밝기"))
        val m = Robolectric.buildActivity(MainActivity::class.java, Intent().putExtra("tab", "SET")).setup().get(); idle(); m.press("화이트 테마")
        assertEquals("white", Prefs.style); assertFalse(Theme.app(app).dark); Prefs.setWidget(id, "app", "", 100, false); assertEquals(-1, Theme.widget(app, id).panel)
        Prefs.style = "planner"; assertEquals(80, Prefs.widgetAlpha(id)); assertTrue(Theme.widget(app, id).dark)
    }

    /** 고른 값이 그 위젯 번호로 바로 저장되고, 완료를 누르지 않고 뒤로 나가도 남아야 한다 */
    @Test @Config(qualifiers = "ko-rKR-w475dp-h751dp-420dpi") fun widgetConfigKeeps() {
        val c = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 31)).setup(); val a = c.get(); idle()
        val low = a.views().filterIsInstance<android.widget.TextView>().first { it.text.toString() == "완료" }.let { v -> val p = IntArray(2); v.getLocationInWindow(p); p[1] + v.height }
        assertTrue("완료 단추가 화면 안에", low <= a.window.decorView.height)
        a.press("밝은 글자"); idle()
        @Suppress("DEPRECATION") a.onBackPressed(); idle(); assertEquals("dark", Prefs.widgetMode(31)); assertEquals(Activity.RESULT_OK, shadowOf(a).resultCode)
        // 다시 열어도 그대로이고, 테마와 시계도 고르는 즉시 남는다
        val b = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 31)).setup().get(); idle()
        b.press("프로스트 클라우드 위젯 테마"); b.press("바늘 시계"); b.press("강조색 분홍"); assertEquals("frost", Prefs.widgetStyle(31)); assertEquals(1, Prefs.widgetAccent(31)); assertTrue(Prefs.widgetAnalog(31)); assertEquals("dark", Prefs.widgetMode(31))
        b.press("다크"); b.press("앱과 같게 위젯 테마"); assertEquals("app", Prefs.widgetStyle(31)); b.press("투명 유리 위젯 테마"); assertEquals("", Prefs.widgetStyle(31)); b.press("배경에 맞춤"); assertEquals("", Prefs.widgetMode(31)); b.press("완료"); assertTrue(b.isFinishing)
    }

    /** 진하기는 투명 유리와 테마가 따로 기억하고, 모든 위젯에 적용하면 새 위젯까지 같아지며 되돌릴 수 있다 */
    @Test fun widgetThemes() {
        val a = place(2); val b = place(4); assertEquals("", Prefs.widgetStyle(a)); assertEquals(40, Prefs.widgetAlpha(a)); assertEquals(80, Prefs.widgetAlpha(a, "kpi"))
        Prefs.setWidget(a, "", "", 20, false); Prefs.setWidget(b, "neu", "light", 90, true, 3)
        val c = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, a)).setup().get(); idle()
        c.press("컬러 대시보드 위젯 테마"); assertEquals(80, Prefs.widgetAlpha(a)); c.press("투명 유리 위젯 테마"); assertEquals(20, Prefs.widgetAlpha(a)); c.press("컬러 대시보드 위젯 테마"); c.press("강조색 초록")
        c.press("모든 위젯에 이 테마 적용"); assertEquals("kpi", Prefs.widgetStyle(b)); assertEquals(2, Prefs.widgetAccent(b)); assertEquals("", Prefs.widgetMode(b)); assertEquals(80, Prefs.widgetAlpha(b)); assertTrue("시계 모양은 그대로", Prefs.widgetAnalog(b)); assertEquals("새 위젯", "kpi", Prefs.widgetStyle(987))
        c.press("되돌리기"); assertEquals("neu", Prefs.widgetStyle(b)); assertEquals(3, Prefs.widgetAccent(b)); assertEquals("light", Prefs.widgetMode(b)); assertEquals(90, Prefs.widgetAlpha(b)); assertEquals("", Prefs.widgetStyle(987)); assertEquals("kpi", Prefs.widgetStyle(a))
        Prefs.dropWidget(b); assertEquals("", Prefs.widgetStyle(b)); assertEquals(80, Prefs.widgetAlpha(b, "neu"))
        // 앱과 같게: 앱 테마와 강조색, 밝기를 따라간다
        Prefs.setWidget(a, "app", "", 90, false); Prefs.style = "vision"; Prefs.mode = "dark"; Prefs.accent = 4
        Theme.widget(app, a).let { assertEquals(Style.VISION, it.style); assertTrue(it.dark); assertEquals(Theme.get(Style.VISION, true, 4).pri, it.pri) }
        Prefs.mode = "light"; assertFalse(Theme.widget(app, a).dark); Prefs.setWidget(a, "app", "", 90, false, 0); assertEquals(Theme.ACCENTS[0].second, Theme.widget(app, a).pri)
    }

    /** 앱 설정에서 놓인 위젯을 골라 바로 테마를 바꾼다 */
    @Test fun widgetThemeFromApp() {
        val id = place(2); Prefs.setWidget(id, "smoke", "", 80, false)
        val m = Robolectric.buildActivity(MainActivity::class.java, Intent().putExtra("tab", "SET")).setup().get(); idle()
        m.press("달력 위젯, 스모크 글래스")
        val go = shadowOf(m).nextStartedActivity; assertEquals(WidgetConfigActivity::class.java.name, go.component!!.className); assertEquals(id, go.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
    }

    /** 폰에서 바로 설치하는 기본 버전: 알림 접근을 아예 선언하지 않는다 */
    @Test fun musicBasic() {
        shadowOf(app.packageManager).removeService(ComponentName(app, MusicService::class.java))
        assertFalse(Music.readable); assertFalse(Music.allowed()); Music.start()
        val am = shadowOf(app.getSystemService(AudioManager::class.java)); var told = 0; val f = { told++; Unit }; Music.listen(f)
        am.setIsMusicActive(true); am.setActivePlaybackConfigurationsFor(listOf(android.media.AudioAttributes.Builder().build()), true); idle(); assertTrue(told > 0); Music.unlisten(f)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle()
        assertFalse(a.views().any { it.contentDescription == "알림 접근 켜기" })
        a.press("일시정지"); assertEquals(2, am.dispatchedMediaKeyEvents.size)
        a.press("Now Playing. 음악 앱 열기"); assertEquals(Intent.CATEGORY_APP_MUSIC, shadowOf(a).nextStartedActivity.selector!!.categories.single())
        a.press("설정"); assertTrue(a.says("이 버전은 곡 제목과"))
        val c0 = Prefs.cover; act("music", 9, "NEXT"); assertEquals(4, am.dispatchedMediaKeyEvents.size); assertNotEquals(c0, Prefs.cover); act("music", 9, "PREV"); assertEquals(c0, Prefs.cover); act("music", 9, "없는 명령")
        // 소리 크기: 위젯에서 한 칸씩
        val vol = app.getSystemService(AudioManager::class.java); vol.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0); act("volume", 9, "UP"); assertEquals(6, vol.getStreamVolume(AudioManager.STREAM_MUSIC)); act("volume", 9, "DOWN"); act("volume", 9, "DOWN"); assertEquals(4, vol.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertNotNull(Scene(app, Widgets.ALL[4], 9, SizeF(330f, 84f)).build().apply(app, android.widget.FrameLayout(app)))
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
        val t = Music.track!!; assertEquals("첫 곡", t.title); assertEquals("가수", t.artist); assertTrue(t.playing); assertEquals(400, t.art!!.width); assertTrue(Music.canSeek())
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
        assertTrue(a.says("일정 1개를 가져와요")); a.press("가져오기")
        val e = Store.events.single(); assertEquals("2번 출구, 우산", e.memo); assertEquals(Rep.WEEKLY, e.repeat); assertEquals(LocalTime.of(18, 30), e.time)
    }

    @Test fun brokenFileIsKept() {
        java.io.File(app.filesDir, "events.json").writeText("{깨진"); Store.init(app); assertTrue(Store.events.isEmpty())
        assertTrue(java.io.File(app.filesDir, "events.broken.json").readText().startsWith("{깨진")); Store.put(ev("n", today)); Store.init(app); assertEquals(1, Store.events.size)
    }
}
