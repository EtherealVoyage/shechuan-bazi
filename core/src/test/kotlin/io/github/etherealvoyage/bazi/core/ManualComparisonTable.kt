package io.github.etherealvoyage.bazi.core

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalculationOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationRequest
import io.github.etherealvoyage.bazi.core.model.CalculationSettings
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.HiddenStem
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import org.junit.Assume.assumeTrue
import java.io.File
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertIs

// 生成给 Warren 人工核对的 CSV。只在设置环境变量 BAZI_MANUAL_TABLE=<输出路径> 时运行，平时构建跳过。
// 输出放 workspace/reports，不进源码 Git；文件是带 BOM 的 UTF-8，Excel 能直接打开中文。
class ManualComparisonTable {
    private data class Case(
        val note: String,
        val input: BirthInput,
        val placeLabel: String,
        val settings: CalculationSettings = CalculationSettings(),
    )

    @Test
    fun writeTable() {
        // 生成器会整份写入 CSV。日常测试默认跳过，避免覆盖已经手填的问真结果和差异说明。
        val target = System.getenv("BAZI_MANUAL_TABLE")
        assumeTrue("未指定输出路径，跳过对照表生成", !target.isNullOrBlank())
        val engine = DefaultBaziEngine()
        val rows = cases().map { case ->
            val chart = assertIs<CalculationOutcome.Success>(engine.calculate(CalculationRequest(case.input, null, case.settings))).chart
            row(case, chart)
        }
        val text = (listOf(HEADER) + rows).joinToString("\r\n") { line -> line.joinToString(",") { csv(it) } } + "\r\n"
        File(target).apply { parentFile.mkdirs() }.writeText("﻿" + text, Charsets.UTF_8)
    }

    private fun cases(): List<Case> {
        fun solar(y: Int, m: Int, d: Int, h: Int, min: Int, g: Gender, place: PlaceInput, dst: Boolean = false) =
            BirthInput(CalendarInput.Solar(y, m, d), h, min, g, place, dst)
        fun lng(value: String) = PlaceInput.ManualLongitude(BigDecimal(value))
        val beijing = lng("116.4")
        return listOf(
            Case("基准：男，阳年（戊寅）", solar(1998, 6, 24, 12, 0, Gender.MALE, beijing), "北京 116.4°E"),
            Case("同上改女：阳年女命逆行", solar(1998, 6, 24, 12, 0, Gender.FEMALE, beijing), "北京 116.4°E"),
            Case("女，阴年（丁丑）顺行", solar(1997, 11, 17, 8, 30, Gender.FEMALE, lng("121.5")), "上海 121.5°E"),
            Case("男，阴年（乙巳）逆行", solar(2025, 8, 8, 15, 20, Gender.MALE, lng("113.3")), "广州 113.3°E"),
            Case("子时 23:30，默认 23 点换日", solar(2000, 3, 15, 23, 30, Gender.MALE, lng("120")), "东经 120°（真太阳时≈北京时）"),
            Case("同上改午夜换日", solar(2000, 3, 15, 23, 30, Gender.MALE, lng("120")), "东经 120°（真太阳时≈北京时）",
                CalculationSettings(ziHourRule = ZiHourRule.MIDNIGHT)),
            Case("起运：整天/时辰法", solar(1998, 6, 24, 12, 0, Gender.MALE, beijing), "北京 116.4°E",
                CalculationSettings(fortuneStartMethod = FortuneStartMethod.WHOLE_DAY_HOUR)),
            Case("起运：分钟法", solar(1998, 6, 24, 12, 0, Gender.MALE, beijing), "北京 116.4°E",
                CalculationSettings(fortuneStartMethod = FortuneStartMethod.MINUTE)),
            Case("起运：元亨利贞", solar(1998, 6, 24, 12, 0, Gender.MALE, beijing), "北京 116.4°E",
                CalculationSettings(fortuneStartMethod = FortuneStartMethod.CHINA95)),
            Case("夏令时开（1988 年实施期内）", solar(1988, 7, 10, 10, 0, Gender.FEMALE, beijing, dst = true), "北京 116.4°E"),
            Case("同上夏令时关", solar(1988, 7, 10, 10, 0, Gender.FEMALE, beijing, dst = false), "北京 116.4°E"),
            Case("西部经度：乌鲁木齐", solar(1990, 5, 1, 9, 0, Gender.MALE, lng("87.6")), "乌鲁木齐 87.6°E"),
            Case("西部经度：拉萨", solar(1985, 12, 20, 7, 30, Gender.FEMALE, lng("91.1")), "拉萨 91.1°E"),
            Case("农历闰月输入（2020 闰四月初十）",
                BirthInput(CalendarInput.Lunar(LunarDate(2020, 4, 10, true)), 14, 0, Gender.MALE, beijing, false), "北京 116.4°E"),
            Case("农历普通月（2020 四月初十，对照闰月）",
                BirthInput(CalendarInput.Lunar(LunarDate(2020, 4, 10, false)), 14, 0, Gender.MALE, beijing, false), "北京 116.4°E"),
            Case("直接输入真太阳时", solar(1995, 9, 9, 6, 45, Gender.FEMALE, PlaceInput.DirectSolar), "（直接真太阳时，无经度）"),
            Case("1949 年前", solar(1935, 4, 18, 16, 0, Gender.MALE, lng("118.8")), "南京 118.8°E"),
            Case("北京时间立春前 2 分钟", solar(2026, 2, 4, 4, 0, Gender.MALE, lng("120")), "东经 120°"),
            Case("北京时间立春后 2 分钟（真太阳时仍在前）", solar(2026, 2, 4, 4, 4, Gender.MALE, lng("120")), "东经 120°"),
            Case("交节前后：2026 立冬当天上午", solar(2026, 11, 7, 9, 0, Gender.FEMALE, beijing), "北京 116.4°E"),
        )
    }

    private fun row(case: Case, chart: ChartResult): List<String> {
        val input = case.input
        val raw = when (val date = input.date) {
            is CalendarInput.Solar -> "公历 %04d-%02d-%02d".format(date.year, date.month, date.day)
            is CalendarInput.Lunar -> "农历 %d年%s%d月%d日".format(date.date.year, if (date.date.leapMonth) "闰" else "", date.date.month, date.date.day)
        } + " %02d:%02d %s".format(input.hour, input.minute, if (input.gender == Gender.MALE) "男" else "女")
        val time = chart.time
        val pillars = chart.calendar.pillars
        val analysis = chart.analysis
        fun hidden(h: HiddenStem?) = h?.let { "${it.stem}${TEN_GOD[it.tenGod.ordinal]}" } ?: "-"
        fun detail(p: io.github.etherealvoyage.bazi.core.model.PillarDetail) =
            "${hidden(p.hiddenStems.main)}/${hidden(p.hiddenStems.middle)}/${hidden(p.hiddenStems.residual)}"
        fun stemGod(t: TenGod?) = t?.let { TEN_GOD[it.ordinal] } ?: "日主"
        val start = when (val value = chart.fortuneStart.value) {
            is FortuneStartValue.Available -> value.interval to value.startTime
            is FortuneStartValue.StartOutsideSupportedRange -> value.interval to value.startTime
            FortuneStartValue.MissingTargetJie -> null
        }
        val decades = chart.luck?.decades.orEmpty().take(3).joinToString("；") {
            "${it.pillar} ${it.startAge}-${it.endAge}虚岁 ${it.startYear}-${it.endYear}"
        }
        return listOf(
            case.note,
            raw,
            "%04d-%02d-%02d %02d:%02d".format(chart.input.civilSolarTime.year, chart.input.civilSolarTime.monthValue,
                chart.input.civilSolarTime.dayOfMonth, chart.input.civilSolarTime.hour, chart.input.civilSolarTime.minute),
            case.placeLabel,
            "子时：${if (case.settings.ziHourRule == ZiHourRule.NEXT_DAY_AT_23) "23点换日" else "午夜换日"}；" +
                "起运：${METHOD.getValue(case.settings.fortuneStartMethod)}；夏令时：${if (input.daylightSaving) "开" else "关"}",
            if (time.termBasis == TermBasis.DIRECT_INPUT) "直接输入，节气按所输时间判断" else time.dayHourTime.format(SECOND),
            "${pillars.year} ${pillars.month} ${pillars.day} ${pillars.hour}",
            "年 ${detail(analysis.year)}｜月 ${detail(analysis.month)}｜日 ${detail(analysis.day)}｜时 ${detail(analysis.hour)}",
            "年${stemGod(analysis.year.stemTenGod)} 月${stemGod(analysis.month.stemTenGod)} 日主 时${stemGod(analysis.hour.stemTenGod)}",
            start?.first?.let { "${it.years}年${it.months}月${it.days}天${it.hours}时${it.minutes}分" } ?: "缺段",
            start?.second?.format(MINUTE) ?: "缺段",
            decades,
            chart.input.warnings.joinToString("；") { WARNING[it.name] ?: it.name },
            "",
            "",
        )
    }

    private fun csv(value: String) = if (value.any { it == ',' || it == '"' || it == '\n' }) "\"${value.replace("\"", "\"\"")}\"" else value

    private companion object {
        val SECOND: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val TEN_GOD = listOf("比肩", "劫财", "食神", "伤官", "偏财", "正财", "七杀", "正官", "偏印", "正印")
        val METHOD = mapOf(
            FortuneStartMethod.TRADITIONAL_SECONDS to "传统比例（按秒折算）",
            FortuneStartMethod.WHOLE_DAY_HOUR to "整天/时辰法",
            FortuneStartMethod.MINUTE to "分钟法",
            FortuneStartMethod.CHINA95 to "元亨利贞",
        )
        val WARNING = mapOf(
            "HISTORICAL_TIME_BASIS_UNVERIFIED" to "1949年前：不还原历史时区和更早夏令时",
            "DAYLIGHT_SAVING_DATE_NOTICE" to "该日在1986—1991夏令时期间",
            "DAYLIGHT_SAVING_SOLAR_DATE_POSSIBLE" to "可能涉及夏令时，请核对原始记录",
            "DAYLIGHT_SAVING_SKIPPED_TIME" to "该钟点在夏令时拨快时跳过",
            "DAYLIGHT_SAVING_REPEATED_TIME" to "该钟点在夏令时拨回时出现两次",
        )
        val HEADER = listOf(
            "说明（这一行测什么）",
            "原始输入（历法、日期、钟表时间、性别）",
            "换算公历（农历输入时为换算结果）",
            "出生地经度",
            "设置（子时派别；起运算法；夏令时开关）",
            "真太阳时（问真兼容：节气比较、年月日时及起运依据）",
            "四柱（年 月 日 时）",
            "藏干（本气/中气/余气，后附十神；-表示没有）",
            "天干十神（日柱为日主）",
            "出生到起运（年月天时分）",
            "起运日期（常规为出生真太阳时加起运间隔，未换算北京时间；直接模式按所输时间）",
            "前3步大运（干支 农历年差虚岁 立春年标签；流年另按公历年）",
            "提示",
            "问真结果（请填写）",
            "差异说明（请填写）",
        )
    }
}
