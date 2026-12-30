package io.github.etherealvoyage.bazi.ui.chart

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.FlowMonth
import io.github.etherealvoyage.bazi.core.model.FlowYear
import io.github.etherealvoyage.bazi.core.model.FortuneOverlay
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.ui.DisplayMapper
import io.github.etherealvoyage.bazi.ui.LUCK_BEFORE_START_INDEX
import io.github.etherealvoyage.bazi.ui.theme.BaziPanelCard
import io.github.etherealvoyage.bazi.ui.theme.BaziTheme
import java.time.LocalDateTime

// 大运 / 流年 / 十二节气流月联动区：双十神窄格、点选流年联动主表关系、交运规律与一键回「今」。
@Composable
fun LuckSectionCard(
    chart: ChartResult,
    fortuneOverlay: FortuneOverlay?,
    selectedLuckIndex: Int,
    selectedFlowYear: Int?,
    canJumpToToday: Boolean,
    jumpToTodayTrigger: Long,
    isLoading: Boolean,
    onSelectLuckStep: (Int) -> Unit,
    onSelectFlowYear: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onLoadMoreFortunes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = remember { LocalDateTime.now() }
    val currentYear = now.year
    val fortuneStart = chart.fortuneStart
    val luck = chart.luck
    var showFlowMonths by remember { mutableStateOf(true) }

    val ext = BaziTheme.extendedColors
    BaziPanelCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 起运摘要行 + 右侧紧凑「今」按钮
            val summaryText = when (val value = fortuneStart.value) {
                is FortuneStartValue.Available -> {
                    val dir = DisplayMapper.fortuneDirectionLabel(fortuneStart.direction)
                    val interval = DisplayMapper.formatFortuneStartInterval(value.interval)
                    val startDate = DisplayMapper.formatDateOnly(value.startTime)
                    "大运 · $dir · $interval（$startDate 起运）"
                }
                FortuneStartValue.MissingTargetJie -> "大运 · 缺少目标节气"
                is FortuneStartValue.StartOutsideSupportedRange -> {
                    val startDate = DisplayMapper.formatDateOnly(value.startTime)
                    "大运 · $startDate 起运（超出支持范围）"
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (canJumpToToday) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(
                                role = androidx.compose.ui.semantics.Role.Button,
                                onClickLabel = "回到今年",
                                onClick = onJumpToToday,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.size(30.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "今",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // 传统交运规律
            val transitionRule = (fortuneStart.value as? FortuneStartValue.Available)?.transitionRule
            if (transitionRule != null) {
                Text(
                    text = DisplayMapper.formatFortuneTransition(transitionRule),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (luck != null) {
                val effectiveIndex = if (
                    selectedLuckIndex == LUCK_BEFORE_START_INDEX ||
                    selectedLuckIndex !in luck.decades.indices
                ) {
                    LUCK_BEFORE_START_INDEX
                } else {
                    selectedLuckIndex
                }

                val decadeListState = rememberLazyListState()
                LaunchedEffect(chart.calendar.pillars, effectiveIndex, jumpToTodayTrigger) {
                    val targetPos = if (effectiveIndex == LUCK_BEFORE_START_INDEX) 0 else effectiveIndex + 1
                    decadeListState.animateScrollToItem((targetPos - 1).coerceAtLeast(0))
                }

                LazyRow(
                    state = decadeListState,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "before_start") {
                        val range = if (luck.beforeStart.isNotEmpty()) {
                            val first = luck.beforeStart.first().year
                            val last = luck.beforeStart.last().year
                            if (first == last) "$first" else "$first–$last"
                        } else {
                            "同年"
                        }
                        LuckColumnBox(
                            topLine = "起运前",
                            stem = "运",
                            branch = "前",
                            stemTenGod = null,
                            branchTenGod = null,
                            bottomLine = range,
                            selected = effectiveIndex == LUCK_BEFORE_START_INDEX,
                            isCurrent = luck.beforeStart.any { it.year == currentYear },
                            onClick = { onSelectLuckStep(LUCK_BEFORE_START_INDEX) },
                        )
                    }

                    items(
                        items = luck.decades,
                        key = { "decade_${it.index}" },
                    ) { decade ->
                        val isCurrentDecade = decade.years.any { it.year == currentYear }
                        LuckColumnBox(
                            topLine = "${decade.startAge}岁",
                            stem = decade.pillar.firstOrNull()?.toString() ?: "",
                            branch = decade.pillar.getOrNull(1)?.toString() ?: "",
                            stemTenGod = decade.stemTenGod,
                            branchTenGod = decade.branchTenGod,
                            bottomLine = "${decade.startYear}",
                            selected = effectiveIndex == decade.index,
                            isCurrent = isCurrentDecade,
                            onClick = { onSelectLuckStep(decade.index) },
                        )
                    }

                    if (luck.hasMore) {
                        item(key = "load_more") {
                            OutlinedButton(
                                onClick = onLoadMoreFortunes,
                                enabled = !isLoading,
                            ) {
                                Text("更多大运")
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)

                val flowYears = if (effectiveIndex == LUCK_BEFORE_START_INDEX) {
                    luck.beforeStart
                } else {
                    luck.decades[effectiveIndex].years
                }
                val flowTitle = if (effectiveIndex == LUCK_BEFORE_START_INDEX) {
                    "流年（起运前）"
                } else {
                    "流年（${luck.decades[effectiveIndex].pillar}大运）"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = flowTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "公历年 · 春节后虚岁",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (flowYears.isEmpty()) {
                    Text(
                        text = "出生与起运在同一年，无单独起运前年段",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val flowListState = rememberLazyListState()
                    val selectedYearPos = flowYears.indexOfFirst { it.year == selectedFlowYear }
                    val currentYearPos = flowYears.indexOfFirst { it.year == currentYear }
                    LaunchedEffect(effectiveIndex, flowYears.firstOrNull()?.year, selectedFlowYear, jumpToTodayTrigger) {
                        val pos = when {
                            selectedYearPos >= 0 -> selectedYearPos
                            currentYearPos >= 0 -> currentYearPos
                            else -> 0
                        }
                        flowListState.animateScrollToItem((pos - 1).coerceAtLeast(0))
                    }
                    LazyRow(
                        state = flowListState,
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(items = flowYears, key = { "fy_${it.year}" }) { fy ->
                            FlowYearBox(
                                flowYear = fy,
                                selected = fy is FlowYear.Available && fy.year == selectedFlowYear,
                                isCurrent = fy.year == currentYear,
                                onClick = {
                                    if (fy is FlowYear.Available) onSelectFlowYear(fy.year)
                                },
                            )
                        }
                    }
                }

                // 十二节气流月横向滑框（联动当前选中流年）
                val flowMonths = fortuneOverlay?.flowMonths.orEmpty()
                if (flowMonths.isNotEmpty() && selectedFlowYear != null) {
                    HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "流月（${selectedFlowYear}年 · 十二节气）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            onClick = { showFlowMonths = !showFlowMonths },
                            shape = RoundedCornerShape(6.dp),
                            color = ext.luckTileBackground,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Text(
                                text = if (showFlowMonths) "收起" else "展开",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (showFlowMonths) {
                        val monthListState = rememberLazyListState()
                        val currentMonthIdx = flowMonths.indexOfFirst { fm ->
                            !now.isBefore(fm.termTime) && now.isBefore(fm.nextTermTime)
                        }
                        LaunchedEffect(selectedFlowYear, currentMonthIdx, jumpToTodayTrigger) {
                            if (currentMonthIdx >= 0) {
                                monthListState.animateScrollToItem((currentMonthIdx - 1).coerceAtLeast(0))
                            } else {
                                monthListState.scrollToItem(0)
                            }
                        }
                        LazyRow(
                            state = monthListState,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(items = flowMonths, key = { "fm_${selectedFlowYear}_${it.indexInYear}" }) { fm ->
                                FlowMonthBox(
                                    flowMonth = fm,
                                    isCurrent = !now.isBefore(fm.termTime) && now.isBefore(fm.nextTermTime),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LuckColumnBox(
    topLine: String,
    stem: String,
    branch: String,
    stemTenGod: TenGod?,
    branchTenGod: TenGod?,
    bottomLine: String,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val ext = BaziTheme.extendedColors
    val containerColor = when {
        selected -> ext.luckTileSelectedBackground
        isCurrent -> ext.luckTileCurrentBackground
        else -> ext.luckTileBackground
    }
    val contentColor = MaterialTheme.colorScheme.onSurface
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    val border = when {
        selected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isCurrent -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
        else -> BorderStroke(0.5.dp, ext.cardBorder)
    }

    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 56.dp)
                .padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = topLine,
                fontSize = 10.sp,
                color = if (selected || isCurrent) contentColor else secondaryColor,
                maxLines = 1,
                softWrap = false,
            )
            DualGlyphRow(
                glyph = stem,
                tenGod = stemTenGod,
                bold = selected || isCurrent,
                fallbackColor = contentColor,
                tenGodColor = secondaryColor,
            )
            DualGlyphRow(
                glyph = branch,
                tenGod = branchTenGod,
                bold = selected || isCurrent,
                fallbackColor = contentColor,
                tenGodColor = secondaryColor,
            )
            Text(
                text = bottomLine,
                fontSize = 10.sp,
                color = if (selected || isCurrent) contentColor else secondaryColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun FlowYearBox(
    flowYear: FlowYear,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val ext = BaziTheme.extendedColors
    val containerColor = when {
        selected -> ext.luckTileSelectedBackground
        isCurrent -> ext.luckTileCurrentBackground
        else -> ext.luckTileBackground
    }
    val contentColor = MaterialTheme.colorScheme.onSurface
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    val border = when {
        selected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isCurrent -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
        else -> BorderStroke(0.5.dp, ext.cardBorder)
    }

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .widthIn(min = 52.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            when (flowYear) {
                is FlowYear.Available -> {
                    val stemChar = flowYear.pillar.firstOrNull()?.toString() ?: ""
                    val branchChar = flowYear.pillar.getOrNull(1)?.toString() ?: ""
                    DualGlyphRow(
                        glyph = stemChar,
                        tenGod = flowYear.stemTenGod,
                        bold = selected || isCurrent,
                        fallbackColor = contentColor,
                        tenGodColor = secondaryColor,
                        glyphSize = 15,
                    )
                    DualGlyphRow(
                        glyph = branchChar,
                        tenGod = flowYear.branchTenGod,
                        bold = selected || isCurrent,
                        fallbackColor = contentColor,
                        tenGodColor = secondaryColor,
                        glyphSize = 15,
                    )
                }
                is FlowYear.OutsideSupportedRange -> {
                    Text(
                        text = "超界",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(text = "—", fontSize = 15.sp, color = secondaryColor)
                }
            }
            Text(
                text = "${flowYear.year}",
                fontSize = 10.5.sp,
                fontWeight = if (selected || isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "${flowYear.age}岁",
                fontSize = 10.sp,
                color = secondaryColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }

    if (flowYear is FlowYear.Available) {
        Surface(
            selected = selected,
            onClick = onClick,
            shape = RoundedCornerShape(8.dp),
            color = containerColor,
            contentColor = contentColor,
            border = border,
            content = content,
        )
    } else {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = containerColor,
            contentColor = contentColor,
            border = border,
            content = content,
        )
    }
}

@Composable
private fun FlowMonthBox(
    flowMonth: FlowMonth,
    isCurrent: Boolean,
) {
    val ext = BaziTheme.extendedColors
    val containerColor = if (isCurrent) ext.luckTileSelectedBackground else ext.luckTileBackground
    val contentColor = MaterialTheme.colorScheme.onSurface
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (isCurrent) {
        BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(0.5.dp, ext.cardBorder)
    }
    val dateLabel = "${flowMonth.termDate.monthValue}/${flowMonth.termDate.dayOfMonth}"

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 50.dp)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = DisplayMapper.jieTermLabel(flowMonth.term),
                fontSize = 10.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = dateLabel,
                fontSize = 9.5.sp,
                color = secondaryColor,
                maxLines = 1,
                softWrap = false,
            )
            DualGlyphRow(
                glyph = flowMonth.pillar.firstOrNull()?.toString() ?: "",
                tenGod = flowMonth.stemTenGod,
                bold = isCurrent,
                fallbackColor = contentColor,
                tenGodColor = secondaryColor,
                glyphSize = 14,
            )
            DualGlyphRow(
                glyph = flowMonth.pillar.getOrNull(1)?.toString() ?: "",
                tenGod = flowMonth.branchTenGod,
                bold = isCurrent,
                fallbackColor = contentColor,
                tenGodColor = secondaryColor,
                glyphSize = 14,
            )
        }
    }
}

@Composable
private fun DualGlyphRow(
    glyph: String,
    tenGod: TenGod?,
    bold: Boolean,
    fallbackColor: androidx.compose.ui.graphics.Color,
    tenGodColor: androidx.compose.ui.graphics.Color,
    glyphSize: Int = 17,
) {
    val wuXing = BaziTheme.extendedColors.wuXing
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = glyph,
            fontSize = glyphSize.sp,
            lineHeight = (glyphSize + 2).sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = wuXing.colorForChar(glyph.firstOrNull(), fallbackColor),
            maxLines = 1,
            softWrap = false,
        )
        if (tenGod != null) {
            Text(
                text = DisplayMapper.tenGodShortLabel(tenGod),
                fontSize = 9.5.sp,
                color = tenGodColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
