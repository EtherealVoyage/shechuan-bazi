package io.github.etherealvoyage.bazi.core.model

import java.time.Duration
import java.time.LocalDateTime

enum class TermBasis { LOCAL_TRUE_SOLAR, DIRECT_INPUT, UTC8_ASTRONOMICAL_TERM }

// 同时保留原输入与两条计算时基，便于说明盘面依据，禁止显示层用格式化后的分钟回算。
// 东八区常规模式：standardTime 保留扣夏令时后的UTC+8时间，termComparisonTime和dayHourTime均为真太阳时。
// 海外/非东八区模式：termComparisonTime 为同一绝对时刻对应的东八区天文时间，dayHourTime 为当地真太阳时。
// 直接模式：standardTime 为空，两条路径均用输入，termBasis 必须标明 DIRECT_INPUT。
data class TimeContext(
    val originalCalendarInput: CalendarInput,
    val civilSolarTime: LocalDateTime,
    val standardTime: LocalDateTime?,
    val termComparisonTime: LocalDateTime,
    val dayHourTime: LocalDateTime,
    val termBasis: TermBasis,
    val longitudeCorrection: Duration,
    val equationOfTime: Duration,
    val dstApplied: Boolean,
    val timeZoneId: String? = "UTC+8",
    val effectiveUtcOffsetSeconds: Int? = 8 * 3600,
    val dstAutoDetected: Boolean = false,
)

sealed interface TimeConversionOutcome {
    data class Valid(val input: NormalizedBirthInput, val time: TimeContext) : TimeConversionOutcome
    data class Invalid(val issues: List<InputIssue>) : TimeConversionOutcome
}
