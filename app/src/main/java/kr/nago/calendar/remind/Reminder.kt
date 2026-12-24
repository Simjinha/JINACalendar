package kr.nago.calendar.remind

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kr.nago.calendar.R
import kr.nago.calendar.data.Agenda
import kr.nago.calendar.data.Fmt
import kr.nago.calendar.data.Occ
import kr.nago.calendar.data.Prefs
import kr.nago.calendar.data.Recur
import kr.nago.calendar.data.Store
import kr.nago.calendar.ui.MainActivity
import kr.nago.calendar.widget.Widgets
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 알림. 일정마다 알람을 걸지 않고 "다음 한 번"만 걸어 두고, 울릴 때 그때까지 온 것을 모두 띄운 뒤 다음 것을 건다.
 * 자정에는 위젯 날짜를 바꾸기 위해서도 깨어난다.
 */
object Reminder {
    private const val EVENTS = "events"
    private const val DIGEST = "digest"
    private val zone get() = ZoneId.systemDefault()

    data class Due(val at: LocalDateTime, val o: Occ)

    /** (from, to] 사이에 울릴 일정 */
    fun due(from: LocalDateTime, to: LocalDateTime): List<Due> = Store.events.filter { it.remind != null }.flatMap { ev ->
        val lead = ev.remind!!.toLong()
        Recur.occ(ev, from.toLocalDate(), to.plusMinutes(lead).toLocalDate()).filter { !it.done && it.s >= from.toLocalDate() }
            .map { Due(it.s.atTime(ev.time ?: Prefs.digestTime).minusMinutes(lead), it) }
    }.filter { it.at > from && it.at <= to }.sortedBy { it.at }

    private fun nextDigest(now: LocalDateTime): LocalDateTime = now.toLocalDate().atTime(Prefs.digestTime).let { if (it > now) it else it.plusDays(1) }

    /** 다음에 깨어날 때 */
    fun next(now: LocalDateTime): LocalDateTime {
        val c = arrayListOf(now.toLocalDate().plusDays(1).atStartOfDay())
        if (Prefs.notify) {
            due(now, now.plusDays(2)).firstOrNull()?.let { c += it.at }
            if (Prefs.digest) c += nextDigest(now)
        }
        return c.min()
    }

    private fun alarm(ctx: Context) = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, AlarmReceiver::class.java).setAction("kr.nago.calendar.ALARM"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** 일정이나 설정이 바뀌었을 때. 이미 지난 시각으로 새로 적은 일정이 나중에 뒤늦게 울리지 않도록 확인 시점을 지금으로 당긴다 */
    fun changed(ctx: Context) {
        val now = System.currentTimeMillis()
        // 걸어 둔 알람 시각이 지났는데 아직 안 왔으면(절전 등) 먼저 띄운다
        if (Prefs.nextAlarm in 1..now) fire(ctx) else Prefs.lastCheck = now
        schedule(ctx)
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val at = next(LocalDateTime.now()).atZone(zone).toInstant().toEpochMilli()
        Prefs.nextAlarm = at
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(ctx)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(ctx))
        } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(ctx)) }
    }

    fun allowed(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun channels(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel(EVENTS, "일정 알림", NotificationManager.IMPORTANCE_HIGH).apply { description = "일정마다 정한 시각에 알려요" },
        NotificationChannel(DIGEST, "아침 요약", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "오늘 할일을 아침에 한 번 알려요" },
    ))

    /** 지난번 확인 뒤로 온 알림을 띄운다. 폰이 꺼져 있던 동안의 것은 12시간까지만 */
    fun fire(ctx: Context, now: LocalDateTime = LocalDateTime.now()) {
        val last = if (Prefs.lastCheck == 0L) now.minusMinutes(1) else LocalDateTime.ofInstant(Instant.ofEpochMilli(Prefs.lastCheck), zone)
        Prefs.lastCheck = now.atZone(zone).toInstant().toEpochMilli()
        if (!Prefs.notify || !allowed(ctx)) return
        val from = maxOf(last, now.minusHours(12))
        if (from >= now) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        due(from, now).forEach { d ->
            val o = d.o; val today = now.toLocalDate()
            val text = listOfNotNull(Fmt.near(o.s, today), o.ev.time?.let(Fmt::time), o.ev.memo.ifBlank { null }).joinToString(" · ")
            val check = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, AlarmReceiver::class.java).setAction("kr.nago.calendar.DONE").setData(Uri.parse("nago:done/" + Uri.encode(o.ref))), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            nm.notify(o.ref.hashCode(), Notification.Builder(ctx, EVENTS).setSmallIcon(R.drawable.ic_check).setContentTitle(o.ev.title).setContentText(text)
                .setContentIntent(MainActivity.open(ctx, o.s)).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER)
                .addAction(Notification.Action.Builder(null, "완료", check).build()).build())
        }
        val at = now.toLocalDate().atTime(Prefs.digestTime)
        if (Prefs.digest && at > from && at <= now) {
            val left = Agenda.day(now.toLocalDate()).filter { !it.done }
            if (left.isNotEmpty()) nm.notify(1, Notification.Builder(ctx, DIGEST).setSmallIcon(R.drawable.ic_list).setContentTitle("오늘 할일 ${left.size}개")
                .setContentText(left.joinToString(", ") { it.ev.title }).setStyle(Notification.BigTextStyle().bigText(left.joinToString("\n") { "• " + it.ev.title }))
                .setContentIntent(MainActivity.open(ctx, now.toLocalDate())).setAutoCancel(true).build())
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        when (i.action) {
            "kr.nago.calendar.DONE" -> {
                val ref = Uri.decode(i.data?.schemeSpecificPart?.removePrefix("done/") ?: return)
                Store.toggle(ref, true)
                ctx.getSystemService(NotificationManager::class.java).cancel(ref.hashCode())
            }
            // 알람, 재부팅, 앱 갱신, 시계·시간대 변경
            else -> { if (java.time.LocalTime.now().let { it.hour == 0 && it.minute < 10 }) Widgets.resetViews(ctx); Reminder.fire(ctx); Reminder.schedule(ctx); Widgets.refresh(ctx, goAsync()) }
        }
    }
}
