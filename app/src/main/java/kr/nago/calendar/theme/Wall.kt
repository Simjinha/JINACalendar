package kr.nago.calendar.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper

/** 배경화면의 밝기. 비치는 위젯의 글자색을 여기에 맞춘다. 권한이 필요 없다 */
object Wall {
    /** 배경화면을 읽을 수 없는 테스트에서 대신 쓰는 색 */
    var sample: List<Int>? = null

    /** 고른 색들. 못 읽으면 빈 목록 */
    fun colors(ctx: Context): List<Int> = sample ?: read(ctx)?.let { c -> listOfNotNull(c.primaryColor, c.secondaryColor, c.tertiaryColor).map { it.toArgb() } } ?: emptyList()

    private fun read(ctx: Context): WallpaperColors? =
        if (Build.VERSION.SDK_INT < 27) null else runCatching { WallpaperManager.getInstance(ctx.applicationContext).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()

    /** 어두운 배경화면이면 true, 알 수 없으면 null */
    fun dark(ctx: Context): Boolean? {
        sample?.let { return dark(it) }
        val c = read(ctx) ?: return null
        if (Build.VERSION.SDK_INT >= 31 && c.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0) return false
        return dark(colors(ctx))
    }

    /** 넓게 쓰인 색일수록 크게 친다. 어중간하면 어두운 쪽: 흰 글자와 어두운 유리가 더 잘 읽힌다 */
    fun dark(l: List<Int>): Boolean {
        val w = listOf(.6, .28, .12); var sum = 0.0; var n = 0.0
        l.take(3).forEachIndexed { i, c -> sum += Theme.lum(c) * w[i]; n += w[i] }
        return n == 0.0 || sum / n < .45
    }

    /** 넓게 쓰인 색에 무게를 둔 평균색 */
    fun mean(ctx: Context): Int? = colors(ctx).takeIf { it.isNotEmpty() }?.let(::mean)
    fun mean(l: List<Int>): Int = l.take(3).reduceIndexed { i, m, c -> Theme.mix(m, c, if (i == 1) .32f else .12f) }

    fun watch(ctx: Context, f: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 27) runCatching { WallpaperManager.getInstance(ctx).addOnColorsChangedListener({ _, _ -> f() }, Handler(Looper.getMainLooper())) }
    }
}
