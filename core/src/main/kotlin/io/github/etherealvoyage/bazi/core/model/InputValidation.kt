package io.github.etherealvoyage.bazi.core.model

import java.math.BigDecimal
import java.time.LocalDateTime

enum class InputField { DATE, MONTH, DAY, HOUR, MINUTE, PLACE, LONGITUDE, DAYLIGHT_SAVING }

// 核心只返回稳定错误码，中文提示由界面映射；输入错误不能与程序异常混为一类。
enum class InputIssueCode {
    DATE_OUT_OF_RANGE,
    STANDARD_TIME_OUT_OF_RANGE,
    SOLAR_TIME_OUT_OF_RANGE,
    INVALID_MONTH,
    INVALID_DAY,
    LEAP_MONTH_DOES_NOT_EXIST,
    INVALID_HOUR,
    INVALID_MINUTE,
    PLACE_FIELDS_MISSING,
    PLACE_NOT_RESOLVED,
    LONGITUDE_OUT_OF_RANGE,
    DIRECT_SOLAR_WITH_DST,
    INVALID_TIME_ZONE,
    DST_SKIPPED_TIME_NONEXISTENT,
}

data class InputIssue(val field: InputField, val code: InputIssueCode)

enum class InputWarning {
    HISTORICAL_TIME_BASIS_UNVERIFIED,
    DAYLIGHT_SAVING_DATE_NOTICE,
    DAYLIGHT_SAVING_SOLAR_DATE_POSSIBLE,
    DAYLIGHT_SAVING_SKIPPED_TIME,
    DAYLIGHT_SAVING_REPEATED_TIME,
}

// 公农历并存以供核对；经度仅直接真太阳时模式可为空，历史警示不等于拒绝有效日期。
data class NormalizedBirthInput(
    val original: BirthInput,
    val civilSolarTime: LocalDateTime,
    // 对应原输入的公历日期。夏令时扣时可能跨过春节，算虚岁时需另取扣时后的出生农历年。
    val lunarDate: LunarDate,
    val longitude: BigDecimal?,
    val warnings: List<InputWarning>,
)

sealed interface InputValidationOutcome {
    data class Valid(val value: NormalizedBirthInput) : InputValidationOutcome
    data class Invalid(val issues: List<InputIssue>) : InputValidationOutcome
}
