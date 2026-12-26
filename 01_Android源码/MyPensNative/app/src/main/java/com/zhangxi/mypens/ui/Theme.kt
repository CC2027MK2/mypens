package com.zhangxi.mypens.ui

import android.app.Activity
import android.content.Context
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.zhangxi.mypens.R

// ===== 视觉系统：素宣 × 墨 × 朱砂 × 鎏金（可换主题） =====
// 宣纸白做底，墨黑写字，主色只点睛，鎏金只做细线。
// 卡片靠柔和的暖色投影浮起来，而不是靠描边撑出来。
// 所有颜色都从 ThemeStore.palette 取，换主题时整树重建。

private fun mix(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t
)

/** 中性色一组：纸面、卡片、文字、描边、投影 */
class Tone(
    val paper: Color,
    val paperDeep: Color,
    val surface2: Color,
    val surface3: Color,
    val cardBg: Color,
    val cardHi: Color,
    val sheetBg: Color,
    val glassBg: Color,
    val menuBg: Color,
    val inkText: Color,
    val text2: Color,
    val text3: Color,
    val line: Color,
    val lineSoft: Color,
    val grayBadge: Color,
    val graySoft: Color,
    val thumbStart: Color,
    val thumbEnd: Color,
    val shadow: Color
) {
    /** 按主色给整套中性色染一点色：自定义配色时，底、字、线都跟着主色走，而不是只换个按钮颜色 */
    fun tinted(accent: Color, dark: Boolean): Tone {
        val k = if (dark) 1.25f else 1f
        return Tone(
            paper = mix(paper, accent, 0.04f * k),
            paperDeep = mix(paperDeep, accent, 0.05f * k),
            surface2 = mix(surface2, accent, 0.04f * k),
            surface3 = mix(surface3, accent, 0.06f * k),
            cardBg = mix(cardBg, accent, 0.03f * k),
            cardHi = mix(cardHi, accent, 0.03f * k),
            sheetBg = mix(sheetBg, accent, 0.04f * k),
            glassBg = mix(glassBg, accent, 0.03f * k),
            menuBg = mix(menuBg, accent, 0.03f * k),
            inkText = mix(inkText, accent, 0.16f * k),
            text2 = mix(text2, accent, 0.18f * k),
            text3 = mix(text3, accent, 0.16f * k),
            line = mix(line, accent, 0.14f * k),
            lineSoft = mix(lineSoft, accent, 0.10f * k),
            grayBadge = mix(grayBadge, accent, 0.16f * k),
            graySoft = mix(graySoft, accent, 0.08f * k),
            thumbStart = mix(thumbStart, accent, 0.08f * k),
            thumbEnd = mix(thumbEnd, accent, 0.10f * k),
            shadow = mix(shadow, accent, 0.20f * k)
        )
    }
}

/**
 * 由「纸色 + 墨色」派生一整套中性色。
 * 预设主题只给这两个颜色，其余的底、卡、字、线都从这里长出来，所以同一主题里怎么配都和谐。
 */
private fun deriveTone(paper: Color, ink: Color, dark: Boolean, readableCaptions: Boolean = false): Tone {
    val white = Color.White
    val black = Color.Black
    return if (!dark) {
        Tone(
            paper = paper,
            paperDeep = mix(paper, ink, 0.07f),
            surface2 = mix(paper, white, 0.55f),
            surface3 = mix(paper, ink, 0.05f),
            cardBg = mix(paper, white, 0.86f),
            cardHi = mix(paper, white, 0.95f),
            sheetBg = mix(paper, white, 0.55f),
            glassBg = mix(paper, white, 0.90f).copy(alpha = 0.96f),
            menuBg = mix(paper, white, 0.92f),
            inkText = ink,
            text2 = mix(ink, paper, if (readableCaptions) 0.24f else 0.40f),
            text3 = mix(ink, paper, if (readableCaptions) 0.30f else 0.64f),
            line = mix(paper, ink, 0.11f),
            lineSoft = mix(paper, ink, 0.06f),
            grayBadge = mix(ink, paper, 0.50f),
            graySoft = mix(paper, ink, 0.06f),
            thumbStart = mix(paper, ink, 0.05f),
            thumbEnd = mix(paper, ink, 0.12f),
            shadow = mix(ink, paper, 0.18f)
        )
    } else {
        Tone(
            paper = paper,
            paperDeep = mix(paper, black, 0.40f),
            surface2 = mix(paper, white, 0.06f),
            surface3 = mix(paper, white, 0.12f),
            cardBg = mix(paper, white, 0.06f),
            cardHi = mix(paper, white, 0.11f),
            sheetBg = mix(paper, black, 0.18f),
            glassBg = mix(paper, white, 0.05f).copy(alpha = 0.90f),
            menuBg = mix(paper, white, 0.11f),
            inkText = ink,
            text2 = mix(ink, paper, 0.32f),
            text3 = mix(ink, paper, if (readableCaptions) 0.35f else 0.56f),
            line = ink.copy(alpha = 0.13f),
            lineSoft = ink.copy(alpha = 0.08f),
            grayBadge = mix(ink, paper, 0.45f),
            graySoft = ink.copy(alpha = 0.14f),
            thumbStart = mix(paper, white, 0.13f),
            thumbEnd = mix(paper, white, 0.06f),
            shadow = black
        )
    }
}

/** 纸张底色：同一套底色在浅色 / 深色下各有一版 */
class PaperTone(val key: String, val name: String, val light: Tone, val dark: Tone) {
    fun tone(dark: Boolean): Tone = if (dark) this.dark else light
}

object Tones {
    val Warm = PaperTone(
        "warm", "暖白",
        Tone(
            paper = Color(0xFFF7F2E8), paperDeep = Color(0xFFEEE7D9),
            surface2 = Color(0xFFFBF8F2), surface3 = Color(0xFFF1EBDD),
            cardBg = Color.White, cardHi = Color.White,
            sheetBg = Color(0xFFFBF8F2), glassBg = Color(0xF7FFFFFF), menuBg = Color.White,
            inkText = Color(0xFF1E1B18), text2 = Color(0xFF6E675C), text3 = Color(0xFFA39B8C),
            line = Color(0xFFE6DECE), lineSoft = Color(0xFFF0EADC),
            grayBadge = Color(0xFF857E72), graySoft = Color(0xFFEFEBE2),
            thumbStart = Color(0xFFF0EADC), thumbEnd = Color(0xFFE4DCCB),
            shadow = Color(0xFF4A3B22)
        ),
        Tone(
            paper = Color(0xFF0E0D0C), paperDeep = Color(0xFF080706),
            surface2 = Color(0xFF1D1B19), surface3 = Color(0xFF2B2825),
            cardBg = Color(0xFF1B1917), cardHi = Color(0xFF262321),
            sheetBg = Color(0xFF151312), glassBg = Color(0xE8171513), menuBg = Color(0xFF24211E),
            inkText = Color(0xFFF4EEE3), text2 = Color(0xFFBDB5A6), text3 = Color(0xFF8A8375),
            line = Color(0x22FFFFFF), lineSoft = Color(0x14FFFFFF),
            grayBadge = Color(0xFF9C9587), graySoft = Color(0x269C9587),
            thumbStart = Color(0xFF2C2926), thumbEnd = Color(0xFF1A1816),
            shadow = Color.Black
        )
    )
    val Rice = PaperTone(
        "rice", "米黄",
        Tone(
            paper = Color(0xFFF6ECD8), paperDeep = Color(0xFFEDE1C8),
            surface2 = Color(0xFFFBF5E8), surface3 = Color(0xFFF2E7CF),
            cardBg = Color(0xFFFFFDF8), cardHi = Color(0xFFFFFDF8),
            sheetBg = Color(0xFFFBF5E8), glassBg = Color(0xF7FFFDF8), menuBg = Color(0xFFFFFDF8),
            inkText = Color(0xFF231D14), text2 = Color(0xFF726552), text3 = Color(0xFFA6987C),
            line = Color(0xFFE7DABB), lineSoft = Color(0xFFF1E8D2),
            grayBadge = Color(0xFF8A7D68), graySoft = Color(0xFFF0E9D8),
            thumbStart = Color(0xFFF2E8D2), thumbEnd = Color(0xFFE6D9BC),
            shadow = Color(0xFF5A4420)
        ),
        Tone(
            paper = Color(0xFF120F0B), paperDeep = Color(0xFF0A0806),
            surface2 = Color(0xFF211D17), surface3 = Color(0xFF302A21),
            cardBg = Color(0xFF1E1A15), cardHi = Color(0xFF2A251E),
            sheetBg = Color(0xFF181511), glassBg = Color(0xE81A1712), menuBg = Color(0xFF28231C),
            inkText = Color(0xFFF6EEDF), text2 = Color(0xFFC2B7A2), text3 = Color(0xFF8E8573),
            line = Color(0x22FFFFFF), lineSoft = Color(0x14FFFFFF),
            grayBadge = Color(0xFFA09684), graySoft = Color(0x26A09684),
            thumbStart = Color(0xFF302A21), thumbEnd = Color(0xFF1C1813),
            shadow = Color.Black
        )
    )
    val Cool = PaperTone(
        "cool", "冷白",
        Tone(
            paper = Color(0xFFF2F4F5), paperDeep = Color(0xFFE7EAEC),
            surface2 = Color(0xFFF8FAFB), surface3 = Color(0xFFEBEEF0),
            cardBg = Color.White, cardHi = Color.White,
            sheetBg = Color(0xFFF8FAFB), glassBg = Color(0xF7FFFFFF), menuBg = Color.White,
            inkText = Color(0xFF181B1E), text2 = Color(0xFF5E656B), text3 = Color(0xFF959CA3),
            line = Color(0xFFDFE3E6), lineSoft = Color(0xFFEAEEF0),
            grayBadge = Color(0xFF7C848B), graySoft = Color(0xFFECEFF1),
            thumbStart = Color(0xFFEBEEF0), thumbEnd = Color(0xFFDFE3E6),
            shadow = Color(0xFF2A3440)
        ),
        Tone(
            paper = Color(0xFF0B0E13), paperDeep = Color(0xFF07090D),
            surface2 = Color(0xFF161B22), surface3 = Color(0xFF222933),
            cardBg = Color(0xFF151A21), cardHi = Color(0xFF1E252E),
            sheetBg = Color(0xFF10141A), glassBg = Color(0xE812171D), menuBg = Color(0xFF1C232C),
            inkText = Color(0xFFEDF1F5), text2 = Color(0xFFA9B4C0), text3 = Color(0xFF78838F),
            line = Color(0x22FFFFFF), lineSoft = Color(0x14FFFFFF),
            grayBadge = Color(0xFF8C97A3), graySoft = Color(0x268C97A3),
            thumbStart = Color(0xFF222933), thumbEnd = Color(0xFF151A21),
            shadow = Color.Black
        )
    )
    val Grey = PaperTone(
        "grey", "浅灰",
        Tone(
            paper = Color(0xFFEFEFEF), paperDeep = Color(0xFFE4E4E4),
            surface2 = Color(0xFFF7F7F7), surface3 = Color(0xFFEBEBEB),
            cardBg = Color.White, cardHi = Color.White,
            sheetBg = Color(0xFFF7F7F7), glassBg = Color(0xF7FFFFFF), menuBg = Color.White,
            inkText = Color(0xFF1A1A1A), text2 = Color(0xFF636363), text3 = Color(0xFF9B9B9B),
            line = Color(0xFFE0E0E0), lineSoft = Color(0xFFEBEBEB),
            grayBadge = Color(0xFF808080), graySoft = Color(0xFFEDEDED),
            thumbStart = Color(0xFFEBEBEB), thumbEnd = Color(0xFFE0E0E0),
            shadow = Color(0xFF303030)
        ),
        Tone(
            paper = Color(0xFF101010), paperDeep = Color(0xFF090909),
            surface2 = Color(0xFF1E1E1E), surface3 = Color(0xFF2C2C2C),
            cardBg = Color(0xFF1B1B1B), cardHi = Color(0xFF262626),
            sheetBg = Color(0xFF161616), glassBg = Color(0xE8181818), menuBg = Color(0xFF242424),
            inkText = Color(0xFFF0F0F0), text2 = Color(0xFFB4B4B4), text3 = Color(0xFF858585),
            line = Color(0x22FFFFFF), lineSoft = Color(0x14FFFFFF),
            grayBadge = Color(0xFF969696), graySoft = Color(0x26969696),
            thumbStart = Color(0xFF2C2C2C), thumbEnd = Color(0xFF1B1B1B),
            shadow = Color.Black
        )
    )

    val all = listOf(Warm, Rice, Cool, Grey)
    fun byKey(key: String?): PaperTone = all.firstOrNull { it.key == key } ?: Warm
}

/** 可选主色 */
object Accents {
    val all = listOf(
        "朱砂" to Color(0xFFC8402A),
        "珊瑚" to Color(0xFFE0563F),
        "胭脂" to Color(0xFFC2476B),
        "玫瑰" to Color(0xFFB5475E),
        "赭石" to Color(0xFFA6522B),
        "琥珀" to Color(0xFFC2791E),
        "藤黄" to Color(0xFFB8891F),
        "松烟" to Color(0xFF3E6B4F),
        "青瓷" to Color(0xFF2F7A6B),
        "竹青" to Color(0xFF4C7A3E),
        "黛蓝" to Color(0xFF2F4F8F),
        "靛青" to Color(0xFF3A5FA8),
        "暮山" to Color(0xFF6B4E9B),
        "紫棠" to Color(0xFF8A4A7A),
        "玄墨" to Color(0xFF3A3836),
        "银灰" to Color(0xFF6E7378)
    )
    fun byName(name: String?): Color = all.firstOrNull { it.first == name }?.second ?: all[0].second
}

/** 一套完整配色：中性色来自纸张底色，强调色由主色与鎏金派生 */
class Palette(
    val id: String,
    val name: String,
    val dark: Boolean,
    val tone: Tone,
    val accent: Color,
    val gold: Color,
    val icon: Color,
    private val inkButton: Color? = null
) {
    val brand: Color get() = accent
    val brandLight: Color get() = mix(accent, Color.White, if (dark) 0.18f else 0.22f)
    val brandDeep: Color get() = mix(accent, Color.Black, 0.34f)
    val brandSoft: Color get() = if (dark) accent.copy(alpha = 0.18f) else mix(accent, tone.paper, 0.88f)
    // 白字按钮与彩色文字各用各的颜色，深色主题不必牺牲一边的对比度。
    val primaryFill: Color get() = inkButton ?: brand
    val primaryGradient: List<Color> get() = if (inkButton != null) {
        listOf(mix(inkButton, Color.White, 0.10f), inkButton, mix(inkButton, Color.Black, 0.28f))
    } else listOf(brandLight, brand, brandDeep)
    val primarySheenAlpha: Float get() = if (inkButton != null) 0.04f else 0.30f
    val goldSoft: Color get() = if (dark) gold.copy(alpha = 0.14f) else mix(gold, Color.White, 0.84f)
    val goldDeep: Color get() = if (dark && inkButton != null) mix(gold, Color.White, 0.08f)
        else mix(gold, Color.Black, 0.32f)
    val goldLine: Color get() = if (dark) gold.copy(alpha = 0.25f) else mix(gold, Color.White, 0.55f)
    val greenInk: Color get() = if (dark) Color(0xFF7BC79F) else Color(0xFF2F7A56)
    val greenSoft: Color get() = if (dark) Color(0x267BC79F) else Color(0xFFE4F1EA)
    val danger: Color get() = if (dark) Color(0xFFEA5B4C) else Color(0xFFC0392B)
    val dangerSoft: Color get() = if (dark) Color(0x26EA5B4C) else Color(0xFFFBE9E7)

    val paper: Color get() = tone.paper
    val paperDeep: Color get() = tone.paperDeep
    val surface2: Color get() = tone.surface2
    val surface3: Color get() = tone.surface3
    val cardBg: Color get() = tone.cardBg
    val cardHi: Color get() = tone.cardHi
    val sheetBg: Color get() = tone.sheetBg
    val glassBg: Color get() = tone.glassBg
    val menuBg: Color get() = tone.menuBg
    val inkText: Color get() = tone.inkText
    val text2: Color get() = tone.text2
    val text3: Color get() = tone.text3
    val line: Color get() = tone.line
    val lineSoft: Color get() = tone.lineSoft
    val grayBadge: Color get() = tone.grayBadge
    val graySoft: Color get() = tone.graySoft
    val thumbStart: Color get() = tone.thumbStart
    val thumbEnd: Color get() = tone.thumbEnd
    val shadow: Color get() = tone.shadow
}

object Palettes {
    private val GoldLight = Color(0xFFA87B22)
    private val GoldDark = Color(0xFFDFB871)

    /** 自定义配色：在纸张底色上按主色染色，文字 / 图标 / 描边都跟着主色走 */
    fun custom(
        accent: Color,
        paper: PaperTone,
        dark: Boolean,
        id: String = "custom_${accent.toArgb()}_${paper.key}_$dark",
        name: String = "自定义"
    ): Palette {
        val base = paper.tone(dark)
        val a = if (dark) mix(accent, Color.White, 0.12f) else accent
        return Palette(
            id = id,
            name = name,
            dark = dark,
            tone = base.tinted(a, dark),
            accent = a,
            gold = if (dark) GoldDark else GoldLight,
            icon = mix(base.inkText, a, 0.45f)
        )
    }

    /**
     * 预设主题：每个名字对应一整套配色——纸色、墨色（文字）、主色、金线色、图标色。
     * 换主题时整体色调、文字、图标一起变，而不是只换一个按钮颜色。
     */
    private fun preset(
        id: String,
        name: String,
        dark: Boolean,
        paper: Color,
        ink: Color,
        accent: Color,
        gold: Color,
        icon: Color,
        inkButton: Color? = null
    ): Palette = Palette(
        id = id,
        name = name,
        dark = dark,
        tone = deriveTone(paper, ink, dark, readableCaptions = inkButton != null),
        accent = if (dark && inkButton == null) mix(accent, Color.White, 0.12f) else accent,
        gold = gold,
        icon = icon,
        inkButton = inkButton
    )

    /** 素宣：暖白宣纸 + 墨字 + 朱砂 + 鎏金（默认主题，保持原样） */
    val Default = Palette(
        id = "suxuan",
        name = "素宣",
        dark = false,
        tone = Tones.Warm.tone(false),
        accent = Accents.byName("朱砂"),
        gold = GoldLight,
        icon = Color(0xFF2A2623)
    )

    val classicPresets: List<Palette> = listOf(
        Default,
        // 墨黑：玄墨底 + 月白字 + 朱砂 + 鎏金
        preset("mohei", "墨黑", true, Color(0xFF0E0D0C), Color(0xFFF4EEE3), Color(0xFFC8402A), GoldDark, Color(0xFFE9D3A6)),
        // 青瓷：青白釉纸 + 深青字 + 青瓷绿
        preset("qingci", "青瓷", false, Color(0xFFEAF2EE), Color(0xFF1B3A35), Color(0xFF2F7A6B), Color(0xFF3A8576), Color(0xFF1F5A50)),
        // 松烟：松烟灰绿纸 + 墨绿字 + 松烟绿
        preset("songyan", "松烟", false, Color(0xFFEFF0E3), Color(0xFF1F2E22), Color(0xFF3E6B4F), Color(0xFF6B7A2F), Color(0xFF2C4A36)),
        // 暮山：暮霭淡紫纸 + 深紫字 + 暮山紫
        preset("mushan", "暮山", false, Color(0xFFF1EDF5), Color(0xFF2A2140), Color(0xFF6B4E9B), Color(0xFF8A5CA6), Color(0xFF3F2D6B)),
        // 赭石：陶土米纸 + 赭褐字 + 赭石
        preset("zheshi", "赭石", false, Color(0xFFF6EBDD), Color(0xFF3A2416), Color(0xFFA6522B), Color(0xFFA56E30), Color(0xFF5E3018)),
        // 黛蓝：远山蓝灰纸 + 黛蓝黑字 + 黛蓝
        preset("dailan", "黛蓝", false, Color(0xFFEAF0F7), Color(0xFF16263F), Color(0xFF2F4F8F), Color(0xFF3F6FA6), Color(0xFF1F3566)),
        // 夜墨：深夜蓝黑 + 冷白字 + 琥珀
        preset("yemo", "夜墨", true, Color(0xFF0D1117), Color(0xFFEEF1F5), Color(0xFFC2791E), GoldDark, Color(0xFFE2B872))
    )

    /** 墨水色卡：纸底、字色、控件、细线和图标成套切换。 */
    val inkPresets: List<Palette> = listOf(
        // 炭黑：纸面像浅灰素描纸，控件是中性炭黑，不带金色或红色高光。
        preset(
            "ink_charcoal", "炭黑", false, Color(0xFFEBECEE), Color(0xFF191B1F),
            Color(0xFF303137), Color(0xFF585B63), Color(0xFF26292F), inkButton = Color(0xFF303137)
        ),
        // 蓝黑：吸饱墨的深蓝纸面，清浅的蓝白字与钢蓝轮廓。
        preset(
            "ink_blue_black", "蓝黑", true, Color(0xFF141B2B), Color(0xFFEFF5FF),
            Color(0xFFAACBFA), Color(0xFFAACCFF), Color(0xFFA4CAF7), inkButton = Color(0xFF31568C)
        ),
        // 海蓝：像蓝墨在白纸上晕开；比黛蓝更明亮，色相更接近纯蓝。
        preset(
            "ink_ocean_blue", "海蓝", false, Color(0xFFE5F0FA), Color(0xFF0D2743),
            Color(0xFF155EA8), Color(0xFF25649A), Color(0xFF0B4E84), inkButton = Color(0xFF155EA8)
        ),
        // 石榴红：淡胭脂纸、酒红字和饱和红墨，保留留白而不染满整屏。
        preset(
            "ink_garnet", "石榴红", false, Color(0xFFF7E8EB), Color(0xFF391923),
            Color(0xFF9C2D45), Color(0xFFAD4656), Color(0xFF7D243B), inkButton = Color(0xFF9C2D45)
        )
    )

    val presets: List<Palette> = classicPresets + inkPresets

    fun byId(id: String?): Palette? = presets.firstOrNull { it.id == id }
}

/** 主题状态：全局唯一，切换后整树重建并持久化到 ui 偏好 */
object ThemeStore {
    private const val KEY_ID = "theme_id"
    private const val KEY_ACCENT = "theme_accent"
    private const val KEY_TONE = "theme_tone"
    private const val KEY_DARK = "theme_dark"

    var palette by mutableStateOf(Palettes.Default)
        private set

    /** 自定义栏的初值：即使当前用的是预设，也记住上次自定义的那套 */
    var customAccent by mutableStateOf(Accents.byName("朱砂"))
        private set
    var customTone by mutableStateOf(Tones.Warm)
        private set
    var customDark by mutableStateOf(false)
        private set

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val sp = context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE)
        customAccent = Color(sp.getInt(KEY_ACCENT, Accents.byName("朱砂").toArgb()))
        customTone = Tones.byKey(sp.getString(KEY_TONE, null))
        customDark = sp.getBoolean(KEY_DARK, false)
        val id = sp.getString(KEY_ID, null) ?: return
        palette = Palettes.byId(id) ?: Palettes.custom(customAccent, customTone, customDark)
    }

    fun apply(context: Context, next: Palette) {
        palette = next
        if (Palettes.byId(next.id) != null) {
            context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ID, next.id).apply()
        } else {
            persistCustom(context)
        }
    }

    fun applyCustom(context: Context, accent: Color, tone: PaperTone, dark: Boolean) {
        customAccent = accent
        customTone = tone
        customDark = dark
        palette = Palettes.custom(accent, tone, dark)
        persistCustom(context)
    }

    private fun persistCustom(context: Context) {
        context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ID, "custom")
            .putInt(KEY_ACCENT, customAccent.toArgb())
            .putString(KEY_TONE, customTone.key)
            .putBoolean(KEY_DARK, customDark)
            .apply()
    }
}

/** 首页背景动效：水滴涟漪 / 墨染流体（Stable Fluids 实时墨扩散） */
object HomeFx {
    const val RIPPLE = "ripple"
    const val INK = "ink"
    // v3.6 起「墨散水中」假动画升级为实时流体，启用新键让所有用户默认看到新背景；
    // 用户在新版里的手动选择仍会被记住
    private const val KEY = "home_fx_v36"

    var mode by mutableStateOf(INK)
        private set

    private var loaded = false

    /** 手动落墨 / 清空的递增信号，流体后台线程轮询这两个值 */
    @Volatile var dropSignal: Long = 0L
        private set
    @Volatile var clearSignal: Long = 0L
        private set

    fun requestDrop() { dropSignal++ }
    fun requestClear() { clearSignal++ }

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val v = context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        if (v == INK || v == RIPPLE) mode = v
    }

    fun apply(context: Context, next: String) {
        mode = next
        context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, next).apply()
    }
}

// ===== 颜色令牌：全部跟随当前主题 =====
val Brand: Color get() = ThemeStore.palette.brand
val BrandLight: Color get() = ThemeStore.palette.brandLight
val BrandDeep: Color get() = ThemeStore.palette.brandDeep
val Brand2: Color get() = ThemeStore.palette.inkText
val BrandMid: Color get() = ThemeStore.palette.surface3
val BrandSoft: Color get() = ThemeStore.palette.brandSoft
val PrimaryFill: Color get() = ThemeStore.palette.primaryFill
val PrimaryGradient: List<Color> get() = ThemeStore.palette.primaryGradient
val PrimarySheenAlpha: Float get() = ThemeStore.palette.primarySheenAlpha

/** 图标专用色：跟着主题走（预设主题各自指定，自定义配色由墨色与主色调出） */
val IconInk: Color get() = ThemeStore.palette.icon

/** 最爱爱心固定用红色，不随主题变化 */
val HeartRed: Color get() = Color(0xFFD23B30)
val HeartRedLight: Color get() = Color(0xFFF26B5B)
val HeartRedDeep: Color get() = Color(0xFFA3261D)

val Gold: Color get() = ThemeStore.palette.gold
val GoldSoft: Color get() = ThemeStore.palette.goldSoft
val GoldDeep: Color get() = ThemeStore.palette.goldDeep
val GoldLine: Color get() = ThemeStore.palette.goldLine

val GreenInk: Color get() = ThemeStore.palette.greenInk
val GreenSoft: Color get() = ThemeStore.palette.greenSoft

val Paper: Color get() = ThemeStore.palette.paper
val PaperDeep: Color get() = ThemeStore.palette.paperDeep
val Surface2: Color get() = ThemeStore.palette.surface2
val Surface3: Color get() = ThemeStore.palette.surface3
val CardBg: Color get() = ThemeStore.palette.cardBg
val CardHi: Color get() = ThemeStore.palette.cardHi
val SheetBg: Color get() = ThemeStore.palette.sheetBg
val GlassBg: Color get() = ThemeStore.palette.glassBg
val MenuBg: Color get() = ThemeStore.palette.menuBg

val InkText: Color get() = ThemeStore.palette.inkText
val Text2: Color get() = ThemeStore.palette.text2
val Text3: Color get() = ThemeStore.palette.text3
val Line: Color get() = ThemeStore.palette.line
val LineSoft: Color get() = ThemeStore.palette.lineSoft
val Danger: Color get() = ThemeStore.palette.danger
val DangerSoft: Color get() = ThemeStore.palette.dangerSoft
val GrayBadge: Color get() = ThemeStore.palette.grayBadge
val GraySoft: Color get() = ThemeStore.palette.graySoft
val ThumbStart: Color get() = ThemeStore.palette.thumbStart
val ThumbEnd: Color get() = ThemeStore.palette.thumbEnd

/** 投影用色：暖墨色，落在宣纸上不会发灰 */
val ShadowWarm: Color get() = ThemeStore.palette.shadow

/** 首页头图 / 详情主图统一的墨色渐变 */
val HeroGradient: List<Color> get() = listOf(Color(0xFF2A2623), Color(0xFF1B1917), Color(0xFF0E0D0C))
val CardGradient: List<Color> get() = listOf(CardHi, CardBg)

/** 内置字体：思源宋体做标题与数字，思源黑体做正文，离线随包，不依赖系统字体 */
object Fonts {
    val Serif = FontFamily(
        Font(R.font.serif_medium, FontWeight.Normal),
        Font(R.font.serif_medium, FontWeight.Medium),
        Font(R.font.serif_semibold, FontWeight.SemiBold),
        Font(R.font.serif_semibold, FontWeight.Bold)
    )
    val Sans = FontFamily(
        Font(R.font.sans_regular, FontWeight.Normal),
        Font(R.font.sans_medium, FontWeight.Medium),
        Font(R.font.sans_semibold, FontWeight.SemiBold),
        Font(R.font.sans_semibold, FontWeight.Bold)
    )
}

/** 文字层级：标题用宋体营造「钢笔 / 纸本」气质，正文用黑体保证易读 */
object Type {
    val Hero: TextStyle get() = TextStyle(
        fontFamily = Fonts.Serif, fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = 0.6.sp, color = InkText
    )
    val Display: TextStyle get() = TextStyle(
        fontFamily = Fonts.Serif, fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = 1.2.sp, color = InkText
    )
    val Title: TextStyle get() = TextStyle(
        fontFamily = Fonts.Serif, fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = 0.4.sp, color = InkText
    )
    val CardTitle: TextStyle get() = TextStyle(
        fontFamily = Fonts.Serif, fontWeight = FontWeight.Medium,
        fontSize = 18.5.sp, lineHeight = 23.sp, letterSpacing = 0.3.sp, color = InkText
    )
    val CardTitleSm: TextStyle get() = TextStyle(
        fontFamily = Fonts.Serif, fontWeight = FontWeight.Medium,
        fontSize = 15.sp, lineHeight = 19.sp, color = InkText
    )
    val Section: TextStyle get() = TextStyle(
        fontFamily = Fonts.Serif, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.6.sp, color = InkText
    )
    val Body: TextStyle get() = TextStyle(fontFamily = Fonts.Sans, fontSize = 14.5.sp, lineHeight = 21.sp, color = InkText)
    val BodySm: TextStyle get() = TextStyle(fontFamily = Fonts.Sans, fontSize = 13.sp, lineHeight = 19.sp, color = InkText)
    val Caption: TextStyle get() = TextStyle(fontFamily = Fonts.Sans, fontSize = 12.sp, lineHeight = 17.sp, color = Text2)
    val Micro: TextStyle get() = TextStyle(fontFamily = Fonts.Sans, fontSize = 11.sp, lineHeight = 15.sp, color = Text3)
    val Eyebrow: TextStyle get() = TextStyle(
        fontFamily = Fonts.Sans, fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.6.sp, color = Gold
    )
    val Number: TextStyle get() = TextStyle(
        fontFamily = Fonts.Serif, fontSize = 22.sp, lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold, color = InkText
    )
}

/** 动效参数：统一时长 / 曲线 / 弹簧，保证整机手感一致 */
object Motion {
    const val FAST = 150
    const val NORMAL = 260
    const val SLOW = 420
    const val STAGGER_MS = 28

    val Standard: Easing = FastOutSlowInEasing
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Decelerate: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

    fun <T> fast(delay: Int = 0) = tween<T>(FAST, delay, Standard)
    fun <T> normal(delay: Int = 0) = tween<T>(NORMAL, delay, Emphasized)
    fun <T> slow(delay: Int = 0) = tween<T>(SLOW, delay, Emphasized)
    fun <T> springSoft() = spring<T>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    fun <T> springBouncy() = spring<T>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)
    fun <T> springSnappy() = spring<T>(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)
}

@Composable
fun MyPensTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    remember {
        ThemeStore.load(context)
        InkColorStore.load(context)
        HomeFx.load(context)
    }
    val p = ThemeStore.palette
    val view = LocalView.current

    // 系统栏跟随主题：浅色主题用深色图标，深色主题用浅色图标
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = p.paper.toArgb()
        window.navigationBarColor = p.paper.toArgb()
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !p.dark
        controller.isAppearanceLightNavigationBars = !p.dark
    }

    val scheme = if (p.dark) {
        darkColorScheme(
            primary = p.primaryFill,
            onPrimary = Color.White,
            primaryContainer = p.brandSoft,
            onPrimaryContainer = p.brandLight,
            secondary = p.gold,
            onSecondary = Color(0xFF171513),
            secondaryContainer = p.goldSoft,
            onSecondaryContainer = p.gold,
            background = p.paper,
            onBackground = p.inkText,
            surface = p.cardBg,
            onSurface = p.inkText,
            surfaceVariant = p.surface2,
            onSurfaceVariant = p.text2,
            outline = p.line,
            error = p.danger,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = p.primaryFill,
            onPrimary = Color.White,
            primaryContainer = p.brandSoft,
            onPrimaryContainer = p.brandDeep,
            secondary = p.gold,
            onSecondary = Color.White,
            secondaryContainer = p.goldSoft,
            onSecondaryContainer = p.goldDeep,
            background = p.paper,
            onBackground = p.inkText,
            surface = p.cardBg,
            onSurface = p.inkText,
            surfaceVariant = p.surface2,
            onSurfaceVariant = p.text2,
            outline = p.line,
            error = p.danger,
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(
            displayLarge = Type.Hero,
            displayMedium = Type.Display,
            headlineSmall = Type.Title,
            titleMedium = Type.CardTitle,
            titleSmall = Type.CardTitleSm,
            bodyLarge = Type.Body,
            bodyMedium = Type.BodySm,
            bodySmall = Type.Caption,
            labelSmall = Type.Micro
        ),
        content = content
    )
}
