package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.calendar.LunarDateConversion
import io.github.etherealvoyage.bazi.core.calendar.TymeCalendarAdapter
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputValidationOutcome
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.NormalizedBirthInput
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

class BirthInputValidator {
    private val calendar = TymeCalendarAdapter()

    fun validate(input: BirthInput, resolvedCountyLongitude: BigDecimal? = null): InputValidationOutcome {
        val issues = mutableListOf<InputIssue>()
        if (input.hour !in 0..23) issues += InputIssue(InputField.HOUR, InputIssueCode.INVALID_HOUR)
        if (input.minute !in 0..59) issues += InputIssue(InputField.MINUTE, InputIssueCode.INVALID_MINUTE)
        val timeZoneSpec: TimeZoneSpec? = when (val place = input.place) {
            is PlaceInput.County -> place.timeZone
            is PlaceInput.ManualLongitude -> place.timeZone
            PlaceInput.DirectSolar -> null
        }
        if (timeZoneSpec != null && !isValidTimeZone(timeZoneSpec)) {
            issues += InputIssue(InputField.PLACE, InputIssueCode.INVALID_TIME_ZONE)
        }
        val longitude = when (val place = input.place) {
            is PlaceInput.County -> {
                // 地点解析归 app；核心只接收已解析经度，不能按同名县或旧称自行猜配。
                if (listOf(place.datasetId, place.dataVersion, place.placeId, place.displayName, place.adminPath).any { it.isBlank() }) {
                    issues += InputIssue(InputField.PLACE, InputIssueCode.PLACE_FIELDS_MISSING)
                }
                if (resolvedCountyLongitude == null) issues += InputIssue(InputField.PLACE, InputIssueCode.PLACE_NOT_RESOLVED)
                resolvedCountyLongitude
            }
            is PlaceInput.ManualLongitude -> place.decimalDegrees
            PlaceInput.DirectSolar -> {
                // 已是真太阳时的记录不能再扣夏令时；矛盾输入报错，不静默关掉原开关。
                if (input.daylightSaving) issues += InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST)
                null
            }
        }
        if (longitude != null && (longitude < MIN_LONGITUDE || longitude > MAX_LONGITUDE)) {
            issues += InputIssue(InputField.LONGITUDE, InputIssueCode.LONGITUDE_OUT_OF_RANGE)
        }
        val solarDate = when (val date = input.date) {
            is CalendarInput.Solar -> validateSolarDate(date, issues)
            is CalendarInput.Lunar -> validateLunarDate(date, issues)
        }
        if (solarDate != null && solarDate !in BirthDateRange) {
            issues += InputIssue(InputField.DATE, InputIssueCode.DATE_OUT_OF_RANGE)
        }
        // 字段错误汇总后才返回，避免用户每改一项才发现下一项；结果不携带可变错误列表。
        if (issues.isNotEmpty()) return InputValidationOutcome.Invalid(issues.toList())
        checkNotNull(solarDate)
        val civilTime = solarDate.atTime(input.hour, input.minute)
        // 1949 年前仍可计算，但不声称已还原历史时区和更早夏令时。
        // 1986–1991 大陆夏令时提示仅针对中国大陆口径与直接真太阳时模式，海外与港澳台不误报。
        val isChinaMainlandOrDirect = timeZoneSpec == null || timeZoneSpec == TimeZoneSpec.ChinaMainlandUtc8
        val warnings = buildList {
            if (solarDate < HISTORICAL_CUTOFF && isChinaMainlandOrDirect) {
                add(InputWarning.HISTORICAL_TIME_BASIS_UNVERIFIED)
            }
            if (isChinaMainlandOrDirect) {
                addAll(DaylightSavingHistory.warnings(civilTime, input.place != PlaceInput.DirectSolar))
            }
        }
        return InputValidationOutcome.Valid(
            NormalizedBirthInput(
                original = input,
                civilSolarTime = civilTime,
                lunarDate = (input.date as? CalendarInput.Lunar)?.date ?: calendar.toLunarDate(solarDate),
                longitude = longitude,
                warnings = warnings,
            ),
        )
    }

    private fun isValidTimeZone(spec: TimeZoneSpec): Boolean = when (spec) {
        TimeZoneSpec.ChinaMainlandUtc8 -> true
        is TimeZoneSpec.FixedOffset -> spec.offsetSeconds in MIN_OFFSET_SECONDS..MAX_OFFSET_SECONDS
        is TimeZoneSpec.Iana -> {
            if (spec.zoneId.isBlank()) return false
            try {
                ZoneId.of(spec.zoneId)
                true
            } catch (_: DateTimeException) {
                false
            }
        }
    }

    private fun validateSolarDate(date: CalendarInput.Solar, issues: MutableList<InputIssue>): LocalDate? {
        if (date.year !in BirthDateRange.first.year..BirthDateRange.last.year) {
            issues += InputIssue(InputField.DATE, InputIssueCode.DATE_OUT_OF_RANGE)
            return null
        }
        if (date.month !in 1..12) {
            issues += InputIssue(InputField.MONTH, InputIssueCode.INVALID_MONTH)
            return null
        }
        return try {
            LocalDate.of(date.year, date.month, date.day)
        } catch (_: DateTimeException) {
            // 年月已先校验，此处只把公历不存在的日子转为输入错误，其他程序异常不吞掉。
            issues += InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)
            null
        }
    }

    private fun validateLunarDate(date: CalendarInput.Lunar, issues: MutableList<InputIssue>): LocalDate? {
        val lunar = date.date
        // 公历 1600 年初仍属农历 1599 年；预检必须多放行一年，最终再查转换后的公历范围。
        if (lunar.year !in (BirthDateRange.first.year - 1)..BirthDateRange.last.year) {
            issues += InputIssue(InputField.DATE, InputIssueCode.DATE_OUT_OF_RANGE)
            return null
        }
        if (lunar.month !in 1..12) {
            issues += InputIssue(InputField.MONTH, InputIssueCode.INVALID_MONTH)
            return null
        }
        if (lunar.day !in 1..30) {
            issues += InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)
            return null
        }
        return when (val converted = calendar.toSolarDate(lunar)) {
            is LunarDateConversion.Valid -> converted.date
            is LunarDateConversion.Invalid -> {
                issues += converted.issue
                null
            }
        }
    }

    companion object {
        private val HISTORICAL_CUTOFF = LocalDate.of(1949, 1, 1)
        private val MIN_LONGITUDE = BigDecimal("-180")
        private val MAX_LONGITUDE = BigDecimal("180")
        private const val MIN_OFFSET_SECONDS = -18 * 3600
        private const val MAX_OFFSET_SECONDS = 18 * 3600
    }
}
