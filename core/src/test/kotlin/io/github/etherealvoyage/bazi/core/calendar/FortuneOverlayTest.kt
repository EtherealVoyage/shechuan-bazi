package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FlowYear
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.RelationRule
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.core.model.VoidBranches
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FortuneOverlayTest {
    private val adapter = TymeCalendarAdapter()
    private val overlayCalculator = FortuneOverlayCalculator()

    @Test
    fun eachPillarHasOwnVoidBranchesAndFourPalacesHaveSounds() {
        // 甲子旬空戌亥、甲戌旬空申酉、甲申旬空午未、甲辰旬空寅卯
        val aux = adapter.auxiliary(FourPillars("甲子", "甲戌", "甲申", "甲辰"))
        assertEquals(VoidBranches("戌", "亥"), aux.year.voidBranches)
        assertEquals(VoidBranches("申", "酉"), aux.month.voidBranches)
        assertEquals(VoidBranches("午", "未"), aux.day.voidBranches)
        assertEquals(VoidBranches("寅", "卯"), aux.hour.voidBranches)
        assertEquals(VoidBranches("午", "未"), aux.dayVoidBranches)
        assertEquals("鼠", aux.yearZodiac)
        assertTrue(aux.fetalBreath.length == 2)
        assertTrue(aux.fetalBreathSound.isNotBlank())
        assertTrue(aux.fetalOriginSound.isNotBlank())
        assertTrue(aux.ownSignSound.isNotBlank())
        assertTrue(aux.bodySignSound.isNotBlank())
    }

    @Test
    fun zodiacFollowsStartOfSpringYearPillarNotLunarNewYear() {
        // 2026-02-10 在立春（2026-02-04）后、春节（2026-02-17）前：年柱已进入丙午（马），而非乙巳（蛇）
        val pillars = adapter.fourPillars(HkoJieReferenceTest.context(LocalDateTime.of(2026, 2, 10, 12, 0)), ZiHourRule.NEXT_DAY_AT_23)
        assertEquals("丙午", pillars.pillars.year)
        val aux = adapter.auxiliary(pillars.pillars)
        assertEquals("马", aux.yearZodiac)

        // 2026-02-01 在立春前：年柱仍为乙巳（蛇）
        val beforeSpring = adapter.fourPillars(HkoJieReferenceTest.context(LocalDateTime.of(2026, 2, 1, 12, 0)), ZiHourRule.NEXT_DAY_AT_23)
        assertEquals("乙巳", beforeSpring.pillars.year)
        assertEquals("蛇", adapter.auxiliary(beforeSpring.pillars).yearZodiac)
    }

    @Test
    fun luckAndFlowYearsExposeBothStemAndBranchTenGods() {
        val result = adapter.fortune(
            HkoJieReferenceTest.context(LocalDateTime.of(1998, 6, 24, 12, 0)),
            Gender.MALE,
            ZiHourRule.NEXT_DAY_AT_23,
            FortuneStartMethod.TRADITIONAL_SECONDS,
            throughIndex = 1,
        )
        val luck = assertNotNull(result.luck)
        val dayStem = result.pillars.pillars.day[0]

        for (decade in luck.decades) {
            assertEquals(tenGod(dayStem, decade.pillar[0]), decade.stemTenGod)
            assertEquals(tenGod(dayStem, mainHiddenStem(decade.pillar[1])), decade.branchTenGod)
            for (fy in decade.years.filterIsInstance<FlowYear.Available>()) {
                assertEquals(tenGod(dayStem, fy.pillar[0]), fy.stemTenGod)
                assertEquals(tenGod(dayStem, mainHiddenStem(fy.pillar[1])), fy.branchTenGod)
            }
        }
    }

    @Test
    fun transitionRuleFollowsStemCombinePairAndPreviousJie() {
        // 常规起运：验证干对为甲己/乙庚/丙辛/丁壬/戊癸之一且天数非负
        val normal = adapter.fortune(
            HkoJieReferenceTest.context(LocalDateTime.of(1998, 6, 24, 12, 0)),
            Gender.MALE,
            ZiHourRule.NEXT_DAY_AT_23,
            FortuneStartMethod.TRADITIONAL_SECONDS,
            throughIndex = 0,
        )
        val start = assertIs<FortuneStartValue.Available>(normal.start.value)
        val rule = assertNotNull(start.transitionRule)
        assertTrue(rule.daysAfterJie >= 0)
        assertTrue(rule.stemPair in setOf("甲" to "己", "乙" to "庚", "丙" to "辛", "丁" to "壬", "戊" to "癸"))

        // 交节当天起运（WHOLE_DAY_HOUR 在交节当秒间隔为零）-> daysAfterJie == 0
        val boundary = assertIs<io.github.etherealvoyage.bazi.core.model.JieSide.Available>(
            adapter.fourPillars(HkoJieReferenceTest.context(LocalDateTime.of(2026, 2, 1, 12, 0)), ZiHourRule.NEXT_DAY_AT_23).solarTerms.next,
        ).time
        val onJie = adapter.fortune(
            HkoJieReferenceTest.context(boundary),
            Gender.FEMALE,
            ZiHourRule.NEXT_DAY_AT_23,
            FortuneStartMethod.WHOLE_DAY_HOUR,
            throughIndex = 0,
        )
        val onJieRule = assertNotNull(assertIs<FortuneStartValue.Available>(onJie.start.value).transitionRule)
        assertEquals(JieTerm.START_OF_SPRING, onJieRule.previousJie)
        assertEquals(0, onJieRule.daysAfterJie)
        assertEquals("丙" to "辛", onJieRule.stemPair) // 2026 丙午年
    }

    @Test
    fun flowMonthsCoverAllTwelveJieTermsAndHandle2200BoundarySafely() {
        val months2026 = adapter.flowMonths("甲", 2026)
        assertEquals(12, months2026.size)
        assertEquals(JieTerm.START_OF_SPRING, months2026.first().term)
        assertEquals(JieTerm.MINOR_COLD, months2026.last().term)
        assertEquals("庚寅", months2026.first().pillar)
        assertEquals(2026, months2026.first().termDate.year)
        assertEquals(2, months2026.first().termDate.monthValue)
        assertEquals(2027, months2026.last().termDate.year)
        assertEquals(1, months2026.last().termDate.monthValue)
        // 严格递增交节时间
        for (i in 0 until months2026.lastIndex) {
            assertTrue(months2026[i].termTime < months2026[i + 1].termTime)
            assertEquals(months2026[i + 1].termTime, months2026[i].nextTermTime)
        }

        // 1600 与 2200 边界不抛异常，2200 末尾小寒跨入 2201 仍正常返回
        val months1600 = adapter.flowMonths("甲", 1600)
        assertEquals(12, months1600.size)
        val months2200 = adapter.flowMonths("甲", 2200)
        assertEquals(12, months2200.size)
        assertEquals(2201, months2200.last().termDate.year)
        assertTrue(adapter.flowMonths("甲", 2201).isEmpty())
    }

    @Test
    fun overlayHandlesBeforeStartAndActiveDecadeCleanly() {
        val natal = FourPillars("甲子", "乙丑", "丙午", "丁卯")
        val fy = FlowYear.Available(2026, 43, "丙午", TenGod.PEER, TenGod.ROB_WEALTH)

        val beforeStart = overlayCalculator.analyze(natal, decadePillar = null, flowYear = fy)
        assertNull(beforeStart.decade)
        assertEquals("丙午", assertNotNull(beforeStart.flowYear).pillar)
        assertEquals(12, beforeStart.flowMonths.size)
        assertTrue(beforeStart.luckRelations.any { it.rule == RelationRule.FU_YIN })
        assertTrue(beforeStart.luckRelations.none { it.rule == RelationRule.SUI_YUN_BING_LIN })

        val active = overlayCalculator.analyze(natal, decadePillar = "丙午", flowYear = fy)
        assertEquals("丙午", assertNotNull(active.decade).pillar)
        assertTrue(active.luckRelations.any { it.rule == RelationRule.SUI_YUN_BING_LIN })
    }

    private companion object {
        const val STEMS = "甲乙丙丁戊己庚辛壬癸"

        fun mainHiddenStem(branch: Char): Char = when (branch) {
            '子' -> '癸'
            '丑' -> '己'
            '寅' -> '甲'
            '卯' -> '乙'
            '辰' -> '戊'
            '巳' -> '丙'
            '午' -> '丁'
            '未' -> '己'
            '申' -> '庚'
            '酉' -> '辛'
            '戌' -> '戊'
            '亥' -> '壬'
            else -> error("未知地支：$branch")
        }

        fun tenGod(dayMaster: Char, other: Char): TenGod {
            val d = STEMS.indexOf(dayMaster)
            val o = STEMS.indexOf(other)
            val relation = Math.floorMod(o / 2 - d / 2, 5)
            return TenGod.entries[relation * 2 + if (d % 2 == o % 2) 0 else 1]
        }
    }
}
