package io.github.etherealvoyage.bazi.core

import io.github.etherealvoyage.bazi.core.calendar.TymeCalendarAdapter
import io.github.etherealvoyage.bazi.core.calendar.PillarRelations
import io.github.etherealvoyage.bazi.core.model.CalculationOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationRequest
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.TimeConversionOutcome
import io.github.etherealvoyage.bazi.core.time.TimeConverter

// 完整排盘入口：一次校验和时间换算，再按同一组合盘算出全部结果。普通同步函数，由调用方放到后台线程。
// 不读任何隐藏的全局设置；所有设置都从请求里来，并原样写进结果。
interface BaziEngine {
    fun calculate(request: CalculationRequest): CalculationOutcome
}

class DefaultBaziEngine : BaziEngine {
    private val timeConverter = TimeConverter()
    private val calendar = TymeCalendarAdapter()

    override fun calculate(request: CalculationRequest): CalculationOutcome {
        // 序号由 app 生成，负数是程序缺陷，直接报错，不伪装成用户输入错误。
        require(request.fortunesThroughIndex >= 0) { "fortunesThroughIndex 不能为负：${request.fortunesThroughIndex}" }
        val converted = timeConverter.convert(request.input, request.resolvedCountyLongitude)
        if (converted is TimeConversionOutcome.Invalid) return CalculationOutcome.Invalid(converted.issues)
        converted as TimeConversionOutcome.Valid
        val settings = request.settings
        val fortune = calendar.fortune(
            converted.time, request.input.gender, settings.ziHourRule, settings.fortuneStartMethod, request.fortunesThroughIndex,
        )
        val pillars = fortune.pillars.pillars
        return CalculationOutcome.Success(
            ChartResult(
                converted.input, converted.time, settings, fortune.pillars,
                calendar.pillarAnalysis(pillars), calendar.auxiliary(pillars),
                fortune.start, fortune.luck, PillarRelations.find(pillars, calendar),
            ),
        )
    }
}
