package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.core.time.NoaaTimeConversionTest
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.math.BigDecimal
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@RunWith(Parameterized::class)
class MixedTimeReferenceTest(private val sample: NoaaTimeConversionTest.Sample, private val year: String, private val month: String) {
    @Test
    fun noaaSolarTimeAndIndependentCyclesFormMixedPillars() {
        val civil = LocalDateTime.parse(sample.civil)
        val solar = LocalDateTime.parse(sample.solarSecond)
        val input = BirthInput(CalendarInput.Solar(civil.year, civil.monthValue, civil.dayOfMonth),
            civil.hour, civil.minute, Gender.MALE, PlaceInput.ManualLongitude(BigDecimal(sample.longitude)), sample.dst)
        for (rule in ZiHourRule.entries) {
            val result = assertIs<FourPillarsOutcome.Valid>(FourPillarsCalculator().calculate(input, rule))
            assertEquals(solar, result.calendar.termComparisonTime, SOURCE)
            assertEquals(solar, result.calendar.dayHourTime, SOURCE)
            assertEquals(year, result.calendar.pillars.year, SOURCE)
            assertEquals(month, result.calendar.pillars.month, SOURCE)
            assertEquals(SexagenaryReference.day(solar, rule), result.calendar.pillars.day, SexagenaryReference.SOURCE)
            assertEquals(SexagenaryReference.hour(solar), result.calendar.pillars.hour, SexagenaryReference.SOURCE)
            assertEquals(input, result.input.original)
        }
    }

    companion object {
        private const val SOURCE = "复用8组NOAA原JS独立时间预期；HKO丙午锚点按60循环推1986丙寅/2100庚申，表四起月；经度为测试值，不冒充城市坐标"

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> {
            // 顺序必须对应 NOAA 的固定样例；年月按真太阳时重新核对。
            val yearMonths = listOf(
                "丙午" to "辛卯", "丙午" to "甲午", "丙午" to "丁酉", "丙午" to "庚子",
                "丙午" to "庚寅", "丙午" to "戊戌", "丙寅" to "壬辰", "庚申" to "戊子",
            )
            return NoaaTimeConversionTest.cases().mapIndexed { index, sample ->
                arrayOf(sample.single(), yearMonths[index].first, yearMonths[index].second)
            }
        }
    }
}
