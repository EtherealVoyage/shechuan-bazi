package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.HiddenStem
import io.github.etherealvoyage.bazi.core.model.HiddenStems
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.PillarAnalysisOutcome
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.core.time.NoaaTimeConversionTest
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PillarAnalysisRulesTest {
    @Test
    fun ziHourRulesChangeTheReferenceMasterButKeepDayAsMaster() {
        val input = SexagenaryReference.input(LocalDateTime.of(1949, 10, 1, 23, 0))
        val calculator = PillarAnalysisCalculator()
        val next = assertIs<PillarAnalysisOutcome.Valid>(calculator.calculate(input, ZiHourRule.NEXT_DAY_AT_23))
        val midnight = assertIs<PillarAnalysisOutcome.Valid>(calculator.calculate(input, ZiHourRule.MIDNIGHT))
        assertEquals("乙", next.analysis.dayMaster, SexagenaryReference.SOURCE)
        assertEquals("甲", midnight.analysis.dayMaster, SexagenaryReference.SOURCE)
        assertEquals("丙子", next.calendar.pillars.hour, SexagenaryReference.SOURCE)
        assertEquals("丙子", midnight.calendar.pillars.hour, SexagenaryReference.SOURCE)
        assertEquals(TenGod.HURTING_OFFICER, next.analysis.hour.stemTenGod, TenGodReference.SOURCE)
        assertEquals(TenGod.EATING_GOD, midnight.analysis.hour.stemTenGod, TenGodReference.SOURCE)
        assertNull(next.analysis.day.stemTenGod)
        assertNull(midnight.analysis.day.stemTenGod)
        assertEquals(
            HiddenStems(HiddenStem("癸", TenGod.DIRECT_RESOURCE), null, null),
            midnight.analysis.day.hiddenStems, TenGodReference.SOURCE,
        )
        assertEquals(input, next.input.original)
        assertEquals(ZiHourRule.NEXT_DAY_AT_23, next.calendar.ziHourRule)
        assertEquals(ZiHourRule.MIDNIGHT, midnight.calendar.ziHourRule)
    }

    @Test
    fun mixedTimePathsUseTheSolarDayMaster() {
        val sample = NoaaTimeConversionTest.cases().single { it.single().id == "east-next-day" }.single()
        val civil = LocalDateTime.parse(sample.civil)
        val solar = LocalDateTime.parse(sample.solarSecond)
        val input = SexagenaryReference.input(civil).copy(place = PlaceInput.ManualLongitude(BigDecimal(sample.longitude)))
        val result = assertIs<PillarAnalysisOutcome.Valid>(PillarAnalysisCalculator().calculate(input))
        val expectedDay = SexagenaryReference.day(solar, ZiHourRule.NEXT_DAY_AT_23)
        assertNotEquals(civil.toLocalDate(), solar.toLocalDate())
        assertEquals(expectedDay, result.calendar.pillars.day, SexagenaryReference.SOURCE)
        assertEquals(expectedDay.first().toString(), result.analysis.dayMaster, SexagenaryReference.SOURCE)
        assertEquals("戊戌", result.calendar.pillars.month)
        assertEquals(TenGodReference.of(expectedDay.first(), '戊'), result.analysis.month.stemTenGod, TenGodReference.SOURCE)
        assertEquals(input, result.input.original)
    }

    @Test
    fun invalidInputKeepsItsFieldError() {
        val input = SexagenaryReference.input(LocalDateTime.of(2026, 1, 1, 12, 0)).copy(daylightSaving = true)
        val result = assertIs<PillarAnalysisOutcome.Invalid>(PillarAnalysisCalculator().calculate(input))
        assertEquals(listOf(InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST)), result.issues)
    }

    @Test
    fun separateCalculatorsKeepTheirZiRuleDuringConcurrentCalls() {
        val input = SexagenaryReference.input(LocalDateTime.of(1949, 10, 1, 23, 0))
        val calculators = List(4) { PillarAnalysisCalculator() }
        val executor = Executors.newFixedThreadPool(4)
        try {
            val tasks = (0 until 64).map { index ->
                Callable {
                    val rule = ZiHourRule.entries[index % 2]
                    val result = assertIs<PillarAnalysisOutcome.Valid>(calculators[index % 4].calculate(input, rule))
                    val expectedMaster = if (rule == ZiHourRule.NEXT_DAY_AT_23) "乙" else "甲"
                    val expectedGod = if (rule == ZiHourRule.NEXT_DAY_AT_23) TenGod.HURTING_OFFICER else TenGod.EATING_GOD
                    assertEquals(expectedMaster, result.analysis.dayMaster)
                    assertEquals(expectedGod, result.analysis.hour.stemTenGod)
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
