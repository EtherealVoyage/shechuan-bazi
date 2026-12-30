package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.FourPillarsOutcome
import io.github.etherealvoyage.bazi.core.model.PillarAnalysisOutcome
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.math.BigDecimal

class PillarAnalysisCalculator {
    private val pillarsCalculator = FourPillarsCalculator()
    private val calendar = TymeCalendarAdapter()

    fun calculate(
        input: BirthInput,
        ziHourRule: ZiHourRule = ZiHourRule.NEXT_DAY_AT_23,
        resolvedCountyLongitude: BigDecimal? = null,
    ): PillarAnalysisOutcome = when (val result = pillarsCalculator.calculate(input, ziHourRule, resolvedCountyLongitude)) {
        is FourPillarsOutcome.Invalid -> PillarAnalysisOutcome.Invalid(result.issues)
        is FourPillarsOutcome.Valid -> PillarAnalysisOutcome.Valid(
            result.input, result.time, result.calendar, calendar.pillarAnalysis(result.calendar.pillars),
        )
    }
}
