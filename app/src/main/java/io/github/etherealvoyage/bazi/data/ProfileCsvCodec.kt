package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.InputStateStore
import io.github.etherealvoyage.bazi.ui.PlaceMode
import java.math.BigDecimal
import java.util.UUID

// 通用 Excel CSV 编解码：导出带 UTF-8 BOM + CRLF，导入完整支持 RFC 4180 引号/逗号/换行并整文件预检。
internal object ProfileCsvCodec {
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    private val HEADERS = listOf(
        "档案ID", "姓名", "性别", "历法", "年", "月", "日", "是否闰月", "时", "分",
        "地点模式", "地区名称", "地区路径", "地区编码", "经度", "时区", "夏令时",
        "海外夏令时覆盖", "标签", "备注", "创建时间", "修改时间",
    )

    private val REQUIRED_COLUMNS = listOf("姓名", "性别", "历法", "年", "月", "日", "时", "分")

    fun encode(profiles: List<BirthProfile>): ByteArray {
        val sb = StringBuilder()
        sb.append(HEADERS.joinToString(",") { escapeCsv(it) }).append("\r\n")
        for (p in profiles) {
            val row = listOf(
                p.id,
                p.name,
                if (p.gender == Gender.MALE) "男" else "女",
                if (p.calendarMode == CalendarMode.SOLAR) "公历" else "农历",
                p.year.toString(),
                p.month.toString(),
                p.day.toString(),
                if (p.leapMonth) "是" else "否",
                p.hour.toString(),
                p.minute.toString(),
                when (p.placeMode) {
                    PlaceMode.SELECT_PLACE -> "选择地区"
                    PlaceMode.MANUAL_LONGITUDE -> "手输经度"
                    PlaceMode.DIRECT_SOLAR -> "直接真太阳时"
                },
                p.placeName,
                p.placeAdminPath,
                p.placeId.orEmpty(),
                p.longitude?.toPlainString().orEmpty(),
                InputStateStore.encodeTimeZone(p.timeZone),
                if (p.daylightSaving) "是" else "否",
                when (p.dstOverride) {
                    null -> "自动"
                    true -> "强制开启"
                    false -> "强制关闭"
                },
                p.tags.joinToString("|"),
                p.note,
                p.createdAtEpochMs.toString(),
                p.updatedAtEpochMs.toString(),
            )
            sb.append(row.joinToString(",") { escapeCsv(it) }).append("\r\n")
        }
        return UTF8_BOM + sb.toString().toByteArray(Charsets.UTF_8)
    }

    suspend fun decode(
        bytes: ByteArray,
        placeRepository: PlaceRepository?,
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): List<BirthProfile> {
        val text = ProfileJsonCodec.decodeStrictUtf8(bytes)
        val rows = parseRfc4180(text)
        if (rows.isEmpty()) throw ProfileFormatException("CSV 文件为空")

        val headerRow = rows.first().map { it.trim() }
        val colIndex = HashMap<String, Int>(headerRow.size)
        headerRow.forEachIndexed { idx, col -> colIndex[col] = idx }
        val missing = REQUIRED_COLUMNS.filter { it !in colIndex }
        if (missing.isNotEmpty()) {
            throw ProfileFormatException("CSV 缺少必填列：${missing.joinToString("、")}")
        }

        val dataRows = rows.drop(1).filter { row -> row.any { it.isNotBlank() } }
        if (dataRows.isEmpty()) throw ProfileFormatException("CSV 没有可导入的档案行")

        val seenIds = HashSet<String>(dataRows.size)
        val result = ArrayList<BirthProfile>(dataRows.size)

        for ((offset, row) in dataRows.withIndex()) {
            val rowNum = offset + 2
            val label = "第 $rowNum 行"
            if (row.size != headerRow.size) {
                throw ProfileFormatException("$label：列数与表头不一致（表头 ${headerRow.size} 列，本行 ${row.size} 列）")
            }
            fun col(name: String): String = colIndex[name]?.let { row.getOrNull(it) }?.trim().orEmpty()

            val rawId = col("档案ID")
            val id = rawId.ifBlank { idGenerator() }
            if (!seenIds.add(id)) {
                throw ProfileFormatException("$label：档案 ID 重复（$id）")
            }

            val name = col("姓名")
            val gender = when (col("性别").lowercase()) {
                "男", "m", "male", "乾造" -> Gender.MALE
                "女", "f", "female", "坤造" -> Gender.FEMALE
                else -> throw ProfileFormatException("$label：性别无效（${col("性别")}）")
            }
            val calendarMode = when (col("历法").lowercase()) {
                "公历", "solar", "阳历" -> CalendarMode.SOLAR
                "农历", "lunar", "阴历" -> CalendarMode.LUNAR
                else -> throw ProfileFormatException("$label：历法无效（${col("历法")}）")
            }
            val year = col("年").toIntOrNull() ?: throw ProfileFormatException("$label：年份无效")
            val month = col("月").toIntOrNull() ?: throw ProfileFormatException("$label：月份无效")
            val day = col("日").toIntOrNull() ?: throw ProfileFormatException("$label：日期无效")
            val leapMonth = parseBool(col("是否闰月"), default = false, label, "是否闰月")
            val hour = col("时").toIntOrNull() ?: throw ProfileFormatException("$label：小时无效")
            val minute = col("分").toIntOrNull() ?: throw ProfileFormatException("$label：分钟无效")

            val rawLon = col("经度")
            val parsedLon = if (rawLon.isBlank()) null else {
                InputStateStore.parseDecimalStrict(rawLon)
                    ?: throw ProfileFormatException("$label：经度格式无效（$rawLon）")
            }
            val rawTz = col("时区")
            val parsedTz = if (rawTz.isBlank()) TimeZoneSpec.ChinaMainlandUtc8 else {
                InputStateStore.decodeTimeZone(rawTz)
                    ?: throw ProfileFormatException("$label：时区格式无效（$rawTz）")
            }
            ProfileJsonCodec.validateTimeZone(parsedTz, label)
            ProfileJsonCodec.validateBasicFields(calendarMode, year, month, day, hour, minute, parsedLon, label)

            val dst = parseBool(col("夏令时"), default = false, label, "夏令时")
            val dstOverride = when (col("海外夏令时覆盖").trim()) {
                "", "自动", "auto", "AUTO" -> null
                "强制开启", "开启", "true", "ON" -> true
                "强制关闭", "关闭", "false", "OFF" -> false
                else -> throw ProfileFormatException("$label：海外夏令时覆盖值无效")
            }

            val rawPlaceMode = col("地点模式")
            val rawPlaceName = col("地区名称")
            val rawPlacePath = col("地区路径")
            val rawPlaceId = col("地区编码")

            var finalMode: PlaceMode
            var finalPlaceId: String? = null
            var finalPlaceName = rawPlaceName
            var finalPlacePath = rawPlacePath
            var finalLon: BigDecimal? = parsedLon
            var finalTz: TimeZoneSpec = parsedTz
            var needsReselect = false

            when (rawPlaceMode) {
                "直接真太阳时", "DIRECT_SOLAR" -> {
                    finalMode = PlaceMode.DIRECT_SOLAR
                    finalLon = null
                    finalPlaceId = null
                    finalPlaceName = ""
                    finalPlacePath = ""
                }
                "手输经度", "MANUAL_LONGITUDE" -> {
                    if (parsedLon == null) throw ProfileFormatException("$label：手输经度模式缺少经度")
                    finalMode = PlaceMode.MANUAL_LONGITUDE
                }
                "选择地区", "SELECT_PLACE", "" -> {
                    val resolvedById = if (rawPlaceId.isNotBlank() && placeRepository != null) {
                        placeRepository.getById(rawPlaceId)
                    } else null

                    when {
                        resolvedById != null -> {
                            finalMode = PlaceMode.SELECT_PLACE
                            finalPlaceId = resolvedById.id
                            finalPlaceName = resolvedById.name
                            finalPlacePath = resolvedById.adminPath
                            finalLon = resolvedById.longitude
                            finalTz = resolvedById.timeZone
                        }
                        rawPlaceName.isNotBlank() && placeRepository != null -> {
                            when (val lookup = placeRepository.findUniqueByName(rawPlaceName, rawPlacePath)) {
                                is PlaceLookupResult.Unique -> {
                                    finalMode = PlaceMode.SELECT_PLACE
                                    finalPlaceId = lookup.place.id
                                    finalPlaceName = lookup.place.name
                                    finalPlacePath = lookup.place.adminPath
                                    finalLon = lookup.place.longitude
                                    finalTz = lookup.place.timeZone
                                }
                                is PlaceLookupResult.Ambiguous, PlaceLookupResult.NotFound -> {
                                    if (parsedLon != null) {
                                        finalMode = PlaceMode.MANUAL_LONGITUDE
                                        finalPlaceId = null
                                    } else {
                                        // 重名歧义或未命中且无经度回退：保留原档案并标记“地点需重选”。
                                        finalMode = PlaceMode.SELECT_PLACE
                                        finalPlaceId = null
                                        needsReselect = true
                                    }
                                }
                            }
                        }
                        parsedLon != null -> {
                            finalMode = PlaceMode.MANUAL_LONGITUDE
                        }
                        rawPlaceName.isNotBlank() -> {
                            finalMode = PlaceMode.SELECT_PLACE
                            needsReselect = true
                        }
                        else -> throw ProfileFormatException("$label：缺少地区名称或经度")
                    }
                }
                else -> throw ProfileFormatException("$label：地点模式无效（$rawPlaceMode）")
            }

            val tags = col("标签")
                .split('|', '，', ';', '；')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val note = col("备注")
            val created = col("创建时间").toLongOrNull() ?: nowEpochMs
            val updated = col("修改时间").toLongOrNull() ?: nowEpochMs

            result += BirthProfile(
                id = id,
                name = name,
                gender = gender,
                calendarMode = calendarMode,
                year = year,
                month = month,
                day = day,
                leapMonth = if (calendarMode == CalendarMode.LUNAR) leapMonth else false,
                hour = hour,
                minute = minute,
                placeMode = finalMode,
                placeId = finalPlaceId,
                placeName = finalPlaceName,
                placeAdminPath = finalPlacePath,
                longitude = finalLon,
                timeZone = finalTz,
                daylightSaving = if (finalMode == PlaceMode.DIRECT_SOLAR) false else dst,
                dstOverride = dstOverride,
                tags = tags,
                note = note,
                createdAtEpochMs = created,
                updatedAtEpochMs = updated,
                placeNeedsReselect = needsReselect,
            )
        }
        return result
    }

    private fun parseBool(raw: String, default: Boolean, rowLabel: String, field: String): Boolean =
        when (raw.trim().lowercase()) {
            "" -> default
            "是", "true", "1", "y", "yes" -> true
            "否", "false", "0", "n", "no" -> false
            else -> throw ProfileFormatException("$rowLabel：${field}取值无效（$raw）")
        }

    private fun escapeCsv(value: String): String {
        val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    // 完整 RFC 4180 四状态机解析：支持带引号字段中的逗号、双引号转义与多行备注，严格拦截裸引号与闭合后多余字符。
    private fun parseRfc4180(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var currentRow = ArrayList<String>()
        val field = StringBuilder()
        var state = CsvParseState.FIELD_START
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when (state) {
                CsvParseState.FIELD_START -> when (ch) {
                    '"' -> state = CsvParseState.IN_QUOTES
                    ',' -> {
                        currentRow += ""
                    }
                    '\r' -> {
                        currentRow += ""
                        rows += currentRow
                        currentRow = ArrayList()
                        if (i + 1 < text.length && text[i + 1] == '\n') {
                            i += 2
                            continue
                        }
                    }
                    '\n' -> {
                        currentRow += ""
                        rows += currentRow
                        currentRow = ArrayList()
                    }
                    else -> {
                        field.append(ch)
                        state = CsvParseState.UNQUOTED
                    }
                }
                CsvParseState.UNQUOTED -> when (ch) {
                    '"' -> throw ProfileFormatException("CSV 字段包含非法裸引号")
                    ',' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        state = CsvParseState.FIELD_START
                    }
                    '\r' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        rows += currentRow
                        currentRow = ArrayList()
                        state = CsvParseState.FIELD_START
                        if (i + 1 < text.length && text[i + 1] == '\n') {
                            i += 2
                            continue
                        }
                    }
                    '\n' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        rows += currentRow
                        currentRow = ArrayList()
                        state = CsvParseState.FIELD_START
                    }
                    else -> field.append(ch)
                }
                CsvParseState.IN_QUOTES -> {
                    if (ch == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            field.append('"')
                            i += 2
                            continue
                        } else {
                            state = CsvParseState.AFTER_CLOSING_QUOTE
                        }
                    } else {
                        field.append(ch)
                    }
                }
                CsvParseState.AFTER_CLOSING_QUOTE -> when (ch) {
                    ',' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        state = CsvParseState.FIELD_START
                    }
                    '\r' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        rows += currentRow
                        currentRow = ArrayList()
                        state = CsvParseState.FIELD_START
                        if (i + 1 < text.length && text[i + 1] == '\n') {
                            i += 2
                            continue
                        }
                    }
                    '\n' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        rows += currentRow
                        currentRow = ArrayList()
                        state = CsvParseState.FIELD_START
                    }
                    else -> throw ProfileFormatException("CSV 闭合引号后存在非法字符")
                }
            }
            i++
        }
        when (state) {
            CsvParseState.IN_QUOTES -> throw ProfileFormatException("CSV 引号未闭合，文件可能已损坏")
            CsvParseState.UNQUOTED, CsvParseState.AFTER_CLOSING_QUOTE -> {
                currentRow += field.toString()
                rows += currentRow
            }
            CsvParseState.FIELD_START -> {
                if (currentRow.isNotEmpty()) {
                    currentRow += ""
                    rows += currentRow
                }
            }
        }
        return rows
    }

    private enum class CsvParseState {
        FIELD_START,
        UNQUOTED,
        IN_QUOTES,
        AFTER_CLOSING_QUOTE,
    }
}
