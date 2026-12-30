package io.github.etherealvoyage.bazi.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.etherealvoyage.bazi.core.BaziEngine
import io.github.etherealvoyage.bazi.core.calendar.FortuneOverlayCalculator
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalculationOutcome
import io.github.etherealvoyage.bazi.core.model.CalculationRequest
import io.github.etherealvoyage.bazi.core.model.CalculationSettings
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.FlowYear
import io.github.etherealvoyage.bazi.core.model.FortuneOverlay
import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.LuckCycles
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.data.AppSettings
import io.github.etherealvoyage.bazi.data.AppearanceMode
import io.github.etherealvoyage.bazi.data.PLACES_DATASET_ID
import io.github.etherealvoyage.bazi.data.PLACES_DATA_VERSION
import io.github.etherealvoyage.bazi.data.PlaceRecord
import io.github.etherealvoyage.bazi.data.PlaceRepository
import io.github.etherealvoyage.bazi.data.SaveOutcome
import io.github.etherealvoyage.bazi.data.SettingsLoadState
import io.github.etherealvoyage.bazi.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.LocalDateTime

// 协调排盘表单、全局设置、后台排盘与大运选中状态；持久化与地区搜索已拆分到独立类。
class AppViewModel(
    private val baziEngineProvider: () -> BaziEngine,
    private val settingsRepository: SettingsRepository,
    savedStateHandle: SavedStateHandle,
    placeRepository: PlaceRepository? = null,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
    private val onCalculationError: (Throwable) -> Unit = {},
) : ViewModel() {

    private val stateStore = InputStateStore(savedStateHandle)
    private val overlayCalculator by lazy { FortuneOverlayCalculator() }
    val placeSearchController: PlaceSearchController? = placeRepository?.let {
        PlaceSearchController(it, viewModelScope)
    }

    private var activeRequestId: Long = 0L
    private var activeCalculationKey: CalculationKey? = null
    private var activeCalculationMeta: ActiveChartMeta? = null
    private var calculationJob: Job? = null

    private var chartReturnTab: MainTab = MainTab.INPUT
    private var settingsReturnScreen: Screen = Screen.MAIN
    private var settingsReturnTab: MainTab = MainTab.INPUT
    private var initialRestoreHandled: Boolean = false
    private var lastAppliedAlgoSettings: CalculationSettings? = null
    private var desiredSettings: AppSettings? = null
    private var settingsSaveJob: Job? = null

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.state.collect(::onSettingsStateChanged)
        }
        viewModelScope.launch {
            settingsRepository.loadIfNeeded()
        }
    }

    private fun buildInitialState(): AppUiState {
        val restored = stateStore.restore()
        chartReturnTab = restored.chartReturnTab
        settingsReturnScreen = restored.screen
        settingsReturnTab = restored.mainTab
        return AppUiState(
            currentScreen = restored.screen,
            mainTab = restored.mainTab,
            draft = restored.draft,
            lastSubmittedInput = restored.submittedInput,
            lastSubmittedLongitude = restored.submittedLongitude,
            activeChartMeta = restored.activeChartMeta,
            isDirty = restored.submittedInput?.let { InputStateStore.draftDiffersFrom(restored.draft, it) } ?: false,
            fortunesThroughIndex = restored.fortunesThroughIndex,
            selectedLuckIndex = restored.selectedLuckIndex,
            selectedFlowYear = restored.selectedFlowYear,
            showSixPillars = restored.showSixPillars,
        )
    }

    private fun onSettingsStateChanged(loadState: SettingsLoadState) {
        when (loadState) {
            SettingsLoadState.Loading, is SettingsLoadState.Failed -> {
                _uiState.update { it.copy(settingsLoadState = loadState) }
            }
            is SettingsLoadState.Ready -> {
                val algoSettings = loadState.settings.toCalculationSettings()
                _uiState.update {
                    it.copy(
                        settingsLoadState = loadState,
                        appearanceMode = loadState.settings.appearanceMode,
                    )
                }

                if (!initialRestoreHandled) {
                    initialRestoreHandled = true
                    lastAppliedAlgoSettings = algoSettings
                    val restoredSubmitted = _uiState.value.lastSubmittedInput
                    if (restoredSubmitted != null && calculationJob == null) {
                        startCalculation(
                            input = restoredSubmitted,
                            resolvedCountyLongitude = _uiState.value.lastSubmittedLongitude,
                            meta = _uiState.value.activeChartMeta,
                            settings = algoSettings,
                            fortunesThroughIndex = _uiState.value.fortunesThroughIndex,
                            navigateToChart = false,
                            preserveSelection = true,
                        )
                    }
                    return
                }

                if (algoSettings != lastAppliedAlgoSettings) {
                    lastAppliedAlgoSettings = algoSettings
                    // 若存在在飞请求（无论首次还是二次提交），优先用最新在飞请求的参数重启，避免旧参数晚返回覆盖。
                    val inFlightKey = if (calculationJob?.isActive == true) activeCalculationKey else null
                    if (inFlightKey != null) {
                        startCalculation(
                            input = inFlightKey.input,
                            resolvedCountyLongitude = inFlightKey.resolvedCountyLongitude,
                            meta = activeCalculationMeta ?: _uiState.value.activeChartMeta,
                            settings = algoSettings,
                            fortunesThroughIndex = inFlightKey.fortunesThroughIndex,
                            navigateToChart = _uiState.value.currentScreen != Screen.SETTINGS,
                            preserveSelection = _uiState.value.lastChart != null,
                            clearFormatErrors = false,
                        )
                    } else {
                        val submitted = _uiState.value.lastSubmittedInput
                        if (submitted != null) {
                            startCalculation(
                                input = submitted,
                                resolvedCountyLongitude = _uiState.value.lastSubmittedLongitude,
                                meta = _uiState.value.activeChartMeta,
                                settings = algoSettings,
                                fortunesThroughIndex = _uiState.value.fortunesThroughIndex,
                                navigateToChart = false,
                                preserveSelection = true,
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateName(value: String) = updateDraft(clearFormatFields = emptySet()) { copy(name = value) }

    fun updateYear(value: String) = updateDraft(
        clearFormatFields = setOf(InputField.DATE),
        clearIssueFields = setOf(InputField.DATE, InputField.HOUR),
    ) { copy(year = value) }

    fun updateMonth(value: String) = updateDraft(
        clearFormatFields = setOf(InputField.MONTH),
        clearIssueFields = setOf(InputField.MONTH, InputField.DATE, InputField.HOUR),
    ) { copy(month = value) }

    fun updateDay(value: String) = updateDraft(
        clearFormatFields = setOf(InputField.DAY),
        clearIssueFields = setOf(InputField.DAY, InputField.DATE, InputField.HOUR),
    ) { copy(day = value) }

    fun updateHour(value: String) = updateDraft(
        clearFormatFields = setOf(InputField.HOUR),
        clearIssueFields = setOf(InputField.HOUR, InputField.DATE),
    ) { copy(hour = value) }

    fun updateMinute(value: String) = updateDraft(
        clearFormatFields = setOf(InputField.MINUTE),
        clearIssueFields = setOf(InputField.MINUTE, InputField.DATE),
    ) { copy(minute = value) }

    fun fillCurrentTime() {
        val now = nowProvider()
        updateDraft(
            clearFormatFields = setOf(InputField.DATE, InputField.MONTH, InputField.DAY, InputField.HOUR, InputField.MINUTE),
        ) {
            copy(
                calendarMode = CalendarMode.SOLAR,
                leapMonth = false,
                year = now.year.toString(),
                month = now.monthValue.toString().padStart(2, '0'),
                day = now.dayOfMonth.toString().padStart(2, '0'),
                hour = now.hour.toString().padStart(2, '0'),
                minute = now.minute.toString().padStart(2, '0'),
            )
        }
    }

    fun updateLongitude(value: String) = updateDraft(
        clearFormatFields = setOf(InputField.LONGITUDE),
        clearIssueFields = setOf(InputField.LONGITUDE, InputField.DATE),
    ) { copy(longitudeText = value) }

    fun updateLongitudeHemisphere(hemisphere: LongitudeHemisphere) = updateDraft(
        clearFormatFields = setOf(InputField.LONGITUDE),
        clearIssueFields = setOf(InputField.LONGITUDE, InputField.DATE),
    ) { copy(longitudeHemisphere = hemisphere) }

    fun updateManualTimeZone(spec: TimeZoneSpec) = updateDraft(
        clearFormatFields = setOf(InputField.PLACE),
        clearIssueFields = setOf(InputField.PLACE, InputField.DATE, InputField.HOUR),
    ) { copy(manualTimeZone = spec) }

    fun updateGender(gender: Gender) = updateDraft(clearFormatFields = emptySet()) { copy(gender = gender) }

    fun updateCalendarMode(mode: CalendarMode) = updateDraft(
        clearFormatFields = setOf(InputField.DATE, InputField.MONTH, InputField.DAY),
        clearIssueFields = setOf(InputField.DATE, InputField.MONTH, InputField.DAY),
    ) {
        copy(
            calendarMode = mode,
            leapMonth = if (mode == CalendarMode.SOLAR) false else leapMonth,
        )
    }

    fun updateLeapMonth(enabled: Boolean) = updateDraft(
        clearFormatFields = emptySet(),
        clearIssueFields = setOf(InputField.DATE, InputField.MONTH, InputField.DAY),
    ) { if (calendarMode == CalendarMode.LUNAR) copy(leapMonth = enabled) else this }

    fun updatePlaceMode(mode: PlaceMode) = updateDraft(
        clearFormatFields = setOf(InputField.PLACE, InputField.LONGITUDE, InputField.DAYLIGHT_SAVING),
        clearIssueFields = setOf(InputField.PLACE, InputField.LONGITUDE, InputField.DAYLIGHT_SAVING, InputField.DATE, InputField.HOUR),
    ) {
        copy(
            placeMode = mode,
            daylightSaving = if (mode == PlaceMode.DIRECT_SOLAR) false else daylightSaving,
        )
    }

    fun selectPlace(record: PlaceRecord) {
        val picked = SelectedPlaceDraft(
            placeId = record.id,
            displayName = record.name,
            adminPath = record.adminPath,
            longitude = record.longitude,
            timeZone = record.timeZone,
        )
        updateDraft(
            clearFormatFields = setOf(InputField.PLACE, InputField.LONGITUDE, InputField.DAYLIGHT_SAVING),
            clearIssueFields = setOf(InputField.PLACE, InputField.LONGITUDE, InputField.DAYLIGHT_SAVING, InputField.DATE, InputField.HOUR),
        ) {
            copy(
                placeMode = PlaceMode.SELECT_PLACE,
                selectedPlace = picked,
                daylightSaving = if (picked.isChinaMainland) daylightSaving else false,
                overseasDstChoice = OverseasDstChoice.AUTO,
            )
        }
        placeSearchController?.close()
    }

    fun updateDaylightSaving(enabled: Boolean) {
        if (_uiState.value.draft.placeMode == PlaceMode.DIRECT_SOLAR) return
        updateDraft(
            clearFormatFields = setOf(InputField.DAYLIGHT_SAVING),
            clearIssueFields = setOf(InputField.DAYLIGHT_SAVING, InputField.DATE),
        ) { copy(daylightSaving = enabled) }
    }

    fun updateOverseasDstChoice(choice: OverseasDstChoice) = updateDraft(
        clearFormatFields = setOf(InputField.DAYLIGHT_SAVING),
        clearIssueFields = setOf(InputField.DAYLIGHT_SAVING, InputField.DATE, InputField.HOUR),
    ) { copy(overseasDstChoice = choice) }

    fun updateZiHourRule(rule: ZiHourRule) = requestSettingsChange { copy(ziHourRule = rule) }

    fun updateAppearanceMode(mode: AppearanceMode) = requestSettingsChange { copy(appearanceMode = mode) }

    // 保留供旧调用或测试兼容：App 层实际仍固定按传统秒法折算。
    fun updateFortuneStartMethod(method: FortuneStartMethod) =
        requestSettingsChange { copy(fortuneStartMethod = method) }

    private fun requestSettingsChange(transform: AppSettings.() -> AppSettings) {
        val ready = _uiState.value.settingsLoadState as? SettingsLoadState.Ready ?: return
        val base = desiredSettings ?: ready.settings
        val next = base.transform()
        if (next == base && settingsSaveJob?.isActive != true) return

        desiredSettings = next
        _uiState.update { it.copy(settingsSaving = true, settingsSaveError = null) }
        if (settingsSaveJob?.isActive == true) return

        settingsSaveJob = viewModelScope.launch {
            var pendingError: String? = null
            try {
                while (true) {
                    val target = desiredSettings ?: break
                    val currentReady = (settingsRepository.state.value as? SettingsLoadState.Ready)?.settings
                    if (target == currentReady) {
                        desiredSettings = null
                        break
                    }
                    when (val outcome = settingsRepository.update(target)) {
                        is SaveOutcome.Success -> pendingError = null
                        is SaveOutcome.Failure -> {
                            pendingError = outcome.reason
                            if (desiredSettings == target) {
                                desiredSettings = null
                                break
                            }
                        }
                    }
                }
            } finally {
                _uiState.update {
                    it.copy(settingsSaving = false, settingsSaveError = pendingError)
                }
            }
        }
    }

    fun selectMainTab(tab: MainTab) {
        _uiState.update { it.copy(currentScreen = Screen.MAIN, mainTab = tab) }
        persistNav()
    }

    // 明确前往排盘表单（如命盘右上角「修改」、档案页「新建」）。
    fun openInput() {
        _uiState.update { it.copy(currentScreen = Screen.MAIN, mainTab = MainTab.INPUT) }
        persistNav()
    }

    // 从命盘返回上一级：从档案打开则回档案，从排盘打开则回排盘。
    fun closeChart() {
        _uiState.update { it.copy(currentScreen = Screen.MAIN, mainTab = chartReturnTab) }
        persistNav()
    }

    fun openChart() {
        if (_uiState.value.lastChart == null) return
        _uiState.update { it.copy(currentScreen = Screen.CHART) }
        persistNav()
    }

    fun openSettings() {
        val current = _uiState.value
        if (current.currentScreen != Screen.SETTINGS) {
            settingsReturnScreen = current.currentScreen
            settingsReturnTab = current.mainTab
        }
        _uiState.update { it.copy(currentScreen = Screen.SETTINGS) }
        persistNav()
    }

    fun closeSettings() {
        val targetScreen = if (settingsReturnScreen == Screen.CHART && _uiState.value.lastChart == null) {
            Screen.MAIN
        } else {
            settingsReturnScreen
        }
        _uiState.update { it.copy(currentScreen = targetScreen, mainTab = settingsReturnTab) }
        persistNav()
    }

    fun selectLuckStep(index: Int) {
        val chart = _uiState.value.lastChart ?: return
        val luck = chart.luck ?: return
        if (index != LUCK_BEFORE_START_INDEX && index !in luck.decades.indices) return
        val currentYear = nowProvider().year
        val nextFlowYear = resolveDefaultFlowYear(luck, index, currentYear)
        val overlay = computeOverlay(chart, index, nextFlowYear)
        _uiState.update {
            it.copy(
                selectedLuckIndex = index,
                selectedFlowYear = nextFlowYear,
                fortuneOverlay = overlay,
            )
        }
        persistNav()
    }

    fun selectFlowYear(year: Int) {
        val current = _uiState.value
        val chart = current.lastChart ?: return
        val luck = chart.luck ?: return
        val years = flowYearsFor(luck, current.selectedLuckIndex)
        val available = years.firstOrNull { it.year == year } as? FlowYear.Available ?: return
        val overlay = computeOverlay(chart, current.selectedLuckIndex, available.year)
        _uiState.update {
            it.copy(
                selectedFlowYear = available.year,
                fortuneOverlay = overlay,
            )
        }
        persistNav()
    }

    fun setShowSixPillars(enabled: Boolean) {
        _uiState.update { it.copy(showSixPillars = enabled) }
        persistNav()
    }

    fun jumpToToday() {
        val current = _uiState.value
        val chart = current.lastChart ?: return
        val luck = chart.luck ?: return
        val currentYear = nowProvider().year
        if (!canJumpToToday(luck, currentYear)) return

        val inLoadedBefore = luck.beforeStart.any { it.year == currentYear && it is FlowYear.Available }
        val loadedDecade = luck.decades.firstOrNull { d -> d.years.any { it.year == currentYear && it is FlowYear.Available } }
        when {
            inLoadedBefore -> {
                val overlay = computeOverlay(chart, LUCK_BEFORE_START_INDEX, currentYear)
                _uiState.update {
                    it.copy(
                        selectedLuckIndex = LUCK_BEFORE_START_INDEX,
                        selectedFlowYear = currentYear,
                        fortuneOverlay = overlay,
                        jumpToTodayTrigger = it.jumpToTodayTrigger + 1L,
                    )
                }
                persistNav()
            }
            loadedDecade != null -> {
                val overlay = computeOverlay(chart, loadedDecade.index, currentYear)
                _uiState.update {
                    it.copy(
                        selectedLuckIndex = loadedDecade.index,
                        selectedFlowYear = currentYear,
                        fortuneOverlay = overlay,
                        jumpToTodayTrigger = it.jumpToTodayTrigger + 1L,
                    )
                }
                persistNav()
            }
            luck.hasMore && currentYear >= luck.startTime.year -> {
                val submitted = current.lastSubmittedInput ?: return
                val neededIndex = ((currentYear - luck.startTime.year) / 10).coerceAtLeast(current.fortunesThroughIndex)
                startCalculation(
                    input = submitted,
                    resolvedCountyLongitude = current.lastSubmittedLongitude,
                    meta = current.activeChartMeta,
                    settings = chart.settings,
                    fortunesThroughIndex = neededIndex,
                    navigateToChart = false,
                    preserveSelection = false,
                    incrementJumpTrigger = true,
                )
            }
        }
    }

    fun loadMoreFortunes() {
        val current = _uiState.value
        val chart = current.lastChart ?: return
        val luck = chart.luck ?: return
        val submitted = current.lastSubmittedInput ?: return
        if (!luck.hasMore || current.calculationState is CalculationState.Loading) return

        val baseIndex = maxOf(luck.actualThroughIndex, current.fortunesThroughIndex).coerceAtLeast(-1)
        val nextThrough = (baseIndex.toLong() + FORTUNES_BATCH_SIZE).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        startCalculation(
            input = submitted,
            resolvedCountyLongitude = current.lastSubmittedLongitude,
            meta = current.activeChartMeta,
            settings = chart.settings,
            fortunesThroughIndex = nextThrough,
            navigateToChart = false,
            preserveSelection = true,
        )
    }

    fun markActiveProfileSaved(
        expectedDraft: InputDraft,
        expectedSubmittedInput: BirthInput?,
        expectedChartMeta: ActiveChartMeta,
        profileId: String,
        name: String,
        tags: List<String>,
        note: String,
    ): Boolean {
        var appliedDraft: InputDraft? = null
        var appliedMeta: ActiveChartMeta? = null
        _uiState.update { current ->
            appliedDraft = null
            appliedMeta = null
            val draftMatches = current.draft == expectedDraft
            val metaMatches = current.lastSubmittedInput == expectedSubmittedInput &&
                current.activeChartMeta == expectedChartMeta
            if (!draftMatches && !metaMatches) return@update current
            val nextDraft = if (draftMatches) {
                current.draft.copy(
                    name = name,
                    activeProfileId = profileId,
                    activeProfileTags = tags,
                    activeProfileNote = note,
                ).also { appliedDraft = it }
            } else {
                current.draft
            }
            val nextMeta = if (metaMatches) {
                current.activeChartMeta.copy(
                    name = name,
                    profileId = profileId,
                    tags = tags,
                    note = note,
                ).also { appliedMeta = it }
            } else {
                current.activeChartMeta
            }
            current.copy(draft = nextDraft, activeChartMeta = nextMeta)
        }
        appliedDraft?.let(stateStore::persistDraft)
        appliedMeta?.let(stateStore::persistChartMeta)
        return appliedDraft != null || appliedMeta != null
    }

    fun startNewInput() {
        _uiState.update {
            it.copy(
                currentScreen = Screen.MAIN,
                mainTab = MainTab.INPUT,
                draft = InputDraft(),
                inputFormatErrors = emptyMap(),
                isDirty = false,
            )
        }
        stateStore.persistDraft(_uiState.value.draft)
        persistNav()
    }

    // 打开已保存档案：用原始输入写入草稿并按当前最新全局设置实时排盘；直接看盘时记住返回「档案」。
    fun openSavedDraft(draft: InputDraft, autoSubmit: Boolean) {
        if (autoSubmit) {
            if (_uiState.value.settingsLoadState !is SettingsLoadState.Ready) {
                return
            }
            chartReturnTab = MainTab.ARCHIVE
            _uiState.update {
                it.copy(
                    draft = draft,
                    inputFormatErrors = emptyMap(),
                    isDirty = false,
                )
            }
            stateStore.persistDraft(draft)
            submit(fromArchive = true)
        } else {
            _uiState.update {
                it.copy(
                    draft = draft,
                    inputFormatErrors = emptyMap(),
                    currentScreen = Screen.MAIN,
                    mainTab = MainTab.INPUT,
                    isDirty = false,
                )
            }
            stateStore.persistDraft(draft)
            persistNav()
        }
    }

    fun submit() = submit(fromArchive = false)

    private fun submit(fromArchive: Boolean) {
        val state = _uiState.value
        val readySettings = (state.settingsLoadState as? SettingsLoadState.Ready)?.settings ?: return
        if (!fromArchive) {
            chartReturnTab = MainTab.INPUT
        }
        val draft = state.draft
        val formatErrors = linkedMapOf<InputField, String>()

        val year = InputStateStore.parseIntStrict(draft.year)
        if (year == null) formatErrors[InputField.DATE] = "请输入有效年份（1600–2200）"

        val month = InputStateStore.parseIntStrict(draft.month)
        if (month == null) formatErrors[InputField.MONTH] = "请输入有效月份（1–12）"

        val day = InputStateStore.parseIntStrict(draft.day)
        if (day == null) formatErrors[InputField.DAY] = "请输入有效日期（1–31）"

        val hour = InputStateStore.parseIntStrict(draft.hour)
        if (hour == null) formatErrors[InputField.HOUR] = "请输入有效小时（0–23）"

        val minute = InputStateStore.parseIntStrict(draft.minute)
        if (minute == null) formatErrors[InputField.MINUTE] = "请输入有效分钟（0–59）"

        var resolvedLon: BigDecimal? = null
        var placeDisplay = ""
        var dstFlag = false
        var dstOverride: Boolean? = null

        val place: PlaceInput? = when (draft.placeMode) {
            PlaceMode.SELECT_PLACE -> {
                val sel = draft.selectedPlace
                if (sel == null) {
                    formatErrors[InputField.PLACE] = "请选择出生地点"
                    null
                } else {
                    resolvedLon = sel.longitude
                    placeDisplay = sel.displayName
                    if (sel.isOverseasIana) {
                        dstOverride = when (draft.overseasDstChoice) {
                            OverseasDstChoice.AUTO -> null
                            OverseasDstChoice.FORCE_ON -> true
                            OverseasDstChoice.FORCE_OFF -> false
                        }
                    } else if (sel.isChinaMainland) {
                        dstFlag = draft.daylightSaving
                    } else {
                        // 港澳台固定东八区，开关在界面已隐藏，绝不沿用从手输经度模式切回来的残留夏令时标志。
                        dstFlag = false
                    }
                    PlaceInput.County(
                        datasetId = PLACES_DATASET_ID,
                        dataVersion = PLACES_DATA_VERSION,
                        placeId = sel.placeId,
                        displayName = sel.displayName,
                        adminPath = sel.adminPath,
                        timeZone = sel.timeZone,
                    )
                }
            }
            PlaceMode.MANUAL_LONGITUDE -> {
                val lon = InputStateStore.parseManualLongitude(draft.longitudeText, draft.longitudeHemisphere)
                if (lon == null) {
                    formatErrors[InputField.LONGITUDE] = "请输入有效经度数字（0–180）"
                    null
                } else {
                    if (draft.manualTimeZone is TimeZoneSpec.Iana) {
                        dstOverride = when (draft.overseasDstChoice) {
                            OverseasDstChoice.AUTO -> null
                            OverseasDstChoice.FORCE_ON -> true
                            OverseasDstChoice.FORCE_OFF -> false
                        }
                        dstFlag = false
                    } else {
                        dstFlag = draft.daylightSaving
                    }
                    val hemi = if (lon.signum() < 0) "西经" else "东经"
                    placeDisplay = "$hemi${lon.abs().stripTrailingZeros().toPlainString()}°"
                    PlaceInput.ManualLongitude(lon, draft.manualTimeZone)
                }
            }
            PlaceMode.DIRECT_SOLAR -> {
                placeDisplay = "直接真太阳时"
                PlaceInput.DirectSolar
            }
        }

        if (formatErrors.isNotEmpty()) {
            _uiState.update { current ->
                current.copy(
                    inputFormatErrors = formatErrors.toMap(),
                    currentScreen = if (fromArchive) Screen.MAIN else current.currentScreen,
                    mainTab = if (fromArchive) MainTab.INPUT else current.mainTab,
                    calculationState = when (current.calculationState) {
                        is CalculationState.Invalid, is CalculationState.Error -> CalculationState.Idle
                        else -> current.calculationState
                    },
                )
            }
            if (fromArchive) persistNav()
            return
        }

        val calendarInput = when (draft.calendarMode) {
            CalendarMode.SOLAR -> CalendarInput.Solar(year!!, month!!, day!!)
            CalendarMode.LUNAR -> CalendarInput.Lunar(LunarDate(year!!, month!!, day!!, draft.leapMonth))
        }
        val input = BirthInput(
            date = calendarInput,
            hour = hour!!,
            minute = minute!!,
            gender = draft.gender,
            place = place!!,
            daylightSaving = dstFlag,
            dstOverride = dstOverride,
        )
        val meta = ActiveChartMeta(
            name = draft.name.trim(),
            placeDisplay = placeDisplay,
            profileId = draft.activeProfileId,
            tags = draft.activeProfileTags,
            note = draft.activeProfileNote,
        )
        startCalculation(
            input = input,
            resolvedCountyLongitude = resolvedLon,
            meta = meta,
            settings = readySettings.toCalculationSettings(),
            fortunesThroughIndex = InputStateStore.DEFAULT_FORTUNES_THROUGH_INDEX,
            navigateToChart = true,
            preserveSelection = false,
        )
    }

    private fun updateDraft(
        clearFormatFields: Set<InputField>,
        clearIssueFields: Set<InputField> = clearFormatFields,
        transform: InputDraft.() -> InputDraft,
    ) {
        _uiState.update { current ->
            val updatedDraft = current.draft.transform()
            val updatedErrors = if (clearFormatFields.isEmpty()) current.inputFormatErrors
            else current.inputFormatErrors.filterKeys { it !in clearFormatFields }
            val updatedCalcState = if (clearIssueFields.isNotEmpty() && current.calculationState is CalculationState.Invalid) {
                val remaining = current.calculationState.issues.filter { it.field !in clearIssueFields }
                if (remaining.isEmpty()) CalculationState.Idle else CalculationState.Invalid(remaining)
            } else current.calculationState
            current.copy(
                draft = updatedDraft,
                inputFormatErrors = updatedErrors,
                isDirty = current.lastSubmittedInput?.let { InputStateStore.draftDiffersFrom(updatedDraft, it) } ?: false,
                calculationState = updatedCalcState,
            )
        }
        stateStore.persistDraft(_uiState.value.draft)
    }

    private fun startCalculation(
        input: BirthInput,
        resolvedCountyLongitude: BigDecimal?,
        meta: ActiveChartMeta,
        settings: CalculationSettings,
        fortunesThroughIndex: Int,
        navigateToChart: Boolean,
        preserveSelection: Boolean,
        clearFormatErrors: Boolean = navigateToChart,
        incrementJumpTrigger: Boolean = false,
    ) {
        val key = CalculationKey(input, resolvedCountyLongitude, settings, fortunesThroughIndex)
        val requestId = ++activeRequestId
        activeCalculationKey = key
        activeCalculationMeta = meta
        calculationJob?.cancel()

        _uiState.update { current ->
            current.copy(
                calculationState = CalculationState.Loading,
                inputFormatErrors = if (clearFormatErrors) emptyMap() else current.inputFormatErrors,
                isDirty = current.lastSubmittedInput?.let { InputStateStore.draftDiffersFrom(current.draft, it) } ?: false,
            )
        }

        calculationJob = viewModelScope.launch {
            try {
                val currentYear = nowProvider().year
                val snapshotSelection = _uiState.value.selectedLuckIndex
                val snapshotFlowYear = _uiState.value.selectedFlowYear
                val resultPair = withContext(defaultDispatcher) {
                    val outcome = baziEngineProvider().calculate(
                        CalculationRequest(
                            input = input,
                            resolvedCountyLongitude = resolvedCountyLongitude,
                            settings = settings,
                            fortunesThroughIndex = fortunesThroughIndex,
                        ),
                    )
                    if (outcome is CalculationOutcome.Success) {
                        val luck = outcome.chart.luck
                        val decades = luck?.decades.orEmpty()
                        val luckIdx = when {
                            preserveSelection && (snapshotSelection == LUCK_BEFORE_START_INDEX || snapshotSelection in decades.indices) ->
                                snapshotSelection
                            else -> resolveDefaultLuckIndex(luck, currentYear)
                        }
                        val validFlowYears = luck?.let { flowYearsFor(it, luckIdx) }.orEmpty()
                        val flowYear = when {
                            preserveSelection && snapshotFlowYear != null &&
                                validFlowYears.any { it.year == snapshotFlowYear && it is FlowYear.Available } ->
                                snapshotFlowYear
                            else -> resolveDefaultFlowYear(luck, luckIdx, currentYear)
                        }
                        val overlay = computeOverlay(outcome.chart, luckIdx, flowYear)
                        Triple(outcome, Triple(luckIdx, flowYear, overlay), canJumpToToday(luck, currentYear))
                    } else {
                        Triple(outcome, null, false)
                    }
                }
                if (requestId != activeRequestId || key != activeCalculationKey) return@launch
                when (val outcome = resultPair.first) {
                    is CalculationOutcome.Success -> {
                        val (nextLuckIndex, nextFlowYear, nextOverlay) = checkNotNull(resultPair.second)
                        val canJump = resultPair.third
                        _uiState.update { current ->
                            val dirty = InputStateStore.draftDiffersFrom(current.draft, input)
                            current.copy(
                                lastSubmittedInput = input,
                                lastSubmittedLongitude = resolvedCountyLongitude,
                                activeChartMeta = meta,
                                lastChart = outcome.chart,
                                isDirty = dirty,
                                calculationState = CalculationState.Success(outcome.chart),
                                fortunesThroughIndex = fortunesThroughIndex,
                                selectedLuckIndex = nextLuckIndex,
                                selectedFlowYear = nextFlowYear,
                                fortuneOverlay = nextOverlay,
                                canJumpToToday = canJump,
                                jumpToTodayTrigger = if (incrementJumpTrigger) current.jumpToTodayTrigger + 1L else current.jumpToTodayTrigger,
                                currentScreen = if (navigateToChart && !dirty) Screen.CHART else current.currentScreen,
                            )
                        }
                        stateStore.persistSubmitted(input, resolvedCountyLongitude, meta)
                        persistNav()
                    }
                    is CalculationOutcome.Invalid -> {
                        _uiState.update { current ->
                            current.copy(
                                calculationState = CalculationState.Invalid(outcome.issues),
                                currentScreen = if (navigateToChart) Screen.MAIN else current.currentScreen,
                                mainTab = if (navigateToChart) MainTab.INPUT else current.mainTab,
                                isDirty = current.lastSubmittedInput?.let { InputStateStore.draftDiffersFrom(current.draft, it) } ?: false,
                            )
                        }
                        if (navigateToChart) persistNav()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (requestId != activeRequestId || key != activeCalculationKey) return@launch
                onCalculationError(e)
                _uiState.update { current ->
                    current.copy(
                        calculationState = CalculationState.Error("计算失败"),
                        currentScreen = if (navigateToChart) Screen.MAIN else current.currentScreen,
                        mainTab = if (navigateToChart) MainTab.INPUT else current.mainTab,
                        isDirty = current.lastSubmittedInput?.let { InputStateStore.draftDiffersFrom(current.draft, it) } ?: false,
                    )
                }
                if (navigateToChart) persistNav()
            }
        }
    }

    private fun computeOverlay(chart: ChartResult, luckIndex: Int, flowYear: Int?): FortuneOverlay {
        val luck = chart.luck
        val decadePillar = if (luck != null && luckIndex in luck.decades.indices) {
            luck.decades[luckIndex].pillar
        } else {
            null
        }
        val availableFlowYear = if (luck != null && flowYear != null) {
            flowYearsFor(luck, luckIndex).firstOrNull { it.year == flowYear } as? FlowYear.Available
        } else {
            null
        }
        return overlayCalculator.analyze(chart.calendar.pillars, decadePillar, availableFlowYear)
    }

    private fun persistNav() {
        val s = _uiState.value
        val persistedScreen = if (s.currentScreen == Screen.SETTINGS) settingsReturnScreen else s.currentScreen
        val persistedTab = if (s.currentScreen == Screen.SETTINGS) settingsReturnTab else s.mainTab
        stateStore.persistNavigation(
            screen = persistedScreen,
            mainTab = persistedTab,
            chartReturnTab = chartReturnTab,
            fortunesThroughIndex = s.fortunesThroughIndex,
            selectedLuckIndex = s.selectedLuckIndex,
            selectedFlowYear = s.selectedFlowYear,
            showSixPillars = s.showSixPillars,
        )
    }

    companion object {
        private const val FORTUNES_BATCH_SIZE = 10
        private const val MIN_SUPPORTED_YEAR = 1600
        private const val MAX_SUPPORTED_YEAR = 2200

        internal fun flowYearsFor(luck: LuckCycles, luckIndex: Int): List<FlowYear> = when {
            luckIndex == LUCK_BEFORE_START_INDEX -> luck.beforeStart
            luckIndex in luck.decades.indices -> luck.decades[luckIndex].years
            else -> emptyList()
        }

        // 排完盘自动定位当前公历年所在大运；尚未起运则停在“起运前”，超过已加载大运则停在最后一步。
        internal fun resolveDefaultLuckIndex(luck: LuckCycles?, currentYear: Int): Int {
            if (luck == null || luck.decades.isEmpty()) return LUCK_BEFORE_START_INDEX
            if (currentYear < luck.startTime.year) return LUCK_BEFORE_START_INDEX
            val matched = luck.decades.firstOrNull { decade ->
                decade.years.any { it.year == currentYear }
            }
            if (matched != null) return matched.index
            val lastDecade = luck.decades.last()
            val lastFlowYear = lastDecade.years.lastOrNull()?.year ?: lastDecade.endYear
            return if (currentYear > lastFlowYear) lastDecade.index else LUCK_BEFORE_START_INDEX
        }

        // 切换或初始化流年选中：今年在该步可用流年内优先选今年，否则选首个可用流年。
        internal fun resolveDefaultFlowYear(luck: LuckCycles?, luckIndex: Int, currentYear: Int): Int? {
            if (luck == null) return null
            val available = flowYearsFor(luck, luckIndex).filterIsInstance<FlowYear.Available>()
            if (available.isEmpty()) return null
            return available.firstOrNull { it.year == currentYear }?.year ?: available.first().year
        }

        internal fun canJumpToToday(luck: LuckCycles?, currentYear: Int): Boolean {
            if (luck == null) return false
            if (currentYear !in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR) return false
            if (currentYear < luck.birthTime.year) return false
            val inLoadedBefore = luck.beforeStart.any { it.year == currentYear && it is FlowYear.Available }
            val inLoadedDecade = luck.decades.any { d -> d.years.any { it.year == currentYear && it is FlowYear.Available } }
            return inLoadedBefore || inLoadedDecade || (luck.hasMore && currentYear >= luck.startTime.year)
        }
    }
}
