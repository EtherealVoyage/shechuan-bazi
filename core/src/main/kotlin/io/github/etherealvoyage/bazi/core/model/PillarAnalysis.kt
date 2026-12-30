package io.github.etherealvoyage.bazi.core.model

// 适配器按历法库返回的十神序号取值，调整枚举顺序会改变盘面上的十神。
enum class TenGod {
    PEER, ROB_WEALTH, EATING_GOD, HURTING_OFFICER, INDIRECT_WEALTH,
    DIRECT_WEALTH, SEVEN_KILLINGS, DIRECT_OFFICER, INDIRECT_RESOURCE, DIRECT_RESOURCE,
}

data class HiddenStem(val stem: String, val tenGod: TenGod)

data class HiddenStems(val main: HiddenStem, val middle: HiddenStem?, val residual: HiddenStem?)

// 日柱天干本身就是日主，stemTenGod 留空供盘面标“日主”。日支的藏干仍逐个标十神。
data class PillarDetail(val stemTenGod: TenGod?, val hiddenStems: HiddenStems)

data class PillarAnalysis(
    val dayMaster: String,
    val year: PillarDetail,
    val month: PillarDetail,
    val day: PillarDetail,
    val hour: PillarDetail,
)

sealed interface PillarAnalysisOutcome {
    data class Valid(
        val input: NormalizedBirthInput,
        val time: TimeContext,
        val calendar: FourPillarsCalculation,
        val analysis: PillarAnalysis,
    ) : PillarAnalysisOutcome

    data class Invalid(val issues: List<InputIssue>) : PillarAnalysisOutcome
}
