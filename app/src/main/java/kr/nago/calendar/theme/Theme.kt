package kr.nago.calendar.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import kr.nago.calendar.data.Cat
import kr.nago.calendar.data.Prefs

enum class Style(val key: String, val label: String, val desc: String) {
    WHITE("white", "화이트", "무늬 없는 하얀 바탕"),
    PLANNER("planner", "플래너 글래스", "맑은 하늘빛 유리와 연보라빛 파랑"),
    NEU("neu", "소프트 뉴모피즘", "빛과 그림자로 빚은 화면"),
    KPI("kpi", "컬러 대시보드", "하얀 바탕에 분홍과 살구"),
    FROST("frost", "프로스트 클라우드", "은빛 서리유리와 하늘색"),
    SMOKE("smoke", "스모크 글래스", "연기 유리와 연한 초록"),
    VISION("vision", "비전 글래스", "하늘에서 숲으로 번지는 유리와 민트");

    companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } ?: PLANNER }
}

/** SOFT: 두 방향 그림자로 볼록/오목, GLASS: 비치는 판과 밝은 테 */
enum class Kind { SOFT, GLASS }

class CatInk(val tint: Int, val text: Int, val solid: Int, val onSolid: Int, val from: Int = solid, val to: Int = solid)

/** 바탕에 번지는 빛. 좌표와 크기는 화면에 대한 비율 */
class Glow(val x: Float, val y: Float, val rx: Float, val ry: Float, val color: Int)

data class Palette(
    val style: Style, val dark: Boolean, val kind: Kind,
    val base: IntArray, val glows: List<Glow>,
    val ink: Int, val soft: Int, val line: Int,
    /** 판, 판 안의 칸, 떠 있는 시트 */
    val panel: Int, val tile: Int, val sheet: Int,
    /** 유리 테두리(밝은 쪽) */
    val edge: Int,
    /** 그림자 색: SOFT는 밝은 쪽/어두운 쪽, GLASS는 lo만 */
    val hi: Int, val lo: Int,
    val pri: Int, val onPri: Int, val pri2: Int = pri,
    val sun: Int, val sat: Int,
    val money: CatInk, val me: CatInk, val work: CatInk,
    val radius: Float = 24f,
    /** 배경화면이 비치는 위젯용인지 */
    val clear: Boolean = false,
    /** 위젯 바탕의 진하기. 앱 화면은 1 */
    val glass: Float = 1f,
    /** 바탕을 테마 색으로 칠하는 위젯인지 */
    val tinted: Boolean = false,
) {
    fun cat(c: Cat) = when (c) { Cat.MONEY -> money; Cat.ME -> me; Cat.WORK -> work }
    val soft3d get() = kind == Kind.SOFT
    /** 색을 물들이지 않는 하얀 테마 */
    val plain get() = style == Style.WHITE
    /** 바탕까지 입체로 띄울지. 비치는 바탕에 뉴모피즘 그림자를 깔면 탁해진다 */
    val raised get() = soft3d && glass > .96f

    /** 테마를 입힌 뮤직 위젯의 몸체 빛깔. 강조색을 머금은 금속 */
    val wash: Int get() {
        val l = Theme.lum(pri) // 먹색처럼 바탕과 반대로 가는 색은 글자가 읽히게 더 푼다
        return Theme.alpha(if (dark) Theme.mix(pri, 0xFF14161C.toInt(), if (l > .75) .70f else .60f) else Theme.mix(pri, -1, if (l < .3) .66f else .12f), .62f)
    }

    /** 얇은 선과 바늘에 쓰는 조금 짙은 강조색 */
    val mark get() = Theme.mix(pri, if (dark) -1 else 0xFF14181F.toInt(), if (dark) .15f else .42f)
}

object Theme {
    private fun c(s: String) = Color.parseColor(s)
    fun alpha(color: Int, a: Float) = (color and 0xFFFFFF) or ((((color ushr 24) * a).toInt().coerceIn(0, 255)) shl 24)

    fun mix(a: Int, b: Int, t: Float): Int {
        fun m(s: Int) = (((a ushr s) and 255) * (1 - t) + ((b ushr s) and 255) * t).toInt() shl s
        return m(24) or m(16) or m(8) or m(0)
    }

    fun lum(color: Int): Double {
        fun f(v: Int) = (v / 255.0).let { if (it <= .03928) it / 12.92 else Math.pow((it + .055) / 1.055, 2.4) }
        return .2126 * f(Color.red(color)) + .7152 * f(Color.green(color)) + .0722 * f(Color.blue(color))
    }

    fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + .05) / (minOf(x, y) + .05) }

    /** 반투명한 앞 색을 뒤 색 위에 얹은 결과 */
    fun over(top: Int, back: Int): Int = mix(back or (0xFF shl 24), top or (0xFF shl 24), (top ushr 24) / 255f)

    // ── 종류별 색. 세 색이 색각 이상에서도 구분되는지 검사해 고른 값 ──
    // 도넛과 막대는 파스텔 가운데 서로 가장 멀리 떨어진 세 색. 옆에 늘 이름과 숫자가 있다
    private val MONEY_L = CatInk(c("#B3FBE6B4"), c("#5C4708"), c("#EBCB84"), c("#2A2205"), c("#D9AE52"), c("#EBCB84"))
    private val ME_L = CatInk(c("#B3FBD3DB"), c("#7A2F42"), c("#F0AFBE"), c("#33121B"), c("#E48AA2"), c("#F3B3C1"))
    private val WORK_L = CatInk(c("#B3DAD3FA"), c("#46398A"), c("#C0B4F2"), c("#1D1740"), c("#9C8BE8"), c("#C4B9F4"))
    private val MONEY_D = CatInk(c("#2EF3DCA0"), c("#FFF6E0"), c("#F0D89E"), c("#2A2205"), c("#D9AE52"), c("#F0D89E"))
    private val ME_D = CatInk(c("#2EF8BECB"), c("#FFF1F4"), c("#F6C2CE"), c("#33121B"), c("#E48AA2"), c("#F6C2CE"))
    private val WORK_D = CatInk(c("#33C6BAF8"), c("#F6F4FF"), c("#D0C7F8"), c("#1D1740"), c("#9C8BE8"), c("#D0C7F8"))
    private val SUN_L = c("#9A3641"); private val SUN_D = c("#FFC2BC"); private val SAT_L = c("#305790"); private val SAT_D = c("#C3DAFB")

    /** 고를 수 있는 강조색: 이름, 라이트, 다크. 밝기와 채도를 맞춘 파스텔이고 그 위의 글자는 같은 색의 짙은 색 */
    val ACCENTS = listOf(
        Triple("파랑", c("#AAC5F6"), c("#BCD2F9")), Triple("분홍", c("#EFB0BD"), c("#F5C1CC")), Triple("초록", c("#A0D3AC"), c("#B5DDBE")),
        Triple("보라", c("#C9BAF0"), c("#D5C9F4")), Triple("살구", c("#EBB896"), c("#F1C7AC")), Triple("먹색", c("#4A505C"), c("#E6E9EE")),
    )

    private fun build(style: Style, dark: Boolean, accent: Int): Palette {
        val a = ACCENTS.getOrNull(accent)
        fun pri(l: String, d: String) = if (a != null) (if (dark) a.third else a.second) else c(if (dark) d else l)
        fun on(p: Int) = if (contrast(p, Color.WHITE) >= 4.0) Color.WHITE else mix(p, c("#0E1220"), .82f)
        fun k(l: String, d: String) = c(if (dark) d else l)
        val sun = if (dark) SUN_D else SUN_L; val sat = if (dark) SAT_D else SAT_L
        val money = if (dark) MONEY_D else MONEY_L; val me = if (dark) ME_D else ME_L; val work = if (dark) WORK_D else WORK_L
        return when (style) {
            // 화면과 위젯에서는 늘 라이트만 쓴다(look, snow). 다크는 색 없는 투명 유리가 어두운 배경화면 위에 놓일 때의 글자색
            Style.WHITE -> pri("#C6CCD6", "#E3E7EC").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#FFFFFF", "#2A2C30"), k("#FFFFFF", "#26282B"), k("#FFFFFF", "#222427")), emptyList(),
                k("#1B1E24", "#FFFFFF"), k("#5A606B", "#D5D8DD"), k("#141B1E24", "#26FFFFFF"),
                k("#FFFFFFFF", "#FF303236"), k("#FFF4F5F7", "#24FFFFFF"), k("#FFFFFFFF", "#FF34363B"), k("#1A1B1E24", "#33FFFFFF"),
                0, k("#2E303844", "#66000000"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 24f) }
            Style.PLANNER -> pri("#B8C0F5", "#C7CEF9").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#C3D2DB", "#4A505D"), k("#B4C4CF", "#3A3F49"), k("#A6B9C6", "#2B2C31")),
                listOf(
                    Glow(.04f, .08f, .8f, .42f, k("#FFFFFF", "#8F9DB5")), Glow(1f, .30f, .8f, .40f, k("#D3DCF6", "#59657C")),
                    Glow(.12f, .74f, .9f, .46f, k("#DFECED", "#5C6673")), Glow(.92f, 1f, .85f, .40f, k("#E8DCE8", "#666B52")),
                ),
                k("#14172F", "#FFFFFF"), k("#46536A", "#DBE1EA"), k("#1A14172F", "#26FFFFFF"),
                k("#80FFFFFF", "#99454A55"), k("#8CFFFFFF", "#24FFFFFF"), k("#FAEAF1F5", "#FA434954"), k("#D9FFFFFF", "#4DFFFFFF"),
                0, k("#383A5570", "#59000000"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 26f) }
            Style.NEU -> pri("#AAC5F6", "#BCD2F9").let { p -> Palette(
                style, dark, Kind.SOFT,
                intArrayOf(k("#EBEEF4", "#2E323B"), k("#E7EAF1", "#2B2F38"), k("#E3E7EF", "#282C34")), emptyList(),
                k("#2A3946", "#E9EDF3"), k("#5A697C", "#A9B3C2"), k("#1F5A697C", "#1FFFFFFF"),
                k("#E9ECF2", "#2D313A"), k("#E4E8EF", "#272B33"), k("#FFEBEEF4", "#FF2E323B"), k("#FFFFFFFF", "#14FFFFFF"),
                k("#FFFFFFFF", "#FF3B414D"), k("#A89FACC3", "#D0121419"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 22f) }
            Style.KPI -> pri("#EFB0BD", "#F5C1CC").let { p -> Palette(
                style, dark, Kind.SOFT,
                intArrayOf(k("#F2F4F7", "#282D40"), k("#EEF1F5", "#23283A"), k("#E9EDF2", "#1F2433")), emptyList(),
                k("#26375A", "#F1F4FA"), k("#56657F", "#AEB8CE"), k("#1F56657F", "#1FFFFFFF"),
                k("#F1F3F7", "#272C3F"), k("#E9EDF3", "#1F2434"), k("#FFF3F5F8", "#FF282D40"), k("#FFFFFFFF", "#14FFFFFF"),
                k("#FFFFFFFF", "#FF343B52"), k("#99A4B0C6", "#D00D111D"), p, on(p), if (a != null) p else k("#F3C6A6", "#F6D2B8"), sun = sun, sat = sat, money = money, me = me, work = work, radius = 18f) }
            Style.FROST -> pri("#9CCAE6", "#B1D8EE").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#AEB9C1", "#4A555F"), k("#97A4AE", "#38424B"), k("#83919C", "#2A323A")),
                listOf(
                    Glow(.20f, .16f, .75f, .30f, k("#EEF3F6", "#7A8894")), Glow(1f, .05f, .6f, .35f, k("#C6D0D8", "#55626D")),
                    Glow(.95f, .62f, .7f, .34f, k("#D9E2E8", "#5B6873")), Glow(.05f, .95f, .8f, .30f, k("#C0CBD3", "#48545E")),
                ),
                k("#25313C", "#F4F7F9"), k("#45535F", "#CCD5DC"), k("#1F25313C", "#24FFFFFF"),
                k("#A8EDF2F5", "#A0465260"), k("#80FFFFFF", "#21FFFFFF"), k("#FAE6ECF0", "#FA3F4A55"), k("#F2FFFFFF", "#52FFFFFF"),
                0, k("#4D2E3C48", "#66000000"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 16f) }
            Style.SMOKE -> pri("#A0D3AC", "#B5DDBE").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#C9D2DA", "#76818F"), k("#D9DCDC", "#5C636D"), k("#DCCDB8", "#6E6154")),
                listOf(
                    Glow(1f, .28f, .55f, .55f, k("#FFFFFF", "#C9CFD4")), Glow(.0f, .20f, .45f, .40f, k("#B7C3CF", "#8D99A8")),
                    Glow(.45f, 1f, .9f, .22f, k("#E8D3B4", "#A98F70")), Glow(.88f, .70f, .4f, .18f, k("#C6D3B8", "#66754F")),
                ),
                k("#1F2428", "#FFFFFF"), k("#4A5257", "#E3E5E8"), k("#1F1F2428", "#26FFFFFF"),
                k("#94FFFFFF", "#B84A4B50"), k("#85FFFFFF", "#2BFFFFFF"), k("#FAF2F2F0", "#FA4B4C51"), k("#D9FFFFFF", "#47FFFFFF"),
                0, k("#33303840", "#73000000"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 28f) }
            Style.VISION -> pri("#9DD2D2", "#B4DEDD").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#C4D0E2", "#77839A"), k("#C2D3DC", "#5F6F80"), k("#CFD6B0", "#4E5236")),
                listOf(
                    Glow(.15f, .05f, .8f, .30f, k("#F3F6FC", "#A5AFC4")), Glow(1f, .35f, .6f, .35f, k("#B9CBE4", "#4A586E")),
                    Glow(.55f, .82f, .7f, .22f, k("#D6DFA8", "#8A8F52")), Glow(.0f, .62f, .5f, .30f, k("#D5E4EA", "#6E8496")),
                ),
                k("#1B2530", "#FFFFFF"), k("#43505D", "#E4E9F0"), k("#1F1B2530", "#4DFFFFFF"),
                k("#80FFFFFF", "#99444E5F"), k("#80FFFFFF", "#29FFFFFF"), k("#FAECF1F4", "#FA505B6B"), k("#E6FFFFFF", "#66FFFFFF"),
                0, k("#33304050", "#66000000"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 30f) }
        }
    }

    private val cache = HashMap<String, Palette>()

    fun get(style: Style, dark: Boolean, accent: Int = -1): Palette = synchronized(cache) { cache.getOrPut("$style$dark$accent") { build(style, dark, accent) } }

    fun isNight(ctx: Context) = ctx.applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private fun dark(mode: String, ctx: Context) = when (mode) { "dark" -> true; "light" -> false; else -> isNight(ctx) }

    /** 화면에 쓰는 테마. 화이트는 다크에서도 하얗다 */
    fun look(style: Style, dark: Boolean, accent: Int = -1) = get(style, dark && style != Style.WHITE, accent)

    fun app(ctx: Context) = look(Style.of(Prefs.style), dark(Prefs.mode, ctx), Prefs.accent)

    /** 놓인 위젯의 테마 */
    fun widget(ctx: Context, id: Int) = widget(ctx, Prefs.widgetStyle(id), Prefs.widgetMode(id), Prefs.widgetAlpha(id), Prefs.widgetAccent(id))

    /** [style]이 비어 있으면 색 없는 유리, "app"이면 앱과 같은 테마. [mode]가 비어 있으면 배경화면에(앱과 같게면 앱의 밝기에) 맞춘다 */
    fun widget(ctx: Context, style: String, mode: String, glass: Int, accent: Int): Palette {
        val same = style.isEmpty() || style == "app"; val s = Style.of(if (same) Prefs.style else style); val a = glass / 100f
        val ac = if (accent < 0 && same) Prefs.accent else accent; val app = dark(Prefs.mode, ctx)
        if (style.isEmpty()) return clear(get(s, if (mode.isEmpty()) Wall.dark(ctx) ?: app else mode == "dark", ac), a)
        if (s == Style.WHITE) return snow(a, ac, Wall.mean(ctx))
        val wall = Wall.dark(ctx)
        if (mode.isNotEmpty() || style != "app") return tint(get(s, if (mode.isEmpty()) wall ?: app else mode == "dark", ac), a)
        val p = tint(get(s, app, ac), a); if (wall == null) return p
        // 앱의 밝기를 따르되, 많이 비쳐서 글자가 배경화면에 묻히면 반대로
        return if (contrast(p.soft, over(p.panel, if (wall) 0xFF24262A.toInt() else 0xFFE2E5E9.toInt())) >= 4) p else tint(get(s, !app, ac), a)
    }

    /** 테마 색을 입힌 위젯. [a]는 바탕의 진하기. 옅게 고르면 글자와 띠를 투명 유리처럼 또렷하게 바꾼다 */
    fun tint(p: Palette, a: Float): Palette {
        val see = p.copy(glass = a, tinted = true, panel = alpha(over(p.panel, p.base[p.base.size / 2]), a), soft = mix(p.soft, p.ink, .35f),
            base = p.base.map { over(alpha(p.panel, if (p.soft3d) 1f else .7f), it) }.toIntArray(), glows = p.glows.map { Glow(it.x, it.y, it.rx, it.ry, over(alpha(p.panel, .55f), it.color)) })
        val q = clear(p, a)
        // 어두운 바탕에서는 옅은 띠의 색이 묻혀 유리 위젯처럼 진한 띠를 쓴다
        if (a >= .7f) return if (p.dark) see.copy(clear = true, money = q.money, me = q.me, work = q.work) else see
        return q.copy(tinted = true, base = see.base, glows = see.glows, panel = see.panel)
    }

    /** 하얀 위젯. 배경화면이 어두워도 하얗고, 많이 비치게 골라 검은 글자가 묻힐 때만 흰 글자로 바꾼다. [back]은 배경화면의 평균색 */
    fun snow(a: Float, accent: Int, back: Int?): Palette {
        val p = tint(get(Style.WHITE, false, accent), a).let { if (a < .96f) it.copy(soft = mix(it.soft, it.ink, .6f)) else it }
        if (back == null || contrast(p.soft, over(p.panel, back)) >= 4.5) return p
        return clear(get(Style.WHITE, true, accent), a).copy(tinted = true, base = p.base, glass = a * .5f, panel = alpha(p.panel, .5f))
    }

    private fun gray(c: Int): Int { val y = (.299 * Color.red(c) + .587 * Color.green(c) + .114 * Color.blue(c)).toInt(); return Color.argb(c ushr 24, y, y, y) }
    private fun white(a: Float) = alpha(Color.WHITE, a)

    /** 색을 뺀 비치는 유리. [a]가 유리의 진하기라 0이면 배경화면이 그대로 보인다. 뉴모피즘 계열은 다 채웠을 때만 입체 그림자를 쓴다 */
    fun clear(p: Palette, a: Float): Palette {
        fun cat(k: CatInk) = CatInk(alpha(k.solid, .92f), k.onSolid, k.solid, k.onSolid, k.from, k.to)
        val q = p.copy(clear = true, glass = a, glows = emptyList(), ink = if (p.dark) Color.WHITE else c("#17191D"), soft = c(if (p.dark) "#E2E4E8" else "#43474E"), line = if (p.dark) white(.16f) else c("#1F17191D"), money = cat(p.money), me = cat(p.me), work = cat(p.work))
        if (p.soft3d && a > .96f) return q.copy(base = p.base.map(::gray).toIntArray(), panel = gray(p.panel), tile = gray(p.tile), hi = gray(p.hi), lo = gray(p.lo))
        val fill = if (p.dark) mix(c("#6E7278"), c("#26282B"), a) else mix(c("#FFFFFF"), c("#F1F2F4"), a); val rim = minOf(1f, .25f + a * 1.5f)
        return q.copy(kind = Kind.GLASS, base = intArrayOf(fill, fill), panel = alpha(fill, a), tile = white(if (p.dark) .13f else .38f), edge = white((if (p.dark) .34f else .8f) * rim), hi = 0, lo = Color.argb(if (p.dark) 90 else 46, 0, 0, 0))
    }
}
