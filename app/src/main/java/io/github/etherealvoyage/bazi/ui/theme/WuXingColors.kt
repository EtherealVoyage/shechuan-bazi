package io.github.etherealvoyage.bazi.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class WuXing {
    WOOD,
    FIRE,
    EARTH,
    METAL,
    WATER,
}

@Immutable
data class WuXingPalette(
    val wood: Color,
    val fire: Color,
    val earth: Color,
    val metal: Color,
    val water: Color,
) {
    fun colorFor(element: WuXing): Color = when (element) {
        WuXing.WOOD -> wood
        WuXing.FIRE -> fire
        WuXing.EARTH -> earth
        WuXing.METAL -> metal
        WuXing.WATER -> water
    }

    fun colorForChar(ch: Char?, fallback: Color): Color {
        val element = wuXingOfChar(ch) ?: return fallback
        return colorFor(element)
    }
}

fun wuXingOfChar(ch: Char?): WuXing? = when (ch) {
    '甲', '乙', '寅', '卯' -> WuXing.WOOD
    '丙', '丁', '巳', '午' -> WuXing.FIRE
    '戊', '己', '辰', '戌', '丑', '未' -> WuXing.EARTH
    '庚', '辛', '申', '酉' -> WuXing.METAL
    '壬', '癸', '亥', '子' -> WuXing.WATER
    else -> null
}

// 浅色矿物五行色：告别发黑，五色清晰易辨且在白卡、宣纸大运格与浅青选中格上严格 >= 4.5:1。
val LightMineralWuXing = WuXingPalette(
    wood = Color(0xFF1B7A43),   // 竹叶绿
    fire = Color(0xFFC6322B),   // 朱砂红
    earth = Color(0xFF825224),  // 厚赭棕
    metal = Color(0xFF8D6300),  // 琥珀金
    water = Color(0xFF1B5DA6),  // 靛青蓝
)

// 深色矿物五行色：拉开火/土/金与木/水的色相及明度，低刺眼高辨识，严格 >= 4.5:1。
val DarkMineralWuXing = WuXingPalette(
    wood = Color(0xFF5FD076),   // 草木绿
    fire = Color(0xFFF47278),   // 珊瑚朱红
    earth = Color(0xFFC69668),  // 陶土棕
    metal = Color(0xFFF4D45E),  // 正金黄
    water = Color(0xFF63B0FA),  // 清天蓝
)
