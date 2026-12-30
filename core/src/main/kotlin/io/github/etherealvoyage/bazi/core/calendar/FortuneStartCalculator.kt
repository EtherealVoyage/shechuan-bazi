package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartOutcome
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.core.time.TimeConverter
import java.math.BigDecimal

class FortuneStartCalculator {
    private val timeConverter = TimeConverter()
    private val calendar = TymeCalendarAdapter()

    fun calculate(
        input: BirthInput,
        ziHourRule: ZiHourRule = ZiHourRule.NEXT_DAY_AT_23,
        method: FortuneStartMethod = FortuneStartMethod.TRADITIONAL_SECONDS,
        resolvedCountyLongitude: BigDecimal? = null,
    ): FortuneStartOutcome = when (val converted = timeConverter.convert(input, resolvedCountyLongitude)) {
        is TimeConversionOutcome.Invalid -> FortuneStartOutcome.Invalid(converted.issues)
        is TimeConversionOutcome.Valid -> {
            val result = calendar.fortuneStart(converted.time, input.gender, ziHourRule, method)
            FortuneStartOutcome.Valid(converted.input, converted.time, result.first, result.second)
        }
    }
}
