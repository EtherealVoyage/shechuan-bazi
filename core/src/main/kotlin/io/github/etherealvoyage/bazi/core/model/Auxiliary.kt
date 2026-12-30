package io.github.etherealvoyage.bazi.core.model

enum class LifeStage {
    BIRTH, BATH, CROWN, OFFICE, PEAK, DECLINE, SICKNESS, DEATH, TOMB, EXTINCTION, FETUS, NURTURE,
}

// 两种长生都查本柱地支。dayMasterStage 用日干查，selfStage 用本柱天干查，表示该柱自坐；voidBranches 为本柱自身旬空。
data class PillarAuxiliary(
    val sound: String,
    val dayMasterStage: LifeStage,
    val selfStage: LifeStage,
    val voidBranches: VoidBranches,
)

data class VoidBranches(val first: String, val second: String)

data class AuxiliaryCalculation(
    val year: PillarAuxiliary,
    val month: PillarAuxiliary,
    val day: PillarAuxiliary,
    val hour: PillarAuxiliary,
    val dayVoidBranches: VoidBranches,
    val fetalOrigin: String,
    val ownSign: String,
    val bodySign: String,
    val fetalOriginSound: String = "",
    val fetalBreath: String = "",
    val fetalBreathSound: String = "",
    val ownSignSound: String = "",
    val bodySignSound: String = "",
    // 严格取八字年柱地支生肖（立春换年口径）。
    val yearZodiac: String = "",
)

sealed interface AuxiliaryOutcome {
    data class Valid(
        val input: NormalizedBirthInput,
        val time: TimeContext,
        val calendar: FourPillarsCalculation,
        val auxiliary: AuxiliaryCalculation,
    ) : AuxiliaryOutcome

    data class Invalid(val issues: List<InputIssue>) : AuxiliaryOutcome
}
