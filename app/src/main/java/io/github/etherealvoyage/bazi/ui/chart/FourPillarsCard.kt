package io.github.etherealvoyage.bazi.ui.chart

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.FortuneOverlay
import io.github.etherealvoyage.bazi.core.model.PillarAuxiliary
import io.github.etherealvoyage.bazi.core.model.PillarDetail
import io.github.etherealvoyage.bazi.ui.DisplayMapper
import io.github.etherealvoyage.bazi.ui.theme.BaziPanelCard
import io.github.etherealvoyage.bazi.ui.theme.BaziTheme

private data class ChartColumnModel(
    val header: String,
    val pillar: String?,
    val detail: PillarDetail?,
    val auxiliary: PillarAuxiliary?,
    val isDayMaster: Boolean = false,
    val isBeforeStartPlaceholder: Boolean = false,
    val isDynamic: Boolean = false,
)

// 主盘一体表：支持「四柱」与「含岁运六柱（流年·大运·年·月·日·时）」轻量切换，每列均显示自身旬空。
@Composable
fun FourPillarsCard(
    chart: ChartResult,
    fortuneOverlay: FortuneOverlay?,
    showSixPillars: Boolean,
    onToggleSixPillars: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillars = chart.calendar.pillars
    val analysis = chart.analysis
    val aux = chart.auxiliary

    val natalColumns = listOf(
        ChartColumnModel("年柱", pillars.year, analysis.year, aux.year),
        ChartColumnModel("月柱", pillars.month, analysis.month, aux.month),
        ChartColumnModel("日柱", pillars.day, analysis.day, aux.day, isDayMaster = true),
        ChartColumnModel("时柱", pillars.hour, analysis.hour, aux.hour),
    )

    val columns = if (showSixPillars) {
        val flowYearCol = fortuneOverlay?.flowYear?.let {
            ChartColumnModel("流年", it.pillar, it.detail, it.auxiliary, isDynamic = true)
        } ?: ChartColumnModel("流年", null, null, null, isDynamic = true)
        val decadeCol = fortuneOverlay?.decade?.let {
            ChartColumnModel("大运", it.pillar, it.detail, it.auxiliary, isDynamic = true)
        } ?: ChartColumnModel("大运", null, null, null, isBeforeStartPlaceholder = true, isDynamic = true)
        listOf(flowYearCol, decadeCol) + natalColumns
    } else {
        natalColumns
    }

    val isSix = showSixPillars
    val labelWidth: Dp = if (isSix) 30.dp else 40.dp
    val bigGlyphSize: TextUnit = if (isSix) 22.sp else 30.sp
    val bigGlyphLine: TextUnit = if (isSix) 25.sp else 34.sp
    val cellTextSize: TextUnit = if (isSix) 10.5.sp else 12.sp
    val soundTextSize: TextUnit = if (isSix) 9.5.sp else 11.sp
    val ext = BaziTheme.extendedColors
    val wuXing = ext.wuXing

    BaziPanelCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isSix) 8.dp else 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // 卡片标题行 + 轻量「四柱 / 含岁运」切换
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isSix) 4.dp else 0.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isSix) "六柱排盘（含岁运）" else "四柱排盘",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ModeTogglePill(
                    showSixPillars = showSixPillars,
                    onToggle = onToggleSixPillars,
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)

            // 列头
            AlignedGridRow(label = "", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                Text(
                    text = col.header,
                    fontSize = cellTextSize,
                    color = if (col.isDynamic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (col.isDynamic) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }

            // 主星（天干十神 / 日主）
            AlignedGridRow(label = "主星", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                val detail = col.detail
                when {
                    col.isDayMaster -> Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            text = "日主",
                            fontSize = cellTextSize,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = if (isSix) 5.dp else 8.dp, vertical = 1.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                    col.isBeforeStartPlaceholder -> Text(
                        text = "运前",
                        fontSize = cellTextSize,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                    )
                    detail?.stemTenGod != null -> Text(
                        text = DisplayMapper.tenGodLabel(detail.stemTenGod!!),
                        fontSize = cellTextSize,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                    )
                    else -> Text(
                        text = "—",
                        fontSize = cellTextSize,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            // 天干大字
            AlignedGridRow(label = "天干", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                val ch = col.pillar?.firstOrNull()
                Text(
                    text = ch?.toString() ?: "—",
                    fontSize = bigGlyphSize,
                    lineHeight = bigGlyphLine,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ch != null) wuXing.colorForChar(ch, MaterialTheme.colorScheme.onSurface)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }

            // 地支大字
            AlignedGridRow(label = "地支", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                val ch = col.pillar?.getOrNull(1)
                Text(
                    text = ch?.toString() ?: "—",
                    fontSize = bigGlyphSize,
                    lineHeight = bigGlyphLine,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ch != null) wuXing.colorForChar(ch, MaterialTheme.colorScheme.onSurface)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)

            // 藏干（干 + 单字十神简称，本/中/余纵排对齐）
            AlignedGridRow(
                label = "藏干",
                labelWidth = labelWidth,
                columns = columns,
                isSix = isSix,
                verticalAlignment = Alignment.Top,
            ) { col ->
                val h = col.detail?.hiddenStems
                if (h == null) {
                    Text(
                        text = "—",
                        fontSize = cellTextSize,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                } else {
                    val list = listOfNotNull(h.main, h.middle, h.residual)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        list.forEach { stem ->
                            val stemChar = stem.stem.firstOrNull()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stem.stem,
                                    fontSize = cellTextSize,
                                    fontWeight = FontWeight.Medium,
                                    color = wuXing.colorForChar(stemChar, MaterialTheme.colorScheme.onSurface),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Text(
                                    text = DisplayMapper.tenGodShortLabel(stem.tenGod),
                                    fontSize = cellTextSize,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)

            // 星运（日主十二长生）
            AlignedGridRow(label = "星运", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                Text(
                    text = col.auxiliary?.let { DisplayMapper.lifeStageLabel(it.dayMasterStage) } ?: "—",
                    fontSize = cellTextSize,
                    color = if (col.auxiliary != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }

            // 自坐（本柱十二长生）
            AlignedGridRow(label = "自坐", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                Text(
                    text = col.auxiliary?.let { DisplayMapper.lifeStageLabel(it.selfStage) } ?: "—",
                    fontSize = cellTextSize,
                    color = if (col.auxiliary != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }

            // 空亡（每列直接展示该柱自身所属旬的两个空亡地支）
            AlignedGridRow(label = "空亡", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                val voidText = col.auxiliary?.let { "${it.voidBranches.first}${it.voidBranches.second}" } ?: "—"
                Text(
                    text = voidText,
                    fontSize = cellTextSize,
                    color = if (col.auxiliary != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }

            // 纳音
            AlignedGridRow(label = "纳音", labelWidth = labelWidth, columns = columns, isSix = isSix) { col ->
                Text(
                    text = col.auxiliary?.sound ?: "—",
                    fontSize = soundTextSize,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    showSixPillars: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val ext = BaziTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = ext.luckTileBackground,
        border = BorderStroke(0.5.dp, ext.cardBorder),
    ) {
        Row(modifier = Modifier.padding(2.dp)) {
            ToggleOption(
                text = "四柱",
                selected = !showSixPillars,
                onClick = { if (showSixPillars) onToggle(false) },
            )
            ToggleOption(
                text = "含岁运",
                selected = showSixPillars,
                onClick = { if (!showSixPillars) onToggle(true) },
            )
        }
    }
}

@Composable
private fun ToggleOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun AlignedGridRow(
    label: String,
    labelWidth: Dp,
    columns: List<ChartColumnModel>,
    isSix: Boolean,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    cell: @Composable (ChartColumnModel) -> Unit,
) {
    val dividerColor = BaziTheme.extendedColors.hairlineDivider
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = verticalAlignment,
    ) {
        if (label.isEmpty()) {
            Spacer(modifier = Modifier.width(labelWidth))
        } else {
            Text(
                text = label,
                fontSize = if (isSix) 9.5.sp else 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(labelWidth),
            )
        }
        columns.forEachIndexed { idx, col ->
            if (isSix && idx == 2) {
                // 在「大运」与「年柱」之间插入细竖线区分岁运与原局。
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .width(0.75.dp)
                        .background(dividerColor),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                cell(col)
            }
        }
    }
}
