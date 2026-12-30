package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.InputStateStore
import io.github.etherealvoyage.bazi.ui.PlaceMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

internal class ProfileFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Serializable
data class ProfileDto(
    val id: String,
    val name: String,
    val gender: String,
    val calendarMode: String,
    val year: Int,
    val month: Int,
    val day: Int,
    val leapMonth: Boolean,
    val hour: Int,
    val minute: Int,
    val placeMode: String,
    val placeId: String? = null,
    val placeName: String = "",
    val placeAdminPath: String = "",
    val longitude: String? = null,
    val timeZone: String = "CN_UTC8",
    val daylightSaving: Boolean = false,
    val dstOverride: Boolean? = null,
    val tags: List<String> = emptyList(),
    val note: String = "",
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val placeNeedsReselect: Boolean = false,
)

// schemaVersion 不设默认值，防止缺少版本的损坏 JSON 被静默当成第 1 版解析。
@Serializable
data class ProfilesFileDto(
    val schemaVersion: Int,
    val profiles: List<ProfileDto>,
)

internal object ProfileJsonCodec {
    const val CURRENT_SCHEMA_VERSION: Int = 1
    const val MAX_IMPORT_FILE_BYTES: Int = 10 * 1024 * 1024
    private const val READ_BUFFER_BYTES: Int = 8192
    private val MIN_LON = BigDecimal("-180")
    private val MAX_LON = BigDecimal("180")

    fun readBytesWithLimit(input: InputStream, maxBytes: Int = MAX_IMPORT_FILE_BYTES): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(READ_BUFFER_BYTES)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            if (read > maxBytes - total) {
                val limitLabel = if (maxBytes >= 1024 * 1024 && maxBytes % (1024 * 1024) == 0) {
                    "${maxBytes / (1024 * 1024)} MB"
                } else {
                    "$maxBytes 字节"
                }
                throw ProfileFormatException("导入文件超过 $limitLabel 上限，已拒绝读取")
            }
            output.write(buffer, 0, read)
            total += read
        }
        return output.toByteArray()
    }

    private val json: Json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(profiles: List<BirthProfile>): ByteArray {
        val dto = ProfilesFileDto(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            profiles = profiles.map { it.toDto() },
        )
        return json.encodeToString(dto).toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): List<BirthProfile> {
        val text = decodeStrictUtf8(bytes)
        val dto = try {
            json.decodeFromString<ProfilesFileDto>(text)
        } catch (e: Exception) {
            throw ProfileFormatException("档案文件格式损坏或含未知字段", e)
        }
        if (dto.schemaVersion != CURRENT_SCHEMA_VERSION) {
            throw ProfileFormatException("不支持的档案文件版本：${dto.schemaVersion}")
        }
        val seenIds = HashSet<String>(dto.profiles.size)
        return dto.profiles.mapIndexed { idx, item ->
            val profile = item.toDomain(idx + 1)
            if (!seenIds.add(profile.id)) {
                throw ProfileFormatException("第 ${idx + 1} 条档案 ID 重复：${profile.id}")
            }
            profile
        }
    }

    internal fun decodeStrictUtf8(bytes: ByteArray): String {
        val stripped = if (
            bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(stripped))
                .toString()
        } catch (e: CharacterCodingException) {
            throw ProfileFormatException("文件不是有效的 UTF-8 文本", e)
        }
    }

    internal fun validateTimeZone(spec: TimeZoneSpec, rowLabel: String) {
        when (spec) {
            TimeZoneSpec.ChinaMainlandUtc8 -> Unit
            is TimeZoneSpec.FixedOffset -> {
                if (spec.offsetSeconds !in -18 * 3600..18 * 3600) {
                    throw ProfileFormatException("$rowLabel：时区偏移超出合法范围")
                }
            }
            is TimeZoneSpec.Iana -> {
                try {
                    ZoneId.of(spec.zoneId)
                } catch (e: Exception) {
                    throw ProfileFormatException("$rowLabel：无效的 IANA 时区 ${spec.zoneId}", e)
                }
            }
        }
    }

    internal fun validateBasicFields(
        calendarMode: CalendarMode,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        longitude: BigDecimal?,
        rowLabel: String,
    ) {
        val minYear = if (calendarMode == CalendarMode.LUNAR) 1599 else 1600
        if (year !in minYear..2200) throw ProfileFormatException("$rowLabel：年份超出支持范围（$minYear–2200）")
        if (month !in 1..12) throw ProfileFormatException("$rowLabel：月份无效（1–12）")
        when (calendarMode) {
            CalendarMode.SOLAR -> {
                try {
                    LocalDate.of(year, month, day)
                } catch (_: DateTimeException) {
                    throw ProfileFormatException("$rowLabel：公历日期不存在（$year-$month-$day）")
                }
            }
            CalendarMode.LUNAR -> {
                if (day !in 1..30) throw ProfileFormatException("$rowLabel：农历日期无效（1–30）")
            }
        }
        if (hour !in 0..23) throw ProfileFormatException("$rowLabel：小时无效（0–23）")
        if (minute !in 0..59) throw ProfileFormatException("$rowLabel：分钟无效（0–59）")
        if (longitude != null && (longitude < MIN_LON || longitude > MAX_LON)) {
            throw ProfileFormatException("$rowLabel：经度超出范围（-180 至 180）")
        }
    }

    private fun BirthProfile.toDto(): ProfileDto = ProfileDto(
        id = id,
        name = name,
        gender = gender.name,
        calendarMode = calendarMode.name,
        year = year,
        month = month,
        day = day,
        leapMonth = leapMonth,
        hour = hour,
        minute = minute,
        placeMode = placeMode.name,
        placeId = placeId,
        placeName = placeName,
        placeAdminPath = placeAdminPath,
        longitude = longitude?.toPlainString(),
        timeZone = InputStateStore.encodeTimeZone(timeZone),
        daylightSaving = daylightSaving,
        dstOverride = dstOverride,
        tags = tags,
        note = note,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        placeNeedsReselect = placeNeedsReselect,
    )

    private fun ProfileDto.toDomain(rowNumber: Int): BirthProfile {
        val label = "第 $rowNumber 条档案"
        if (id.isBlank()) throw ProfileFormatException("$label：缺少唯一 ID")
        val genderEnum = Gender.entries.firstOrNull { it.name == gender }
            ?: throw ProfileFormatException("$label：未知性别 $gender")
        val calEnum = CalendarMode.entries.firstOrNull { it.name == calendarMode }
            ?: throw ProfileFormatException("$label：未知历法 $calendarMode")
        val placeModeEnum = PlaceMode.entries.firstOrNull { it.name == placeMode }
            ?: throw ProfileFormatException("$label：未知地点模式 $placeMode")
        val lon = longitude?.takeIf { it.isNotBlank() }?.let { raw ->
            InputStateStore.parseDecimalStrict(raw)
                ?: throw ProfileFormatException("$label：经度格式无效 $raw")
        }
        val tz = InputStateStore.decodeTimeZone(timeZone)
            ?: throw ProfileFormatException("$label：时区编码无效 $timeZone")
        validateTimeZone(tz, label)
        validateBasicFields(calEnum, year, month, day, hour, minute, lon, label)
        when (placeModeEnum) {
            PlaceMode.MANUAL_LONGITUDE -> {
                if (lon == null) {
                    throw ProfileFormatException("$label：手输经度模式缺少有效经度")
                }
            }
            PlaceMode.SELECT_PLACE -> {
                if (!placeNeedsReselect && (placeId.isNullOrBlank() || lon == null)) {
                    throw ProfileFormatException("$label：选择地区模式缺少地区编码或经度")
                }
            }
            PlaceMode.DIRECT_SOLAR -> Unit
        }

        return BirthProfile(
            id = id,
            name = name,
            gender = genderEnum,
            calendarMode = calEnum,
            year = year,
            month = month,
            day = day,
            leapMonth = if (calEnum == CalendarMode.LUNAR) leapMonth else false,
            hour = hour,
            minute = minute,
            placeMode = placeModeEnum,
            placeId = placeId,
            placeName = placeName,
            placeAdminPath = placeAdminPath,
            longitude = lon,
            timeZone = tz,
            daylightSaving = if (placeModeEnum == PlaceMode.DIRECT_SOLAR) false else daylightSaving,
            dstOverride = dstOverride,
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            note = note,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            placeNeedsReselect = placeNeedsReselect,
        )
    }
}
