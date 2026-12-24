package kr.nago.calendar.data

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalTime
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** 설정 값. 앱과 위젯이 같은 프로세스에서 함께 쓴다 */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) { sp = ctx.applicationContext.getSharedPreferences("nago", Context.MODE_PRIVATE) }

    private class Pref<T>(val get: SharedPreferences.(String) -> T, val put: SharedPreferences.Editor.(String, T) -> Unit) : ReadWriteProperty<Prefs, T> {
        override fun getValue(thisRef: Prefs, property: KProperty<*>) = sp.get(property.name)
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: T) { sp.edit().apply { put(property.name, value) }.apply() }
    }
    private fun str(def: String) = Pref({ getString(it, def)!! }, { k, v: String -> putString(k, v) })
    private fun bool(def: Boolean) = Pref({ getBoolean(it, def) }, { k, v: Boolean -> putBoolean(k, v) })
    private fun int(def: Int) = Pref({ getInt(it, def) }, { k, v: Int -> putInt(k, v) })
    private fun long(def: Long) = Pref({ getLong(it, def) }, { k, v: Long -> putLong(k, v) })
    private fun set() = Pref({ getStringSet(it, emptySet())!!.toSet() }, { k, v: Set<String> -> putStringSet(k, v) })

    /** 테마: Style.key, auto|light|dark, 강조색 번호(-1은 테마 기본) */
    var style by str("planner")
    var mode by str("auto")
    var accent by int(-1)

    /** 날씨 위치 */
    var place by str("서울")
    var lat by str("37.5665")
    var lon by str("126.9780")
    var followGps by bool(false)

    /** 앱 안 플레이어의 모양: tape|lp */
    var player by str("tape")

    /** 임시 앨범 커버 번호. 다음/이전 곡을 누르면 넘어간다 */
    var cover by int(0)

    /** 폰 캘린더 */
    var phoneCal by bool(false)
    var hiddenCals by set()

    /** 알림 */
    var notify by bool(true)
    var digest by bool(true)
    var digestAt by int(9 * 60)
    var askedNotify by bool(false)
    var lastCheck by long(0)
    var nextAlarm by long(0)
    val digestTime: LocalTime get() = LocalTime.of(digestAt / 60, digestAt % 60)

    /**
     * 위젯별 설정. 0번은 새로 놓는 위젯의 기본값.
     * style: 비어 있으면 색 없는 투명 유리, "app"이면 앱과 같은 테마, 아니면 테마 이름. mode: 비어 있으면 자동.
     * 유리 진하기(%)는 투명 유리(glass), 테마(tone), 화이트(snow)가 따로 기억한다. accent: -1이면 테마의 색
     */
    private fun wkey(id: Int, k: String) = if (sp.contains("w$id.$k")) "w$id.$k" else "w0.$k"
    fun widgetStyle(id: Int) = sp.getString(wkey(id, "style"), "")!!
    fun widgetMode(id: Int) = sp.getString(wkey(id, "mode"), "")!!
    /** 진하기를 기억하는 칸과 기본값 */
    private val shades = listOf("glass" to 40, "tone" to 80, "snow" to 100)
    private fun shade(s: String) = shades[if (s.isEmpty()) 0 else if (widgetWhite(s)) 2 else 1]
    /** 늘 하얀 위젯인지 */
    fun widgetWhite(s: String) = s == "white" || s == "app" && style == "white"
    fun widgetAlpha(id: Int, style: String = widgetStyle(id)) = shade(style).let { (k, v) -> sp.getInt(wkey(id, k), v) }
    fun widgetAccent(id: Int) = sp.getInt(wkey(id, "accent"), -1)
    fun widgetAnalog(id: Int) = sp.getBoolean("w$id.analog", false)
    fun setWidget(id: Int, style: String, mode: String, alpha: Int, analog: Boolean, accent: Int = -1) =
        sp.edit().putString("w$id.style", style).putString("w$id.mode", mode).putInt("w$id.${shade(style).first}", alpha).putInt("w$id.accent", accent).putBoolean("w$id.analog", analog).apply()
    /** 플레이어 모양: 비어 있으면 그 위젯의 원래 모양 */
    fun widgetDeck(id: Int) = sp.getString("w$id.deck", "")!!
    fun setWidgetDeck(id: Int, v: String) = sp.edit().putString("w$id.deck", v).apply()
    /** 테마만 옮긴다. 시계 모양은 위젯마다 그대로. 돌려주는 것을 부르면 되돌린다 */
    fun copyWidget(from: Int, to: List<Int>): () -> Unit {
        val keys = to.filter { it != from }.flatMap { id -> (listOf("style", "mode", "accent") + shades.map { it.first }).map { "w$id.$it" } }; val old = sp.all.filterKeys { it in keys }
        val style = widgetStyle(from); val mode = widgetMode(from); val dense = shades.map { (k, v) -> k to sp.getInt(wkey(from, k), v) }; val accent = widgetAccent(from)
        sp.edit().apply { for (id in to) if (id != from) { putString("w$id.style", style); putString("w$id.mode", mode); dense.forEach { (k, v) -> putInt("w$id.$k", v) }; putInt("w$id.accent", accent) } }.apply()
        return { sp.edit().apply { keys.forEach { k -> when (val v = old[k]) { is String -> putString(k, v); is Int -> putInt(k, v); else -> remove(k) } } }.apply() }
    }

    /** 위젯이 보고 있는 달(yyyy-MM)과 날. 비어 있으면 오늘 */
    fun widgetMonth(id: Int) = sp.getString("w$id.month", "")!!
    fun widgetDay(id: Int) = sp.getString("w$id.day", "")!!
    fun setWidgetView(id: Int, month: String, day: String) = sp.edit().putString("w$id.month", month).putString("w$id.day", day).apply()
    fun dropWidget(id: Int) = sp.edit().apply { listOf("style", "mode", "alpha", "glass", "tone", "snow", "accent", "analog", "deck", "month", "day").forEach { remove("w$id.$it") } }.apply()
}
