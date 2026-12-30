package io.github.etherealvoyage.bazi.core.model

// DECADE/FLOW_YEAR 必须追加在末尾，保持 YEAR=0..HOUR=3 的既有 ordinal 不变。
enum class PillarPosition { YEAR, MONTH, DAY, HOUR, DECADE, FLOW_YEAR }

// 2026-12-30 扩充：只列客观字面关系与柱位，不判吉凶强弱，也不写“已合化”；不做拱合与暗合。
enum class RelationRule {
    // 整柱岁运关系（仅岁运作用域启用）
    SUI_YUN_BING_LIN,
    FU_YIN,
    TIAN_KE_DI_CHONG,
    // 天干关系
    STEM_FIVE_COMBINATION,
    STEM_CLASH,
    // 地支关系
    BRANCH_SIX_COMBINATION,
    BRANCH_THREE_DIRECTIONAL,
    BRANCH_THREE_COMBINATION,
    BRANCH_HALF_COMBINATION,
    BRANCH_CLASH,
    BRANCH_HARM,
    // 子卯相刑，以及寅巳申、丑戌未两组中任意两字的相刑。
    BRANCH_PUNISHMENT,
    // 寅巳申或丑戌未三字分别落在三个不同柱位才算三刑齐全。
    BRANCH_THREE_PUNISHMENT,
    BRANCH_SELF_PUNISHMENT,
    // 只列子酉、卯午、辰丑、未戌、寅亥、巳申六组。
    BRANCH_BREAK,
}

data class PillarRelation(
    val rule: RelationRule,
    // 参与的柱位，按年月日时运岁顺序。
    val positions: List<PillarPosition>,
    // 参与的字（整柱关系存放整柱干支），与 positions 一一对应。
    val characters: List<String>,
)
