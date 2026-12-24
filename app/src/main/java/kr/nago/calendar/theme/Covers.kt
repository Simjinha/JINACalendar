package kr.nago.calendar.theme

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.cos
import kotlin.math.sin

/** 곡 정보를 읽기 전에 쓰는 임시 앨범 커버. 코드로 그린 그림이라 어떤 크기에서도 또렷하다 */
object Covers {
    const val COUNT = 5

    /** 커버에서 뽑은 색. [main] 대표색, [deep] 흰 글자를 올릴 수 있는 짙은 색 */
    class Tone(val main: Int, val deep: Int)

    private val q = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }
    private fun c(v: Long) = v.toInt()
    private val TONES = longArrayOf(0xFFF3B3BC, 0xFF8798DC, 0xFFC9C4F0, 0xFFA8C795, 0xFFEFA98C).map { make(it.toInt()) }

    private fun make(color: Int): Tone { val h = FloatArray(3); Color.colorToHSV(color, h); val s = h[1]; return Tone(color, Color.HSVToColor(floatArrayOf(h[0], (s * 1.3f).coerceAtMost(.55f), .22f))) }
    fun tone(n: Int) = TONES[Math.floorMod(n, COUNT)]
    /** 앨범 그림의 대표색. 채도가 높은 곳을 더 크게 친다 */
    fun tone(b: Bitmap): Tone = runCatching {
        val s = Bitmap.createScaledBitmap(b, 8, 8, true); val h = FloatArray(3); var r = 0f; var g = 0f; var l = 0f; var w = 0f
        for (y in 0..7) for (x in 0..7) { val k = s.getPixel(x, y); Color.colorToHSV(k, h); val m = .08f + h[1] * h[2]; r += Color.red(k) * m; g += Color.green(k) * m; l += Color.blue(k) * m; w += m }
        Color.colorToHSV(Color.rgb((r / w).toInt(), (g / w).toInt(), (l / w).toInt()), h); h[1] = h[1].coerceAtMost(.45f); h[2] = h[2].coerceIn(.72f, .92f); make(Color.HSVToColor(h))
    }.getOrDefault(TONES[2])

    /** 필름 입자. 매끈한 그라데이션이 인쇄물처럼 보이게 한다 */
    private val grain by lazy {
        val r = java.util.Random(7); val n = 128
        Bitmap.createBitmap(IntArray(n * n) { val v = r.nextInt(30); if (r.nextBoolean()) v shl 24 or 0xFFFFFF else (v * 2 / 3) shl 24 }, n, n, Bitmap.Config.ARGB_8888)
    }

    /** [r]을 꽉 채운다. 모서리는 부르는 쪽에서 자른다 */
    fun paint(cv: Canvas, r: RectF, n: Int) {
        val p = q.get()!!; val s = maxOf(r.width(), r.height())
        fun fresh(col: Long = 0xFF000000) = p.apply { reset(); isAntiAlias = true; color = c(col) }
        cv.save(); cv.clipRect(r); cv.translate(r.centerX() - s / 2, r.centerY() - s / 2); cv.scale(s, s)
        fun all() = cv.drawRect(-.01f, -.01f, 1.01f, 1.01f, p)
        fun sky(vararg col: Long) { fresh(); p.shader = LinearGradient(0f, 0f, .2f, 1f, IntArray(col.size) { c(col[it]) }, null, Shader.TileMode.CLAMP); all() }
        fun glow(x: Float, y: Float, rad: Float, col: LongArray, at: FloatArray) { fresh(); p.shader = RadialGradient(x, y, rad, IntArray(col.size) { c(col[it]) }, at, Shader.TileMode.CLAMP); cv.drawCircle(x, y, rad, p) }
        fun dot(x: Float, y: Float, rad: Float, col: Long) { fresh(col); cv.drawCircle(x, y, rad, p) }
        /** 네 갈래로 반짝이는 별 */
        fun star(x: Float, y: Float, k: Float, col: Long) { fresh(col); cv.drawPath(Path().apply { moveTo(x, y - k); quadTo(x + k * .10f, y - k * .10f, x + k, y); quadTo(x + k * .10f, y + k * .10f, x, y + k); quadTo(x - k * .10f, y + k * .10f, x - k, y); quadTo(x - k * .10f, y - k * .10f, x, y - k); close() }, p) }
        when (Math.floorMod(n, COUNT)) {
            0 -> { // 오라
                sky(0xFFFBE6D6, 0xFFE9CFE6, 0xFFCDBDF0); glow(.5f, .5f, .56f, longArrayOf(0xFFFFF7E0, 0xFFFFE0B0, 0xFFFBB6A8, 0xFFF29DBA, 0x00E3B0E0), floatArrayOf(0f, .24f, .50f, .70f, 1f)) }
            1 -> { // 해 진 뒤의 달
                sky(0xFF2E3870, 0xFF6C7ECB, 0xFFEFC2D2); glow(.5f, .5f, .42f, longArrayOf(0xCCFFF3DA, 0x59FFE7D0, 0x00FFE7D0), floatArrayOf(.36f, .55f, 1f)); dot(.5f, .5f, .155f, 0xFFFFF6E4)
                star(.18f, .26f, .045f, 0xE6FFFFFF); star(.83f, .36f, .032f, 0xCCFFFFFF); star(.74f, .16f, .022f, 0xB3FFFFFF) }
            2 -> { // 홀로그램
                fresh(); p.shader = SweepGradient(.5f, .5f, intArrayOf(c(0xFFBFE6F3), c(0xFFD6C6F7), c(0xFFF9C4DA), c(0xFFFCE4B8), c(0xFFC6ECCF), c(0xFFBFE6F3)), null); all()
                glow(.5f, .5f, .5f, longArrayOf(0xB3FFFFFF, 0x33FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .5f, 1f)); star(.5f, .5f, .30f, 0xFFFFFFFF); star(.79f, .33f, .09f, 0xE6FFFFFF); star(.22f, .67f, .07f, 0xE6FFFFFF) }
            3 -> { // 바둑판 위의 웃는 데이지
                sky(0xFFDDE9CE, 0xFFDDE9CE); fresh(0xFFC2D8B2); for (y in 0..5) for (x in 0..5) if ((x + y) % 2 == 0) cv.drawRect(x / 6f, y / 6f, (x + 1) / 6f, (y + 1) / 6f, p)
                for (i in 0 until 9) { val a = i * 2 * Math.PI / 9 - Math.PI / 2; val x = cos(a).toFloat(); val y = sin(a).toFloat(); fresh(0xFFFFFDF6).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = .165f }; cv.drawLine(.5f + x * .14f, .5f + y * .14f, .5f + x * .255f, .5f + y * .255f, p) }
                dot(.5f, .5f, .135f, 0xFFF8D06F); dot(.455f, .472f, .017f, 0xFF4A3A1C); dot(.545f, .472f, .017f, 0xFF4A3A1C)
                fresh(0xFF4A3A1C).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = .018f }; cv.drawArc(.44f, .44f, .56f, .565f, 25f, 130f, false, p) }
            else -> { // 레트로 물결
                sky(0xFFFBF0E1, 0xFFF8E6D4); dot(.73f, .27f, .13f, 0xFFF6C98A)
                longArrayOf(0xFFE88F7A, 0xFFF3B788, 0xFFF4DB9A, 0xFFB4D6BD, 0xFF9DBCEB).forEachIndexed { i, col ->
                    fresh(col).apply { style = Paint.Style.STROKE; strokeWidth = .112f }; val d = i * .108f; cv.drawPath(Path().apply { moveTo(-.1f, .40f + d); cubicTo(.34f, .24f + d, .42f, .86f + d, 1.1f, .50f + d) }, p) } }
        }
        cv.restore()
        fresh(); p.shader = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); cv.drawRect(r, p); p.shader = null
    }
}
