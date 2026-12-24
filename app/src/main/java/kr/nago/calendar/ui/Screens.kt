package kr.nago.calendar.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import kr.nago.calendar.R
import kr.nago.calendar.data.Agenda
import kr.nago.calendar.data.Cat
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.Holidays
import kr.nago.calendar.music.Music
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.theme.WeatherArt
import kr.nago.calendar.weather.Place
import kr.nago.calendar.weather.WeatherRepo
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

// ─────────── 오늘 ───────────

fun MainActivity.todayScreen(box: LinearLayout) = box.run {
    val today = LocalDate.now(); val p = kit.p
    add(kit.row {
        add(kit.column {
            val hol = Holidays.of(today)
            add(kit.text(listOfNotNull("${today.year}", hol).joinToString(" · "), 14f, 600, if (hol != null) p.sun else p.soft))
            add(kit.title(Fmt.en(today), 35f), t = kit.dp(4))
        }, 0, WRAP, 1f)
        add(kit.iconBtn(R.drawable.ic_palette, "테마 바꾸기") { themeSheet() }, kit.dp(44), kit.dp(44))
    }, l = kit.dp(4), r = kit.dp(2))

    // 시계와 오늘의 진행
    val here = Agenda.day(today); val t = Agenda.tally(here)
    add(kit.card {
        add(kit.row {
            add(ClockView(kit), kit.dp(104), kit.dp(104), r = kit.dp(20))
            add(kit.column {
                val half = kit.text("", 14f, 600, p.soft); val clock = kit.title("", 42f).apply { fontFeatureSettings = "tnum" }
                add(half); add(clock, t = kit.dp(2))
                add(Ticker(kit, 1000) { val n = LocalTime.now(); half.text = if (n.hour < 12) "오전" else "오후"; val s = "%d:%02d".format((n.hour + 11) % 12 + 1, n.minute); if (clock.text != s) clock.text = s }, 1, 1)
                add(kit.text(if (t.total == 0) "오늘은 비어 있어요" else if (t.done == t.total) "오늘 할일을 다 했어요" else "오늘 ${t.total}개 중 ${t.done}개 완료", 13.5f, 400, p.soft), t = kit.dp(8))
                add(Draw(context) { c -> kit.pen.bar(c, RectF(0f, 0f, width.toFloat(), height.toFloat()), t.frac) }, FILL, kit.dp(8), t = kit.dp(8))
            }, 0, WRAP, 1f)
        })
    }, t = kit.dp(18))

    add(weatherCard(), t = kit.dp(16))

    add(kit.row {
        add(kit.title("Today", 23f), 0, WRAP, 1f)
        add(kit.link("추가", p.ink) { quickSheet(today) }, WRAP, WRAP)
    }, l = kit.dp(4), t = kit.dp(18))
    if (here.isEmpty()) add(kit.text("할일이 없는 날이에요.", 15f, 400, p.soft), l = kit.dp(4), t = kit.dp(2))
    here.forEachIndexed { i, o -> add(kit.todo(o, false, { check(o) }) { openOcc(o) }, t = kit.dp(if (i == 0) 2 else 10)) }
    val late = Agenda.late(today)
    if (late.isNotEmpty()) {
        add(kit.head("지난 할일 중 남은 것 ${late.size}개", p.sun), t = kit.dp(20))
        late.forEach { o -> add(kit.todo(o, true, { check(o) }) { openOcc(o) }, t = kit.dp(10)) }
    }

    add(musicCard(), t = kit.dp(22))

    val next = Agenda.upcoming(today)
    if (next.isNotEmpty()) {
        add(kit.title("Upcoming", 23f), l = kit.dp(4), t = kit.dp(26))
        val show = if (allUpcoming) next else next.take(8)
        show.groupBy { it.s }.forEach { (d, l) ->
            add(kit.head(Fmt.near(d, today)), t = kit.dp(14))
            l.forEach { o -> add(kit.todo(o, false, { check(o) }) { openOcc(o) }, t = kit.dp(8)) }
        }
        if (show.size < next.size) add(kit.button("60일 안에 ${next.size - show.size}개 더 보기") { allUpcoming = true; render() }, t = kit.dp(16))
    }
}

private fun MainActivity.weatherCard(): View = kit.card {
    val p = kit.p; val w = WeatherRepo.now; val today = LocalDate.now()
    kit.tap(this, "날씨 자세히") { weatherSheet() }
    if (w == null) {
        add(kit.row {
            add(kit.bitmap(WeatherArt.bitmap(kit.pen, 2, true, kit.dp(64))), kit.dp(64), kit.dp(64), r = kit.dp(16))
            add(kit.column { add(kit.title("Weather", 20f)); add(kit.text(WeatherRepo.error ?: "날씨를 받아오는 중이에요.", 14f, 400, p.soft), t = kit.dp(4)) }, 0, WRAP, 1f)
        }); return@card
    }
    val d = w.today()
    add(kit.row {
        add(kit.bitmap(WeatherArt.bitmap(kit.pen, w.code, w.day, kit.dp(108)), w.label), kit.dp(108), kit.dp(108))
        add(kit.column {
            gravity = Gravity.END
            add(kit.title("${w.temp}°", 50f), WRAP, WRAP)
            add(kit.text(w.label, 16f, 600), WRAP, WRAP, t = kit.dp(2))
            add(kit.text(listOfNotNull(w.place, d?.let { "${it.lo}° / ${it.hi}°" }).joinToString("  "), 13.5f, 400, p.soft), WRAP, WRAP, t = kit.dp(4))
        }, 0, WRAP, 1f, r = kit.dp(4))
    })
    add(kit.line(), t = kit.dp(12))
    add(kit.row {
        w.from(today).take(5).forEach { x -> add(kit.column {
            gravity = Gravity.CENTER_HORIZONTAL
            add(kit.text(if (x.d == today) "오늘" else Fmt.dow(x.d), 13f, 600, p.soft), WRAP, WRAP)
            add(kit.bitmap(WeatherArt.bitmap(kit.pen, x.code, true, kit.dp(34)), kr.nago.calendar.weather.Weather.label(x.code)), kit.dp(34), kit.dp(34), t = kit.dp(4))
            add(kit.text("${x.hi}°", 14f, 700), WRAP, WRAP, t = kit.dp(4)); add(kit.text("${x.lo}°", 13f, 400, p.soft), WRAP, WRAP, t = kit.dp(2))
        }, 0, WRAP, 1f) }
    }, t = kit.dp(14))
}

fun MainActivity.weatherSheet() { sheet(live = true) { _ ->
    val p = kit.p; val w = WeatherRepo.now
    add(kit.row {
        add(kit.column { add(kit.title("Weather", 27f)); add(kit.text(kr.nago.calendar.data.Prefs.place + if (w == null) "" else " · ${Fmt.time(java.time.Instant.ofEpochMilli(w.at).atZone(java.time.ZoneId.systemDefault()).toLocalTime())}에 받음", 13.5f, 400, p.soft), t = kit.dp(3)) }, 0, WRAP, 1f)
        add(kit.iconBtn(R.drawable.ic_pin, "지역 바꾸기", 40) { placeSheet() }, kit.dp(40), kit.dp(40), r = kit.dp(10))
        add(kit.iconBtn(R.drawable.ic_refresh, "새로 받기", 40) { refreshWeather(true) }, kit.dp(40), kit.dp(40))
    })
    if (w == null) { add(kit.text(WeatherRepo.error ?: "날씨를 받아오는 중이에요.", 15f, 400, p.soft), t = kit.dp(20)); return@sheet }
    if (WeatherRepo.error != null) add(kit.text(WeatherRepo.error!!, 13.5f, 600, p.sun), t = kit.dp(10))
    fun fact(icon: Int, s: String, v: String) = kit.column { gravity = Gravity.CENTER; background = kit.panel(if (p.soft3d) Look.BUTTON else Look.FLAT, 16f); setPadding(kit.dp(6), kit.dp(12), kit.dp(6), kit.dp(12)); add(kit.icon(icon, 18, p.soft), kit.dp(18), kit.dp(18)); add(kit.text(v, 16f, 700), WRAP, WRAP, t = kit.dp(6)); add(kit.text(s, 12.5f, 400, p.soft), WRAP, WRAP, t = kit.dp(2)) }
    add(kit.row {
        add(fact(R.drawable.ic_heart, "체감", "${w.feels}°"), 0, WRAP, 1f, r = kit.dp(10)); add(fact(R.drawable.ic_drop, "습도", "${w.humidity}%"), 0, WRAP, 1f, r = kit.dp(10)); add(fact(R.drawable.ic_wind, "바람", "${w.wind}km/h"), 0, WRAP, 1f)
    }, t = kit.dp(16))
    add(kit.head("시간별"), t = kit.dp(20))
    val now = LocalDateTime.now()
    add(android.widget.HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        addView(kit.row { w.hours.filter { it.t >= now.minusHours(1) }.take(24).forEach { h -> add(kit.column {
            gravity = Gravity.CENTER_HORIZONTAL
            add(kit.text("${h.t.hour}시", 13f, 400, p.soft), WRAP, WRAP); add(kit.bitmap(WeatherArt.bitmap(kit.pen, h.code, h.t.hour in 6..18, kit.dp(32))), kit.dp(32), kit.dp(32), t = kit.dp(5))
            add(kit.text("${h.temp}°", 15f, 700), WRAP, WRAP, t = kit.dp(5)); add(kit.text(if (h.rain >= 10) "${h.rain}%" else " ", 12f, 600, p.sat), WRAP, WRAP, t = kit.dp(3))
        }, kit.dp(54), WRAP) } })
    }, t = kit.dp(10))
    add(kit.head("이번 주"), t = kit.dp(16))
    val today = LocalDate.now(); val days = w.from(today); val lo = days.minOfOrNull { it.lo } ?: 0; val hi = maxOf(lo + 1, days.maxOfOrNull { it.hi } ?: 1)
    days.forEach { x -> add(kit.row {
        minimumHeight = kit.dp(44)
        add(kit.text(if (x.d == today) "오늘" else Fmt.dow(x.d) + "요일", 15f, 600), kit.dp(58), WRAP)
        add(kit.bitmap(WeatherArt.bitmap(kit.pen, x.code, true, kit.dp(30)), kr.nago.calendar.weather.Weather.label(x.code)), kit.dp(30), kit.dp(30))
        add(kit.text(if (x.rain >= 10) "${x.rain}%" else "", 12.5f, 600, p.sat).apply { gravity = Gravity.CENTER }, kit.dp(42), WRAP)
        add(kit.text("${x.lo}°", 14.5f, 400, p.soft).apply { gravity = Gravity.END }, kit.sp(34), WRAP)
        add(Draw(context) { c ->
            val h = kit.pen.dp(6f); val r = RectF(0f, (height - h) / 2, width.toFloat(), (height + h) / 2); kit.pen.panel(c, r, h, if (p.soft3d) Look.PRESSED else Look.FLAT)
            val a = (x.lo - lo).toFloat() / (hi - lo); val b = (x.hi - lo).toFloat() / (hi - lo); r.left = width * a; r.right = maxOf(width * b, r.left + h); c.drawRoundRect(r, h / 2, h / 2, kit.pen.fill(p.money.solid))
        }, 0, kit.dp(20), 1f, l = kit.dp(10), r = kit.dp(10))
        add(kit.text("${x.hi}°", 14.5f, 700).apply { gravity = Gravity.END }, kit.sp(34), WRAP)
    }) }
    add(kit.text("날씨 자료: Open-Meteo.com (CC BY 4.0)", 12f, 400, p.soft), t = kit.dp(12))
} }

fun MainActivity.placeSheet() { sheet { sh ->
    val p = kit.p
    add(kit.title("Location", 24f))
    val input = kit.field("도시 이름 찾기 (예: 수원)"); add(input, t = kit.dp(14))
    val list = kit.column(); var ask = 0
    fun pick(x: Place, gps: Boolean = false) { WeatherRepo.set(x, gps); sh.close(); refreshWeather(true) }
    fun show(l: List<Place>) { list.removeAllViews(); if (l.isEmpty()) list.add(kit.text("찾는 곳이 없어요.", 15f, 400, p.soft), t = kit.dp(14)); l.forEach { x -> list.add(kit.item(null, x.name, x.area.ifBlank { null }) { pick(x) }) } }
    add(kit.button("현재 위치 사용", false, R.drawable.ic_locate) { useGps { x -> if (x == null) toast("위치를 찾지 못했어요. 폰의 위치 기능을 켜 주세요.") else pick(x, true) } }, t = kit.dp(12))
    add(list, t = kit.dp(8)); show(WeatherRepo.CITIES)
    input.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: android.text.Editable) {
            val q = s.toString().trim(); val n = ++ask
            if (q.isEmpty()) { show(WeatherRepo.CITIES); return }
            show(WeatherRepo.CITIES.filter { q in it.name })
            if (q.length >= 2) ui.postDelayed({ if (n == ask) kotlin.concurrent.thread { val r = WeatherRepo.search(q); ui.post { if (n == ask) show(r) } } }, 350)
        }
    })
} }

// ─────────── 음악 ───────────

fun MainActivity.musicCard(): View = kit.card {
    val p = kit.p; val t = Music.track; val ok = Music.allowed()
    add(kit.row {
        add(Draw(context) { c ->
            val r = RectF(0f, 0f, width.toFloat(), height.toFloat()); val rad = kit.pen.dp(16f)
            kit.pen.panel(c, r, rad, Look.BUTTON)
            val b = t?.art
            if (b != null) { c.save(); c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }); c.drawBitmap(b, null, r, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore() }
            else { c.save(); c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }); kr.nago.calendar.theme.Covers.paint(c, r, t?.title?.hashCode() ?: kr.nago.calendar.data.Prefs.cover); c.restore() }
        }, kit.dp(76), kit.dp(76), r = kit.dp(16))
        add(kit.column {
            add(if (t != null) kit.text(t.title, 17.5f, 700, p.ink, 1) else kit.title(if (ok) "Nothing Playing" else if (Music.audible()) "Now Playing" else "My Music", 22f, p.ink, 1))
            add(kit.text(t?.artist ?: if (ok) "음악 앱에서 재생하면 여기에 나타나요" else if (Music.readable) "곡 이름을 보려면 알림 접근을 켜 주세요" else "눌러서 음악 앱 열기", 13.5f, 400, p.soft, 2), t = kit.dp(4))
        }.also { v -> if (t != null) kit.tap(v, "${t.app} 열기") { Music.openIntent()?.let { runCatching { startActivity(it) } } } else if (!Music.readable) kit.tap(v, "음악 앱 열기") { runCatching { startActivity(Music.appIntent()) }.onFailure { toast("음악 앱을 찾지 못했어요.") } } }, 0, WRAP, 1f)
    })
    if (t != null && t.duration > 0) {
        fun f(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        val a = kit.text(f(Music.position()), 12f, 400, p.soft)
        val bar = Slider(kit, Music.position().toFloat() / t.duration, Music.canSeek()) { v, end -> a.text = f((v * t.duration).toLong()); if (end) Music.seek((v * t.duration).toLong()) }
        bar.contentDescription = "재생 위치"
        add(bar, FILL, kit.dp(36), t = kit.dp(6), l = -kit.dp(6), r = -kit.dp(6))
        add(kit.row { add(a, 0, WRAP, 1f); add(kit.text(f(t.duration), 12f, 400, p.soft), WRAP, WRAP) })
        add(Ticker(kit, 500) { val pos = Music.position(); bar.value = pos.toFloat() / t.duration; a.text = f(minOf(pos, t.duration)) }, 1, 1)
    }
    add(kit.row {
        gravity = Gravity.CENTER
        add(kit.iconBtn(R.drawable.ic_prev, "이전 곡", 46) { Music.send(Music.Cmd.PREV) }, kit.dp(46), kit.dp(46))
        add(kit.iconBtn(if (t?.playing ?: Music.audible()) R.drawable.ic_pause else R.drawable.ic_play, if (t?.playing ?: Music.audible()) "일시정지" else "재생", 60, true) { Music.send(Music.Cmd.TOGGLE); ui.postDelayed({ refreshMusic() }, 500) }, kit.dp(60), kit.dp(60), l = kit.dp(26), r = kit.dp(26))
        add(kit.iconBtn(R.drawable.ic_next, "다음 곡", 46) { Music.send(Music.Cmd.NEXT) }, kit.dp(46), kit.dp(46))
    }, t = kit.dp(if (t != null && t.duration > 0) 6 else 16))
    if (!ok && Music.readable) add(kit.button("알림 접근 켜기", false, null, 44) { musicGuide() }, t = kit.dp(16))
}.also { musicView = it }

fun MainActivity.musicGuide() { sheet { sh ->
    val p = kit.p
    add(kit.title("Music Access", 24f))
    add(kit.text("안드로이드는 다른 앱의 재생 정보를 \"알림 접근\"을 허락한 앱에만 보여줘요. 나고캘린더는 재생 정보만 쓰고, 알림 내용은 읽거나 저장하지 않아요.", 15f, 400, p.soft), t = kit.dp(10))
    listOf("아래 단추를 눌러 나고캘린더의 스위치를 켜요.", "스위치가 회색이거나 \"제한된 설정\"이라고 나오면: 폰 설정 → 애플리케이션 → 나고캘린더 → 오른쪽 위 ⋮ → \"제한된 설정 허용\"을 누른 뒤 다시 켜요.", "음악 앱에서 노래를 틀면 곡 이름과 앨범 그림이 나타나요.").forEachIndexed { i, s ->
        add(kit.row { gravity = Gravity.TOP; add(kit.text("${i + 1}", 15f, 700), kit.dp(24), WRAP); add(kit.text(s, 15f), 0, WRAP, 1f) }, t = kit.dp(14))
    }
    add(kit.button("알림 접근 설정 열기", true) { sh.close(); openMusicPermission() }, t = kit.dp(22))
    add(kit.button("앱 정보 열기") { startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))) }, t = kit.dp(10))
} }

// ─────────── 달력 ───────────

fun MainActivity.calendarScreen(): View = kit.column {
    val p = kit.p; val title = kit.title("", 36f); val year = kit.text("", 14f, 600, p.soft); val info = kit.text("", 13.5f, 400, p.soft); var t = Agenda.Tally(0, 0)
    val bar = Draw(context) { c -> kit.pen.bar(c, RectF(0f, 0f, width.toFloat(), height.toFloat()), t.frac) }
    fun label(m: YearMonth) {
        viewMonth = m; year.text = "${m.year}"; title.text = Fmt.month(m); t = Agenda.tally(Agenda.month(m))
        info.text = if (t.total == 0) "이 달은 비어 있어요" else "${t.total}개 중 ${t.done}개 완료"; bar.invalidate()
    }
    val mv = MonthView(kit, viewMonth, viewDay, false, ::label) { d -> viewDay = d; daySheet(d) }
    monthView = mv; monthLabel = { label(mv.month); mv.reload() }
    add(kit.row {
        add(kit.column { add(year); add(title, t = kit.dp(2)) }, 0, WRAP, 1f)
        add(kit.button("오늘", height = 42) { viewDay = LocalDate.now(); mv.show(YearMonth.now(), viewDay); label(mv.month) }, WRAP, kit.dp(42), r = kit.dp(10))
        add(kit.iconBtn(R.drawable.ic_left, "이전 달", 42) { mv.move(-1) }, kit.dp(42), kit.dp(42), r = kit.dp(10)); add(kit.iconBtn(R.drawable.ic_right, "다음 달", 42) { mv.move(1) }, kit.dp(42), kit.dp(42))
    }, l = kit.dp(6), r = kit.dp(4))
    add(kit.row { add(info, WRAP, WRAP, r = kit.dp(12)); add(bar, 0, kit.dp(7), 1f) }, l = kit.dp(6), r = kit.dp(4), t = kit.dp(12))
    add(FrameLayout(context).apply { background = kit.panel(); clipChildren = false; setPadding(kit.dp(6), kit.dp(6), kit.dp(6), kit.dp(6)); addView(mv, FILL, FILL) }, FILL, 0, 1f, t = kit.dp(16))
    label(viewMonth)
}

// ─────────── 통계 ───────────

fun MainActivity.statsScreen(box: LinearLayout) = box.run {
    val p = kit.p; val m = viewMonth; val l = Agenda.month(m); val all = Agenda.tally(l)
    add(kit.row {
        add(kit.column { add(kit.text("${m.year}", 14f, 600, p.soft)); add(kit.title("${Fmt.month(m)} Recap", 28f), t = kit.dp(3)) }, 0, WRAP, 1f)
        add(kit.iconBtn(R.drawable.ic_left, "이전 달", 42) { viewMonth = m.minusMonths(1); render() }, kit.dp(42), kit.dp(42), r = kit.dp(10)); add(kit.iconBtn(R.drawable.ic_right, "다음 달", 42) { viewMonth = m.plusMonths(1); render() }, kit.dp(42), kit.dp(42))
    }, l = kit.dp(4), r = kit.dp(2))

    fun ring(size: Float, w: Float, t: Agenda.Tally, from: Int, to: Int, font: Float) = Draw(context) { c: Canvas ->
        kit.pen.ring(c, width / 2f, height / 2f, kit.pen.dp(size), kit.pen.dp(w), t.frac, from, to)
        kit.pen.text(c, "${t.pct}%", width / 2f, height / 2f, kit.pen.dp(font), kr.nago.calendar.theme.Fonts.TITLE, p.ink, Paint.Align.CENTER)
    }
    add(kit.card {
        add(kit.row {
            add(ring(50f, 13f, all, p.pri, p.pri2, 24f).apply { contentDescription = "전체 ${all.pct}% 완료" }, kit.dp(134), kit.dp(134), r = kit.dp(18))
            add(kit.column {
                add(kit.text("전체", 14f, 600, p.soft)); add(kit.title("${all.done} / ${all.total}", 32f), t = kit.dp(4))
                add(kit.text(when { all.total == 0 -> "이 달은 비어 있어요"; all.done == all.total -> "모두 끝냈어요"; else -> "${all.total - all.done}개 남았어요" }, 14.5f, 400, p.soft), t = kit.dp(6))
            }, 0, WRAP, 1f)
        })
    }, t = kit.dp(18))
    add(kit.row {
        listOf(Cat.MONEY, Cat.ME, Cat.WORK).forEachIndexed { i, cat ->
            val t = Agenda.tally(l.filter { it.ev.cat == cat }); val k = p.cat(cat)
            add(kit.card(12) {
                gravity = Gravity.CENTER_HORIZONTAL
                add(ring(28f, 8f, t, k.from, k.to, 14.5f).apply { contentDescription = "${cat.label} ${t.pct}% 완료" }, FILL, kit.dp(82))
                add(kit.text(cat.label, 14.5f, 700), WRAP, WRAP, t = kit.dp(6)); add(kit.text("${t.done} / ${t.total}", 13f, 400, p.soft), WRAP, WRAP, t = kit.dp(3), b = kit.dp(4))
            }, 0, WRAP, 1f, l = if (i == 0) 0 else kit.dp(12))
        }
    }, t = kit.dp(16))

    // 주별: 홈의 높이는 그 주의 할일 수, 채운 높이는 끝낸 수
    val first = m.atDay(1); val s0 = first.minusDays((first.dayOfWeek.value % 7).toLong())
    val weeks = generateSequence(s0) { it.plusDays(7) }.takeWhile { it <= m.atEndOfMonth() }.map { s -> val e = s.plusDays(6); Triple(maxOf(s, first), minOf(e, m.atEndOfMonth()), Agenda.tally(l.filter { it.s in s..e })) }.toList()
    val top = maxOf(1, weeks.maxOf { it.third.total })
    add(kit.card {
        add(kit.title("Weekly", 20f)); add(kit.text("한 주에 끝낸 할일 / 전체", 13f, 400, p.soft), t = kit.dp(3))
        add(kit.row {
            weeks.forEach { (a, b, t) -> add(Draw(context) { c ->
                val pen = kit.pen; val cx = width / 2f; val w = pen.dp(20f); val base = height - pen.dp(26f); val room = base - pen.dp(30f)
                pen.text(c, "${Fmt.short(a)}~${b.dayOfMonth}", cx, height - pen.dp(9f), pen.dp(11.5f), 400, p.soft, Paint.Align.CENTER, width.toFloat())
                val h = if (t.total == 0) pen.dp(5f) else maxOf(w, room * t.total / top)
                val r = RectF(cx - w / 2, base - h, cx + w / 2, base); pen.panel(c, r, pen.dp(10f), if (p.soft3d) Look.PRESSED else Look.FLAT)
                if (t.done > 0) { val f = maxOf(w, h * t.frac); val q = RectF(r.left, base - f, r.right, base); c.drawRoundRect(q, pen.dp(10f), pen.dp(10f), pen.fill(p.pri).apply { shader = android.graphics.LinearGradient(0f, base, 0f, base - f, p.pri, p.pri2, android.graphics.Shader.TileMode.CLAMP) }) }
                pen.text(c, if (t.total == 0) "0" else "${t.done}/${t.total}", cx, base - h - pen.dp(13f), pen.dp(13f), 700, if (t.total == 0) p.soft else p.ink, Paint.Align.CENTER)
            }.apply { contentDescription = "${Fmt.short(a)}부터 ${Fmt.short(b)}까지 ${t.total}개 중 ${t.done}개 완료" }, 0, kit.dp(190), 1f) }
        }, t = kit.dp(12))
    }, t = kit.dp(16))
}
