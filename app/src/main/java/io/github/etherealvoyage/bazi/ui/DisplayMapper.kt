package io.github.etherealvoyage.bazi.ui

import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.FortuneDirection
import io.github.etherealvoyage.bazi.core.model.FortuneStartInterval
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.FortuneTransitionRule
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.InputWarning
import io.github.etherealvoyage.bazi.core.model.JieTerm
import io.github.etherealvoyage.bazi.core.model.LifeStage
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PillarPosition
import io.github.etherealvoyage.bazi.core.model.PillarRelation
import io.github.etherealvoyage.bazi.core.model.RelationRule
import io.github.etherealvoyage.bazi.core.model.TenGod
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.TermDistance
import io.github.etherealvoyage.bazi.core.model.TermDistanceUnit
import io.github.etherealvoyage.bazi.core.model.TimeContext
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

// 核心只输出稳定枚举与数值；所有中文展示文案集中在这里映射，避免显示层散落硬编码。
object DisplayMapper {
    private val minuteFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    private val secondFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    private val dateOnlyFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
    private val monthDayMinuteFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.ROOT)
    private val hourMinuteFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    private val STEMS = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val BRANCHES = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val LUNAR_MONTHS = arrayOf("正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊")
    private val LUNAR_DAY_DIGITS = arrayOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

    fun issueMessage(code: InputIssueCode): String = when (code) {
        InputIssueCode.DATE_OUT_OF_RANGE -> "出生日期超出支持范围（公历 1600-01-01 至 2200-12-31）"
        InputIssueCode.STANDARD_TIME_OUT_OF_RANGE -> "扣减夏令时后的标准时间超出支持范围（公历 1600-01-01 至 2200-12-31）"
        InputIssueCode.SOLAR_TIME_OUT_OF_RANGE -> "换算后的真太阳时超出支持范围（公历 1600-01-01 至 2200-12-31）"
        InputIssueCode.INVALID_MONTH -> "月份无效，请输入 1 至 12"
        InputIssueCode.INVALID_DAY -> "日期无效，当前月份不存在这一天"
        InputIssueCode.LEAP_MONTH_DOES_NOT_EXIST -> "所选农历年份不存在该闰月"
        InputIssueCode.INVALID_HOUR -> "小时无效，请输入 0 至 23"
        InputIssueCode.INVALID_MINUTE -> "分钟无效，请输入 0 至 59"
        InputIssueCode.PLACE_FIELDS_MISSING -> "地点信息不完整，请重新选择地点"
        InputIssueCode.PLACE_NOT_RESOLVED -> "无法解析所选地点，请重新选择或改用手输经度"
        InputIssueCode.LONGITUDE_OUT_OF_RANGE -> "经度超出合法范围（-180 至 180，东正西负）"
        InputIssueCode.DIRECT_SOLAR_WITH_DST -> "直接输入真太阳时模式下不能开启夏令时扣减"
        InputIssueCode.INVALID_TIME_ZONE -> "时区设置无效，请重新选择时区"
        InputIssueCode.DST_SKIPPED_TIME_NONEXISTENT -> "该时刻因当地夏令时拨快跳时不存在，请核对时间或手动指定夏令时"
    }

    fun issueMessage(issue: InputIssue): String = issueMessage(issue.code)

    fun fieldLabel(field: InputField): String = when (field) {
        InputField.DATE -> "日期"
        InputField.MONTH -> "月份"
        InputField.DAY -> "日"
        InputField.HOUR -> "时"
        InputField.MINUTE -> "分"
        InputField.PLACE -> "地点"
        InputField.LONGITUDE -> "经度"
        InputField.DAYLIGHT_SAVING -> "夏令时"
    }

    fun genderLabel(gender: Gender): String = when (gender) {
        Gender.MALE -> "男"
        Gender.FEMALE -> "女"
    }

    fun genderTitleLabel(gender: Gender): String = when (gender) {
        Gender.MALE -> "乾造（男）"
        Gender.FEMALE -> "坤造（女）"
    }

    fun ziHourRuleLabel(rule: ZiHourRule): String = when (rule) {
        ZiHourRule.NEXT_DAY_AT_23 -> "子时换日（默认）"
        ZiHourRule.MIDNIGHT -> "区分早晚子时"
    }

    fun ziHourRuleSubtitle(rule: ZiHourRule): String = when (rule) {
        ZiHourRule.NEXT_DAY_AT_23 -> "23:00 后日柱算次日"
        ZiHourRule.MIDNIGHT -> "23:00–24:00 日柱算当天，时柱按次日子时"
    }

    fun fortuneStartMethodLabel(method: FortuneStartMethod): String = when (method) {
        FortuneStartMethod.TRADITIONAL_SECONDS -> "传统比例（按秒折算）"
        FortuneStartMethod.WHOLE_DAY_HOUR -> "整天/时辰法"
        FortuneStartMethod.MINUTE -> "分钟法"
        FortuneStartMethod.CHINA95 -> "元亨利贞"
    }

    fun fortuneDirectionLabel(direction: FortuneDirection): String = when (direction) {
        FortuneDirection.FORWARD -> "顺排"
        FortuneDirection.BACKWARD -> "逆排"
    }

    fun jieTermLabel(term: JieTerm): String = when (term) {
        JieTerm.MINOR_COLD -> "小寒"
        JieTerm.START_OF_SPRING -> "立春"
        JieTerm.AWAKENING_OF_INSECTS -> "惊蛰"
        JieTerm.PURE_BRIGHTNESS -> "清明"
        JieTerm.START_OF_SUMMER -> "立夏"
        JieTerm.GRAIN_IN_EAR -> "芒种"
        JieTerm.MINOR_HEAT -> "小暑"
        JieTerm.START_OF_AUTUMN -> "立秋"
        JieTerm.WHITE_DEW -> "白露"
        JieTerm.COLD_DEW -> "寒露"
        JieTerm.START_OF_WINTER -> "立冬"
        JieTerm.MAJOR_SNOW -> "大雪"
    }

    fun termDistanceUnitLabel(unit: TermDistanceUnit): String = when (unit) {
        TermDistanceUnit.DAYS -> "天"
        TermDistanceUnit.HOURS -> "小时"
        TermDistanceUnit.MINUTES -> "分钟"
    }

    fun formatTermDistance(distance: TermDistance): String =
        "${distance.value}${termDistanceUnitLabel(distance.unit)}"

    fun tenGodLabel(tenGod: TenGod): String = when (tenGod) {
        TenGod.PEER -> "比肩"
        TenGod.ROB_WEALTH -> "劫财"
        TenGod.EATING_GOD -> "食神"
        TenGod.HURTING_OFFICER -> "伤官"
        TenGod.INDIRECT_WEALTH -> "偏财"
        TenGod.DIRECT_WEALTH -> "正财"
        TenGod.SEVEN_KILLINGS -> "七杀"
        TenGod.DIRECT_OFFICER -> "正官"
        TenGod.INDIRECT_RESOURCE -> "偏印"
        TenGod.DIRECT_RESOURCE -> "正印"
    }

    fun tenGodShortLabel(tenGod: TenGod): String = when (tenGod) {
        TenGod.PEER -> "比"
        TenGod.ROB_WEALTH -> "劫"
        TenGod.EATING_GOD -> "食"
        TenGod.HURTING_OFFICER -> "伤"
        TenGod.INDIRECT_WEALTH -> "才"
        TenGod.DIRECT_WEALTH -> "财"
        TenGod.SEVEN_KILLINGS -> "杀"
        TenGod.DIRECT_OFFICER -> "官"
        TenGod.INDIRECT_RESOURCE -> "枭"
        TenGod.DIRECT_RESOURCE -> "印"
    }

    fun lifeStageLabel(stage: LifeStage): String = when (stage) {
        LifeStage.BIRTH -> "长生"
        LifeStage.BATH -> "沐浴"
        LifeStage.CROWN -> "冠带"
        LifeStage.OFFICE -> "临官"
        LifeStage.PEAK -> "帝旺"
        LifeStage.DECLINE -> "衰"
        LifeStage.SICKNESS -> "病"
        LifeStage.DEATH -> "死"
        LifeStage.TOMB -> "墓"
        LifeStage.EXTINCTION -> "绝"
        LifeStage.FETUS -> "胎"
        LifeStage.NURTURE -> "养"
    }

    fun pillarPositionLabel(position: PillarPosition): String = when (position) {
        PillarPosition.YEAR -> "年"
        PillarPosition.MONTH -> "月"
        PillarPosition.DAY -> "日"
        PillarPosition.HOUR -> "时"
        PillarPosition.DECADE -> "运"
        PillarPosition.FLOW_YEAR -> "岁"
    }

    fun relationRuleLabel(rule: RelationRule): String = when (rule) {
        RelationRule.SUI_YUN_BING_LIN -> "岁运并临"
        RelationRule.FU_YIN -> "伏吟"
        RelationRule.TIAN_KE_DI_CHONG -> "天克地冲"
        RelationRule.STEM_FIVE_COMBINATION -> "天干五合"
        RelationRule.STEM_CLASH -> "天干相冲"
        RelationRule.BRANCH_SIX_COMBINATION -> "地支六合"
        RelationRule.BRANCH_THREE_DIRECTIONAL -> "三会"
        RelationRule.BRANCH_THREE_COMBINATION -> "三合"
        RelationRule.BRANCH_HALF_COMBINATION -> "半三合"
        RelationRule.BRANCH_CLASH -> "六冲"
        RelationRule.BRANCH_HARM -> "六害"
        RelationRule.BRANCH_PUNISHMENT -> "相刑"
        RelationRule.BRANCH_THREE_PUNISHMENT -> "三刑"
        RelationRule.BRANCH_SELF_PUNISHMENT -> "自刑"
        RelationRule.BRANCH_BREAK -> "地支相破"
    }

    // 只标字面关系，绝不写“已合化”；子卯两字单独给出更具体的名称。
    fun relationLabel(relation: PillarRelation): String {
        if (relation.rule == RelationRule.BRANCH_PUNISHMENT && relation.characters.toSet() == setOf("子", "卯")) {
            return "子卯相刑"
        }
        return relationRuleLabel(relation.rule)
    }

    // 格式化关系短标签：整柱关系避免将相同两柱拼成四字重复文本。
    fun formatRelationChip(relation: PillarRelation): String {
        val pos = relation.positions.joinToString("") { pillarPositionLabel(it) }
        val charsText = when (relation.rule) {
            RelationRule.SUI_YUN_BING_LIN, RelationRule.FU_YIN -> relation.characters.firstOrNull().orEmpty()
            RelationRule.TIAN_KE_DI_CHONG -> relation.characters.joinToString("·")
            else -> relation.characters.joinToString("")
        }
        return "$charsText${relationLabel(relation)}（$pos）"
    }

    fun formatFortuneTransition(rule: FortuneTransitionRule): String {
        val jieName = jieTermLabel(rule.previousJie)
        val timing = if (rule.daysAfterJie == 0) "${jieName}当天交大运" else "${jieName}后${rule.daysAfterJie}天 交大运"
        return "交运：逢${rule.stemPair.first}、${rule.stemPair.second}年 $timing"
    }

    fun formatFortuneStartInterval(interval: FortuneStartInterval): String =
        "出生后${interval.years}年${interval.months}月${interval.days}天${interval.hours}小时${interval.minutes}分"

    fun formatOffsetDuration(duration: Duration): String {
        val abs = duration.abs()
        val totalSeconds = abs.seconds + if (abs.nano >= 500_000_000) 1L else 0L
        if (totalSeconds == 0L) return "0秒"
        val sign = if (duration.isNegative) "-" else "+"
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (minutes > 0L) "${sign}${minutes}分${seconds}秒" else "${sign}${seconds}秒"
    }

    fun formatUtcOffset(offsetSeconds: Int): String {
        if (offsetSeconds == 0) return "UTC+0"
        val sign = if (offsetSeconds > 0) "+" else "-"
        val total = abs(offsetSeconds)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        return if (minutes == 0) "UTC$sign$hours" else String.format(Locale.ROOT, "UTC%s%d:%02d", sign, hours, minutes)
    }

    fun formatOriginalInputTime(time: TimeContext): String {
        val hourMinute = String.format(Locale.ROOT, "%02d:%02d", time.civilSolarTime.hour, time.civilSolarTime.minute)
        return when (val original = time.originalCalendarInput) {
            is CalendarInput.Solar -> String.format(
                Locale.ROOT,
                "公历 %04d-%02d-%02d %s",
                original.year,
                original.month,
                original.day,
                hourMinute,
            )
            is CalendarInput.Lunar -> "${formatLunar(original.date)} $hourMinute"
        }
    }

    fun termBasisLabel(basis: TermBasis): String = when (basis) {
        TermBasis.LOCAL_TRUE_SOLAR -> "按出生真太阳时比较（UTC+8 基准）"
        TermBasis.DIRECT_INPUT -> "节气按所输时间判断"
        TermBasis.UTC8_ASTRONOMICAL_TERM -> "节气按绝对时刻东八区天文交节比较，日时按当地真太阳时"
    }

    fun warningMessage(warning: InputWarning): String = when (warning) {
        InputWarning.HISTORICAL_TIME_BASIS_UNVERIFIED -> "不还原历史时区和更早夏令时，请先核实出生记录的时间口径（常规模式按 UTC+8）"
        InputWarning.DAYLIGHT_SAVING_DATE_NOTICE -> "该日期位于 1986–1991 年大陆夏令时实施期间，请确认是否需要开启夏令时扣减"
        InputWarning.DAYLIGHT_SAVING_SOLAR_DATE_POSSIBLE -> "该日期临近夏令时起止日，请核实出生时刻是否处于夏令时"
        InputWarning.DAYLIGHT_SAVING_SKIPPED_TIME -> "该时刻位于夏令时拨快跳过的钟点范围内，请核实原始记录"
        InputWarning.DAYLIGHT_SAVING_REPEATED_TIME -> "该时刻位于夏令时拨慢后的重复钟点范围内，请核实原始记录"
    }

    fun formatMinute(dateTime: LocalDateTime): String = dateTime.format(minuteFormatter)

    fun formatSecond(dateTime: LocalDateTime): String = dateTime.format(secondFormatter)

    fun formatDateOnly(dateTime: LocalDateTime): String = dateTime.format(dateOnlyFormatter)

    fun formatTimeCompact(target: LocalDateTime, reference: LocalDateTime): String =
        if (target.toLocalDate() == reference.toLocalDate()) target.format(hourMinuteFormatter)
        else target.format(monthDayMinuteFormatter)

    // 传统中文农历展示（干支年 + 正/二..冬/腊月 + 初一/廿九/三十），严禁阿拉伯数字月日。
    fun formatTraditionalLunar(date: LunarDate): String {
        val stemIndex = Math.floorMod(date.year - 4, 10)
        val branchIndex = Math.floorMod(date.year - 4, 12)
        val yearGanZhi = STEMS[stemIndex] + BRANCHES[branchIndex]
        val monthName = if (date.month in 1..12) LUNAR_MONTHS[date.month - 1] else "${date.month}"
        val leapPrefix = if (date.leapMonth) "闰" else ""
        val dayName = when (date.day) {
            in 1..10 -> "初${LUNAR_DAY_DIGITS[date.day - 1]}"
            in 11..19 -> "十${LUNAR_DAY_DIGITS[date.day - 11]}"
            20 -> "二十"
            in 21..29 -> "廿${LUNAR_DAY_DIGITS[date.day - 21]}"
            30 -> "三十"
            else -> "${date.day}"
        }
        return "${yearGanZhi}年${leapPrefix}${monthName}月${dayName}"
    }

    fun formatLunar(date: LunarDate): String = "农历 ${formatTraditionalLunar(date)}"
}
