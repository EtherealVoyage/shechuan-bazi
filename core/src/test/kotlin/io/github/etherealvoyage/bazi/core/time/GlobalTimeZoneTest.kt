package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.DefaultBaziEngine
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalculationOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationRequest
import io.github.etherealvoyage.bazi.core.model.CalculationSettings
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import java.math.BigDecimal
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GlobalTimeZoneTest {
    private val converter = TimeConverter()
    private val engine = DefaultBaziEngine()

    @Test
    fun newYorkWinterAndSummerDstConversionAndManualOverride() {
        val nyPlace = PlaceInput.County(
            datasetId = "shechuan-places",
            dataVersion = "2026.12",
            placeId = "gn:5128581",
            displayName = "纽约",
            adminPath = "美国/New York/纽约",
            timeZone = TimeZoneSpec.Iana("America/New_York"),
        )
        val nyLon = BigDecimal("-74.0060")

        // 冬令时 EST (UTC-5)：自动不扣夏令时
        val winter = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(CalendarInput.Solar(2024, 1, 15), 10, 0, Gender.MALE, nyPlace, daylightSaving = false),
                resolvedCountyLongitude = nyLon,
            ),
        )
        assertEquals(TermBasis.UTC8_ASTRONOMICAL_TERM, winter.time.termBasis)
        assertEquals("America/New_York", winter.time.timeZoneId)
        assertEquals(-5 * 3600, winter.time.effectiveUtcOffsetSeconds)
        assertFalse(winter.time.dstApplied)
        assertFalse(winter.time.dstAutoDetected)
        assertEquals(LocalDateTime.of(2024, 1, 15, 10, 0), winter.time.standardTime)
        // 10:00 EST = 15:00 UTC = 23:00 UTC+8
        assertEquals(LocalDateTime.of(2024, 1, 15, 23, 0), winter.time.termComparisonTime)
        assertTrue(winter.input.warnings.isEmpty())

        // 夏令时 EDT (UTC-4)：自动检测并扣 1 小时得 EST 标准时
        val summerAuto = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(CalendarInput.Solar(2024, 7, 1), 10, 0, Gender.MALE, nyPlace, daylightSaving = false, dstOverride = null),
                resolvedCountyLongitude = nyLon,
            ),
        )
        assertEquals(-4 * 3600, summerAuto.time.effectiveUtcOffsetSeconds)
        assertTrue(summerAuto.time.dstApplied)
        assertTrue(summerAuto.time.dstAutoDetected)
        assertEquals(LocalDateTime.of(2024, 7, 1, 9, 0), summerAuto.time.standardTime)
        // 10:00 EDT = 14:00 UTC = 22:00 UTC+8
        assertEquals(LocalDateTime.of(2024, 7, 1, 22, 0), summerAuto.time.termComparisonTime)

        // 手动强制关闭夏令时（按 EST UTC-5 解释）
        val summerOff = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(CalendarInput.Solar(2024, 7, 1), 10, 0, Gender.MALE, nyPlace, daylightSaving = false, dstOverride = false),
                resolvedCountyLongitude = nyLon,
            ),
        )
        assertEquals(-5 * 3600, summerOff.time.effectiveUtcOffsetSeconds)
        assertFalse(summerOff.time.dstApplied)
        assertFalse(summerOff.time.dstAutoDetected)
        assertEquals(LocalDateTime.of(2024, 7, 1, 10, 0), summerOff.time.standardTime)
        assertEquals(LocalDateTime.of(2024, 7, 1, 23, 0), summerOff.time.termComparisonTime)

        // 冬令时手动强制开启夏令时（按 EDT UTC-4 解释）
        val winterForcedOn = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(CalendarInput.Solar(2024, 1, 15), 10, 0, Gender.MALE, nyPlace, daylightSaving = false, dstOverride = true),
                resolvedCountyLongitude = nyLon,
            ),
        )
        assertEquals(-4 * 3600, winterForcedOn.time.effectiveUtcOffsetSeconds)
        assertTrue(winterForcedOn.time.dstApplied)
        assertFalse(winterForcedOn.time.dstAutoDetected)
        assertEquals(LocalDateTime.of(2024, 1, 15, 9, 0), winterForcedOn.time.standardTime)
    }

    @Test
    fun tokyoSydneyAndKolkataOffsetsConvertAccurately() {
        // 东京 2024-01-15 12:00 JST (UTC+9) = 北京 11:00
        val tokyo = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 1, 15), 12, 0, Gender.FEMALE,
                    PlaceInput.ManualLongitude(BigDecimal("139.6917"), TimeZoneSpec.Iana("Asia/Tokyo")),
                    daylightSaving = false,
                ),
            ),
        )
        assertEquals(9 * 3600, tokyo.time.effectiveUtcOffsetSeconds)
        assertEquals(LocalDateTime.of(2024, 1, 15, 11, 0), tokyo.time.termComparisonTime)
        assertFalse(tokyo.time.dstApplied)

        // 悉尼南半球夏令时 2024-01-15 12:00 AEDT (UTC+11) = 北京 09:00
        val sydney = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 1, 15), 12, 0, Gender.FEMALE,
                    PlaceInput.ManualLongitude(BigDecimal("151.2093"), TimeZoneSpec.Iana("Australia/Sydney")),
                    daylightSaving = false,
                ),
            ),
        )
        assertEquals(11 * 3600, sydney.time.effectiveUtcOffsetSeconds)
        assertTrue(sydney.time.dstApplied)
        assertTrue(sydney.time.dstAutoDetected)
        assertEquals(LocalDateTime.of(2024, 1, 15, 9, 0), sydney.time.termComparisonTime)

        // 印度半小时偏移 2024-01-15 12:00 IST (UTC+5:30) = 北京 14:30
        val kolkata = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 1, 15), 12, 0, Gender.MALE,
                    PlaceInput.ManualLongitude(BigDecimal("88.3639"), TimeZoneSpec.Iana("Asia/Kolkata")),
                    daylightSaving = false,
                ),
            ),
        )
        assertEquals(5 * 3600 + 1800, kolkata.time.effectiveUtcOffsetSeconds)
        assertEquals(LocalDateTime.of(2024, 1, 15, 14, 30), kolkata.time.termComparisonTime)
    }

    @Test
    fun newYorkAcrossStartOfSpringUsesBeijingTermTimeAndLocalSolarHour() {
        // 2024 立春约在北京时间 16:26；纽约 2024-02-04 10:00 EST = 北京 23:00（已过立春）
        val outcome = assertIs<CalculationOutcome.Success>(
            engine.calculate(
                CalculationRequest(
                    input = BirthInput(
                        CalendarInput.Solar(2024, 2, 4), 10, 0, Gender.MALE,
                        PlaceInput.ManualLongitude(BigDecimal("-74.0060"), TimeZoneSpec.Iana("America/New_York")),
                        daylightSaving = false,
                    ),
                    resolvedCountyLongitude = null,
                    settings = CalculationSettings(),
                ),
            ),
        )
        assertEquals("甲辰", outcome.chart.calendar.pillars.year)
        assertEquals("丙寅", outcome.chart.calendar.pillars.month)
        // 纽约当地 10:00 EST（经度 -74° 与 -75° 差 +4min，2月均时差约 -14min）真太阳时在巳时（09:00–11:00）
        assertTrue(outcome.chart.calendar.pillars.hour.endsWith("巳"), "实际时柱：${outcome.chart.calendar.pillars.hour}")
        assertNotNull(outcome.chart.luck)
    }

    @Test
    fun chinaMainlandNeverAutoAppliesHistoricalDstAndSkipsNoticeForHkMoTw() {
        // 1988-06-15 大陆：提示但不自动扣夏令时
        val cn = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(1988, 6, 15), 12, 0, Gender.MALE,
                    PlaceInput.ManualLongitude(BigDecimal("116.4074"), TimeZoneSpec.ChinaMainlandUtc8),
                    daylightSaving = false,
                ),
            ),
        )
        assertFalse(cn.time.dstApplied)
        assertEquals(8 * 3600, cn.time.effectiveUtcOffsetSeconds)
        assertTrue(cn.input.warnings.contains(InputWarning.DAYLIGHT_SAVING_DATE_NOTICE))

        // 1988-06-15 香港固定 OFFSET:28800：不误报大陆 1986–1991 夏令时提示
        val hk = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(1988, 6, 15), 12, 0, Gender.MALE,
                    PlaceInput.ManualLongitude(BigDecimal("114.1657"), TimeZoneSpec.FixedOffset(8 * 3600)),
                    daylightSaving = false,
                ),
            ),
        )
        assertFalse(hk.time.dstApplied)
        assertTrue(hk.input.warnings.isEmpty())
    }

    @Test
    fun invalidTimeZoneReturnsInvalidIssue() {
        val badIana = assertIs<TimeConversionOutcome.Invalid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 6, 15), 12, 0, Gender.MALE,
                    PlaceInput.ManualLongitude(BigDecimal("120"), TimeZoneSpec.Iana("Mars/Olympus_Mons")),
                    daylightSaving = false,
                ),
            ),
        )
        assertTrue(badIana.issues.any { it.field == InputField.PLACE && it.code == InputIssueCode.INVALID_TIME_ZONE })

        val badOffset = assertIs<TimeConversionOutcome.Invalid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 6, 15), 12, 0, Gender.MALE,
                    PlaceInput.ManualLongitude(BigDecimal("120"), TimeZoneSpec.FixedOffset(20 * 3600)),
                    daylightSaving = false,
                ),
            ),
        )
        assertTrue(badOffset.issues.any { it.field == InputField.PLACE && it.code == InputIssueCode.INVALID_TIME_ZONE })
    }

    @Test
    fun ianaSpringForwardGapRejectedInAutoModeAndAllowedWithManualOverride() {
        val nyPlace = PlaceInput.ManualLongitude(BigDecimal("-74.0060"), TimeZoneSpec.Iana("America/New_York"))

        // 纽约 2024-03-10 02:00 拨快跳过至 03:00，02:30 在自动模式下不存在，必须拦截报错。
        val autoGap = assertIs<TimeConversionOutcome.Invalid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 3, 10), 2, 30, Gender.MALE,
                    nyPlace, daylightSaving = false, dstOverride = null,
                ),
            ),
        )
        assertTrue(autoGap.issues.any { it.field == InputField.HOUR && it.code == InputIssueCode.DST_SKIPPED_TIME_NONEXISTENT })

        // 手动强制关闭夏令时（按 EST UTC-5 解释）：02:30 EST = 07:30 UTC = 15:30 北京时间
        val forcedOff = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 3, 10), 2, 30, Gender.MALE,
                    nyPlace, daylightSaving = false, dstOverride = false,
                ),
            ),
        )
        assertEquals(-5 * 3600, forcedOff.time.effectiveUtcOffsetSeconds)
        assertFalse(forcedOff.time.dstApplied)
        assertEquals(LocalDateTime.of(2024, 3, 10, 2, 30), forcedOff.time.standardTime)
        assertEquals(LocalDateTime.of(2024, 3, 10, 15, 30), forcedOff.time.termComparisonTime)

        // 手动强制开启夏令时（按 EDT UTC-4 解释）：02:30 EDT = 06:30 UTC = 14:30 北京时间
        val forcedOn = assertIs<TimeConversionOutcome.Valid>(
            converter.convert(
                BirthInput(
                    CalendarInput.Solar(2024, 3, 10), 2, 30, Gender.MALE,
                    nyPlace, daylightSaving = false, dstOverride = true,
                ),
            ),
        )
        assertEquals(-4 * 3600, forcedOn.time.effectiveUtcOffsetSeconds)
        assertTrue(forcedOn.time.dstApplied)
        assertEquals(LocalDateTime.of(2024, 3, 10, 1, 30), forcedOn.time.standardTime)
        assertEquals(LocalDateTime.of(2024, 3, 10, 14, 30), forcedOn.time.termComparisonTime)
    }

    @Test
    fun fullChartsWorkForYear1600AndYear2200() {
        for (year in listOf(1600, 2200)) {
            val res = assertIs<CalculationOutcome.Success>(
                engine.calculate(
                    CalculationRequest(
                        input = BirthInput(
                            CalendarInput.Solar(year, 6, 15), 12, 0, Gender.MALE,
                            PlaceInput.ManualLongitude(BigDecimal("120")),
                            daylightSaving = false,
                        ),
                        resolvedCountyLongitude = null,
                        settings = CalculationSettings(),
                    ),
                ),
            )
            assertEquals(2, res.chart.calendar.pillars.year.length)
            assertEquals(2, res.chart.calendar.pillars.month.length)
            assertEquals(2, res.chart.calendar.pillars.day.length)
            assertEquals(2, res.chart.calendar.pillars.hour.length)
            assertNotNull(res.chart.fortuneStart)
        }
    }
}
