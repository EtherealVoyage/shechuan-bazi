package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FlowYear
import io.github.etherealvoyage.bazi.core.model.FortuneOverlay
import io.github.etherealvoyage.bazi.core.model.FourPillars

// 实时计算选中大运/流年的六柱快照、十二节气流月及岁运引动关系，不改变 BaziEngine 既有接口。
class FortuneOverlayCalculator {
    private val calendar = TymeCalendarAdapter()

    fun analyze(
        natalPillars: FourPillars,
        decadePillar: String?,
        flowYear: FlowYear.Available?,
    ): FortuneOverlay {
        val dayMasterStem = natalPillars.day.first().toString()
        val decadeSnapshot = decadePillar?.let { calendar.pillarSnapshot(dayMasterStem, it) }
        val flowYearSnapshot = flowYear?.let { calendar.pillarSnapshot(dayMasterStem, it.pillar) }
        val flowMonths = flowYear?.let { calendar.flowMonths(dayMasterStem, it.year) }.orEmpty()
        val luckRelations = PillarRelations.findDynamic(
            natal = natalPillars,
            decadePillar = decadePillar,
            flowYearPillar = flowYear?.pillar,
            calendar = calendar,
        )
        return FortuneOverlay(
            decade = decadeSnapshot,
            flowYear = flowYearSnapshot,
            flowMonths = flowMonths,
            luckRelations = luckRelations,
        )
    }
}
