package io.github.etherealvoyage.bazi.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import io.github.etherealvoyage.bazi.core.BaziEngine
import io.github.etherealvoyage.bazi.core.DefaultBaziEngine
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalculationOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationRequest
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssueCode
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TermBasis
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.data.AppSettings
import io.github.etherealvoyage.bazi.data.AppearanceMode
import io.github.etherealvoyage.bazi.data.AtomicByteStore
import io.github.etherealvoyage.bazi.data.SettingsLoadState
import io.github.etherealvoyage.bazi.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    private lateinit var mainDispatcher: TestDispatcher
    private val storesToClear = mutableListOf<ViewModelStore>()
    private val latchesToRelease = mutableListOf<CountDownLatch>()
    private val threadsToJoin = mutableListOf<Thread>()

    @Before
    fun setUp() {
        mainDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        latchesToRelease.forEach { it.countDown() }
        latchesToRelease.clear()
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
        threadsToJoin.forEach { thread ->
            thread.join(2_000L)
        }
        threadsToJoin.clear()
        Dispatchers.resetMain()
    }

    private fun spawnBgDispatcher(threadName: String): CoroutineDispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            val thread = Thread(block, threadName)
            synchronized(threadsToJoin) {
                threadsToJoin += thread
            }
            thread.start()
        }
    }

    private fun trackLatch(latch: CountDownLatch): CountDownLatch {
        latchesToRelease += latch
        return latch
    }

    private fun waitUntil(
        description: String,
        timeoutMs: Long = 5_000L,
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (!condition()) {
            if (System.nanoTime() >= deadline) {
                throw AssertionError("等待超时（${timeoutMs}ms）：$description")
            }
            mainDispatcher.scheduler.advanceUntilIdle()
            Thread.yield()
        }
    }

    private fun register(vm: AppViewModel): AppViewModel {
        val store = ViewModelStore()
        val provider = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
            },
        )
        storesToClear += store
        return provider[AppViewModel::class.java]
    }

    private class InMemoryByteStore(
        initialBytes: ByteArray? = null,
        var firstWriteStarted: CountDownLatch? = null,
        var releaseFirstWrite: CountDownLatch? = null,
    ) : AtomicByteStore {
        @Volatile
        var bytes: ByteArray? = initialBytes?.copyOf()
        val writeCount = AtomicInteger(0)

        override fun readBytesOrNull(): ByteArray? = bytes?.copyOf()

        override fun writeBytes(bytes: ByteArray) {
            val myWrite = writeCount.incrementAndGet()
            if (myWrite == 1) {
                firstWriteStarted?.let { started ->
                    started.countDown()
                    releaseFirstWrite?.let { gate ->
                        if (!gate.await(5, TimeUnit.SECONDS)) {
                            throw AssertionError("首次写入释放等待超时")
                        }
                    }
                }
            }
            this.bytes = bytes.copyOf()
        }
    }

    private class GatedStore(
        initialBytes: ByteArray? = null,
    ) : AtomicByteStore {
        var bytes: ByteArray? = initialBytes?.copyOf()
        var writeCount: Int = 0
        var failWriteWith: Throwable? = null
        override fun readBytesOrNull(): ByteArray? = bytes?.copyOf()
        override fun writeBytes(bytes: ByteArray) {
            failWriteWith?.let {
                failWriteWith = null
                throw it
            }
            writeCount++
            this.bytes = bytes.copyOf()
        }
    }

    private class TrackingDispatcher(
        private val delegate: CoroutineDispatcher,
        val tag: String,
    ) : CoroutineDispatcher() {
        var dispatchCount: Int = 0
        val dispatchedTags = CopyOnWriteArrayList<String>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            dispatchedTags += tag
            delegate.dispatch(context, Runnable {
                val previous = currentTag.get()
                currentTag.set(tag)
                try {
                    block.run()
                } finally {
                    currentTag.set(previous)
                }
            })
        }

        companion object {
            val currentTag: ThreadLocal<String?> = ThreadLocal()
        }
    }

    private fun createRepo(
        store: AtomicByteStore = GatedStore(),
        ioDispatcher: CoroutineDispatcher = mainDispatcher,
    ): SettingsRepository = SettingsRepository(store = store, ioDispatcher = ioDispatcher)

    private fun fillValidSolar(
        vm: AppViewModel,
        year: String = "2000",
        month: String = "6",
        day: String = "15",
        hour: String = "10",
        minute: String = "30",
        longitude: String = "116.40",
        gender: Gender = Gender.MALE,
        dst: Boolean = false,
    ) {
        vm.updateCalendarMode(CalendarMode.SOLAR)
        vm.updatePlaceMode(PlaceMode.MANUAL_LONGITUDE)
        vm.updateYear(year)
        vm.updateMonth(month)
        vm.updateDay(day)
        vm.updateHour(hour)
        vm.updateMinute(minute)
        vm.updateLongitude(longitude)
        vm.updateGender(gender)
        vm.updateDaylightSaving(dst)
    }

    private fun TestScope.drainAll() {
        mainDispatcher.scheduler.advanceUntilIdle()
        advanceUntilIdle()
    }

    @Test
    fun coldStartWithoutSubmittedInputDoesNotInstantiateEngine() = runTest(mainDispatcher) {
        var providerCalls = 0
        val repo = createRepo()
        val vm = register(
            AppViewModel(
                baziEngineProvider = {
                    providerCalls++
                    DefaultBaziEngine()
                },
                settingsRepository = repo,
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )

        drainAll()
        assertIs<SettingsLoadState.Ready>(vm.uiState.value.settingsLoadState)
        assertEquals(0, providerCalls)
        assertIs<CalculationState.Idle>(vm.uiState.value.calculationState)
        assertNull(vm.uiState.value.lastChart)
        assertEquals(Screen.MAIN, vm.uiState.value.currentScreen)
        assertEquals(MainTab.INPUT, vm.uiState.value.mainTab)
    }

    @Test
    fun validGregorianLunarAndLeapMonthProduceRealCharts() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val vm = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        // 公历
        fillValidSolar(vm)
        vm.submit()
        drainAll()
        val solarSuccess = assertIs<CalculationState.Success>(vm.uiState.value.calculationState)
        assertEquals(Screen.CHART, vm.uiState.value.currentScreen)
        assertFalse(vm.uiState.value.isDirty)
        assertEquals(CalendarInput.Solar(2000, 6, 15), solarSuccess.chart.time.originalCalendarInput)

        // 真实闰月：2020 年闰四月十五
        vm.openInput()
        vm.updateCalendarMode(CalendarMode.LUNAR)
        vm.updateYear("2020")
        vm.updateMonth("4")
        vm.updateDay("15")
        vm.updateLeapMonth(true)
        vm.updateHour("12")
        vm.updateMinute("0")
        vm.updateLongitude("120")
        vm.submit()
        drainAll()
        val leapSuccess = assertIs<CalculationState.Success>(vm.uiState.value.calculationState)
        val original = assertIs<CalendarInput.Lunar>(leapSuccess.chart.time.originalCalendarInput)
        assertTrue(original.date.leapMonth)
        assertEquals(2020, original.date.year)
        assertEquals(4, original.date.month)
        assertEquals(15, original.date.day)
        assertEquals(Screen.CHART, vm.uiState.value.currentScreen)
    }

    @Test
    fun invalidFormatsAndInvalidDatesReturnChineseErrorsWithoutClearingDraft() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val vm = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        // 空值（默认 SELECT_PLACE 模式报 PLACE 错误；手输经度空值报 LONGITUDE 错误）
        vm.submit()
        drainAll()
        assertTrue(vm.uiState.value.inputFormatErrors.containsKey(InputField.DATE))
        assertTrue(vm.uiState.value.inputFormatErrors.containsKey(InputField.PLACE))

        // 科学计数法、全角数字、非数字
        vm.updatePlaceMode(PlaceMode.MANUAL_LONGITUDE)
        vm.updateYear("１９９８")
        vm.updateMonth("abc")
        vm.updateDay("12")
        vm.updateHour("10")
        vm.updateMinute("0")
        vm.updateLongitude("1e2")
        vm.submit()
        drainAll()
        val errors = vm.uiState.value.inputFormatErrors
        assertTrue(errors.containsKey(InputField.DATE))
        assertTrue(errors.containsKey(InputField.MONTH))
        assertTrue(errors.containsKey(InputField.LONGITUDE))
        // 草稿不被清空
        assertEquals("１９９８", vm.uiState.value.draft.year)
        assertEquals("1e2", vm.uiState.value.draft.longitudeText)

        // 不存在的闰月：2021 闰四月
        vm.updateCalendarMode(CalendarMode.LUNAR)
        vm.updateYear("2021")
        vm.updateMonth("4")
        vm.updateDay("10")
        vm.updateLeapMonth(true)
        vm.updateLongitude("120")
        vm.submit()
        drainAll()
        val noLeap = assertIs<CalculationState.Invalid>(vm.uiState.value.calculationState)
        assertTrue(noLeap.issues.any { it.code == InputIssueCode.LEAP_MONTH_DOES_NOT_EXIST })
        assertEquals("2021", vm.uiState.value.draft.year)
        assertTrue(vm.uiState.value.draft.leapMonth)

        // 动态定位 2023 年内的 29 天农历小月，校验输入 30 日会被拒绝。
        val smallMonth = (1..12).first { month ->
            realEngine.calculate(
                CalculationRequest(
                    input = BirthInput(
                        date = CalendarInput.Lunar(io.github.etherealvoyage.bazi.core.model.LunarDate(2023, month, 30, false)),
                        hour = 12,
                        minute = 0,
                        gender = Gender.MALE,
                        place = PlaceInput.DirectSolar,
                        daylightSaving = false,
                    ),
                    resolvedCountyLongitude = null,
                    settings = io.github.etherealvoyage.bazi.core.model.CalculationSettings(),
                ),
            ) is CalculationOutcome.Invalid
        }
        vm.updateYear("2023")
        vm.updateMonth(smallMonth.toString())
        vm.updateDay("30")
        vm.updateLeapMonth(false)
        vm.submit()
        drainAll()
        val invalidDay = assertIs<CalculationState.Invalid>(vm.uiState.value.calculationState)
        assertTrue(invalidDay.issues.any { it.code == InputIssueCode.INVALID_DAY })
        assertEquals("30", vm.uiState.value.draft.day)

        // 超出支持范围：1599-12-31 与 2201-01-01
        fillValidSolar(vm, year = "1599", month = "12", day = "31")
        vm.submit()
        drainAll()
        assertTrue(
            assertIs<CalculationState.Invalid>(vm.uiState.value.calculationState)
                .issues.any { it.code == InputIssueCode.DATE_OUT_OF_RANGE },
        )
        assertEquals("1599", vm.uiState.value.draft.year)

        fillValidSolar(vm, year = "2201", month = "1", day = "1")
        vm.submit()
        drainAll()
        assertTrue(
            assertIs<CalculationState.Invalid>(vm.uiState.value.calculationState)
                .issues.any { it.code == InputIssueCode.DATE_OUT_OF_RANGE },
        )
        assertEquals("2201", vm.uiState.value.draft.year)
    }

    @Test
    fun manualLongitudeBoundariesAndDirectSolarMode() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val vm = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        // 负经度与精确边界值 0 / 180 / -180
        for (lon in listOf("-74.0060", "0", "180", "-180")) {
            fillValidSolar(vm, longitude = lon)
            vm.submit()
            drainAll()
            val ok = assertIs<CalculationState.Success>(vm.uiState.value.calculationState)
            val place = assertIs<PlaceInput.ManualLongitude>(ok.chart.input.original.place)
            assertEquals(0, BigDecimal(lon).compareTo(place.decimalDegrees))
            assertEquals(TermBasis.LOCAL_TRUE_SOLAR, ok.chart.time.termBasis)
            assertNotNull(ok.chart.time.standardTime)
        }

        // 越界经度
        for (badLon in listOf("180.01", "-180.01")) {
            fillValidSolar(vm, longitude = badLon)
            vm.submit()
            drainAll()
            val invalid = assertIs<CalculationState.Invalid>(vm.uiState.value.calculationState)
            assertTrue(invalid.issues.any { it.code == InputIssueCode.LONGITUDE_OUT_OF_RANGE })
        }

        // DirectSolar 禁用夏令时，standardTime 为空，termBasis 为 DIRECT_INPUT
        fillValidSolar(vm, year = "1988", month = "6", day = "15", dst = true)
        vm.updatePlaceMode(PlaceMode.DIRECT_SOLAR)
        assertFalse(vm.uiState.value.draft.daylightSaving)
        vm.updateDaylightSaving(true)
        assertFalse(vm.uiState.value.draft.daylightSaving)
        vm.submit()
        drainAll()
        val direct = assertIs<CalculationState.Success>(vm.uiState.value.calculationState)
        assertNull(direct.chart.time.standardTime)
        assertEquals(TermBasis.DIRECT_INPUT, direct.chart.time.termBasis)
        assertFalse(direct.chart.time.dstApplied)
    }

    @Test
    fun editingAnyFieldSetsDirtyAndRevertingClearsDirty() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val vm = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        fillValidSolar(vm, longitude = "116.40", dst = false)
        vm.submit()
        drainAll()
        val chart = assertNotNull(vm.uiState.value.lastChart)
        assertFalse(vm.uiState.value.isDirty)

        // BigDecimal 等值（116.4 vs 116.40）不算脏修改
        vm.updateLongitude("116.4")
        assertFalse(vm.uiState.value.isDirty)
        vm.updateLongitude("116.40")
        assertFalse(vm.uiState.value.isDirty)

        val mutations: List<Pair<() -> Unit, () -> Unit>> = listOf(
            { vm.updateYear("2001") } to { vm.updateYear("2000") },
            { vm.updateMonth("7") } to { vm.updateMonth("6") },
            { vm.updateDay("16") } to { vm.updateDay("15") },
            { vm.updateHour("11") } to { vm.updateHour("10") },
            { vm.updateMinute("31") } to { vm.updateMinute("30") },
            { vm.updateGender(Gender.FEMALE) } to { vm.updateGender(Gender.MALE) },
            { vm.updateCalendarMode(CalendarMode.LUNAR) } to { vm.updateCalendarMode(CalendarMode.SOLAR) },
            { vm.updatePlaceMode(PlaceMode.DIRECT_SOLAR) } to { vm.updatePlaceMode(PlaceMode.MANUAL_LONGITUDE) },
            { vm.updateLongitude("117.0") } to { vm.updateLongitude("116.40") },
            { vm.updateDaylightSaving(true) } to { vm.updateDaylightSaving(false) },
        )
        for ((mutate, revert) in mutations) {
            mutate()
            assertTrue(vm.uiState.value.isDirty)
            assertEquals(chart, vm.uiState.value.lastChart)
            revert()
            assertFalse(vm.uiState.value.isDirty)
        }

        // 农历闰月开关同样触发脏标记
        vm.updateCalendarMode(CalendarMode.LUNAR)
        vm.updateYear("2020")
        vm.updateMonth("4")
        vm.updateDay("15")
        vm.updateLeapMonth(true)
        vm.submit()
        drainAll()
        assertFalse(vm.uiState.value.isDirty)
        vm.updateLeapMonth(false)
        assertTrue(vm.uiState.value.isDirty)
        vm.updateLeapMonth(true)
        assertFalse(vm.uiState.value.isDirty)
    }

    @Test
    fun settingsLoadingAndFailedGateCalculations() = runTest(mainDispatcher) {
        var engineCalls = 0
        val loadingRepo = createRepo(store = GatedStore())
        val savedHandle = SavedStateHandle(
            mapOf(
                "has_submitted" to true,
                "submitted_calendar_mode" to "SOLAR",
                "submitted_year" to 2000,
                "submitted_month" to 6,
                "submitted_day" to 15,
                "submitted_leap_month" to false,
                "submitted_hour" to 10,
                "submitted_minute" to 30,
                "submitted_gender" to "MALE",
                "submitted_place_mode" to "MANUAL_LONGITUDE",
                "submitted_longitude" to "116.40",
                "submitted_dst" to false,
                "screen" to "CHART",
            ),
        )
        val vmLoading = register(
            AppViewModel(
                baziEngineProvider = {
                    engineCalls++
                    DefaultBaziEngine()
                },
                settingsRepository = loadingRepo,
                savedStateHandle = savedHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        // 未 advance 前仍处于 Loading，主动 submit 不得执行计算。
        assertIs<SettingsLoadState.Loading>(vmLoading.uiState.value.settingsLoadState)
        fillValidSolar(vmLoading)
        vmLoading.submit()
        assertEquals(0, engineCalls)

        // 读取失败后绝不以默认设置静默计算。
        val failedStore = GatedStore(initialBytes = "{corrupt".toByteArray(Charsets.UTF_8))
        var failedEngineCalls = 0
        val vmFailed = register(
            AppViewModel(
                baziEngineProvider = {
                    failedEngineCalls++
                    DefaultBaziEngine()
                },
                settingsRepository = createRepo(store = failedStore),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()
        assertIs<SettingsLoadState.Failed>(vmFailed.uiState.value.settingsLoadState)
        fillValidSolar(vmFailed)
        vmFailed.submit()
        drainAll()
        assertEquals(0, failedEngineCalls)
        assertNull(vmFailed.uiState.value.lastChart)
    }

    @Test
    fun staleCalculationResultIsIgnoredWhenNewerRequestWins() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val firstStarted = CountDownLatch(1)
        val releaseFirst = trackLatch(CountDownLatch(1))
        val firstFinished = CountDownLatch(1)
        val callIndex = AtomicInteger(0)
        val engine = object : BaziEngine {
            override fun calculate(request: CalculationRequest): CalculationOutcome {
                val myCall = callIndex.incrementAndGet()
                val outcome = realEngine.calculate(request)
                if (myCall == 1) {
                    firstStarted.countDown()
                    try {
                        if (!releaseFirst.await(5, TimeUnit.SECONDS)) {
                            throw AssertionError("慢请求释放等待超时")
                        }
                    } finally {
                        firstFinished.countDown()
                    }
                }
                return outcome
            }
        }
        val bgThreadDispatcher = TrackingDispatcher(
            delegate = spawnBgDispatcher("bazi-test-bg"),
            tag = "BG",
        )
        val vm = register(
            AppViewModel(
                baziEngineProvider = { engine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = bgThreadDispatcher,
            ),
        )
        drainAll()

        try {
            fillValidSolar(vm, year = "2000", month = "6", day = "15")
            vm.submit()
            mainDispatcher.scheduler.runCurrent()
            assertTrue(firstStarted.await(5, TimeUnit.SECONDS), "第一个慢请求未能启动")

            // 在第一个慢请求返回前发起新请求
            fillValidSolar(vm, year = "2002", month = "1", day = "1")
            vm.submit()
            waitUntil("第二个新请求返回结果") { vm.uiState.value.lastChart != null }
            val newerChart = assertNotNull(vm.uiState.value.lastChart)
            assertEquals(CalendarInput.Solar(2002, 1, 1), newerChart.time.originalCalendarInput)

            // 放行迟到的第一个请求并确认其线程完全退出后再校验状态，避免假阳性竞态。
            releaseFirst.countDown()
            assertTrue(firstFinished.await(5, TimeUnit.SECONDS), "第一个慢请求未能结束")
            drainAll()
            assertEquals(CalendarInput.Solar(2002, 1, 1), vm.uiState.value.lastChart?.time?.originalCalendarInput)
        } finally {
            releaseFirst.countDown()
        }
    }

    @Test
    fun rapidSettingsToggleCoalescesAndAppearanceOnlyDoesNotRecalculate() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val engineCalls = AtomicInteger(0)
        val engine = object : BaziEngine {
            override fun calculate(request: CalculationRequest): CalculationOutcome {
                engineCalls.incrementAndGet()
                return realEngine.calculate(request)
            }
        }
        val store = GatedStore()
        val vm = register(
            AppViewModel(
                baziEngineProvider = { engine },
                settingsRepository = createRepo(store = store),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        fillValidSolar(vm)
        vm.submit()
        drainAll()
        val callsAfterSubmit = engineCalls.get()
        assertEquals(ZiHourRule.NEXT_DAY_AT_23, vm.uiState.value.lastChart?.settings?.ziHourRule)
        assertEquals(FortuneStartMethod.TRADITIONAL_SECONDS, vm.uiState.value.lastChart?.settings?.fortuneStartMethod)

        // 仅改外观模式：落盘成功且绝不触发计算
        vm.updateAppearanceMode(AppearanceMode.DARK)
        drainAll()
        assertEquals(AppearanceMode.DARK, vm.uiState.value.appearanceMode)
        assertEquals(callsAfterSubmit, engineCalls.get())
        assertEquals(1, store.writeCount)

        // 同步队列内快速连续切换 A -> B -> A，合并后应无多余落盘与重算。
        vm.updateZiHourRule(ZiHourRule.MIDNIGHT)
        vm.updateZiHourRule(ZiHourRule.NEXT_DAY_AT_23)
        drainAll()
        assertEquals(1, store.writeCount)
        assertEquals(callsAfterSubmit, engineCalls.get())
        val chartAfterToggle = assertNotNull(vm.uiState.value.lastChart)
        assertEquals(ZiHourRule.NEXT_DAY_AT_23, chartAfterToggle.settings.ziHourRule)
        assertEquals(FortuneStartMethod.TRADITIONAL_SECONDS, chartAfterToggle.settings.fortuneStartMethod)
        assertEquals(AppearanceMode.DARK, vm.uiState.value.appearanceMode)

        // 在首次写入挂起期间执行 MIDNIGHT -> NEXT_DAY_AT_23 切换，合并后磁盘最终值必须匹配最新选择。
        val writeStarted = CountDownLatch(1)
        val releaseWrite = trackLatch(CountDownLatch(1))
        val gatedStore = InMemoryByteStore(firstWriteStarted = writeStarted, releaseFirstWrite = releaseWrite)
        val ioDispatcher = spawnBgDispatcher("bazi-test-io")
        val vmInFlight = register(
            AppViewModel(
                baziEngineProvider = { engine },
                settingsRepository = createRepo(store = gatedStore, ioDispatcher = ioDispatcher),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        try {
            waitUntil("设置读取完成") { vmInFlight.uiState.value.settingsLoadState is SettingsLoadState.Ready }
            fillValidSolar(vmInFlight)
            vmInFlight.submit()
            drainAll()

            vmInFlight.updateZiHourRule(ZiHourRule.MIDNIGHT)
            mainDispatcher.scheduler.runCurrent()
            assertTrue(writeStarted.await(5, TimeUnit.SECONDS), "首次写入未能启动")
            // 写入 MIDNIGHT 尚未完成时，快速改选回 NEXT_DAY_AT_23
            vmInFlight.updateZiHourRule(ZiHourRule.NEXT_DAY_AT_23)
            releaseWrite.countDown()

            waitUntil("合并后的设置写入及重算完成") {
                !vmInFlight.uiState.value.settingsSaving &&
                    vmInFlight.uiState.value.calculationState !is CalculationState.Loading &&
                    vmInFlight.uiState.value.lastChart?.settings?.ziHourRule == ZiHourRule.NEXT_DAY_AT_23
            }
            val finalChart = assertNotNull(vmInFlight.uiState.value.lastChart)
            assertEquals(ZiHourRule.NEXT_DAY_AT_23, finalChart.settings.ziHourRule)
            assertEquals(FortuneStartMethod.TRADITIONAL_SECONDS, finalChart.settings.fortuneStartMethod)
            assertEquals(
                ZiHourRule.NEXT_DAY_AT_23,
                io.github.etherealvoyage.bazi.data.SettingsCodec.decode(assertNotNull(gatedStore.bytes)).ziHourRule,
            )
        } finally {
            releaseWrite.countDown()
        }
    }

    @Test
    fun settingsChangeDuringInFlightFirstSubmitUsesLatestSettings() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val firstStarted = CountDownLatch(1)
        val releaseFirst = trackLatch(CountDownLatch(1))
        val firstFinished = CountDownLatch(1)
        val callIndex = AtomicInteger(0)
        val engine = object : BaziEngine {
            override fun calculate(request: CalculationRequest): CalculationOutcome {
                val myCall = callIndex.incrementAndGet()
                val outcome = realEngine.calculate(request)
                if (myCall == 1) {
                    firstStarted.countDown()
                    try {
                        if (!releaseFirst.await(5, TimeUnit.SECONDS)) {
                            throw AssertionError("首次提交释放等待超时")
                        }
                    } finally {
                        firstFinished.countDown()
                    }
                }
                return outcome
            }
        }
        val bgDispatcher = spawnBgDispatcher("bazi-test-inflight")
        val vm = register(
            AppViewModel(
                baziEngineProvider = { engine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = bgDispatcher,
            ),
        )
        drainAll()

        try {
            fillValidSolar(vm)
            vm.submit()
            mainDispatcher.scheduler.runCurrent()
            assertTrue(firstStarted.await(5, TimeUnit.SECONDS), "首次提交计算未能启动")

            // 用户切到设置页修改子时规则后，重启的计算不得把用户强行拉出设置页。
            vm.openSettings()
            vm.updateZiHourRule(ZiHourRule.MIDNIGHT)
            mainDispatcher.scheduler.advanceUntilIdle()
            releaseFirst.countDown()
            assertTrue(firstFinished.await(5, TimeUnit.SECONDS), "旧首次计算未能退出")
            waitUntil("使用新设置的首次提交完成") {
                vm.uiState.value.lastChart != null &&
                    vm.uiState.value.calculationState !is CalculationState.Loading
            }
            assertEquals(ZiHourRule.MIDNIGHT, vm.uiState.value.lastChart?.settings?.ziHourRule)
            assertEquals(Screen.SETTINGS, vm.uiState.value.currentScreen)
        } finally {
            releaseFirst.countDown()
        }
    }

    @Test
    fun settingsChangeDuringInFlightSecondSubmitRecalculatesLatestRequest() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val secondStarted = CountDownLatch(1)
        val releaseSecond = trackLatch(CountDownLatch(1))
        val secondFinished = CountDownLatch(1)
        val callIndex = AtomicInteger(0)
        val engine = object : BaziEngine {
            override fun calculate(request: CalculationRequest): CalculationOutcome {
                val myCall = callIndex.incrementAndGet()
                val outcome = realEngine.calculate(request)
                if (myCall == 2) {
                    secondStarted.countDown()
                    try {
                        if (!releaseSecond.await(5, TimeUnit.SECONDS)) {
                            throw AssertionError("二次提交释放等待超时")
                        }
                    } finally {
                        secondFinished.countDown()
                    }
                }
                return outcome
            }
        }
        val bgDispatcher = spawnBgDispatcher("bazi-test-second-inflight")
        val vm = register(
            AppViewModel(
                baziEngineProvider = { engine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = bgDispatcher,
            ),
        )
        drainAll()

        try {
            // 先完成第 1 次提交（2000-06-15），使 lastSubmittedInput 非空
            fillValidSolar(vm, year = "2000", month = "6", day = "15")
            vm.submit()
            waitUntil("第一次提交完成") { vm.uiState.value.lastChart != null && vm.uiState.value.calculationState !is CalculationState.Loading }
            assertEquals(CalendarInput.Solar(2000, 6, 15), vm.uiState.value.lastChart?.time?.originalCalendarInput)

            // 发起第 2 次慢提交（2001-09-09），在飞期间切换子时规则
            vm.openInput()
            fillValidSolar(vm, year = "2001", month = "9", day = "9")
            vm.submit()
            mainDispatcher.scheduler.runCurrent()
            assertTrue(secondStarted.await(5, TimeUnit.SECONDS), "第二次提交计算未能启动")

            vm.openSettings()
            vm.updateZiHourRule(ZiHourRule.MIDNIGHT)
            mainDispatcher.scheduler.advanceUntilIdle()
            releaseSecond.countDown()
            assertTrue(secondFinished.await(5, TimeUnit.SECONDS), "旧二次计算未能退出")
            waitUntil("使用新设置的二次提交完成") {
                vm.uiState.value.calculationState !is CalculationState.Loading &&
                    vm.uiState.value.lastChart?.settings?.ziHourRule == ZiHourRule.MIDNIGHT
            }
            // 必须重算最新的 2001-09-09 请求，而非旧的 2000-06-15
            assertEquals(CalendarInput.Solar(2001, 9, 9), vm.uiState.value.lastChart?.time?.originalCalendarInput)
            assertEquals(ZiHourRule.MIDNIGHT, vm.uiState.value.lastChart?.settings?.ziHourRule)
        } finally {
            releaseSecond.countDown()
        }
    }

    @Test
    fun cancellationDoesNotProduceErrorAndRuntimeExceptionMapsToGenericFailure() = runTest(mainDispatcher) {
        var nextError: Throwable? = CancellationException("cancelled")
        var reportedError: Throwable? = null
        val engine = object : BaziEngine {
            override fun calculate(request: CalculationRequest): CalculationOutcome {
                nextError?.let { throw it }
                return DefaultBaziEngine().calculate(request)
            }
        }
        val vm = register(
            AppViewModel(
                baziEngineProvider = { engine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
                onCalculationError = { reportedError = it },
            ),
        )
        drainAll()

        fillValidSolar(vm)
        vm.submit()
        drainAll()
        assertFalse(vm.uiState.value.calculationState is CalculationState.Error)
        assertNull(reportedError)

        val boom = RuntimeException("unexpected internal error")
        nextError = boom
        vm.submit()
        drainAll()
        val errorState = assertIs<CalculationState.Error>(vm.uiState.value.calculationState)
        assertEquals("计算失败", errorState.message)
        // kotlinx.coroutines 在调试模式下跨 withContext 恢复异常时会包装/复制同消息异常并保留原始 cause。
        val reported = assertIs<RuntimeException>(reportedError)
        assertEquals("unexpected internal error", reported.message)
        assertTrue(reported === boom || reported.cause === boom)
    }

    @Test
    fun loadMoreFortunesPreservesDirtyDraftSelectionAndRunsOnBackgroundDispatcher() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val observedTags = CopyOnWriteArrayList<String?>()
        val trackingDispatcher = TrackingDispatcher(mainDispatcher, tag = "CALC_BG")
        val engine = object : BaziEngine {
            override fun calculate(request: CalculationRequest): CalculationOutcome {
                observedTags += TrackingDispatcher.currentTag.get()
                return realEngine.calculate(request)
            }
        }
        val vm = register(
            AppViewModel(
                baziEngineProvider = { engine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = trackingDispatcher,
            ),
        )
        drainAll()

        fillValidSolar(vm, year = "1980", month = "5", day = "10")
        vm.submit()
        drainAll()
        assertEquals(Screen.CHART, vm.uiState.value.currentScreen)
        assertEquals(9, vm.uiState.value.fortunesThroughIndex)
        val firstLuck = assertNotNull(vm.uiState.value.lastChart?.luck)
        assertTrue(firstLuck.hasMore)

        // 选中“起运前”（-1），再修改草稿使盘面进入脏状态
        vm.selectLuckStep(LUCK_BEFORE_START_INDEX)
        vm.updateYear("1999")
        assertTrue(vm.uiState.value.isDirty)
        assertEquals("1999", vm.uiState.value.draft.year)

        vm.openChart()
        vm.loadMoreFortunes()
        drainAll()
        assertEquals(Screen.CHART, vm.uiState.value.currentScreen)
        assertEquals(19, vm.uiState.value.fortunesThroughIndex)
        assertEquals(LUCK_BEFORE_START_INDEX, vm.uiState.value.selectedLuckIndex)
        assertTrue(vm.uiState.value.isDirty)
        assertEquals("1999", vm.uiState.value.draft.year)
        assertEquals(CalendarInput.Solar(1980, 5, 10), vm.uiState.value.lastChart?.time?.originalCalendarInput)
        assertTrue(observedTags.isNotEmpty())
        assertTrue(observedTags.all { it == "CALC_BG" }, "计算必须在后台 dispatcher 执行，实际：$observedTags")
    }

    @Test
    fun selectedLuckIndexClampsWhenNewChartHasFewerDecades() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val vm = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        // 1980 年出生 -> 延长大运到 19 并选中第 12 步
        fillValidSolar(vm, year = "1980", month = "5", day = "10")
        vm.submit()
        drainAll()
        vm.loadMoreFortunes()
        drainAll()
        assertTrue(assertNotNull(vm.uiState.value.lastChart?.luck).decades.size > 11)
        vm.selectLuckStep(11)
        assertEquals(11, vm.uiState.value.selectedLuckIndex)

        // 改为 2180 年出生：大运受 2200 年范围限制步数少于 11；且 2180 > 当前年 2026，自动回退到起运前(-1)
        val savedHandle = SavedStateHandle(
            mapOf(
                "has_submitted" to true,
                "submitted_calendar_mode" to "SOLAR",
                "submitted_year" to 2180,
                "submitted_month" to 5,
                "submitted_day" to 10,
                "submitted_leap_month" to false,
                "submitted_hour" to 10,
                "submitted_minute" to 30,
                "submitted_gender" to "MALE",
                "submitted_place_mode" to "MANUAL_LONGITUDE",
                "submitted_longitude" to "116.40",
                "submitted_dst" to false,
                "screen" to "CHART",
                "fortunes_through" to 19,
                "selected_luck" to 11,
            ),
        )
        val vmRestored = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = savedHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()
        val decades = assertNotNull(vmRestored.uiState.value.lastChart?.luck).decades
        assertTrue(decades.size <= 11)
        assertEquals(LUCK_BEFORE_START_INDEX, vmRestored.uiState.value.selectedLuckIndex)
    }

    @Test
    fun savedStateHandleRestoresSubmittedChartSeparatelyFromDirtyDraft() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val sharedHandle = SavedStateHandle()
        val repo1 = createRepo()
        val vm1 = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = repo1,
                savedStateHandle = sharedHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        fillValidSolar(vm1, year = "1985", month = "3", day = "15", longitude = "116.40")
        vm1.submit()
        drainAll()
        vm1.loadMoreFortunes()
        drainAll()
        vm1.selectLuckStep(4)
        vm1.updateYear("1999")
        assertTrue(vm1.uiState.value.isDirty)

        // 确认 SavedStateHandle 中不包含 ChartResult 实例
        for (key in sharedHandle.keys()) {
            assertFalse(sharedHandle.get<Any?>(key) is ChartResult, "SavedStateHandle 不得存 ChartResult：$key")
        }

        // 模拟进程回收后用同一份 SavedStateHandle 重建 ViewModel
        var engineCalls = 0
        val repo2 = createRepo()
        val vm2 = register(
            AppViewModel(
                baziEngineProvider = {
                    engineCalls++
                    realEngine
                },
                settingsRepository = repo2,
                savedStateHandle = sharedHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        // 设置未就绪前不得计算
        assertIs<SettingsLoadState.Loading>(vm2.uiState.value.settingsLoadState)
        assertEquals(0, engineCalls)

        drainAll()
        assertEquals(1, engineCalls)
        assertEquals(Screen.CHART, vm2.uiState.value.currentScreen)
        assertEquals(19, vm2.uiState.value.fortunesThroughIndex)
        assertEquals(4, vm2.uiState.value.selectedLuckIndex)
        assertTrue(vm2.uiState.value.isDirty)
        assertEquals("1999", vm2.uiState.value.draft.year)
        // 重算的只能是 lastSubmittedInput（1985-03-15），不能是脏草稿（1999）
        assertEquals(CalendarInput.Solar(1985, 3, 15), vm2.uiState.value.lastChart?.time?.originalCalendarInput)
    }

    @Test
    fun fillCurrentTimeAndAutoSelectCurrentYearDecadeAndOverseasPlace() = runTest(mainDispatcher) {
        val fixedNow = java.time.LocalDateTime.of(2026, 12, 29, 15, 30)
        val vm = register(
            AppViewModel(
                baziEngineProvider = { DefaultBaziEngine() },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
                nowProvider = { fixedNow },
            ),
        )
        drainAll()

        // 默认模式为选择地区
        assertEquals(PlaceMode.SELECT_PLACE, vm.uiState.value.draft.placeMode)
        vm.fillCurrentTime()
        assertEquals("2026", vm.uiState.value.draft.year)
        assertEquals("12", vm.uiState.value.draft.month)
        assertEquals("29", vm.uiState.value.draft.day)
        assertEquals("15", vm.uiState.value.draft.hour)
        assertEquals("30", vm.uiState.value.draft.minute)

        // 选定 2000 出生并提交：自动定位到 2026 年所在大运而非第 0 步
        vm.updateYear("2000")
        vm.updateMonth("6")
        vm.updateDay("15")
        vm.updateHour("10")
        vm.updateMinute("30")
        vm.selectPlace(
            io.github.etherealvoyage.bazi.data.PlaceRecord(
                id = "gn:5128581",
                level = io.github.etherealvoyage.bazi.data.PlaceLevel.OVERSEAS_CITY,
                parentId = "cc:US",
                countryCode = "US",
                name = "纽约",
                englishName = "New York",
                adminPath = "美国/New York/纽约",
                pinyin = "",
                initials = "",
                aliases = emptyList(),
                longitude = BigDecimal("-74.0060"),
                timeZone = io.github.etherealvoyage.bazi.core.model.TimeZoneSpec.Iana("America/New_York"),
                population = 8804190,
            ),
        )
        vm.submit()
        drainAll()
        val chart = assertNotNull(vm.uiState.value.lastChart)
        assertEquals(TermBasis.UTC8_ASTRONOMICAL_TERM, chart.time.termBasis)
        assertEquals("America/New_York", chart.time.timeZoneId)
        assertTrue(chart.time.dstApplied) // 2000-06-15 纽约夏令时自动扣减
        assertEquals("纽约", vm.uiState.value.activeChartMeta.placeDisplay)
        val selectedDecade = chart.luck!!.decades[vm.uiState.value.selectedLuckIndex]
        assertTrue(selectedDecade.years.any { it.year == 2026 }, "应自动定位到包含 2026 年的大运，实际：${selectedDecade.years.map { it.year }}")

        // 东西经切换片 + 纯数字键盘正数
        vm.openInput()
        vm.updatePlaceMode(PlaceMode.MANUAL_LONGITUDE)
        vm.updateLongitudeHemisphere(LongitudeHemisphere.WEST)
        vm.updateLongitude("74.0060")
        vm.submit()
        drainAll()
        val westPlace = assertIs<PlaceInput.ManualLongitude>(vm.uiState.value.lastChart!!.input.original.place)
        assertEquals(0, BigDecimal("-74.0060").compareTo(westPlace.decimalDegrees))
    }

    @Test
    fun savedStateHandleWithDraftOnlyDoesNotAutoCalculate() = runTest(mainDispatcher) {
        val draftOnlyHandle = SavedStateHandle()
        val vm1 = register(
            AppViewModel(
                baziEngineProvider = { DefaultBaziEngine() },
                settingsRepository = createRepo(),
                savedStateHandle = draftOnlyHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()
        fillValidSolar(vm1, year = "2000", month = "6", day = "15")

        var engineCalls = 0
        val vm2 = register(
            AppViewModel(
                baziEngineProvider = {
                    engineCalls++
                    DefaultBaziEngine()
                },
                settingsRepository = createRepo(),
                savedStateHandle = draftOnlyHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()
        assertEquals(0, engineCalls)
        assertNull(vm2.uiState.value.lastChart)
        assertEquals("2000", vm2.uiState.value.draft.year)
        assertEquals(Screen.MAIN, vm2.uiState.value.currentScreen)
        assertEquals(MainTab.INPUT, vm2.uiState.value.mainTab)
    }

    @Test
    fun navigationReturnsToOriginTabForChartAndSettings() = runTest(mainDispatcher) {
        val realEngine = DefaultBaziEngine()
        val sharedHandle = SavedStateHandle()
        val vm = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = sharedHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        // 1. 档案 -> 设置 -> 返回必须回到档案
        vm.selectMainTab(MainTab.ARCHIVE)
        vm.openSettings()
        assertEquals(Screen.SETTINGS, vm.uiState.value.currentScreen)
        vm.closeSettings()
        assertEquals(Screen.MAIN, vm.uiState.value.currentScreen)
        assertEquals(MainTab.ARCHIVE, vm.uiState.value.mainTab)

        // 2. 排盘 -> 设置 -> 返回必须回到排盘
        vm.selectMainTab(MainTab.INPUT)
        vm.openSettings()
        vm.closeSettings()
        assertEquals(Screen.MAIN, vm.uiState.value.currentScreen)
        assertEquals(MainTab.INPUT, vm.uiState.value.mainTab)

        // 3. 档案点开命盘 -> 返回回档案；点右上角修改(openInput)去排盘
        vm.selectMainTab(MainTab.ARCHIVE)
        val draft = InputDraft(
            name = "测试命例",
            year = "2000",
            month = "6",
            day = "15",
            hour = "10",
            minute = "30",
            gender = Gender.MALE,
            calendarMode = CalendarMode.SOLAR,
            placeMode = PlaceMode.MANUAL_LONGITUDE,
            longitudeText = "116.40",
        )
        vm.openSavedDraft(draft, autoSubmit = true)
        drainAll()
        assertEquals(Screen.CHART, vm.uiState.value.currentScreen)
        assertEquals(MainTab.ARCHIVE, vm.uiState.value.mainTab)

        vm.closeChart()
        assertEquals(Screen.MAIN, vm.uiState.value.currentScreen)
        assertEquals(MainTab.ARCHIVE, vm.uiState.value.mainTab)

        // 进程重建后仍记得来源 Tab 为档案
        vm.openSavedDraft(draft, autoSubmit = true)
        drainAll()
        val vmRestored = register(
            AppViewModel(
                baziEngineProvider = { realEngine },
                settingsRepository = createRepo(),
                savedStateHandle = sharedHandle,
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()
        vmRestored.closeChart()
        assertEquals(Screen.MAIN, vmRestored.uiState.value.currentScreen)
        assertEquals(MainTab.ARCHIVE, vmRestored.uiState.value.mainTab)

        // 右上角「修改」显式切至排盘编辑
        vm.openInput()
        assertEquals(Screen.MAIN, vm.uiState.value.currentScreen)
        assertEquals(MainTab.INPUT, vm.uiState.value.mainTab)

        // 4. 从档案自动打开格式无效的档案 -> 必须回落到排盘输入页以展示错误
        vm.selectMainTab(MainTab.ARCHIVE)
        vm.openSavedDraft(draft.copy(year = "abc"), autoSubmit = true)
        drainAll()
        assertEquals(Screen.MAIN, vm.uiState.value.currentScreen)
        assertEquals(MainTab.INPUT, vm.uiState.value.mainTab)
        assertTrue(vm.uiState.value.inputFormatErrors.containsKey(InputField.DATE))
    }

    @Test
    fun flowYearSelectionSixPillarsToggleAndJumpToTodayWorkEndToEnd() = runTest(mainDispatcher) {
        val fixedNow = java.time.LocalDateTime.of(2026, 12, 30, 12, 0)
        val vm = register(
            AppViewModel(
                baziEngineProvider = { DefaultBaziEngine() },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
                nowProvider = { fixedNow },
            ),
        )
        drainAll()

        fillValidSolar(vm, year = "2000", month = "6", day = "15")
        vm.submit()
        drainAll()

        // 默认定位今年所在大运与 2026 流年
        assertEquals(2026, vm.uiState.value.selectedFlowYear)
        assertTrue(vm.uiState.value.canJumpToToday)
        val initialLuckIndex = vm.uiState.value.selectedLuckIndex
        assertNotNull(vm.uiState.value.fortuneOverlay?.decade)
        assertEquals(12, vm.uiState.value.fortuneOverlay?.flowMonths?.size)

        // 切到其他大运：默认选中该步首年
        val otherLuckIndex = if (initialLuckIndex == 0) 1 else 0
        vm.selectLuckStep(otherLuckIndex)
        val firstYearOfOther = (vm.uiState.value.lastChart!!.luck!!.decades[otherLuckIndex].years.first() as io.github.etherealvoyage.bazi.core.model.FlowYear.Available).year
        assertEquals(firstYearOfOther, vm.uiState.value.selectedFlowYear)

        // 点选该步内的第二年，overlay 联动切换
        val secondYearOfOther = (vm.uiState.value.lastChart!!.luck!!.decades[otherLuckIndex].years[1] as io.github.etherealvoyage.bazi.core.model.FlowYear.Available).year
        vm.selectFlowYear(secondYearOfOther)
        assertEquals(secondYearOfOther, vm.uiState.value.selectedFlowYear)
        assertEquals(
            (vm.uiState.value.lastChart!!.luck!!.decades[otherLuckIndex].years[1] as io.github.etherealvoyage.bazi.core.model.FlowYear.Available).pillar,
            vm.uiState.value.fortuneOverlay?.flowYear?.pillar,
        )

        // 切至起运前并开启含岁运六柱：大运列优雅为空，流年正常有值
        vm.setShowSixPillars(true)
        assertTrue(vm.uiState.value.showSixPillars)
        vm.selectLuckStep(LUCK_BEFORE_START_INDEX)
        assertNull(vm.uiState.value.fortuneOverlay?.decade)
        assertNotNull(vm.uiState.value.fortuneOverlay?.flowYear)

        // 一键回「今」：复位到 2026 所在大运、2026 流年并自增触发计数
        val triggerBefore = vm.uiState.value.jumpToTodayTrigger
        vm.jumpToToday()
        assertEquals(initialLuckIndex, vm.uiState.value.selectedLuckIndex)
        assertEquals(2026, vm.uiState.value.selectedFlowYear)
        assertEquals(triggerBefore + 1L, vm.uiState.value.jumpToTodayTrigger)
    }

    @Test
    fun manualLongitudeWithIanaTimeZonePreservesDstOverrideAndDirtyCheck() = runTest(mainDispatcher) {
        val vm = register(
            AppViewModel(
                baziEngineProvider = { DefaultBaziEngine() },
                settingsRepository = createRepo(),
                savedStateHandle = SavedStateHandle(),
                defaultDispatcher = mainDispatcher,
            ),
        )
        drainAll()

        // 2024-07-01 纽约处于夏令时 EDT (UTC-4)，手输经度回退模式强制关闭夏令时应按 EST (UTC-5) 排盘
        val fallbackProfile = io.github.etherealvoyage.bazi.data.BirthProfile(
            id = "ny-fb",
            name = "纽约回退",
            gender = Gender.MALE,
            calendarMode = CalendarMode.SOLAR,
            year = 2024,
            month = 7,
            day = 1,
            leapMonth = false,
            hour = 10,
            minute = 0,
            placeMode = PlaceMode.MANUAL_LONGITUDE,
            longitude = BigDecimal("-74.0060"),
            timeZone = io.github.etherealvoyage.bazi.core.model.TimeZoneSpec.Iana("America/New_York"),
            daylightSaving = false,
            dstOverride = false,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        vm.openSavedDraft(fallbackProfile.toInputDraft(), autoSubmit = true)
        drainAll()

        val chart = assertNotNull(vm.uiState.value.lastChart)
        assertFalse(chart.time.dstApplied)
        assertEquals(-5 * 3600, chart.time.effectiveUtcOffsetSeconds)
        assertFalse(vm.uiState.value.isDirty)

        // 切换海外夏令时三态应正确触发与清除脏标记
        vm.updateOverseasDstChoice(OverseasDstChoice.AUTO)
        assertTrue(vm.uiState.value.isDirty)
        vm.updateOverseasDstChoice(OverseasDstChoice.FORCE_OFF)
        assertFalse(vm.uiState.value.isDirty)

        // 纽约春季跳时缺口（2024-03-10 02:30）在自动模式报错拦截；切到强制关闭立即清错并可正常排盘
        vm.openInput()
        vm.updateYear("2024")
        vm.updateMonth("3")
        vm.updateDay("10")
        vm.updateHour("2")
        vm.updateMinute("30")
        vm.updateOverseasDstChoice(OverseasDstChoice.AUTO)
        vm.submit()
        drainAll()
        val gapInvalid = assertIs<CalculationState.Invalid>(vm.uiState.value.calculationState)
        assertTrue(gapInvalid.issues.any { it.code == InputIssueCode.DST_SKIPPED_TIME_NONEXISTENT })

        vm.updateOverseasDstChoice(OverseasDstChoice.FORCE_OFF)
        assertEquals(CalculationState.Idle, vm.uiState.value.calculationState)
        vm.submit()
        drainAll()
        assertIs<CalculationState.Success>(vm.uiState.value.calculationState)
    }
}
