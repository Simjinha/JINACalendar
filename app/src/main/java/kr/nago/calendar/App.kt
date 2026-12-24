package kr.nago.calendar

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import kr.nago.calendar.data.PhoneCal
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.Store
import kr.nago.calendar.music.Music
import kr.nago.calendar.remind.Reminder
import kr.nago.calendar.theme.Theme
import kr.nago.calendar.theme.Wall
import kr.nago.calendar.weather.RefreshJob
import kr.nago.calendar.weather.WeatherRepo
import kr.nago.calendar.widget.Widgets

class App : Application() {
    private var night = false

    override fun onCreate() {
        super.onCreate()
        start(this)
        night = Theme.isNight(this)
        Store.listen { Widgets.refresh(this); Reminder.changed(this) }
        Music.listen { Widgets.music(this) }; Music.watchVolume { Widgets.music(this) }; Wall.watch(this) { Widgets.refresh(this) }
        Reminder.channels(this); Reminder.fire(this); Reminder.schedule(this); RefreshJob.schedule(this); Music.start()
    }

    /** 다크 모드가 바뀌면 위젯도 새 색으로 */
    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        if (Theme.isNight(this) != night) { night = !night; Widgets.refresh(this) }
    }

    companion object {
        /** 화면이든 위젯이든 먼저 깨어난 쪽이 읽어 둔다 */
        fun start(ctx: Context) { Prefs.init(ctx); PhoneCal.init(ctx); Store.init(ctx); WeatherRepo.init(ctx); Music.init(ctx) }
    }
}
