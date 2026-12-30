package io.github.etherealvoyage.bazi.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.data.BirthProfile
import io.github.etherealvoyage.bazi.data.ImportConflictStrategy
import io.github.etherealvoyage.bazi.data.PlaceRepository
import io.github.etherealvoyage.bazi.data.ProfileCsvCodec
import io.github.etherealvoyage.bazi.data.ProfileFormatException
import io.github.etherealvoyage.bazi.data.ProfileImportPreview
import io.github.etherealvoyage.bazi.data.ProfileJsonCodec
import io.github.etherealvoyage.bazi.data.ProfileRepository
import io.github.etherealvoyage.bazi.data.ProfileSaveOutcome
import io.github.etherealvoyage.bazi.data.ProfilesLoadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

data class ChartFeedback(
    val id: Long,
    val message: String,
    val isError: Boolean,
)

data class ArchiveUiState(
    val loadState: ProfilesLoadState = ProfilesLoadState.Loading,
    val allProfiles: List<BirthProfile> = emptyList(),
    val filteredProfiles: List<BirthProfile> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedTags: Set<String> = emptySet(),
    val pendingDelete: BirthProfile? = null,
    val pendingImport: ProfileImportPreview? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val chartFeedback: ChartFeedback? = null,
)

// 独立档案库 ViewModel：负责多标签筛选、姓名/备注/标签搜索、删除二次确认与 CSV/JSON 双格式导入导出。
class ArchiveViewModel(
    private val profileRepository: ProfileRepository,
    private val placeRepository: PlaceRepository?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArchiveUiState())
    val uiState: StateFlow<ArchiveUiState> = _uiState.asStateFlow()
    private var feedbackSeq: Long = 0L

    init {
        viewModelScope.launch {
            profileRepository.state.collect(::onLoadStateChanged)
        }
        viewModelScope.launch {
            profileRepository.loadIfNeeded()
        }
    }

    private fun onLoadStateChanged(loadState: ProfilesLoadState) {
        val all = (loadState as? ProfilesLoadState.Ready)?.profiles.orEmpty()
        val tags = all.flatMap { it.tags }.distinct().sorted()
        _uiState.update { cur ->
            val keptSelectedTags = cur.selectedTags.intersect(tags.toSet())
            cur.copy(
                loadState = loadState,
                allProfiles = all,
                availableTags = tags,
                selectedTags = keptSelectedTags,
                filteredProfiles = filterProfiles(all, cur.searchQuery, keptSelectedTags),
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { cur ->
            cur.copy(
                searchQuery = query,
                filteredProfiles = filterProfiles(cur.allProfiles, query, cur.selectedTags),
            )
        }
    }

    fun toggleTag(tag: String) {
        _uiState.update { cur ->
            val next = if (tag in cur.selectedTags) cur.selectedTags - tag else cur.selectedTags + tag
            cur.copy(
                selectedTags = next,
                filteredProfiles = filterProfiles(cur.allProfiles, cur.searchQuery, next),
            )
        }
    }

    fun clearFilters() {
        _uiState.update { cur ->
            cur.copy(
                searchQuery = "",
                selectedTags = emptySet(),
                filteredProfiles = cur.allProfiles,
            )
        }
    }

    fun requestDelete(profile: BirthProfile) {
        _uiState.update { it.copy(pendingDelete = profile) }
    }

    fun cancelDelete() {
        _uiState.update { it.copy(pendingDelete = null) }
    }

    fun confirmDelete() {
        val target = _uiState.value.pendingDelete ?: return
        _uiState.update { it.copy(pendingDelete = null, isBusy = true) }
        viewModelScope.launch {
            val ok = profileRepository.deleteProfile(target.id)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (ok) "已删除「${target.name.ifBlank { "未命名" }}」" else null,
                    errorMessage = if (ok) null else "删除失败，请重试",
                )
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun clearChartFeedback(id: Long) {
        _uiState.update { cur ->
            if (cur.chartFeedback?.id == id) cur.copy(chartFeedback = null) else cur
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message, statusMessage = null) }
    }

    fun reportStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message, errorMessage = null) }
    }

    fun saveFromDraft(
        draft: InputDraft,
        name: String,
        tags: List<String>,
        note: String,
        saveAsNew: Boolean,
        onSaved: (BirthProfile) -> Unit,
    ) {
        val year = InputStateStore.parseIntStrict(draft.year)
        val month = InputStateStore.parseIntStrict(draft.month)
        val day = InputStateStore.parseIntStrict(draft.day)
        val hour = InputStateStore.parseIntStrict(draft.hour)
        val minute = InputStateStore.parseIntStrict(draft.minute)
        if (year == null || month == null || day == null || hour == null || minute == null) {
            val msg = "出生时间不完整，无法保存档案"
            _uiState.update {
                it.copy(
                    errorMessage = msg,
                    statusMessage = null,
                    chartFeedback = ChartFeedback(++feedbackSeq, msg, isError = true),
                )
            }
            return
        }

        val parsedManualLon = if (draft.placeMode == PlaceMode.MANUAL_LONGITUDE) {
            InputStateStore.parseManualLongitude(draft.longitudeText, draft.longitudeHemisphere)
        } else {
            null
        }
        if (draft.placeMode == PlaceMode.MANUAL_LONGITUDE && parsedManualLon == null) {
            val msg = "经度无效，无法保存档案"
            _uiState.update {
                it.copy(
                    errorMessage = msg,
                    statusMessage = null,
                    chartFeedback = ChartFeedback(++feedbackSeq, msg, isError = true),
                )
            }
            return
        }

        val now = nowMsProvider()
        val existingId = if (saveAsNew) null else draft.activeProfileId
        val existing = existingId?.let { id -> _uiState.value.allProfiles.firstOrNull { it.id == id } }
        val profileId = existing?.id ?: idGenerator()
        val createdAt = existing?.createdAtEpochMs ?: now
        val cleanedTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        val (placeId, placeName, placePath, lon, tz, dst, dstOverride) = when (draft.placeMode) {
            PlaceMode.SELECT_PLACE -> {
                val sel = draft.selectedPlace
                PlaceSaveTuple(
                    placeId = sel?.placeId,
                    placeName = sel?.displayName.orEmpty(),
                    placePath = sel?.adminPath.orEmpty(),
                    lon = sel?.longitude,
                    tz = sel?.timeZone ?: TimeZoneSpec.ChinaMainlandUtc8,
                    dst = if (sel?.isChinaMainland == true) draft.daylightSaving else false,
                    dstOverride = if (sel?.isOverseasIana == true) {
                        when (draft.overseasDstChoice) {
                            OverseasDstChoice.AUTO -> null
                            OverseasDstChoice.FORCE_ON -> true
                            OverseasDstChoice.FORCE_OFF -> false
                        }
                    } else null,
                )
            }
            PlaceMode.MANUAL_LONGITUDE -> {
                val label = parsedManualLon!!.let {
                    val h = if (it.signum() < 0) "西经" else "东经"
                    "$h${it.abs().stripTrailingZeros().toPlainString()}°"
                }
                val isIana = draft.manualTimeZone is TimeZoneSpec.Iana
                PlaceSaveTuple(
                    placeId = null,
                    placeName = label,
                    placePath = label,
                    lon = parsedManualLon,
                    tz = draft.manualTimeZone,
                    dst = if (isIana) false else draft.daylightSaving,
                    dstOverride = if (isIana) {
                        when (draft.overseasDstChoice) {
                            OverseasDstChoice.AUTO -> null
                            OverseasDstChoice.FORCE_ON -> true
                            OverseasDstChoice.FORCE_OFF -> false
                        }
                    } else null,
                )
            }
            PlaceMode.DIRECT_SOLAR -> PlaceSaveTuple(
                placeId = null,
                placeName = "直接真太阳时",
                placePath = "直接真太阳时",
                lon = null,
                tz = TimeZoneSpec.ChinaMainlandUtc8,
                dst = false,
                dstOverride = null,
            )
        }

        val profile = BirthProfile(
            id = profileId,
            name = name.trim().ifBlank { "未命名" },
            gender = draft.gender,
            calendarMode = draft.calendarMode,
            year = year,
            month = month,
            day = day,
            leapMonth = if (draft.calendarMode == CalendarMode.LUNAR) draft.leapMonth else false,
            hour = hour,
            minute = minute,
            placeMode = draft.placeMode,
            placeId = placeId,
            placeName = placeName,
            placeAdminPath = placePath,
            longitude = lon,
            timeZone = tz,
            daylightSaving = dst,
            dstOverride = dstOverride,
            tags = cleanedTags,
            note = note.trim(),
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = now,
            placeNeedsReselect = draft.placeMode == PlaceMode.SELECT_PLACE && draft.selectedPlace == null,
        )

        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            when (val outcome = profileRepository.saveProfile(profile)) {
                is ProfileSaveOutcome.Success -> {
                    val msg = "已保存「${outcome.profile.name}」"
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = msg,
                            errorMessage = null,
                            chartFeedback = ChartFeedback(++feedbackSeq, msg, isError = false),
                        )
                    }
                    onSaved(outcome.profile)
                }
                is ProfileSaveOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = outcome.reason,
                            statusMessage = null,
                            chartFeedback = ChartFeedback(++feedbackSeq, outcome.reason, isError = true),
                        )
                    }
                }
            }
        }
    }

    suspend fun exportJsonBytes(): ByteArray {
        val profiles = requireReadyNonEmptyProfiles()
        return withContext(ioDispatcher) { ProfileJsonCodec.encode(profiles) }
    }

    suspend fun exportCsvBytes(): ByteArray {
        val profiles = requireReadyNonEmptyProfiles()
        return withContext(ioDispatcher) { ProfileCsvCodec.encode(profiles) }
    }

    private suspend fun requireReadyNonEmptyProfiles(): List<BirthProfile> {
        // Activity 重建后 SAF 回调可能早于异步初始化完成；等待读盘就绪并确认非空后再允许写出，防止误导生成空备份。
        profileRepository.loadIfNeeded()
        return when (val load = profileRepository.state.value) {
            ProfilesLoadState.Loading -> error("档案库仍在读取中，请稍后重试")
            is ProfilesLoadState.Failed -> error(load.reason)
            is ProfilesLoadState.Ready -> {
                if (load.profiles.isEmpty()) error("当前没有可导出的档案")
                load.profiles
            }
        }
    }

    // 导入自动识别 JSON（首个非空白字节为 '{'）与 CSV；整体校验通过后才检查冲突或写入。
    fun inspectImportBytes(bytes: ByteArray) {
        if (_uiState.value.loadState !is ProfilesLoadState.Ready) {
            reportError("档案库尚未就绪，已拒绝导入")
            return
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            try {
                val (formatLabel, incoming) = withContext(ioDispatcher) {
                    val text = ProfileJsonCodec.decodeStrictUtf8(bytes).trimStart()
                    if (text.startsWith("{")) {
                        "JSON" to ProfileJsonCodec.decode(bytes)
                    } else {
                        "CSV" to ProfileCsvCodec.decode(
                            bytes = bytes,
                            placeRepository = placeRepository,
                            nowEpochMs = nowMsProvider(),
                            idGenerator = idGenerator,
                        )
                    }
                }
                val existingIds = _uiState.value.allProfiles.mapTo(HashSet()) { it.id }
                val conflictCount = incoming.count { it.id in existingIds }
                val newCount = incoming.size - conflictCount
                val reselectCount = incoming.count { it.placeNeedsReselect }

                if (conflictCount > 0) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingImport = ProfileImportPreview(
                                formatLabel = formatLabel,
                                incoming = incoming,
                                conflictCount = conflictCount,
                                newCount = newCount,
                                reselectCount = reselectCount,
                            ),
                        )
                    }
                } else {
                    executeImport(incoming, ImportConflictStrategy.SKIP_EXISTING, reselectCount, formatLabel)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProfileFormatException) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "导入失败（未修改现有档案）：${e.message}") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "导入失败：${e.message ?: "文件解析异常"}") }
            }
        }
    }

    fun cancelImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    fun confirmImport(strategy: ImportConflictStrategy) {
        val preview = _uiState.value.pendingImport ?: return
        _uiState.update { it.copy(pendingImport = null, isBusy = true) }
        viewModelScope.launch {
            executeImport(preview.incoming, strategy, preview.reselectCount, preview.formatLabel)
        }
    }

    private suspend fun executeImport(
        incoming: List<BirthProfile>,
        strategy: ImportConflictStrategy,
        reselectCount: Int,
        formatLabel: String,
    ) {
        val outcome = profileRepository.importProfiles(incoming, strategy)
        if (outcome.error != null) {
            _uiState.update { it.copy(isBusy = false, errorMessage = outcome.error) }
            return
        }
        val msg = buildString {
            append("$formatLabel 导入完成：新增 ${outcome.importedCount} 条")
            if (outcome.overwrittenCount > 0) append("，覆盖 ${outcome.overwrittenCount} 条")
            if (outcome.skippedCount > 0) append("，跳过 ${outcome.skippedCount} 条")
            if (reselectCount > 0) append("（其中 $reselectCount 条地点需重选）")
        }
        _uiState.update { it.copy(isBusy = false, statusMessage = msg, errorMessage = null) }
    }

    private data class PlaceSaveTuple(
        val placeId: String?,
        val placeName: String,
        val placePath: String,
        val lon: java.math.BigDecimal?,
        val tz: TimeZoneSpec,
        val dst: Boolean,
        val dstOverride: Boolean?,
    )

    companion object {
        private fun filterProfiles(
            all: List<BirthProfile>,
            query: String,
            selectedTags: Set<String>,
        ): List<BirthProfile> {
            val q = query.trim().lowercase(Locale.ROOT)
            return all.filter { p ->
                val matchesTags = selectedTags.isEmpty() || selectedTags.all { it in p.tags }
                val matchesQuery = q.isEmpty() ||
                    p.name.lowercase(Locale.ROOT).contains(q) ||
                    p.note.lowercase(Locale.ROOT).contains(q) ||
                    p.tags.any { it.lowercase(Locale.ROOT).contains(q) } ||
                    p.placeName.lowercase(Locale.ROOT).contains(q)
                matchesTags && matchesQuery
            }
        }
    }
}
