package io.github.etherealvoyage.bazi.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class BaziExtendedColors(
    val topBarBackground: Color,
    val topBarContent: Color,
    val bottomBarBackground: Color,
    val chartCardBackground: Color,
    val cardBorder: Color,
    val hairlineDivider: Color,
    val luckTileBackground: Color,
    val luckTileSelectedBackground: Color,
    val luckTileCurrentBackground: Color,
    val wuXing: WuXingPalette,
)

@Immutable
data class BaziPalette(
    val colorScheme: ColorScheme,
    val extended: BaziExtendedColors,
)

// 宋瓷 / 宣白极简矿物风（浅色：深青瓷釉顶栏 + 宣白页底 + 纯白卡片）
private val SongPorcelainLightColorScheme = lightColorScheme(
    primary = Color(0xFF244F5E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDEBF0),
    onPrimaryContainer = Color(0xFF102E38),
    secondary = Color(0xFF465B64),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8EEF0),
    onSecondaryContainer = Color(0xFF1A2B33),
    tertiary = Color(0xFF6B5335),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF2E9DA),
    onTertiaryContainer = Color(0xFF362814),
    background = Color(0xFFF4F1EA),
    onBackground = Color(0xFF1C2327),
    surface = Color(0xFFF4F1EA),
    onSurface = Color(0xFF1C2327),
    surfaceVariant = Color(0xFFEBE7DD),
    onSurfaceVariant = Color(0xFF3E4A52),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F6F1),
    surfaceContainer = Color(0xFFEFECE3),
    surfaceContainerHigh = Color(0xFFE8E3D9),
    surfaceContainerHighest = Color(0xFFE0DACD),
    outline = Color(0xFF6A7276),
    outlineVariant = Color(0xFFDCD6C9),
    error = Color(0xFF9E2A2B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF8DFDD),
    onErrorContainer = Color(0xFF4E1112),
    inverseSurface = Color(0xFF252E34),
    inverseOnSurface = Color(0xFFF2F0EA),
    inversePrimary = Color(0xFF97CBE0),
)

// 宋瓷 / 玄青夜釉（深色：拉明背景/卡片/顶底栏三层明暗，告别一团黑）
private val SongPorcelainDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7EC4D9),
    onPrimary = Color(0xFF0B2530),
    primaryContainer = Color(0xFF1E3A47),
    onPrimaryContainer = Color(0xFFE2F3F9),
    secondary = Color(0xFFB0C6D0),
    onSecondary = Color(0xFF182830),
    secondaryContainer = Color(0xFF26343E),
    onSecondaryContainer = Color(0xFFE2EBF0),
    tertiary = Color(0xFFD7BC92),
    onTertiary = Color(0xFF362813),
    tertiaryContainer = Color(0xFF3B3123),
    onTertiaryContainer = Color(0xFFF3E6CE),
    background = Color(0xFF12181D),
    onBackground = Color(0xFFECEAE3),
    surface = Color(0xFF12181D),
    onSurface = Color(0xFFECEAE3),
    surfaceVariant = Color(0xFF25303A),
    onSurfaceVariant = Color(0xFFB8C7D1),
    surfaceContainerLowest = Color(0xFF0E1418),
    surfaceContainerLow = Color(0xFF172129),
    surfaceContainer = Color(0xFF1B2831),
    surfaceContainerHigh = Color(0xFF25303A),
    surfaceContainerHighest = Color(0xFF2E3B46),
    outline = Color(0xFF6B7B86),
    outlineVariant = Color(0xFF33414D),
    error = Color(0xFFF49C95),
    onError = Color(0xFF4D1110),
    errorContainer = Color(0xFF4E1F1E),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFECEAE3),
    inverseOnSurface = Color(0xFF1C2327),
    inversePrimary = Color(0xFF244F5E),
)

// 纯函数供 Compose 主题和 JVM 对比度单元测试共用。
fun resolveBaziPalette(darkTheme: Boolean): BaziPalette = if (!darkTheme) {
    BaziPalette(
        colorScheme = SongPorcelainLightColorScheme,
        extended = BaziExtendedColors(
            topBarBackground = Color(0xFF244F5E),
            topBarContent = Color(0xFFFFFFFF),
            bottomBarBackground = Color(0xFFEFECE3),
            chartCardBackground = Color(0xFFFFFFFF),
            cardBorder = Color(0xFFDCD6C9),
            hairlineDivider = Color(0xFFE4DFD4),
            luckTileBackground = Color(0xFFF8F6F1),
            luckTileSelectedBackground = Color(0xFFEEF5F8),
            luckTileCurrentBackground = Color(0xFFEDF2F4),
            wuXing = LightMineralWuXing,
        ),
    )
} else {
    BaziPalette(
        colorScheme = SongPorcelainDarkColorScheme,
        extended = BaziExtendedColors(
            topBarBackground = Color(0xFF1B2831),
            topBarContent = Color(0xFFEFF2F4),
            bottomBarBackground = Color(0xFF172129),
            chartCardBackground = Color(0xFF1E272F),
            cardBorder = Color(0xFF33414D),
            hairlineDivider = Color(0xFF2B3742),
            luckTileBackground = Color(0xFF25303A),
            luckTileSelectedBackground = Color(0xFF1D3440),
            luckTileCurrentBackground = Color(0xFF26343E),
            wuXing = DarkMineralWuXing,
        ),
    )
}
