package kr.nago.calendar.ui

import android.Manifest
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import kr.nago.calendar.R
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.PhoneCal
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.Scope
import kr.nago.calendar.data.Store
import kr.nago.calendar.music.Music
import kr.nago.calendar.remind.Reminder
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.Style
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.weather.RefreshJob
import kr.nago.calendar.widget.Widgets

/** 테마 고르기 묶음. 설정 화면과 테마 시트, 위젯 설정이 함께 쓴다 */
fun Kit.styleStrip(now: String, dark: Boolean, accent: Int, pick: (Style) -> Unit): View = HorizontalScrollView(ctx).apply {
    isHorizontalScrollBarEnabled = false; clipToPadding = false; clipChildren = false
    val at = Style.entries.indexOfFirst { it.key == now }
    addView(row { Style.entries.forEachIndexed { i, s ->
        add(column {
            gravity = Gravity.CENTER_HORIZONTAL
            add(ThemeThumb(this@styleStrip, Theme.look(s, dark, accent), s.key == now), dp(104), dp(168))
            add(text(s.label, 13f, if (s.key == now) 700 else 400, lines = 1).apply { gravity = Gravity.CENTER }, dp(110), WRAP, t = dp(8))
            hit("${s.label} 테마") { pick(s) }
        }, WRAP, WRAP, l = if (i == 0) 0 else dp(10))
    } })
    if (at > 1) post { scrollTo((at - 1) * dp(120), 0) }
}

/** 위젯 테마 고르기. 배경화면 빛깔 위에 작은 위젯을 그려 보여준다 */
fun Kit.widgetStrip(id: Int, pick: (String) -> Unit): View = HorizontalScrollView(ctx).apply {
    isHorizontalScrollBarEnabled = false; clipToPadding = false; clipChildren = false
    val now = Prefs.widgetStyle(id); val all = listOf("" to "투명 유리", "app" to "앱과 같게") + Style.entries.map { it.key to it.label }; val at = all.indexOfFirst { it.first == now }
    addView(row { all.forEachIndexed { i, (key, label) ->
        add(column {
            gravity = Gravity.CENTER_HORIZONTAL
            add(WidgetThumb(this@widgetStrip, Theme.widget(ctx, key, Prefs.widgetMode(id), Prefs.widgetAlpha(id, key), Prefs.widgetAccent(id)), key == now), dp(112), dp(112))
            add(text(label, 13f, if (key == now) 700 else 400, lines = 1).apply { gravity = Gravity.CENTER }, dp(116), WRAP, t = dp(8))
            hit("$label 위젯 테마") { pick(key) }; isSelected = key == now
        }, WRAP, WRAP, l = if (i == 0) 0 else dp(10))
    } })
    if (at > 1) post { scrollTo((at - 1) * dp(126), 0) }
}

fun widgetLook(id: Int): String = when (val s = Prefs.widgetStyle(id)) { "" -> "투명 유리"; "app" -> "앱과 같게 · ${Style.of(Prefs.style).label}"; else -> Style.of(s).label }

fun Kit.accentRow(now: Int = Prefs.accent, base: Int = Theme.get(Style.of(Prefs.style), p.dark).pri, pick: (Int) -> Unit): View = row {
    val all = listOf("테마 기본" to null) + Theme.ACCENTS.map { it.first to (if (p.dark) it.third else it.second) }
    all.forEachIndexed { i, (name, color) ->
        val on = now == i - 1
        add(Draw(ctx) { c ->
            val cx = width / 2f; val r = pen.dp(14f); val col = color ?: base
            if (on) c.drawCircle(cx, height / 2f, r + pen.dp(4.5f), pen.stroke(p.ink, pen.dp(2f)))
            c.drawCircle(cx, height / 2f, r, pen.fill(col))
            if (color == null) pen.text(c, "기본", cx, height / 2f, pen.dp(10f), 700, if (Theme.lum(col) > .4) 0xFF14181F.toInt() else -1, android.graphics.Paint.Align.CENTER)
        }.also { tap(it, "강조색 $name") { pick(i - 1) } }, 0, dp(48), 1f)
    }
}

private fun MainActivity.themeBlock(): View = kit.column {
    add(kit.styleStrip(Prefs.style, kit.p.dark, -1) { Prefs.style = it.key; themeChanged() })
    if (!kit.p.plain) add(kit.seg(listOf("auto" to "자동", "light" to "라이트", "dark" to "다크"), Prefs.mode) { Prefs.mode = it; themeChanged() }, t = kit.dp(18))
    add(kit.head("강조색"), t = kit.dp(18)); add(kit.accentRow { Prefs.accent = it; themeChanged() }, t = kit.dp(4))
}

fun MainActivity.themeSheet() { sheet {
    add(kit.title("Theme", 24f)); add(kit.text(Style.of(Prefs.style).desc, 14f, 400, kit.p.soft), t = kit.dp(4)); add(themeBlock(), t = kit.dp(16))
} }

/** 앱과 위젯을 함께 새 테마로 */
fun MainActivity.themeChanged() { Widgets.refresh(this); recreate() }

fun MainActivity.settingsScreen(box: LinearLayout) = box.run {
    val p = kit.p
    fun section(s: String, f: LinearLayout.() -> Unit) { add(kit.head(s), t = kit.dp(26)); add(kit.card(16) { f() }, t = kit.dp(10)) }
    add(kit.title("Settings", 34f), l = kit.dp(4))

    add(kit.title("Theme", 22f), l = kit.dp(4), t = kit.dp(20))
    add(kit.text("${Style.of(Prefs.style).label} · ${Style.of(Prefs.style).desc}", 14f, 400, p.soft), l = kit.dp(4), t = kit.dp(4))
    add(themeBlock(), t = kit.dp(14))

    val m = getSystemService(AppWidgetManager::class.java)
    val on = Widgets.ALL.flatMap { k -> m.getAppWidgetIds(android.content.ComponentName(this@settingsScreen, k.cls)).let { ids -> ids.mapIndexed { i, id -> Triple(k, id, if (ids.size > 1) "${k.title} ${i + 1}" else k.title) } } }
    // 놓은 위젯이 있을 때만. 없으면 아래의 안내로 충분하다
    if (on.isNotEmpty()) section("위젯 테마") {
        on.forEachIndexed { i, (k, id, name) -> if (i > 0) add(kit.line()); add(kit.item(k.icon, name, widgetLook(id)) { startActivity(Intent(this@settingsScreen, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)) }.apply { contentDescription = "$name 위젯, ${widgetLook(id)}" }) }
        add(kit.text("눌러서 테마, 강조색, 비치는 정도를 바꿔요. 홈 화면에서 위젯을 길게 눌러 설정을 열어도 돼요.", 13f, 400, p.soft), t = kit.dp(10))
    }

    section("홈 화면 위젯") {
        Widgets.ALL.forEachIndexed { i, w -> if (i > 0) add(kit.line()); add(kit.item(w.icon, w.title, w.desc, kit.button("추가", height = 38, size = 14f) { pinWidget(w) })) }
        if (on.isEmpty()) add(kit.text("위젯을 홈 화면에 놓으면 여기에서 위젯 테마를 바꿀 수 있어요.", 13f, 400, p.soft), t = kit.dp(10))
    }

    section("뮤직 컨트롤") {
        add(kit.text("앱 안 플레이어 모양", 14f, 600, p.soft)); add(kit.seg(listOf("tape" to "카세트", "lp" to "LP"), if (Prefs.player == "lp") "lp" else "tape") { Prefs.player = it }, t = kit.dp(10), b = kit.dp(8))
        val ok = Music.allowed()
        if (!Music.readable) { add(kit.item(R.drawable.ic_music, "재생·이전·다음", "폰에서 재생 중인 음악을 조작해요. 이 버전은 곡 제목과 앨범 그림을 읽지 않아요.")); return@section }
        add(kit.item(R.drawable.ic_music, "곡 정보와 앨범 그림", if (ok) "켜져 있어요. 음악 앱을 읽고 조작해요." else "꺼져 있어요. 지금은 재생·다음·이전만 돼요.") { if (ok) openMusicPermission() else musicGuide() })
    }

    section("날씨") {
        add(kit.item(R.drawable.ic_pin, Prefs.place, if (Prefs.followGps) "현재 위치를 따라가요" else "고른 지역") { placeSheet() })
    }

    section("폰 캘린더") {
        add(kit.item(R.drawable.ic_phone, "폰 캘린더 일정 함께 보기", "구글·삼성 캘린더 일정을 달력과 위젯에 보여주고 체크할 수 있어요. 원래 일정은 고치지 않아요.", kit.toggle(PhoneCal.on, "폰 캘린더 일정 함께 보기") { v ->
            if (v) ask(Manifest.permission.READ_CALENDAR) { ok -> Prefs.phoneCal = ok; if (!ok) toast("캘린더 권한이 필요해요. 폰 설정에서 허용해 주세요."); phoneCalChanged() } else { Prefs.phoneCal = false; phoneCalChanged() }
        }))
        if (PhoneCal.on) PhoneCal.calendars().forEach { c ->
            add(kit.line()); add(kit.item(null, c.name, c.account, kit.toggle(c.id !in Prefs.hiddenCals, c.name) { v -> Prefs.hiddenCals = if (v) Prefs.hiddenCals - c.id else Prefs.hiddenCals + c.id; phoneCalChanged() }))
        }
    }

    section("알림") {
        add(kit.item(R.drawable.ic_bell, "일정 알림", "일정마다 정한 시각에 알려요", kit.toggle(Prefs.notify && Reminder.allowed(context), "일정 알림") { v -> Prefs.notify = v; if (v) askNotify(); Reminder.changed(context) }))
        add(kit.line())
        add(kit.item(R.drawable.ic_sun, "아침 요약", "오늘 할일을 한 번에 알려요", kit.toggle(Prefs.digest, "아침 요약") { v -> Prefs.digest = v; if (v) askNotify(); Reminder.changed(context) }))
        add(kit.line())
        add(kit.item(R.drawable.ic_clock, "아침 알림 시각", "${Fmt.time(Prefs.digestTime)} · 하루 종일 일정도 이때 알려요") { timeSheet(Prefs.digestTime, "Morning", false) { t -> if (t != null) { Prefs.digestAt = t.hour * 60 + t.minute; Reminder.changed(context); render() } } })
        val am = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) { add(kit.line()); add(kit.item(R.drawable.ic_info, "정확한 시각에 알리기", "꺼져 있어 알림이 조금 늦을 수 있어요") { runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) } }) }
    }

    section("함께 보는 일정") {
        val n = sharedEvents().size
        add(kit.item(R.drawable.ic_users, "함께 일정 보내기", if (n == 0) "함께로 표시한 일정이 없어요" else "앞으로 있을 함께 일정 ${n}개를 파일로 보내요") { shareEvents(sharedEvents()) })
        add(kit.line())
        add(kit.item(R.drawable.ic_download, "받은 일정 가져오기", "친구가 보낸 .ics 파일을 열어요") { importBackup() })
    }

    section("백업") {
        add(kit.item(R.drawable.ic_upload, "백업 파일 만들기", "일정 ${Store.events.size}개와 체크 기록") { exportBackup() }); add(kit.line())
        add(kit.item(R.drawable.ic_download, "백업에서 가져오기", "웹앱 \"체크 달력\"에서 뽑은 JSON도 읽어요") { importBackup() })
    }

    section("정보") {
        add(kit.item(R.drawable.ic_info, "나고캘린더 ${runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: ""}", "일정은 이 폰에 저장돼요(구글 백업을 켰다면 그 백업에도). 날씨를 받을 때는 지역 좌표만 Open-Meteo에 보내요.")); add(kit.line())
        add(kit.item(null, "글꼴과 아이콘", "Pretendard·Outfit (OFL 1.1), Lucide (ISC), 날씨 자료 Open-Meteo.com (CC BY 4.0)") {
            sheet { listOf("pretendard", "outfit", "lucide").forEach { n -> add(kit.text(assets.open("licenses/$n.txt").bufferedReader().readText(), 12f, 400, p.soft), b = kit.dp(20)) } }
        })
    }
}

fun MainActivity.phoneCalChanged() { PhoneCal.clear(); PhoneCal.watch(); RefreshJob.schedule(this); Store.changed() }

private fun MainActivity.pinWidget(w: Widgets.Kind) {
    val m = getSystemService(AppWidgetManager::class.java)
    if (!m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(android.content.ComponentName(this, w.cls), null, null))
        toast("홈 화면 빈 곳을 길게 눌러 위젯 → 나고캘린더에서 추가해 주세요.")
}
