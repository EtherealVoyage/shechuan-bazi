package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

// 预期从公开甲子日锚点按日数推算，不调用 tyme4j，避免被测库同时生成自己的答案。
internal object SexagenaryReference {
    const val SOURCE = "紫金山天文台《国家标准〈农历的编算和颁行〉解读材料》第5页：1949-10-01甲子；HKO天干地支表三/五；日数模60独立推导；23点时柱遵循已定Provider流派"
    private val anchor = LocalDate.of(1949, 10, 1)
    private const val STEMS = "甲乙丙丁戊己庚辛壬癸"
    private const val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"

    fun day(time: LocalDateTime, rule: ZiHourRule): String {
        val date = if (time.hour == 23 && rule == ZiHourRule.NEXT_DAY_AT_23) time.toLocalDate().plusDays(1) else time.toLocalDate()
        // 1901 年等样例早于锚点，必须用 floorMod，普通余数会产生负索引。
        val index = Math.floorMod(ChronoUnit.DAYS.between(anchor, date), 60)
        return "${STEMS[index % 10]}${BRANCHES[index % 12]}"
    }

    fun hour(time: LocalDateTime): String {
        // 已定两派 Provider 在 23 点的时干都按次日日干起子时；午夜派只保留当天日柱。
        val date = if (time.hour == 23) time.toLocalDate().plusDays(1) else time.toLocalDate()
        val dayIndex = Math.floorMod(ChronoUnit.DAYS.between(anchor, date), 60)
        val branchIndex = (time.hour + 1) / 2 % 12
        return "${STEMS[(dayIndex % 10 * 2 + branchIndex) % 10]}${BRANCHES[branchIndex]}"
    }

    fun input(time: LocalDateTime): BirthInput = BirthInput(
        CalendarInput.Solar(time.year, time.monthValue, time.dayOfMonth), time.hour, time.minute,
        Gender.FEMALE, PlaceInput.DirectSolar, false,
    )
}

@RunWith(Parameterized::class)
class SexagenaryReferenceTest(private val moment: String) {
    @Test
    fun dayAndHourFollowIndependentAnchorForBothRules() {
        val time = LocalDateTime.parse(moment)
        for (rule in ZiHourRule.entries) {
            val result = assertIs<FourPillarsOutcome.Valid>(FourPillarsCalculator().calculate(SexagenaryReference.input(time), rule))
            assertEquals(SexagenaryReference.day(time, rule), result.calendar.pillars.day, SexagenaryReference.SOURCE)
            assertEquals(SexagenaryReference.hour(time), result.calendar.pillars.hour, SexagenaryReference.SOURCE)
            assertEquals(rule, result.calendar.ziHourRule)
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<String>> = listOf(
            "1901-01-01T00:00:00", "1904-02-29T12:00:00",
            "1949-09-30T22:59:00", "1949-09-30T23:00:00", "1949-09-30T23:59:00",
            "1949-10-01T00:00:00", "1949-10-01T00:59:00", "1949-10-01T01:00:00",
            "1949-10-01T12:00:00", "1949-10-01T22:59:00", "1949-10-01T23:00:00",
            "1949-10-01T23:59:00", "1949-10-02T00:00:00",
            "2000-02-29T12:00:00", "2026-02-04T04:05:00",
            "2100-03-01T00:00:00", "2100-12-31T23:00:00", "2100-12-31T23:59:00",
        ).map { arrayOf(it) }
    }
}
