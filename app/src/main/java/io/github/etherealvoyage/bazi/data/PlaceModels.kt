package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import java.math.BigDecimal

const val PLACES_DATASET_ID = "shechuan-places"
const val PLACES_DATA_VERSION = "2026.12"

enum class PlaceLevel {
    PROVINCE,
    CITY,
    COUNTY,
    OVERSEAS_CITY,
}

data class PlaceRecord(
    val id: String,
    val level: PlaceLevel,
    val parentId: String,
    val countryCode: String,
    val name: String,
    val englishName: String,
    val adminPath: String,
    val pinyin: String,
    val initials: String,
    val aliases: List<String>,
    val longitude: BigDecimal,
    val timeZone: TimeZoneSpec,
    val population: Int,
    val aliasPinyins: List<String> = emptyList(),
    val aliasInitials: List<String> = emptyList(),
) {
    val isChinaMainland: Boolean get() = timeZone == TimeZoneSpec.ChinaMainlandUtc8
    val isOverseasIana: Boolean get() = timeZone is TimeZoneSpec.Iana

    // 给界面展示的清晰路径：国内市/县保留省市层级，海外显示国家/州省/城市（并附英文名避免混淆）。
    val subtitle: String
        get() = when (level) {
            PlaceLevel.PROVINCE -> if (isChinaMainland) "省级" else "地区"
            PlaceLevel.CITY -> adminPath.substringBeforeLast('/', adminPath)
            PlaceLevel.COUNTY -> adminPath.substringBeforeLast('/', adminPath)
            PlaceLevel.OVERSEAS_CITY -> {
                val parent = adminPath.substringBeforeLast('/', adminPath)
                val tzShort = (timeZone as? TimeZoneSpec.Iana)?.zoneId ?: ""
                if (englishName.isNotBlank() && !englishName.equals(name, ignoreCase = true)) {
                    "$parent · $englishName"
                } else {
                    if (tzShort.isNotBlank()) "$parent · $tzShort" else parent
                }
            }
        }
}

data class PlaceSearchMatch(
    val place: PlaceRecord,
    val matchedAlias: String? = null,
)

data class CountryGroup(
    val countryCode: String,
    val displayName: String,
    val cityCount: Int,
)

sealed interface PlaceLookupResult {
    data class Unique(val place: PlaceRecord) : PlaceLookupResult
    data class Ambiguous(val candidates: List<PlaceRecord>) : PlaceLookupResult
    data object NotFound : PlaceLookupResult
}

// 手输经度模式的可选常用时区（默认 UTC+8 北京时间）。
data class TimeZoneOption(
    val label: String,
    val spec: TimeZoneSpec,
)

object CommonTimeZones {
    val options: List<TimeZoneOption> = listOf(
        TimeZoneOption("UTC+8 北京时间（默认）", TimeZoneSpec.ChinaMainlandUtc8),
        TimeZoneOption("UTC+8 港澳台 / 新加坡", TimeZoneSpec.FixedOffset(8 * 3600)),
        TimeZoneOption("UTC+9 东京 / 首尔", TimeZoneSpec.FixedOffset(9 * 3600)),
        TimeZoneOption("UTC+7 曼谷 / 雅加达", TimeZoneSpec.FixedOffset(7 * 3600)),
        TimeZoneOption("UTC+5:30 印度标准时", TimeZoneSpec.FixedOffset(5 * 3600 + 1800)),
        TimeZoneOption("UTC+4 迪拜", TimeZoneSpec.FixedOffset(4 * 3600)),
        TimeZoneOption("UTC+3 莫斯科 / 伊斯坦布尔", TimeZoneSpec.FixedOffset(3 * 3600)),
        TimeZoneOption("UTC+1 巴黎 / 柏林 / 罗马", TimeZoneSpec.FixedOffset(1 * 3600)),
        TimeZoneOption("UTC+0 伦敦 / 格林尼治", TimeZoneSpec.FixedOffset(0)),
        TimeZoneOption("UTC-4 美东夏令时", TimeZoneSpec.FixedOffset(-4 * 3600)),
        TimeZoneOption("UTC-5 美东标准时 / 纽约", TimeZoneSpec.FixedOffset(-5 * 3600)),
        TimeZoneOption("UTC-6 美中标准时 / 芝加哥", TimeZoneSpec.FixedOffset(-6 * 3600)),
        TimeZoneOption("UTC-7 美山标准时 / 丹佛", TimeZoneSpec.FixedOffset(-7 * 3600)),
        TimeZoneOption("UTC-8 美西标准时 / 洛杉矶", TimeZoneSpec.FixedOffset(-8 * 3600)),
        TimeZoneOption("UTC-10 夏威夷", TimeZoneSpec.FixedOffset(-10 * 3600)),
        TimeZoneOption("UTC+10 悉尼标准时", TimeZoneSpec.FixedOffset(10 * 3600)),
        TimeZoneOption("UTC+11 悉尼夏令时", TimeZoneSpec.FixedOffset(11 * 3600)),
        TimeZoneOption("UTC+12 新西兰", TimeZoneSpec.FixedOffset(12 * 3600)),
    )

    fun labelFor(spec: TimeZoneSpec): String =
        options.firstOrNull { it.spec == spec }?.label ?: when (spec) {
            TimeZoneSpec.ChinaMainlandUtc8 -> "UTC+8 北京时间"
            is TimeZoneSpec.Iana -> spec.zoneId
            is TimeZoneSpec.FixedOffset -> {
                val secs = spec.offsetSeconds
                if (secs == 0) "UTC+0"
                else {
                    val sign = if (secs > 0) "+" else "-"
                    val abs = kotlin.math.abs(secs)
                    val h = abs / 3600
                    val m = (abs % 3600) / 60
                    if (m == 0) "UTC$sign$h" else String.format(java.util.Locale.ROOT, "UTC%s%d:%02d", sign, h, m)
                }
            }
        }
}
