package io.github.etherealvoyage.bazi.ui

import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.FortuneDirection
import io.github.etherealvoyage.bazi.core.model.FortuneStartInterval
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.LifeStage
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PillarPosition
import io.github.etherealvoyage.bazi.core.model.PillarRelation
import io.github.etherealvoyage.bazi.core.model.RelationRule
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TermDistance
import io.github.etherealvoyage.bazi.core.model.TermDistanceUnit
import io.github.etherealvoyage.bazi.core.model.TimeContext
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.ui.input.DstHistoryHint
import java.time.Duration
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DisplayMapperTest {

    @Test
    fun allInputIssueCodesMapToExpectedChineseMessages() {
        val expected = mapOf(
            InputIssueCode.DATE_OUT_OF_RANGE to "出生日期超出支持范围（公历 1600-01-01 至 2200-12-31）",
            InputIssueCode.STANDARD_TIME_OUT_OF_RANGE to "扣减夏令时后的标准时间超出支持范围（公历 1600-01-01 至 2200-12-31）",
            InputIssueCode.SOLAR_TIME_OUT_OF_RANGE to "换算后的真太阳时超出支持范围（公历 1600-01-01 至 2200-12-31）",
            InputIssueCode.INVALID_MONTH to "月份无效，请输入 1 至 12",
            InputIssueCode.INVALID_DAY to "日期无效，当前月份不存在这一天",
            InputIssueCode.LEAP_MONTH_DOES_NOT_EXIST to "所选农历年份不存在该闰月",
            InputIssueCode.INVALID_HOUR to "小时无效，请输入 0 至 23",
            InputIssueCode.INVALID_MINUTE to "分钟无效，请输入 0 至 59",
            InputIssueCode.PLACE_FIELDS_MISSING to "地点信息不完整，请重新选择地点",
            InputIssueCode.PLACE_NOT_RESOLVED to "无法解析所选地点，请重新选择或改用手输经度",
            InputIssueCode.LONGITUDE_OUT_OF_RANGE to "经度超出合法范围（-180 至 180，东正西负）",
            InputIssueCode.DIRECT_SOLAR_WITH_DST to "直接输入真太阳时模式下不能开启夏令时扣减",
            InputIssueCode.INVALID_TIME_ZONE to "时区设置无效，请重新选择时区",
            InputIssueCode.DST_SKIPPED_TIME_NONEXISTENT to "该时刻因当地夏令时拨快跳时不存在，请核对时间或手动指定夏令时",
        )
        assertEquals(InputIssueCode.entries.toSet(), expected.keys)
        for ((code, message) in expected) {
            assertEquals(message, DisplayMapper.issueMessage(code))
            assertEquals(message, DisplayMapper.issueMessage(InputIssue(InputField.DATE, code)))
        }
    }

    @Test
    fun traditionalLunarFormattingUsesNoArabicDigitsForMonthOrDay() {
        assertEquals("戊寅年五月初一", DisplayMapper.formatTraditionalLunar(LunarDate(1998, 5, 1, false)))
        assertEquals("庚子年闰四月十五", DisplayMapper.formatTraditionalLunar(LunarDate(2020, 4, 15, true)))
        assertEquals("乙巳年腊月廿九", DisplayMapper.formatTraditionalLunar(LunarDate(2025, 12, 29, false)))
        assertEquals("甲辰年正月十一", DisplayMapper.formatTraditionalLunar(LunarDate(2024, 1, 11, false)))
        assertEquals("甲辰年正月初十", DisplayMapper.formatTraditionalLunar(LunarDate(2024, 1, 10, false)))
        assertEquals("甲辰年冬月二十", DisplayMapper.formatTraditionalLunar(LunarDate(2024, 11, 20, false)))
        assertEquals("甲辰年冬月三十", DisplayMapper.formatTraditionalLunar(LunarDate(2024, 11, 30, false)))
        assertEquals("农历 戊寅年五月初一", DisplayMapper.formatLunar(LunarDate(1998, 5, 1, false)))
    }

    @Test
    fun allTenGodShortLabelsAreSingleCharacters() {
        val expected = mapOf(
            TenGod.PEER to "比",
            TenGod.ROB_WEALTH to "劫",
            TenGod.EATING_GOD to "食",
            TenGod.HURTING_OFFICER to "伤",
            TenGod.INDIRECT_WEALTH to "才",
            TenGod.DIRECT_WEALTH to "财",
            TenGod.SEVEN_KILLINGS to "杀",
            TenGod.DIRECT_OFFICER to "官",
            TenGod.INDIRECT_RESOURCE to "枭",
            TenGod.DIRECT_RESOURCE to "印",
        )
        assertEquals(TenGod.entries.toSet(), expected.keys)
        for ((tenGod, shortLabel) in expected) {
            assertEquals(shortLabel, DisplayMapper.tenGodShortLabel(tenGod))
            assertEquals(1, shortLabel.length)
        }
    }

    @Test
    fun ziHourLabelsAndRelationsMatchNewProductDecisions() {
        assertEquals("子时换日（默认）", DisplayMapper.ziHourRuleLabel(ZiHourRule.NEXT_DAY_AT_23))
        assertEquals("区分早晚子时", DisplayMapper.ziHourRuleLabel(ZiHourRule.MIDNIGHT))
        assertEquals("乾造（男）", DisplayMapper.genderTitleLabel(Gender.MALE))
        assertEquals("坤造（女）", DisplayMapper.genderTitleLabel(Gender.FEMALE))
        assertEquals("地支相破", DisplayMapper.relationRuleLabel(RelationRule.BRANCH_BREAK))
        assertFalse(DisplayMapper.relationRuleLabel(RelationRule.BRANCH_BREAK).contains("所列六组"))

        for (rule in RelationRule.entries) {
            assertFalse(DisplayMapper.relationRuleLabel(rule).contains("已合化"))
        }

        val ziMao = PillarRelation(
            rule = RelationRule.BRANCH_PUNISHMENT,
            positions = listOf(PillarPosition.YEAR, PillarPosition.MONTH),
            characters = listOf("子", "卯"),
        )
        assertEquals("子卯相刑", DisplayMapper.relationLabel(ziMao))
        assertEquals("运", DisplayMapper.pillarPositionLabel(PillarPosition.DECADE))
        assertEquals("岁", DisplayMapper.pillarPositionLabel(PillarPosition.FLOW_YEAR))
        assertEquals(
            "丙午岁运并临（运岁）",
            DisplayMapper.formatRelationChip(
                PillarRelation(RelationRule.SUI_YUN_BING_LIN, listOf(PillarPosition.DECADE, PillarPosition.FLOW_YEAR), listOf("丙午", "丙午")),
            ),
        )
        assertEquals(
            "甲子伏吟（年岁）",
            DisplayMapper.formatRelationChip(
                PillarRelation(RelationRule.FU_YIN, listOf(PillarPosition.YEAR, PillarPosition.FLOW_YEAR), listOf("甲子", "甲子")),
            ),
        )
        assertEquals(
            "甲子·庚午天克地冲（日岁）",
            DisplayMapper.formatRelationChip(
                PillarRelation(RelationRule.TIAN_KE_DI_CHONG, listOf(PillarPosition.DAY, PillarPosition.FLOW_YEAR), listOf("甲子", "庚午")),
            ),
        )
        assertEquals(
            "交运：逢甲、己年 芒种后16天 交大运",
            DisplayMapper.formatFortuneTransition(
                io.github.etherealvoyage.bazi.core.model.FortuneTransitionRule("甲" to "己", JieTerm.GRAIN_IN_EAR, 16),
            ),
        )
        assertEquals(
            "交运：逢丙、辛年 立春当天交大运",
            DisplayMapper.formatFortuneTransition(
                io.github.etherealvoyage.bazi.core.model.FortuneTransitionRule("丙" to "辛", JieTerm.START_OF_SPRING, 0),
            ),
        )
        assertEquals("UTC+5:30", DisplayMapper.formatUtcOffset(5 * 3600 + 1800))
        assertEquals("UTC-5", DisplayMapper.formatUtcOffset(-5 * 3600))
        assertEquals("UTC+0", DisplayMapper.formatUtcOffset(0))
    }

    @Test
    fun formattingHelpersAndTermBasisLabelsCoverAllEntries() {
        assertEquals(
            "出生后3年1月16天8小时50分",
            DisplayMapper.formatFortuneStartInterval(FortuneStartInterval(3, 1, 16, 8, 50)),
        )
        assertEquals("0秒", DisplayMapper.formatOffsetDuration(Duration.ZERO))
        assertEquals("+45秒", DisplayMapper.formatOffsetDuration(Duration.ofSeconds(45)))
        assertEquals("-14分22秒", DisplayMapper.formatOffsetDuration(Duration.ofSeconds(-(14L * 60 + 22))))
        assertEquals("+1分0秒", DisplayMapper.formatOffsetDuration(Duration.ofMillis(59_600)))

        val expectedFields = mapOf(
            InputField.DATE to "日期",
            InputField.MONTH to "月份",
            InputField.DAY to "日",
            InputField.HOUR to "时",
            InputField.MINUTE to "分",
            InputField.PLACE to "地点",
            InputField.LONGITUDE to "经度",
            InputField.DAYLIGHT_SAVING to "夏令时",
        )
        assertEquals(InputField.entries.toSet(), expectedFields.keys)
        expectedFields.forEach { (k, v) -> assertEquals(v, DisplayMapper.fieldLabel(k)) }

        val expectedTerms = mapOf(
            JieTerm.MINOR_COLD to "小寒",
            JieTerm.START_OF_SPRING to "立春",
            JieTerm.AWAKENING_OF_INSECTS to "惊蛰",
            JieTerm.PURE_BRIGHTNESS to "清明",
            JieTerm.START_OF_SUMMER to "立夏",
            JieTerm.GRAIN_IN_EAR to "芒种",
            JieTerm.MINOR_HEAT to "小暑",
            JieTerm.START_OF_AUTUMN to "立秋",
            JieTerm.WHITE_DEW to "白露",
            JieTerm.COLD_DEW to "寒露",
            JieTerm.START_OF_WINTER to "立冬",
            JieTerm.MAJOR_SNOW to "大雪",
        )
        assertEquals(JieTerm.entries.toSet(), expectedTerms.keys)
        expectedTerms.forEach { (k, v) -> assertEquals(v, DisplayMapper.jieTermLabel(k)) }

        val expectedStages = mapOf(
            LifeStage.BIRTH to "长生",
            LifeStage.BATH to "沐浴",
            LifeStage.CROWN to "冠带",
            LifeStage.OFFICE to "临官",
            LifeStage.PEAK to "帝旺",
            LifeStage.DECLINE to "衰",
            LifeStage.SICKNESS to "病",
            LifeStage.DEATH to "死",
            LifeStage.TOMB to "墓",
            LifeStage.EXTINCTION to "绝",
            LifeStage.FETUS to "胎",
            LifeStage.NURTURE to "养",
        )
        assertEquals(LifeStage.entries.toSet(), expectedStages.keys)
        expectedStages.forEach { (k, v) -> assertEquals(v, DisplayMapper.lifeStageLabel(k)) }

        assertEquals(
            mapOf(
                TermDistanceUnit.DAYS to "天",
                TermDistanceUnit.HOURS to "小时",
                TermDistanceUnit.MINUTES to "分钟",
            ),
            TermDistanceUnit.entries.associateWith(DisplayMapper::termDistanceUnitLabel),
        )
        assertEquals(
            mapOf(
                FortuneDirection.FORWARD to "顺排",
                FortuneDirection.BACKWARD to "逆排",
            ),
            FortuneDirection.entries.associateWith(DisplayMapper::fortuneDirectionLabel),
        )
        assertEquals(
            mapOf(
                FortuneStartMethod.TRADITIONAL_SECONDS to "传统比例（按秒折算）",
                FortuneStartMethod.WHOLE_DAY_HOUR to "整天/时辰法",
                FortuneStartMethod.MINUTE to "分钟法",
                FortuneStartMethod.CHINA95 to "元亨利贞",
            ),
            FortuneStartMethod.entries.associateWith(DisplayMapper::fortuneStartMethodLabel),
        )
        assertEquals(
            mapOf(
                TermBasis.LOCAL_TRUE_SOLAR to "按出生真太阳时比较（UTC+8 基准）",
                TermBasis.DIRECT_INPUT to "节气按所输时间判断",
                TermBasis.UTC8_ASTRONOMICAL_TERM to "节气按绝对时刻东八区天文交节比较，日时按当地真太阳时",
            ),
            TermBasis.entries.associateWith(DisplayMapper::termBasisLabel),
        )
        for (w in InputWarning.entries) {
            assertTrue(DisplayMapper.warningMessage(w).isNotBlank())
        }
        assertEquals("2天", DisplayMapper.formatTermDistance(TermDistance(2, TermDistanceUnit.DAYS)))

        val timeLunar = TimeContext(
            originalCalendarInput = CalendarInput.Lunar(LunarDate(2020, 4, 15, leapMonth = true)),
            civilSolarTime = LocalDateTime.of(2020, 6, 6, 9, 5),
            standardTime = LocalDateTime.of(2020, 6, 6, 9, 5),
            termComparisonTime = LocalDateTime.of(2020, 6, 6, 9, 5),
            dayHourTime = LocalDateTime.of(2020, 6, 6, 9, 5),
            termBasis = TermBasis.LOCAL_TRUE_SOLAR,
            longitudeCorrection = Duration.ZERO,
            equationOfTime = Duration.ZERO,
            dstApplied = false,
        )
        assertEquals("农历 庚子年闰四月十五 09:05", DisplayMapper.formatOriginalInputTime(timeLunar))
        assertEquals("09:05", DisplayMapper.formatTimeCompact(LocalDateTime.of(2020, 6, 6, 9, 5), LocalDateTime.of(2020, 6, 6, 12, 0)))
        assertEquals("06-05 23:55", DisplayMapper.formatTimeCompact(LocalDateTime.of(2020, 6, 5, 23, 55), LocalDateTime.of(2020, 6, 6, 0, 5)))
        assertEquals("2000-06-15 09:05", DisplayMapper.formatMinute(LocalDateTime.of(2000, 6, 15, 9, 5, 30)))
        assertEquals("2000-06-15 09:05:30", DisplayMapper.formatSecond(LocalDateTime.of(2000, 6, 15, 9, 5, 30)))
    }

    @Test
    fun dstHistoryHintRespectsChinaMainlandOnlyAndOfficialBoundaries() {
        // 完整核对 1986–1991 六年公文起止日（1988 年按 4 月 17 日，不照抄问真 4 月 10 日）
        val official = listOf(
            Triple(1986, "5" to "4", "9" to "14"),
            Triple(1987, "4" to "12", "9" to "13"),
            Triple(1988, "4" to "17", "9" to "11"),
            Triple(1989, "4" to "16", "9" to "17"),
            Triple(1990, "4" to "15", "9" to "16"),
            Triple(1991, "4" to "14", "9" to "15"),
        )
        for ((year, start, end) in official) {
            assertEquals(1, DstHistoryHint.computeHints(year.toString(), start.first, start.second, "10", PlaceMode.MANUAL_LONGITUDE, CalendarMode.SOLAR).size)
            assertEquals(1, DstHistoryHint.computeHints(year.toString(), end.first, end.second, "10", PlaceMode.SELECT_PLACE, CalendarMode.SOLAR).size)
        }
        assertTrue(DstHistoryHint.computeHints("1988", "4", "10", "10", PlaceMode.MANUAL_LONGITUDE, CalendarMode.SOLAR).isEmpty())

        // DirectSolar 前后放宽 1 天
        assertEquals(1, DstHistoryHint.computeHints("1988", "4", "16", "2", PlaceMode.DIRECT_SOLAR, CalendarMode.SOLAR).size)
        assertEquals(1, DstHistoryHint.computeHints("1988", "9", "12", "1", PlaceMode.DIRECT_SOLAR, CalendarMode.SOLAR).size)
        assertTrue(DstHistoryHint.computeHints("1988", "4", "15", "2", PlaceMode.DIRECT_SOLAR, CalendarMode.SOLAR).isEmpty())

        // 1949 年前说明已移入设置页底部，输入页不再常驻弹窗提示
        assertTrue(DstHistoryHint.computeHints("1948", "12", "31", "10", PlaceMode.MANUAL_LONGITUDE, CalendarMode.SOLAR).isEmpty())
        assertTrue(DstHistoryHint.computeHints("1948", "12", "31", "10", PlaceMode.DIRECT_SOLAR, CalendarMode.LUNAR).isEmpty())

        // 海外 IANA 与港澳台固定偏移不误报大陆夏令时提示
        assertTrue(
            DstHistoryHint.computeHints(
                "1988", "6", "15", "10", PlaceMode.SELECT_PLACE, CalendarMode.SOLAR, TimeZoneSpec.Iana("America/New_York"),
            ).isEmpty(),
        )
        assertTrue(
            DstHistoryHint.computeHints(
                "1988", "6", "15", "10", PlaceMode.SELECT_PLACE, CalendarMode.SOLAR, TimeZoneSpec.FixedOffset(8 * 3600),
            ).isEmpty(),
        )

        val skipped = DstHistoryHint.computeHints("1988", "4", "17", "2", PlaceMode.MANUAL_LONGITUDE, CalendarMode.SOLAR)
        assertEquals(2, skipped.size)
        assertTrue(skipped.any { it.contains("跳过") })

        val repeated = DstHistoryHint.computeHints("1988", "9", "11", "1", PlaceMode.MANUAL_LONGITUDE, CalendarMode.SOLAR)
        assertEquals(2, repeated.size)
        assertTrue(repeated.any { it.contains("重复") })
    }
}
