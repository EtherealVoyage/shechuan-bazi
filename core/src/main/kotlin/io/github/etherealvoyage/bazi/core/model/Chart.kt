package io.github.etherealvoyage.bazi.core.model

import java.math.BigDecimal

// 算法设置快照：每次计算复制一份，结果里原样带回，界面标题从结果读，不从正在变化的控件读。
data class CalculationSettings(
    val ziHourRule: ZiHourRule = ZiHourRule.NEXT_DAY_AT_23,
    val fortuneStartMethod: FortuneStartMethod = FortuneStartMethod.TRADITIONAL_SECONDS,
)

data class CalculationRequest(
    val input: BirthInput,
    // 县级地点由 app 先解析成经度再传入；手输经度和直接真太阳时模式留空。
    val resolvedCountyLongitude: BigDecimal?,
    val settings: CalculationSettings,
    // 需要的大运末序号（含），首批 9 即 10 步。
    val fortunesThroughIndex: Int = 9,
)

data class ChartResult(
    val input: NormalizedBirthInput,
    // 时间依据：原输入、标准时、真太阳时、节气比较时刻和日时时刻、经度差与均时差、是否扣了夏令时。
    val time: TimeContext,
    val settings: CalculationSettings,
    val calendar: FourPillarsCalculation,
    val analysis: PillarAnalysis,
    val auxiliary: AuxiliaryCalculation,
    val fortuneStart: FortuneStartCalculation,
    // 缺少起运目标节时为空。
    val luck: LuckCycles?,
    val relations: List<PillarRelation>,
)

sealed interface CalculationOutcome {
    data class Success(val chart: ChartResult) : CalculationOutcome
    data class Invalid(val issues: List<InputIssue>) : CalculationOutcome
}
