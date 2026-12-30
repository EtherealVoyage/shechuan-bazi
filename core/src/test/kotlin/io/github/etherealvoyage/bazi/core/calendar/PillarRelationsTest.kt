package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.PillarPosition
import io.github.etherealvoyage.bazi.core.model.PillarPosition.DAY
import io.github.etherealvoyage.bazi.core.model.PillarPosition.DECADE
import io.github.etherealvoyage.bazi.core.model.PillarPosition.FLOW_YEAR
import io.github.etherealvoyage.bazi.core.model.PillarPosition.HOUR
import io.github.etherealvoyage.bazi.core.model.PillarPosition.MONTH
import io.github.etherealvoyage.bazi.core.model.PillarPosition.YEAR
import io.github.etherealvoyage.bazi.core.model.PillarRelation
import io.github.etherealvoyage.bazi.core.model.RelationRule
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_BREAK
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_CLASH
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_HALF_COMBINATION
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_HARM
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_PUNISHMENT
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_SELF_PUNISHMENT
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_SIX_COMBINATION
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_THREE_COMBINATION
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_THREE_DIRECTIONAL
import io.github.etherealvoyage.bazi.core.model.RelationRule.BRANCH_THREE_PUNISHMENT
import io.github.etherealvoyage.bazi.core.model.RelationRule.FU_YIN
import io.github.etherealvoyage.bazi.core.model.RelationRule.STEM_CLASH
import io.github.etherealvoyage.bazi.core.model.RelationRule.STEM_FIVE_COMBINATION
import io.github.etherealvoyage.bazi.core.model.RelationRule.SUI_YUN_BING_LIN
import io.github.etherealvoyage.bazi.core.model.RelationRule.TIAN_KE_DI_CHONG
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// 正反例：字组来自 decisions.md 已定清单（三命通会卷二；地支相破六组为二手资料），四柱是手工拼的字面组合，不要求真实存在。
class PillarRelationsTest {
    private val adapter = TymeCalendarAdapter()

    private fun relations(year: String, month: String, day: String, hour: String) =
        PillarRelations.find(FourPillars(year, month, day, hour), adapter)

    private fun List<PillarRelation>.of(rule: RelationRule) = filter { it.rule == rule }

    private fun assertOnly(list: List<PillarRelation>, rule: RelationRule, vararg positions: List<PillarPosition>) {
        assertEquals(positions.toList(), list.of(rule).map { it.positions }, rule.name)
    }

    @Test
    fun stemFiveCombination() {
        // 甲己合在年、日；乙庚合在月、时。
        val found = relations("甲子", "乙丑", "己卯", "庚辰")
        assertOnly(found, STEM_FIVE_COMBINATION, listOf(YEAR, DAY), listOf(MONTH, HOUR))
        assertEquals(listOf("甲", "己"), found.of(STEM_FIVE_COMBINATION)[0].characters)
    }

    @Test
    fun stemFiveCombinationNegative() {
        assertTrue(relations("甲子", "丙寅", "乙卯", "丁巳").of(STEM_FIVE_COMBINATION).isEmpty())
    }

    @Test
    fun branchSixCombinationAndNegative() {
        assertOnly(relations("甲子", "乙丑", "丙寅", "丁亥"), BRANCH_SIX_COMBINATION, listOf(YEAR, MONTH), listOf(DAY, HOUR))
        assertTrue(relations("甲子", "丙寅", "丁卯", "戊辰").of(BRANCH_SIX_COMBINATION).isEmpty())
    }

    @Test
    fun branchThreeCombinationNeedsAllThree() {
        assertOnly(relations("甲申", "丙子", "戊辰", "庚午"), BRANCH_THREE_COMBINATION, listOf(YEAR, MONTH, DAY))
        assertOnly(relations("乙亥", "丁卯", "己未", "庚申"), BRANCH_THREE_COMBINATION, listOf(YEAR, MONTH, DAY))
        assertOnly(relations("甲寅", "丙子", "戊午", "庚戌"), BRANCH_THREE_COMBINATION, listOf(YEAR, DAY, HOUR))
        assertOnly(relations("丁巳", "丙子", "辛酉", "癸丑"), BRANCH_THREE_COMBINATION, listOf(YEAR, DAY, HOUR))
        // 只有申子两字，不补第三字，不算三合。
        assertTrue(relations("甲申", "丙子", "戊寅", "庚午").of(BRANCH_THREE_COMBINATION).isEmpty())
    }

    @Test
    fun repeatedCharactersListEachPositionCombination() {
        // 重复字时，成对和三字关系按柱位组合逐条列出：子子午午有四条冲，申子子辰有两条三合。
        assertOnly(relations("甲子", "丙子", "戊午", "庚午"), BRANCH_CLASH,
            listOf(YEAR, DAY), listOf(YEAR, HOUR), listOf(MONTH, DAY), listOf(MONTH, HOUR))
        assertOnly(relations("甲申", "丙子", "戊子", "庚辰"), BRANCH_THREE_COMBINATION,
            listOf(YEAR, MONTH, HOUR), listOf(YEAR, DAY, HOUR))
    }

    @Test
    fun branchClashAndNegative() {
        assertOnly(relations("甲子", "乙卯", "丙午", "丁酉"), BRANCH_CLASH, listOf(YEAR, DAY), listOf(MONTH, HOUR))
        assertTrue(relations("甲子", "乙丑", "丙寅", "丁卯").of(BRANCH_CLASH).isEmpty())
    }

    @Test
    fun branchHarmAndNegative() {
        assertOnly(relations("甲子", "乙未", "丙寅", "丁巳"), BRANCH_HARM, listOf(YEAR, MONTH), listOf(DAY, HOUR))
        assertTrue(relations("甲子", "乙丑", "丙寅", "丁卯").of(BRANCH_HARM).isEmpty())
    }

    @Test
    fun ziMaoPunishmentAndNegative() {
        assertOnly(relations("甲子", "乙卯", "丙辰", "戊午"), BRANCH_PUNISHMENT, listOf(YEAR, MONTH))
        assertTrue(relations("甲子", "乙丑", "丙辰", "丁酉").of(BRANCH_PUNISHMENT).isEmpty())
    }

    @Test
    fun twoCharactersArePunishmentButNotThreePunishment() {
        val found = relations("甲寅", "己巳", "丙子", "丁丑")
        assertOnly(found, BRANCH_PUNISHMENT, listOf(YEAR, MONTH))
        assertTrue(found.of(BRANCH_THREE_PUNISHMENT).isEmpty())
    }

    @Test
    fun threePunishmentWhenAllPresent() {
        val found = relations("乙丑", "丙戌", "丁未", "戊子")
        assertOnly(found, BRANCH_THREE_PUNISHMENT, listOf(YEAR, MONTH, DAY))
        // 三刑齐全时，两两之间的相刑也照列。
        assertOnly(found, BRANCH_PUNISHMENT, listOf(YEAR, MONTH), listOf(YEAR, DAY), listOf(MONTH, DAY))
    }

    @Test
    fun selfPunishmentNeedsTwoPositions() {
        // 同字多于两柱时合成一条，含全部柱位。
        assertOnly(relations("甲午", "丙寅", "庚午", "壬午"), BRANCH_SELF_PUNISHMENT, listOf(YEAR, DAY, HOUR))
        assertOnly(relations("甲辰", "丙辰", "庚寅", "壬申"), BRANCH_SELF_PUNISHMENT, listOf(YEAR, MONTH))
        assertOnly(relations("乙酉", "丁亥", "辛酉", "癸亥"), BRANCH_SELF_PUNISHMENT, listOf(YEAR, DAY), listOf(MONTH, HOUR))
        assertTrue(relations("甲午", "丙寅", "庚子", "壬申").of(BRANCH_SELF_PUNISHMENT).isEmpty())
        // 子子同字不在自刑四字内。
        assertTrue(relations("甲子", "丙子", "庚寅", "壬申").of(BRANCH_SELF_PUNISHMENT).isEmpty())
    }

    @Test
    fun branchBreakListsOnlySixPairs() {
        assertOnly(relations("甲子", "乙酉", "丙卯", "庚午"), BRANCH_BREAK, listOf(YEAR, MONTH), listOf(DAY, HOUR))
        // 子午是冲，不是破。
        assertTrue(relations("甲子", "丙午", "戊寅", "庚辰").of(BRANCH_BREAK).isEmpty())
    }

    @Test
    fun overlappingRelationsAreAllListed() {
        // 巳申：六合、相刑、相破同时成立，各列一条，不互相抵消。
        val found = relations("丁巳", "丙申", "戊子", "庚辰")
        for (rule in listOf(BRANCH_SIX_COMBINATION, BRANCH_PUNISHMENT, BRANCH_BREAK)) {
            assertOnly(found, rule, listOf(YEAR, MONTH))
        }
    }

    @Test
    fun outputIsOrderedByRuleThenPosition() {
        // 甲子 己丑 丙午 辛未：手工列出全部关系，按规则顺序、再按柱位排。
        val expected = listOf(
            STEM_FIVE_COMBINATION to listOf(YEAR, MONTH),
            STEM_FIVE_COMBINATION to listOf(DAY, HOUR),
            BRANCH_SIX_COMBINATION to listOf(YEAR, MONTH),
            BRANCH_SIX_COMBINATION to listOf(DAY, HOUR),
            BRANCH_CLASH to listOf(YEAR, DAY),
            BRANCH_CLASH to listOf(MONTH, HOUR),
            BRANCH_HARM to listOf(YEAR, HOUR),
            BRANCH_HARM to listOf(MONTH, DAY),
            // 丑未既冲，又属丑戌未一组的相刑。
            BRANCH_PUNISHMENT to listOf(MONTH, HOUR),
        )
        assertEquals(expected, relations("甲子", "己丑", "丙午", "辛未").map { it.rule to it.positions })
    }

    @Test
    fun stemClashCoversAllFourPairsAndNegative() {
        val found = relations("甲子", "庚午", "乙丑", "辛未")
        assertOnly(found, STEM_CLASH, listOf(YEAR, MONTH), listOf(DAY, HOUR))
        val found2 = relations("丙寅", "壬申", "丁卯", "癸酉")
        assertOnly(found2, STEM_CLASH, listOf(YEAR, MONTH), listOf(DAY, HOUR))
        assertTrue(relations("甲子", "戊辰", "乙丑", "己巳").of(STEM_CLASH).isEmpty())
    }

    @Test
    fun branchThreeDirectionalNeedsAllThree() {
        assertOnly(relations("甲寅", "丙卯", "戊辰", "庚午"), BRANCH_THREE_DIRECTIONAL, listOf(YEAR, MONTH, DAY))
        assertOnly(relations("乙巳", "丁午", "己未", "庚子"), BRANCH_THREE_DIRECTIONAL, listOf(YEAR, MONTH, DAY))
        assertOnly(relations("甲申", "丙子", "戊酉", "庚戌"), BRANCH_THREE_DIRECTIONAL, listOf(YEAR, DAY, HOUR))
        assertOnly(relations("丁亥", "丙寅", "辛子", "癸丑"), BRANCH_THREE_DIRECTIONAL, listOf(YEAR, DAY, HOUR))
        assertTrue(relations("甲寅", "丙卯", "戊午", "庚申").of(BRANCH_THREE_DIRECTIONAL).isEmpty())
    }

    @Test
    fun halfCombinationsMatchBirthAndGravePairsAndExcludeArching() {
        // 生地半合申子、墓地半合午戌
        val found = relations("甲申", "丙子", "戊午", "庚戌")
        assertOnly(found, BRANCH_HALF_COMBINATION, listOf(YEAR, MONTH), listOf(DAY, HOUR))
        // 拱合（无中神）：申辰、亥未、寅戌、巳丑均不应命中半合
        assertTrue(relations("甲申", "丙辰", "戊亥", "庚未").of(BRANCH_HALF_COMBINATION).isEmpty())
        assertTrue(relations("甲寅", "丙戌", "戊巳", "庚丑").of(BRANCH_HALF_COMBINATION).isEmpty())
    }

    @Test
    fun fullThreeCombinationDeduplicatesSubsetHalfCombinations() {
        // 完整申子辰三合存在时，不再重复列出申子、子辰半合
        val found = relations("甲申", "丙子", "戊辰", "庚午")
        assertOnly(found, BRANCH_THREE_COMBINATION, listOf(YEAR, MONTH, DAY))
        assertTrue(found.of(BRANCH_HALF_COMBINATION).isEmpty())
    }

    @Test
    fun dynamicRelationsCoverBingLinFuYinTianKeDiChongAndExcludePureNatal() {
        val natal = FourPillars("甲子", "乙丑", "丙午", "丁卯")
        // 大运与流年皆为丙午：岁运并临（运岁）+ 伏吟日柱（日运、日岁）
        val same = PillarRelations.findDynamic(natal, decadePillar = "丙午", flowYearPillar = "丙午", calendar = adapter)
        assertOnly(same, SUI_YUN_BING_LIN, listOf(DECADE, FLOW_YEAR))
        assertOnly(same, FU_YIN, listOf(DAY, DECADE), listOf(DAY, FLOW_YEAR))
        // 纯原局关系（如年日冲、年月合）绝不应重复出现在岁运组
        assertTrue(same.none { rel -> rel.positions.none { it == DECADE || it == FLOW_YEAR } })

        // 流年庚午与原局甲子构成天克地冲；大运壬子与原局丙午构成天克地冲；运岁之间庚生壬不是相克
        val clash = PillarRelations.findDynamic(natal, decadePillar = "壬子", flowYearPillar = "庚午", calendar = adapter)
        assertOnly(
            clash,
            TIAN_KE_DI_CHONG,
            listOf(YEAR, FLOW_YEAR),
            listOf(DAY, DECADE),
        )
        // 若大运为丙子、流年为庚午，则丙克庚且子午冲，运岁间亦天克地冲
        val clashDecadeYear = PillarRelations.findDynamic(natal, decadePillar = "丙子", flowYearPillar = "庚午", calendar = adapter)
        assertOnly(
            clashDecadeYear,
            TIAN_KE_DI_CHONG,
            listOf(YEAR, FLOW_YEAR),
            listOf(DECADE, FLOW_YEAR),
        )

        // 起运前无大运（decadePillar = null）时，仍正常计算流年与原局关系
        val beforeStart = PillarRelations.findDynamic(natal, decadePillar = null, flowYearPillar = "甲子", calendar = adapter)
        assertOnly(beforeStart, FU_YIN, listOf(YEAR, FLOW_YEAR))
        assertTrue(beforeStart.of(SUI_YUN_BING_LIN).isEmpty())
    }

    @Test
    fun dynamicRelationsFormThreeCombinationWithNatalAndDeduplicateHalf() {
        // 原局已有申、子，流年入局辰 -> 凑齐申子辰三合（且去重申子、子辰半合）
        val natal = FourPillars("甲申", "丙子", "戊寅", "庚午")
        val found = PillarRelations.findDynamic(natal, decadePillar = null, flowYearPillar = "壬辰", calendar = adapter)
        assertOnly(found, BRANCH_THREE_COMBINATION, listOf(YEAR, MONTH, FLOW_YEAR))
        assertTrue(found.of(BRANCH_HALF_COMBINATION).isEmpty())
    }
}
