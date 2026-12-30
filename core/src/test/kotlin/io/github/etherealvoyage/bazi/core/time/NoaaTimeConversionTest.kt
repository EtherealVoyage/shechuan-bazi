package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(Parameterized::class)
class NoaaTimeConversionTest(private val sample: Sample) {
    data class Sample(
        val id: String, val civil: String, val longitude: String, val dst: Boolean,
        val standard: String, val equationSeconds: String, val correctionSeconds: Long, val solarSecond: String,
    ) {
        override fun toString(): String = id
    }

    @Test
    fun matchesNoaaOriginalScript() {
        val civil = LocalDateTime.parse(sample.civil)
        val input = BirthInput(CalendarInput.Solar(civil.year, civil.monthValue, civil.dayOfMonth),
            civil.hour, civil.minute, Gender.MALE, PlaceInput.ManualLongitude(BigDecimal(sample.longitude)), sample.dst)
        val result = assertIs<TimeConversionOutcome.Valid>(TimeConverter().convert(input), SOURCE)
        val time = result.time
        assertEquals(input, result.input.original, SOURCE)
        assertEquals(input.date, time.originalCalendarInput, SOURCE)
        assertEquals(civil, time.civilSolarTime, SOURCE)
        assertEquals(LocalDateTime.parse(sample.standard), time.standardTime, SOURCE)
        assertEquals(time.dayHourTime, time.termComparisonTime, SOURCE)
        assertEquals(TermBasis.LOCAL_TRUE_SOLAR, time.termBasis, SOURCE)
        assertEquals(sample.dst, time.dstApplied, SOURCE)
        assertEquals(Duration.ofSeconds(sample.correctionSeconds), time.longitudeCorrection, SOURCE)
        val expectedEquation = Duration.ofNanos(BigDecimal(sample.equationSeconds).movePointRight(9).longValueExact())
        // 预期只保留六位小数秒，1 微秒容差覆盖量化和浮点差异，不代表天文绝对误差。
        assertTrue(time.equationOfTime.minus(expectedEquation).abs() <= Duration.ofNanos(1000), SOURCE)
        assertEquals(LocalDateTime.parse(sample.solarSecond), time.dayHourTime.withNano(0), SOURCE)
        assertTrue(time.dayHourTime.nano != 0, SOURCE)
    }

    companion object {
        private const val SOURCE = "NOAA https://gml.noaa.gov/grad/solcalc/main.js；2026-11-09原函数独立运行，UTC入参；均时差6位小数秒，量化≤0.5μs，数值对照容差1μs，不代表天文绝对精度"

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Sample>> = listOf(
            Sample("spring", "2026-03-20T12:00:00", "120", false, "2026-03-20T12:00:00", "-451.893726", 0, "2026-03-20T11:52:28"),
            Sample("summer", "2026-06-21T12:00:00", "120", false, "2026-06-21T12:00:00", "-105.105996", 0, "2026-06-21T11:58:14"),
            Sample("autumn", "2026-09-23T12:00:00", "120", false, "2026-09-23T12:00:00", "449.745358", 0, "2026-09-23T12:07:29"),
            Sample("winter", "2026-12-22T12:00:00", "120", false, "2026-12-22T12:00:00", "95.549846", 0, "2026-12-22T12:01:35"),
            Sample("west-previous-day", "2026-02-11T00:05:00", "75", false, "2026-02-11T00:05:00", "-853.392179", -10800, "2026-02-10T20:50:46"),
            Sample("east-next-day", "2026-11-03T23:59:00", "180", false, "2026-11-03T23:59:00", "989.499756", 14400, "2026-11-04T04:15:29"),
            Sample("dst-previous-day", "1986-05-04T03:00:00", "87", true, "1986-05-04T02:00:00", "188.993396", -7920, "1986-05-03T23:51:08"),
            Sample("upper-year", "2100-12-31T12:00:00", "120", false, "2100-12-31T12:00:00", "-160.072562", 0, "2100-12-31T11:57:19"),
        ).map { arrayOf(it) }
    }
}
