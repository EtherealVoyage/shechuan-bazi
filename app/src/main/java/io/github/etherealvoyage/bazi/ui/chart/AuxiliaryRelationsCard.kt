package io.github.etherealvoyage.bazi.ui.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.FortuneOverlay
import io.github.etherealvoyage.bazi.core.model.PillarRelation
import io.github.etherealvoyage.bazi.core.model.RelationRule
import io.github.etherealvoyage.bazi.ui.DisplayMapper
import io.github.etherealvoyage.bazi.ui.theme.BaziPanelCard
import io.github.etherealvoyage.bazi.ui.theme.BaziTheme

// 底栏：四宫位（胎元·胎息·命宫·身宫）附纳音，下方干支关系拆分为「原局」与「岁运」两组短标签。
@Composable
fun AuxiliaryRelationsCard(
    chart: ChartResult,
    fortuneOverlay: FortuneOverlay?,
    modifier: Modifier = Modifier,
) {
    val aux = chart.auxiliary
    val ext = BaziTheme.extendedColors

    BaziPanelCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                PalaceChip("胎元", aux.fetalOrigin, aux.fetalOriginSound, Modifier.weight(1f))
                PalaceChip("胎息", aux.fetalBreath.ifBlank { "—" }, aux.fetalBreathSound, Modifier.weight(1f))
                PalaceChip("命宫", aux.ownSign, aux.ownSignSound, Modifier.weight(1f))
                PalaceChip("身宫", aux.bodySign, aux.bodySignSound, Modifier.weight(1f))
            }

            HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)

            RelationGroupRow(
                groupLabel = "原局",
                relations = chart.relations,
            )

            RelationGroupRow(
                groupLabel = "岁运",
                relations = fortuneOverlay?.luckRelations.orEmpty(),
            )
        }
    }
}

@Composable
private fun PalaceChip(
    label: String,
    value: String,
    sound: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
        )
        if (sound.isNotBlank()) {
            Text(
                text = sound,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RelationGroupRow(
    groupLabel: String,
    relations: List<PillarRelation>,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = groupLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(34.dp)
                .padding(top = 4.dp),
        )
        if (relations.isEmpty()) {
            Text(
                text = "无",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                relations.forEach { relation ->
                    val isKeyWholePillar = relation.rule == RelationRule.SUI_YUN_BING_LIN ||
                        relation.rule == RelationRule.FU_YIN ||
                        relation.rule == RelationRule.TIAN_KE_DI_CHONG
                    val container = if (isKeyWholePillar) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                    val content = if (isKeyWholePillar) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = container,
                        contentColor = content,
                    ) {
                        Text(
                            text = DisplayMapper.formatRelationChip(relation),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isKeyWholePillar) FontWeight.Medium else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
