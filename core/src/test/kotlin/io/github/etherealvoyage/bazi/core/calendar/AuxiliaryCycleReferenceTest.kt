package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.VoidBranches
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals

internal object AuxiliaryReference {
    const val STEMS = "甲乙丙丁戊己庚辛壬癸"
    const val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"
    const val SOURCE = "三命通会卷一六十甲子纳音；Clarify空亡六旬表；甲子顺序独立查表"
    val sounds = listOf(
        "海中金", "炉中火", "大林木", "路旁土", "剑锋金", "山头火", "涧下水", "城头土", "白蜡金", "杨柳木",
        "泉中水", "屋上土", "霹雳火", "松柏木", "长流水", "沙中金", "山下火", "平地木", "壁上土", "金箔金",
        "覆灯火", "天河水", "大驿土", "钗钏金", "桑柘木", "大溪水", "沙中土", "天上火", "石榴木", "大海水",
    )

    fun cycle(index: Int): String = "${STEMS[Math.floorMod(index, 10)]}${BRANCHES[Math.floorMod(index, 12)]}"

    fun cycleForBranch(index: Int): String = "${if (index % 2 == 0) '甲' else '乙'}${BRANCHES[index]}"

    fun yearMonthCycle(yearStem: Char, branchIndex: Int): String {
        val firstMonthStem = (STEMS.indexOf(yearStem) % 5 * 2 + 2) % 10
        val monthsFromTiger = Math.floorMod(branchIndex - 2, 12)
        return "${STEMS[(firstMonthStem + monthsFromTiger) % 10]}${BRANCHES[branchIndex]}"
    }
}

@RunWith(Parameterized::class)
class AuxiliaryCycleReferenceTest(private val cycleIndex: Int) {
    @Test
    fun allSixtyCyclesKeepTheirSoundAndDayBasedVoidBranches() {
        val cycle = AuxiliaryReference.cycle(cycleIndex)
        val result = TymeCalendarAdapter().auxiliary(FourPillars("甲戌", cycle, cycle, cycle))
        val expectedSound = AuxiliaryReference.sounds[cycleIndex / 2]
        for (pillar in listOf(result.month, result.day, result.hour)) {
            assertEquals(expectedSound, pillar.sound, AuxiliaryReference.SOURCE)
        }
        assertEquals("山头火", result.year.sound, AuxiliaryReference.SOURCE)
        val expected = listOf("戌亥", "申酉", "午未", "辰巳", "寅卯", "子丑")[cycleIndex / 10]
        assertEquals(VoidBranches(expected[0].toString(), expected[1].toString()), result.dayVoidBranches, AuxiliaryReference.SOURCE)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "甲子序号{0}")
        fun cases(): List<Array<Int>> = (0 until 60).map { arrayOf(it) }
    }
}
