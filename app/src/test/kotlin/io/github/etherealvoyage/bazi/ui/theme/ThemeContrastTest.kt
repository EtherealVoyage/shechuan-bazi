package io.github.etherealvoyage.bazi.ui.theme

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemeContrastTest {

    private fun linearizeChannel(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: androidx.compose.ui.graphics.Color): Double =
        0.2126 * linearizeChannel(color.red) +
            0.7152 * linearizeChannel(color.green) +
            0.0722 * linearizeChannel(color.blue)

    private fun contrastRatio(
        foreground: androidx.compose.ui.graphics.Color,
        background: androidx.compose.ui.graphics.Color,
    ): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun assertWcagAA(
        label: String,
        fg: androidx.compose.ui.graphics.Color,
        bg: androidx.compose.ui.graphics.Color,
    ) {
        val ratio = contrastRatio(fg, bg)
        assertTrue(
            ratio >= 4.5,
            "$label 对比度不足：${"%.2f".format(ratio)}:1（要求 ≥ 4.5:1）",
        )
    }

    @Test
    fun songPorcelainLightAndDarkMeetWcagAA() {
        for (dark in listOf(false, true)) {
            val tag = "SONG_PORCELAIN/${if (dark) "dark" else "light"}"
            val palette = resolveBaziPalette(darkTheme = dark)
            val cs = palette.colorScheme
            val ext = palette.extended

            // 顶栏（深青瓷釉 / 玄青）与底栏
            assertEquals(1f, ext.topBarBackground.alpha, "$tag 顶栏必须 100% 不透明")
            assertEquals(1f, ext.bottomBarBackground.alpha, "$tag 底栏必须 100% 不透明")
            assertWcagAA("$tag topBarContent/topBarBackground", ext.topBarContent, ext.topBarBackground)
            assertWcagAA("$tag onSurface/bottomBarBackground", cs.onSurface, ext.bottomBarBackground)
            assertWcagAA("$tag onSurfaceVariant/bottomBarBackground", cs.onSurfaceVariant, ext.bottomBarBackground)
            assertWcagAA("$tag primary/bottomBarBackground", cs.primary, ext.bottomBarBackground)

            // 页面背景
            assertWcagAA("$tag onBackground/background", cs.onBackground, cs.background)
            assertWcagAA("$tag onSurface/background", cs.onSurface, cs.background)
            assertWcagAA("$tag onSurfaceVariant/background", cs.onSurfaceVariant, cs.background)
            assertWcagAA("$tag primary/background", cs.primary, cs.background)
            assertWcagAA("$tag error/background", cs.error, cs.background)

            // 盘面卡片必须始终保持纯实色不透底色
            assertEquals(1f, ext.chartCardBackground.alpha, "$tag 盘面卡片底色必须 100% 不透明")
            assertWcagAA("$tag onSurface/chartCard", cs.onSurface, ext.chartCardBackground)
            assertWcagAA("$tag onSurfaceVariant/chartCard", cs.onSurfaceVariant, ext.chartCardBackground)
            assertWcagAA("$tag primary/chartCard", cs.primary, ext.chartCardBackground)
            assertWcagAA("$tag error/chartCard", cs.error, ext.chartCardBackground)

            // MD3 容器与语义色对
            assertWcagAA("$tag onPrimary/primary", cs.onPrimary, cs.primary)
            assertWcagAA("$tag onPrimaryContainer/primaryContainer", cs.onPrimaryContainer, cs.primaryContainer)
            assertWcagAA("$tag onSurfaceVariant/primaryContainer", cs.onSurfaceVariant, cs.primaryContainer)
            assertWcagAA("$tag error/primaryContainer", cs.error, cs.primaryContainer)
            assertWcagAA("$tag onSecondaryContainer/secondaryContainer", cs.onSecondaryContainer, cs.secondaryContainer)
            assertWcagAA("$tag onSurfaceVariant/secondaryContainer", cs.onSurfaceVariant, cs.secondaryContainer)
            assertWcagAA("$tag onSurfaceVariant/surfaceVariant", cs.onSurfaceVariant, cs.surfaceVariant)
            assertWcagAA("$tag onSurfaceVariant/surfaceContainerHigh", cs.onSurfaceVariant, cs.surfaceContainerHigh)
            assertWcagAA("$tag onTertiaryContainer/tertiaryContainer", cs.onTertiaryContainer, cs.tertiaryContainer)
            assertWcagAA("$tag onErrorContainer/errorContainer", cs.onErrorContainer, cs.errorContainer)
            assertWcagAA("$tag inverseOnSurface/inverseSurface", cs.inverseOnSurface, cs.inverseSurface)
            assertWcagAA("$tag inversePrimary/inverseSurface", cs.inversePrimary, cs.inverseSurface)

            // 大运/流年/流月格文字
            val luckBgs = listOf(
                "luckTile" to ext.luckTileBackground,
                "luckTileSelected" to ext.luckTileSelectedBackground,
                "luckTileCurrent" to ext.luckTileCurrentBackground,
            )
            for ((bgName, bg) in luckBgs) {
                assertWcagAA("$tag onSurface/$bgName", cs.onSurface, bg)
                assertWcagAA("$tag onSurfaceVariant/$bgName", cs.onSurfaceVariant, bg)
                assertWcagAA("$tag error/$bgName", cs.error, bg)
            }

            // 全部五种五行矿物色在卡片与大运/流年/流月三态格上均 >= 4.5:1
            val wuXingTargets = listOf(
                "chartCard" to ext.chartCardBackground,
                "luckTile" to ext.luckTileBackground,
                "luckTileSelected" to ext.luckTileSelectedBackground,
                "luckTileCurrent" to ext.luckTileCurrentBackground,
            )
            for (element in WuXing.entries) {
                val fg = ext.wuXing.colorFor(element)
                for ((targetName, targetBg) in wuXingTargets) {
                    assertWcagAA("$tag wuXing.$element/$targetName", fg, targetBg)
                }
            }
        }
    }

    @Test
    fun allStemsAndBranchesMapToExpectedWuXing() {
        val expected = mapOf(
            '甲' to WuXing.WOOD, '乙' to WuXing.WOOD, '寅' to WuXing.WOOD, '卯' to WuXing.WOOD,
            '丙' to WuXing.FIRE, '丁' to WuXing.FIRE, '巳' to WuXing.FIRE, '午' to WuXing.FIRE,
            '戊' to WuXing.EARTH, '己' to WuXing.EARTH, '辰' to WuXing.EARTH, '戌' to WuXing.EARTH,
            '丑' to WuXing.EARTH, '未' to WuXing.EARTH,
            '庚' to WuXing.METAL, '辛' to WuXing.METAL, '申' to WuXing.METAL, '酉' to WuXing.METAL,
            '壬' to WuXing.WATER, '癸' to WuXing.WATER, '亥' to WuXing.WATER, '子' to WuXing.WATER,
        )
        assertEquals(22, expected.size)
        for ((ch, wx) in expected) {
            assertEquals(wx, wuXingOfChar(ch), "$ch 的五行映射不正确")
        }
        assertEquals(null, wuXingOfChar('运'))
        assertEquals(null, wuXingOfChar(null))
    }
}
