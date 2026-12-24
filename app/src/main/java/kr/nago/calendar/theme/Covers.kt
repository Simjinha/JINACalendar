package kr.nago.calendar.theme

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** 곡 정보를 읽기 전에 쓰는 임시 앨범 커버. 코드로 그린 파스텔 그림이라 어떤 크기에서도 또렷하다 */
object Covers {
    const val COUNT = 5
    private val q = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }
    private fun c(v: Long) = v.toInt()

    /** [r]을 꽉 채운다. 모서리는 부르는 쪽에서 자른다 */
    fun paint(cv: Canvas, r: RectF, n: Int) {
        val p = q.get()!!; val s = maxOf(r.width(), r.height())
        cv.save(); cv.clipRect(r); cv.translate(r.centerX() - s / 2, r.centerY() - s / 2); cv.scale(s, s)
        fun sky(a: Long, b: Long, m: Long? = null) { p.reset(); p.isAntiAlias = true; p.shader = LinearGradient(0f, 0f, .25f, 1f, if (m == null) intArrayOf(c(a), c(b)) else intArrayOf(c(a), c(m), c(b)), null, Shader.TileMode.CLAMP); cv.drawRect(-.01f, -.01f, 1.01f, 1.01f, p); p.shader = null }
        fun dot(x: Float, y: Float, rad: Float, col: Long) { p.style = Paint.Style.FILL; p.color = c(col); cv.drawCircle(x, y, rad, p) }
        fun hill(y: Float, h: Float, ph: Float, col: Long) {
            val path = Path().apply { moveTo(0f, 1.01f); lineTo(0f, y); var x = 0f; while (x <= 1.001f) { lineTo(x, y - h * sin(x * 5.2f + ph)); x += .02f }; lineTo(1.01f, 1.01f); close() }
            p.style = Paint.Style.FILL; p.color = c(col); cv.drawPath(path, p)
        }
        when (Math.floorMod(n, COUNT)) {
            0 -> { sky(0xFFF9D9C4, 0xFFD9C6EC, 0xFFF4C3CF); dot(.60f, .43f, .165f, 0xFFFFF1DE); hill(.62f, .045f, .4f, 0xFFD3B1D8); hill(.73f, .05f, 2.1f, 0xFFB79CCB); hill(.85f, .045f, 4.0f, 0xFF947FB4) }
            1 -> { // 밤바다의 달
                sky(0xFF6F78A8, 0xFFB9B7DC, 0xFF8F94C4); dot(.5f, .40f, .19f, 0xFFF7EFD9); dot(.565f, .365f, .155f, 0xFF858BBB)
                p.style = Paint.Style.STROKE; p.strokeWidth = .012f; p.strokeCap = Paint.Cap.ROUND
                for (i in 0..4) { p.color = c(0xCCF4EFE6 - i * 0x18000000L); val w = .30f - i * .035f; cv.drawLine(.5f - w, .68f + i * .055f, .5f + w, .68f + i * .055f, p) }
                for ((x, y) in listOf(.16f to .20f, .82f to .16f, .24f to .47f, .86f to .50f)) dot(x, y, .008f, 0xFFFFFFFF)
            }
            2 -> { sky(0xFFBFDCF3, 0xFFEAF1F6)
                fun cloud(x: Float, y: Float, k: Float, col: Long) { dot(x, y, .10f * k, col); dot(x + .11f * k, y - .05f * k, .125f * k, col); dot(x + .24f * k, y, .10f * k, col); p.color = c(col); cv.drawRoundRect(x - .10f * k, y, x + .34f * k, y + .10f * k, .05f * k, .05f * k, p) }
                dot(.71f, .30f, .11f, 0xFFFBE3B0); cloud(.24f, .50f, 1.25f, 0xFFFFFFFF); cloud(.60f, .75f, .9f, 0xE6FFFFFF); cloud(.08f, .84f, .7f, 0xB3FFFFFF) }
            3 -> { sky(0xFFCFE3CF, 0xFFE7EBCF) // 데이지
                for (i in 0 until 12) { val a = i * Math.PI / 6; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = .115f; p.color = c(0xFFFFFFFF); val x = cos(a).toFloat(); val y = sin(a).toFloat(); cv.drawLine(.5f + x * .16f, .5f + y * .16f, .5f + x * .29f, .5f + y * .29f, p) }
                dot(.5f, .5f, .125f, 0xFFF5D184); dot(.475f, .475f, .06f, 0x59FFFFFF) }
            else -> { sky(0xFFF6EEE3, 0xFFF1E4DD) // 겹친 무지개
                p.style = Paint.Style.STROKE; p.strokeWidth = .092f; p.strokeCap = Paint.Cap.BUTT
                listOf(0xFFEFB0BD, 0xFFF3C6A6, 0xFFF0DBA0, 0xFFB5DDBE, 0xFFAAC5F6).forEachIndexed { i, col -> p.color = c(col); val k = .45f - i * .092f; cv.drawArc(.5f - k, .80f - k, .5f + k, .80f + k, 180f, 180f, false, p) }
                p.style = Paint.Style.FILL; p.color = c(0xFFE7D6CE); cv.drawRect(-.01f, .80f, 1.01f, 1.01f, p) }
        }
        cv.restore()
    }
}
