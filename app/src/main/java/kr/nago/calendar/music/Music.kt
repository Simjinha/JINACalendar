package kr.nago.calendar.music

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import android.view.KeyEvent
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 폰에서 재생 중인 음악을 읽고 조작한다.
 * full 버전에서 알림 접근 권한이 있으면 미디어 세션으로 곡 정보·앨범 그림·탐색까지, 없으면 이어폰 버튼과 같은 미디어 키로 재생/다음/이전만.
 */
object Music {
    data class Track(val title: String, val artist: String, val art: Bitmap?, val app: String, val pkg: String, val playing: Boolean, val duration: Long,
        /** 재생 자리가 바뀐 것을 알아채는 값. 저절로 흐르는 동안에는 그대로다 */
        val at: Long = 0)

    enum class Cmd { TOGGLE, NEXT, PREV }

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private var controller: MediaController? = null
    private var watching = false
    /** 곡 정보를 물을 때마다 앨범 그림이 새로 건너오므로, 바뀌었다고 할 때만 받아 둔다 */
    private var meta: MediaMetadata? = null
    private var cover: Bitmap? = null

    @Volatile var track: Track? = null

    fun init(ctx: Context) { app = ctx.applicationContext; hearing = false }
    fun listen(f: () -> Unit) { listeners += f }
    fun unlisten(f: () -> Unit) { listeners -= f }

    // 기본 버전에는 이 서비스가 없으므로 이름으로만 가리킨다
    private val component get() = ComponentName(app.packageName, "kr.nago.calendar.music.MusicService")

    /** 곡 정보를 읽는 기능이 든 버전(full)인지 */
    val readable: Boolean get() = runCatching { app.packageManager.getServiceInfo(component, 0) }.isSuccess
    private val msm get() = app.getSystemService(MediaSessionManager::class.java)

    fun allowed(): Boolean = readable && if (Build.VERSION.SDK_INT >= 27) app.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component)
        else Settings.Secure.getString(app.contentResolver, "enabled_notification_listeners").orEmpty()
        .split(':').any { ComponentName.unflattenFromString(it)?.packageName == app.packageName }

    /** 권한 화면. 가능하면 이 앱 항목으로 바로 연다 */
    fun permissionIntent(): Intent =
        if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }
    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(s: PlaybackState?) { main.post { if (allowed()) active()?.let(::pick) else read() } }
        override fun onMetadataChanged(m: MediaMetadata?) { load(m); read() }
        override fun onSessionDestroyed() { active()?.let(::pick) }
    }

    private fun active(): List<MediaController>? = try { msm.getActiveSessions(component) } catch (e: SecurityException) { null }

    /** 권한이 있으면 재생 세션을 지켜보기 시작한다. 여러 번 불러도 된다 */
    fun start() {
        if (!allowed()) { stop(); hear(); return }
        val now = active() ?: return
        if (!watching) try { msm.addOnActiveSessionsChangedListener(sessions, component, main); watching = true } catch (e: SecurityException) { return }
        pick(now)
    }

    fun stop() {
        if (watching) runCatching { msm.removeOnActiveSessionsChangedListener(sessions) }
        watching = false; controller?.unregisterCallback(callback); controller = null; load(null)
        if (track != null) { track = null; tell() }
    }

    /** 재생 중인 앱을 먼저, 없으면 가장 최근 앱 */
    private fun pick(list: List<MediaController>) {
        val best = list.firstOrNull { it.playbackState?.state in PLAYING } ?: list.firstOrNull { it.metadata != null } ?: list.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = best?.also { it.registerCallback(callback, main) }
            load(controller?.metadata)
        }
        read()
    }

    private val PLAYING = setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING)

    private fun read() {
        val c = controller; val m = meta
        val new = if (c == null) null else {
            val title = m?.text(MediaMetadata.METADATA_KEY_TITLE) ?: m?.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            val artist = m?.text(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.text(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: m?.text(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            val name = runCatching { app.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(c.packageName, 0)).toString() } }.getOrDefault("음악")
            Track(title ?: name, artist ?: if (title == null) "재생할 준비가 됐어요" else name, cover, name, c.packageName,
                c.playbackState?.state in PLAYING, m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0,
                if (c.playbackState?.state in PLAYING) (SystemClock.elapsedRealtime() - position()) / 2000 else position() / 1000)
        }
        if (new != track) { track = new; tell() }
    }

    /** 음악 화면과 위젯을 다시 그리게 한다 */
    fun tell() { listeners.forEach { it() } }
    private fun MediaMetadata.text(k: String) = getString(k)?.trim()?.ifEmpty { null }

    private fun load(m: MediaMetadata?) {
        meta = m
        val new = m?.let(::art)
        // 같은 그림이면 먼저 것을 그대로 써서 위젯을 괜히 다시 그리지 않는다
        if (new == null || cover?.sameAs(new) != true) cover = new
    }

    private fun art(m: MediaMetadata): Bitmap? {
        val raw = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val uri = m.text(MediaMetadata.METADATA_KEY_ALBUM_ART_URI) ?: m.text(MediaMetadata.METADATA_KEY_ART_URI)
        return try {
            val b = raw ?: uri?.takeIf { it.startsWith("content:") && Build.VERSION.SDK_INT >= 28 }?.let {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, Uri.parse(it))) { d, _, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.setTargetSize(320, 320) }
            }
            b?.let { square(it) }
        } catch (e: Exception) { Log.w("Nago", "앨범 그림을 읽지 못함", e); null }
    }

    /** 가운데를 정사각형으로 잘라 작게 */
    private fun square(b: Bitmap): Bitmap {
        val soft = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
        val s = minOf(soft.width, soft.height)
        return Bitmap.createScaledBitmap(Bitmap.createBitmap(soft, (soft.width - s) / 2, (soft.height - s) / 2, s, s), 400, 400, true)
    }

    /** 지금 재생 위치(ms) */
    fun position(): Long {
        val s = controller?.playbackState ?: return 0
        val base = s.position
        return (if (s.state == PlaybackState.STATE_PLAYING) base + ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else base).coerceAtLeast(0)
    }

    fun seek(ms: Long) { controller?.transportControls?.seekTo(ms) }

    fun canSeek() = (controller?.playbackState?.actions ?: 0) and PlaybackState.ACTION_SEEK_TO != 0L

    fun send(cmd: Cmd) {
        if (allowed()) start()
        val t = controller?.transportControls
        if (t != null) when (cmd) {
            Cmd.TOGGLE -> if (controller?.playbackState?.state in PLAYING) t.pause() else t.play()
            Cmd.NEXT -> t.skipToNext()
            Cmd.PREV -> t.skipToPrevious()
        } else {
            val k = when (cmd) { Cmd.TOGGLE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE; Cmd.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT; Cmd.PREV -> KeyEvent.KEYCODE_MEDIA_PREVIOUS }
            val am = app.getSystemService(AudioManager::class.java)
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k))
        }
    }

    // ── 소리 크기. 권한이 필요 없다 ──
    private val audio get() = app.getSystemService(AudioManager::class.java)
    fun volume(): Float = runCatching { if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) 0f else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxOf(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) }.getOrDefault(0f)
    /** 한 칸 크게(UP), 작게(DOWN), 음소거 바꾸기(MUTE) */
    fun nudge(what: String) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, when (what) { "UP" -> AudioManager.ADJUST_RAISE; "DOWN" -> AudioManager.ADJUST_LOWER; else -> AudioManager.ADJUST_TOGGLE_MUTE }, 0)

    /** 폰 옆 단추로 소리를 바꿔도 위젯이 따라가게. 앱이 깨어 있는 동안만 온다 */
    fun watchVolume(f: () -> Unit) {
        val r = object : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { main.removeCallbacksAndMessages(VOLUME); main.postAtTime(f, VOLUME, SystemClock.uptimeMillis() + 200) } }
        val filter = android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        runCatching { if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED) else app.registerReceiver(r, filter) }
    }
    private val VOLUME = Any()

    /** 재생 중인 음악 앱 열기 */
    fun openIntent(): Intent? = track?.pkg?.let { app.packageManager.getLaunchIntentForPackage(it) }

    /** 곡 정보를 못 읽을 때도 소리가 나는지는 알 수 있다. 재생/일시정지 그림을 맞추는 데 쓴다 */
    private var hearing = false
    private var sound = false
    private fun hear() {
        if (hearing) return
        hearing = true; sound = audible()
        app.getSystemService(AudioManager::class.java).registerAudioPlaybackCallback(object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(l: MutableList<android.media.AudioPlaybackConfiguration>?) { main.postDelayed({ if (audible() != sound) { sound = !sound; if (controller == null) tell() } }, 250) }
        }, main)
    }

    /** 기본 음악 앱 */
    fun appIntent(): Intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun audible() = app.getSystemService(AudioManager::class.java).isMusicActive
}

/** 미디어 세션을 볼 권한을 얻기 위한 서비스. 알림 내용은 읽지도 저장하지도 않는다 */
class MusicService : NotificationListenerService() {
    override fun onListenerConnected() { Music.start() }
    override fun onListenerDisconnected() { Music.stop() }
}
