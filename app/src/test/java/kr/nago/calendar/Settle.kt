package kr.nago.calendar

import android.os.Looper
import kr.nago.calendar.weather.WeatherRepo
import kr.nago.calendar.widget.Widgets
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

/**
 * 검사가 끝나면 앱의 배경 작업(날씨 받기, 위젯 그리기)이 다 끝나기를 기다린다.
 * 남은 작업이 다음 검사의 가상 화면을 초기화하는 순간과 겹치면 창 크기가 0이 되어 엉뚱한 검사가 실패한다.
 */
class Settle : ExternalResource() {
    private fun io(o: Any) = o.javaClass.getDeclaredField("io").apply { isAccessible = true }.get(o) as ExecutorService
    override fun after() {
        // 날씨가 끝나면 화면 스레드를 거쳐 위젯을 다시 그리므로 차례로 몇 번 돈다
        repeat(3) { for (o in listOf(WeatherRepo, Widgets)) { io(o).submit { }.get(30, TimeUnit.SECONDS); shadowOf(Looper.getMainLooper()).idle() } }
        for (o in listOf(WeatherRepo, Widgets)) io(o).submit { }.get(30, TimeUnit.SECONDS)
    }
}
