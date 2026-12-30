package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.JieSide
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TermDistance
import io.github.etherealvoyage.bazi.core.model.TermDistanceUnit
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FourPillarsRulesTest {
    private val ruleSource = "architecture 4.1/4.2；Warren 2026-11-09确认；时间路径/量化/距离属于产品规则测试"

    @Test
    fun mixedTimeBasesChooseYearMonthAndDayHourIndependently() {
        // 故意让两条路径分处立春两侧；若错误地只取一条路径，至少一组年月或日时断言会失败。
        val adapter = TymeCalendarAdapter()
        val afterSpring = LocalDateTime.of(2026, 2, 4, 12, 0)
        val beforeSpring = LocalDateTime.of(2026, 2, 3, 22, 59)
        for ((comparison, dayHour) in listOf(afterSpring to beforeSpring, beforeSpring to afterSpring)) {
            for (rule in ZiHourRule.entries) {
                val result = adapter.fourPillars(HkoJieReferenceTest.context(comparison, dayHour), rule)
                assertEquals(if (comparison == afterSpring) "丙午" else "乙巳", result.pillars.year, ruleSource)
                assertEquals(if (comparison == afterSpring) "庚寅" else "己丑", result.pillars.month, ruleSource)
                assertEquals(SexagenaryReference.day(dayHour, rule), result.pillars.day, SexagenaryReference.SOURCE)
                assertEquals(SexagenaryReference.hour(dayHour), result.pillars.hour, SexagenaryReference.SOURCE)
            }
        }
    }

    @Test
    fun differentLongitudesCanChangeJieAndYearMonthUnderWenzhenConvention() {
        val time = LocalDateTime.of(2026, 2, 4, 4, 5)
        val input = SexagenaryReference.input(time)
        val calculator = FourPillarsCalculator()
        val west = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(input.copy(place = PlaceInput.ManualLongitude(BigDecimal.ZERO))))
        val east = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(input.copy(place = PlaceInput.ManualLongitude(BigDecimal("180")))))
        assertEquals("乙巳", west.calendar.pillars.year)
        assertEquals("己丑", west.calendar.pillars.month)
        assertEquals("丙午", east.calendar.pillars.year, ruleSource)
        assertEquals("庚寅", east.calendar.pillars.month, ruleSource)
        assertEquals(JieTerm.START_OF_SPRING, assertIs<JieSide.Available>(west.calendar.solarTerms.next).term, ruleSource)
        assertEquals(JieTerm.START_OF_SPRING, assertIs<JieSide.Available>(east.calendar.solarTerms.previous).term, ruleSource)
        assertEquals(time.toLocalDate().minusDays(1), west.calendar.dayHourTime.toLocalDate(), ruleSource)
        assertEquals(time.toLocalDate(), east.calendar.dayHourTime.toLocalDate(), ruleSource)
        for (result in listOf(west, east)) {
            assertEquals(SexagenaryReference.day(result.calendar.dayHourTime, ZiHourRule.NEXT_DAY_AT_23), result.calendar.pillars.day, SexagenaryReference.SOURCE)
            assertEquals(SexagenaryReference.hour(result.calendar.dayHourTime), result.calendar.pillars.hour, SexagenaryReference.SOURCE)
        }
    }

    @Test
    fun bothTimePathsFloorSubsecondsOnceAtTheAdapter() {
        // 纳秒恰在边界前后，专门区分向下取整与四舍五入；交节秒本身不是独立天文预期。
        val adapter = TymeCalendarAdapter()
        val nearMidnightZi = LocalDateTime.of(2026, 2, 3, 22, 59, 59, 999999999)
        val reference = adapter.fourPillars(HkoJieReferenceTest.context(nearMidnightZi), ZiHourRule.NEXT_DAY_AT_23)
        val boundary = assertIs<JieSide.Available>(reference.solarTerms.next).time
        val before = adapter.fourPillars(HkoJieReferenceTest.context(boundary.minusNanos(1), nearMidnightZi), ZiHourRule.NEXT_DAY_AT_23)
        assertEquals(boundary.minusSeconds(1), before.termComparisonTime, ruleSource)
        assertEquals(nearMidnightZi.withNano(0), before.dayHourTime, ruleSource)
        assertEquals("乙巳", before.pillars.year, ruleSource)
        assertEquals(SexagenaryReference.day(nearMidnightZi, ZiHourRule.NEXT_DAY_AT_23), before.pillars.day, SexagenaryReference.SOURCE)
        val afterZi = nearMidnightZi.plusNanos(1)
        val at = adapter.fourPillars(HkoJieReferenceTest.context(boundary.plusNanos(999999999), afterZi), ZiHourRule.NEXT_DAY_AT_23)
        assertEquals(boundary, at.termComparisonTime, ruleSource)
        assertEquals(afterZi, at.dayHourTime, ruleSource)
        assertEquals("丙午", at.pillars.year, ruleSource)
        assertEquals(SexagenaryReference.day(afterZi, ZiHourRule.NEXT_DAY_AT_23), at.pillars.day, SexagenaryReference.SOURCE)
        assertEquals(Duration.ZERO, assertIs<JieSide.Available>(at.solarTerms.previous).distance, ruleSource)
    }

    @Test
    fun distancesChooseUnitsIndependentlyOnBothSides() {
        val adapter = TymeCalendarAdapter()
        val starting = LocalDateTime.of(2026, 11, 6, 12, 0)
        val boundary = assertIs<JieSide.Available>(adapter.fourPillars(HkoJieReferenceTest.context(starting), ZiHourRule.NEXT_DAY_AT_23).solarTerms.next).time
        for ((offset, expected) in listOf(
            Duration.ofMinutes(59) to TermDistance(59, TermDistanceUnit.MINUTES),
            Duration.ofHours(1) to TermDistance(1, TermDistanceUnit.HOURS),
            Duration.ofHours(47).plusMinutes(59) to TermDistance(47, TermDistanceUnit.HOURS),
            Duration.ofHours(48) to TermDistance(2, TermDistanceUnit.DAYS),
        )) {
            val before = adapter.fourPillars(HkoJieReferenceTest.context(boundary.minus(offset)), ZiHourRule.NEXT_DAY_AT_23)
            val after = adapter.fourPillars(HkoJieReferenceTest.context(boundary.plus(offset)), ZiHourRule.NEXT_DAY_AT_23)
            assertEquals(expected, assertIs<JieSide.Available>(before.solarTerms.next).displayDistance, ruleSource)
            assertEquals(expected, assertIs<JieSide.Available>(after.solarTerms.previous).displayDistance, ruleSource)
            assertEquals(TermDistanceUnit.DAYS, assertIs<JieSide.Available>(before.solarTerms.previous).displayDistance.unit, ruleSource)
            assertEquals(TermDistanceUnit.DAYS, assertIs<JieSide.Available>(after.solarTerms.next).displayDistance.unit, ruleSource)
        }
    }

    @Test
    fun rangeEdgesExposeMissingAdjacentJieExplicitly() {
        val calculator = FourPillarsCalculator()
        val first = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(SexagenaryReference.input(LocalDateTime.of(1600, 1, 1, 0, 0))))
        val last = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(SexagenaryReference.input(LocalDateTime.of(2200, 12, 31, 23, 59))))
        assertEquals(JieSide.OutsideSupportedRange, first.calendar.solarTerms.previous, ruleSource)
        assertEquals(JieTerm.MINOR_COLD, assertIs<JieSide.Available>(first.calendar.solarTerms.next).term, ruleSource)
        assertEquals(JieTerm.MAJOR_SNOW, assertIs<JieSide.Available>(last.calendar.solarTerms.previous).term, ruleSource)
        assertEquals(JieSide.OutsideSupportedRange, last.calendar.solarTerms.next, ruleSource)
        val y1901 = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(SexagenaryReference.input(LocalDateTime.of(1901, 1, 1, 0, 0))))
        val y2100 = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(SexagenaryReference.input(LocalDateTime.of(2100, 12, 31, 23, 59))))
        assertEquals("庚子", y1901.calendar.pillars.year, "HKO1901辛丑锚点，立春前属1900庚子；表四庚年戊子月")
        assertEquals("戊子", y1901.calendar.pillars.month)
        assertEquals("庚申", y2100.calendar.pillars.year, "HKO2026丙午锚点加74年，2100庚申；表四庚年戊子月")
        assertEquals("戊子", y2100.calendar.pillars.month)
        assertNull(last.time.standardTime)
        assertEquals(TermBasis.DIRECT_INPUT, last.time.termBasis)
        assertEquals(SexagenaryReference.day(last.calendar.dayHourTime, ZiHourRule.NEXT_DAY_AT_23), last.calendar.pillars.day, SexagenaryReference.SOURCE)
    }

    @Test
    fun invalidBirthAndTimeInputsPropagateTheirIssues() {
        val input = SexagenaryReference.input(LocalDateTime.of(1600, 1, 1, 0, 0))
        val calculator = FourPillarsCalculator()
        val cases = listOf(
            input.copy(hour = 24) to InputIssue(InputField.HOUR, InputIssueCode.INVALID_HOUR),
            input.copy(daylightSaving = true) to InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST),
            input.copy(daylightSaving = true, place = PlaceInput.ManualLongitude(BigDecimal("120"))) to InputIssue(InputField.DATE, InputIssueCode.STANDARD_TIME_OUT_OF_RANGE),
            input.copy(place = PlaceInput.ManualLongitude(BigDecimal("-180"))) to InputIssue(InputField.DATE, InputIssueCode.SOLAR_TIME_OUT_OF_RANGE),
        )
        for ((invalid, expected) in cases) {
            assertEquals(listOf(expected), assertIs<FourPillarsOutcome.Invalid>(calculator.calculate(invalid)).issues, ruleSource)
        }
    }

    @Test
    fun differentInstancesKeepZiRulesIsolatedWhenInterleavedAndConcurrent() {
        val calculators = List(4) { FourPillarsCalculator() }
        val moment = LocalDateTime.of(1949, 9, 30, 23, 59)
        val tasks = (0 until 48).map { index ->
            Callable {
                val rule = ZiHourRule.entries[index / calculators.size % 2]
                val time = moment.plusMinutes((index % 3).toLong())
                val result = assertIs<FourPillarsOutcome.Valid>(calculators[index % calculators.size].calculate(SexagenaryReference.input(time), rule))
                assertEquals(SexagenaryReference.day(time, rule), result.calendar.pillars.day, SexagenaryReference.SOURCE)
                assertEquals(SexagenaryReference.hour(time), result.calendar.pillars.hour, SexagenaryReference.SOURCE)
                assertEquals(rule, result.calendar.ziHourRule)
            }
        }
        // 先在同一实例交错两派，再跨实例并发，分别暴露残留设置与共享状态串扰。
        tasks.take(8).forEach { it.call() }
        val executor = Executors.newFixedThreadPool(4)
        try {
            val futures = tasks.map { executor.submit(it) }
            futures.forEach { it.get(30, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS))
        }
    }
}
