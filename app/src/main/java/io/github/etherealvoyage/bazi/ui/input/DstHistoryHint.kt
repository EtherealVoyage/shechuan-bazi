package io.github.etherealvoyage.bazi.ui.input

import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.PlaceMode
import java.time.DateTimeException
import java.time.LocalDate

// 日期区间与核心 DaylightSavingHistory.kt 保持逐字一致（1988 年按公文 4 月 17 日）。
// 仅在命中 1986–1991 大陆夏令时区间时温和提示，海外 IANA 与港澳台不误报。
internal object DstHistoryHint {
    private val dstRanges: Map<Int, Pair<LocalDate, LocalDate>> = mapOf(
        1986 to (LocalDate.of(1986, 5, 4) to LocalDate.of(1986, 9, 14)),
        1987 to (LocalDate.of(1987, 4, 12) to LocalDate.of(1987, 9, 13)),
        1988 to (LocalDate.of(1988, 4, 17) to LocalDate.of(1988, 9, 11)),
        1989 to (LocalDate.of(1989, 4, 16) to LocalDate.of(1989, 9, 17)),
        1990 to (LocalDate.of(1990, 4, 15) to LocalDate.of(1990, 9, 16)),
        1991 to (LocalDate.of(1991, 4, 14) to LocalDate.of(1991, 9, 15)),
    )

    private val INTEGER_REGEX = Regex("^[0-9]+$")

    fun computeHints(
        yearText: String,
        monthText: String,
        dayText: String,
        hourText: String,
        placeMode: PlaceMode,
        calendarMode: CalendarMode,
        selectedTimeZone: TimeZoneSpec = TimeZoneSpec.ChinaMainlandUtc8,
    ): List<String> {
        val isChinaMainland = placeMode == PlaceMode.DIRECT_SOLAR ||
            selectedTimeZone == TimeZoneSpec.ChinaMainlandUtc8
        if (!isChinaMainland) return emptyList()
        if (calendarMode != CalendarMode.SOLAR) return emptyList()

        val year = parsePositiveInt(yearText) ?: return emptyList()
        val (start, end) = dstRanges[year] ?: return emptyList()
        val month = parsePositiveInt(monthText) ?: return emptyList()
        val day = parsePositiveInt(dayText) ?: return emptyList()
        val date = try {
            LocalDate.of(year, month, day)
        } catch (_: DateTimeException) {
            return emptyList()
        }

        val hints = mutableListOf<String>()
        when (placeMode) {
            PlaceMode.DIRECT_SOLAR -> {
                if (date >= start.minusDays(1) && date <= end.plusDays(1)) {
                    hints += "临近 ${year} 年夏令时起止日（${start} 至 ${end}），请确认输入时间是否已换算"
                }
            }
            PlaceMode.SELECT_PLACE, PlaceMode.MANUAL_LONGITUDE -> {
                if (date >= start && date <= end) {
                    hints += "该日期在 ${year} 年大陆夏令时期间（${start} 至 ${end}），如需扣减请开启下方开关"
                    val hour = parsePositiveInt(hourText)
                    if (date == start && hour == 2) {
                        hints += "当日 02:00–02:59 为夏令时拨快跳过时段，请核实原始记录"
                    }
                    if (date == end && hour == 1) {
                        hints += "当日 01:00–01:59 为夏令时拨慢重复时段，请核实原始记录"
                    }
                }
            }
        }
        return hints
    }

    private fun parsePositiveInt(raw: String): Int? {
        val trimmed = raw.trim()
        if (!INTEGER_REGEX.matches(trimmed)) return null
        return trimmed.toIntOrNull()
    }
}
