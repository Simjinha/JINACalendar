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

    /** 위젯별 설정. 테마가 비어 있으면 앱과 같게, 밝기가 비어 있으면 배경화면에 맞춘다. glass는 유리의 진하기(%) */
    fun widgetStyle(id: Int) = sp.getString("w$id.style", "")!!
    fun widgetMode(id: Int) = sp.getString("w$id.mode", "")!!
    fun widgetAlpha(id: Int) = sp.getInt("w$id.glass", 40)
    fun widgetAnalog(id: Int) = sp.getBoolean("w$id.analog", false)
    fun setWidget(id: Int, style: String, mode: String, alpha: Int, analog: Boolean) =
        sp.edit().putString("w$id.style", style).putString("w$id.mode", mode).putInt("w$id.glass", alpha).putBoolean("w$id.analog", analog).apply()

    /** 위젯이 보고 있는 달(yyyy-MM)과 날. 비어 있으면 오늘 */
    fun widgetMonth(id: Int) = sp.getString("w$id.month", "")!!
    fun widgetDay(id: Int) = sp.getString("w$id.day", "")!!
    fun setWidgetView(id: Int, month: String, day: String) = sp.edit().putString("w$id.month", month).putString("w$id.day", day).apply()
    fun dropWidget(id: Int) = sp.edit().apply { listOf("style", "mode", "alpha", "glass", "analog", "month", "day").forEach { remove("w$id.$it") } }.apply()
}
