package io.github.etherealvoyage.bazi.core

import io.github.etherealvoyage.bazi.core.calendar.AuxiliaryCalculator
import io.github.etherealvoyage.bazi.core.calendar.FortuneStartCalculator
import io.github.etherealvoyage.bazi.core.calendar.FourPillarsCalculator
import io.github.etherealvoyage.bazi.core.calendar.PillarAnalysisCalculator
import io.github.etherealvoyage.bazi.core.calendar.PillarRelations
import io.github.etherealvoyage.bazi.core.calendar.TymeCalendarAdapter
import io.github.etherealvoyage.bazi.core.model.AuxiliaryOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationRequest
import io.github.etherealvoyage.bazi.core.model.CalculationSettings
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.FortuneDirection
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartOutcome
import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PillarAnalysisOutcome
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.RelationRule
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.math.BigDecimal
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// 入口测试只核对汇总是否一致、设置是否原样带回、各部分是否出自同一组合盘；各项算法的独立预期在各自的测试里。
class BaziEngineTest {
    private val engine = DefaultBaziEngine()

    private fun input(gender: Gender = Gender.MALE, place: PlaceInput = PlaceInput.ManualLongitude(BigDecimal("116.4")), dst: Boolean = false) =
        BirthInput(CalendarInput.Solar(1998, 6, 24), 12, 0, gender, place, dst)

    private fun success(request: CalculationRequest) = assertIs<CalculationOutcome.Success>(engine.calculate(request)).chart

    @Test
    fun chartCombinesAllPartsFromOnePillarSet() {
        val chart = success(CalculationRequest(input(), null, CalculationSettings()))
        val separate = assertIs<FourPillarsOutcome.Valid>(FourPillarsCalculator().calculate(input()))
        assertEquals(separate.calendar, chart.calendar)
        assertEquals(separate.time, chart.time)
        val start = assertIs<FortuneStartOutcome.Valid>(FortuneStartCalculator().calculate(input()))
        assertEquals(start.fortuneStart, chart.fortuneStart)
        assertEquals(chart.calendar.pillars.day[0].toString(), chart.analysis.dayMaster)
        assertEquals(10, assertNotNull(chart.luck).decades.size)
    }

    @Test
    fun solarTimeCrossingMidnightUsesCombinedPillarsEverywhere() {
        // 乌鲁木齐 87.6°E 北京时间 00:30：真太阳时约前一天 22:20，所有节气和日时判断都按当地真太阳时。
        val west = BirthInput(CalendarInput.Solar(1990, 5, 2), 0, 30, Gender.FEMALE, PlaceInput.ManualLongitude(BigDecimal("87.6")), false)
        val chart = success(CalculationRequest(west, null, CalculationSettings()))
        assertEquals(1, chart.time.dayHourTime.dayOfMonth)
        assertEquals(1, chart.time.termComparisonTime.dayOfMonth)
        val analysis = assertIs<PillarAnalysisOutcome.Valid>(PillarAnalysisCalculator().calculate(west))
        val auxiliary = assertIs<AuxiliaryOutcome.Valid>(AuxiliaryCalculator().calculate(west))
        assertEquals(analysis.calendar.pillars, chart.calendar.pillars)
        assertEquals(analysis.analysis, chart.analysis)
        assertEquals(auxiliary.auxiliary, chart.auxiliary)
        assertEquals(PillarRelations.find(chart.calendar.pillars, TymeCalendarAdapter()), chart.relations)
        // 女命庚午阳年逆行，大运从月柱往前排。
        assertEquals(FortuneDirection.BACKWARD, chart.fortuneStart.direction)
    }

    @Test
    fun lunarInputAndWarningsAreCarried() {
        val lunar = BirthInput(CalendarInput.Lunar(LunarDate(2020, 4, 10, true)), 14, 0, Gender.MALE, PlaceInput.DirectSolar, false)
        val chart = success(CalculationRequest(lunar, null, CalculationSettings()))
        assertEquals(LunarDate(2020, 4, 10, true), chart.input.lunarDate)
        assertEquals(lunar, chart.input.original)
        val dst = success(CalculationRequest(BirthInput(CalendarInput.Solar(1988, 7, 10), 10, 0, Gender.FEMALE,
            PlaceInput.ManualLongitude(BigDecimal("116.4")), true), null, CalculationSettings()))
        assertTrue(dst.time.dstApplied)
        assertTrue(InputWarning.DAYLIGHT_SAVING_DATE_NOTICE in dst.input.warnings)
    }

    @Test
    fun unresolvedCountyIsInvalid() {
        val county = PlaceInput.County("geonames", "v1", "1", "某县", "某省/某市/某县")
        val invalid = assertIs<CalculationOutcome.Invalid>(engine.calculate(CalculationRequest(input(place = county), null, CalculationSettings())))
        assertTrue(invalid.issues.any { it.code == InputIssueCode.PLACE_NOT_RESOLVED })
        assertIs<CalculationOutcome.Success>(engine.calculate(CalculationRequest(input(place = county), BigDecimal("116.4"), CalculationSettings())))
    }

    @Test
    fun negativeThroughIndexIsProgrammingError() {
        assertFailsWith<IllegalArgumentException> {
            engine.calculate(CalculationRequest(input(), null, CalculationSettings(), fortunesThroughIndex = -1))
        }
    }

    @Test
    fun hugeThroughIndexStopsAtSupportedRange() {
        // 1998 出生 2002 起运，支持范围扩至 2200 年后最多可展开 20 步大运（2002–2201，第 21 步 2202 越界）。
        val luck = assertNotNull(success(CalculationRequest(input(), null, CalculationSettings(), fortunesThroughIndex = Int.MAX_VALUE - 1)).luck)
        assertEquals(20, luck.decades.size)
        assertEquals(19, luck.actualThroughIndex)
        assertFalse(luck.hasMore)
    }

    @Test
    fun settingsAreCarriedIntoResultAndChangeOutput() {
        val settings = CalculationSettings(ZiHourRule.MIDNIGHT, FortuneStartMethod.CHINA95)
        val chart = success(CalculationRequest(input(), null, settings))
        assertEquals(settings, chart.settings)
        assertEquals(ZiHourRule.MIDNIGHT, chart.calendar.ziHourRule)
        assertEquals(FortuneStartMethod.CHINA95, chart.fortuneStart.method)
    }

    @Test
    fun timeBasisIsReported() {
        val direct = success(CalculationRequest(input(place = PlaceInput.DirectSolar), null, CalculationSettings()))
        assertEquals(TermBasis.DIRECT_INPUT, direct.time.termBasis)
        val standard = success(CalculationRequest(input(), null, CalculationSettings()))
        assertEquals(TermBasis.LOCAL_TRUE_SOLAR, standard.time.termBasis)
        assertNotNull(standard.time.standardTime)
    }

    @Test
    fun invalidInputReturnsIssuesNotEmptyChart() {
        val bad = BirthInput(CalendarInput.Solar(2023, 2, 30), 12, 0, Gender.MALE, PlaceInput.DirectSolar, false)
        val invalid = assertIs<CalculationOutcome.Invalid>(engine.calculate(CalculationRequest(bad, null, CalculationSettings())))
        assertTrue(invalid.issues.any { it.field == InputField.DAY && it.code == InputIssueCode.INVALID_DAY })
    }

    @Test
    fun throughIndexControlsDecadeCount() {
        val five = assertNotNull(success(CalculationRequest(input(), null, CalculationSettings(), fortunesThroughIndex = 4)).luck)
        assertEquals(5, five.decades.size)
        assertTrue(five.hasMore)
        // 范围已扩至 2200 年：1998 出生跨 2100 仍可正常展开 20 步大运；2098 出生第 11 步跨 2200 时应截断在支持范围内。
        val expanded = assertNotNull(success(CalculationRequest(input(), null, CalculationSettings(), fortunesThroughIndex = 19)).luck)
        assertEquals(20, expanded.decades.size)
        assertTrue(expanded.decades.flatMap { it.years }.any { it.year > 2100 })
        val late = input().copy(date = CalendarInput.Solar(2098, 6, 24))
        val capped = assertNotNull(success(CalculationRequest(late, null, CalculationSettings(), fortunesThroughIndex = 19)).luck)
        assertTrue(capped.decades.size < 20)
        assertEquals(capped.decades.size - 1, capped.actualThroughIndex)
        assertEquals(false, capped.hasMore)
    }

    @Test
    fun relationsComeFromFinalPillars() {
        val chart = success(CalculationRequest(input(), null, CalculationSettings()))
        val pillars = with(chart.calendar.pillars) { listOf(year, month, day, hour) }
        for (relation in chart.relations) {
            // 天干关系（五合、四冲）看天干（第 1 字），其余都看地支（第 2 字）。
            val slot = if (relation.rule == RelationRule.STEM_FIVE_COMBINATION || relation.rule == RelationRule.STEM_CLASH) 0 else 1
            assertEquals(relation.positions.map { pillars[it.ordinal][slot].toString() }, relation.characters)
        }
    }

    @Test
    fun concurrentRequestsWithDifferentSettingsDoNotInterfere() {
        // 轮换出生、性别、子时和起运算法；先确认各组预期互不相同，串扰才会被发现。
        val requests = listOf(input(), input(gender = Gender.FEMALE),
            BirthInput(CalendarInput.Solar(2000, 3, 15), 23, 30, Gender.MALE, PlaceInput.ManualLongitude(BigDecimal("120")), false),
        ).flatMap { birth ->
            ZiHourRule.entries.flatMap { rule ->
                FortuneStartMethod.entries.map { method -> CalculationRequest(birth, null, CalculationSettings(rule, method)) }
            }
        }
        val expected = requests.associateWith { success(it) }
        assertEquals(requests.size, expected.values.map { it.settings to it.fortuneStart }.toSet().size)
        val engines = List(4) { DefaultBaziEngine() }
        val executor = Executors.newFixedThreadPool(8)
        try {
            val futures = (0 until 400).map { index ->
                val request = requests[(index * 7) % requests.size]
                executor.submit(Callable {
                    val chart = assertIs<CalculationOutcome.Success>(engines[index % engines.size].calculate(request)).chart
                    assertEquals(expected.getValue(request), chart)
                })
            }
            futures.forEach { it.get(120, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS))
        }
    }
}
