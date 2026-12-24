package kr.nago.calendar.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import kr.nago.calendar.data.Cat
import kr.nago.calendar.data.Prefs

enum class Style(val key: String, val label: String, val desc: String) {
    PLANNER("planner", "플래너 글래스", "맑은 하늘빛 유리와 남색"),
    NEU("neu", "소프트 뉴모피즘", "빛과 그림자로 빚은 화면"),
    KPI("kpi", "컬러 대시보드", "하얀 바탕에 선명한 색"),
    FROST("frost", "프로스트 클라우드", "은빛 서리유리와 구름"),
    SMOKE("smoke", "스모크 글래스", "연기 유리와 초록 버튼"),
    VISION("vision", "비전 글래스", "하늘에서 숲으로 번지는 유리");

    companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } ?: PLANNER }
}

/** SOFT: 두 방향 그림자로 볼록/오목, GLASS: 비치는 판과 밝은 테 */
enum class Kind { SOFT, GLASS }

class CatInk(val tint: Int, val text: Int, val solid: Int, val onSolid: Int, val from: Int = solid, val to: Int = solid)

/** 바탕에 번지는 빛. 좌표와 크기는 화면에 대한 비율 */
class Glow(val x: Float, val y: Float, val rx: Float, val ry: Float, val color: Int)

class Palette(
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
) {
    fun cat(c: Cat) = when (c) { Cat.MONEY -> money; Cat.ME -> me; Cat.WORK -> work }
    val soft3d get() = kind == Kind.SOFT

    /** 위젯 바탕의 기본 투명도를 정할 때 쓴다 */
    val mid get() = base[base.size / 2]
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
    private val MONEY_L = CatInk(c("#B3FFE39A"), c("#574100"), c("#F0C04A"), c("#14172F"), c("#C98A00"), c("#E9B53A"))
    private val ME_L = CatInk(c("#B3FFC4CD"), c("#7A2338"), c("#EE92A4"), c("#14172F"), c("#DB4F72"), c("#F08BA1"))
    private val WORK_L = CatInk(c("#B3CDC3FF"), c("#3D2D8A"), c("#A594F5"), c("#14172F"), c("#7257E0"), c("#A08CF4"))
    private val MONEY_D = CatInk(c("#47FFD97A"), c("#FFF0C2"), c("#FFD97A"), c("#14172F"), c("#C8921A"), c("#F2C65A"))
    private val ME_D = CatInk(c("#4DFF9DB0"), c("#FFE1E6"), c("#FFAFBF"), c("#14172F"), c("#E8718A"), c("#FFA6B8"))
    private val WORK_D = CatInk(c("#4DB3A4FF"), c("#E9E4FF"), c("#C1B4FF"), c("#14172F"), c("#8E78F0"), c("#BBACFF"))
    private val SUN_L = c("#B02A2C"); private val SUN_D = c("#FFB9B0"); private val SAT_L = c("#1F569C"); private val SAT_D = c("#B9D6FF")

    /** 고를 수 있는 강조색: 이름, 라이트, 다크 */
    val ACCENTS = listOf(
        Triple("파랑", c("#2F66D0"), c("#8FB6FF")), Triple("분홍", c("#CC3569"), c("#FF9DBB")), Triple("초록", c("#2B7F45"), c("#86DB8F")),
        Triple("보라", c("#6A4FD6"), c("#BDAEFF")), Triple("주황", c("#B95713"), c("#FFB878")), Triple("먹색", c("#22262E"), c("#F2F4F7")),
    )

    private fun build(style: Style, dark: Boolean, accent: Int): Palette {
        val a = ACCENTS.getOrNull(accent)
        fun pri(l: String, d: String) = if (a != null) (if (dark) a.third else a.second) else c(if (dark) d else l)
        fun on(p: Int) = if (contrast(p, Color.WHITE) >= 4.0) Color.WHITE else c("#14181F")
        fun k(l: String, d: String) = c(if (dark) d else l)
        val sun = if (dark) SUN_D else SUN_L; val sat = if (dark) SAT_D else SAT_L
        val money = if (dark) MONEY_D else MONEY_L; val me = if (dark) ME_D else ME_L; val work = if (dark) WORK_D else WORK_L
        return when (style) {
            Style.PLANNER -> pri("#171A3A", "#FFFFFF").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#C3D2DB", "#4A505D"), k("#B4C4CF", "#3A3F49"), k("#A6B9C6", "#2B2C31")),
                listOf(
                    Glow(.04f, .08f, .8f, .42f, k("#FFFFFF", "#8F9DB5")), Glow(1f, .30f, .8f, .40f, k("#D3DCF6", "#59657C")),
                    Glow(.12f, .74f, .9f, .46f, k("#DFECED", "#5C6673")), Glow(.92f, 1f, .85f, .40f, k("#E8DCE8", "#666B52")),
                ),
                k("#14172F", "#FFFFFF"), k("#46536A", "#DBE1EA"), k("#1A14172F", "#26FFFFFF"),
                k("#80FFFFFF", "#99454A55"), k("#8CFFFFFF", "#24FFFFFF"), k("#FAEAF1F5", "#FA434954"), k("#D9FFFFFF", "#4DFFFFFF"),
                0, k("#383A5570", "#59000000"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 26f) }
            Style.NEU -> pri("#3A6FD8", "#8FB3FF").let { p -> Palette(
                style, dark, Kind.SOFT,
                intArrayOf(k("#EBEEF4", "#2E323B"), k("#E7EAF1", "#2B2F38"), k("#E3E7EF", "#282C34")), emptyList(),
                k("#2A3946", "#E9EDF3"), k("#5A697C", "#A9B3C2"), k("#1F5A697C", "#1FFFFFFF"),
                k("#E9ECF2", "#2D313A"), k("#E4E8EF", "#272B33"), k("#FFEBEEF4", "#FF2E323B"), k("#FFFFFFFF", "#14FFFFFF"),
                k("#FFFFFFFF", "#FF3B414D"), k("#A89FACC3", "#D0121419"), p, on(p), sun = k("#B4474A", "#F0A9A3"), sat = k("#3A66AE", "#A9C8F2"),
                money = if (dark) CatInk(c("#40D9B463"), c("#F3DFAF"), c("#D9B463"), c("#14181F"), c("#C8921A"), c("#E8C271")) else CatInk(c("#FFF3E6BF"), c("#5C4708"), c("#E5C163"), c("#2A2205"), c("#C98A00"), c("#E8BF5A")),
                me = if (dark) CatInk(c("#40E892A4"), c("#FFD9E0"), c("#E892A4"), c("#14181F"), c("#E8718A"), c("#FFA6B8")) else CatInk(c("#FFF6DBE1"), c("#7A2A3E"), c("#E79AAB"), c("#2F0D16"), c("#DB4F72"), c("#F08BA1")),
                work = if (dark) CatInk(c("#408FB3FF"), c("#D6E4FF"), c("#8FB3FF"), c("#14181F"), c("#6E8FE8"), c("#A9C4FF")) else CatInk(c("#FFDCE6F8"), c("#24458A"), c("#8DAEEA"), c("#0E1E3F"), c("#4F78D0"), c("#8FB0EE")),
                radius = 22f) }
            Style.KPI -> pri("#D93870", "#FF7FA6").let { p -> Palette(
                style, dark, Kind.SOFT,
                intArrayOf(k("#F2F4F7", "#282D40"), k("#EEF1F5", "#23283A"), k("#E9EDF2", "#1F2433")), emptyList(),
                k("#26375A", "#F1F4FA"), k("#56657F", "#AEB8CE"), k("#1F56657F", "#1FFFFFFF"),
                k("#F1F3F7", "#272C3F"), k("#E9EDF3", "#1F2434"), k("#FFF3F5F8", "#FF282D40"), k("#FFFFFFFF", "#14FFFFFF"),
                k("#FFFFFFFF", "#FF343B52"), k("#99A4B0C6", "#D00D111D"), p, on(p), if (a != null) p else k("#F08A3C", "#FFB36B"), sun = k("#C7364F", "#FFA3AE"), sat = k("#2B6CC4", "#9CC8FF"),
                money = CatInk(k("#FFFFE9C7", "#4DFBB03F"), k("#6A4300", "#FFE3B5"), k("#FBB03F", "#FBB03F"), c("#2B1C00"), k("#D98A00", "#C8901E"), c("#FBC25F")),
                me = CatInk(k("#FFFDDCE7", "#4DEE5E8C"), k("#8A1C46", "#FFD3E0"), k("#EE5E8C", "#F47FA4"), if (dark) c("#2A0714") else c("#2A0714"), k("#DB3A73", "#EC5C8A"), c("#F98BAC")),
                work = CatInk(k("#FFE2DCFD", "#4D8B72F2"), k("#3C2599", "#DFD7FF"), k("#9A86F5", "#A794FA"), c("#140A3D"), k("#6A4FE0", "#8B72F2"), k("#B07CF0", "#C49BFF")),
                radius = 18f) }
            Style.FROST -> pri("#2D62B8", "#9CC4FF").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#AEB9C1", "#4A555F"), k("#97A4AE", "#38424B"), k("#83919C", "#2A323A")),
                listOf(
                    Glow(.20f, .16f, .75f, .30f, k("#EEF3F6", "#7A8894")), Glow(1f, .05f, .6f, .35f, k("#C6D0D8", "#55626D")),
                    Glow(.95f, .62f, .7f, .34f, k("#D9E2E8", "#5B6873")), Glow(.05f, .95f, .8f, .30f, k("#C0CBD3", "#48545E")),
                ),
                k("#25313C", "#F4F7F9"), k("#45535F", "#CCD5DC"), k("#1F25313C", "#24FFFFFF"),
                k("#A8EDF2F5", "#A0465260"), k("#80FFFFFF", "#21FFFFFF"), k("#FAE6ECF0", "#FA3F4A55"), k("#F2FFFFFF", "#52FFFFFF"),
                0, k("#4D2E3C48", "#66000000"), p, on(p), sun = k("#A82A22", "#FFB4A8"), sat = k("#1D4F94", "#B4D3FF"),
                money = if (dark) CatInk(c("#4DF0A04B"), c("#FFE6C9"), c("#F6B26B"), c("#2A1700"), c("#D08A2E"), c("#F6B96F")) else CatInk(c("#CCFFE0B8"), c("#663A00"), c("#F0A85A"), c("#2A1700"), c("#C4801A"), c("#F0A85A")),
                me = me, work = if (dark) CatInk(c("#4D7FB2F5"), c("#DCEBFF"), c("#9CC4FF"), c("#0B1E38"), c("#6E9FE8"), c("#A9CCFF")) else CatInk(c("#CCCFE1FA"), c("#1D437E"), c("#86AFE8"), c("#0B1E38"), c("#3F72C4"), c("#86AFE8")),
                radius = 16f) }
            Style.SMOKE -> pri("#25733A", "#74D272").let { p -> Palette(
                style, dark, Kind.GLASS,
                intArrayOf(k("#C9D2DA", "#76818F"), k("#D9DCDC", "#5C636D"), k("#DCCDB8", "#6E6154")),
                listOf(
                    Glow(1f, .28f, .55f, .55f, k("#FFFFFF", "#C9CFD4")), Glow(.0f, .20f, .45f, .40f, k("#B7C3CF", "#8D99A8")),
                    Glow(.45f, 1f, .9f, .22f, k("#E8D3B4", "#A98F70")), Glow(.88f, .70f, .4f, .18f, k("#C6D3B8", "#66754F")),
                ),
                k("#1F2428", "#FFFFFF"), k("#4A5257", "#E3E5E8"), k("#1F1F2428", "#26FFFFFF"),
                k("#94FFFFFF", "#B84A4B50"), k("#85FFFFFF", "#2BFFFFFF"), k("#FAF2F2F0", "#FA4B4C51"), k("#D9FFFFFF", "#47FFFFFF"),
                0, k("#33303840", "#73000000"), p, on(p), sun = sun, sat = sat, money = money, me = me, work = work, radius = 28f) }
            Style.VISION -> pri("#26323F", "#FFFFFF").let { p -> Palette(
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

    fun app(ctx: Context) = get(Style.of(Prefs.style), dark(Prefs.mode, ctx), Prefs.accent)

    /** 위젯 테마. 비어 있으면 앱 설정을 따른다 */
    fun widget(ctx: Context, id: Int): Palette {
        val s = Prefs.widgetStyle(id).ifEmpty { Prefs.style }; val m = Prefs.widgetMode(id).ifEmpty { Prefs.mode }
        return get(Style.of(s), dark(m, ctx), if (s == Prefs.style) Prefs.accent else -1)
    }
}
