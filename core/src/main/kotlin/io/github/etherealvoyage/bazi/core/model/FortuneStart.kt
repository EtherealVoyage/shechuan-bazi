package io.github.etherealvoyage.bazi.core.model

import java.time.LocalDateTime

enum class FortuneStartMethod { TRADITIONAL_SECONDS, WHOLE_DAY_HOUR, MINUTE, CHINA95 }

enum class FortuneDirection { FORWARD, BACKWARD }

// 这是所选起运算法折算出的年、月、日、时、分，出生到目标节的实际时长另见 targetJie.distance。
data class FortuneStartInterval(
    val years: Int,
    val months: Int,
    val days: Int,
    val hours: Int,
    val minutes: Int,
)

// 传统交运规律：年份天干对取起运时刻立春年干及其五合干；节气基准取起运时刻前最近十二「节」。
data class FortuneTransitionRule(
    val stemPair: Pair<String, String>,
    val previousJie: JieTerm,
    val daysAfterJie: Int,
)

// 缺目标节时无法求起运间隔。若目标节已知、只是算出的起运日期越界，仍保留该节、间隔和日期供核对。
sealed interface FortuneStartValue {
    data class Available(
        val targetJie: JieSide.Available,
        val interval: FortuneStartInterval,
        val startTime: LocalDateTime,
        val transitionRule: FortuneTransitionRule? = null,
    ) : FortuneStartValue

    data object MissingTargetJie : FortuneStartValue

    data class StartOutsideSupportedRange(
        val targetJie: JieSide.Available,
        val interval: FortuneStartInterval,
        val startTime: LocalDateTime,
    ) : FortuneStartValue
}

data class FortuneStartCalculation(
    val direction: FortuneDirection,
    val method: FortuneStartMethod,
    val value: FortuneStartValue,
)

sealed interface FortuneStartOutcome {
    data class Valid(
        val input: NormalizedBirthInput,
        val time: TimeContext,
        val calendar: FourPillarsCalculation,
        val fortuneStart: FortuneStartCalculation,
    ) : FortuneStartOutcome

    data class Invalid(val issues: List<InputIssue>) : FortuneStartOutcome
}
