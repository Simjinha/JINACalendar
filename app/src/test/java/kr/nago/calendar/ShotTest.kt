package kr.nago.calendar

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ListView
import kr.nago.calendar.data.Cat
import kr.nago.calendar.data.Event
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.Rep
import kr.nago.calendar.data.Scope
import kr.nago.calendar.data.Store
import kr.nago.calendar.music.Music
import kr.nago.calendar.theme.Style
import kr.nago.calendar.ui.*
import kr.nago.calendar.weather.Weather
import kr.nago.calendar.weather.WeatherRepo
import kr.nago.calendar.widget.Scene
import kr.nago.calendar.widget.TodoFactory
import kr.nago.calendar.widget.Widgets
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** 화면과 위젯을 그림 파일로 남긴다. 결과는 -Dshots 폴더 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = App::class, qualifiers = "ko-rKR-w400dp-h860dp-420dpi")
class ShotTest {
    @get:org.junit.Rule val settle = Settle()
    private val out = File(System.getProperty("shots") ?: "build/shots").apply { mkdirs() }
    private val only = (System.getProperty("only") ?: "").split(",").filter { it.isNotBlank() }
    private fun want(n: String) = only.isEmpty() || only.any { n.startsWith(it) }
    private fun save(n: String, b: Bitmap) = File(out, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Before fun seed() {
        RuntimeEnvironment.getApplication().getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 9, 0)
        android.os.SystemClock.setCurrentTimeMillis(java.time.Instant.now().toEpochMilli()) // 숫자 시계와 바늘 시계가 같은 시각을 보게
        val t = LocalDate.now(); val m = YearMonth.now(); var n = 0L
        fun e(title: String, cat: Cat, s: LocalDate, rep: Rep? = null, end: LocalDate? = null, time: String? = null, scope: Scope = Scope.MINE, done: Boolean = false, memo: String = "") =
            Event("s${n++}", title, cat, s, end, time?.let(LocalTime::parse), rep, null, memo, if (done) mapOf((if (rep != null) s.toString() else "once") to true) else emptyMap(), n = n, scope = scope)
        val list = listOf(
            e("월세", Cat.MONEY, m.atDay(5), Rep.MONTHLY, done = true), e("관리비", Cat.MONEY, m.atDay(27), Rep.MONTHLY), e("적금", Cat.MONEY, m.atDay(25), Rep.MONTHLY), e("카드값", Cat.MONEY, m.atDay(14), Rep.MONTHLY, done = true),
            e("주간 회의", Cat.WORK, m.atDay(1).with(java.time.DayOfWeek.MONDAY).plusWeeks(1), Rep.WEEKLY, time = "10:00"), e("보고서 마감", Cat.WORK, t, time = "18:00", memo = "초안 먼저 보내기"),
            e("세탁소 들르기", Cat.ME, t), e("비타민 주문", Cat.ME, t, done = true), e("요가", Cat.ME, t.minusDays(3), Rep.WEEKLY, time = "19:30"), e("캠핑", Cat.ME, t.plusDays(1), end = t.plusDays(3), scope = Scope.SHARED),
            e("치과", Cat.ME, t.minusDays(2)), e("연차", Cat.WORK, t.plusDays(7)), e("저녁 약속", Cat.ME, t.plusDays(5), time = "19:00", scope = Scope.SHARED), e("보험", Cat.MONEY, m.atDay(10), Rep.MONTHLY, done = true), e("책 반납", Cat.ME, m.atDay(16), done = true), e("워크숍", Cat.WORK, m.atDay(8), end = m.atDay(10), done = true),
        )
        Store.merge(list)
        val now = java.time.LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
        val codes = listOf(3, 0, 61, 71, 2, 95, 45)
        WeatherRepo.now = Weather("서울", System.currentTimeMillis(), 23, 21, 48, 9, 3, true, (0..30).map { Weather.Hour(now.plusHours(it.toLong()), 20 - it % 7, codes[it / 4 % 7], it * 7 % 80) },
            (0..6).map { Weather.Day(t.plusDays(it.toLong()), 26 - it, 14 - it, codes[it], it * 13) })
        val art = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888); Canvas(art).apply { drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 256f, 256f, 0xFF6B7FD7.toInt(), 0xFFF2A6B8.toInt(), android.graphics.Shader.TileMode.CLAMP) }); drawCircle(150f, 110f, 60f, android.graphics.Paint().apply { color = 0x66FFFFFF }) }
        Music.track = Music.Track("Focus Space", "Ambient Sounds", art, "음악", "x", true, 214000)
    }

    private fun shot(n: String, a: Activity) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700))
        val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); save(n, b)
    }
    private fun open(style: Style, mode: String, i: Intent = Intent()): MainActivity {
        Prefs.style = style.key; Prefs.mode = mode
        return Robolectric.buildActivity(MainActivity::class.java, i).setup().get()
    }

    @Test fun screens() {
        for (s in Style.entries) for (mode in listOf("light", "dark")) for (t in MainActivity.Tab.entries) {
            val n = "app-${s.key}-$mode-${t.name.lowercase()}"; if (!want(n)) continue
            val a = open(s, mode, Intent().putExtra("tab", t.name)); shot(n, a); a.finish()
        }
    }

    /** 작은 폰, 큰 글자, 가로, 태블릿, 6주짜리 달 */
    private fun odd(n: String, s: Style, mode: String, scale: Float = 1f) {
        if (!want("x-$n")) return
        RuntimeEnvironment.setFontScale(scale)
        for (t in MainActivity.Tab.entries) { val a = open(s, mode, Intent().putExtra("tab", t.name)); if (t == MainActivity.Tab.CAL) { a.viewMonth = YearMonth.of(2027, 5); a.viewDay = LocalDate.of(2027, 5, 31); a.go(t) }; shot("x-$n-${t.name.lowercase()}", a); a.finish() }
        for ((k, f) in listOf<Pair<String, MainActivity.() -> Unit>>("form" to { formSheet(Store.find("s1")!!, LocalDate.now().withDayOfMonth(27)) }, "weather" to { weatherSheet() })) { val a = open(s, mode); a.f(); shot("x-$n-$k", a); a.finish() }
    }
    @Test @Config(qualifiers = "ko-rKR-w320dp-h568dp-xhdpi") fun oddSmall() = odd("small", Style.NEU, "light")
    /** 갤럭시 기본 폭 */
    @Test @Config(qualifiers = "ko-rKR-w360dp-h780dp-xxhdpi") fun odd360() = odd("360", Style.PLANNER, "dark")
    @Test fun oddFont() = odd("font", Style.PLANNER, "light", 1.4f)
    @Test @Config(qualifiers = "ko-rKR-w860dp-h400dp-land-420dpi") fun oddLand() = odd("land", Style.KPI, "dark")
    @Test @Config(qualifiers = "ko-rKR-w800dp-h1100dp-xhdpi") fun oddTablet() = odd("tablet", Style.SMOKE, "light")

    /** 시트와 창 */
    @Test fun sheets() {
        val day = LocalDate.now()
        val all = linkedMapOf<String, MainActivity.() -> Unit>(
            "quick" to { quickSheet(day) }, "form" to { formSheet(Store.find("s1")!!, day.withDayOfMonth(27)) }, "formnew" to { formSheet(Event("", "", start = day), day, true) }, "day" to { daySheet(day) },
            "theme" to { themeSheet() }, "weather" to { weatherSheet() }, "date" to { dateSheet("시작일", day) {} }, "time" to { timeSheet(LocalTime.of(15, 30)) {} }, "place" to { placeSheet() }, "music" to { musicGuide() },
        )
        for ((s, mode) in listOf(Style.PLANNER to "light", Style.NEU to "light", Style.SMOKE to "dark", Style.KPI to "dark")) for ((name, f) in all) {
            val n = "s-${s.key}-$mode-$name"; if (!want(n)) continue
            val a = open(s, mode); a.f()
            if (name == "quick") { Shadows.shadowOf(Looper.getMainLooper()).idle(); find<android.widget.EditText>(a.window.decorView)!!.setText("내일 병원 10시") }
            shot(n, a); a.finish()
        }
        for (s in listOf(Style.PLANNER, Style.KPI, Style.WHITE)) {
            val n = "c-${s.key}"; if (!want(n)) continue
            Prefs.style = s.key; Prefs.mode = "light"; Prefs.setWidget(5, s.key, "", if (s == Style.WHITE) 100 else 80, false)
            shot(n, Robolectric.buildActivity(kr.nago.calendar.ui.WidgetConfigActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 5)).setup().get())
            shot("p-${s.key}", Robolectric.buildActivity(kr.nago.calendar.ui.PopupActivity::class.java, Intent().putExtra("list", true)).setup().get())
        }
    }
    /** 짧고 넓은 화면(접는 폰)에서 뮤직 위젯 설정 */
    @Test @Config(qualifiers = "ko-rKR-w475dp-h751dp-420dpi") fun configWide() {
        val app = RuntimeEnvironment.getApplication(); val m = AppWidgetManager.getInstance(app); Prefs.style = "planner"; Prefs.mode = "light"
        for (i in listOf(4, 5, 6)) {
            val k = Widgets.ALL[i]; val n = "c-wide-$i"; if (!want(n)) continue
            val id = Shadows.shadowOf(m).createWidget(k.cls, k.layout); Shadows.shadowOf(m).addBoundWidget(id, android.appwidget.AppWidgetProviderInfo().apply { provider = android.content.ComponentName(app, k.cls) })
            Prefs.setWidget(id, "", "dark", 40, false); shot(n, Robolectric.buildActivity(kr.nago.calendar.ui.WidgetConfigActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup().get())
        }
        if (want("c-list")) { // 앱 설정의 위젯 테마 목록
            listOf(1 to "kpi", 2 to "app").forEach { (i, st) -> val k = Widgets.ALL[i]; val id = Shadows.shadowOf(m).createWidget(k.cls, k.layout); Prefs.setWidget(id, st, "", 80, false) }
            val a = Robolectric.buildActivity(MainActivity::class.java, Intent().putExtra("tab", "SET")).setup().get(); Shadows.shadowOf(Looper.getMainLooper()).idle()
            find<android.widget.ScrollView>(a.window.decorView)!!.scrollTo(0, (430 * a.resources.displayMetrics.density).toInt()); shot("c-list", a)
        }
    }
    private inline fun <reified T : View> find(v: View): T? = search(v, T::class.java)
    private fun <T : View> search(v: View, c: Class<T>): T? = if (c.isInstance(v)) c.cast(v) else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { search(g.getChildAt(it), c) } }

    /** 곡 정보를 읽지 않는 기본 버전의 뮤직 */
    @Test fun basicMusic() {
        if (!want("b-")) return
        Shadows.shadowOf(RuntimeEnvironment.getApplication().packageManager).removeService(android.content.ComponentName("kr.nago.calendar", "kr.nago.calendar.music.MusicService")); Music.track = null
        for ((s, mode) in listOf(Style.PLANNER to "light", Style.NEU to "light", Style.SMOKE to "dark")) {
            Prefs.player = if (s == Style.NEU) "lp" else "tape"; val a = open(s, mode); idle(); val v = a.musicCard(); a.setContentView(FrameLayout(a).apply { setBackgroundColor(a.kit.p.sheet); addView(v, FrameLayout.LayoutParams(-1, -2).apply { setMargins(40, 400, 40, 0) }) }); shot("b-${s.key}-card", a); a.finish()
        }
        widgetShots("b-", 40) { it.music }
    }
    private fun idle() = Shadows.shadowOf(Looper.getMainLooper()).idle()

    @Test fun widgets() = widgetShots("w-", 40) { true }
    /** 위젯 고르기 화면에 쓰는 미리보기 */
    @Test fun previews() = widgetShots("pv-", 100) { true }
    /** 테마를 입힌 위젯 */
    @Test fun themed() {
        val track = Music.track; Prefs.style = "planner"; Prefs.mode = "light"; Music.track = null
        RuntimeEnvironment.getApplication().let { Shadows.shadowOf(it.packageManager).removeService(android.content.ComponentName(it, kr.nago.calendar.music.MusicService::class.java)) } // 기본 버전의 모습
        for (s in Style.entries) for (mode in listOf("light", "dark")) for ((i, k) in Widgets.ALL.withIndex()) {
            val n = "t-${s.key}-$mode-$i"; if (!want(n)) continue
            Prefs.cover = (i + s.ordinal) % 5
            one(n, k, 200 + i, if (i == 4) SizeF(340f, 150f) else SizeF(k.w.toFloat(), k.h.toFloat()), mode, if (s == Style.WHITE) 100 else 80, false, s.key)
        }
        kr.nago.calendar.theme.Wall.sample = listOf(0xFF24201E.toInt(), 0xFF4A413C.toInt(), 0xFF8A7A6C.toInt())
        for ((j, g) in listOf(0, 20, 50, 70, 100).withIndex()) for (s in listOf(Style.WHITE, Style.KPI, Style.VISION)) { val n = "t-glass-${s.key}-$j"; if (want(n)) one(n, Widgets.ALL[2], 220 + j, SizeF(340f, 380f), "", g, false, s.key) }
        kr.nago.calendar.theme.Wall.sample = null; Music.track = track
    }
    private fun widgetShots(pre: String, glass: Int, pick: (Widgets.Kind) -> Boolean) {
        for (s in Style.entries) for (mode in listOf("light", "dark")) for ((i, k) in Widgets.ALL.withIndex()) for (analog in listOf(false, true)) {
            if (analog && !k.clock || !pick(k)) continue
            val n = "$pre${s.key}-$mode-${k.cls.simpleName.lowercase().removeSuffix("widget")}${if (analog) "-analog" else ""}"; if (!want(n)) continue
            Prefs.style = s.key; Prefs.mode = mode
            one(n, k, 100 + i, SizeF(k.w.toFloat(), k.h.toFloat()), mode, glass, analog)
        }
    }
    /** 뮤직 위젯의 여러 크기: 이름은 m-기본/곡정보-밝기-모양 */
    @Test fun musicSizes() {
        val track = Music.track; Prefs.style = "planner"
        for ((n, t) in listOf("a" to null, "b" to track, "c" to track?.copy(playing = false), "d" to null)) for (mode in listOf("dark", "light")) for ((i, x) in listOf(5 to (170f to 300f), 5 to (170f to 200f), 5 to (340f to 200f), 5 to (340f to 400f), 5 to (110f to 200f), 4 to (340f to 84f), 4 to (495f to 90f), 4 to (340f to 180f), 4 to (260f to 100f), 4 to (340f to 60f), 4 to (240f to 180f), 4 to (400f to 150f), 5 to (340f to 92f), 4 to (180f to 90f), 5 to (120f to 110f), 5 to (165f to 165f)).withIndex()) {
            val name = "m-$n-$mode-$i"; if (!want(name)) continue
            RuntimeEnvironment.getApplication().getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, i * 3 % 14 + 2, 0)
            Music.track = t; if (t == null) Prefs.cover = i % 5
            if (n == "d") RuntimeEnvironment.getApplication().let { Shadows.shadowOf(it.packageManager).removeService(android.content.ComponentName(it, kr.nago.calendar.music.MusicService::class.java)) } // 기본 버전의 모습
            one(name, Widgets.ALL[x.first], 140 + i, SizeF(x.second.first, x.second.second), mode, 40, false)
        }
        Music.track = track
    }
    /** 플레이어 모양마다 여러 크기: d-모양-밝기-크기 */
    @Test fun decks() {
        val track = Music.track; Prefs.style = "planner"
        RuntimeEnvironment.getApplication().let { Shadows.shadowOf(it.packageManager).removeService(android.content.ComponentName(it, kr.nago.calendar.music.MusicService::class.java)) }; Music.track = null
        for (mode in listOf("light", "dark")) for (sk in kr.nago.calendar.widget.Skin.entries) for ((i, x) in listOf(340f to 180f, 340f to 92f, 340f to 64f, 170f to 170f, 170f to 200f, 170f to 300f, 340f to 300f, 340f to 400f, 250f to 120f, 495f to 90f).withIndex()) {
            val n = "d-${sk.key}-$mode-$i"; if (!want(n)) continue; Prefs.cover = (i + sk.ordinal) % 5; Prefs.setWidgetDeck(300 + i, sk.key)
            one(n, Widgets.ALL[4], 300 + i, SizeF(x.first, x.second), mode, 40, false)
        }
        Music.track = track
    }
    /** 배경화면. 시스템 속성 wall로 진짜 그림을 줄 수 있다 */
    private fun wall(c: Canvas, w: Float, h: Float, dark: Boolean) {
        val f = System.getProperty("wall")?.takeIf { it.isNotEmpty() && dark }?.let(::File)
        if (f != null && f.exists()) { val b = android.graphics.BitmapFactory.decodeFile(f.path); val k = maxOf(w / b.width, h / b.height); c.save(); c.scale(k, k); c.drawBitmap(b, 0f, 0f, null); c.restore(); return }
        val q = android.graphics.Paint(1); q.shader = android.graphics.LinearGradient(0f, 0f, w * .5f, h, if (dark) intArrayOf(0xFF15171C.toInt(), 0xFF2B2A2C.toInt(), 0xFF5A5148.toInt()) else intArrayOf(0xFFDDE6EE.toInt(), 0xFFF3EEE6.toInt(), 0xFFC9D8CB.toInt()), null, android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, q); q.shader = null
        val rnd = java.util.Random(3); repeat(70) { q.color = if (dark) (0x30 + rnd.nextInt(0x70)) shl 24 or 0xFFFFFF else (0x20 + rnd.nextInt(0x30)) shl 24 or 0x6A7F92; c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 2f + rnd.nextFloat() * 7f, q) }
    }
    private fun one(n: String, k: Widgets.Kind, id: Int, box: SizeF, mode: String, glass: Int, analog: Boolean, style: String = "") {
            val app = RuntimeEnvironment.getApplication(); Prefs.setWidget(id, style, mode, glass, analog); val d = app.resources.displayMetrics.density
            val w = (box.width * d).toInt(); val h = (box.height * d).toInt()
            val v = Scene(app, k, id, box).build().apply(app, FrameLayout(app))
            if (k.todo) {
                val f = TodoFactory(app, id); f.onDataSetChanged()
                val list = v.findViewById<ListView>(R.id.todo_list)
                list.adapter = object : android.widget.BaseAdapter() {
                    override fun getCount() = f.count; override fun getItem(p: Int) = p; override fun getItemId(p: Int) = p.toLong()
                    override fun getView(p: Int, c: View?, parent: ViewGroup) = f.getViewAt(p)!!.apply(app, parent)
                }
            }
            // TextClock은 창에 붙어야 시각을 쓴다
            val host = Robolectric.buildActivity(Activity::class.java).setup().get(); host.setContentView(FrameLayout(host).apply { addView(v, FrameLayout.LayoutParams(w, h)) })
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); if (!n.startsWith("pv-")) wall(Canvas(b), w.toFloat(), h.toFloat(), mode == "dark" || kr.nago.calendar.theme.Wall.sample != null); v.draw(Canvas(b)); save(n, b)
    }
}
