package io.github.etherealvoyage.bazi.core

import io.github.etherealvoyage.bazi.core.calendar.HkoJieReferenceTest
import io.github.etherealvoyage.bazi.core.calendar.TymeCalendarAdapter
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

// 2026-11-12 Warren 决定照问真：起运距离用真太阳时量到目标节，不用北京时间。
// 预期来自问真 App 截图（2026-11-12）显示的“出生到起运”，不是取自本库的结果。
// 起运时长对真太阳时极敏感：真太阳时差 1 秒，传统比例下起运就差约 2 分钟，差 30 秒就差 1 小时。
// 所以这里不经经度换算，按现行兼容规则把截图真太阳时用于节气及日时；标准时仍保留供核对。
// 经度换算本身由时间换算的测试负责。
class FortuneStartSolarTimeTest {
    private val adapter = TymeCalendarAdapter()

    private data class Case(
        val note: String,
        val beijingTime: String,
        val wenzhenSolarTime: String,
        val gender: Gender,
        val expected: List<Int>,
    )

    @Test
    fun intervalIsMeasuredFromSolarTimeLikeWenzhen() {
        val cases = listOf(
            Case("北京 男，问真 4年4月18天22时", "1998-06-24T12:00:00", "1998-06-24T11:43:00", Gender.MALE, listOf(4, 4, 18, 22)),
            Case("北京 女，问真 6年1月2天11时", "1998-06-24T12:00:00", "1998-06-24T11:43:00", Gender.FEMALE, listOf(6, 1, 2, 11)),
            Case("沈阳 男，问真 6年7月9天17时", "2000-03-15T23:30:00", "2000-03-15T23:35:19", Gender.MALE, listOf(6, 7, 9, 17)),
            Case("乌鲁木齐 男，问真 1年7月8天15时", "1990-05-01T09:00:00", "1990-05-01T06:51:42", Gender.MALE, listOf(1, 7, 8, 15)),
        )
        for (case in cases) {
            val solarTime = LocalDateTime.parse(case.wenzhenSolarTime)
            val context = HkoJieReferenceTest.context(LocalDateTime.parse(case.beijingTime), solarTime)
                .copy(termComparisonTime = solarTime)
            val fortune = adapter.fortune(context, case.gender, ZiHourRule.NEXT_DAY_AT_23, FortuneStartMethod.TRADITIONAL_SECONDS, null).start
            val interval = assertIs<FortuneStartValue.Available>(fortune.value).interval
            assertEquals(case.expected, listOf(interval.years, interval.months, interval.days, interval.hours), case.note)
        }
    }
}
