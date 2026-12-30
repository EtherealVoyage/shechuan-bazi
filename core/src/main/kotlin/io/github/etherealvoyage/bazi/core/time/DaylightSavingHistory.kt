package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.model.InputWarning
import java.time.LocalDate
import java.time.LocalDateTime

internal object DaylightSavingHistory {
    private val dates = mapOf(
        1986 to (LocalDate.of(1986, 5, 4) to LocalDate.of(1986, 9, 14)),
        1987 to (LocalDate.of(1987, 4, 12) to LocalDate.of(1987, 9, 13)),
        1988 to (LocalDate.of(1988, 4, 17) to LocalDate.of(1988, 9, 11)),
        1989 to (LocalDate.of(1989, 4, 16) to LocalDate.of(1989, 9, 17)),
        1990 to (LocalDate.of(1990, 4, 15) to LocalDate.of(1990, 9, 16)),
        1991 to (LocalDate.of(1991, 4, 14) to LocalDate.of(1991, 9, 15)),
    )

    fun warnings(time: LocalDateTime, isWallClock: Boolean): List<InputWarning> {
        val date = time.toLocalDate()
        val (start, end) = dates[date.year] ?: return emptyList()
        // 直接输入真太阳时时无法还原钟表日期。起止日期各放宽一天作提醒，跳时和重复时段只能按钟表时间判断。
        if (!isWallClock) {
            return if (date >= start.minusDays(1) && date <= end.plusDays(1)) {
                listOf(InputWarning.DAYLIGHT_SAVING_SOLAR_DATE_POSSIBLE)
            } else {
                emptyList()
            }
        }
        if (date < start || date > end) return emptyList()
        return buildList {
            add(InputWarning.DAYLIGHT_SAVING_DATE_NOTICE)
            if (date == start && time.hour == 2) add(InputWarning.DAYLIGHT_SAVING_SKIPPED_TIME)
            if (date == end && time.hour == 1) add(InputWarning.DAYLIGHT_SAVING_REPEATED_TIME)
        }
    }
}
