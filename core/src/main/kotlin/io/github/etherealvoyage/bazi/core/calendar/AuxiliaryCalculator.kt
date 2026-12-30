package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.AuxiliaryOutcome
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.math.BigDecimal

class AuxiliaryCalculator {
    private val pillarsCalculator = FourPillarsCalculator()
    private val calendar = TymeCalendarAdapter()

    fun calculate(
        input: BirthInput,
        ziHourRule: ZiHourRule = ZiHourRule.NEXT_DAY_AT_23,
        resolvedCountyLongitude: BigDecimal? = null,
    ): AuxiliaryOutcome = when (val result = pillarsCalculator.calculate(input, ziHourRule, resolvedCountyLongitude)) {
        is FourPillarsOutcome.Invalid -> AuxiliaryOutcome.Invalid(result.issues)
        is FourPillarsOutcome.Valid -> AuxiliaryOutcome.Valid(
            result.input, result.time, result.calendar, calendar.auxiliary(result.calendar.pillars),
        )
    }
}
