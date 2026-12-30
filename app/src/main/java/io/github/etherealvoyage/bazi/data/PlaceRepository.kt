package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.math.BigDecimal
import java.util.Locale
import java.util.zip.GZIPInputStream

// 离线地区库：首次打开地区面板或解析地区编码时才懒加载压缩 TSV，冷启动零开销。
class PlaceRepository(
    private val assetOpener: () -> InputStream,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onError: ((Throwable) -> Unit)? = null,
) {
    private val loadMutex = Mutex()

    @Volatile
    private var index: PlaceIndex? = null

    suspend fun ensureLoaded(): Boolean = loadIndex() != null

    suspend fun getById(placeId: String): PlaceRecord? {
        val idx = loadIndexOrThrow()
        return idx.byId[placeId]
    }

    suspend fun chinaProvinces(): List<PlaceRecord> {
        val idx = loadIndexOrThrow()
        return idx.chinaProvinces
    }

    suspend fun childrenOf(parentId: String): List<PlaceRecord> {
        val idx = loadIndexOrThrow()
        return idx.childrenByParent[parentId].orEmpty()
    }

    suspend fun overseasCountries(): List<CountryGroup> {
        val idx = loadIndexOrThrow()
        return idx.overseasCountries
    }

    suspend fun overseasCitiesOf(countryCode: String): List<PlaceRecord> {
        val idx = loadIndexOrThrow()
        return idx.overseasByCountry[countryCode].orEmpty()
    }

    suspend fun search(query: String, limit: Int = 60): List<PlaceSearchMatch> {
        val normalized = normalizeQuery(query)
        if (normalized.isEmpty()) return emptyList()
        val idx = loadIndexOrThrow()
        return withContext(ioDispatcher) {
            idx.search(normalized, limit)
        }
    }

    // 供外部手填 CSV 导入使用：仅在唯一命中时自动绑定，重名返回 Ambiguous 交由用户重选。
    suspend fun findUniqueByName(name: String, adminPathHint: String = ""): PlaceLookupResult {
        val target = name.trim()
        if (target.isEmpty()) return PlaceLookupResult.NotFound
        val idx = loadIndexOrThrow()
        val exact = idx.byExactName(target)
        val candidates = if (exact.isNotEmpty()) exact else idx.byStrippedName(stripAdminSuffix(target))
        if (candidates.isEmpty()) return PlaceLookupResult.NotFound
        if (candidates.size == 1) return PlaceLookupResult.Unique(candidates[0])
        val hint = adminPathHint.trim()
        if (hint.isNotEmpty()) {
            val narrowed = candidates.filter { it.adminPath == hint || it.adminPath.contains(hint) }
            if (narrowed.size == 1) return PlaceLookupResult.Unique(narrowed[0])
        }
        return PlaceLookupResult.Ambiguous(candidates)
    }

    private suspend fun loadIndex(): PlaceIndex? = try {
        loadIndexOrThrow()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError?.invoke(e)
        null
    }

    private suspend fun loadIndexOrThrow(): PlaceIndex {
        index?.let { return it }
        return loadMutex.withLock {
            index?.let { return it }
            val loaded = withContext(ioDispatcher) {
                assetOpener().use { raw ->
                    val buffered = BufferedInputStream(raw)
                    // AAPT 默认会把 APK 内的 .tsv.gz 透明解压并去后缀存成未压缩 entry；
                    // 打开时通过 gzip 魔数 (1F 8B) 兼容打包前单测与打包后 Android 运行时两种形态。
                    val input = if (isGzipStream(buffered)) GZIPInputStream(buffered) else buffered
                    input.use { stream ->
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                            parseTsv(reader)
                        }
                    }
                }
            }
            index = loaded
            loaded
        }
    }

    private fun parseTsv(reader: BufferedReader): PlaceIndex {
        val records = ArrayList<PlaceRecord>(25_000)
        // 跳过表头
        reader.readLine() ?: return PlaceIndex.empty()
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) continue
            val cols = line.split('\t')
            if (cols.size < 13) continue
            val level = PlaceLevel.entries.firstOrNull { it.name == cols[1] } ?: continue
            val lon = cols[10].toBigDecimalOrNull() ?: continue
            val tz = parseTimeZone(cols[11]) ?: continue
            val pop = cols[12].toIntOrNull() ?: 0
            val rawAliases = if (cols[9].isEmpty()) emptyList() else cols[9].split('|')
            val rawAliasPinyins = cols.getOrNull(13)?.takeIf { it.isNotEmpty() }?.split('|').orEmpty()
            val rawAliasInitials = cols.getOrNull(14)?.takeIf { it.isNotEmpty() }?.split('|').orEmpty()
            val aliases = ArrayList<String>(rawAliases.size)
            val aliasPinyins = ArrayList<String>(rawAliases.size)
            val aliasInitials = ArrayList<String>(rawAliases.size)
            rawAliases.forEachIndexed { idx, alias ->
                if (alias.isNotBlank()) {
                    aliases += alias
                    aliasPinyins += rawAliasPinyins.getOrNull(idx).orEmpty()
                    aliasInitials += rawAliasInitials.getOrNull(idx).orEmpty()
                }
            }
            records += PlaceRecord(
                id = cols[0],
                level = level,
                parentId = cols[2],
                countryCode = cols[3],
                name = cols[4],
                englishName = cols[5],
                adminPath = cols[6],
                pinyin = cols[7],
                initials = cols[8],
                aliases = aliases,
                longitude = lon,
                timeZone = tz,
                population = pop,
                aliasPinyins = aliasPinyins,
                aliasInitials = aliasInitials,
            )
        }
        return PlaceIndex.build(records)
    }

    companion object {
        private fun isGzipStream(input: BufferedInputStream): Boolean {
            input.mark(2)
            val b1 = input.read()
            val b2 = input.read()
            input.reset()
            return b1 == 0x1F && b2 == 0x8B
        }

        private fun parseTimeZone(raw: String): TimeZoneSpec? = when {
            raw == "CN_UTC8" -> TimeZoneSpec.ChinaMainlandUtc8
            raw.startsWith("OFFSET:") -> raw.removePrefix("OFFSET:").toIntOrNull()?.let(TimeZoneSpec::FixedOffset)
            raw.startsWith("IANA:") -> raw.removePrefix("IANA:").takeIf { it.isNotBlank() }?.let(TimeZoneSpec::Iana)
            else -> null
        }

        private fun normalizeQuery(raw: String): String =
            raw.trim().lowercase(Locale.ROOT).replace(" ", "")

        private fun stripAdminSuffix(name: String): String {
            for (suf in SUFFIXES) {
                if (name.length > suf.length && name.endsWith(suf)) {
                    return name.removeSuffix(suf)
                }
            }
            return name
        }

        private fun stripPinyinSuffix(q: String): String {
            for (suf in listOf("shi", "xian", "qu", "zhou", "meng", "qi", "diqu")) {
                if (q.length > suf.length + 1 && q.endsWith(suf)) {
                    return q.removeSuffix(suf)
                }
            }
            return ""
        }

        private val SUFFIXES = listOf(
            "特别行政区", "维吾尔自治区", "壮族自治区", "回族自治区", "自治区",
            "自治州", "自治县", "自治旗", "林区", "地区", "新区",
            "省", "市", "州", "盟", "县", "区", "旗",
        )
    }

    private class PlaceIndex(
        val all: List<PlaceRecord>,
        val byId: Map<String, PlaceRecord>,
        val chinaProvinces: List<PlaceRecord>,
        val childrenByParent: Map<String, List<PlaceRecord>>,
        val overseasCountries: List<CountryGroup>,
        val overseasByCountry: Map<String, List<PlaceRecord>>,
        private val searchEntries: List<SearchEntry>,
    ) {
        private class AliasEntry(
            val original: String,
            val lower: String,
            val pinyin: String,
            val initials: String,
        )

        private class SearchEntry(
            val record: PlaceRecord,
            val nameLower: String,
            val nameStrippedLower: String,
            val enLower: String,
            val pathLower: String,
            val pinyinLower: String,
            val initialsLower: String,
            val aliases: List<AliasEntry>,
        )

        fun byExactName(name: String): List<PlaceRecord> =
            all.filter { it.name == name || it.englishName.equals(name, ignoreCase = true) }

        fun byStrippedName(stripped: String): List<PlaceRecord> {
            if (stripped.isEmpty()) return emptyList()
            return all.filter { stripAdminSuffix(it.name) == stripped }
        }

        fun search(q: String, limit: Int): List<PlaceSearchMatch> {
            // 打分原则：城市本级与精确匹配优先，保证搜"武汉"首条即武汉市本级，而非区县。
            val scored = ArrayList<Pair<Int, PlaceSearchMatch>>(minOf(128, all.size))
            val qStripped = stripAdminSuffix(q)
            val qCore = stripPinyinSuffix(q)
            for (e in searchEntries) {
                var matchedAlias: String? = null
                val score = when {
                    e.nameLower == q || e.nameStrippedLower == q || (qStripped.isNotEmpty() && e.nameStrippedLower == qStripped) -> {
                        when (e.record.level) {
                            PlaceLevel.CITY -> 1000
                            PlaceLevel.PROVINCE -> 950
                            PlaceLevel.OVERSEAS_CITY -> 900
                            PlaceLevel.COUNTY -> 850
                        }
                    }
                    e.enLower == q -> when (e.record.level) {
                        PlaceLevel.OVERSEAS_CITY -> 920
                        else -> 880
                    }
                    e.aliases.any { a ->
                        val hit = a.lower == q || stripAdminSuffix(a.lower) == q
                        if (hit) matchedAlias = a.original
                        hit
                    } -> 820
                    e.nameLower.startsWith(q) || e.nameStrippedLower.startsWith(q) -> {
                        when (e.record.level) {
                            PlaceLevel.CITY -> 760
                            PlaceLevel.PROVINCE -> 740
                            PlaceLevel.OVERSEAS_CITY -> 700
                            PlaceLevel.COUNTY -> 680
                        }
                    }
                    e.enLower.startsWith(q) -> 660
                    e.pinyinLower == q || e.initialsLower == q -> when (e.record.level) {
                        PlaceLevel.CITY -> 780
                        PlaceLevel.PROVINCE -> 760
                        PlaceLevel.COUNTY -> 650
                        PlaceLevel.OVERSEAS_CITY -> 640
                    }
                    e.aliases.any { a ->
                        val hit = a.pinyin.isNotEmpty() && (
                            a.pinyin == q ||
                                (qCore.isNotEmpty() && a.pinyin == qCore) ||
                                a.initials == q
                            )
                        if (hit) matchedAlias = a.original
                        hit
                    } -> when (e.record.level) {
                        PlaceLevel.CITY, PlaceLevel.PROVINCE -> 640
                        PlaceLevel.COUNTY -> 610
                        PlaceLevel.OVERSEAS_CITY -> 600
                    }
                    e.pinyinLower.startsWith(q) || e.initialsLower.startsWith(q) -> when (e.record.level) {
                        PlaceLevel.CITY -> 600
                        PlaceLevel.PROVINCE -> 580
                        else -> 540
                    }
                    e.aliases.any { a ->
                        val hit = a.lower.contains(q)
                        if (hit) matchedAlias = a.original
                        hit
                    } -> 520
                    q.length >= 2 && e.aliases.any { a ->
                        val hit = (a.pinyin.isNotEmpty() && a.pinyin.startsWith(q)) ||
                            (a.initials.isNotEmpty() && a.initials.startsWith(q))
                        if (hit) matchedAlias = a.original
                        hit
                    } -> 500
                    e.nameLower.contains(q) || e.enLower.contains(q) -> when (e.record.level) {
                        PlaceLevel.CITY -> 460
                        PlaceLevel.OVERSEAS_CITY -> 440
                        else -> 400
                    }
                    e.pathLower.contains(q) -> 260
                    else -> continue
                }
                // 人口仅作同分微调，避免大都市被同名小镇压住
                val popBonus = (e.record.population / 500_000).coerceAtMost(40)
                scored += (score + popBonus) to PlaceSearchMatch(e.record, matchedAlias)
            }
            scored.sortWith(
                compareByDescending<Pair<Int, PlaceSearchMatch>> { it.first }
                    .thenByDescending { it.second.place.population }
                    .thenBy { it.second.place.adminPath },
            )
            return scored.take(limit).map { it.second }
        }

        companion object {
            fun empty() = PlaceIndex(emptyList(), emptyMap(), emptyList(), emptyMap(), emptyList(), emptyMap(), emptyList())

            fun build(records: List<PlaceRecord>): PlaceIndex {
                val byId = HashMap<String, PlaceRecord>(records.size * 2)
                val provinces = ArrayList<PlaceRecord>(40)
                val children = HashMap<String, MutableList<PlaceRecord>>()
                val overseasByCountry = HashMap<String, MutableList<PlaceRecord>>()
                val countryNames = HashMap<String, String>()
                val entries = ArrayList<SearchEntry>(records.size)

                for (r in records) {
                    byId[r.id] = r
                    when (r.level) {
                        PlaceLevel.PROVINCE -> provinces += r
                        PlaceLevel.CITY, PlaceLevel.COUNTY -> {
                            children.getOrPut(r.parentId) { mutableListOf() } += r
                        }
                        PlaceLevel.OVERSEAS_CITY -> {
                            overseasByCountry.getOrPut(r.countryCode) { mutableListOf() } += r
                            if (r.countryCode !in countryNames) {
                                countryNames[r.countryCode] = r.adminPath.substringBefore('/')
                            }
                        }
                    }
                    entries += SearchEntry(
                        record = r,
                        nameLower = r.name.lowercase(Locale.ROOT).replace(" ", ""),
                        nameStrippedLower = stripAdminSuffix(r.name).lowercase(Locale.ROOT).replace(" ", ""),
                        enLower = r.englishName.lowercase(Locale.ROOT).replace(" ", ""),
                        pathLower = r.adminPath.lowercase(Locale.ROOT).replace(" ", ""),
                        pinyinLower = r.pinyin.lowercase(Locale.ROOT),
                        initialsLower = r.initials.lowercase(Locale.ROOT),
                        aliases = r.aliases.mapIndexed { idx, alias ->
                            AliasEntry(
                                original = alias,
                                lower = alias.lowercase(Locale.ROOT).replace(" ", ""),
                                pinyin = r.aliasPinyins.getOrNull(idx)?.lowercase(Locale.ROOT).orEmpty(),
                                initials = r.aliasInitials.getOrNull(idx)?.lowercase(Locale.ROOT).orEmpty(),
                            )
                        },
                    )
                }

                // 常用海外国家排前，其余按城市数降序
                val preferredOrder = listOf("US", "CA", "GB", "AU", "JP", "KR", "SG", "MY", "TH", "FR", "DE", "IT", "ES", "NZ", "NL", "CH", "RU", "AE")
                val countryGroups = overseasByCountry.entries.map { (cc, list) ->
                    CountryGroup(cc, countryNames[cc] ?: cc, list.size)
                }.sortedWith(
                    compareBy<CountryGroup> {
                        val i = preferredOrder.indexOf(it.countryCode)
                        if (i >= 0) i else Int.MAX_VALUE
                    }.thenByDescending { it.cityCount }.thenBy { it.displayName },
                )

                return PlaceIndex(records, byId, provinces, children, countryGroups, overseasByCountry, entries)
            }
        }
    }
}
