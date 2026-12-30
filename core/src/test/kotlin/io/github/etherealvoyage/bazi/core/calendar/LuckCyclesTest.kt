package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FlowYear
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.LuckCycles
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// 预期由干支序数和五行生克独立推出；年龄按农历年差，大运标立春年，流年标公历年（2026-11-20 Warren 确认）。
class LuckCyclesTest {
    private val adapter = TymeCalendarAdapter()

    private fun luck(
        termTime: LocalDateTime,
        gender: Gender,
        dayHourTime: LocalDateTime = termTime,
        method: FortuneStartMethod = FortuneStartMethod.TRADITIONAL_SECONDS,
        throughIndex: Int = 9,
    ) = adapter.fortune(HkoJieReferenceTest.context(termTime, dayHourTime), gender, ZiHourRule.NEXT_DAY_AT_23, method, throughIndex)

    @Test
    fun forwardDecadesFollowMonthPillarWithNominalAges() {
        // 1998 戊寅阳年男命顺行；芒种后小暑前，月柱戊午，大运从己未起顺排。
        val result = luck(LocalDateTime.of(1998, 6, 24, 12, 0), Gender.MALE)
        assertEquals("戊午", result.pillars.pillars.month)
        val cycles = assertNotNull(result.luck)
        assertEquals(10, cycles.decades.size)
        assertEquals(listOf("己未", "庚申", "辛酉", "壬戌", "癸亥", "甲子", "乙丑", "丙寅", "丁卯", "戊辰"), cycles.decades.map { it.pillar })
        assertDecadeArithmetic(cycles, 1998)
    }

    @Test
    fun backwardDecadesForYangYearFemale() {
        val result = luck(LocalDateTime.of(1998, 6, 24, 12, 0), Gender.FEMALE)
        val cycles = assertNotNull(result.luck)
        assertEquals(listOf("丁巳", "丙辰", "乙卯"), cycles.decades.take(3).map { it.pillar })
        assertDecadeArithmetic(cycles, 1998)
    }

    @Test
    fun startYearAndAgeComeFromFortuneStartDate() {
        // 手算：男命顺行到小暑（1998-07-07 上午）约 13 天，按 3 天 1 年约 4 年 4 个月，起运约 2002 年秋，虚岁 5。
        val male = assertNotNull(luck(LocalDateTime.of(1998, 6, 24, 12, 0), Gender.MALE).luck)
        assertEquals(2002, male.decades[0].startYear)
        assertEquals(5, male.decades[0].startAge)
        assertEquals((1998..2001).toList(), male.beforeStart.map { it.year })
        assertEquals(listOf(1, 2, 3, 4), male.beforeStart.map { it.age })
        // 手算：女命逆行到芒种（1998-06-06）约 18 天，约 6 年，起运 2004 年，虚岁 7。
        val female = assertNotNull(luck(LocalDateTime.of(1998, 6, 24, 12, 0), Gender.FEMALE).luck)
        assertEquals(2004, female.decades[0].startYear)
        assertEquals(7, female.decades[0].startAge)
        // 出生到起运前一年单列“起运前”，起运当年归第一步大运。
        assertEquals((1998..2003).toList(), female.beforeStart.map { it.year })
    }

    @Test
    fun novemberScreenshotIntervalStartsInNextGregorianYear() {
        val source = "screenshots/2026-11-12-14-15-43：1998-11-17 08:30女命，起运3年1月16天19时；已定日期规则将间隔加到出生时刻"
        val result = luck(LocalDateTime.of(1998, 11, 17, 8, 30), Gender.FEMALE)
        val start = assertIs<FortuneStartValue.Available>(result.start.value)
        assertEquals(listOf(3, 1, 16, 19),
            listOf(start.interval.years, start.interval.months, start.interval.days, start.interval.hours), source)
        assertEquals(LocalDate.of(2002, 1, 3), start.startTime.toLocalDate(), source)
        val cycles = assertNotNull(result.luck)
        val first = cycles.decades.first()
        assertEquals("壬戌", first.pillar, source)
        assertEquals(2001, first.startYear, source)
        assertEquals(4, first.startAge, "起运属于农历2001，2001−1998+1＝4；大运年份按立春所属年")
        assertEquals(listOf(2001, 2011, 2021), cycles.decades.take(3).map { it.startYear }, source)
        assertEquals(listOf(4, 14, 24), cycles.decades.take(3).map { it.startAge }, source)
        assertEquals((1998..2001).toList(), cycles.beforeStart.map { it.year }, source)
        assertEquals((2002..2011).toList(), first.years.map { it.year }, source)
        assertEquals((5..14).toList(), first.years.map { it.age }, "流年按公历年列，年龄为该年春节后虚岁")
    }

    @Test
    fun augustScreenshotIntervalKeepsLibraryMinutes() {
        // 问真截图写 9 时，库给 8 时 50 分。本测试只锁住库返回值和起运日期，结果接近时去查输入和算法设置。
        val result = luck(LocalDateTime.of(2025, 8, 8, 15, 20), Gender.MALE)
        val start = assertIs<FortuneStartValue.Available>(result.start.value)
        val interval = start.interval
        assertEquals(listOf(0, 4, 7, 8, 50), listOf(interval.years, interval.months, interval.days, interval.hours, interval.minutes), "截图起运0年4月7天9时；本库传统比例法差10分钟")
        assertEquals(LocalDateTime.of(2025, 12, 16, 0, 10), start.startTime)
        val first = assertNotNull(result.luck).decades.first()
        assertEquals(2025, first.startYear)
        assertEquals(1, first.startAge)
    }

    @Test
    fun afternoonScreenshotIntervalIsThreeQuarterYearWrittenAnotherWay() {
        // 问真2026-02-04两图按真太阳时15:52:32/15:56:32写起运9年8月30天12时/4时；
        // 本库同输入为9年9月0天12时56分/4时56分。月日按每月30天折算后等长；
        // 56分钟约合真实28秒，可能来自节气取整秒或问真只显示整点，未有定论，不据此改生产算法。
        val earlier = luck(LocalDateTime.of(2026, 2, 4, 15, 52, 32), Gender.MALE)
        val earlierStart = assertIs<FortuneStartValue.Available>(earlier.start.value)
        val earlierInterval = earlierStart.interval
        assertEquals(listOf(9, 9, 0, 12, 56),
            listOf(earlierInterval.years, earlierInterval.months, earlierInterval.days, earlierInterval.hours, earlierInterval.minutes),
            "截图写9年8月30天12时；本库为9年9月0天12时56分，月日等长，另有56分钟零头")
        assertEquals(LocalDateTime.of(2035, 11, 5, 4, 48, 32), earlierStart.startTime)
        val earlierFirst = assertNotNull(earlier.luck).decades.first()
        assertEquals(2035, earlierFirst.startYear)
        assertEquals(11, earlierFirst.startAge, "出生属农历2025，起运属农历2035，虚岁2035−2025+1＝11")

        val later = luck(LocalDateTime.of(2026, 2, 4, 15, 56, 32), Gender.MALE)
        val laterStart = assertIs<FortuneStartValue.Available>(later.start.value)
        val laterInterval = laterStart.interval
        assertEquals(listOf(9, 9, 0, 4, 56),
            listOf(laterInterval.years, laterInterval.months, laterInterval.days, laterInterval.hours, laterInterval.minutes),
            "截图写9年8月30天4时；输入晚4分钟，按传统比例折成起运少8小时")
        assertEquals(LocalDateTime.of(2035, 11, 4, 20, 52, 32), laterStart.startTime)
        val laterFirst = assertNotNull(later.luck).decades.first()
        assertEquals(2035, laterFirst.startYear)
        assertEquals(11, laterFirst.startAge)
    }

    @Test
    fun flowYearsUseGregorianYearEvenBeforeStartOfSpring() {
        // 1998-01-20 在立春前，年柱仍是丁丑；流年按公历年标，1998 年标戊寅。这是年份口径约定，不是年柱。
        val result = luck(LocalDateTime.of(1998, 1, 20, 12, 0), Gender.MALE)
        assertEquals("丁丑", result.pillars.pillars.year)
        val first = assertIs<FlowYear.Available>(assertNotNull(result.luck).beforeStart.first())
        assertEquals(1998, first.year)
        assertEquals("戊寅", first.pillar)
        assertEquals(2, first.age, "1998-01-20出生属农历1997，流年1998春节后为2虚岁")
    }

    @Test
    fun noDecadesWhenFortuneStartsAfter2200() {
        // 2200 年夏出生的顺行男命，起运落在 2201 年以后：不列大运，起运前年份超范围的只标缺段。
        val result = luck(LocalDateTime.of(2200, 6, 24, 12, 0), Gender.MALE)
        val cycles = assertNotNull(result.luck)
        assertTrue(cycles.decades.isEmpty())
        assertEquals(-1, cycles.actualThroughIndex)
        assertFalse(cycles.hasMore)
        assertTrue(cycles.beforeStart.filter { it.year > 2200 }.all { it is FlowYear.OutsideSupportedRange })
    }

    @Test
    fun noLuckWhenTargetJieIsOutsideRange() {
        // 2200-12-20 顺行要找 2201 年的小寒，超出支持范围，起运和大运都不生成。
        assertNull(luck(LocalDateTime.of(2200, 12, 20, 12, 0), Gender.MALE).luck)
    }

    @Test
    fun singleDecadeWhenThroughIndexIsZero() {
        val cycles = assertNotNull(luck(LocalDateTime.of(1998, 6, 24, 12, 0), Gender.MALE, throughIndex = 0).luck)
        assertEquals(listOf("己未"), cycles.decades.map { it.pillar })
        assertEquals(0, cycles.actualThroughIndex)
        assertTrue(cycles.hasMore)
    }

    @Test
    fun flowYearTenGodUsesFinalCombinedDayMaster() {
        // 节气时刻已过 23 点而真太阳时未到：库内部盘会换到次日，组合盘仍是当日，十神必须按组合盘日主。
        val result = luck(LocalDateTime.of(1998, 6, 24, 23, 30), Gender.MALE, dayHourTime = LocalDateTime.of(1998, 6, 24, 22, 50))
        val combinedDay = result.pillars.pillars.day
        assertEquals(SexagenaryReference.day(LocalDateTime.of(1998, 6, 24, 22, 50), ZiHourRule.NEXT_DAY_AT_23), combinedDay)
        assertNotEquals(SexagenaryReference.day(LocalDateTime.of(1998, 6, 24, 23, 30), ZiHourRule.NEXT_DAY_AT_23), combinedDay)
        val cycles = assertNotNull(result.luck)
        for (year in cycles.decades.flatMap { it.years } + cycles.beforeStart) {
            // 第十步会越过 2100 年，越界年份只标缺段，另由 yearsBeyond2100 用例核对。
            val available = year as? FlowYear.Available ?: continue
            assertEquals(tenGod(combinedDay[0], available.pillar[0]), available.stemTenGod, "${available.year}")
        }
    }

    @Test
    fun yearsBeyond2200AreMarkedMissingNotInvented() {
        val result = luck(LocalDateTime.of(2180, 3, 15, 12, 0), Gender.MALE)
        val cycles = assertNotNull(result.luck)
        assertTrue(cycles.decades.all { it.startYear <= 2200 })
        assertTrue(cycles.decades.size < 10)
        assertEquals(cycles.decades.size - 1, cycles.actualThroughIndex)
        assertEquals(9, cycles.requestedThroughIndex)
        assertFalse(cycles.hasMore)
        val years = cycles.decades.flatMap { it.years }
        assertTrue(years.filter { it.year > 2200 }.all { it is FlowYear.OutsideSupportedRange })
        assertTrue(years.filter { it.year <= 2200 }.all { it is FlowYear.Available })
        assertTrue(years.any { it.year > 2200 })
    }

    @Test
    fun modernChildFortuneSpansPast2100Cleanly() {
        val result = luck(LocalDateTime.of(2025, 8, 8, 15, 20), Gender.FEMALE, throughIndex = 9)
        val cycles = assertNotNull(result.luck)
        assertEquals(10, cycles.decades.size)
        val allYears = cycles.decades.flatMap { it.years }
        assertTrue(allYears.any { it.year > 2100 })
        assertTrue(allYears.all { it is FlowYear.Available })
        assertTrue(cycles.hasMore)
    }

    @Test
    fun hasMoreWhenNextDecadeStillInRange() {
        val cycles = assertNotNull(luck(LocalDateTime.of(1998, 6, 24, 12, 0), Gender.MALE, throughIndex = 2).luck)
        assertEquals(3, cycles.decades.size)
        assertTrue(cycles.hasMore)
    }

    @Test
    fun allFourStartMethodsProduceSamePillarsButMayShiftYears() {
        val pillars = FortuneStartMethod.entries.map { method ->
            val cycles = assertNotNull(luck(LocalDateTime.of(1998, 6, 24, 12, 0), Gender.MALE, method = method).luck)
            assertDecadeArithmetic(cycles, 1998)
            cycles.decades.map { it.pillar }
        }
        assertTrue(pillars.all { it == pillars[0] })
    }

    @Test
    fun agesUseLunarBirthYearWhenSolarTimeCrossesNewYear() {
        // 北京时间2026-01-01与西部真太阳时2025-12-31均属农历2025；起运前流年仍从公历2026开始。
        val birthTime = LocalDateTime.of(2026, 1, 1, 0, 10)
        val solarTime = LocalDateTime.of(2025, 12, 31, 22, 10)
        val context = HkoJieReferenceTest.context(birthTime, solarTime).copy(termComparisonTime = solarTime)
        val result = adapter.fortune(context, Gender.MALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS, 9)
        val cycles = assertNotNull(result.luck)
        assertEquals(birthTime, cycles.birthTime)
        val first = cycles.decades[0]
        assertEquals(adapter.toLunarDate(cycles.startTime.toLocalDate()).year - 2025 + 1, first.startAge)
        assertEquals(first.startAge + 9, first.endAge)
        val before = cycles.beforeStart
        if (before.isNotEmpty()) {
            assertEquals(2026, before.first().year)
            assertEquals(2, before.first().age)
        }
    }

    @Test
    fun startYearChangesAtSpringEvenWhileLunarYearStaysTheSame() {
        val boundary = assertIs<io.github.etherealvoyage.bazi.core.model.JieSide.Available>(
            adapter.fourPillars(HkoJieReferenceTest.context(LocalDateTime.of(2026, 2, 1, 12, 0)), ZiHourRule.NEXT_DAY_AT_23).solarTerms.next,
        ).time
        for ((offset, expectedYear) in listOf(-1L to 2025, 0L to 2026, 1L to 2026)) {
            val birth = boundary.plusSeconds(offset)
            val result = luck(birth, Gender.FEMALE, method = FortuneStartMethod.WHOLE_DAY_HOUR)
            val cycles = assertNotNull(result.luck)
            assertEquals(birth, cycles.startTime, "整天/时辰法在交节前后1秒间隔为零；只核交界规则，不作为独立天文真值")
            assertEquals(expectedYear, cycles.decades.first().startYear, "立春当秒进入新年，偏移$offset")
            assertEquals(1, cycles.decades.first().startAge, "春节前出生及起运均属农历2025")
            assertEquals(2026, cycles.decades.first().years.first().year)
            assertEquals(2, cycles.decades.first().years.first().age)
        }
    }

    @Test
    fun birthLunarYearUsesStandardDateWhenSolarTimeCrossesLunarNewYear() {
        val standard = LocalDateTime.of(2026, 2, 17, 0, 10)
        val solar = LocalDateTime.of(2026, 2, 16, 22, 10)
        val context = HkoJieReferenceTest.context(standard, solar).copy(termComparisonTime = solar)
        val cycles = assertNotNull(adapter.fortune(
            context, Gender.MALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS, 0,
        ).luck)
        assertEquals(standard, cycles.birthTime)
        assertEquals(2031, cycles.startTime.year)
        assertEquals(6, cycles.decades.single().startAge, "标准时已到2026春节；2031−2026+1＝6，不能用太阳时的农历2025")
        assertEquals(2031, cycles.decades.single().years.first().year)
        assertEquals(6, cycles.decades.single().years.first().age)
    }

    @Test
    fun early1901StartMayHave1900LabelWithoutLosingSupportedFlowYears() {
        val boundary = assertIs<io.github.etherealvoyage.bazi.core.model.JieSide.Available>(
            adapter.fourPillars(HkoJieReferenceTest.context(LocalDateTime.of(1901, 1, 1, 12, 0)), ZiHourRule.NEXT_DAY_AT_23).solarTerms.next,
        ).time
        val cycles = assertNotNull(luck(boundary, Gender.FEMALE, throughIndex = 0).luck)
        assertEquals(boundary, cycles.startTime)
        val first = cycles.decades.single()
        // 起运当天已是公历 1901 年，立春还没到。标签可以写 1900，首个流年仍须从 1901 年列起。
        assertEquals(1900, first.startYear)
        assertEquals(1, first.startAge)
        assertEquals((1901..1910).toList(), first.years.map { it.year })
        assertTrue(first.years.all { it is FlowYear.Available })
        assertTrue(cycles.beforeStart.isEmpty())
        assertTrue(cycles.hasMore)
    }

    @Test
    fun january2201StartIsOutsideRangeDespite2200SpringYearLabel() {
        // 寻找 2195–2200 年间一个起运落在 2201 年 1 月（立春前、立春年标签仍可能为 2200）的样本。
        val candidate = (2195..2200).asSequence().flatMap { year ->
            (1..12).asSequence().flatMap { month ->
                listOf(5, 16, 25).asSequence().flatMap { day ->
                    Gender.entries.asSequence().map { g -> LocalDateTime.of(year, month, day, 8, 30) to g }
                }
            }
        }.map { (birth, g) -> birth to luck(birth, g) }
            .firstOrNull { (_, res) ->
                val v = res.start.value
                v is FortuneStartValue.StartOutsideSupportedRange &&
                    v.startTime.year == 2201 && v.startTime.monthValue == 1
            }
        val (_, result) = assertNotNull(candidate, "未能找到起运落在 2201 年 1 月的样例")
        val start = assertIs<FortuneStartValue.StartOutsideSupportedRange>(result.start.value)
        assertEquals(2201, start.startTime.year)
        assertEquals(1, start.startTime.monthValue)
        val cycles = assertNotNull(result.luck)
        assertTrue(cycles.decades.isEmpty(), "实际起运日期越界，不能用2200年的标签绕过支持范围")
        assertFalse(cycles.hasMore)
    }

    @Test
    fun noLuckWhenNotRequested() {
        assertNull(adapter.fortune(HkoJieReferenceTest.context(LocalDateTime.of(1998, 6, 24, 12, 0)), Gender.MALE, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS, null).luck)
    }

    private fun assertDecadeArithmetic(cycles: LuckCycles, birthYear: Int) {
        cycles.decades.forEachIndexed { index, decade ->
            assertEquals(index, decade.index)
            assertEquals(cycles.decades[0].startYear + 10 * index, decade.startYear)
            assertEquals(decade.startYear + 9, decade.endYear)
            assertEquals(decade.startYear - birthYear + 1, decade.startAge)
            assertEquals(decade.startAge + 9, decade.endAge)
            val calendarStartYear = cycles.startTime.year + index * 10
            assertEquals((calendarStartYear..calendarStartYear + 9).toList(), decade.years.map { it.year })
            for (year in decade.years) {
                assertEquals(year.year - birthYear + 1, year.age)
                if (year is FlowYear.Available) assertEquals(yearPillar(year.year), year.pillar)
            }
        }
    }

    private companion object {
        const val STEMS = "甲乙丙丁戊己庚辛壬癸"
        const val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"

        // 公历 4 年为甲子；流年按公历年计，立春前后的归属由大运年份口径决定，这里只核干支序数。
        fun yearPillar(year: Int): String = "${STEMS[Math.floorMod(year - 4, 10)]}${BRANCHES[Math.floorMod(year - 4, 12)]}"

        // 十神：同我为比劫，我生为食伤，我克为财，克我为官杀，生我为印；同阴阳取前者。
        fun tenGod(dayMaster: Char, other: Char): TenGod {
            val d = STEMS.indexOf(dayMaster)
            val o = STEMS.indexOf(other)
            val relation = Math.floorMod(o / 2 - d / 2, 5)
            return TenGod.entries[relation * 2 + if (d % 2 == o % 2) 0 else 1]
        }
    }
}
