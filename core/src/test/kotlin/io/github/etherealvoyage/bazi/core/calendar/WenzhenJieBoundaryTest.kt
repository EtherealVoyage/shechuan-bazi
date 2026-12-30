package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.DefaultBaziEngine
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalculationOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationRequest
import io.github.etherealvoyage.bazi.core.model.CalculationSettings
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.FortuneDirection
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

@RunWith(Parameterized::class)
class WenzhenJieBoundaryTest(private val sample: Sample) {
    data class Sample(
        val note: String, val minute: Int, val gender: Gender, val longitude: String,
        val hourPillar: String, val direction: FortuneDirection, val target: JieTerm,
        val interval: List<Int>, val decade: String, val startYear: Int,
        val nominalAge: Int,
    ) {
        override fun toString(): String = note
    }

    @Test
    fun chartMatchesTheSelectedWenzhenBoundaryConvention() {
        val input = BirthInput(
            CalendarInput.Solar(2026, 2, 4), 4, sample.minute, sample.gender,
            PlaceInput.ManualLongitude(BigDecimal(sample.longitude)), false,
        )
        val chart = assertIs<CalculationOutcome.Success>(
            DefaultBaziEngine().calculate(CalculationRequest(input, null, CalculationSettings(), 0)),
        ).chart
        val source = "Warren 2026-11-17选择问真兼容口径；shots2三组输入及专业细盘；按截图经度重算，起运对照到截图所示小时"
        assertEquals(input, chart.input.original, source)
        assertEquals(FourPillars("乙巳", "己丑", "己酉", sample.hourPillar), chart.calendar.pillars, source)
        assertEquals(chart.time.dayHourTime, chart.time.termComparisonTime, source)
        assertEquals(sample.direction, chart.fortuneStart.direction, source)
        val start = assertIs<FortuneStartValue.Available>(chart.fortuneStart.value)
        assertEquals(sample.target, start.targetJie.term, source)
        val interval = start.interval
        assertEquals(sample.interval, listOf(interval.years, interval.months, interval.days, interval.hours), source)
        val firstDecade = assertNotNull(chart.luck).decades.single()
        assertEquals(sample.decade, firstDecade.pillar, source)
        assertEquals(sample.startYear, firstDecade.startYear, source)
        assertEquals(sample.startYear, start.startTime.year, source)
        assertEquals(sample.nominalAge, firstDecade.startAge, "2026-11-20已定农历年差虚岁；四组年龄与截图核对")
        assertEquals(sample.nominalAge + 9, firstDecade.endAge, source)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Sample>> = listOf(
            Sample("锦州04:00", 0, Gender.MALE, "121.13", "丙寅", FortuneDirection.BACKWARD,
                JieTerm.MINOR_COLD, listOf(9, 9, 27, 7), "戊子", 2035, 11),
            Sample("锦州04:04", 4, Gender.MALE, "121.13", "丙寅", FortuneDirection.BACKWARD,
                JieTerm.MINOR_COLD, listOf(9, 9, 27, 15), "戊子", 2035, 11),
            Sample("乌鲁木齐县04:04", 4, Gender.FEMALE, "87.41", "乙丑", FortuneDirection.FORWARD,
                JieTerm.START_OF_SPRING, listOf(0, 0, 11, 20), "庚寅", 2026, 1),
        ).map { arrayOf(it) }
    }
}
