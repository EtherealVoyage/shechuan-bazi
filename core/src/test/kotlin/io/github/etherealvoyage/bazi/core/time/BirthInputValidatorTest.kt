package io.github.etherealvoyage.bazi.core.time

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputValidationOutcome
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@RunWith(Parameterized::class)
class BirthInputValidatorTest(private val sample: Sample) {
    data class Sample(
        val id: String,
        val input: BirthInput,
        val issues: List<InputIssue> = emptyList(),
        val solarDate: String = "2025-08-23",
        val lunarDate: LunarDate? = null,
        val longitude: BigDecimal? = BigDecimal("120"),
        val countyLongitude: BigDecimal? = null,
        val historical: Boolean = false,
        val basis: String = RULES,
    ) {
        override fun toString(): String = id
    }

    @Test
    fun matchesIndependentExpectation() {
        val outcome = BirthInputValidator().validate(sample.input, sample.countyLongitude)
        if (sample.issues.isNotEmpty()) {
            // 非法输入只核对错误；样例中的默认日期不是该非法输入转换成功的预期。
            assertEquals(sample.issues, assertIs<InputValidationOutcome.Invalid>(outcome, sample.basis).issues, sample.basis)
        } else {
            val value = assertIs<InputValidationOutcome.Valid>(outcome, sample.basis).value
            assertEquals(sample.input, value.original, sample.basis)
            assertEquals(LocalDate.parse(sample.solarDate).atTime(sample.input.hour, sample.input.minute), value.civilSolarTime, sample.basis)
            assertEquals(sample.longitude, value.longitude, sample.basis)
            if (sample.lunarDate != null) assertEquals(sample.lunarDate, value.lunarDate, sample.basis)
            val expectedWarnings = if (sample.historical) listOf(InputWarning.HISTORICAL_TIME_BASIS_UNVERIFIED) else emptyList()
            assertEquals(expectedWarnings, value.warnings, sample.basis)
        }
    }

    companion object {
        // 每例保留自身来源；默认 RULES 仅用于产品字段规则，不能代替独立历法日期资料。
        const val RULES = "Warren 2026-11-09已确认；requirements R02/R03/R04、architecture 4.1；原始输入校验，不含扣时/太阳时"
        private const val HKO = "https://www.hko.gov.hk/tc/gts/time/calendar/text/files/"
        private val base = BirthInput(CalendarInput.Solar(2025, 8, 23), 12, 0, Gender.FEMALE, PlaceInput.ManualLongitude(BigDecimal("120")), false)
        private val county = PlaceInput.County("test-source", "1", "test-place", "测试地点", "测试路径")

        private fun solar(year: Int, month: Int, day: Int): BirthInput = base.copy(date = CalendarInput.Solar(year, month, day))

        private fun lunar(
            id: String, year: Int, month: Int, day: Int, leap: Boolean, expectedDate: String,
            basis: String, issue: InputIssue? = null, historical: Boolean = false,
        ): Sample = Sample(
            id = id,
            input = base.copy(date = CalendarInput.Lunar(LunarDate(year, month, day, leap))),
            issues = listOfNotNull(issue),
            solarDate = expectedDate,
            lunarDate = LunarDate(year, month, day, leap),
            historical = historical,
            basis = basis,
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Sample>> = listOf(
            lunar("I01-regular-sixth-last", 2025, 6, 30, false, "2025-07-24", "${HKO}T2025c.txt；07-24三十"),
            lunar("I02-leap-sixth-first", 2025, 6, 1, true, "2025-07-25", "${HKO}T2025c.txt；07-25闰六月"),
            lunar("I03-leap-sixth-last", 2025, 6, 29, true, "2025-08-22", "${HKO}T2025c.txt；08-22廿九"),
            lunar("I04-reject-leap-sixth-thirty", 2025, 6, 30, true, "2025-08-23", "${HKO}T2025c.txt；08-23已七月初一",
                InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)),
            lunar("I05-seventh-first", 2025, 7, 1, false, "2025-08-23", "${HKO}T2025c.txt；08-23七月"),
            lunar("I06-reject-no-leap-fifth", 2025, 5, 1, true, "2025-05-27", "${HKO}T2025c.txt；五月后直接六月，只有闰六月",
                InputIssue(InputField.MONTH, InputIssueCode.LEAP_MONTH_DOES_NOT_EXIST)),
            lunar("I07-2024-new-year", 2024, 1, 1, false, "2024-02-10", "${HKO}T2024c.txt；02-10正月"),
            lunar("I08-gregorian-leap-day", 2024, 1, 20, false, "2024-02-29", "${HKO}T2024c.txt；02-29二十"),
            lunar("I09-previous-lunar-year-in-range", 1900, 11, 11, false, "1901-01-01",
                "${HKO}T1901c.txt；01-01十一、01-20十二月、02-19正月，推导农历年/月", historical = true),
            lunar("I10-1900-now-supported", 1900, 11, 10, false, "1900-12-31",
                "${HKO}T1901c.txt；范围已扩至1600–2200", historical = true),
            lunar("I11-last-2100-date", 2100, 12, 1, false, "2100-12-31", "${HKO}T2100c.txt；12-31十二月"),
            lunar("I12-2101-now-supported", 2100, 12, 2, false, "2101-01-01",
                "${HKO}T2100c.txt；范围已扩至1600–2200"),
            Sample("solar-1901-supported", solar(1901, 1, 1), solarDate = "1901-01-01", lunarDate = LunarDate(1900, 11, 11, false),
                historical = true, basis = "${HKO}T1901c.txt + $RULES"),
            Sample("solar-2100-supported", solar(2100, 12, 31), solarDate = "2100-12-31", lunarDate = LunarDate(2100, 12, 1, false),
                basis = "${HKO}T2100c.txt + $RULES"),
            Sample("solar-1600-first-supported", solar(1600, 1, 1), solarDate = "1600-01-01", historical = true),
            Sample("solar-2200-last-supported", solar(2200, 12, 31), solarDate = "2200-12-31"),
            Sample("solar-before-limit", solar(1599, 12, 31), listOf(InputIssue(InputField.DATE, InputIssueCode.DATE_OUT_OF_RANGE))),
            Sample("solar-after-limit", solar(2201, 1, 1), listOf(InputIssue(InputField.DATE, InputIssueCode.DATE_OUT_OF_RANGE))),
            Sample("solar-2024-leap-day", solar(2024, 2, 29), solarDate = "2024-02-29", lunarDate = LunarDate(2024, 1, 20, false),
                basis = "${HKO}T2024c.txt；02-29二十"),
            Sample("solar-2025-not-leap", solar(2025, 2, 29), listOf(InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)), basis = "公历闰年规则：2025不被4整除"),
            Sample("solar-2100-not-leap", solar(2100, 2, 29), listOf(InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)), basis = "公历闰年规则：2100被100但不被400整除"),
            Sample("solar-month-zero", solar(2025, 0, 1), listOf(InputIssue(InputField.MONTH, InputIssueCode.INVALID_MONTH))),
            Sample("solar-april-thirty-one", solar(2025, 4, 31), listOf(InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)), basis = "公历四月仅30日"),
            Sample("hour-negative", base.copy(hour = -1), listOf(InputIssue(InputField.HOUR, InputIssueCode.INVALID_HOUR))),
            Sample("hour-twenty-four", base.copy(hour = 24), listOf(InputIssue(InputField.HOUR, InputIssueCode.INVALID_HOUR))),
            Sample("minute-negative", base.copy(minute = -1), listOf(InputIssue(InputField.MINUTE, InputIssueCode.INVALID_MINUTE))),
            Sample("minute-sixty", base.copy(minute = 60), listOf(InputIssue(InputField.MINUTE, InputIssueCode.INVALID_MINUTE))),
            Sample("minute-first", base.copy(hour = 0, minute = 0)),
            Sample("minute-last", base.copy(hour = 23, minute = 59)),
            Sample("longitude-negative-limit", base.copy(place = PlaceInput.ManualLongitude(BigDecimal("-180"))), longitude = BigDecimal("-180")),
            Sample("longitude-positive-limit", base.copy(place = PlaceInput.ManualLongitude(BigDecimal("180"))), longitude = BigDecimal("180")),
            Sample("longitude-before-limit", base.copy(place = PlaceInput.ManualLongitude(BigDecimal("-180.0001"))),
                listOf(InputIssue(InputField.LONGITUDE, InputIssueCode.LONGITUDE_OUT_OF_RANGE))),
            Sample("longitude-after-limit", base.copy(place = PlaceInput.ManualLongitude(BigDecimal("180.0001"))),
                listOf(InputIssue(InputField.LONGITUDE, InputIssueCode.LONGITUDE_OUT_OF_RANGE))),
            Sample("longitude-preserves-decimals", base.copy(place = PlaceInput.ManualLongitude(BigDecimal("87.000100"))), longitude = BigDecimal("87.000100")),
            Sample("direct-input", base.copy(place = PlaceInput.DirectSolar), longitude = null),
            Sample("direct-input-with-dst", base.copy(place = PlaceInput.DirectSolar, daylightSaving = true),
                listOf(InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST))),
            Sample("regular-dst-preserves-civil-input", base.copy(daylightSaving = true)),
            Sample("county-not-resolved", base.copy(place = county), listOf(InputIssue(InputField.PLACE, InputIssueCode.PLACE_NOT_RESOLVED))),
            Sample("county-valid", base.copy(place = county), longitude = BigDecimal("87.5"), countyLongitude = BigDecimal("87.5")),
            Sample("county-longitude-outside", base.copy(place = county), listOf(InputIssue(InputField.LONGITUDE, InputIssueCode.LONGITUDE_OUT_OF_RANGE)),
                countyLongitude = BigDecimal("181")),
            Sample("county-identity-missing", base.copy(place = county.copy(placeId = "")), listOf(InputIssue(InputField.PLACE, InputIssueCode.PLACE_FIELDS_MISSING)),
                countyLongitude = BigDecimal("120")),
            Sample("historical-last-date", solar(1948, 12, 31), solarDate = "1948-12-31", historical = true),
            Sample("historical-cutoff", solar(1949, 1, 1), solarDate = "1949-01-01"),
            lunar("lunar-negative-month", 2025, -6, 1, true, "2025-07-25", RULES, InputIssue(InputField.MONTH, InputIssueCode.INVALID_MONTH)),
            lunar("lunar-month-thirteen", 2025, 13, 1, false, "2025-08-23", RULES, InputIssue(InputField.MONTH, InputIssueCode.INVALID_MONTH)),
            lunar("lunar-day-zero", 2025, 7, 0, false, "2025-08-23", RULES, InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)),
            lunar("lunar-day-thirty-one", 2025, 7, 31, false, "2025-08-23", RULES, InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY)),
            lunar("lunar-year-extreme", Int.MIN_VALUE, 7, 1, false, "2025-08-23", RULES, InputIssue(InputField.DATE, InputIssueCode.DATE_OUT_OF_RANGE)),
            Sample("multiple-issues-kept", base.copy(hour = 24, minute = 60, place = PlaceInput.DirectSolar, daylightSaving = true),
                listOf(InputIssue(InputField.HOUR, InputIssueCode.INVALID_HOUR), InputIssue(InputField.MINUTE, InputIssueCode.INVALID_MINUTE),
                    InputIssue(InputField.DAYLIGHT_SAVING, InputIssueCode.DIRECT_SOLAR_WITH_DST))),
        ).map { arrayOf(it) }
    }
}
