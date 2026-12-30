package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.calendar.FourPillarsCalculator
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputValidationOutcome
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@RunWith(Parameterized::class)
class DaylightSavingHistoryTest(private val sample: Sample) {
    data class Sample(
        val start: LocalDate,
        val end: LocalDate,
        val startInstant: Instant,
        val endInstant: Instant,
        val basis: String,
    ) {
        override fun toString(): String = start.year.toString()
    }

    private val converter = TimeConverter()

    @Test
    fun dateAndClockWarningsPreserveBothSwitchStates() {
        val cases = listOf(
            Triple(sample.start.minusDays(1).atTime(23, 59), emptyList(), "before-start-date"),
            Triple(sample.start.atTime(1, 59), notice, "before-skipped-hour"),
            Triple(sample.start.atTime(2, 0), notice + InputWarning.DAYLIGHT_SAVING_SKIPPED_TIME, "skipped-start"),
            Triple(sample.start.atTime(2, 59), notice + InputWarning.DAYLIGHT_SAVING_SKIPPED_TIME, "skipped-end"),
            Triple(sample.start.atTime(3, 0), notice, "after-skipped-hour"),
            Triple(sample.start.plusDays(1).atTime(12, 0), notice, "within-period"),
            Triple(sample.end.atTime(0, 59), notice, "before-repeated-hour"),
            Triple(sample.end.atTime(1, 0), notice + InputWarning.DAYLIGHT_SAVING_REPEATED_TIME, "repeated-start"),
            Triple(sample.end.atTime(1, 59), notice + InputWarning.DAYLIGHT_SAVING_REPEATED_TIME, "repeated-end"),
            Triple(sample.end.atTime(2, 0), notice, "after-repeated-hour"),
            Triple(sample.end.plusDays(1).atTime(0, 0), emptyList(), "after-end-date"),
        )
        for ((wallTime, expectedWarnings, label) in cases) {
            for (enabled in listOf(false, true)) {
                val input = input(wallTime.toLocalDate(), wallTime.toLocalTime(), enabled)
                val basis = "$sample $label $enabled; ${sample.basis}"
                val result = assertIs<TimeConversionOutcome.Valid>(converter.convert(input), basis)
                assertEquals(expectedWarnings, result.input.warnings, basis)
                assertEquals(input, result.input.original, basis)
                assertEquals(wallTime, result.time.civilSolarTime, basis)
                assertEquals(if (enabled) wallTime.minusHours(1) else wallTime, result.time.standardTime, basis)
                assertEquals(enabled, result.time.dstApplied, basis)
            }
        }
    }

    @Test
    fun transitionInstantsUseTheAppropriateClockOccurrence() {
        val startBefore = convert(sample.start, LocalTime.of(1, 59), false)
        val startAfter = convert(sample.start, LocalTime.of(3, 0), true)
        assertEquals(sample.startInstant.minusSeconds(60), startBefore, sample.basis)
        assertEquals(sample.startInstant, startAfter, sample.basis)

        // 回拨前的 01:59 用夏令时，下一分钟已是标准时的 01:00。两个读数按钟面排序会颠倒先后。
        val endBefore = convert(sample.end, LocalTime.of(1, 59), true)
        val endAfter = convert(sample.end, LocalTime.of(1, 0), false)
        assertEquals(sample.endInstant.minusSeconds(60), endBefore, sample.basis)
        assertEquals(sample.endInstant, endAfter, sample.basis)
    }

    @Test
    fun directSolarInputGetsDateNoticeWithoutWallClockClassification() {
        for (time in listOf(
            sample.start.minusDays(1).atTime(23, 51),
            sample.start.atTime(2, 30),
            sample.end.atTime(1, 30),
            sample.end.plusDays(1).atTime(0, 0),
        )) {
            val input = input(time.toLocalDate(), time.toLocalTime(), false).copy(place = PlaceInput.DirectSolar)
            val result = assertIs<TimeConversionOutcome.Valid>(converter.convert(input), sample.basis)
            assertEquals(listOf(InputWarning.DAYLIGHT_SAVING_SOLAR_DATE_POSSIBLE), result.input.warnings, sample.basis)
            assertEquals(input, result.input.original, sample.basis)
            assertEquals(false, result.time.dstApplied, sample.basis)
        }
        for (date in listOf(sample.start.minusDays(2), sample.end.plusDays(2))) {
            val input = input(date, LocalTime.NOON, false).copy(place = PlaceInput.DirectSolar)
            val result = assertIs<TimeConversionOutcome.Valid>(converter.convert(input), sample.basis)
            assertEquals(emptyList(), result.input.warnings, sample.basis)
        }
    }

    @Test
    fun warningsReachFourPillarsResultWithoutChangingSwitch() {
        for ((date, hour, expectedWarning) in listOf(
            Triple(sample.start, 2, InputWarning.DAYLIGHT_SAVING_SKIPPED_TIME),
            Triple(sample.end, 1, InputWarning.DAYLIGHT_SAVING_REPEATED_TIME),
        )) {
            for (enabled in listOf(false, true)) {
                val input = input(date, LocalTime.of(hour, 30), enabled)
                val result = assertIs<FourPillarsOutcome.Valid>(FourPillarsCalculator().calculate(input), sample.basis)
                assertEquals(notice + expectedWarning, result.input.warnings, sample.basis)
                assertEquals(input, result.input.original, sample.basis)
                assertEquals(enabled, result.time.dstApplied, sample.basis)
            }
        }
    }

    private fun convert(date: LocalDate, time: LocalTime, enabled: Boolean): Instant {
        val result = assertIs<TimeConversionOutcome.Valid>(converter.convert(input(date, time, enabled)))
        return checkNotNull(result.time.standardTime).toInstant(ZoneOffset.ofHours(8))
    }

    companion object {
        private val notice = listOf(InputWarning.DAYLIGHT_SAVING_DATE_NOTICE)
        private const val YEAR_1986 = "1986中央通知，浙江政报1986年第8期21—22页；UTC按拨钟前时制推算"
        private const val YEAR_1987 = "北京市政府京政办发〔1987〕36号；UTC按拨钟前时制推算"
        private const val YEAR_1988 = "北京市政府京政办发〔1988〕17号；UTC按拨钟前时制推算"
        private const val RULE_DERIVED = "1987年国务院公报第21号709页常年规则推算，并与IANA tzdb PRC交叉核对；UTC按拨钟前时制推算"

        private fun input(date: LocalDate, time: LocalTime, enabled: Boolean): BirthInput =
            BirthInput(
                CalendarInput.Solar(date.year, date.monthValue, date.dayOfMonth),
                time.hour,
                time.minute,
                Gender.FEMALE,
                PlaceInput.ManualLongitude(BigDecimal("120")),
                enabled,
            )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Sample>> = listOf(
            Sample(LocalDate.of(1986, 5, 4), LocalDate.of(1986, 9, 14), Instant.parse("1986-05-03T18:00:00Z"), Instant.parse("1986-09-13T17:00:00Z"), YEAR_1986),
            Sample(LocalDate.of(1987, 4, 12), LocalDate.of(1987, 9, 13), Instant.parse("1987-04-11T18:00:00Z"), Instant.parse("1987-09-12T17:00:00Z"), YEAR_1987),
            Sample(LocalDate.of(1988, 4, 17), LocalDate.of(1988, 9, 11), Instant.parse("1988-04-16T18:00:00Z"), Instant.parse("1988-09-10T17:00:00Z"), YEAR_1988),
            Sample(LocalDate.of(1989, 4, 16), LocalDate.of(1989, 9, 17), Instant.parse("1989-04-15T18:00:00Z"), Instant.parse("1989-09-16T17:00:00Z"), RULE_DERIVED),
            Sample(LocalDate.of(1990, 4, 15), LocalDate.of(1990, 9, 16), Instant.parse("1990-04-14T18:00:00Z"), Instant.parse("1990-09-15T17:00:00Z"), RULE_DERIVED),
            Sample(LocalDate.of(1991, 4, 14), LocalDate.of(1991, 9, 15), Instant.parse("1991-04-13T18:00:00Z"), Instant.parse("1991-09-14T17:00:00Z"), RULE_DERIVED),
        ).map { arrayOf(it) }
    }
}

class DaylightSavingCalendarInputTest {
    @Test
    fun repeatedClockHourProducesDistinctPillarsForBothOccurrences() {
        val input = BirthInput(
            CalendarInput.Solar(1986, 9, 14),
            1,
            30,
            Gender.FEMALE,
            PlaceInput.ManualLongitude(BigDecimal("120")),
            false,
        )
        val basis = "1986浙江政报拨钟规则；紫金山天文台1949-10-01甲子锚点及HKO起时规则；NOAA公式均时差绝对值小于22分钟"
        val first = assertIs<FourPillarsOutcome.Valid>(FourPillarsCalculator().calculate(input.copy(daylightSaving = true)), basis)
        val second = assertIs<FourPillarsOutcome.Valid>(FourPillarsCalculator().calculate(input), basis)
        assertEquals("辛酉", first.calendar.pillars.day, basis)
        assertEquals("戊子", first.calendar.pillars.hour, basis)
        assertEquals("辛酉", second.calendar.pillars.day, basis)
        assertEquals("己丑", second.calendar.pillars.hour, basis)
    }

    @Test
    fun lunarInputUsesConvertedSolarDateForWarning() {
        val input = BirthInput(
            CalendarInput.Lunar(LunarDate(1986, 3, 26, false)),
            2,
            30,
            Gender.FEMALE,
            PlaceInput.ManualLongitude(BigDecimal("120")),
            false,
        )
        val basis = "Windows .NET ChineseLunisolarCalendar独立换算，2026-11-10；1986中央通知见浙江政报"
        val value = assertIs<InputValidationOutcome.Valid>(BirthInputValidator().validate(input), basis).value
        assertEquals(LocalDate.of(1986, 5, 4).atTime(2, 30), value.civilSolarTime, basis)
        assertEquals(listOf(InputWarning.DAYLIGHT_SAVING_DATE_NOTICE, InputWarning.DAYLIGHT_SAVING_SKIPPED_TIME), value.warnings, basis)
        assertEquals(input, value.original, basis)
    }

    @Test
    fun yearsOutsideTheSixYearTableHaveNoDateNotice() {
        for (year in listOf(1985, 1992)) {
            val input = BirthInput(
                CalendarInput.Solar(year, 6, 1),
                12,
                0,
                Gender.FEMALE,
                PlaceInput.ManualLongitude(BigDecimal("120")),
                false,
            )
            val value = assertIs<InputValidationOutcome.Valid>(BirthInputValidator().validate(input)).value
            assertEquals(emptyList(), value.warnings, year.toString())
        }
    }
}
