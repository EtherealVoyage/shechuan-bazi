package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.core.time.TimeConverter
import java.math.BigDecimal

// 先走统一校验和时间换算，避免排盘另起一套扣时规则或带着非法输入调用历法库。
class FourPillarsCalculator {
    private val timeConverter = TimeConverter()
    private val calendar = TymeCalendarAdapter()

    fun calculate(
        input: BirthInput,
        ziHourRule: ZiHourRule = ZiHourRule.NEXT_DAY_AT_23,
        resolvedCountyLongitude: BigDecimal? = null,
    ): FourPillarsOutcome = when (val converted = timeConverter.convert(input, resolvedCountyLongitude)) {
        is TimeConversionOutcome.Invalid -> FourPillarsOutcome.Invalid(converted.issues)
        is TimeConversionOutcome.Valid -> FourPillarsOutcome.Valid(
            converted.input, converted.time, calendar.fourPillars(converted.time, ziHourRule),
        )
    }
}
