package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.JieSide
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TermDistance
import io.github.etherealvoyage.bazi.core.model.TermDistanceUnit
import io.github.etherealvoyage.bazi.core.model.TimeContext
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(Parameterized::class)
class HkoJieReferenceTest(private val sample: Sample) {
    data class Sample(val date: String, val time: String, val beforeYear: String, val beforeMonth: String, val year: String, val month: String, val term: JieTerm) {
        override fun toString(): String = term.name
    }

    @Test
    fun jieDatesAndPillarsMatchIndependentHkoReference() {
        // 此处核对日期及年月变化；取前后一天的中午，避开未知的分钟舍入和精确交节时刻。
        val date = LocalDate.parse(sample.date)
        val calculator = FourPillarsCalculator()
        val before = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(SexagenaryReference.input(date.minusDays(1).atTime(12, 0)))).calendar
        val after = assertIs<FourPillarsOutcome.Valid>(calculator.calculate(SexagenaryReference.input(date.plusDays(1).atTime(12, 0)))).calendar
        assertEquals(sample.beforeYear, before.pillars.year, SOURCE)
        assertEquals(sample.beforeMonth, before.pillars.month, SOURCE)
        assertEquals(sample.year, after.pillars.year, SOURCE)
        assertEquals(sample.month, after.pillars.month, SOURCE)
        val next = assertIs<JieSide.Available>(before.solarTerms.next)
        val previous = assertIs<JieSide.Available>(after.solarTerms.previous)
        assertEquals(sample.term, next.term, SOURCE)
        assertEquals(sample.term, previous.term, SOURCE)
        assertEquals(date, next.time.toLocalDate(), SOURCE)
        assertEquals(date, previous.time.toLocalDate(), SOURCE)
        assertEquals(JieTerm.entries[(sample.term.ordinal + 11) % 12], assertIs<JieSide.Available>(before.solarTerms.previous).term, SOURCE)
        assertEquals(JieTerm.entries[(sample.term.ordinal + 1) % 12], assertIs<JieSide.Available>(after.solarTerms.next).term, SOURCE)
    }

    @Test
    fun jieTimesMatchHkoPublishedMinutes() {
        val expected = LocalDateTime.parse("${sample.date}T${sample.time}")
        val input = SexagenaryReference.input(expected.toLocalDate().minusDays(1).atTime(12, 0))
        val result = assertIs<FourPillarsOutcome.Valid>(FourPillarsCalculator().calculate(input)).calendar
        val actual = assertIs<JieSide.Available>(result.solarTerms.next).time
        assertTrue(Duration.between(expected, actual).abs() < Duration.ofMinutes(1), "$MINUTE_SOURCE；参考=$expected，实际=$actual")
    }

    @Test
    fun exactLibraryJieBoundaryFollowsConfirmedProductRule() {
        // 边界取自被测库，只验证当刻归新节的产品规则，不能据此证明天文时刻秒级准确。
        val date = LocalDate.parse(sample.date)
        val adapter = TymeCalendarAdapter()
        val reference = adapter.fourPillars(context(date.minusDays(1).atTime(12, 0)), ZiHourRule.NEXT_DAY_AT_23)
        val boundary = assertIs<JieSide.Available>(reference.solarTerms.next).time
        val before = adapter.fourPillars(context(boundary.minusSeconds(1)), ZiHourRule.NEXT_DAY_AT_23)
        val at = adapter.fourPillars(context(boundary), ZiHourRule.NEXT_DAY_AT_23)
        val after = adapter.fourPillars(context(boundary.plusSeconds(1)), ZiHourRule.NEXT_DAY_AT_23)
        assertEquals(sample.beforeYear, before.pillars.year, RULE_SOURCE)
        assertEquals(sample.beforeMonth, before.pillars.month, RULE_SOURCE)
        for (result in listOf(at, after)) {
            assertEquals(sample.year, result.pillars.year, RULE_SOURCE)
            assertEquals(sample.month, result.pillars.month, RULE_SOURCE)
            assertEquals(sample.term, assertIs<JieSide.Available>(result.solarTerms.previous).term, RULE_SOURCE)
            assertEquals(JieTerm.entries[(sample.term.ordinal + 1) % 12], assertIs<JieSide.Available>(result.solarTerms.next).term, RULE_SOURCE)
        }
        assertEquals(Duration.ofSeconds(1), assertIs<JieSide.Available>(before.solarTerms.next).distance, RULE_SOURCE)
        val current = assertIs<JieSide.Available>(at.solarTerms.previous)
        assertEquals(Duration.ZERO, current.distance, RULE_SOURCE)
        assertEquals(TermDistance(0, TermDistanceUnit.MINUTES), current.displayDistance, RULE_SOURCE)
        assertEquals(Duration.ofSeconds(1), assertIs<JieSide.Available>(after.solarTerms.previous).distance, RULE_SOURCE)
    }

    companion object {
        private const val SOURCE = "HKO 24SolarTerms_2026.xml十二节日期；T2026c.txt丙午锚点；天干地支表四起月；本用例核对日期及年月，不证明秒级天文准确"
        private const val RULE_SOURCE = "Warren 2026-11-09确认：交节当刻归新节、前侧距离0；时刻取库，仅作产品规则测试，不是独立天文秒级证明"
        private const val MINUTE_SOURCE = "HKO 24SolarTerms_2026.xml十二节分钟值；项目对照阈值小于1分钟，舍入未知，不代表秒级天文准确"

        // 人工拆开两条时间路径以测试适配器；完整换算另由 MixedTimeReferenceTest 验证。
        internal fun context(termTime: LocalDateTime, dayHourTime: LocalDateTime = termTime): TimeContext = TimeContext(
            SexagenaryReference.input(termTime).date, termTime, termTime, termTime, dayHourTime,
            TermBasis.LOCAL_TRUE_SOLAR, Duration.ZERO, Duration.ZERO, false,
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Sample>> = listOf(
            Sample("2026-01-05", "16:23", "乙巳", "戊子", "乙巳", "己丑", JieTerm.MINOR_COLD),
            Sample("2026-02-04", "04:02", "乙巳", "己丑", "丙午", "庚寅", JieTerm.START_OF_SPRING),
            Sample("2026-03-05", "21:59", "丙午", "庚寅", "丙午", "辛卯", JieTerm.AWAKENING_OF_INSECTS),
            Sample("2026-04-05", "02:40", "丙午", "辛卯", "丙午", "壬辰", JieTerm.PURE_BRIGHTNESS),
            Sample("2026-05-05", "19:49", "丙午", "壬辰", "丙午", "癸巳", JieTerm.START_OF_SUMMER),
            Sample("2026-06-05", "23:48", "丙午", "癸巳", "丙午", "甲午", JieTerm.GRAIN_IN_EAR),
            Sample("2026-07-07", "09:57", "丙午", "甲午", "丙午", "乙未", JieTerm.MINOR_HEAT),
            Sample("2026-08-07", "19:43", "丙午", "乙未", "丙午", "丙申", JieTerm.START_OF_AUTUMN),
            Sample("2026-09-07", "22:41", "丙午", "丙申", "丙午", "丁酉", JieTerm.WHITE_DEW),
            Sample("2026-10-08", "14:29", "丙午", "丁酉", "丙午", "戊戌", JieTerm.COLD_DEW),
            Sample("2026-11-07", "17:52", "丙午", "戊戌", "丙午", "己亥", JieTerm.START_OF_WINTER),
            Sample("2026-12-07", "10:53", "丙午", "己亥", "丙午", "庚子", JieTerm.MAJOR_SNOW),
        ).map { arrayOf(it) }
    }
}

// 其他年份只核对节名、日期和分钟：HKO 分钟级 XML 仅约 2019—2028 年，更早或更远的年份只有日历文本里的日期。
@RunWith(Parameterized::class)
class HkoJieOtherYearsReferenceTest(private val sample: Sample) {
    data class Sample(val term: JieTerm, val date: String, val minute: String?, val source: String) {
        override fun toString(): String = "$date ${term.name}"
    }

    @Test
    fun jieMatchesHko() {
        // 取交节日前后一天中午查前后节，避开精确交节时刻；日期资料只证明落在哪一天，分钟资料再核分钟。
        val date = LocalDate.parse(sample.date)
        val before = FourPillarsCalculator().calculate(SexagenaryReference.input(date.minusDays(1).atTime(12, 0)))
        val after = FourPillarsCalculator().calculate(SexagenaryReference.input(date.plusDays(1).atTime(12, 0)))
        val next = assertIs<JieSide.Available>(assertIs<FourPillarsOutcome.Valid>(before).calendar.solarTerms.next)
        val previous = assertIs<JieSide.Available>(assertIs<FourPillarsOutcome.Valid>(after).calendar.solarTerms.previous)
        assertEquals(sample.term, next.term, sample.source)
        assertEquals(date, next.time.toLocalDate(), sample.source)
        assertEquals(sample.term, previous.term, sample.source)
        assertEquals(date, previous.time.toLocalDate(), sample.source)
        val minute = sample.minute ?: return
        val expected = LocalDateTime.parse("${sample.date}T$minute")
        assertTrue(Duration.between(expected, next.time).abs() < Duration.ofMinutes(1), "${sample.source}；参考=$expected，实际=${next.time}")
    }

    companion object {
        private fun xml(year: Int) = "HKO 24SolarTerms_$year.xml 分钟值（2026-11-11 读取）；阈值小于1分钟，舍入未知，不代表秒级天文准确"
        private fun text(year: Int) = "HKO T${year}c.txt 公历与农历对照表节气日期（2026-11-11 读取）；仅日期级核对"

        private fun year(year: Int, entries: String, minutes: Boolean): List<Sample> =
            entries.split(";").map { it.trim() }.mapIndexed { index, entry ->
                val parts = entry.split(" ")
                Sample(JieTerm.entries[index], "$year-${parts[0]}", parts.getOrNull(1), if (minutes) xml(year) else text(year))
            }

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Sample>> = (
            year(2019, "01-05 23:39; 02-04 11:14; 03-06 05:10; 04-05 09:51; 05-06 03:03; 06-06 07:06; 07-07 17:21; 08-08 03:13; 09-08 06:17; 10-08 22:06; 11-08 01:24; 12-07 18:18", true) +
                year(2024, "01-06 04:49; 02-04 16:27; 03-05 10:23; 04-04 15:02; 05-05 08:10; 06-05 12:10; 07-06 22:20; 08-07 08:09; 09-07 11:11; 10-08 03:00; 11-07 06:20; 12-06 23:17", true) +
                year(2028, "01-06 03:55; 02-04 15:31; 03-05 09:25; 04-04 14:03; 05-05 07:12; 06-05 11:16; 07-06 21:30; 08-07 07:21; 09-07 10:22; 10-08 02:09; 11-07 05:27; 12-06 22:25", true) +
                year(1901, "01-06; 02-04; 03-06; 04-05; 05-06; 06-06; 07-08; 08-08; 09-08; 10-09; 11-08; 12-08", false) +
                year(1950, "01-06; 02-04; 03-06; 04-05; 05-06; 06-06; 07-08; 08-08; 09-08; 10-09; 11-08; 12-08", false) +
                year(1986, "01-05; 02-04; 03-06; 04-05; 05-06; 06-06; 07-07; 08-08; 09-08; 10-08; 11-08; 12-07", false) +
                year(2100, "01-05; 02-04; 03-05; 04-05; 05-05; 06-05; 07-07; 08-07; 09-07; 10-08; 11-07; 12-07", false)
            ).map { arrayOf(it) }
    }
}
