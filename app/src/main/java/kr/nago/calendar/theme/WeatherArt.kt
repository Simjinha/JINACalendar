package kr.nago.calendar.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kr.nago.calendar.weather.Sky
import kr.nago.calendar.weather.Weather
import kotlin.math.cos
import kotlin.math.sin

/** 부드러운 입체 날씨 그림. 소프트웨어 캔버스(비트맵)에 그린다 */
object WeatherArt {
    private val cache = HashMap<String, Bitmap>()

    fun bitmap(pen: Pen, code: Int, day: Boolean, px: Int): Bitmap = synchronized(cache) {
        if (cache.size > 60) cache.clear()
        cache.getOrPut("$code$day$px${pen.p.style}${pen.p.dark}") { pen.bitmap(px, px) { draw(it, pen.p, code, day, px.toFloat()) } }
    }

    private fun draw(c: Canvas, p: Palette, code: Int, day: Boolean, s: Float) {
        val sky = Weather.sky(code)
        fun star(cx: Float, cy: Float, r: Float) = if (day) sun(c, p, cx * s, cy * s, r * s) else moon(c, cx * s, cy * s, r * s)
        when (sky) {
            Sky.CLEAR -> star(.5f, .5f, .23f)
            Sky.PARTLY -> { star(.64f, .36f, .17f); cloud(c, p, .44f * s, .60f * s, .74f * s, 0f) }
            Sky.CLOUDY -> { cloud(c, p, .64f * s, .42f * s, .52f * s, .18f); cloud(c, p, .46f * s, .57f * s, .82f * s, 0f) }
            Sky.FOG -> { cloud(c, p, .5f * s, .42f * s, .74f * s, .1f); lines(c, p, s) }
            Sky.DRIZZLE -> { cloud(c, p, .5f * s, .42f * s, .78f * s, .08f); drops(c, s, 2, .7f) }
            Sky.RAIN -> { cloud(c, p, .5f * s, .40f * s, .80f * s, .28f); drops(c, s, 3, 1f) }
            Sky.SNOW -> { cloud(c, p, .5f * s, .40f * s, .80f * s, .04f); flakes(c, p, s) }
            Sky.THUNDER -> { cloud(c, p, .5f * s, .40f * s, .80f * s, .42f); bolt(c, s) }
        }
    }

    private fun sun(c: Canvas, p: Palette, x: Float, y: Float, r: Float) {
        val q = Paint(Paint.ANTI_ALIAS_FLAG)
        q.strokeWidth = r * .17f; q.strokeCap = Paint.Cap.ROUND; q.color = Color.parseColor("#F7B84B")
        for (i in 0 until 8) { val a = i * Math.PI / 4 + .2; val u = cos(a).toFloat(); val v = sin(a).toFloat(); c.drawLine(x + u * r * 1.36f, y + v * r * 1.36f, x + u * r * 1.68f, y + v * r * 1.68f, q) }
        q.shader = RadialGradient(x - r * .35f, y - r * .4f, r * 1.6f, intArrayOf(Color.parseColor("#FFEDB0"), Color.parseColor("#FFC95C"), Color.parseColor("#F39A32")), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        q.setShadowLayer(r * .4f, 0f, r * .16f, if (p.dark) 0x66F39A32 else 0x73F2A541); c.drawCircle(x, y, r, q)
    }

    private fun moon(c: Canvas, x: Float, y: Float, r: Float) {
        val a = Path().apply { addCircle(x, y, r * 1.12f, Path.Direction.CW) }
        val b = Path().apply { addCircle(x + r * .52f, y - r * .40f, r * .92f, Path.Direction.CW) }
        a.op(b, Path.Op.DIFFERENCE)
        val q = Paint(Paint.ANTI_ALIAS_FLAG)
        q.shader = LinearGradient(x - r, y - r, x + r, y + r, Color.parseColor("#FFF3CF"), Color.parseColor("#E9BE6A"), Shader.TileMode.CLAMP)
        q.setShadowLayer(r * .3f, 0f, r * .12f, 0x59C9A050); c.drawPath(a, q)
    }

    /** [w] 구름 폭, [heavy] 0이면 흰 구름, 1에 가까울수록 먹구름 */
    private fun cloud(c: Canvas, p: Palette, x: Float, y: Float, w: Float, heavy: Float) {
        val h = w * .58f; val l = x - w / 2; val t = y - h / 2
        val path = Path().apply { addRoundRect(RectF(l, t + h * .48f, l + w, t + h), h * .26f, h * .26f, Path.Direction.CW) }
        fun puff(cx: Float, cy: Float, r: Float) { path.op(Path().apply { addCircle(l + w * cx, t + h * cy, w * r, Path.Direction.CW) }, Path.Op.UNION) }
        puff(.30f, .52f, .185f); puff(.54f, .37f, .225f); puff(.78f, .62f, .165f); puff(.16f, .72f, .145f)
        val top = Theme.mix(Color.WHITE, Color.parseColor("#8D9BB0"), heavy)
        val low = Theme.mix(if (p.dark) Color.parseColor("#B9C5D6") else Color.parseColor("#CCD8E6"), Color.parseColor("#5F6E86"), heavy)
        val q = Paint(Paint.ANTI_ALIAS_FLAG)
        q.shader = LinearGradient(x, t, x + w * .1f, t + h, top, low, Shader.TileMode.CLAMP)
        q.setShadowLayer(w * .09f, 0f, w * .05f, if (p.dark) 0x59000000 else 0x4D56687F); c.drawPath(path, q); q.clearShadowLayer()
        // 윗면에 닿는 빛
        c.save(); c.clipPath(path)
        q.shader = RadialGradient(l + w * .46f, t + h * .16f, w * .34f, Theme.alpha(Color.WHITE, .85f - heavy * .6f), Theme.alpha(Color.WHITE, 0f), Shader.TileMode.CLAMP)
        c.drawCircle(l + w * .46f, t + h * .16f, w * .34f, q); c.restore()
    }

    private fun drops(c: Canvas, s: Float, n: Int, len: Float) {
        val q = Paint(Paint.ANTI_ALIAS_FLAG); q.strokeCap = Paint.Cap.ROUND; q.strokeWidth = s * .045f
        val xs = if (n == 2) listOf(.40f, .60f) else listOf(.30f, .50f, .70f)
        xs.forEachIndexed { i, x -> val y = .72f + (i % 2) * .05f; q.color = Color.parseColor("#4E95EC"); c.drawLine(x * s, y * s, (x - .035f) * s, (y + .12f * len) * s, q) }
    }

    private fun flakes(c: Canvas, p: Palette, s: Float) {
        val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = if (p.dark) Color.WHITE else Color.parseColor("#7FB2EA")
        listOf(.30f to .74f, .50f to .82f, .70f to .74f, .40f to .90f, .62f to .91f).forEach { (x, y) -> c.drawCircle(x * s, y * s, s * .033f, q) }
    }

    private fun bolt(c: Canvas, s: Float) {
        val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = Color.parseColor("#FFC23C"); q.setShadowLayer(s * .03f, 0f, s * .01f, 0x66C88A10)
        val b = Path().apply { moveTo(.54f * s, .56f * s); lineTo(.38f * s, .78f * s); lineTo(.49f * s, .78f * s); lineTo(.44f * s, .95f * s); lineTo(.63f * s, .70f * s); lineTo(.52f * s, .70f * s); lineTo(.60f * s, .56f * s); close() }
        c.drawPath(b, q)
    }

    private fun lines(c: Canvas, p: Palette, s: Float) {
        val q = Paint(Paint.ANTI_ALIAS_FLAG); q.strokeCap = Paint.Cap.ROUND; q.strokeWidth = s * .045f; q.color = if (p.dark) Color.parseColor("#C5D0DF") else Color.parseColor("#9FB0C4")
        c.drawLine(.22f * s, .74f * s, .78f * s, .74f * s, q); c.drawLine(.32f * s, .84f * s, .70f * s, .84f * s, q)
    }
}
