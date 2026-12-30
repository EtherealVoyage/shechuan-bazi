package io.github.etherealvoyage.bazi.core.model

import java.time.LocalDate
import java.time.LocalDateTime

// 流年按公历年列；年龄为该年春节后虚岁：流年年份−出生农历年+1（2026-11-20 Warren确认组合）。
sealed interface FlowYear {
    val year: Int
    val age: Int

    data class Available(
        override val year: Int,
        override val age: Int,
        val pillar: String,
        val stemTenGod: TenGod,
        val branchTenGod: TenGod,
    ) : FlowYear

    // 超出支持范围（1600–2200）只留年份和虚岁，不生成干支或十神。
    data class OutsideSupportedRange(override val year: Int, override val age: Int) : FlowYear
}

// startYear 和 endYear 按立春划年，years 按公历列出。若起运落在元旦与立春之间，两者的首年会相差一年。
data class LuckDecade(
    val index: Int,
    val pillar: String,
    val startAge: Int,
    val endAge: Int,
    val startYear: Int,
    val endYear: Int,
    val years: List<FlowYear>,
    val stemTenGod: TenGod,
    val branchTenGod: TenGod,
)

data class LuckCycles(
    // 出生到实际起运公历年前单列“起运前”；大运标签为立春年，不能用它切分公历流年。
    val birthTime: LocalDateTime,
    val startTime: LocalDateTime,
    val beforeStart: List<FlowYear>,
    val decades: List<LuckDecade>,
    val requestedThroughIndex: Int,
    // 实际给出的最后一步序号；起运本身已超出支持范围时没有任何大运，为 -1。
    val actualThroughIndex: Int,
    // 下一步大运的起始年份仍在支持范围内才为 true，范围外的步数不虚构。
    val hasMore: Boolean,
)

// 单柱完整快照（供六柱主表中的大运、流年列与原局四柱同表对齐展示）。
data class PillarColumnSnapshot(
    val pillar: String,
    val detail: PillarDetail,
    val auxiliary: PillarAuxiliary,
)

// 十二节气流月（从立春寅月至次年初小寒丑月）。
data class FlowMonth(
    val indexInYear: Int,
    val term: JieTerm,
    val termDate: LocalDate,
    val termTime: LocalDateTime,
    val nextTermTime: LocalDateTime,
    val pillar: String,
    val stemTenGod: TenGod,
    val branchTenGod: TenGod,
)

// 实时联动的岁运快照：不存入存档文件，仅随当前选中的大运与流年动态重算。
data class FortuneOverlay(
    val decade: PillarColumnSnapshot?,
    val flowYear: PillarColumnSnapshot?,
    val flowMonths: List<FlowMonth>,
    val luckRelations: List<PillarRelation>,
)
