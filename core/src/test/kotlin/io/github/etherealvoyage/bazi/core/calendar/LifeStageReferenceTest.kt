package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.LifeStage
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(Parameterized::class)
class LifeStageReferenceTest(private val masterIndex: Int, private val branchIndex: Int) {
    @Test
    fun tenMastersAcrossTwelveBranchesFollowTheirOwnDirection() {
        val birthBranch = listOf(11, 6, 2, 9, 2, 9, 5, 0, 8, 3)[masterIndex]
        val stage = if (masterIndex % 2 == 0) Math.floorMod(branchIndex - birthBranch, 12)
            else Math.floorMod(birthBranch - branchIndex, 12)
        val stages = listOf(
            LifeStage.BIRTH, LifeStage.BATH, LifeStage.CROWN, LifeStage.OFFICE,
            LifeStage.PEAK, LifeStage.DECLINE, LifeStage.SICKNESS, LifeStage.DEATH,
            LifeStage.TOMB, LifeStage.EXTINCTION, LifeStage.FETUS, LifeStage.NURTURE,
        )
        val result = TymeCalendarAdapter().auxiliary(
            FourPillars(AuxiliaryReference.cycleForBranch(branchIndex), "丙寅",
                AuxiliaryReference.cycle(masterIndex), "丁卯"),
        )
        assertEquals(stages[stage], result.year.dayMasterStage, SOURCE)
        val ownMaster = branchIndex % 2
        val ownBirth = if (ownMaster == 0) 11 else 6
        val ownStage = if (ownMaster == 0) Math.floorMod(branchIndex - ownBirth, 12)
            else Math.floorMod(ownBirth - branchIndex, 12)
        assertEquals(stages[ownStage], result.year.selfStage, SOURCE)
    }

    companion object {
        private const val SOURCE = "Clarify十二长生阳顺阴逆表：甲亥乙午丙寅丁酉戊寅己酉庚巳辛子壬申癸卯；从起点独立顺逆计数"

        @JvmStatic
        @Parameterized.Parameters(name = "日干序号{0}看支序号{1}")
        fun cases(): List<Array<Int>> = (0 until 10).flatMap { master ->
            (0 until 12).map { branch -> arrayOf(master, branch) }
        }
    }
}
