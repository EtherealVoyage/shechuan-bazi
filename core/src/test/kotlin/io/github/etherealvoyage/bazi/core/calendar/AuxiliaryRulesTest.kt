package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.AuxiliaryOutcome
import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.LifeStage
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.VoidBranches
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AuxiliaryRulesTest {
    @Test
    fun ownAndMasterStagesAreDistinctAndVoidUsesDay() {
        val result = TymeCalendarAdapter().auxiliary(FourPillars("乙丑", "丙寅", "甲子", "丁卯"))
        assertEquals(LifeStage.CROWN, result.year.dayMasterStage)
        assertEquals(LifeStage.DECLINE, result.year.selfStage)
        assertEquals(LifeStage.OFFICE, result.month.dayMasterStage)
        assertEquals(LifeStage.BIRTH, result.month.selfStage)
        assertEquals(LifeStage.PEAK, result.hour.dayMasterStage)
        assertEquals(LifeStage.SICKNESS, result.hour.selfStage)
        assertEquals(VoidBranches("戌", "亥"), result.dayVoidBranches)
        assertEquals(VoidBranches("戌", "亥"), result.year.voidBranches)
        assertEquals(VoidBranches("戌", "亥"), result.month.voidBranches)
        assertEquals(VoidBranches("戌", "亥"), result.day.voidBranches)
        assertEquals(VoidBranches("戌", "亥"), result.hour.voidBranches)
        assertEquals("牛", result.yearZodiac)
        assertTrue(result.fetalBreath.length == 2)
        assertTrue(result.fetalBreathSound.isNotBlank())
        assertTrue(result.fetalOriginSound.isNotBlank())
        assertTrue(result.ownSignSound.isNotBlank())
        assertTrue(result.bodySignSound.isNotBlank())
    }

    @Test
    fun publicEntryKeepsOriginalAndZiRule() {
        val input = SexagenaryReference.input(LocalDateTime.of(1949, 10, 1, 23, 0))
        val calculator = AuxiliaryCalculator()
        for (rule in ZiHourRule.entries) {
            val result = assertIs<AuxiliaryOutcome.Valid>(calculator.calculate(input, rule))
            assertEquals(input, result.input.original)
            assertEquals(rule, result.calendar.ziHourRule)
            val expected = if (rule == ZiHourRule.NEXT_DAY_AT_23) LifeStage.SICKNESS else LifeStage.BATH
            assertEquals(expected, result.auxiliary.hour.dayMasterStage)
            assertEquals(VoidBranches("戌", "亥"), result.auxiliary.dayVoidBranches)
        }
    }

    @Test
    fun mixedTimeUsesSolarDayAndComparisonMonth() {
        val input = SexagenaryReference.input(LocalDateTime.of(2026, 11, 3, 23, 59))
            .copy(place = PlaceInput.ManualLongitude(BigDecimal("180")))
        val result = assertIs<AuxiliaryOutcome.Valid>(AuxiliaryCalculator().calculate(input))
        val solar = LocalDateTime.of(2026, 11, 4, 4, 15, 29)
        assertEquals(SexagenaryReference.day(solar, ZiHourRule.NEXT_DAY_AT_23), result.calendar.pillars.day)
        assertEquals("戊戌", result.calendar.pillars.month)
        assertEquals("己丑", result.auxiliary.fetalOrigin)
        assertEquals(input, result.input.original)
    }

    @Test
    fun invalidInputPropagatesExistingFieldError() {
        val input = SexagenaryReference.input(LocalDateTime.of(2026, 1, 1, 12, 0)).copy(daylightSaving = true)
        val invalid = assertIs<AuxiliaryOutcome.Invalid>(AuxiliaryCalculator().calculate(input))
        assertEquals(listOf(InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST)), invalid.issues)
    }

    @Test
    fun concurrentInstancesKeepDifferentDayMasters() {
        val input = SexagenaryReference.input(LocalDateTime.of(1949, 10, 1, 23, 0))
        val calculators = List(4) { AuxiliaryCalculator() }
        val executor = Executors.newFixedThreadPool(4)
        try {
            val tasks = (0 until 64).map { index ->
                Callable {
                    val rule = ZiHourRule.entries[index % 2]
                    val result = assertIs<AuxiliaryOutcome.Valid>(calculators[index % 4].calculate(input, rule))
                    val expected = if (rule == ZiHourRule.NEXT_DAY_AT_23) LifeStage.SICKNESS else LifeStage.BATH
                    assertEquals(expected, result.auxiliary.hour.dayMasterStage)
                    assertEquals(rule, result.calendar.ziHourRule)
                }
            }
            executor.invokeAll(tasks).forEach { it.get(30, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS))
        }
    }
}
