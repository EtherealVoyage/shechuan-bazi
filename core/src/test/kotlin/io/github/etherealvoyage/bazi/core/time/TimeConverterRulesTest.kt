package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDateTime
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class TimeConverterRulesTest {
    private val converter = TimeConverter()
    private val base = BirthInput(CalendarInput.Solar(2026, 3, 20), 12, 0, Gender.FEMALE,
        PlaceInput.ManualLongitude(BigDecimal("120")), false)
    private val basis = "Warren 2026-11-09确认；requirements R03/R04、architecture 4.1；独立日期/时长算术"

    @Test
    fun directInputHasNoInventedStandardTimeOrCorrections() {
        val input = base.copy(place = PlaceInput.DirectSolar)
        val time = assertIs<TimeConversionOutcome.Valid>(converter.convert(input), basis).time
        assertNull(time.standardTime, basis)
        assertEquals(LocalDateTime.of(2026, 3, 20, 12, 0), time.dayHourTime, basis)
        assertEquals(time.dayHourTime, time.termComparisonTime, basis)
        assertEquals(TermBasis.DIRECT_INPUT, time.termBasis, basis)
        assertEquals(Duration.ZERO, time.longitudeCorrection, basis)
        assertEquals(Duration.ZERO, time.equationOfTime, basis)
        assertEquals(false, time.dstApplied, basis)
    }

    @Test
    fun contradictoryDirectInputRemainsAnExplicitIssue() {
        val input = base.copy(place = PlaceInput.DirectSolar, daylightSaving = true)
        assertEquals(listOf(InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST)),
            assertIs<TimeConversionOutcome.Invalid>(converter.convert(input), basis).issues, basis)
        assertEquals(true, input.daylightSaving, basis)
    }

    @Test
    fun changingLongitudeMovesLocalSolarPath() {
        val reference = assertIs<TimeConversionOutcome.Valid>(converter.convert(base), basis).time
        val western = assertIs<TimeConversionOutcome.Valid>(converter.convert(base.copy(place = PlaceInput.ManualLongitude(BigDecimal("75")))), basis).time
        assertEquals(reference.standardTime, western.standardTime, basis)
        assertEquals(reference.equationOfTime, western.equationOfTime, basis)
        assertEquals(reference.termComparisonTime.minusHours(3), western.termComparisonTime, basis)
        assertEquals(reference.dayHourTime.minusHours(3), western.dayHourTime, basis)
        assertEquals(western.termComparisonTime, western.dayHourTime, basis)
    }

    @Test
    fun dstSubtractsExactlyOneHourAcrossMidnight() {
        // 此处人工打开 DST 只验证扣时算术，不表示 2026 年中国实际实行夏令时。
        val wall = base.copy(hour = 0, minute = 30, daylightSaving = true)
        val time = assertIs<TimeConversionOutcome.Valid>(converter.convert(wall), basis).time
        val sameStandardInstant = base.copy(date = CalendarInput.Solar(2026, 3, 19), hour = 23, minute = 30)
        val equivalent = assertIs<TimeConversionOutcome.Valid>(converter.convert(sameStandardInstant), basis).time
        assertEquals(LocalDateTime.of(2026, 3, 19, 23, 30), time.standardTime, basis)
        assertEquals(time.dayHourTime, equivalent.dayHourTime, basis)
        assertEquals(true, time.dstApplied, basis)
        assertEquals(LocalDateTime.of(2026, 3, 20, 0, 30), time.civilSolarTime, basis)
    }

    @Test
    fun standardTimeBeforeSupportedRangeIsRejected() {
        val input = base.copy(date = CalendarInput.Solar(1600, 1, 1), hour = 0, minute = 30, daylightSaving = true)
        assertEquals(listOf(InputIssue(InputField.DATE, InputIssueCode.STANDARD_TIME_OUT_OF_RANGE)),
            assertIs<TimeConversionOutcome.Invalid>(converter.convert(input), basis).issues, basis)
    }

    @Test
    fun solarTimeBeforeSupportedRangeIsRejected() {
        val input = base.copy(date = CalendarInput.Solar(1600, 1, 1), hour = 0, place = PlaceInput.ManualLongitude(BigDecimal("-180")))
        assertEquals(listOf(InputIssue(InputField.DATE, InputIssueCode.SOLAR_TIME_OUT_OF_RANGE)),
            assertIs<TimeConversionOutcome.Invalid>(converter.convert(input), basis).issues, basis)
    }

    @Test
    fun solarTimeAfterSupportedRangeIsRejected() {
        val input = base.copy(date = CalendarInput.Solar(2200, 12, 31), hour = 23, minute = 59, place = PlaceInput.ManualLongitude(BigDecimal("180")))
        assertEquals(listOf(InputIssue(InputField.DATE, InputIssueCode.SOLAR_TIME_OUT_OF_RANGE)),
            assertIs<TimeConversionOutcome.Invalid>(converter.convert(input), basis).issues, basis)
    }

    @Test
    fun directRangeEndpointsStayIncluded() {
        val first = base.copy(date = CalendarInput.Solar(1600, 1, 1), hour = 0, place = PlaceInput.DirectSolar)
        val last = base.copy(date = CalendarInput.Solar(2200, 12, 31), hour = 23, minute = 59, place = PlaceInput.DirectSolar)
        assertEquals(LocalDateTime.of(1600, 1, 1, 0, 0), assertIs<TimeConversionOutcome.Valid>(converter.convert(first), basis).time.dayHourTime, basis)
        assertEquals(LocalDateTime.of(2200, 12, 31, 23, 59), assertIs<TimeConversionOutcome.Valid>(converter.convert(last), basis).time.dayHourTime, basis)
    }

    @Test
    fun longitudeKeepsSubsecondPrecision() {
        val input = base.copy(place = PlaceInput.ManualLongitude(BigDecimal("120.0000000001")))
        val converted = assertIs<TimeConversionOutcome.Valid>(converter.convert(input), basis)
        assertEquals(Duration.ofNanos(24), converted.time.longitudeCorrection, basis)
        assertEquals(input, converted.input.original, basis)
    }

    @Test
    fun lunarInputAndHistoricalWarningSurviveConversion() {
        val input = base.copy(date = CalendarInput.Lunar(LunarDate(1900, 11, 11, false)))
        val converted = assertIs<TimeConversionOutcome.Valid>(converter.convert(input), basis)
        assertEquals(input.date, converted.time.originalCalendarInput, basis)
        assertEquals(listOf(InputWarning.HISTORICAL_TIME_BASIS_UNVERIFIED), converted.input.warnings, basis)
    }

    @Test
    fun processTimeZoneDoesNotChangeConversion() {
        // 默认时区是进程全局状态，测试结束必须恢复，避免污染后续样例。
        val previous = TimeZone.getDefault()
        try {
            val expected = converter.convert(base)
            for (zone in listOf("UTC", "Pacific/Auckland", "America/New_York")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                assertEquals(expected, converter.convert(base), "$basis；$zone")
            }
        } finally {
            TimeZone.setDefault(previous)
        }
    }
}
