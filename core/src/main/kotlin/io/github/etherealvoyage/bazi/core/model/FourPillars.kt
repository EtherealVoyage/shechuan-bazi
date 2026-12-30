package io.github.etherealvoyage.bazi.core.model

import java.time.Duration
import java.time.LocalDateTime

// 约定的是日柱换日点；时柱按适配层选定流派处理，不能把午夜派简化为所有柱都延后换日。
enum class ZiHourRule { NEXT_DAY_AT_23, MIDNIGHT }

data class FourPillars(val year: String, val month: String, val day: String, val hour: String)

// 顺序与库的十二节索引映射一致，从小寒起；插入中气或重排会使适配器错配节名。
enum class JieTerm {
    MINOR_COLD, START_OF_SPRING, AWAKENING_OF_INSECTS, PURE_BRIGHTNESS,
    START_OF_SUMMER, GRAIN_IN_EAR, MINOR_HEAT, START_OF_AUTUMN,
    WHITE_DEW, COLD_DEW, START_OF_WINTER, MAJOR_SNOW,
}

enum class TermDistanceUnit { DAYS, HOURS, MINUTES }

data class TermDistance(val value: Long, val unit: TermDistanceUnit) {
    companion object {
        fun from(duration: Duration): TermDistance {
            require(!duration.isNegative)
            // 仅用于显示：满 48 小时按天、满 1 小时按小时，否则按分钟，各自向下取整。
            // 不能拿显示值代替精确 Duration 参与交节判断或后续起运计算。
            return when {
                duration >= Duration.ofHours(48) -> TermDistance(duration.toDays(), TermDistanceUnit.DAYS)
                duration >= Duration.ofHours(1) -> TermDistance(duration.toHours(), TermDistanceUnit.HOURS)
                else -> TermDistance(duration.toMinutes(), TermDistanceUnit.MINUTES)
            }
        }
    }
}

sealed interface JieSide {
    data class Available(
        val term: JieTerm,
        val time: LocalDateTime,
        val distance: Duration,
        val displayDistance: TermDistance,
    ) : JieSide
    // 单侧缺段不使整个出生输入失效，也不能拿范围内最近的节冒充缺失节气。
    data object OutsideSupportedRange : JieSide
}

data class SolarTermPosition(val previous: JieSide, val next: JieSide)

data class FourPillarsCalculation(
    val pillars: FourPillars,
    val solarTerms: SolarTermPosition,
    val termComparisonTime: LocalDateTime,
    val dayHourTime: LocalDateTime,
    val ziHourRule: ZiHourRule,
)

sealed interface FourPillarsOutcome {
    data class Valid(
        val input: NormalizedBirthInput,
        val time: TimeContext,
        val calendar: FourPillarsCalculation,
    ) : FourPillarsOutcome
    data class Invalid(val issues: List<InputIssue>) : FourPillarsOutcome
}
