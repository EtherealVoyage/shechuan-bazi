package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.LunarDate
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class TymeCalendarAdapterTest {
    @Test
    fun leapMonthDatesMatchHongKongObservatoryTable() {
        // 独立预期：香港天文台 2025 公农历表；仅验证日期，不代表排盘规则已完成。
        // https://www.hko.gov.hk/tc/gts/time/calendar/text/files/T2025c.txt
        val adapter = TymeCalendarAdapter()
        assertEquals(LunarDate(2025, 6, 30, false), adapter.toLunarDate(LocalDate.of(2025, 7, 24)))
        assertEquals(LunarDate(2025, 6, 1, true), adapter.toLunarDate(LocalDate.of(2025, 7, 25)))
        assertEquals(LunarDate(2025, 7, 1, false), adapter.toLunarDate(LocalDate.of(2025, 8, 23)))
    }
}
