package kr.nago.calendar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.util.Log
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import kr.nago.calendar.R
import kr.nago.calendar.data.Agenda
import kr.nago.calendar.data.Event
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.Holidays
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.Store
import kr.nago.calendar.music.Music
import kr.nago.calendar.theme.MonthModel
import kr.nago.calendar.theme.MusicNow
import kr.nago.calendar.theme.Pen
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.ui.MainActivity
import kr.nago.calendar.ui.PopupActivity
import kr.nago.calendar.weather.RefreshJob
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** 홈 화면 위젯. 구역마다 그림 한 장을 그리고 그 위에 누르는 칸을 얹는다 */
object Widgets {
    class Kind(val cls: Class<out AppWidgetProvider>, val title: String, val desc: String, val icon: Int, val layout: Int, val clock: Boolean = false, val cal: Boolean = false, val todo: Boolean = false, val music: Boolean = false, val skin: Skin = Skin.LP, val w: Int = 340, val h: Int = 200)

    val ALL = listOf(
        Kind(AllWidget::class.java, "올인원", "시계·날씨·달력·할일·뮤직을 한 번에 (4×5)", R.drawable.ic_widgets, R.layout.w_all, true, true, true, true, w = 344, h = 560),
        Kind(ClockWidget::class.java, "시계·날씨", "시계와 이번 주 예보 (4×2)", R.drawable.ic_clock, R.layout.w_solo, clock = true, h = 190),
        Kind(MonthWidget::class.java, "달력", "한 달 일정, 달 넘기기 (4×4)", R.drawable.ic_calendar, R.layout.w_solo, cal = true, h = 400),
        Kind(TodoWidget::class.java, "할일", "눌러서 바로 체크 (4×3)", R.drawable.ic_list, R.layout.w_solo, todo = true, h = 290),
        Kind(MusicWidget::class.java, "턴테이블", "음악 조작과 소리 크기 (4×1)", R.drawable.ic_music, R.layout.w_solo, music = true, h = 92),
        Kind(WheelWidget::class.java, "클릭휠", "커버와 휠로 음악 조작 (2×3)", R.drawable.ic_music, R.layout.w_solo, music = true, skin = Skin.WHEEL, w = 170, h = 300),
        Kind(TapeWidget::class.java, "카세트", "카세트테이프 모양 플레이어 (4×2)", R.drawable.ic_music, R.layout.w_solo, music = true, skin = Skin.TAPE, w = 340, h = 180),
    )

    fun hasClock(cls: String) = ALL.any { it.clock && it.cls.name == cls }

    // 레이아웃(tools/widget_layouts.py)과 맞춘 크기(dp)
    const val PAD = 0f
    const val GAP = 8f
    const val CLOCK_H = 88f
    const val MUSIC_H = 64f
    const val STRIP_H = 82f

    private val io = Executors.newSingleThreadExecutor()
    private val queued = AtomicBoolean(false)

    fun refresh(ctx: Context, pending: BroadcastReceiver.PendingResult? = null) {
        val app = ctx.applicationContext
        // 몰려오는 변경은 한 번에 처리한다
        if (!queued.compareAndSet(false, true)) { if (pending != null) io.execute { pending.finish() }; return }
        io.execute {
            queued.set(false)
            try { all(app) { k, id -> update(app, k, id) } } finally { pending?.finish() }
        }
    }

    /** 음악 구역만 새로 */
    fun music(ctx: Context, pending: BroadcastReceiver.PendingResult? = null) {
        val app = ctx.applicationContext
        io.execute { try { all(app) { k, id -> if (k.music) { val v = RemoteViews(app.packageName, k.layout); Scene(app, k, id).music(v); AppWidgetManager.getInstance(app).partiallyUpdateAppWidget(id, v) } } } finally { pending?.finish() } }
    }

    /** 이전 곡, 다음 곡. 곡이 바뀐 것을 알 수 없는 버전에서는 임시 커버를 넘겨 눌린 것을 보여준다 */
    fun skip(ctx: Context, cmd: Music.Cmd, pending: BroadcastReceiver.PendingResult? = null) {
        runCatching { Music.send(cmd) }.onFailure { Log.w("Nago", "음악 조작 실패", it) }
        if (Music.allowed()) { pending?.finish(); return }
        Prefs.cover = Math.floorMod(Prefs.cover + if (cmd == Music.Cmd.NEXT) 1 else -1, kr.nago.calendar.theme.Covers.COUNT); Music.tell(); pending?.let { p -> io.execute { p.finish() } }
    }

    private inline fun all(app: Context, f: (Kind, Int) -> Unit) {
        val m = AppWidgetManager.getInstance(app) ?: return
        for (k in ALL) for (id in m.getAppWidgetIds(ComponentName(app, k.cls))) try { f(k, id) } catch (e: Exception) { Log.e("Nago", "위젯을 그리지 못함", e) }
    }

    fun update(app: Context, k: Kind, id: Int) {
        val m = AppWidgetManager.getInstance(app)
        m.updateAppWidget(id, Scene(app, k, id).build())
        if (k.todo) m.notifyAppWidgetViewDataChanged(id, R.id.todo_list)
    }

    /** 자정이 지나면 모든 위젯이 다시 오늘을 본다 */
    fun resetViews(ctx: Context) { val m = AppWidgetManager.getInstance(ctx) ?: return; for (k in ALL) for (id in m.getAppWidgetIds(ComponentName(ctx, k.cls))) Prefs.setWidgetView(id, "", "") }

    /** 놓인 크기(dp) */
    fun size(ctx: Context, k: Kind, id: Int): SizeF {
        val o = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(id) ?: Bundle.EMPTY
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        @Suppress("DEPRECATION") val list = if (Build.VERSION.SDK_INT >= 31) o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.takeIf { it.isNotEmpty() } else null
        val s = list?.let { l -> if (land) l.maxByOrNull { it.width } else l.minByOrNull { it.width } }
        val w = s?.width ?: o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).toFloat()
        val h = s?.height ?: o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).toFloat()
        return SizeF(if (w > 40) w else k.w.toFloat(), if (h > 30) h else k.h.toFloat())
    }

    fun day(id: Int): LocalDate = Event.day(Prefs.widgetDay(id)) ?: LocalDate.now()
    fun month(id: Int): YearMonth = runCatching { YearMonth.parse(Prefs.widgetMonth(id)) }.getOrDefault(YearMonth.now())

    // ── 누르면 하는 일 ──
    fun act(ctx: Context, what: String, id: Int, arg: String = ""): PendingIntent = PendingIntent.getBroadcast(ctx, 0,
        Intent(ctx, WidgetActions::class.java).setAction(what).setData(Uri.parse("nago:$what/$id/$arg")).putExtra("id", id).putExtra("arg", arg), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun popup(ctx: Context, day: LocalDate, list: Boolean): PendingIntent = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, PopupActivity::class.java).setAction("popup").setData(Uri.parse("nago:popup/$day/$list")).putExtra("day", day.toString()).putExtra("list", list)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun main(ctx: Context, key: String, put: Intent.() -> Unit): PendingIntent = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, MainActivity::class.java).setAction("open").setData(Uri.parse("nago:main/$key")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).apply(put),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** 위젯 하나의 한 장면을 만든다 */
class Scene(private val ctx: Context, private val k: Widgets.Kind, private val id: Int, private val box: SizeF = Widgets.size(ctx, k, id)) {
    val p = Theme.widget(ctx, id)
    private val W = box.width; private val H = box.height
    private val inW = W - 2 * Widgets.PAD; private val inH = H - 2 * Widgets.PAD
    private val single = k.layout == R.layout.w_solo

    /** 올인원은 높이에 따라 음악, 달력 순서로 접는다 */
    val showMusic = k.music && (single || H >= 270)
    val showCal = k.cal && (single || H >= 380)
    val calH: Float; val todoH: Float
    val clockH = if (single) inH else Widgets.CLOCK_H
    val musicH = if (single) inH else Widgets.MUSIC_H

    /** 그림 메모리가 위젯 한도(화면 1.5장)를 넘지 않게 큰 위젯은 조금 거칠게 */
    private val real = ctx.resources.displayMetrics.density
    val d = real * minOf(1f, kotlin.math.sqrt(5_500_000f / (W * H * real * real * 4)))
    /** 많이 비칠수록 글자 둘레에 옅은 그림자를 깔아 배경화면 무늬와 떼어 놓는다 */
    val pen = Pen(ctx, p, d).also { if (p.glass < .79f) it.halo = if (p.dark) 0x73000000 else 0x66FFFFFF }
    val art = WidgetArt(pen, single)

    init {
        val rest = inH - (if (k.clock) clockH else 0f) - (if (showMusic) musicH + Widgets.GAP else 0f) - (if (k.clock) Widgets.GAP else 0f)
        if (single) { calH = inH; todoH = inH } else {
            val free = rest - if (showCal) Widgets.GAP else 0f
            calH = if (showCal) free * 1.3f / 2.3f else 0f; todoH = free - calH
        }
    }

    private fun px(v: Float) = (v * d).toInt()
    private fun RemoteViews.show(v: Int, on: Boolean) = setViewVisibility(v, if (on) View.VISIBLE else View.GONE)

    fun build(): RemoteViews = RemoteViews(ctx.packageName, k.layout).also { v ->
        v.show(R.id.s_clock, k.clock); v.show(R.id.s_cal, showCal); v.show(R.id.s_todo, k.todo); v.show(R.id.s_music, showMusic)
        if (k.clock) clock(v); if (showCal) cal(v); if (k.todo) todo(v); if (showMusic) music(v)
    }

    private fun clock(v: RemoteViews) {
        val analog = Prefs.widgetAnalog(id); val strip = single && inH >= 150
        val zone = clockH - if (strip) Widgets.STRIP_H else 0f
        v.setImageViewBitmap(R.id.clock_img, pen.bitmap(px(inW), px(clockH)) { art.clock(it, inW, clockH, zone, analog) })
        v.show(R.id.clock_strip, strip); v.show(R.id.clock_an_l, analog && !p.dark); v.show(R.id.clock_an_d, analog && p.dark); v.show(R.id.clock_half, !analog)
        val big = if (analog) 27f else if (zone >= 96) 48f else if (zone < 62) 30f else 41f
        v.setTextViewTextSize(R.id.clock_time, TypedValue.COMPLEX_UNIT_DIP, big)
        v.setTextViewTextSize(R.id.clock_date, TypedValue.COMPLEX_UNIT_DIP, if (analog || zone < 62) 12f else 13.5f)
        v.setTextColor(R.id.clock_time, p.ink); v.setTextColor(R.id.clock_date, if (Holidays.of(LocalDate.now()) != null) p.sun else p.soft); v.setTextColor(R.id.clock_half, p.soft)
        if (analog) for (x in listOf(R.id.clock_date, R.id.clock_time)) { v.setCharSequence(x, "setFormat12Hour", if (x == R.id.clock_date) "M월 d일 E" else "h:mm"); v.setCharSequence(x, "setFormat24Hour", if (x == R.id.clock_date) "M월 d일 E" else "H:mm") }
        v.setOnClickPendingIntent(R.id.clock_tap, PendingIntent.getActivity(ctx, 0, Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        val w = Widgets.main(ctx, "weather") { putExtra("weather", true) }
        v.setOnClickPendingIntent(R.id.weather_tap, w); v.setOnClickPendingIntent(R.id.clock_strip, w)
        kr.nago.calendar.weather.WeatherRepo.now.let { n -> v.setContentDescription(R.id.weather_tap, if (n == null) "날씨" else "${n.place} ${n.label} ${n.temp}도") }
    }

    private fun cal(v: RemoteViews) {
        val m = MonthModel(Widgets.month(id)); val today = LocalDate.now()
        val sel = if (k.todo) Widgets.day(id).takeIf { it != today } else null
        v.setImageViewBitmap(R.id.cal_img, pen.bitmap(px(inW), px(calH)) { art.month(it, inW, calH, m, today, sel) })
        v.setImageViewBitmap(R.id.cal_prev, art.button(38f, R.drawable.ic_left)); v.setImageViewBitmap(R.id.cal_next, art.button(38f, R.drawable.ic_right))
        v.setOnClickPendingIntent(R.id.cal_prev, Widgets.act(ctx, "month", id, m.month.minusMonths(1).toString())); v.setOnClickPendingIntent(R.id.cal_next, Widgets.act(ctx, "month", id, m.month.plusMonths(1).toString()))
        // 다른 달을 보고 있으면 제목을 눌러 이번 달로
        v.setOnClickPendingIntent(R.id.cal_title, if (m.month != YearMonth.now()) Widgets.act(ctx, "month", id, "") else Widgets.main(ctx, "cal") { putExtra("tab", "CAL") })
        v.setContentDescription(R.id.cal_title, "${m.month.year}년 ${m.month.monthValue}월")
        for (r in 0..5) {
            v.show(ROWS[r], r < m.weeks); if (r >= m.weeks) continue
            for (c in 0..6) {
                val day = m.date(r, c); val cell = CELLS[r * 7 + c]; val n = m.occs.count { day >= it.s && day <= it.e }
                v.setContentDescription(cell, Fmt.nice(day) + (Holidays.of(day)?.let { " $it" } ?: "") + if (n > 0) ", 일정 ${n}개" else "")
                v.setOnClickPendingIntent(cell, if (k.todo && day != Widgets.day(id)) Widgets.act(ctx, "day", id, day.toString()) else Widgets.popup(ctx, day, true))
            }
        }
    }

    private fun todo(v: RemoteViews) {
        val today = LocalDate.now(); val day = Widgets.day(id); val lines = Agenda.widget(today, day)
        val here = Agenda.tally(Agenda.day(day))
        v.setImageViewBitmap(R.id.todo_img, pen.bitmap(px(inW), px(todoH)) { art.todoPanel(it, inW, todoH, today, day, here) })
        v.setImageViewBitmap(R.id.todo_add, art.button(44f, R.drawable.ic_plus, true))
        v.setOnClickPendingIntent(R.id.todo_add, Widgets.popup(ctx, day, false))
        v.setOnClickPendingIntent(R.id.todo_head, if (day != today) Widgets.act(ctx, "day", id, "") else Widgets.main(ctx, "today") { putExtra("tab", "TODAY") })
        v.setContentDescription(R.id.todo_head, "${Fmt.near(day, today)} 할일, ${here.total}개 중 ${here.done}개 완료")
        v.show(R.id.todo_empty, lines.isEmpty()); v.show(R.id.todo_list, lines.isNotEmpty())
        if (lines.isEmpty()) v.setImageViewBitmap(R.id.todo_empty, art.note(inW - 12, "할일이 없는 날이에요"))
        @Suppress("DEPRECATION")
        v.setRemoteAdapter(R.id.todo_list, Intent(ctx, TodoService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).setData(Uri.parse("nago:list/$id")))
        v.setPendingIntentTemplate(R.id.todo_list, PendingIntent.getBroadcast(ctx, 0, Intent(ctx, WidgetActions::class.java).setAction("check").setData(Uri.parse("nago:check/$id")),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
    }

    /** 뮤직 구역의 모양과 누르는 자리 */
    val deck by lazy { val s = Skin.of(Prefs.widgetDeck(id)) ?: k.skin; MusicArt(pen, s, inW, musicH, if (single) MusicArt.form(s, inW, musicH) else Form.BAR, art.corner) }

    fun music(v: RemoteViews) {
        val t = Music.track; val ok = Music.allowed(); val turn = deck.form == Form.ROW || deck.form == Form.STACK
        fun f(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        val timed = turn && t != null && t.duration > 0; val ticking = timed && t!!.playing
        val now = if (t != null) MusicNow(if (turn && !deck.brief) "${t.artist} / ${t.title}" else t.title, if (timed) "Duration: ${f(Music.position())} / ${f(t.duration)}" else if (turn) t.app else t.artist, t.art, t.title.hashCode(), t.playing, Music.volume(), if (t.duration > 0) (Music.position().toFloat() / t.duration).coerceIn(0f, 1f) else .3f)
            else MusicNow(if (ok) "Nothing Playing" else "My Music", if (ok) "음악을 틀면 여기에 보여요" else if (Music.readable) "눌러서 곡 정보 켜기" else "눌러서 음악 앱 열기", null, Prefs.cover, if (ok) false else null, Music.volume())
        v.setImageViewBitmap(R.id.music_img, pen.bitmap(px(inW), px(musicH)) { deck.draw(it, now, ticking) })
        fun place(id: Int, r: android.graphics.RectF) { v.show(id, true); v.setViewPadding(id, (r.left * real).toInt(), (r.top * real).toInt(), ((inW - r.right) * real).toInt(), ((musicH - r.bottom) * real).toInt()) }
        val open = Music.openIntent()?.let { PendingIntent.getActivity(ctx, 0, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
            // 기본 음악 앱을 여는 것은 권한이 필요 없다
            ?: if (Music.readable) Widgets.main(ctx, "music") { putExtra("tab", if (ok) "TODAY" else "SET") } else PendingIntent.getActivity(ctx, 1, Music.appIntent(), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        for (s in Spot.entries) {
            val r = deck.spots[s]; if (r == null) { v.show(s.box, false); continue }
            place(s.box, r); v.setContentDescription(s.tap, if (s == Spot.OPEN && t != null) "${t.title}, ${t.artist}. ${s.label}" else s.label)
            v.setOnClickPendingIntent(s.tap, when (s) {
                Spot.OPEN, Spot.LIST -> open
                Spot.UP, Spot.DOWN, Spot.MUTE -> Widgets.act(ctx, "volume", id, s.name)
                Spot.PREV, Spot.NEXT -> Widgets.act(ctx, "music", id, s.name)
                Spot.PLAY, Spot.HUB -> Widgets.act(ctx, "music", id, Music.Cmd.TOGGLE.name)
            })
        }
        val c = deck.clock
        if (ticking && c != null) {
            place(R.id.sm_time, c); v.setTextColor(R.id.m_time, p.soft); v.setTextViewTextSize(R.id.m_time, TypedValue.COMPLEX_UNIT_DIP, deck.subSize)
            v.setChronometer(R.id.m_time, android.os.SystemClock.elapsedRealtime() - Music.position(), "Duration: %s / ${f(t!!.duration)}", true)
        } else { v.show(R.id.sm_time, false); v.setChronometer(R.id.m_time, android.os.SystemClock.elapsedRealtime(), null, false) }
    }

    companion object {
        val ROWS = intArrayOf(R.id.r0, R.id.r1, R.id.r2, R.id.r3, R.id.r4, R.id.r5)
        val CELLS = intArrayOf(
            R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5, R.id.c6, R.id.c7, R.id.c8, R.id.c9, R.id.c10, R.id.c11, R.id.c12, R.id.c13,
            R.id.c14, R.id.c15, R.id.c16, R.id.c17, R.id.c18, R.id.c19, R.id.c20, R.id.c21, R.id.c22, R.id.c23, R.id.c24, R.id.c25, R.id.c26, R.id.c27,
            R.id.c28, R.id.c29, R.id.c30, R.id.c31, R.id.c32, R.id.c33, R.id.c34, R.id.c35, R.id.c36, R.id.c37, R.id.c38, R.id.c39, R.id.c40, R.id.c41)
    }
}

abstract class NagoWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { kr.nago.calendar.weather.WeatherRepo.refresh(); Widgets.refresh(ctx, goAsync()) }
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: Bundle) = Widgets.refresh(ctx, goAsync())
    override fun onDeleted(ctx: Context, ids: IntArray) = ids.forEach { Prefs.dropWidget(it) }
    override fun onEnabled(ctx: Context) = RefreshJob.schedule(ctx)
}
class AllWidget : NagoWidget()
class ClockWidget : NagoWidget()
class MonthWidget : NagoWidget()
class TodoWidget : NagoWidget()
class MusicWidget : NagoWidget()
class WheelWidget : NagoWidget()
class TapeWidget : NagoWidget()

/** 위젯에서 누른 것을 받는다 */
class WidgetActions : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.getIntExtra("id", 0); val arg = i.getStringExtra("arg").orEmpty()
        when (i.action) {
            "check" -> { Store.toggle(i.getStringExtra("ref") ?: return); Widgets.refresh(ctx, goAsync()) }
            "month" -> { Prefs.setWidgetView(id, arg, Prefs.widgetDay(id)); Widgets.refresh(ctx, goAsync()) }
            "day" -> { val d = Event.day(arg); Prefs.setWidgetView(id, d?.let { YearMonth.from(it).toString() } ?: "", if (d == null || d == LocalDate.now()) "" else arg); Widgets.refresh(ctx, goAsync()) }
            "music" -> {
                val cmd = Music.Cmd.entries.firstOrNull { it.name == arg } ?: return
                if (cmd == Music.Cmd.TOGGLE) runCatching { Music.send(cmd) }.onFailure { Log.w("Nago", "음악 조작 실패", it) } else Widgets.skip(ctx, cmd, goAsync())
            }
            "volume" -> { runCatching { Music.nudge(arg) }.onFailure { Log.w("Nago", "소리 크기를 바꾸지 못함", it) }; Widgets.music(ctx, goAsync()) }
        }
    }
}
