package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillars
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(Parameterized::class)
class PalacesReferenceTest(private val monthBranch: Int) {
    @Test
    fun fetalOriginAndPalacesFollowMonthHourAndYearStem() {
        val monthCycle = AuxiliaryReference.cycleForBranch(monthBranch)
        val lunarMonthNumber = Math.floorMod(monthBranch - 2, 12) + 1
        for (yearStemIndex in 0 until 10) {
            for (hourBranch in 0 until 12) {
                val result = TymeCalendarAdapter().auxiliary(
                    FourPillars(AuxiliaryReference.cycle(yearStemIndex), monthCycle, "甲子",
                        AuxiliaryReference.cycleForBranch(hourBranch)),
                )
                val fetalStem = AuxiliaryReference.STEMS[(AuxiliaryReference.STEMS.indexOf(monthCycle.first()) + 1) % 10]
                val fetalBranch = AuxiliaryReference.BRANCHES[(monthBranch + 3) % 12]
                assertEquals("$fetalStem$fetalBranch", result.fetalOrigin, FETAL_SOURCE)
                val ownBase = Math.floorMod(-(lunarMonthNumber - 1), 12)
                val ownBranch = Math.floorMod(ownBase + 3 - hourBranch, 12)
                val bodyBase = lunarMonthNumber - 1
                val bodyBranch = Math.floorMod(bodyBase - (9 - hourBranch), 12)
                val yearStem = AuxiliaryReference.STEMS[yearStemIndex]
                assertEquals(AuxiliaryReference.yearMonthCycle(yearStem, ownBranch), result.ownSign, OWN_SOURCE)
                assertEquals(AuxiliaryReference.yearMonthCycle(yearStem, bodyBranch), result.bodySign, BODY_SOURCE)
            }
        }
    }

    companion object {
        private const val FETAL_SOURCE = "维基百科盲派命理胎元：月干进一位、月支进三位；只核算法，不取预测论述"
        private const val OWN_SOURCE = "三命通会卷二论坐命官：子起正月逆数生月，所生时加月位顺行逢卯；HKO五虎遁起干"
        private const val BODY_SOURCE = "搜狐三宝易学堂2021-03-15如何推算身宫：子起正月顺数生月，生时加月位逆数逢酉；HKO五虎遁起干"

        @JvmStatic
        @Parameterized.Parameters(name = "月支序号{0}")
        fun cases(): List<Array<Int>> = (0 until 12).map { arrayOf(it) }
    }
}
