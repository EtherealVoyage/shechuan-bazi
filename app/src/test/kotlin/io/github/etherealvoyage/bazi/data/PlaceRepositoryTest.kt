package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.io.FileInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PlaceRepositoryTest {

    private fun assetDir(): File {
        val candidates = listOf(
            File("src/main/assets/places"),
            File("app/src/main/assets/places"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("找不到 assets/places 目录，当前工作目录：${File(".").absolutePath}")
    }

    private fun createRepo(dispatcher: kotlinx.coroutines.CoroutineDispatcher): PlaceRepository {
        val tsvGz = File(assetDir(), "places_v1.tsv.gz")
        return PlaceRepository(
            assetOpener = { FileInputStream(tsvGz) },
            ioDispatcher = dispatcher,
        )
    }

    @Test
    fun assetDirectoryIsStrictlyUnderOneMegabyte() {
        val dir = assetDir()
        val files = dir.listFiles().orEmpty()
        assertTrue(files.any { it.name == "places_v1.tsv.gz" })
        assertTrue(files.any { it.name == "places_meta.json" })
        val totalBytes = files.sumOf { it.length() }
        assertTrue(totalBytes < 1_048_576L, "地区资产总计 $totalBytes 字节，超过 1 MB 上限")
    }

    @Test
    fun loadsChinaHierarchySpecialDirectCitiesHkMoTwAndOverseas() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = createRepo(dispatcher)
        assertTrue(repo.ensureLoaded())

        // 同时验证普通未压缩流（模拟 APK 中 AAPT 透明解压后的 places_v1.tsv）也能正确解析
        val tsvGz = File(assetDir(), "places_v1.tsv.gz")
        val plainBytes = java.util.zip.GZIPInputStream(FileInputStream(tsvGz)).use { it.readBytes() }
        val plainRepo = PlaceRepository(
            assetOpener = { java.io.ByteArrayInputStream(plainBytes) },
            ioDispatcher = dispatcher,
        )
        assertTrue(plainRepo.ensureLoaded())
        assertEquals("cn:420100", assertNotNull(plainRepo.getById("cn:420100")).id)

        val provinces = repo.chinaProvinces()
        assertEquals(34, provinces.size, "应包含 34 个省级行政区（含港澳台）")

        // 四个直筒子市均可按 ID 直接解析
        for (code in listOf("cn:441900", "cn:442000", "cn:460400", "cn:620200")) {
            val city = assertNotNull(repo.getById(code), "缺少直筒子市：$code")
            assertEquals(TimeZoneSpec.ChinaMainlandUtc8, city.timeZone)
        }

        // 省直辖县级单位（济源/仙桃/潜江/天门/神农架/琼海/石河子等）必须全局 ID 唯一，无重复自引用行
        val rawTsv = java.util.zip.GZIPInputStream(FileInputStream(File(assetDir(), "places_v1.tsv.gz"))).bufferedReader().readLines()
        val ids = rawTsv.drop(1).filter { it.isNotBlank() }.map { it.substringBefore('\t') }
        val dupIds = ids.groupingBy { it }.eachCount().filter { it.value > 1 }
        assertTrue(dupIds.isEmpty(), "地区库存在重复 ID：$dupIds")

        for (kw in listOf("济源", "仙桃", "潜江", "天门", "神农架", "琼海", "石河子")) {
            val hits = repo.search(kw)
            val hitIds = hits.map { it.place.id }
            assertEquals(hitIds.size, hitIds.toSet().size, "搜索「$kw」返回重复 ID：$hitIds")
        }
        assertIs<PlaceLookupResult.Unique>(repo.findUniqueByName("济源市"))

        // 港澳台为固定东八区 OFFSET:28800（不误报大陆夏令时）
        assertEquals(TimeZoneSpec.FixedOffset(8 * 3600), assertNotNull(repo.getById("cn:810000")).timeZone)
        assertEquals(TimeZoneSpec.FixedOffset(8 * 3600), assertNotNull(repo.getById("cn:820000")).timeZone)
        assertEquals(TimeZoneSpec.FixedOffset(8 * 3600), assertNotNull(repo.getById("cn:710100")).timeZone)

        // 海外城市带标准 IANA 时区
        val ny = assertNotNull(repo.getById("gn:5128581"))
        assertEquals(TimeZoneSpec.Iana("America/New_York"), ny.timeZone)
        assertEquals("纽约", ny.name)

        val tokyo = assertNotNull(repo.getById("gn:1850147"))
        assertEquals(TimeZoneSpec.Iana("Asia/Tokyo"), tokyo.timeZone)
        assertEquals("东京", tokyo.name)
    }

    @Test
    fun searchPrioritizesCityLevelSupportsPinyinLegacyAliasesAndDisambiguatesNames() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = createRepo(dispatcher)

        // 搜“武汉”首条必须是武汉市本级，下方再列各区
        val wuhan = repo.search("武汉")
        assertTrue(wuhan.isNotEmpty())
        assertEquals("cn:420100", wuhan.first().place.id)
        assertEquals("武汉市", wuhan.first().place.name)
        assertEquals(PlaceLevel.CITY, wuhan.first().place.level)

        // 拼音与首字母
        val py = repo.search("wuhan")
        assertTrue(py.any { it.place.id == "cn:420100" })
        val ini = repo.search("wh")
        assertTrue(ini.any { it.place.id == "cn:420100" })

        // 1981 年以来旧称（中文）
        val xiangfan = repo.search("襄樊")
        assertTrue(xiangfan.any { it.place.id == "cn:420600" && it.matchedAlias?.contains("襄樊") == true })
        val chongwen = repo.search("崇文")
        assertTrue(chongwen.any { it.place.id == "cn:110101" && it.matchedAlias?.contains("崇文") == true })
        val dayong = repo.search("大庸")
        assertTrue(dayong.any { it.place.id == "cn:430800" && it.matchedAlias?.contains("大庸") == true })

        // 1981 年以来旧称（拼音与首字母，搜 xiangfan 须首条命中襄阳市而非香坊区）
        val xiangfanPy = repo.search("xiangfan")
        assertTrue(xiangfanPy.isNotEmpty())
        assertEquals("cn:420600", xiangfanPy.first().place.id, "搜 xiangfan 首条应命中襄阳市，实际：${xiangfanPy.take(3).map { it.place.name }}")
        assertTrue(xiangfanPy.first().matchedAlias?.contains("襄樊") == true)
        val xiangfanShiPy = repo.search("xiangfanshi")
        assertTrue(xiangfanShiPy.any { it.place.id == "cn:420600" && it.matchedAlias?.contains("襄樊") == true })
        val xiangfanIni = repo.search("xf")
        assertTrue(xiangfanIni.any { it.place.id == "cn:420600" && it.matchedAlias?.contains("襄樊") == true })
        val chongwenPy = repo.search("chongwen")
        assertTrue(chongwenPy.any { it.place.id == "cn:110101" && it.matchedAlias?.contains("崇文") == true })
        val dayongPy = repo.search("dayong")
        assertTrue(dayongPy.any { it.place.id == "cn:430800" && it.matchedAlias?.contains("大庸") == true })
        // 现行区县精确拼音不得被跨市旧称压过（如搜 macheng 首条须为麻城市）
        val machengPy = repo.search("macheng")
        assertTrue(machengPy.isNotEmpty())
        assertEquals("cn:421181", machengPy.first().place.id, "搜 macheng 首条应命中现行麻城市，实际：${machengPy.take(3).map { it.place.name }}")
        // 去后缀核心拼音可精确命中原 ≥3 字带后缀旧称（如东山区 -> dongshan）
        val dongshanPy = repo.search("dongshan")
        assertTrue(dongshanPy.any { it.place.id == "cn:440104" && it.matchedAlias?.contains("东山") == true })

        // 英文海外搜索
        val newYork = repo.search("New York")
        assertTrue(newYork.any { it.place.id == "gn:5128581" })

        // 外部手填 CSV 名称查找：唯一命中 vs 同名歧义
        val unique = repo.findUniqueByName("武汉市")
        assertIs<PlaceLookupResult.Unique>(unique)
        assertEquals("cn:420100", unique.place.id)

        val ambiguous = repo.findUniqueByName("鼓楼区")
        assertIs<PlaceLookupResult.Ambiguous>(ambiguous)
        assertTrue(ambiguous.candidates.size >= 2)
        val disambiguated = repo.findUniqueByName("鼓楼区", "南京市")
        assertIs<PlaceLookupResult.Unique>(disambiguated)
        assertTrue(disambiguated.place.adminPath.contains("南京市"))
    }
}
