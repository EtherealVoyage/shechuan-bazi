package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FortuneDirection
import io.github.etherealvoyage.bazi.core.model.FortuneStartInterval
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartOutcome
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.JieSide
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.math.BigDecimal
import java.lang.reflect.Proxy
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FortuneStartTest {
    private val ruleSource = "architecture 4.2；Warren 2026-11-09确认交节当刻归新节；精确秒仅验证程序规则"
    private val methodSource = "tyme4j 1.5.4四种Provider折算规则；独立算术，交节时间取库仅用于算法规则测试"
    private val adapter = TymeCalendarAdapter()

    @Test
    fun fourMethodsRetainTheirDifferentRoundingAndCalendarEndTimes() {
        val term = springBoundary()
        val birth = term.minusDays(3).minusHours(7).minusMinutes(19).minusSeconds(30)
        assertEquals(LocalDate.of(2026, 1, 31), birth.toLocalDate(), methodSource)
        assertEquals(20, birth.hour, methodSource)
        val expectations = mapOf(
            FortuneStartMethod.TRADITIONAL_SECONDS to
                (FortuneStartInterval(1, 1, 6, 15, 0) to LocalDateTime.of(2027, 3, 10, 11, birth.minute, birth.second)),
            FortuneStartMethod.WHOLE_DAY_HOUR to
                (FortuneStartInterval(1, 1, 10, 0, 0) to LocalDateTime.of(2027, 3, 13, 20, birth.minute, birth.second)),
            FortuneStartMethod.MINUTE to
                (FortuneStartInterval(1, 1, 6, 14, 0) to LocalDateTime.of(2027, 3, 10, 10, birth.minute, birth.second)),
            FortuneStartMethod.CHINA95 to
                (FortuneStartInterval(1, 1, 6, 0, 0) to LocalDateTime.of(2027, 3, 9, 20, birth.minute, birth.second)),
        )
        for ((method, expected) in expectations) {
            val (pillars, fortune) = adapter.fortuneStart(
                HkoJieReferenceTest.context(birth), Gender.FEMALE, ZiHourRule.NEXT_DAY_AT_23, method,
            )
            assertEquals("乙巳", pillars.pillars.year, methodSource)
            assertEquals(FortuneDirection.FORWARD, fortune.direction, methodSource)
            assertEquals(method, fortune.method, methodSource)
            val available = assertIs<FortuneStartValue.Available>(fortune.value, methodSource)
            assertEquals(JieTerm.START_OF_SPRING, available.targetJie.term, methodSource)
            assertEquals(Duration.ofDays(3).plusHours(7).plusMinutes(19).plusSeconds(30), available.targetJie.distance, methodSource)
            assertEquals(expected.first, available.interval, methodSource)
            assertEquals(expected.second, available.startTime, methodSource)
        }
    }

    @Test
    fun startDateAddsIntervalToSolarBirthTime() {
        val term = springBoundary()
        val comparisonTime = term.minusHours(2)
        val solarBirthTime = term.minusHours(1)
        for (method in FortuneStartMethod.entries) {
            val (pillars, fortune) = adapter.fortuneStart(
                HkoJieReferenceTest.context(comparisonTime, solarBirthTime),
                Gender.FEMALE, ZiHourRule.NEXT_DAY_AT_23, method,
            )
            val available = assertIs<FortuneStartValue.Available>(fortune.value, methodSource)
            val days = if (method == FortuneStartMethod.WHOLE_DAY_HOUR) 0 else 5
            assertEquals("乙巳", pillars.pillars.year, methodSource)
            assertEquals(FortuneDirection.FORWARD, fortune.direction, methodSource)
            assertEquals(JieTerm.START_OF_SPRING, available.targetJie.term, methodSource)
            assertEquals(FortuneStartInterval(0, 0, days, 0, 0), available.interval, "$method；$methodSource")
            assertEquals(solarBirthTime.plusDays(days.toLong()), available.startTime, "$method；$methodSource")
        }
    }

    @Test
    fun solarComparisonSelectsATargetInTheChosenDirectionForEveryMethod() {
        val source = "Warren选择问真兼容节气比较；经度跨立春时目标节和距离必须共用同一出生时间"
        for (longitude in listOf("87.41", "121.13", "180")) {
            for (gender in Gender.entries) {
                for (method in FortuneStartMethod.entries) {
                    val input = SexagenaryReference.input(LocalDateTime.of(2026, 2, 4, 4, 4)).copy(
                        gender = gender, place = PlaceInput.ManualLongitude(BigDecimal(longitude)),
                    )
                    val result = assertIs<FortuneStartOutcome.Valid>(FortuneStartCalculator().calculate(input, method = method))
                    val start = assertIs<FortuneStartValue.Available>(result.fortuneStart.value)
                    val birth = result.calendar.termComparisonTime
                    assertEquals(birth, result.calendar.dayHourTime, source)
                    val expectedDirection = if ((result.calendar.pillars.year[0] in "甲丙戊庚壬") == (gender == Gender.MALE)) {
                        FortuneDirection.FORWARD
                    } else FortuneDirection.BACKWARD
                    assertEquals(expectedDirection, result.fortuneStart.direction, source)
                    val distance = if (expectedDirection == FortuneDirection.FORWARD) {
                        Duration.between(birth, start.targetJie.time)
                    } else Duration.between(start.targetJie.time, birth)
                    assertTrue(!distance.isNegative, "$longitude；$gender；$method；$source")
                    assertEquals(distance, start.targetJie.distance, source)
                }
            }
        }
    }

    @Test
    fun westernLongitudeUsesPreSpringYearAndForwardTarget() {
        val input = SexagenaryReference.input(LocalDateTime.of(2026, 2, 4, 4, 4)).copy(
            place = PlaceInput.ManualLongitude(BigDecimal("87.6")),
        )
        val result = assertIs<FortuneStartOutcome.Valid>(FortuneStartCalculator().calculate(input))
        val available = assertIs<FortuneStartValue.Available>(result.fortuneStart.value)
        assertEquals("乙巳", result.calendar.pillars.year)
        assertEquals("己丑", result.calendar.pillars.month)
        assertEquals(FortuneDirection.FORWARD, result.fortuneStart.direction)
        assertEquals(JieTerm.START_OF_SPRING, available.targetJie.term)
        assertTrue(checkNotNull(result.time.standardTime) > available.targetJie.time)
        assertTrue(result.time.termComparisonTime < available.targetJie.time)
        assertTrue(result.time.dayHourTime < available.targetJie.time)
        assertTrue(available.interval.days > 0)
    }

    @Test
    fun allJieBoundariesSelectTheConfirmedTargetForBothGenders() {
        for (case in HkoJieReferenceTest.cases()) {
            val sample = case.single()
            val beforeDate = LocalDate.parse(sample.date).minusDays(1).atTime(12, 0)
            val reference = adapter.fourPillars(HkoJieReferenceTest.context(beforeDate), ZiHourRule.NEXT_DAY_AT_23)
            val term = assertIs<JieSide.Available>(reference.solarTerms.next).time
            for (offset in listOf(-1L, 0L, 1L)) {
                val birth = term.plusSeconds(offset)
                val year = if (offset < 0) sample.beforeYear else sample.year
                for (gender in Gender.entries) {
                    val forward = (year.first() in "甲丙戊庚壬") == (gender == Gender.MALE)
                    for (method in FortuneStartMethod.entries) {
                        val (pillars, fortune) = adapter.fortuneStart(
                            HkoJieReferenceTest.context(birth), gender, ZiHourRule.NEXT_DAY_AT_23, method,
                        )
                        assertEquals(year, pillars.pillars.year, ruleSource)
                        assertEquals(if (forward) FortuneDirection.FORWARD else FortuneDirection.BACKWARD, fortune.direction, ruleSource)
                        val available = assertIs<FortuneStartValue.Available>(fortune.value, ruleSource)
                        val expectedTerm = when {
                            forward && offset < 0 -> sample.term
                            forward -> JieTerm.entries[(sample.term.ordinal + 1) % 12]
                            offset < 0 -> JieTerm.entries[(sample.term.ordinal + 11) % 12]
                            else -> sample.term
                        }
                        assertEquals(expectedTerm, available.targetJie.term, ruleSource)
                        if (!forward && offset == 0L) {
                            assertEquals(Duration.ZERO, available.targetJie.distance, ruleSource)
                            assertEquals(FortuneStartInterval(0, 0, 0, 0, 0), available.interval, ruleSource)
                            assertEquals(birth, available.startTime, ruleSource)
                        }
                        if (!forward && offset == 1L && method == FortuneStartMethod.TRADITIONAL_SECONDS) {
                            assertEquals(FortuneStartInterval(0, 0, 0, 0, 2), available.interval, ruleSource)
                            assertEquals(birth.plusMinutes(2), available.startTime, ruleSource)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun rangeEdgesReturnExplicitMissingData() {
        val first = HkoJieReferenceTest.context(LocalDateTime.of(1600, 1, 1, 0, 0))
        val last = HkoJieReferenceTest.context(LocalDateTime.of(2200, 12, 31, 23, 59))
        // 1600-01-01 立春前属己亥年（阴年）：男命逆排缺 1599 年大雪，女命顺排取 1600 年小寒。
        val firstBackward = adapter.fortuneStart(first, Gender.MALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS).second
        val firstForward = adapter.fortuneStart(first, Gender.FEMALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS).second
        // 2200-12-31 立春后属庚申年（阳年）：男命顺排缺 2201 年小寒，女命逆排起运落入 2201 年越界。
        val lastForward = adapter.fortuneStart(last, Gender.MALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS).second
        val lastBackward = adapter.fortuneStart(last, Gender.FEMALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS).second
        assertEquals(FortuneStartValue.MissingTargetJie, firstBackward.value, ruleSource)
        assertIs<FortuneStartValue.Available>(firstForward.value, ruleSource)
        assertEquals(FortuneStartValue.MissingTargetJie, lastForward.value, ruleSource)
        assertIs<FortuneStartValue.StartOutsideSupportedRange>(lastBackward.value, ruleSource)
    }

    @Test
    fun outsideRangeRetainsTheCalculatedEndTime() {
        val birth = LocalDateTime.of(2200, 12, 31, 23, 59)
        val fortune = adapter.fortuneStart(
            HkoJieReferenceTest.context(birth), Gender.FEMALE, ZiHourRule.NEXT_DAY_AT_23,
            FortuneStartMethod.TRADITIONAL_SECONDS,
        ).second
        val outside = assertIs<FortuneStartValue.StartOutsideSupportedRange>(fortune.value)
        val seconds = outside.targetJie.distance.seconds
        val years = seconds / 259200
        val months = seconds % 259200 / 21600
        val days = seconds % 21600 / 720
        val hours = seconds % 720 / 30
        val minutes = seconds % 30 * 2
        val expected = birth.withDayOfMonth(1).plusYears(years).plusMonths(months)
            .plusDays(birth.dayOfMonth - 1L + days).plusHours(hours).plusMinutes(minutes)
        assertEquals(expected, outside.startTime, methodSource)
        assertTrue(expected.year > 2200)
    }

    @Test
    fun providerIsRestoredWhenLibraryCalculationThrows() {
        // 测试会替换库的全局算法来模拟异常，须拿到适配器用的同一把锁，其他排盘才不会碰到临时算法。
        val sharedLock = TymeCalendarAdapter::class.java.getDeclaredField("calendarLock")
            .apply { isAccessible = true }.get(null)
        synchronized(sharedLock) {
            val childProvider = Class.forName("com.tyme.eightchar.ChildLimit").getField("provider")
            val hourProvider = Class.forName("com.tyme.lunar.LunarHour").getField("provider")
            val originalChildProvider = childProvider.get(null)
            val originalHourProvider = hourProvider.get(null)
            val failure = IllegalStateException("起运库异常恢复测试")
            val throwingProvider = Proxy.newProxyInstance(
                hourProvider.type.classLoader, arrayOf(hourProvider.type),
            ) { _, _, _ -> throw failure }
            try {
                hourProvider.set(null, throwingProvider)
                val thrown = assertFailsWith<IllegalStateException> {
                    adapter.fortuneStart(
                        HkoJieReferenceTest.context(LocalDateTime.of(2026, 2, 1, 12, 0)),
                        Gender.FEMALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.CHINA95,
                    )
                }
                assertSame(failure, thrown)
                assertSame(originalChildProvider, childProvider.get(null))
            } finally {
                hourProvider.set(null, originalHourProvider)
                childProvider.set(null, originalChildProvider)
            }
            val recovered = TymeCalendarAdapter().fortuneStart(
                HkoJieReferenceTest.context(LocalDateTime.of(2026, 2, 1, 12, 0)),
                Gender.FEMALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.MINUTE,
            ).second
            assertIs<FortuneStartValue.Available>(recovered.value)
            assertEquals(FortuneStartMethod.MINUTE, recovered.method)
            assertSame(originalChildProvider, childProvider.get(null))
        }
    }

    @Test
    fun publicCalculationUsesTermTimeAndPreservesInput() {
        val time = LocalDateTime.of(2026, 2, 4, 4, 5)
        val input = SexagenaryReference.input(time)
        val calculator = FortuneStartCalculator()
        val direct = assertIs<FortuneStartOutcome.Valid>(calculator.calculate(input))
        assertEquals(input, direct.input.original)
        assertNull(direct.time.standardTime)
        assertEquals(TermBasis.DIRECT_INPUT, direct.time.termBasis)
        assertEquals(FortuneStartMethod.TRADITIONAL_SECONDS, direct.fortuneStart.method)
        val westInput = input.copy(place = PlaceInput.ManualLongitude(BigDecimal.ZERO))
        val eastInput = input.copy(place = PlaceInput.ManualLongitude(BigDecimal("180")))
        val west = assertIs<FortuneStartOutcome.Valid>(calculator.calculate(westInput))
        val east = assertIs<FortuneStartOutcome.Valid>(calculator.calculate(eastInput))
        assertEquals(westInput, west.input.original)
        assertEquals(eastInput, east.input.original)
        assertEquals(west.time.standardTime, east.time.standardTime)
        assertNotEquals(west.time.termComparisonTime, east.time.termComparisonTime)
        assertNotEquals(west.time.dayHourTime, east.time.dayHourTime)
        // 问真兼容规则把年月、顺逆及目标节也改用真太阳时，经度变化可以改变方向。
        assertEquals(FortuneDirection.FORWARD, west.fortuneStart.direction, ruleSource)
        assertEquals(FortuneDirection.BACKWARD, east.fortuneStart.direction, ruleSource)
        assertEquals(west.fortuneStart.method, east.fortuneStart.method, ruleSource)
        val westValue = assertIs<FortuneStartValue.Available>(west.fortuneStart.value)
        val eastValue = assertIs<FortuneStartValue.Available>(east.fortuneStart.value)
        assertEquals(westValue.targetJie.term, eastValue.targetJie.term, ruleSource)
        assertEquals(westValue.targetJie.time, eastValue.targetJie.time, ruleSource)
        // 手算（3天1年、1天4月、1时辰=2小时=10天）：经度0的真太阳时约前一天19:51，距立春04:02约8小时11分，
        // 8小时=4时辰=40天=1月10天，11分约22小时，得1月10天22时；
        // 经度180的真太阳时约07:51，距04:02约3小时49分，约1.9时辰=19天2时。
        assertEquals(FortuneStartInterval(0, 1, 10, 22, 0), westValue.interval, ruleSource)
        assertEquals(FortuneStartInterval(0, 0, 19, 2, 0), eastValue.interval, ruleSource)
        val invalid = input.copy(daylightSaving = true)
        assertEquals(
            listOf(InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST)),
            assertIs<FortuneStartOutcome.Invalid>(calculator.calculate(invalid)).issues,
        )
    }

    @Test
    fun providersAreIsolatedAcrossInstancesAndConcurrentCalls() {
        val birth = springBoundary().minusDays(3).minusHours(7).minusMinutes(19).minusSeconds(30)
        val expected = mapOf(
            FortuneStartMethod.TRADITIONAL_SECONDS to FortuneStartInterval(1, 1, 6, 15, 0),
            FortuneStartMethod.WHOLE_DAY_HOUR to FortuneStartInterval(1, 1, 10, 0, 0),
            FortuneStartMethod.MINUTE to FortuneStartInterval(1, 1, 6, 14, 0),
            FortuneStartMethod.CHINA95 to FortuneStartInterval(1, 1, 6, 0, 0),
        )
        val adapters = List(4) { TymeCalendarAdapter() }
        val tasks = (0 until 96).map { index ->
            Callable {
                val method = FortuneStartMethod.entries[index % FortuneStartMethod.entries.size]
                val rule = ZiHourRule.entries[(index / FortuneStartMethod.entries.size) % ZiHourRule.entries.size]
                val fortune = adapters[(index / 2) % adapters.size]
                    .fortuneStart(HkoJieReferenceTest.context(birth), Gender.FEMALE, rule, method).second
                assertEquals(method, fortune.method, methodSource)
                assertEquals(FortuneDirection.FORWARD, fortune.direction, methodSource)
                assertEquals(expected.getValue(method), assertIs<FortuneStartValue.Available>(fortune.value).interval, methodSource)
            }
        }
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

    private fun springBoundary(): LocalDateTime {
        val before = adapter.fourPillars(
            HkoJieReferenceTest.context(LocalDateTime.of(2026, 2, 3, 12, 0)),
            ZiHourRule.NEXT_DAY_AT_23,
        )
        val boundary = assertIs<JieSide.Available>(before.solarTerms.next)
        assertEquals(JieTerm.START_OF_SPRING, boundary.term, ruleSource)
        return boundary.time
    }
}
