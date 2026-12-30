package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.PlaceMode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileTransferCodecTest {

    private fun realPlaceRepo(dispatcher: kotlinx.coroutines.CoroutineDispatcher): PlaceRepository {
        val candidates = listOf(
            File("src/main/assets/places/places_v1.tsv.gz"),
            File("app/src/main/assets/places/places_v1.tsv.gz"),
        )
        val file = candidates.firstOrNull { it.isFile } ?: error("找不到 places_v1.tsv.gz")
        return PlaceRepository({ FileInputStream(file) }, dispatcher)
    }

    @Test
    fun jsonRoundTripPreservesFieldsAndRejectsBadInputs() {
        val items = listOf(
            BirthProfile(
                id = "u-1",
                name = "李四",
                gender = Gender.FEMALE,
                calendarMode = CalendarMode.LUNAR,
                year = 2020,
                month = 4,
                day = 15,
                leapMonth = true,
                hour = 23,
                minute = 30,
                placeMode = PlaceMode.SELECT_PLACE,
                placeId = "gn:5128581",
                placeName = "纽约",
                placeAdminPath = "美国/New York/纽约",
                longitude = BigDecimal("-74.0060"),
                timeZone = TimeZoneSpec.Iana("America/New_York"),
                daylightSaving = false,
                dstOverride = false,
                tags = listOf("朋友", "海外"),
                note = "第一行，含逗号\n第二行\"带引号\"",
                createdAtEpochMs = 100L,
                updatedAtEpochMs = 200L,
            ),
        )
        val bytes = ProfileJsonCodec.encode(items)
        val decoded = ProfileJsonCodec.decode(bytes)
        assertEquals(items, decoded)

        // 公历不允许 1599 年，农历允许 1599 年（覆盖公历 1600 年初对应农历 1599 年末）
        val solar1599 = items.single().copy(calendarMode = CalendarMode.SOLAR, leapMonth = false, year = 1599)
        assertFailsWith<ProfileFormatException> {
            ProfileJsonCodec.decode(ProfileJsonCodec.encode(listOf(solar1599)))
        }
        val lunar1599 = items.single().copy(calendarMode = CalendarMode.LUNAR, leapMonth = false, year = 1599)
        assertEquals(1599, ProfileJsonCodec.decode(ProfileJsonCodec.encode(listOf(lunar1599))).single().year)

        assertFailsWith<ProfileFormatException> {
            ProfileJsonCodec.decode("""{"schemaVersion":9,"profiles":[]}""".toByteArray(Charsets.UTF_8))
        }
        assertFailsWith<ProfileFormatException> {
            ProfileJsonCodec.decode(ProfileJsonCodec.encode(items + items))
        }
    }

    @Test
    fun csvExportsUtf8BomAndRoundTripsCommasQuotesAndNewlines() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val placeRepo = realPlaceRepo(dispatcher)
        val original = listOf(
            BirthProfile(
                id = "c-1",
                name = "王五, 备注名",
                gender = Gender.MALE,
                calendarMode = CalendarMode.SOLAR,
                year = 2000,
                month = 6,
                day = 15,
                leapMonth = false,
                hour = 10,
                minute = 15,
                placeMode = PlaceMode.SELECT_PLACE,
                placeId = "cn:420100",
                placeName = "武汉市",
                placeAdminPath = "湖北省/武汉市",
                longitude = BigDecimal("114.2991"),
                timeZone = TimeZoneSpec.ChinaMainlandUtc8,
                daylightSaving = false,
                dstOverride = null,
                tags = listOf("家人", "武汉"),
                note = "医院记录\"已核实\", 时间准确\n第二行",
                createdAtEpochMs = 111L,
                updatedAtEpochMs = 222L,
            ),
        )

        val csvBytes = ProfileCsvCodec.encode(original)
        // 验证带 UTF-8 BOM，Excel 双击打开无乱码
        assertEquals(0xEF.toByte(), csvBytes[0])
        assertEquals(0xBB.toByte(), csvBytes[1])
        assertEquals(0xBF.toByte(), csvBytes[2])

        val decoded = ProfileCsvCodec.decode(csvBytes, placeRepo)
        assertEquals(1, decoded.size)
        val item = decoded.single()
        assertEquals("c-1", item.id)
        assertEquals("王五, 备注名", item.name)
        assertEquals("医院记录\"已核实\", 时间准确\n第二行", item.note)
        assertEquals(listOf("家人", "武汉"), item.tags)
        assertEquals("cn:420100", item.placeId)
        assertFalse(item.placeNeedsReselect)
    }

    @Test
    fun externalHandWrittenCsvResolvesUniqueNameMarksAmbiguousAndRejectsBadRows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val placeRepo = realPlaceRepo(dispatcher)
        val csv = """
            姓名,性别,历法,年,月,日,时,分,地区名称,经度,标签,备注
            唯一市,男,公历,2000,6,15,10,30,武汉市,,家人,自动绑定城市
            重名区,女,公历,1999,1,2,8,0,鼓楼区,,朋友,重名应标需重选
            重名有经度,男,公历,2000,3,4,9,0,鼓楼区,118.78,同学,有经度应回退手输
        """.trimIndent().toByteArray(Charsets.UTF_8)

        var seq = 0
        val decoded = ProfileCsvCodec.decode(csv, placeRepo, idGenerator = { "gen-${++seq}" })
        assertEquals(3, decoded.size)

        val unique = decoded[0]
        assertEquals("cn:420100", unique.placeId)
        assertEquals(PlaceMode.SELECT_PLACE, unique.placeMode)
        assertFalse(unique.placeNeedsReselect)

        val ambiguous = decoded[1]
        assertTrue(ambiguous.placeNeedsReselect)
        assertEquals("鼓楼区", ambiguous.placeName)

        val fallback = decoded[2]
        assertFalse(fallback.placeNeedsReselect)
        assertEquals(PlaceMode.MANUAL_LONGITUDE, fallback.placeMode)
        assertEquals(0, BigDecimal("118.78").compareTo(fallback.longitude))

        // 缺少必填列、坏日期、未闭合引号、重复 ID 均整体拒绝
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode("姓名,性别\n张三,男".toByteArray(Charsets.UTF_8), placeRepo)
        }
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode("姓名,性别,历法,年,月,日,时,分,经度\n张三,男,公历,2000,13,1,10,0,120".toByteArray(Charsets.UTF_8), placeRepo)
        }
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode("姓名,性别,历法,年,月,日,时,分,经度,备注\n张三,男,公历,2000,6,15,10,0,120,\"未闭合".toByteArray(Charsets.UTF_8), placeRepo)
        }
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode(
                "档案ID,姓名,性别,历法,年,月,日,时,分,经度\ndup,甲,男,公历,2000,6,15,10,0,120\ndup,乙,女,公历,2001,6,15,10,0,120".toByteArray(Charsets.UTF_8),
                placeRepo,
            )
        }
    }

    @Test
    fun readBytesWithLimitStopsAtCapAndRejectsOversizedStream() {
        val exact = ByteArray(1024) { (it % 127).toByte() }
        val read = ProfileJsonCodec.readBytesWithLimit(ByteArrayInputStream(exact), maxBytes = 1024)
        assertEquals(1024, read.size)
        assertTrue(exact.contentEquals(read))

        var bytesServed = 0L
        val endlessStream = object : InputStream() {
            override fun read(): Int {
                bytesServed++
                return 'a'.code
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val chunk = minOf(len, 256)
                for (i in 0 until chunk) b[off + i] = 'a'.code.toByte()
                bytesServed += chunk
                return chunk
            }
        }
        val ex = assertFailsWith<ProfileFormatException> {
            ProfileJsonCodec.readBytesWithLimit(endlessStream, maxBytes = 500)
        }
        assertTrue(ex.message?.contains("上限") == true)
        assertTrue(bytesServed <= 1024L, "超限流应在初期立即中断，实际读取了 $bytesServed 字节")
    }

    @Test
    fun jsonValidatesPlaceModeRequiredFields() {
        val base = BirthProfile(
            id = "p-1",
            name = "测试",
            gender = Gender.MALE,
            calendarMode = CalendarMode.SOLAR,
            year = 2000,
            month = 6,
            day = 15,
            leapMonth = false,
            hour = 10,
            minute = 0,
            placeMode = PlaceMode.MANUAL_LONGITUDE,
            longitude = null,
            timeZone = TimeZoneSpec.ChinaMainlandUtc8,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

        // 手输经度缺 longitude -> 拒绝
        assertFailsWith<ProfileFormatException> {
            ProfileJsonCodec.decode(ProfileJsonCodec.encode(listOf(base)))
        }
        // 选择地区且不需要重选，缺 placeId -> 拒绝
        assertFailsWith<ProfileFormatException> {
            ProfileJsonCodec.decode(
                ProfileJsonCodec.encode(
                    listOf(
                        base.copy(
                            placeMode = PlaceMode.SELECT_PLACE,
                            placeId = null,
                            longitude = BigDecimal("114.3"),
                            placeNeedsReselect = false,
                        ),
                    ),
                ),
            )
        }
        // 选择地区且不需要重选，缺 longitude -> 拒绝
        assertFailsWith<ProfileFormatException> {
            ProfileJsonCodec.decode(
                ProfileJsonCodec.encode(
                    listOf(
                        base.copy(
                            placeMode = PlaceMode.SELECT_PLACE,
                            placeId = "cn:420100",
                            longitude = null,
                            placeNeedsReselect = false,
                        ),
                    ),
                ),
            )
        }
        // 选择地区且标记需重选时允许缺少 placeId 与 longitude
        val reselect = base.copy(
            placeMode = PlaceMode.SELECT_PLACE,
            placeId = null,
            placeName = "鼓楼区",
            longitude = null,
            placeNeedsReselect = true,
        )
        assertTrue(ProfileJsonCodec.decode(ProfileJsonCodec.encode(listOf(reselect))).single().placeNeedsReselect)

        // 直接真太阳时允许缺少 longitude
        val direct = base.copy(placeMode = PlaceMode.DIRECT_SOLAR, longitude = null)
        assertEquals(PlaceMode.DIRECT_SOLAR, ProfileJsonCodec.decode(ProfileJsonCodec.encode(listOf(direct))).single().placeMode)
    }

    @Test
    fun csvRejectsBareQuotesAndTrailingCharsAfterClosingQuote() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val placeRepo = realPlaceRepo(dispatcher)

        // 字段中途出现非法裸引号
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode(
                "姓名,性别,历法,年,月,日,时,分,经度\n张\"三,男,公历,2000,6,15,10,0,120".toByteArray(Charsets.UTF_8),
                placeRepo,
            )
        }
        // 闭合引号后紧跟多余字符
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode(
                "姓名,性别,历法,年,月,日,时,分,经度,备注\n\"张三\"多余,男,公历,2000,6,15,10,0,120,ok".toByteArray(Charsets.UTF_8),
                placeRepo,
            )
        }
        // 闭合引号后紧跟空格
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode(
                "姓名,性别,历法,年,月,日,时,分,经度,备注\n\"张三\" ,男,公历,2000,6,15,10,0,120,ok".toByteArray(Charsets.UTF_8),
                placeRepo,
            )
        }

        // 合法空引号字段 "" 与转义双引号 "a""b" 正常解析
        val valid = "姓名,性别,历法,年,月,日,时,分,经度,备注\n\"a\"\"b\",男,公历,2000,6,15,10,0,120,\"\"".toByteArray(Charsets.UTF_8)
        val decoded = ProfileCsvCodec.decode(valid, placeRepo)
        assertEquals("a\"b", decoded.single().name)
        assertEquals("", decoded.single().note)
    }

    @Test
    fun toInputDraftClearsDaylightSavingForNonMainlandSelectedPlace() {
        val hk = BirthProfile(
            id = "hk-1",
            name = "香港样本",
            gender = Gender.FEMALE,
            calendarMode = CalendarMode.SOLAR,
            year = 1988,
            month = 6,
            day = 1,
            leapMonth = false,
            hour = 12,
            minute = 0,
            placeMode = PlaceMode.SELECT_PLACE,
            placeId = "cn:810000",
            placeName = "香港",
            placeAdminPath = "香港特别行政区",
            longitude = BigDecimal("114.1694"),
            timeZone = TimeZoneSpec.FixedOffset(8 * 3600),
            daylightSaving = true,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        assertFalse(hk.toInputDraft().daylightSaving)

        val ny = hk.copy(
            id = "ny-1",
            placeId = "gn:5128581",
            placeName = "纽约",
            timeZone = TimeZoneSpec.Iana("America/New_York"),
            daylightSaving = true,
        )
        assertFalse(ny.toInputDraft().daylightSaving)

        // 手输经度 + IANA 时区同样清除大陆夏令时开关并保留海外覆盖值
        val nyManual = ny.copy(
            id = "ny-manual",
            placeMode = PlaceMode.MANUAL_LONGITUDE,
            placeId = null,
            dstOverride = false,
            daylightSaving = true,
        )
        val nyManualDraft = nyManual.toInputDraft()
        assertFalse(nyManualDraft.daylightSaving)
        assertEquals(io.github.etherealvoyage.bazi.ui.OverseasDstChoice.FORCE_OFF, nyManualDraft.overseasDstChoice)
    }

    @Test
    fun rejectsImpossibleSolarAndLunarDatesInJsonAndCsv() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val placeRepo = realPlaceRepo(dispatcher)
        val validLeapDay = BirthProfile(
            id = "leap-ok",
            name = "闰日合法",
            gender = Gender.MALE,
            calendarMode = CalendarMode.SOLAR,
            year = 2024,
            month = 2,
            day = 29,
            leapMonth = false,
            hour = 10,
            minute = 0,
            placeMode = PlaceMode.DIRECT_SOLAR,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        assertEquals(29, ProfileJsonCodec.decode(ProfileJsonCodec.encode(listOf(validLeapDay))).single().day)

        // 非闰年 2025-02-29、4 月 31 日、农历 31 日均应在 JSON 与 CSV 中被拒绝
        val badProfiles = listOf(
            validLeapDay.copy(id = "bad-feb29", year = 2025, month = 2, day = 29),
            validLeapDay.copy(id = "bad-apr31", year = 2024, month = 4, day = 31),
            validLeapDay.copy(id = "bad-lunar31", calendarMode = CalendarMode.LUNAR, year = 2024, month = 5, day = 31),
        )
        for (bad in badProfiles) {
            assertFailsWith<ProfileFormatException> {
                ProfileJsonCodec.decode(ProfileJsonCodec.encode(listOf(bad)))
            }
            assertFailsWith<ProfileFormatException> {
                ProfileCsvCodec.decode(ProfileCsvCodec.encode(listOf(bad)), placeRepo)
            }
        }
    }

    @Test
    fun csvRejectsRowColumnCountMismatch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val placeRepo = realPlaceRepo(dispatcher)

        // 数据行末尾截断缺列（表头 11 列，本行仅 9 列）-> 拒绝，避免静默清空标签/备注/夏令时
        val truncatedCsv = """
            姓名,性别,历法,年,月,日,时,分,经度,标签,备注
            截断行,男,公历,2000,6,15,10,0,120
        """.trimIndent().toByteArray(Charsets.UTF_8)
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode(truncatedCsv, placeRepo)
        }

        // 数据行多列（表头 10 列，本行 11 列）-> 拒绝，避免列偏移
        val extraColumnCsv = """
            姓名,性别,历法,年,月,日,时,分,经度,备注
            多列行,男,公历,2000,6,15,10,0,120,前半,多出一列
        """.trimIndent().toByteArray(Charsets.UTF_8)
        assertFailsWith<ProfileFormatException> {
            ProfileCsvCodec.decode(extraColumnCsv, placeRepo)
        }
    }
}
