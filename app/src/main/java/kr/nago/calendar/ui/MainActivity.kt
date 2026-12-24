package kr.nago.calendar.ui

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import kr.nago.calendar.R
import kr.nago.calendar.data.Backup
import kr.nago.calendar.data.Event
import kr.nago.calendar.data.PhoneCal
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.Scope
import kr.nago.calendar.data.Store
import kr.nago.calendar.music.Music
import kr.nago.calendar.remind.Reminder
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.weather.Place
import kr.nago.calendar.weather.RefreshJob
import kr.nago.calendar.weather.WeatherRepo
import java.time.LocalDate
import java.time.YearMonth

class MainActivity : Base() {
    enum class Tab(val icon: Int, val label: String) { TODAY(R.drawable.ic_home, "오늘"), CAL(R.drawable.ic_calendar, "달력"), STATS(R.drawable.ic_stats, "통계"), SET(R.drawable.ic_settings, "설정") }

    var tab = Tab.TODAY
    var viewMonth: YearMonth = YearMonth.now()
    var viewDay: LocalDate = LocalDate.now()
    var allUpcoming = false
    var monthView: MonthView? = null
    var monthLabel: (() -> Unit)? = null
    var musicView: View? = null
    private var day0 = LocalDate.now()
    private lateinit var page: FrameLayout
    private lateinit var dock: LinearLayout
    private lateinit var veil: SkyView
    private var scroll: ScrollView? = null
    private val onMusic: () -> Unit = { ui.post { if (!isDestroyed) refreshMusic() } }

    override fun onCreate(s: Bundle?) {
        s?.let { tab = Tab.entries[it.getInt("tab")]; viewMonth = YearMonth.parse(it.getString("month")); viewDay = LocalDate.parse(it.getString("day")); allUpcoming = it.getBoolean("all") }
        super.onCreate(s)
        Music.listen(onMusic)
        if (s == null) handle(intent)
    }

    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("tab", tab.ordinal); o.putString("month", viewMonth.toString()); o.putString("day", viewDay.toString()); o.putBoolean("all", allUpcoming) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); handle(i) }
    override fun onDestroy() { Music.unlisten(onMusic); super.onDestroy() }

    override fun build() {
        page = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        stage.addView(page, FILL, FILL)
        veil = SkyView(this, kit.pen); stage.addView(veil, FILL, FILL)
        dock = kit.row(); stage.addView(dock, FrameLayout.LayoutParams(FILL, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        go(tab)
    }

    override fun onInsets() {
        val lp = dock.layoutParams as FrameLayout.LayoutParams
        lp.bottomMargin = maxOf(insetBottom, kit.dp(6)) + kit.dp(8); lp.leftMargin = kit.dp(18); lp.rightMargin = kit.dp(18); lp.width = if (resources.configuration.screenWidthDp > 640) kit.dp(520) else FILL
        dock.layoutParams = lp; veil.fade = lp.bottomMargin + kit.pen.dp(84f); veil.invalidate(); pad()
    }

    /** 하단 메뉴에 가리지 않게 */
    private fun pad() {
        val side = maxOf(kit.dp(18), (resources.displayMetrics.widthPixels - kit.dp(680)) / 2)
        val v = page.getChildAt(0) ?: return
        if (v is ScrollView) v.getChildAt(0).setPadding(side, insetTop + kit.dp(18), side, insetBottom + kit.dp(112))
        else v.setPadding(if (side == kit.dp(18)) kit.dp(12) else side, insetTop + kit.dp(14), if (side == kit.dp(18)) kit.dp(12) else side, insetBottom + kit.dp(94))
    }

    fun go(t: Tab) {
        tab = t; page.removeAllViews(); monthView = null; monthLabel = null; musicView = null; scroll = null
        if (t == Tab.CAL) page.addView(calendarScreen(), FILL, FILL)
        else page.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; clipChildren = false; clipToPadding = false; addView(kit.column(), FILL, WRAP); scroll = this }, FILL, FILL)
        render(); pad(); drawDock(); veil.visibility = if (t == Tab.CAL) View.GONE else View.VISIBLE
    }

    /** 지금 탭을 다시 그린다. 스크롤 자리는 그대로 */
    fun render() {
        val box = scroll?.getChildAt(0) as? LinearLayout
        if (box == null) { monthLabel?.invoke(); return }
        box.removeAllViews(); musicView = null
        when (tab) { Tab.TODAY -> todayScreen(box); Tab.STATS -> statsScreen(box); Tab.SET -> settingsScreen(box); Tab.CAL -> {} }
    }

    private fun drawDock() = dock.run {
        removeAllViews(); val p = kit.p
        background = PanelBg(kit.pen, Look.RAISED, kit.pen.dp(32f), if (p.soft3d) null else p.sheet or (0xFF shl 24)); setPadding(kit.dp(10), kit.dp(8), kit.dp(10), kit.dp(8))
        fun item(t: Tab) = ImageView(context).apply {
            setImageResource(t.icon); imageTintList = android.content.res.ColorStateList.valueOf(if (t == tab) p.ink else Theme.alpha(p.soft, .85f)); scaleType = ImageView.ScaleType.CENTER_INSIDE; setPadding(kit.dp(12), kit.dp(12), kit.dp(12), kit.dp(12))
            if (t == tab) background = PanelBg(kit.pen, Look.PRESSED, kit.pen.dp(24f))
            isSelected = t == tab; kit.tap(this, t.label) { if (t == tab) scroll?.smoothScrollTo(0, 0) else go(t) }
        }
        fun slot(v: View, s: Int = 48) = add(FrameLayout(context).apply { clipChildren = false; addView(v, FrameLayout.LayoutParams(kit.dp(s), kit.dp(s), Gravity.CENTER)) }, 0, kit.dp(50), 1f)
        slot(item(Tab.TODAY)); slot(item(Tab.CAL))
        slot(kit.iconBtn(R.drawable.ic_plus, "할일 추가", 50, true) { quickSheet(if (tab == Tab.CAL) viewDay else LocalDate.now()) }, 50)
        slot(item(Tab.STATS)); slot(item(Tab.SET))
    }

    override fun onData() { render(); refillSheets() }

    fun refreshMusic() {
        val old = musicView ?: return; val box = old.parent as? ViewGroup ?: return
        val i = box.indexOfChild(old); val lp = old.layoutParams; box.removeViewAt(i); box.addView(musicCard(), i, lp)
    }

    override fun onResume() {
        super.onResume()
        if (LocalDate.now() != day0) { if (viewDay == day0) { viewDay = LocalDate.now(); viewMonth = YearMonth.now() }; day0 = LocalDate.now(); go(tab) }
        PhoneCal.watch(); PhoneCal.clear(); Music.start(); refreshMusic()
        if (tab == Tab.SET || tab == Tab.CAL) render()
        if (Prefs.followGps && WeatherRepo.canLocate() && WeatherRepo.stale()) WeatherRepo.locate { x -> if (x != null) WeatherRepo.set(x, true); refreshWeather(false) } else refreshWeather(false)
        RefreshJob.schedule(this)
    }

    fun refreshWeather(force: Boolean) = WeatherRepo.refresh(force) { ok -> if (!ok && force) ui.post { if (!isDestroyed) toast(WeatherRepo.error ?: "날씨를 받는 중이에요.") } }

    // ── 들어오는 요청: 위젯에서 날짜 열기, 받은 일정 파일 ──
    private fun handle(i: Intent) {
        i.getStringExtra("day")?.let(Event::day)?.let { d -> viewDay = d; viewMonth = YearMonth.from(d); go(Tab.CAL); root.post { daySheet(d) } }
        i.getStringExtra("tab")?.let { t -> Tab.entries.firstOrNull { it.name == t }?.let(::go) }
        if (i.getBooleanExtra("weather", false)) root.post { weatherSheet() }
        if (i.action == Intent.ACTION_VIEW) i.data?.let { u -> root.post { importFrom(u) } }
        if (i.action == Intent.ACTION_SEND) (@Suppress("DEPRECATION") i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { u -> root.post { importFrom(u) } }
    }

    fun importFrom(u: Uri) {
        val list = try {
            val text = contentResolver.openInputStream(u)!!.use { s -> val b = s.readBytes(); if (b.size > 8_000_000) error("너무 큼"); String(b) }
            Backup.read(text)
        } catch (e: Exception) { toast("파일을 읽지 못했어요."); return }
        if (list.isEmpty()) { toast("가져올 일정이 없는 파일이에요."); return }
        val same = list.count { Store.find(it.id) != null }
        sheet { sh ->
            add(kit.title("Import", 24f))
            add(kit.text("일정 ${list.size}개를 가져와요. " + if (same > 0) "이미 있는 ${same}개는 파일의 내용으로 바뀌어요. 나머지는 그대로 있어요." else "지금 있는 일정은 그대로 두고 더해요.", 15f, 400, kit.p.soft), t = kit.dp(8))
            list.take(6).forEach { e -> add(kit.item(null, e.title, listOfNotNull(e.start.toString(), e.repeat?.label).joinToString(" · "), kit.tag(e.cat))) }
            if (list.size > 6) add(kit.text("외 ${list.size - 6}개", 14f, 400, kit.p.soft))
            add(kit.row { add(kit.button("취소") { sh.close() }, 0, WRAP, 1f, r = kit.dp(10)); add(kit.button("가져오기", true) { sh.close(); Store.merge(list); toast("일정 ${list.size}개를 가져왔어요.") }, 0, WRAP, 1.6f) }, t = kit.dp(16))
        }
    }

    // ── 권한과 결과 ──
    private var onGrant: ((Boolean) -> Unit)? = null
    fun ask(perm: String, f: (Boolean) -> Unit) {
        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) return f(true)
        onGrant = f; requestPermissions(arrayOf(perm), 7)
    }
    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(code, perms, r)
        if (code == NOTIFY) { if (r.firstOrNull() == PackageManager.PERMISSION_DENIED) toast("알림이 꺼져 있어요. 폰 설정의 나고캘린더 알림에서 켤 수 있어요."); return }
        val f = onGrant; onGrant = null; f?.invoke(r.firstOrNull() == PackageManager.PERMISSION_GRANTED) }

    fun useGps(f: (Place?) -> Unit) = ask(Manifest.permission.ACCESS_COARSE_LOCATION) { ok -> if (!ok) toast("위치 권한이 없어 도시를 골라야 해요.") else { toast("위치를 찾는 중이에요."); WeatherRepo.locate { x -> ui.post { if (!isDestroyed) f(x) } } } }

    fun openMusicPermission() = try { startActivity(Music.permissionIntent()) } catch (e: Exception) { startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }

    fun exportBackup() = runCatching { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "나고캘린더_${LocalDate.now()}.json"), 1) }.onFailure { toast("파일 앱을 열지 못했어요.") }
    fun importBackup() = runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2) }.onFailure { toast("파일 앱을 열지 못했어요.") }

    @Deprecated("") override fun onActivityResult(code: Int, result: Int, d: Intent?) {
        val u = d?.data; if (result != RESULT_OK || u == null) return
        if (code == 1) try { contentResolver.openOutputStream(u, "wt")!!.use { it.write(Store.json().toString(1).toByteArray()) }; toast("백업 파일을 저장했어요.") } catch (e: Exception) { toast("백업하지 못했어요.") }
        if (code == 2) importFrom(u)
    }

    companion object {
        const val NOTIFY = 8
        fun open(ctx: Context, day: LocalDate?): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).setAction("open").setData(Uri.parse("nago:day/${day ?: ""}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (day != null) i.putExtra("day", day.toString())
            return PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

/** 알림을 고른 뒤 권한이 없으면 묻는다 */
fun Base.askNotify() {
    if (Reminder.allowed(this)) return
    Prefs.askedNotify = true
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), MainActivity.NOTIFY)
}

/** 일정을 적은 뒤. 알릴 시각이 있거나 아침 요약이 처음 쓸모 있어질 때 한 번 */
fun Base.askNotifyFor(e: Event) { if (Prefs.notify && (e.remind != null || !Prefs.askedNotify && Prefs.digest)) askNotify() }

/** 일정을 .ics 파일로 보낸다. 받는 사람은 나고캘린더나 구글·삼성 캘린더에서 열 수 있다 */
fun Base.shareEvents(list: List<Event>) {
    if (list.isEmpty()) { toast("함께로 표시한 일정이 없어요."); return }
    val uri = ShareProvider.put(this, "나고캘린더 일정.ics", Backup.toIcs(list.map { it.copy(done = emptyMap()) }))
    val i = Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, if (list.size == 1) list[0].title else "일정 ${list.size}개").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    i.clipData = android.content.ClipData.newRawUri("", uri)
    startActivity(Intent.createChooser(i, "일정 보내기"))
}

fun sharedEvents(today: LocalDate = LocalDate.now()) = Store.events.filter { it.scope == Scope.SHARED && (if (it.repeat != null) it.until == null || it.until >= today else (it.end ?: it.start) >= today) }
