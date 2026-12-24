package kr.nago.calendar.ui

import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.NumberPicker
import kr.nago.calendar.R
import kr.nago.calendar.data.Agenda
import kr.nago.calendar.data.Cat
import kr.nago.calendar.data.Event
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.Holidays
import kr.nago.calendar.data.Occ
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.QuickParse
import kr.nago.calendar.data.Recur
import kr.nago.calendar.data.Rep
import kr.nago.calendar.data.Scope
import kr.nago.calendar.data.Store
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** 알림 고르기 값: 시간이 있는 일정과 없는 일정이 다르다 */
fun remindOptions(timed: Boolean): List<Pair<Int?, String>> =
    if (timed) listOf(null to "안 함", 0 to "정각", 10 to "10분 전", 30 to "30분 전", 60 to "1시간 전", 1440 to "하루 전")
    else listOf(null to "안 함", 0 to "당일", 1440 to "하루 전", 2880 to "이틀 전", 10080 to "일주일 전")

fun remindLabel(v: Int?, timed: Boolean): String {
    val s = remindOptions(timed).firstOrNull { it.first == v }?.second ?: "${v}분 전"
    return if (v == null || timed) s else "$s ${Fmt.time(Prefs.digestTime)}"
}

/** 체크하고 되돌릴 수 있게 */
fun Base.check(o: Occ) { Store.toggle(o.ref) }

fun Base.openOcc(o: Occ) {
    if (o.ev.scope == Scope.PHONE) runCatching {
        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(android.provider.CalendarContract.Events.CONTENT_URI, o.ev.id.toLong()))
            .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, o.s.atTime(o.ev.time ?: LocalTime.MIDNIGHT).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()))
    }.onFailure { toast("폰 캘린더 앱을 열지 못했어요.") }
    else formSheet(Store.find(o.ev.id) ?: return, o.s)
}

private fun EditText(f: (String) -> Unit) = object : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun afterTextChanged(s: Editable) = f(s.toString())
}

/** 한 줄로 적기 */
fun Base.quickSheet(day: LocalDate, onClose: () -> Unit = {}) {
    val today = LocalDate.now(); var cat: Cat? = null; var moved = false
    sheet({ if (!moved) onClose() }) { sh ->
        add(kit.text("할일 추가", 21f, 700))
        val input = kit.field("내일 병원 10시, 매월 10일 보험").apply { imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI }
        add(input, t = kit.dp(14))
        val preview = kit.text("", 14f, 600, kit.p.soft); add(preview, t = kit.dp(10), l = kit.dp(4))
        val cats = kit.column(); add(cats, t = kit.dp(14))
        fun parsed() = QuickParse.parse(input.text.toString(), today, day)
        fun event(): Event? = parsed()?.let { r ->
            Event(Store.newId(), r.title, cat ?: r.cat, r.start, r.end, r.time, r.repeat, skip = r.skip, n = System.currentTimeMillis(), remind = if (r.time != null) 0 else null)
        }
        var shownCat: Cat? = null
        fun show() {
            val r = parsed()
            preview.text = when {
                input.text.isBlank() -> "${Fmt.near(day, today)}에 추가해요"
                r == null -> "날짜를 읽지 못했어요. 예: 1/5 병원"
                else -> listOfNotNull(Fmt.near(r.start.let { if (it < today && r.repeat != null) Recur.occ(Event("", "", start = it, repeat = r.repeat), today, today.plusDays(62)).firstOrNull()?.s ?: it else it }, today), r.end?.let { "~${Fmt.short(it)}" }, r.time?.let(Fmt::time), r.repeat?.label?.let { "$it 반복" }).joinToString(" · ")
            }
            preview.setTextColor(if (r == null && input.text.isNotBlank()) kit.p.sun else kit.p.soft)
            val c = cat ?: r?.cat ?: Cat.ME
            if (c != shownCat) { shownCat = c; cats.removeAllViews(); cats.add(kit.seg(listOf(Cat.MONEY, Cat.ME, Cat.WORK).map { it to it.label }, c, kit.p::cat) { cat = it; shownCat = it }) }
        }
        input.addTextChangedListener(EditText { show() }); show()
        fun save() {
            val e = event() ?: run { if (input.text.isBlank()) preview.apply { text = "할일을 적어주세요."; setTextColor(kit.p.sun) }; return }
            Store.put(e); sh.close(); askNotifyFor(e); toast("${Fmt.near(Recur.occ(e, minOf(today, e.start), today.plusYears(1)).firstOrNull()?.s ?: e.start, today)}에 추가했어요.") { Store.delete(e.id) }
        }
        input.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_DONE) { save(); true } else false }
        add(kit.row {
            add(kit.button("자세히") { moved = true; val e = event(); val typed = input.text.toString(); sh.close(); formSheet(e ?: Event("", typed, start = day), e?.start ?: day, true, onClose) }, 0, WRAP, 1f, r = kit.dp(10))
            add(kit.button("추가", true, R.drawable.ic_plus) { save() }, 0, WRAP, 1.6f)
        }, t = kit.dp(18))
        showKeys(input)
    }
}

/** 자세히 적기와 고치기. [day]는 고치려고 누른 회차 */
fun Base.formSheet(old0: Event, day: LocalDate, isNew: Boolean = false, onClose: () -> Unit = {}) {
    var e = old0; val old = if (isNew) null else old0; val span = java.time.temporal.ChronoUnit.DAYS
    sheet(onClose) { sh ->
        add(kit.row {
            add(kit.text(if (isNew) "할일 추가" else "할일 수정", 21f, 700), 0, WRAP, 1f)
            if (old != null) add(kit.iconBtn(R.drawable.ic_share, "이 일정 보내기", 40) { shareEvents(listOf(old)) }, kit.dp(40), kit.dp(40))
        })
        val title = kit.field("예: 관리비", e.title).apply { addTextChangedListener(EditText { e = e.copy(title = it) }) }
        add(title, t = kit.dp(14))
        add(kit.seg(listOf(Cat.MONEY, Cat.ME, Cat.WORK).map { it to it.label }, e.cat, kit.p::cat) { e = e.copy(cat = it) }, t = kit.dp(12))
        val area = kit.column(); add(area, t = kit.dp(12))
        val err = kit.text("", 14f, 600, kit.p.sun).apply { visibility = android.view.View.GONE }
        fun two(a: android.view.View, b: android.view.View) = kit.row { add(a, 0, WRAP, 1f, r = kit.dp(10)); add(b, 0, WRAP, 1f) }
        fun paint() {
            area.removeAllViews()
            fun d(x: LocalDate) = "${if (x.year != LocalDate.now().year) "${x.year % 100}년 " else ""}${x.monthValue}월 ${x.dayOfMonth}일 ${Fmt.dow(x)}"
            area.add(two(
                kit.picker("시작일", d(e.start)) { dateSheet("시작일", e.start) { v -> val n = v ?: return@dateSheet; val len = e.end?.let { span.between(e.start, it) } ?: 0; e = e.copy(start = n, end = n.plusDays(len).takeIf { len > 0 }); paint() } },
                kit.picker("종료일", d(e.end ?: e.start)) { dateSheet("종료일", e.end ?: e.start) { n -> e = e.copy(end = n?.takeIf { it > e.start }); paint() } },
            ))
            area.add(two(
                kit.picker("시간", e.time?.let(Fmt::time) ?: "하루 종일") { timeSheet(e.time) { t -> val r = if ((e.time == null) != (t == null) && e.remind != null) 0 else e.remind; e = e.copy(time = t, remind = r); paint() } },
                kit.picker("알림", remindLabel(e.remind, e.time != null)) { choose("알림", remindOptions(e.time != null).map { it.first to remindLabel(it.first, e.time != null) }, e.remind) { v -> e = e.copy(remind = v); paint(); askNotify() } },
            ), t = kit.dp(10))
            area.add(kit.head("반복"), t = kit.dp(16))
            area.add(kit.seg(listOf<Pair<Rep?, String>>(null to "안 함") + Rep.entries.map { it to it.label }, e.repeat) { e = e.copy(repeat = it, until = if (it == null) null else e.until); paint() }, t = kit.dp(8))
            if (e.repeat != null) area.add(kit.picker("반복 끝나는 날", e.until?.let(::d) ?: "계속") { dateSheet("반복 끝나는 날", e.until ?: e.start.plusYears(1), clear = "계속 반복") { n -> e = e.copy(until = n); paint() } }, t = kit.dp(10))
            area.add(kit.head("보는 사람"), t = kit.dp(16))
            area.add(kit.seg(listOf(Scope.MINE to "나만", Scope.SHARED to "함께"), e.scope) { e = e.copy(scope = it); paint() }, t = kit.dp(8))
            if (e.scope == Scope.SHARED) area.add(kit.text("함께로 표시한 일정은 모아서 카카오톡 등으로 보낼 수 있어요. 자동으로 전송되지는 않아요.", 13f, 400, kit.p.soft), t = kit.dp(8), l = kit.dp(4))
        }
        paint()
        val memo = kit.field("메모 (선택)", e.memo, 15f, 2).apply { addTextChangedListener(EditText { e = e.copy(memo = it) }) }
        add(memo, t = kit.dp(14)); add(err, t = kit.dp(12), l = kit.dp(4))
        if (old?.repeat != null) add(kit.text("반복 일정이라 저장하면 모든 회차에 적용돼요.", 13f, 400, kit.p.soft), t = kit.dp(12), l = kit.dp(4))
        add(kit.row {
            add(kit.button("취소") { sh.close() }, 0, WRAP, 1f, r = kit.dp(10))
            add(kit.button("저장", true) {
                val end = e.end; val until = e.until
                val bad = when {
                    e.title.isBlank() -> "할일 이름을 적어주세요."
                    e.repeat == Rep.WEEKLY && end != null && span.between(e.start, end) > 6 -> "매주 반복은 7일보다 길 수 없어요."
                    until != null && until < e.start -> "반복이 시작일보다 먼저 끝나요."
                    else -> null
                }
                if (bad != null) { err.text = bad; err.visibility = android.view.View.VISIBLE } else {
                    Store.put(saved(e, old, day)); sh.close(); askNotifyFor(e); toast(if (old == null) "추가했어요." else "수정했어요.")
                }
            }, 0, WRAP, 1.6f)
        }, t = kit.dp(18))
        if (old != null) add(kit.row {
            gravity = Gravity.CENTER; if (kit.bigFont) orientation = LinearLayout.VERTICAL
            fun gone(msg: String, f: () -> Unit) { val keep = Store.find(old.id) ?: old; f(); sh.close(); toast(msg) { Store.put(keep) } }
            if (old.repeat != null) {
                add(kit.link("이 날만 빼기", kit.p.sun) { gone("이 날만 뺐어요.") { Store.find(old.id)?.let { Store.put(it.copy(skip = it.skip + (day.toString() to true))) } } }, WRAP, WRAP)
                add(kit.link("이 날부터 그만하기", kit.p.sun) { gone("이 날부터 반복을 멈췄어요.") { if (day <= old.start) Store.delete(old.id) else Store.find(old.id)?.let { Store.put(it.copy(until = day.minusDays(1))) } } }, WRAP, WRAP, l = kit.dp(8), r = kit.dp(8))
            }
            add(kit.link(if (old.repeat != null) "전체 삭제" else "삭제", kit.p.sun) { gone("삭제했어요.") { Store.delete(old.id) } }, WRAP, WRAP)
        }, t = kit.dp(8))
        if (isNew && e.title.isBlank()) showKeys(title)
    }
}

/** 고친 내용에 맞춰 체크 기록을 옮긴다 */
fun saved(e: Event, old: Event?, day: LocalDate): Event {
    val new = e.copy(id = e.id.ifEmpty { Store.newId() }, title = e.title.trim(), memo = e.memo.trim(), n = if (e.n == 0L) System.currentTimeMillis() else e.n)
    if (old == null) return new
    // 시트를 열어 둔 사이 위젯에서 한 체크를 덮어쓰지 않는다
    val now = Store.find(old.id) ?: old
    return when {
        (old.repeat != null) != (new.repeat != null) -> {
            val was = now.done[if (old.repeat != null) day.toString() else "once"] == true
            new.copy(done = if (was) mapOf((if (new.repeat != null) new.start.toString() else "once") to true) else emptyMap(), skip = emptyMap())
        }
        new.repeat != null && new.repeat == old.repeat && new.start != old.start -> new.copy(done = Recur.rekey(now.done, new.repeat, old.start, new.start), skip = Recur.rekey(now.skip, new.repeat, old.start, new.start))
        else -> new.copy(done = now.done, skip = now.skip)
    }
}

fun Base.dateSheet(title: String, now: LocalDate, clear: String? = null, pick: (LocalDate?) -> Unit) { hideKeys(); sheet { sh ->
    val name = kit.text("", 19f, 700)
    fun label(m: YearMonth) { name.text = "${m.year}년 ${m.monthValue}월" }
    lateinit var mv: MonthView
    mv = MonthView(kit, YearMonth.from(now), now, true, ::label) { d -> pick(d); sh.close() }
    label(mv.month)
    add(kit.text(title, 13.5f, 600, kit.p.soft))
    add(kit.row {
        add(name, 0, WRAP, 1f)
        add(kit.iconBtn(R.drawable.ic_left, "이전 달", 40) { mv.move(-1) }, kit.dp(40), kit.dp(40), r = kit.dp(10)); add(kit.iconBtn(R.drawable.ic_right, "다음 달", 40) { mv.move(1) }, kit.dp(40), kit.dp(40))
    }, t = kit.dp(4))
    add(mv, FILL, kit.dp(300), t = kit.dp(10))
    if (clear != null) add(kit.button(clear) { pick(null); sh.close() }, t = kit.dp(10))
} }

fun Base.timeSheet(now: LocalTime?, title: String = "시간", allowNone: Boolean = true, pick: (LocalTime?) -> Unit) { hideKeys(); sheet { sh ->
    add(kit.text(title, 21f, 700))
    val t = now ?: LocalTime.of(9, 0)
    // 숫자 돌림판 글자색은 테마를 따르므로 밝기에 맞는 테마로 감싼다
    val themed = android.view.ContextThemeWrapper(this@timeSheet, if (kit.p.dark) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light)
    fun wheel(v: List<String>, at: Int) = NumberPicker(themed).apply {
        minValue = 0; maxValue = v.size - 1; displayedValues = v.toTypedArray(); value = at; descendantFocusability = LinearLayout.FOCUS_BLOCK_DESCENDANTS; wrapSelectorWheel = v.size > 2
        if (android.os.Build.VERSION.SDK_INT >= 29) { textColor = kit.p.ink; textSize = kit.pen.dp(21f) }
    }
    val half = wheel(listOf("오전", "오후"), t.hour / 12); val hour = wheel((1..12).map { "$it" }, (t.hour + 11) % 12); val min = wheel((0..11).map { "%02d".format(it * 5) }, (t.minute / 5))
    add(kit.row { gravity = Gravity.CENTER; listOf(half, hour, min).forEach { add(it, 0, kit.dp(170), 1f) } }, t = kit.dp(6))
    add(kit.row {
        if (allowNone) add(kit.button("하루 종일") { pick(null); sh.close() }, 0, WRAP, 1f, r = kit.dp(10))
        add(kit.button("확인", true) { pick(LocalTime.of((hour.value + 1) % 12 + half.value * 12, min.value * 5)); sh.close() }, 0, WRAP, 1f)
    }, t = kit.dp(12))
} }

fun <T> Base.choose(title: String, items: List<Pair<T, String>>, now: T, pick: (T) -> Unit) { hideKeys(); sheet { sh ->
    add(kit.text(title, 21f, 700))
    items.forEach { (v, s) ->
        add(kit.row {
            minimumHeight = kit.dp(52); add(kit.text(s, 16f, if (v == now) 700 else 400), 0, WRAP, 1f)
            if (v == now) add(kit.icon(R.drawable.ic_check, 20), kit.dp(20), kit.dp(20)); kit.tap(this, s) { pick(v); sh.close() }
        }, t = kit.dp(2))
    }
} }

/** 하루의 체크리스트 */
fun Base.daySheet(day0: LocalDate, onClose: () -> Unit = {}) {
    var day = day0; var next = false
    sheet({ if (!next) onClose() }, live = true) { sh ->
        val today = LocalDate.now(); val l = Agenda.day(day); val hol = Holidays.of(day)
        add(kit.row {
            add(kit.column {
                add(kit.text(listOfNotNull(hol, if (day == today) "오늘" else null).joinToString(" · ").ifEmpty { "${day.year}년" }, 13.5f, 600, if (hol != null) kit.p.sun else kit.p.soft))
                add(kit.text(Fmt.nice(day), 23f, 700), t = kit.dp(3))
            }, 0, WRAP, 1f)
            add(kit.iconBtn(R.drawable.ic_left, "하루 전", 40) { day = day.minusDays(1); sh.again() }, kit.dp(40), kit.dp(40), r = kit.dp(10))
            add(kit.iconBtn(R.drawable.ic_right, "하루 뒤", 40) { day = day.plusDays(1); sh.again() }, kit.dp(40), kit.dp(40))
        })
        if (l.isEmpty()) add(kit.text("할일이 없는 날이에요.", 15f, 400, kit.p.soft).apply { gravity = Gravity.CENTER; setPadding(0, kit.dp(26), 0, kit.dp(22)) })
        else { val t = Agenda.tally(l); add(kit.text("${t.total}개 중 ${t.done}개 완료", 13.5f, 400, kit.p.soft), t = kit.dp(10)) }
        l.forEach { o -> add(kit.todo(o, false, { check(o) }) { openOcc(o) }, t = kit.dp(10)) }
        if (day == today) {
            val late = Agenda.late(today)
            if (late.isNotEmpty()) add(kit.head("지난 할일 중 남은 것"), t = kit.dp(20))
            late.forEach { o -> add(kit.todo(o, true, { check(o) }) { openOcc(o) }, t = kit.dp(10)) }
        }
        add(kit.button("이 날에 추가", true, R.drawable.ic_plus) { next = true; sh.close(); quickSheet(day, onClose) }, t = kit.dp(18))
    }
}
