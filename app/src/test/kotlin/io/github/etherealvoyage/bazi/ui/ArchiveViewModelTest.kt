package io.github.etherealvoyage.bazi.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import io.github.etherealvoyage.bazi.core.DefaultBaziEngine
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.data.AtomicByteStore
import io.github.etherealvoyage.bazi.data.BirthProfile
import io.github.etherealvoyage.bazi.data.ImportConflictStrategy
import io.github.etherealvoyage.bazi.data.ProfileCsvCodec
import io.github.etherealvoyage.bazi.data.ProfileJsonCodec
import io.github.etherealvoyage.bazi.data.ProfileRepository
import io.github.etherealvoyage.bazi.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ArchiveViewModelTest {

    private lateinit var mainDispatcher: TestDispatcher
    private val stores = mutableListOf<ViewModelStore>()

    @Before
    fun setUp() {
        mainDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        stores.forEach { it.clear() }
        stores.clear()
        Dispatchers.resetMain()
    }

    private class MemStore : AtomicByteStore {
        var bytes: ByteArray? = null
        override fun readBytesOrNull(): ByteArray? = bytes?.copyOf()
        override fun writeBytes(bytes: ByteArray) { this.bytes = bytes.copyOf() }
    }

    private fun <T : ViewModel> register(vm: T, cls: Class<T>): T {
        val store = ViewModelStore()
        stores += store
        val provider = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <M : ViewModel> create(modelClass: Class<M>): M = vm as M
            },
        )
        return provider[cls]
    }

    @Test
    fun searchTagFilterDeleteConfirmAndDualFormatImportWork() = runTest(mainDispatcher) {
        val repo = ProfileRepository(MemStore(), mainDispatcher)
        var seq = 0
        val vm = register(
            ArchiveViewModel(
                profileRepository = repo,
                placeRepository = null,
                ioDispatcher = mainDispatcher,
                nowMsProvider = { 1000L + seq },
                idGenerator = { "id-${++seq}" },
            ),
            ArchiveViewModel::class.java,
        )
        advanceUntilIdle()

        val draftA = InputDraft(
            year = "2000", month = "6", day = "15", hour = "10", minute = "30",
            gender = Gender.MALE, placeMode = PlaceMode.MANUAL_LONGITUDE,
            longitudeText = "116.4", longitudeHemisphere = LongitudeHemisphere.EAST,
        )
        val draftB = draftA.copy(year = "2025", month = "8", day = "8", gender = Gender.FEMALE)

        vm.saveFromDraft(draftA, "张爸", listOf("家人", "重要"), "出生医院记录", saveAsNew = false) {}
        vm.saveFromDraft(draftB, "小女儿", listOf("家人", "儿童"), "夏令时已确认", saveAsNew = false) {}
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.allProfiles.size)

        // 搜索覆盖姓名 / 备注 / 标签
        vm.updateSearchQuery("医院")
        assertEquals(listOf("张爸"), vm.uiState.value.filteredProfiles.map { it.name })
        vm.updateSearchQuery("儿童")
        assertEquals(listOf("小女儿"), vm.uiState.value.filteredProfiles.map { it.name })
        vm.clearFilters()

        // 单层多标签筛选
        vm.toggleTag("家人")
        vm.toggleTag("重要")
        assertEquals(listOf("张爸"), vm.uiState.value.filteredProfiles.map { it.name })
        vm.clearFilters()

        // 删除二次确认：取消不删，确认才删
        val target = vm.uiState.value.allProfiles.first { it.name == "张爸" }
        vm.requestDelete(target)
        assertNotNull(vm.uiState.value.pendingDelete)
        vm.cancelDelete()
        assertNull(vm.uiState.value.pendingDelete)
        assertEquals(2, vm.uiState.value.allProfiles.size)
        vm.requestDelete(target)
        vm.confirmDelete()
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.allProfiles.size)

        // JSON 备份导入冲突：先预览，默认保留本机，再测试覆盖
        val existing = vm.uiState.value.allProfiles.single()
        val conflictBackup = listOf(existing.copy(name = "备份改名版"))
        vm.inspectImportBytes(ProfileJsonCodec.encode(conflictBackup))
        advanceUntilIdle()
        val preview = assertNotNull(vm.uiState.value.pendingImport)
        assertEquals(1, preview.conflictCount)
        vm.confirmImport(ImportConflictStrategy.SKIP_EXISTING)
        advanceUntilIdle()
        assertEquals("小女儿", vm.uiState.value.allProfiles.single().name)

        vm.inspectImportBytes(ProfileJsonCodec.encode(conflictBackup))
        advanceUntilIdle()
        vm.confirmImport(ImportConflictStrategy.OVERWRITE_EXISTING)
        advanceUntilIdle()
        assertEquals("备份改名版", vm.uiState.value.allProfiles.single().name)

        // CSV 无冲突导入 + 坏文件拒绝
        val newCsv = ProfileCsvCodec.encode(
            listOf(
                BirthProfile(
                    id = "csv-new",
                    name = "新导入",
                    gender = Gender.MALE,
                    calendarMode = CalendarMode.SOLAR,
                    year = 1995, month = 5, day = 5, leapMonth = false, hour = 12, minute = 0,
                    placeMode = PlaceMode.MANUAL_LONGITUDE, longitude = BigDecimal("120"),
                    timeZone = TimeZoneSpec.ChinaMainlandUtc8,
                    createdAtEpochMs = 1L, updatedAtEpochMs = 2L,
                ),
            ),
        )
        vm.inspectImportBytes(newCsv)
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingImport)
        assertEquals(2, vm.uiState.value.allProfiles.size)

        vm.inspectImportBytes("{corrupt".toByteArray(Charsets.UTF_8))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.errorMessage?.contains("导入失败") == true)
        assertEquals(2, vm.uiState.value.allProfiles.size)
    }

    @Test
    fun reopeningSavedProfileAfterZiHourRuleChangeRecalculatesWithNewRule() = runTest(mainDispatcher) {
        val settingsRepo = SettingsRepository(MemStore(), mainDispatcher)
        val appVm = register(
            AppViewModel(
                baziEngineProvider = { DefaultBaziEngine() },
                settingsRepository = settingsRepo,
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
            AppViewModel::class.java,
        )
        advanceUntilIdle()

        // 23:30 晚子时出生（东经 120° 避免经度偏差）
        val lateZiProfile = BirthProfile(
            id = "zi-1",
            name = "晚子时测试",
            gender = Gender.MALE,
            calendarMode = CalendarMode.SOLAR,
            year = 2000, month = 3, day = 15, leapMonth = false, hour = 23, minute = 30,
            placeMode = PlaceMode.DIRECT_SOLAR,
            createdAtEpochMs = 1L, updatedAtEpochMs = 1L,
        )

        appVm.updateZiHourRule(ZiHourRule.NEXT_DAY_AT_23)
        advanceUntilIdle()
        appVm.openSavedDraft(lateZiProfile.toInputDraft(), autoSubmit = true)
        advanceUntilIdle()
        val chart23 = assertNotNull(appVm.uiState.value.lastChart)
        assertEquals(ZiHourRule.NEXT_DAY_AT_23, chart23.settings.ziHourRule)

        // 修改全局早晚子时规则为区分早晚子时后重开同一档案，日柱应立即不同
        appVm.updateZiHourRule(ZiHourRule.MIDNIGHT)
        advanceUntilIdle()
        appVm.openSavedDraft(lateZiProfile.toInputDraft(), autoSubmit = true)
        advanceUntilIdle()
        val chartMidnight = assertNotNull(appVm.uiState.value.lastChart)
        assertEquals(ZiHourRule.MIDNIGHT, chartMidnight.settings.ziHourRule)
        assertNotEquals(chart23.calendar.pillars.day, chartMidnight.calendar.pillars.day)
    }

    @Test
    fun saveFromDraftEmitsChartFeedbackForSuccessAndCorruptedFailure() = runTest(mainDispatcher) {
        val okRepo = ProfileRepository(MemStore(), mainDispatcher)
        val okVm = register(
            ArchiveViewModel(okRepo, null, mainDispatcher, nowMsProvider = { 100L }, idGenerator = { "ok-1" }),
            ArchiveViewModel::class.java,
        )
        advanceUntilIdle()

        val draft = InputDraft(
            year = "2000", month = "6", day = "15", hour = "10", minute = "30",
            gender = Gender.MALE, placeMode = PlaceMode.DIRECT_SOLAR,
        )
        okVm.saveFromDraft(draft, "甲", listOf("家人"), "备注", saveAsNew = false) {}
        advanceUntilIdle()
        val firstFeedback = assertNotNull(okVm.uiState.value.chartFeedback)
        assertFalse(firstFeedback.isError)
        assertTrue(firstFeedback.message.contains("已保存"))

        // 手输经度无效时应拒写并发出新的错误反馈，且清除旧反馈 ID 不会误删新反馈
        okVm.saveFromDraft(
            draft.copy(placeMode = PlaceMode.MANUAL_LONGITUDE, longitudeText = ""),
            "乙",
            emptyList(),
            "",
            saveAsNew = false,
        ) {}
        val secondFeedback = assertNotNull(okVm.uiState.value.chartFeedback)
        assertTrue(secondFeedback.isError)
        okVm.clearChartFeedback(firstFeedback.id)
        assertEquals(secondFeedback.id, okVm.uiState.value.chartFeedback?.id)
        okVm.clearChartFeedback(secondFeedback.id)
        assertNull(okVm.uiState.value.chartFeedback)

        // 档案库损坏拒写时也必须发出错误反馈
        val badStore = MemStore().apply { bytes = "{bad json".toByteArray(Charsets.UTF_8) }
        val badRepo = ProfileRepository(badStore, mainDispatcher)
        val badVm = register(
            ArchiveViewModel(badRepo, null, mainDispatcher),
            ArchiveViewModel::class.java,
        )
        advanceUntilIdle()
        badVm.saveFromDraft(draft, "丙", emptyList(), "", saveAsNew = false) {}
        advanceUntilIdle()
        val failFeedback = assertNotNull(badVm.uiState.value.chartFeedback)
        assertTrue(failFeedback.isError)
    }

    @Test
    fun markActiveProfileSavedGuardsAgainstDraftEditsAndProfileSwitch() = runTest(mainDispatcher) {
        val settingsRepo = SettingsRepository(MemStore(), mainDispatcher)
        val appVm = register(
            AppViewModel(
                baziEngineProvider = { DefaultBaziEngine() },
                settingsRepository = settingsRepo,
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
            AppViewModel::class.java,
        )
        advanceUntilIdle()

        val profileA = BirthProfile(
            id = "a-1", name = "甲", gender = Gender.MALE, calendarMode = CalendarMode.SOLAR,
            year = 2000, month = 6, day = 15, leapMonth = false, hour = 10, minute = 30,
            placeMode = PlaceMode.DIRECT_SOLAR, createdAtEpochMs = 1L, updatedAtEpochMs = 1L,
        )
        appVm.openSavedDraft(profileA.toInputDraft(), autoSubmit = true)
        advanceUntilIdle()

        // 上下文未变时正常回写
        val s1 = appVm.uiState.value
        assertTrue(
            appVm.markActiveProfileSaved(
                expectedDraft = s1.draft,
                expectedSubmittedInput = s1.lastSubmittedInput,
                expectedChartMeta = s1.activeChartMeta,
                profileId = "a-saved",
                name = "甲新名",
                tags = listOf("家人"),
                note = "已存",
            ),
        )
        assertEquals("a-saved", appVm.uiState.value.draft.activeProfileId)
        assertEquals("甲新名", appVm.uiState.value.activeChartMeta.name)

        // 用户修改草稿年份后，旧异步回调不得覆盖草稿，但未重排的盘面元数据仍可匹配
        val s2 = appVm.uiState.value
        appVm.updateYear("1999")
        appVm.markActiveProfileSaved(
            expectedDraft = s2.draft,
            expectedSubmittedInput = s2.lastSubmittedInput,
            expectedChartMeta = s2.activeChartMeta,
            profileId = "a-stale",
            name = "旧回调名",
            tags = listOf("旧"),
            note = "旧",
        )
        assertEquals("1999", appVm.uiState.value.draft.year)
        assertEquals("a-saved", appVm.uiState.value.draft.activeProfileId)

        // 用户切换到另一份档案并重排后，旧回调必须整体被拦截返回 false
        val s3 = appVm.uiState.value
        val profileB = profileA.copy(id = "b-1", name = "乙", year = 2001)
        appVm.openSavedDraft(profileB.toInputDraft(), autoSubmit = true)
        advanceUntilIdle()
        assertFalse(
            appVm.markActiveProfileSaved(
                expectedDraft = s3.draft,
                expectedSubmittedInput = s3.lastSubmittedInput,
                expectedChartMeta = s3.activeChartMeta,
                profileId = "stale-id",
                name = "串盘名",
                tags = listOf("错"),
                note = "错",
            ),
        )
        assertEquals("b-1", appVm.uiState.value.draft.activeProfileId)
        assertEquals("乙", appVm.uiState.value.activeChartMeta.name)
    }

    @Test
    fun exportWaitsForPendingLoadAndRejectsFailedOrEmptyArchive() = runTest(mainDispatcher) {
        val seed = BirthProfile(
            id = "seed-1",
            name = "已存档案",
            gender = Gender.FEMALE,
            calendarMode = CalendarMode.SOLAR,
            year = 2000,
            month = 6,
            day = 15,
            leapMonth = false,
            hour = 10,
            minute = 30,
            placeMode = PlaceMode.DIRECT_SOLAR,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
        )
        val seededStore = MemStore().apply { bytes = ProfileJsonCodec.encode(listOf(seed)) }
        val seededVm = register(
            ArchiveViewModel(ProfileRepository(seededStore, mainDispatcher), null, mainDispatcher),
            ArchiveViewModel::class.java,
        )
        // 模拟 Activity 重建后 SAF 回调早于异步初始化完成：不得静默导出空档案
        assertTrue(seededVm.uiState.value.allProfiles.isEmpty())
        val jsonBytes = seededVm.exportJsonBytes()
        assertEquals(listOf(seed), ProfileJsonCodec.decode(jsonBytes))
        val csvText = seededVm.exportCsvBytes().toString(Charsets.UTF_8)
        assertTrue(csvText.contains("已存档案"))

        // 空档案库拒绝导出
        val emptyVm = register(
            ArchiveViewModel(ProfileRepository(MemStore(), mainDispatcher), null, mainDispatcher),
            ArchiveViewModel::class.java,
        )
        val emptyErr = runCatching { emptyVm.exportJsonBytes() }.exceptionOrNull()
        assertTrue(emptyErr is IllegalStateException)

        // 损坏档案库拒绝导出
        val badStore = MemStore().apply { bytes = "{corrupt".toByteArray(Charsets.UTF_8) }
        val badVm = register(
            ArchiveViewModel(ProfileRepository(badStore, mainDispatcher), null, mainDispatcher),
            ArchiveViewModel::class.java,
        )
        val badErr = runCatching { badVm.exportCsvBytes() }.exceptionOrNull()
        assertTrue(badErr is IllegalStateException)
    }

    @Test
    fun saveFromDraftPreservesDstOverrideForManualLongitudeIana() = runTest(mainDispatcher) {
        val repo = ProfileRepository(MemStore(), mainDispatcher)
        val vm = register(
            ArchiveViewModel(repo, null, mainDispatcher, nowMsProvider = { 500L }, idGenerator = { "iana-1" }),
            ArchiveViewModel::class.java,
        )
        advanceUntilIdle()

        val draft = InputDraft(
            name = "纽约手输",
            year = "2024",
            month = "7",
            day = "1",
            hour = "10",
            minute = "0",
            gender = Gender.MALE,
            calendarMode = CalendarMode.SOLAR,
            placeMode = PlaceMode.MANUAL_LONGITUDE,
            longitudeText = "74.006",
            longitudeHemisphere = LongitudeHemisphere.WEST,
            manualTimeZone = TimeZoneSpec.Iana("America/New_York"),
            daylightSaving = true,
            overseasDstChoice = OverseasDstChoice.FORCE_OFF,
        )
        var saved: BirthProfile? = null
        vm.saveFromDraft(draft, "纽约手输", listOf("海外"), "手动回退", saveAsNew = false) { saved = it }
        advanceUntilIdle()

        val result = assertNotNull(saved)
        assertEquals(TimeZoneSpec.Iana("America/New_York"), result.timeZone)
        assertFalse(result.daylightSaving)
        assertEquals(false, result.dstOverride)
    }
}
