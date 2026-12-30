package io.github.etherealvoyage.bazi.core.model

import java.math.BigDecimal

sealed interface CalendarInput {
    data class Solar(val year: Int, val month: Int, val day: Int) : CalendarInput
    data class Lunar(val date: LunarDate) : CalendarInput
}

enum class Gender { MALE, FEMALE }

// 统一时区描述：中国大陆固定 UTC+8 且仅按手动开关扣夏令时，绝不调用 Asia/Shanghai 自动套历史 DST。
// 海外地点优先使用标准 IANA 时区按出生时刻自动换算历史夏令时；FixedOffset 用于手输经度或港澳台固定偏移。
sealed interface TimeZoneSpec {
    data object ChinaMainlandUtc8 : TimeZoneSpec
    data class FixedOffset(val offsetSeconds: Int) : TimeZoneSpec
    data class Iana(val zoneId: String) : TimeZoneSpec
}

sealed interface PlaceInput {
    // 数据源、版本和地点标识共同定位市/区县/海外城市选择；名称和行政路径仅用于恢复及展示，不能单独匹配。
    data class County(
        val datasetId: String,
        val dataVersion: String,
        val placeId: String,
        val displayName: String,
        val adminPath: String,
        val timeZone: TimeZoneSpec = TimeZoneSpec.ChinaMainlandUtc8,
    ) : PlaceInput

    data class ManualLongitude(
        val decimalDegrees: BigDecimal,
        val timeZone: TimeZoneSpec = TimeZoneSpec.ChinaMainlandUtc8,
    ) : PlaceInput

    data object DirectSolar : PlaceInput
}

// 保留用户原始历法和输入口径；换算结果另存于本次计算结果，不能回写覆盖农历或闰月标志。
// dstOverride 仅在 TimeZoneSpec.Iana 生效：null 自动按 IANA 历史法定规则，true/false 手动强制开/关夏令时。
data class BirthInput(
    val date: CalendarInput,
    val hour: Int,
    val minute: Int,
    val gender: Gender,
    val place: PlaceInput,
    val daylightSaving: Boolean,
    val dstOverride: Boolean? = null,
)
