package io.github.etherealvoyage.bazi.core.calendar

import io.github.etherealvoyage.bazi.core.model.FourPillars
import io.github.etherealvoyage.bazi.core.model.PillarPosition
import io.github.etherealvoyage.bazi.core.model.PillarRelation
import io.github.etherealvoyage.bazi.core.model.RelationRule

// 四柱与岁运的客观字面干支关系。天干五合、地支六合/六冲/六害取 tyme4j；其余关系用下列固定小表。
// 同一组字可同时成立多种关系（如巳申既六合、又相刑、又相破），各自列出；完整三合凑齐时去重其子集半合。
internal object PillarRelations {
    private val stemClashPairs = setOf("甲庚", "乙辛", "丙壬", "丁癸")
    private val stemIndex = "甲乙丙丁戊己庚辛壬癸"
    private val branchClashPairs = setOf("子午", "丑未", "寅申", "卯酉", "辰戌", "巳亥")
    private val threeDirectionals = listOf("寅卯辰", "巳午未", "申酉戌", "亥子丑")
    private val threeCombinations = listOf("申子辰", "亥卯未", "寅午戌", "巳酉丑")
    // 生地半合与墓地半合（不含无中神的拱合、暗合）。
    private val halfCombinationPairs = setOf("申子", "子辰", "亥卯", "卯未", "寅午", "午戌", "巳酉", "酉丑")
    private val punishmentPairs = setOf("子卯", "寅巳", "巳申", "申寅", "丑戌", "戌未", "未丑")
    private val threePunishments = listOf("寅巳申", "丑戌未")
    private val selfPunishments = "辰午酉亥"
    private val breakPairs = setOf("子酉", "卯午", "辰丑", "未戌", "寅亥", "巳申")

    fun find(pillars: FourPillars, calendar: TymeCalendarAdapter): List<PillarRelation> =
        findForPillars(natalEntries(pillars), calendar, includeWholePillarRules = false)

    // 计算岁运（大运/流年）与原局四柱及岁运相互间的关系；过滤掉纯原局四柱内部关系，避免与原局重复。
    fun findDynamic(
        natal: FourPillars,
        decadePillar: String?,
        flowYearPillar: String?,
        calendar: TymeCalendarAdapter,
    ): List<PillarRelation> {
        if (decadePillar == null && flowYearPillar == null) return emptyList()
        val entries = buildList {
            addAll(natalEntries(natal))
            if (decadePillar != null) add(PillarPosition.DECADE to decadePillar)
            if (flowYearPillar != null) add(PillarPosition.FLOW_YEAR to flowYearPillar)
        }
        return findForPillars(entries, calendar, includeWholePillarRules = true)
            .filter { rel -> rel.positions.any { it == PillarPosition.DECADE || it == PillarPosition.FLOW_YEAR } }
    }

    private fun findForPillars(
        entries: List<Pair<PillarPosition, String>>,
        calendar: TymeCalendarAdapter,
        includeWholePillarRules: Boolean,
    ): List<PillarRelation> {
        val stems = entries.map { (pos, p) -> pos to p[0] }
        val branches = entries.map { (pos, p) -> pos to p[1] }
        val library = calendar.libraryPairRelations(entries)

        val stemClashes = pairs(stems).filter { (a, b) ->
            isPairIn(stemClashPairs, a.second, b.second)
        }.map { (a, b) -> relation(RelationRule.STEM_CLASH, a, b) }

        val triplesList = triples(branches)
        val matchedThreeComboGroups = mutableSetOf<String>()
        val tripleRelations = triplesList.flatMap { group ->
            val sortedChars = group.map { it.second }.sorted()
            buildList {
                threeCombinations.firstOrNull { it.toList().sorted() == sortedChars }?.let { groupKey ->
                    matchedThreeComboGroups += groupKey
                    add(relation(RelationRule.BRANCH_THREE_COMBINATION, *group.toTypedArray()))
                }
                if (threeDirectionals.any { it.toList().sorted() == sortedChars }) {
                    add(relation(RelationRule.BRANCH_THREE_DIRECTIONAL, *group.toTypedArray()))
                }
                if (threePunishments.any { it.toList().sorted() == sortedChars }) {
                    add(relation(RelationRule.BRANCH_THREE_PUNISHMENT, *group.toTypedArray()))
                }
            }
        }

        val branchPairs = pairs(branches).flatMap { (a, b) ->
            val key = "${a.second}${b.second}"
            val reversed = "${b.second}${a.second}"
            buildList {
                if (isPairIn(halfCombinationPairs, a.second, b.second)) {
                    val coveredByFullThree = matchedThreeComboGroups.any { combo ->
                        a.second != b.second && a.second in combo && b.second in combo
                    }
                    if (!coveredByFullThree) {
                        add(relation(RelationRule.BRANCH_HALF_COMBINATION, a, b))
                    }
                }
                if (key in punishmentPairs || reversed in punishmentPairs) {
                    add(relation(RelationRule.BRANCH_PUNISHMENT, a, b))
                }
                if (key in breakPairs || reversed in breakPairs) {
                    add(relation(RelationRule.BRANCH_BREAK, a, b))
                }
            }
        }

        // 自刑要求同一字落在至少两个不同柱位；多于两柱同字时合成一条，含全部柱位。
        val self = branches.groupBy { it.second }
            .filter { (char, cells) -> char in selfPunishments && cells.size >= 2 }
            .map { (_, cells) -> relation(RelationRule.BRANCH_SELF_PUNISHMENT, *cells.toTypedArray()) }

        val wholePillar = if (includeWholePillarRules) {
            pairs(entries).flatMap { (a, b) ->
                val hasDynamic = a.first.isDynamic() || b.first.isDynamic()
                if (!hasDynamic) return@flatMap emptyList()
                buildList {
                    if (a.second == b.second) {
                        val rule = if (a.first.isDynamic() && b.first.isDynamic()) {
                            RelationRule.SUI_YUN_BING_LIN
                        } else {
                            RelationRule.FU_YIN
                        }
                        add(PillarRelation(rule, listOf(a.first, b.first), listOf(a.second, b.second)))
                    } else if (isPairIn(branchClashPairs, a.second[1], b.second[1]) &&
                        stemsControlEachOther(a.second[0], b.second[0])
                    ) {
                        add(PillarRelation(RelationRule.TIAN_KE_DI_CHONG, listOf(a.first, b.first), listOf(a.second, b.second)))
                    }
                }
            }
        } else {
            emptyList()
        }

        return (library + stemClashes + branchPairs + tripleRelations + self + wholePillar)
            .sortedWith(compareBy({ it.rule.ordinal }, { it.positions.joinToString { p -> p.ordinal.toString() } }))
    }

    internal fun natalEntries(pillars: FourPillars): List<Pair<PillarPosition, String>> = listOf(
        PillarPosition.YEAR to pillars.year,
        PillarPosition.MONTH to pillars.month,
        PillarPosition.DAY to pillars.day,
        PillarPosition.HOUR to pillars.hour,
    )

    internal fun <T> pairs(items: List<T>): List<Pair<T, T>> =
        items.indices.flatMap { i -> (i + 1 until items.size).map { j -> items[i] to items[j] } }

    private fun <T> triples(items: List<T>): List<List<T>> =
        items.indices.flatMap { i -> (i + 1 until items.size).flatMap { j -> (j + 1 until items.size).map { k -> listOf(items[i], items[j], items[k]) } } }

    private fun isPairIn(set: Set<String>, a: Char, b: Char): Boolean =
        "$a$b" in set || "$b$a" in set

    private fun stemsControlEachOther(a: Char, b: Char): Boolean {
        val ia = stemIndex.indexOf(a)
        val ib = stemIndex.indexOf(b)
        if (ia < 0 || ib < 0) return false
        val ea = ia / 2 // 0木 1火 2土 3金 4水
        val eb = ib / 2
        return (ea + 2) % 5 == eb || (eb + 2) % 5 == ea
    }

    private fun PillarPosition.isDynamic(): Boolean =
        this == PillarPosition.DECADE || this == PillarPosition.FLOW_YEAR

    internal fun relation(rule: RelationRule, vararg cells: Pair<PillarPosition, Char>): PillarRelation =
        PillarRelation(rule, cells.map { it.first }, cells.map { it.second.toString() })
}
