package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.TenGod
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal object TenGodReference {
    const val SOURCE = "维基百科《八字命学》十星宿表：同我/我生/我克/克我/生我及阴阳；按五行关系独立推导，未调用tyme4j"
    const val STEMS = "甲乙丙丁戊己庚辛壬癸"

    fun of(dayMaster: Char, other: Char): TenGod {
        val masterIndex = STEMS.indexOf(dayMaster)
        val otherIndex = STEMS.indexOf(other)
        val samePolarity = masterIndex % 2 == otherIndex % 2
        return when (Math.floorMod(otherIndex / 2 - masterIndex / 2, 5)) {
            0 -> if (samePolarity) TenGod.PEER else TenGod.ROB_WEALTH
            1 -> if (samePolarity) TenGod.EATING_GOD else TenGod.HURTING_OFFICER
            2 -> if (samePolarity) TenGod.INDIRECT_WEALTH else TenGod.DIRECT_WEALTH
            3 -> if (samePolarity) TenGod.SEVEN_KILLINGS else TenGod.DIRECT_OFFICER
            else -> if (samePolarity) TenGod.INDIRECT_RESOURCE else TenGod.DIRECT_RESOURCE
        }
    }

    fun cycle(stem: Char): String = "$stem${if (STEMS.indexOf(stem) % 2 == 0) '子' else '丑'}"
}

@RunWith(Parameterized::class)
class PillarAnalysisReferenceTest(private val dayMaster: Char, private val other: Char) {
    @Test
    fun allStemPairsUseTheFinalDayMaster() {
        val analysis = TymeCalendarAdapter().pillarAnalysis(
            FourPillars(TenGodReference.cycle(other), TenGodReference.cycle(other),
                TenGodReference.cycle(dayMaster), TenGodReference.cycle(other)),
        )
        val expected = TenGodReference.of(dayMaster, other)
        assertEquals(dayMaster.toString(), analysis.dayMaster, TenGodReference.SOURCE)
        assertEquals(expected, analysis.year.stemTenGod, TenGodReference.SOURCE)
        assertEquals(expected, analysis.month.stemTenGod, TenGodReference.SOURCE)
        assertEquals(expected, analysis.hour.stemTenGod, TenGodReference.SOURCE)
        assertNull(analysis.day.stemTenGod)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "日主{0}看{1}")
        fun cases(): List<Array<Char>> = TenGodReference.STEMS.flatMap { master ->
            TenGodReference.STEMS.map { other -> arrayOf(master, other) }
        }
    }
}
