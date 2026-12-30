package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputValidationOutcome
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TimeContext
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class TimeConverter {
    private val validator = BirthInputValidator()

    fun convert(input: BirthInput, resolvedCountyLongitude: BigDecimal? = null): TimeConversionOutcome {
        val normalized = when (val validation = validator.validate(input, resolvedCountyLongitude)) {
            is InputValidationOutcome.Invalid -> return TimeConversionOutcome.Invalid(validation.issues)
            is InputValidationOutcome.Valid -> validation.value
        }
        val civilTime = normalized.civilSolarTime
        val place = input.place
        if (place == PlaceInput.DirectSolar) {
            // 直接输入已是真太阳时，不再加任何修正，也无法反推标准时；节气沿用所输时间。
            return TimeConversionOutcome.Valid(
                normalized,
                TimeContext(
                    originalCalendarInput = input.date,
                    civilSolarTime = civilTime,
                    standardTime = null,
                    termComparisonTime = civilTime,
                    dayHourTime = civilTime,
                    termBasis = TermBasis.DIRECT_INPUT,
                    longitudeCorrection = Duration.ZERO,
                    equationOfTime = Duration.ZERO,
                    dstApplied = false,
                    timeZoneId = null,
                    effectiveUtcOffsetSeconds = null,
                    dstAutoDetected = false,
                ),
            )
        }

        val longitude = checkNotNull(normalized.longitude)
        val timeZone = when (place) {
            is PlaceInput.County -> place.timeZone
            is PlaceInput.ManualLongitude -> place.timeZone
            PlaceInput.DirectSolar -> error("unreachable")
        }

        return when (timeZone) {
            TimeZoneSpec.ChinaMainlandUtc8 -> convertUtc8(input, normalized, civilTime, longitude, "UTC+8")
            is TimeZoneSpec.FixedOffset -> {
                if (timeZone.offsetSeconds == EIGHT_HOURS_SECONDS) {
                    convertUtc8(input, normalized, civilTime, longitude, "UTC+8")
                } else {
                    convertFixedOffset(input, normalized, civilTime, longitude, timeZone.offsetSeconds)
                }
            }
            is TimeZoneSpec.Iana -> convertIana(input, normalized, civilTime, longitude, timeZone.zoneId)
        }
    }

    private fun convertUtc8(
        input: BirthInput,
        normalized: io.github.etherealvoyage.bazi.core.model.NormalizedBirthInput,
        civilTime: LocalDateTime,
        longitude: BigDecimal,
        zoneLabel: String,
    ): TimeConversionOutcome {
        // 仅按档案开关扣一小时，不按历史日期自动开关；不得再让系统时区重复套用夏令时。
        val standardTime = if (input.daylightSaving) civilTime.minusHours(1) else civilTime
        if (standardTime.toLocalDate() !in BirthDateRange) {
            return TimeConversionOutcome.Invalid(listOf(InputIssue(InputField.DATE, InputIssueCode.STANDARD_TIME_OUT_OF_RANGE)))
        }
        // 东经 120° 为基准，每度 240 秒；十进制运算避免经度先转浮点丢精度，最后舍入到纳秒。
        val longitudeNanos = longitude.subtract(BigDecimal("120"))
            .multiply(NANOS_PER_DEGREE).setScale(0, RoundingMode.HALF_EVEN).longValueExact()
        val longitudeCorrection = Duration.ofNanos(longitudeNanos)
        // 固定 UTC+8 与设备时区无关；均时差按扣时后的同一绝对时刻计算。
        val equationOfTime = EquationOfTime.at(standardTime.toInstant(UTC8))
        val solarTime = standardTime.plus(longitudeCorrection).plus(equationOfTime)
        // 修正可跨日，原始日期合法不等于换算后仍在支持范围。
        if (solarTime.toLocalDate() !in BirthDateRange) {
            return TimeConversionOutcome.Invalid(listOf(InputIssue(InputField.DATE, InputIssueCode.SOLAR_TIME_OUT_OF_RANGE)))
        }
        val effectiveOffsetSeconds = if (input.daylightSaving) NINE_HOURS_SECONDS else EIGHT_HOURS_SECONDS
        // 问真兼容规则以出生真太阳时比较库的节气数值；标准时保留供核对和虚岁出生年计算。
        return TimeConversionOutcome.Valid(
            normalized,
            TimeContext(
                originalCalendarInput = input.date,
                civilSolarTime = civilTime,
                standardTime = standardTime,
                termComparisonTime = solarTime,
                dayHourTime = solarTime,
                termBasis = TermBasis.LOCAL_TRUE_SOLAR,
                longitudeCorrection = longitudeCorrection,
                equationOfTime = equationOfTime,
                dstApplied = input.daylightSaving,
                timeZoneId = zoneLabel,
                effectiveUtcOffsetSeconds = effectiveOffsetSeconds,
                dstAutoDetected = false,
            ),
        )
    }

    private fun convertFixedOffset(
        input: BirthInput,
        normalized: io.github.etherealvoyage.bazi.core.model.NormalizedBirthInput,
        civilTime: LocalDateTime,
        longitude: BigDecimal,
        offsetSeconds: Int,
    ): TimeConversionOutcome {
        val standardOffset = ZoneOffset.ofTotalSeconds(offsetSeconds)
        val standardTime = if (input.daylightSaving) civilTime.minusHours(1) else civilTime
        if (standardTime.toLocalDate() !in BirthDateRange) {
            return TimeConversionOutcome.Invalid(listOf(InputIssue(InputField.DATE, InputIssueCode.STANDARD_TIME_OUT_OF_RANGE)))
        }
        val utcInstant = standardTime.toInstant(standardOffset)
        val longitudeCorrection = computeLongitudeCorrection(longitude, offsetSeconds)
        val equationOfTime = EquationOfTime.at(utcInstant)
        val solarTime = standardTime.plus(longitudeCorrection).plus(equationOfTime)
        val beijingTime = LocalDateTime.ofInstant(utcInstant, UTC8)
        if (solarTime.toLocalDate() !in BirthDateRange || beijingTime.toLocalDate() !in BirthDateRange) {
            return TimeConversionOutcome.Invalid(listOf(InputIssue(InputField.DATE, InputIssueCode.SOLAR_TIME_OUT_OF_RANGE)))
        }
        val effectiveOffsetSeconds = if (input.daylightSaving) offsetSeconds + 3600 else offsetSeconds
        return TimeConversionOutcome.Valid(
            normalized,
            TimeContext(
                originalCalendarInput = input.date,
                civilSolarTime = civilTime,
                standardTime = standardTime,
                termComparisonTime = beijingTime,
                dayHourTime = solarTime,
                termBasis = TermBasis.UTC8_ASTRONOMICAL_TERM,
                longitudeCorrection = longitudeCorrection,
                equationOfTime = equationOfTime,
                dstApplied = input.daylightSaving,
                timeZoneId = formatUtcOffset(offsetSeconds),
                effectiveUtcOffsetSeconds = effectiveOffsetSeconds,
                dstAutoDetected = false,
            ),
        )
    }

    private fun convertIana(
        input: BirthInput,
        normalized: io.github.etherealvoyage.bazi.core.model.NormalizedBirthInput,
        civilTime: LocalDateTime,
        longitude: BigDecimal,
        zoneId: String,
    ): TimeConversionOutcome {
        val zone = ZoneId.of(zoneId)
        val rules = zone.rules
        if (input.dstOverride == null && rules.getValidOffsets(civilTime).isEmpty()) {
            // IANA 自动模式下春季夏令时拨快跳过的钟表时刻并不存在，拒绝猜测并引导核对或手动指定夏令时。
            return TimeConversionOutcome.Invalid(
                listOf(InputIssue(InputField.HOUR, InputIssueCode.DST_SKIPPED_TIME_NONEXISTENT)),
            )
        }
        val zoned = civilTime.atZone(zone)
        val autoInstant = zoned.toInstant()
        val stdOffset = rules.getStandardOffset(autoInstant)
        val ianaDst = rules.getDaylightSavings(autoInstant)
        val autoInDst = !ianaDst.isZero

        val effectiveOffset: ZoneOffset
        val dstDeduction: Duration
        val dstApplied: Boolean
        val dstAutoDetected: Boolean

        when (input.dstOverride) {
            null -> {
                effectiveOffset = zoned.offset
                dstDeduction = ianaDst
                dstApplied = autoInDst
                dstAutoDetected = autoInDst
            }
            false -> {
                effectiveOffset = stdOffset
                dstDeduction = Duration.ZERO
                dstApplied = false
                dstAutoDetected = false
            }
            true -> {
                if (autoInDst) {
                    effectiveOffset = zoned.offset
                    dstDeduction = ianaDst
                } else {
                    effectiveOffset = ZoneOffset.ofTotalSeconds(stdOffset.totalSeconds + 3600)
                    dstDeduction = Duration.ofHours(1)
                }
                dstApplied = true
                dstAutoDetected = false
            }
        }

        val standardTime = civilTime.minus(dstDeduction)
        if (standardTime.toLocalDate() !in BirthDateRange) {
            return TimeConversionOutcome.Invalid(listOf(InputIssue(InputField.DATE, InputIssueCode.STANDARD_TIME_OUT_OF_RANGE)))
        }
        val utcInstant = if (input.dstOverride == null) autoInstant else civilTime.toInstant(effectiveOffset)
        val longitudeCorrection = computeLongitudeCorrection(longitude, stdOffset.totalSeconds)
        val equationOfTime = EquationOfTime.at(utcInstant)
        val solarTime = standardTime.plus(longitudeCorrection).plus(equationOfTime)
        val beijingTime = LocalDateTime.ofInstant(utcInstant, UTC8)
        if (solarTime.toLocalDate() !in BirthDateRange || beijingTime.toLocalDate() !in BirthDateRange) {
            return TimeConversionOutcome.Invalid(listOf(InputIssue(InputField.DATE, InputIssueCode.SOLAR_TIME_OUT_OF_RANGE)))
        }
        return TimeConversionOutcome.Valid(
            normalized,
            TimeContext(
                originalCalendarInput = input.date,
                civilSolarTime = civilTime,
                standardTime = standardTime,
                termComparisonTime = beijingTime,
                dayHourTime = solarTime,
                termBasis = TermBasis.UTC8_ASTRONOMICAL_TERM,
                longitudeCorrection = longitudeCorrection,
                equationOfTime = equationOfTime,
                dstApplied = dstApplied,
                timeZoneId = zoneId,
                effectiveUtcOffsetSeconds = effectiveOffset.totalSeconds,
                dstAutoDetected = dstAutoDetected,
            ),
        )
    }

    private fun computeLongitudeCorrection(longitude: BigDecimal, standardOffsetSeconds: Int): Duration {
        val totalNanos = longitude.multiply(NANOS_PER_DEGREE)
            .subtract(BigDecimal.valueOf(standardOffsetSeconds.toLong()).multiply(NANOS_PER_SECOND))
            .setScale(0, RoundingMode.HALF_EVEN)
            .longValueExact()
        return Duration.ofNanos(totalNanos)
    }

    companion object {
        private val UTC8: ZoneOffset = ZoneOffset.ofHours(8)
        private const val EIGHT_HOURS_SECONDS = 8 * 3600
        private const val NINE_HOURS_SECONDS = 9 * 3600
        private val NANOS_PER_DEGREE = BigDecimal("240000000000")
        private val NANOS_PER_SECOND = BigDecimal("1000000000")

        private fun formatUtcOffset(offsetSeconds: Int): String {
            if (offsetSeconds == 0) return "UTC+0"
            val sign = if (offsetSeconds > 0) "+" else "-"
            val abs = kotlin.math.abs(offsetSeconds)
            val h = abs / 3600
            val m = (abs % 3600) / 60
            return if (m == 0) "UTC$sign$h" else String.format(java.util.Locale.ROOT, "UTC%s%d:%02d", sign, h, m)
        }
    }
}
