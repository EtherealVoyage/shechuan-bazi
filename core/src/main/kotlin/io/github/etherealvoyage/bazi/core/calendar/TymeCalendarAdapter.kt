package io.github.etherealvoyage.bazi.core.calendar

import com.tyme.eightchar.ChildLimit
import com.tyme.eightchar.DecadeFortune
import com.tyme.eightchar.EightChar
import com.tyme.eightchar.ChildLimitInfo
import com.tyme.eightchar.provider.ChildLimitProvider
import com.tyme.eightchar.provider.impl.China95ChildLimitProvider
import com.tyme.eightchar.provider.impl.DefaultChildLimitProvider
import com.tyme.eightchar.provider.impl.DefaultEightCharProvider
import com.tyme.eightchar.provider.impl.LunarSect1ChildLimitProvider
import com.tyme.eightchar.provider.impl.LunarSect2ChildLimitProvider
import com.tyme.eightchar.provider.impl.LunarSect2EightCharProvider
import com.tyme.enums.YinYang
import com.tyme.lunar.LunarDay
import com.tyme.lunar.LunarMonth
import com.tyme.lunar.LunarYear
import com.tyme.sixtycycle.EarthBranch
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle
import com.tyme.sixtycycle.SixtyCycleYear
import com.tyme.solar.SolarDay
import com.tyme.solar.SolarTerm
import com.tyme.solar.SolarTime
import io.github.etherealvoyage.bazi.core.model.AuxiliaryCalculation
import io.github.etherealvoyage.bazi.core.model.FlowMonth
import io.github.etherealvoyage.bazi.core.model.FlowYear
import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.FourPillarsCalculation
import io.github.etherealvoyage.bazi.core.model.FortuneDirection
import io.github.etherealvoyage.bazi.core.model.FortuneStartCalculation
import io.github.etherealvoyage.bazi.core.model.FortuneStartInterval
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneStartValue
import io.github.etherealvoyage.bazi.core.model.FortuneTransitionRule
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.HiddenStem
import io.github.etherealvoyage.bazi.core.model.HiddenStems
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.JieSide
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.LifeStage
import io.github.etherealvoyage.bazi.core.model.LuckCycles
import io.github.etherealvoyage.bazi.core.model.LuckDecade
import io.github.etherealvoyage.bazi.core.model.PillarAnalysis
import io.github.etherealvoyage.bazi.core.model.PillarAuxiliary
import io.github.etherealvoyage.bazi.core.model.PillarColumnSnapshot
import io.github.etherealvoyage.bazi.core.model.PillarDetail
import io.github.etherealvoyage.bazi.core.model.PillarPosition
import io.github.etherealvoyage.bazi.core.model.PillarRelation
import io.github.etherealvoyage.bazi.core.model.RelationRule
import io.github.etherealvoyage.bazi.core.model.SolarTermPosition
import io.github.etherealvoyage.bazi.core.model.TermDistance
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.core.model.TimeContext
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.core.model.VoidBranches
import io.github.etherealvoyage.bazi.core.time.BirthDateRange
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// tyme4j 类型只留在本适配层；返回自有值对象，防止调用方绕过共享锁继续访问库状态。
internal class TymeCalendarAdapter {
    fun toLunarDate(date: LocalDate): LunarDate = synchronized(calendarLock) {
        val lunar = SolarDay.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunarDay
        // 库用负月份表示闰月，领域对象用正月份和独立标志，原始农历含义不能丢失。
        LunarDate(lunar.year, abs(lunar.month), lunar.day, lunar.month < 0)
    }

    fun toSolarDate(date: LunarDate): LunarDateConversion = synchronized(calendarLock) {
        // 调用前已校验年月日的基本范围；这里补真实闰月和月长，避免库异常代替字段错误。
        if (date.leapMonth && LunarYear.fromYear(date.year).leapMonth != date.month) {
            return@synchronized LunarDateConversion.Invalid(InputIssue(InputField.MONTH, InputIssueCode.LEAP_MONTH_DOES_NOT_EXIST))
        }
        val monthValue = if (date.leapMonth) -date.month else date.month
        if (date.day > LunarMonth.fromYm(date.year, monthValue).dayCount) {
            return@synchronized LunarDateConversion.Invalid(InputIssue(InputField.DAY, InputIssueCode.INVALID_DAY))
        }
        val solar = LunarDay.fromYmd(date.year, monthValue, date.day).solarDay
        LunarDateConversion.Valid(LocalDate.of(solar.year, solar.month, solar.day))
    }

    fun fourPillars(time: TimeContext, ziHourRule: ZiHourRule): FourPillarsCalculation = synchronized(calendarLock) {
        // 库只支持整秒；两条路径各在此向下取整一次，不能四舍五入越过交节或子时边界。
        val termTime = time.termComparisonTime.withNano(0)
        val dayHourTime = time.dayHourTime.withNano(0)
        val termSolar = toSolarTime(termTime)
        val termCycles = termSolar.sixtyCycleHour
        // 按本次请求直接使用 Provider，不能改 LunarHour 的全局 provider 串扰其他请求。
        val provider = when (ziHourRule) {
            ZiHourRule.NEXT_DAY_AT_23 -> DefaultEightCharProvider()
            ZiHourRule.MIDNIGHT -> LunarSect2EightCharProvider()
        }
        val dayHour = provider.getEightChar(toSolarTime(dayHourTime).lunarHour)
        // 年月按节气比较时刻，日时按真太阳时；不能用任一路径的一键八字覆盖组合结果。
        val combined = EightChar(termCycles.year, termCycles.month, dayHour.day, dayHour.hour)
        val currentTerm = termSolar.term
        // 只选十二「节」，跳过中气；库在交节当刻返回新节，因此当前节归前侧且距离为零。
        val previousJie = if (currentTerm.isJie) currentTerm else currentTerm.next(-1)
        FourPillarsCalculation(
            FourPillars(combined.year.name, combined.month.name, combined.day.name, combined.hour.name),
            SolarTermPosition(jieSide(previousJie, termTime, true), jieSide(previousJie.next(2), termTime, false)),
            termTime, dayHourTime, ziHourRule,
        )
    }

    fun fortuneStart(
        time: TimeContext,
        gender: Gender,
        ziHourRule: ZiHourRule,
        method: FortuneStartMethod,
    ): Pair<FourPillarsCalculation, FortuneStartCalculation> =
        fortune(time, gender, ziHourRule, method, null).let { it.pillars to it.start }

    fun fortune(
        time: TimeContext,
        gender: Gender,
        ziHourRule: ZiHourRule,
        method: FortuneStartMethod,
        throughIndex: Int?,
    ): FortuneCalculation = synchronized(calendarLock) {
        val pillars = fourPillars(time, ziHourRule)
        val birth = toSolarTime(pillars.termComparisonTime)
        val yangYear = birth.sixtyCycleHour.year.heavenStem.yinYang == YinYang.YANG
        val forward = yangYear == (gender == Gender.MALE)
        val direction = if (forward) FortuneDirection.FORWARD else FortuneDirection.BACKWARD
        val target = if (forward) pillars.solarTerms.next else pillars.solarTerms.previous
        if (target !is JieSide.Available) {
            return@synchronized FortuneCalculation(pillars, FortuneStartCalculation(direction, method, FortuneStartValue.MissingTargetJie), null)
        }
        // 起运算法是库的全局设置。持锁保存原值，计算或校验中途抛错也会在 finally 中恢复，避免影响下一张盘。
        val originalProvider = ChildLimit.provider
        try {
            val realProvider = when (method) {
                FortuneStartMethod.TRADITIONAL_SECONDS -> DefaultChildLimitProvider()
                FortuneStartMethod.WHOLE_DAY_HOUR -> LunarSect1ChildLimitProvider()
                FortuneStartMethod.MINUTE -> LunarSect2ChildLimitProvider()
                FortuneStartMethod.CHINA95 -> China95ChildLimitProvider()
            }
            // 东八区问真兼容模式下沿用 dayHourTime；海外非东八区（UTC8_ASTRONOMICAL_TERM）使用
            // termComparisonTime（同一绝对时刻的东八区天文时间）与 tyme4j 节气同基准计算起运间隔。
            val birthForChildLimit = when (time.termBasis) {
                io.github.etherealvoyage.bazi.core.model.TermBasis.UTC8_ASTRONOMICAL_TERM ->
                    toSolarTime(pillars.termComparisonTime)
                io.github.etherealvoyage.bazi.core.model.TermBasis.LOCAL_TRUE_SOLAR,
                io.github.etherealvoyage.bazi.core.model.TermBasis.DIRECT_INPUT,
                -> toSolarTime(pillars.dayHourTime)
            }
            ChildLimit.provider = object : ChildLimitProvider {
                override fun getInfo(birthTime: SolarTime, term: SolarTerm): ChildLimitInfo = realProvider.getInfo(birthForChildLimit, term)
            }
            val libraryGender = if (gender == Gender.MALE) com.tyme.enums.Gender.MAN else com.tyme.enums.Gender.WOMAN
            val childLimit = ChildLimit.fromSolarTime(birth, libraryGender)
            check(childLimit.isForward == forward)
            check(childLimit.eightChar.year.name == pillars.pillars.year)
            check(childLimit.eightChar.month.name == pillars.pillars.month)
            val interval = FortuneStartInterval(
                childLimit.yearCount, childLimit.monthCount, childLimit.dayCount,
                childLimit.hourCount, childLimit.minuteCount,
            )
            val end = childLimit.endTime
            val startTime = LocalDateTime.of(end.year, end.month, end.day, end.hour, end.minute, end.second)
            val value = if (startTime.toLocalDate() in BirthDateRange) {
                FortuneStartValue.Available(target, interval, startTime, buildTransitionRule(startTime))
            } else {
                FortuneStartValue.StartOutsideSupportedRange(target, interval, startTime)
            }
            val birthTime = (time.standardTime ?: time.civilSolarTime).withNano(0)
            val luck = throughIndex?.let { luckCycles(childLimit, pillars, birthTime, startTime, it) }
            FortuneCalculation(pillars, FortuneStartCalculation(direction, method, value), luck)
        } finally {
            ChildLimit.provider = originalProvider
        }
    }

    // 只在持锁内调用：交运年份天干对取立春年干及其五合干；节气基准严格取起运时刻前最近十二「节」。
    private fun buildTransitionRule(startTime: LocalDateTime): FortuneTransitionRule {
        val startSolar = toSolarTime(startTime)
        val stemIndex = startSolar.sixtyCycleHour.year.heavenStem.index
        val stemPair = STEM_COMBINE_PAIRS[stemIndex % 5]
        val currentTerm = startSolar.term
        val previousJie = if (currentTerm.isJie) currentTerm else currentTerm.next(-1)
        val jieSolar = previousJie.julianDay.solarTime
        val prevJieDate = LocalDate.of(jieSolar.year, jieSolar.month, jieSolar.day)
        val daysAfterJie = ChronoUnit.DAYS.between(prevJieDate, startTime.toLocalDate()).toInt().coerceAtLeast(0)
        return FortuneTransitionRule(
            stemPair = stemPair,
            previousJie = JieTerm.entries[(previousJie.index - 1) / 2],
            daysAfterJie = daysAfterJie,
        )
    }

    // 只在持锁且 provider 已设置时调用；库内部盘仅提供起运和大运干支，十神一律对组合盘的最终日主。
    private fun luckCycles(childLimit: ChildLimit, pillars: FourPillarsCalculation, birthTime: LocalDateTime, startTime: LocalDateTime, throughIndex: Int): LuckCycles {
        require(throughIndex >= 0)
        val dayMaster = SixtyCycle.fromName(pillars.pillars.day).heavenStem
        // 按Warren确认的组合：出生农历年取标准时日期，直接模式取输入日期；起运日期仍保留库原值。
        val birthYear = toLunarDate(birthTime.toLocalDate()).year
        val startAge = toLunarDate(startTime.toLocalDate()).year - birthYear + 1
        val firstDecadeYear = toSolarTime(startTime).sixtyCycleHour.sixtyCycleDay.sixtyCycleMonth.sixtyCycleYear.year
        val firstCalendarYear = startTime.year
        val libraryBirthYear = childLimit.startTime.year
        val lastYear = BirthDateRange.last.year
        fun flowYear(year: Int): FlowYear {
            val age = year - birthYear + 1
            if (year > lastYear) return FlowYear.OutsideSupportedRange(year, age)
            // 流年取该公历年的年干支；不能用 Fortune.getSixtyCycle，那是小运。
            val cycle = SixtyCycleYear.fromYear(year).sixtyCycle
            return FlowYear.Available(
                year = year,
                age = age,
                pillar = cycle.name,
                stemTenGod = TenGod.entries[dayMaster.getTenStar(cycle.heavenStem).index],
                branchTenGod = TenGod.entries[dayMaster.getTenStar(cycle.earthBranch.hideHeavenStemMain).index],
            )
        }
        // tyme4j 1.5.4 的 startSixtyCycleYear 来自 endTime.year，实际是公历起运年，不是上方的立春年标签。
        // 范围和流年用该公历年；2201 年 1 月即使标签为 2200，也必须停止列大运。
        val decades = (0..throughIndex).asSequence().map { it to DecadeFortune.fromChildLimit(childLimit, it) }
            .takeWhile { (_, decade) -> decade.startSixtyCycleYear.year <= lastYear }
            .map { (index, decade) ->
                val calendarYear = decade.startSixtyCycleYear.year
                val startYear = firstDecadeYear + index * 10
                val age = startAge + index * 10
                // 复核库的虚岁口径没变；库升级若改了算法，宁可报错也不给出口径不明的年龄。
                check(decade.startAge == calendarYear - libraryBirthYear + 1)
                val decadeCycle = SixtyCycle.fromName(decade.name)
                LuckDecade(
                    index = index,
                    pillar = decade.name,
                    startAge = age,
                    endAge = age + 9,
                    startYear = startYear,
                    endYear = startYear + 9,
                    years = (calendarYear..calendarYear + 9).map(::flowYear),
                    stemTenGod = TenGod.entries[dayMaster.getTenStar(decadeCycle.heavenStem).index],
                    branchTenGod = TenGod.entries[dayMaster.getTenStar(decadeCycle.earthBranch.hideHeavenStemMain).index],
                )
            }.toList()
        return LuckCycles(
            birthTime, startTime, (birthTime.year until firstCalendarYear).map(::flowYear), decades,
            // 用 Long 计算下一步起始年，序号极大时不会溢出成负数。
            throughIndex, decades.size - 1, firstCalendarYear + 10L * (throughIndex.toLong() + 1) <= lastYear,
        )
    }

    private fun buildPillarDetail(dayMaster: HeavenStem, pillar: SixtyCycle, isDayMaster: Boolean): PillarDetail {
        fun hidden(stem: HeavenStem?): HiddenStem? = stem?.let {
            HiddenStem(it.name, TenGod.entries[dayMaster.getTenStar(it).index])
        }
        val branch = pillar.earthBranch
        return PillarDetail(
            if (isDayMaster) null else TenGod.entries[dayMaster.getTenStar(pillar.heavenStem).index],
            HiddenStems(
                checkNotNull(hidden(branch.hideHeavenStemMain)),
                hidden(branch.hideHeavenStemMiddle),
                hidden(branch.hideHeavenStemResidual),
            ),
        )
    }

    private fun buildPillarAuxiliary(dayMaster: HeavenStem, pillar: SixtyCycle): PillarAuxiliary {
        val vb = pillar.extraEarthBranches
        return PillarAuxiliary(
            sound = pillar.sound.name,
            dayMasterStage = LifeStage.entries[dayMaster.getTerrain(pillar.earthBranch).index],
            selfStage = LifeStage.entries[pillar.heavenStem.getTerrain(pillar.earthBranch).index],
            voidBranches = VoidBranches(vb[0].name, vb[1].name),
        )
    }

    fun pillarAnalysis(pillars: FourPillars): PillarAnalysis = synchronized(calendarLock) {
        val combined = EightChar(pillars.year, pillars.month, pillars.day, pillars.hour)
        val dayMaster = combined.day.heavenStem
        PillarAnalysis(
            dayMaster.name,
            buildPillarDetail(dayMaster, combined.year, false),
            buildPillarDetail(dayMaster, combined.month, false),
            buildPillarDetail(dayMaster, combined.day, true),
            buildPillarDetail(dayMaster, combined.hour, false),
        )
    }

    fun auxiliary(pillars: FourPillars): AuxiliaryCalculation = synchronized(calendarLock) {
        val combined = EightChar(pillars.year, pillars.month, pillars.day, pillars.hour)
        val dayMaster = combined.day.heavenStem
        val dayAux = buildPillarAuxiliary(dayMaster, combined.day)
        val fetalOrigin = combined.fetalOrigin
        val fetalBreath = combined.fetalBreath
        val ownSign = combined.ownSign
        val bodySign = combined.bodySign
        AuxiliaryCalculation(
            year = buildPillarAuxiliary(dayMaster, combined.year),
            month = buildPillarAuxiliary(dayMaster, combined.month),
            day = dayAux,
            hour = buildPillarAuxiliary(dayMaster, combined.hour),
            dayVoidBranches = dayAux.voidBranches,
            fetalOrigin = fetalOrigin.name,
            ownSign = ownSign.name,
            bodySign = bodySign.name,
            fetalOriginSound = fetalOrigin.sound.name,
            fetalBreath = fetalBreath.name,
            fetalBreathSound = fetalBreath.sound.name,
            ownSignSound = ownSign.sound.name,
            bodySignSound = bodySign.sound.name,
            yearZodiac = combined.year.earthBranch.zodiac.name,
        )
    }

    fun pillarSnapshot(dayMasterStem: String, pillarName: String): PillarColumnSnapshot = synchronized(calendarLock) {
        val dayMaster = HeavenStem.fromName(dayMasterStem)
        val cycle = SixtyCycle.fromName(pillarName)
        PillarColumnSnapshot(
            pillar = cycle.name,
            detail = buildPillarDetail(dayMaster, cycle, isDayMaster = false),
            auxiliary = buildPillarAuxiliary(dayMaster, cycle),
        )
    }

    // 按流年立春起的 12 个节令月（寅月..丑月）；2200 年跨 2201 小寒做范围防御不抛异常。
    fun flowMonths(dayMasterStem: String, flowYear: Int): List<FlowMonth> = synchronized(calendarLock) {
        if (flowYear !in BirthDateRange.first.year..BirthDateRange.last.year) return@synchronized emptyList()
        val dayMaster = HeavenStem.fromName(dayMasterStem)
        val months = SixtyCycleYear.fromYear(flowYear).months
        buildList {
            for ((idx, month) in months.withIndex()) {
                val startMoment = runCatching {
                    val term = SolarTerm.fromIndex(flowYear, 3 + idx * 2)
                    val s = term.julianDay.solarTime
                    term to LocalDateTime.of(s.year, s.month, s.day, s.hour, s.minute, s.second)
                }.getOrNull() ?: continue
                val nextMoment = runCatching {
                    val nextTerm = SolarTerm.fromIndex(flowYear, 3 + (idx + 1) * 2)
                    val s = nextTerm.julianDay.solarTime
                    LocalDateTime.of(s.year, s.month, s.day, s.hour, s.minute, s.second)
                }.getOrElse { startMoment.second.plusDays(30) }
                val cycle = month.sixtyCycle
                add(
                    FlowMonth(
                        indexInYear = idx,
                        term = JieTerm.entries[(startMoment.first.index - 1) / 2],
                        termDate = startMoment.second.toLocalDate(),
                        termTime = startMoment.second,
                        nextTermTime = nextMoment,
                        pillar = cycle.name,
                        stemTenGod = TenGod.entries[dayMaster.getTenStar(cycle.heavenStem).index],
                        branchTenGod = TenGod.entries[dayMaster.getTenStar(cycle.earthBranch.hideHeavenStemMain).index],
                    ),
                )
            }
        }
    }

    // 只取库已有的成对关系：天干五合、地支六合、六冲、六害；其余关系见 PillarRelations 的小表。
    fun libraryPairRelations(pillars: FourPillars): List<PillarRelation> =
        libraryPairRelations(PillarRelations.natalEntries(pillars))

    fun libraryPairRelations(entries: List<Pair<PillarPosition, String>>): List<PillarRelation> = synchronized(calendarLock) {
        val stems = entries.map { (pos, p) -> pos to p[0] }
        val branches = entries.map { (pos, p) -> pos to p[1] }
        val stemPairs = PillarRelations.pairs(stems).filter { (a, b) ->
            HeavenStem.fromName(a.second.toString()).combine.name == b.second.toString()
        }.map { (a, b) -> PillarRelations.relation(RelationRule.STEM_FIVE_COMBINATION, a, b) }
        val branchPairs = PillarRelations.pairs(branches).flatMap { (a, b) ->
            val first = EarthBranch.fromName(a.second.toString())
            val second = b.second.toString()
            buildList {
                if (first.combine.name == second) add(PillarRelations.relation(RelationRule.BRANCH_SIX_COMBINATION, a, b))
                if (first.opposite.name == second) add(PillarRelations.relation(RelationRule.BRANCH_CLASH, a, b))
                if (first.harm.name == second) add(PillarRelations.relation(RelationRule.BRANCH_HARM, a, b))
            }
        }
        stemPairs + branchPairs
    }

    private fun jieSide(term: SolarTerm, comparison: LocalDateTime, previous: Boolean): JieSide {
        val solar = term.julianDay.solarTime
        val moment = LocalDateTime.of(solar.year, solar.month, solar.day, solar.hour, solar.minute, solar.second)
        // 出生时刻合法也可能缺少范围外的相邻节，必须单侧报缺段，不能伪造边界节气。
        if (moment.toLocalDate() !in BirthDateRange) return JieSide.OutsideSupportedRange
        val distance = if (previous) Duration.between(moment, comparison) else Duration.between(comparison, moment)
        // 库从冬至的索引 0 起排二十四节气；奇数索引依次对应自小寒开始的十二节。
        return JieSide.Available(JieTerm.entries[(term.index - 1) / 2], moment, distance, TermDistance.from(distance))
    }

    private fun toSolarTime(time: LocalDateTime): SolarTime =
        SolarTime.fromYmdHms(time.year, time.monthValue, time.dayOfMonth, time.hour, time.minute, time.second)

    companion object {
        // 库的静态状态在所有适配器实例间共用，后续历法入口也沿用此锁。
        private val calendarLock = Any()
        private val STEM_COMBINE_PAIRS = listOf(
            "甲" to "己",
            "乙" to "庚",
            "丙" to "辛",
            "丁" to "壬",
            "戊" to "癸",
        )
    }
}

internal sealed interface LunarDateConversion {
    data class Valid(val date: LocalDate) : LunarDateConversion
    data class Invalid(val issue: InputIssue) : LunarDateConversion
}

internal data class FortuneCalculation(
    val pillars: FourPillarsCalculation,
    val start: FortuneStartCalculation,
    // 未请求大运或缺少起运目标节时为空。
    val luck: LuckCycles?,
)
