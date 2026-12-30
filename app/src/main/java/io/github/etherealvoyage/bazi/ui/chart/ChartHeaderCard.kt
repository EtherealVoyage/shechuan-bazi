package io.github.etherealvoyage.bazi.ui.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.etherealvoyage.bazi.R
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.JieSide
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.ui.ActiveChartMeta
import io.github.etherealvoyage.bazi.ui.DisplayMapper
import io.github.etherealvoyage.bazi.ui.theme.BaziPanelCard
import java.time.LocalDate

// 顶部浓缩为 3 行清爽命主头栏；第 1 行自然融入年柱生肖与当前虚岁，明细仍收进 ⓘ 浮层。
@Composable
fun ChartHeaderCard(
    chart: ChartResult,
    meta: ActiveChartMeta,
    modifier: Modifier = Modifier,
    currentYear: Int = remember { LocalDate.now().year },
) {
    var showDetailDialog by remember { mutableStateOf(false) }
    val time = chart.time
    val nameText = meta.name.ifBlank { "未命名" }
    val genderText = DisplayMapper.genderTitleLabel(chart.input.original.gender)
    val zodiacText = chart.auxiliary.yearZodiac.takeIf { it.isNotBlank() }?.let { "属$it" }
    val birthSolarYear = time.civilSolarTime.year
    val ageText = if (birthSolarYear <= currentYear) {
        val nominalAge = currentYear - chart.input.lunarDate.year + 1
        if (nominalAge >= 1) "${nominalAge}岁" else null
    } else {
        null
    }
    val placeText = meta.placeDisplay.ifBlank {
        chart.input.longitude?.let { "${it.stripTrailingZeros().toPlainString()}°" } ?: "直接真太阳时"
    }

    val line1 = buildString {
        append(
            listOfNotNull(nameText, genderText, zodiacText, ageText, placeText)
                .joinToString(" · "),
        )
        if (time.dstApplied) append("（已扣夏令时）")
    }

    val line2 = when (time.termBasis) {
        TermBasis.DIRECT_INPUT -> "真太阳 ${DisplayMapper.formatMinute(time.dayHourTime)}"
        TermBasis.LOCAL_TRUE_SOLAR, TermBasis.UTC8_ASTRONOMICAL_TERM -> {
            val solarCompact = DisplayMapper.formatTimeCompact(time.dayHourTime, time.civilSolarTime)
            "公历 ${DisplayMapper.formatMinute(time.civilSolarTime)} · 真太阳 $solarCompact"
        }
    }

    val prevJieText = formatShortJie(chart.calendar.solarTerms.previous, isPrevious = true)
    val nextJieText = formatShortJie(chart.calendar.solarTerms.next, isPrevious = false)
    val line3 = "农历 ${DisplayMapper.formatTraditionalLunar(chart.input.lunarDate)} · $prevJieText · $nextJieText"

    BaziPanelCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = line1,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = line2,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = line3,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { showDetailDialog = true }) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = "查看时间换算明细",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    if (showDetailDialog) {
        TimeDetailsDialog(
            chart = chart,
            onDismiss = { showDetailDialog = false },
        )
    }
}

@Composable
private fun TimeDetailsDialog(
    chart: ChartResult,
    onDismiss: () -> Unit,
) {
    val time = chart.time
    val isRegular = time.termBasis != TermBasis.DIRECT_INPUT

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("时间换算与节气明细") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ChartSummaryRow("原输入时间", DisplayMapper.formatOriginalInputTime(time))
                chart.input.longitude?.let { lon ->
                    ChartSummaryRow("出生地经度", "${lon.stripTrailingZeros().toPlainString()}°")
                }
                time.timeZoneId?.let { tzId ->
                    val offsetText = time.effectiveUtcOffsetSeconds?.let(DisplayMapper::formatUtcOffset) ?: ""
                    val tzDisplay = if (offsetText.isNotEmpty() && offsetText != tzId) "$tzId ($offsetText)" else tzId
                    ChartSummaryRow("时区", tzDisplay)
                }
                val dstText = when {
                    time.dstApplied && time.dstAutoDetected -> "已自动扣减（IANA 历史夏令时）"
                    time.dstApplied -> "已手动扣减 1 小时"
                    else -> "未扣减"
                }
                ChartSummaryRow("夏令时", dstText)
                time.standardTime?.let { std ->
                    ChartSummaryRow("当地标准时", DisplayMapper.formatMinute(std))
                }
                if (isRegular) {
                    ChartSummaryRow("经度差修正", DisplayMapper.formatOffsetDuration(time.longitudeCorrection))
                    ChartSummaryRow("均时差", DisplayMapper.formatOffsetDuration(time.equationOfTime))
                }
                ChartSummaryRow("真太阳时", DisplayMapper.formatSecond(time.dayHourTime))
                if (time.termBasis == TermBasis.UTC8_ASTRONOMICAL_TERM) {
                    ChartSummaryRow("对应东八区", DisplayMapper.formatSecond(time.termComparisonTime))
                }
                ChartSummaryRow("节气口径", DisplayMapper.termBasisLabel(time.termBasis))

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                ChartSummaryRow("前节", formatFullJie(chart.calendar.solarTerms.previous, isPrevious = true))
                ChartSummaryRow("后节", formatFullJie(chart.calendar.solarTerms.next, isPrevious = false))

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                ChartSummaryRow("子时流派", DisplayMapper.ziHourRuleLabel(chart.settings.ziHourRule))
                ChartSummaryRow("起运算法", DisplayMapper.fortuneStartMethodLabel(chart.settings.fortuneStartMethod))

                if (chart.input.warnings.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    chart.input.warnings.forEach { warning ->
                        Text(
                            text = "提示：${DisplayMapper.warningMessage(warning)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
    )
}

@Composable
internal fun ChartSummaryRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(78.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatShortJie(side: JieSide, isPrevious: Boolean): String = when (side) {
    JieSide.OutsideSupportedRange -> if (isPrevious) "前节超范围" else "后节超范围"
    is JieSide.Available -> {
        val name = DisplayMapper.jieTermLabel(side.term)
        if (isPrevious && side.distance.isZero) {
            "${name}当刻"
        } else {
            val d = DisplayMapper.formatTermDistance(side.displayDistance)
            if (isPrevious) "${name}后$d" else "${name}前$d"
        }
    }
}

private fun formatFullJie(side: JieSide, isPrevious: Boolean): String = when (side) {
    JieSide.OutsideSupportedRange -> "超出支持范围"
    is JieSide.Available -> {
        val name = DisplayMapper.jieTermLabel(side.term)
        val moment = DisplayMapper.formatSecond(side.time)
        val dist = when {
            isPrevious && side.distance.isZero -> "交节当刻"
            isPrevious -> "后${DisplayMapper.formatTermDistance(side.displayDistance)}"
            else -> "前${DisplayMapper.formatTermDistance(side.displayDistance)}"
        }
        "$name $moment（$dist）"
    }
}
