package kr.nago.calendar.weather

import android.Manifest
import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.CancellationSignal
import android.os.Looper
import android.provider.CalendarContract
import android.util.Log
import kr.nago.calendar.data.PhoneCal
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.Store
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

enum class Sky(val label: String) { CLEAR("맑음"), PARTLY("구름 조금"), CLOUDY("흐림"), FOG("안개"), DRIZZLE("이슬비"), RAIN("비"), SNOW("눈"), THUNDER("천둥번개") }

data class Weather(
    val place: String, val at: Long, val temp: Int, val feels: Int, val humidity: Int, val wind: Int, val code: Int, val day: Boolean,
    val hours: List<Hour>, val days: List<Day>,
) {
    data class Hour(val t: LocalDateTime, val temp: Int, val code: Int, val rain: Int)
    data class Day(val d: LocalDate, val hi: Int, val lo: Int, val code: Int, val rain: Int)

    val sky get() = sky(code)
    val label get() = label(code)
    fun today(today: LocalDate = LocalDate.now()) = days.firstOrNull { it.d == today }
    fun from(today: LocalDate = LocalDate.now()) = days.filter { it.d >= today }

    companion object {
        /** WMO 날씨 코드 */
        fun sky(c: Int) = when (c) {
            0, 1 -> Sky.CLEAR; 2 -> Sky.PARTLY; 3 -> Sky.CLOUDY; 45, 48 -> Sky.FOG
            in 51..57 -> Sky.DRIZZLE; in 61..67, in 80..82 -> Sky.RAIN
            in 71..77, 85, 86 -> Sky.SNOW; in 95..99 -> Sky.THUNDER; else -> Sky.CLOUDY
        }
        fun label(c: Int) = when (c) { 1 -> "대체로 맑음"; 66, 67 -> "어는 비"; in 80..82 -> "소나기"; 85, 86 -> "소낙눈"; else -> sky(c).label }

        fun parse(o: JSONObject, place: String, at: Long): Weather {
            val c = o.getJSONObject("current"); val h = o.getJSONObject("hourly"); val d = o.getJSONObject("daily")
            fun JSONObject.num(k: String, i: Int) = getJSONArray(k).optDouble(i, 0.0).let { if (it.isNaN()) 0 else it.roundToInt() }
            val ht = h.getJSONArray("time"); val dt = d.getJSONArray("time")
            return Weather(
                place, at, c.getDouble("temperature_2m").roundToInt(), c.getDouble("apparent_temperature").roundToInt(),
                c.optDouble("relative_humidity_2m", 0.0).roundToInt(), c.optDouble("wind_speed_10m", 0.0).roundToInt(),
                c.getInt("weather_code"), c.optInt("is_day", 1) == 1,
                (0 until ht.length()).map { Hour(LocalDateTime.parse(ht.getString(it)), h.num("temperature_2m", it), h.num("weather_code", it), h.num("precipitation_probability", it)) },
                (0 until dt.length()).map { Day(LocalDate.parse(dt.getString(it)), d.num("temperature_2m_max", it), d.num("temperature_2m_min", it), d.num("weather_code", it), d.num("precipitation_probability_max", it)) },
            )
        }
    }
}

data class Place(val name: String, val area: String, val lat: Double, val lon: Double)

/** Open-Meteo 예보. 키가 필요 없고, 위치(위도·경도) 말고는 아무것도 보내지 않는다 */
object WeatherRepo {
    private lateinit var app: Context
    private val io = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private val file get() = File(app.filesDir, "weather.json")

    @Volatile var now: Weather? = null
    @Volatile var error: String? = null; private set

    /** 자주 찾는 도시. 인터넷이 없어도 고를 수 있다 */
    val CITIES = listOf(
        Place("서울", "", 37.5665, 126.9780), Place("인천", "", 37.4563, 126.7052), Place("수원", "경기", 37.2636, 127.0286),
        Place("고양", "경기", 37.6584, 126.8320), Place("성남", "경기", 37.4200, 127.1265), Place("용인", "경기", 37.2411, 127.1776),
        Place("춘천", "강원", 37.8813, 127.7298), Place("강릉", "강원", 37.7519, 128.8761), Place("청주", "충북", 36.6424, 127.4890),
        Place("천안", "충남", 36.8151, 127.1139), Place("대전", "", 36.3504, 127.3845), Place("세종", "", 36.4800, 127.2890),
        Place("전주", "전북", 35.8242, 127.1480), Place("광주", "", 35.1595, 126.8526), Place("목포", "전남", 34.8118, 126.3922),
        Place("여수", "전남", 34.7604, 127.6622), Place("대구", "", 35.8714, 128.6014), Place("포항", "경북", 36.0190, 129.3435),
        Place("경주", "경북", 35.8562, 129.2247), Place("울산", "", 35.5384, 129.3114), Place("부산", "", 35.1796, 129.0756),
        Place("창원", "경남", 35.2280, 128.6811), Place("진주", "경남", 35.1800, 128.1076), Place("제주", "", 33.4996, 126.5312),
    )

    fun init(ctx: Context) {
        app = ctx.applicationContext
        runCatching {
            if (file.exists()) JSONObject(file.readText()).let { now = Weather.parse(it.getJSONObject("data"), it.getString("place"), it.getLong("at")) }
        }
    }

    fun set(p: Place, gps: Boolean = false) {
        Prefs.place = p.name; Prefs.lat = "%.4f".format(Locale.US, p.lat); Prefs.lon = "%.4f".format(Locale.US, p.lon); Prefs.followGps = gps
    }

    fun stale(minutes: Int = 45) = now.let { it == null || it.place != Prefs.place || System.currentTimeMillis() - it.at > minutes * 60_000L }

    /** 뒤에서 새로 받는다. [done]은 작업 스레드에서 불린다 */
    fun refresh(force: Boolean = false, done: (Boolean) -> Unit = {}) {
        if (!force && !stale()) return done(true)
        if (!busy.compareAndSet(false, true)) return done(false)
        io.execute {
            val ok = try { load(); error = null; true } catch (e: Exception) {
                Log.w("Nago", "날씨를 받지 못함", e); error = "날씨를 받지 못했어요. 인터넷 연결을 확인해 주세요."; false
            } finally { busy.set(false) }
            Store.changed(); done(ok)
        }
    }

    private fun load() {
        val place = Prefs.place
        val o = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=${Prefs.lat}&longitude=${Prefs.lon}" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=7"))
        val at = System.currentTimeMillis()
        now = Weather.parse(o, place, at)
        file.writeText(JSONObject().put("place", place).put("at", at).put("data", o).toString())
    }

    fun search(q: String): List<Place> {
        val local = CITIES.filter { it.name.contains(q.trim()) }
        val o = runCatching { JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=8&language=ko&format=json&name=" + URLEncoder.encode(q.trim(), "UTF-8"))) }.getOrNull()
        val a = o?.optJSONArray("results")
        val net = if (a == null) emptyList() else (0 until a.length()).map { a.getJSONObject(it) }.map {
            Place(it.getString("name"), listOf(it.optString("country"), it.optString("admin1")).filter(String::isNotBlank).distinct().joinToString(" "), it.getDouble("latitude"), it.getDouble("longitude"))
        }
        return (local + net.filter { n -> local.none { l -> kotlin.math.abs(l.lat - n.lat) < .15 && kotlin.math.abs(l.lon - n.lon) < .15 } })
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000; c.readTimeout = 12_000; c.setRequestProperty("User-Agent", "NagoCalendar")
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().readText()
        } finally { c.disconnect() }
    }

    // ── 현재 위치 ──
    fun canLocate() = app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** 대략적인 위치를 한 번 읽어 동네 이름으로 바꾼다. 결과는 작업 스레드에서 온다 */
    @SuppressLint("MissingPermission")
    fun locate(done: (Place?) -> Unit) {
        if (!canLocate()) return done(null)
        val lm = app.getSystemService(LocationManager::class.java)
        val enabled = lm.getProviders(true)
        fun use(l: Location?) { io.execute { done(l?.let(::name)) } }
        val last = enabled.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000L) return use(last)
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in enabled } ?: return use(last)
        val once = AtomicBoolean(false)
        val finish = { l: Location? -> if (once.compareAndSet(false, true)) use(l ?: last) }
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(provider, CancellationSignal(), app.mainExecutor) { finish(it) }
            else @Suppress("DEPRECATION") lm.requestSingleUpdate(provider, object : android.location.LocationListener {
                override fun onLocationChanged(l: Location) { finish(l) }
                @Deprecated("") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }, Looper.getMainLooper())
        }.onFailure { finish(null) }
        android.os.Handler(Looper.getMainLooper()).postDelayed({ finish(null) }, 15_000)
    }

    @Suppress("DEPRECATION")
    private fun name(l: Location): Place {
        val a = runCatching { Geocoder(app, Locale.KOREA).getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull() }.getOrNull()
        val near = CITIES.minBy { (it.lat - l.latitude) * (it.lat - l.latitude) + (it.lon - l.longitude) * (it.lon - l.longitude) }
        val n = a?.subLocality ?: a?.locality ?: a?.subAdminArea ?: a?.adminArea ?: (near.name + " 근처")
        return Place(n, a?.adminArea ?: "", l.latitude, l.longitude)
    }
}

/** 한 시간마다 날씨를 새로 받고, 폰 캘린더가 바뀌면 위젯을 고친다 */
class RefreshJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        if (p.jobId == CALENDAR) {
            PhoneCal.clear(); Store.changed(); watchCalendar(this)
            return false
        }
        // 위치 권한이 "앱 사용 중에만"이면 뒤에서는 마지막 위치를 그대로 쓴다
        WeatherRepo.refresh(force = true) { ok -> jobFinished(p, !ok) }
        return true
    }

    override fun onStopJob(p: JobParameters) = true

    companion object {
        private const val WEATHER = 1
        private const val CALENDAR = 2

        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(WEATHER) == null) js.schedule(
                JobInfo.Builder(WEATHER, ComponentName(ctx, RefreshJob::class.java)).setPeriodic(60 * 60_000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
            watchCalendar(ctx)
        }

        fun watchCalendar(ctx: Context) {
            if (!PhoneCal.on) return
            ctx.getSystemService(JobScheduler::class.java).schedule(
                JobInfo.Builder(CALENDAR, ComponentName(ctx, RefreshJob::class.java))
                    .addTriggerContentUri(JobInfo.TriggerContentUri(Uri.parse("content://${CalendarContract.AUTHORITY}/"), JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                    .setTriggerContentUpdateDelay(1500).setTriggerContentMaxDelay(20_000).build())
        }
    }
}
