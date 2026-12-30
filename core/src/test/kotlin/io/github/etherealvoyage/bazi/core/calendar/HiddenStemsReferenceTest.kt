package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.HiddenStem
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(Parameterized::class)
class HiddenStemsReferenceTest(private val cycle: String, private val slots: String) {
    @Test
    fun allBranchesKeepTheLibrarySlotsAndRelativeTenGods() {
        val analysis = TymeCalendarAdapter().pillarAnalysis(FourPillars(cycle, cycle, "甲子", cycle))
        val details = listOf(analysis.year, analysis.month, analysis.hour)
        for (detail in details) {
            val actual = detail.hiddenStems
            // 本气、中气、余气各占一格，短横线占住空格，防止把余气误当成中气。
            fun expected(index: Int): HiddenStem? = slots[index].takeUnless { it == '-' }?.let {
                HiddenStem(it.toString(), TenGodReference.of('甲', it))
            }
            assertEquals(expected(0), actual.main, SOURCE)
            assertEquals(expected(1), actual.middle, SOURCE)
            assertEquals(expected(2), actual.residual, SOURCE)
        }
    }

    companion object {
        private const val SOURCE = "tyme4j1.5.4本/中/余槽位契约；藏干成员与维基百科八字命学oldid54450124表独立核对，未用该表证明中余分类"

        @JvmStatic
        @Parameterized.Parameters(name = "{0}藏{1}")
        fun cases(): List<Array<String>> = listOf(
            arrayOf("甲子", "癸--"), arrayOf("乙丑", "己癸辛"),
            arrayOf("丙寅", "甲丙戊"), arrayOf("丁卯", "乙--"),
            arrayOf("戊辰", "戊乙癸"), arrayOf("己巳", "丙庚戊"),
            arrayOf("庚午", "丁己-"), arrayOf("辛未", "己丁乙"),
            arrayOf("壬申", "庚壬戊"), arrayOf("癸酉", "辛--"),
            arrayOf("甲戌", "戊辛丁"), arrayOf("乙亥", "壬甲-"),
        )
    }
}
