package io.github.etherealvoyage.bazi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.etherealvoyage.bazi.data.ProfileJsonCodec
import io.github.etherealvoyage.bazi.ui.AppRoot
import io.github.etherealvoyage.bazi.ui.AppViewModel
import io.github.etherealvoyage.bazi.ui.ArchiveViewModel
import io.github.etherealvoyage.bazi.ui.PlacePickerUiState
import io.github.etherealvoyage.bazi.ui.archive.ArchiveScreen
import io.github.etherealvoyage.bazi.ui.archive.SaveProfileDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// 入口只负责系统窗口、SAF 系统文件选择器（零存储权限）与状态连接。
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as BaziApplication).container
        val appViewModel = ViewModelProvider(this, container.viewModelFactory)[AppViewModel::class.java]
        val archiveViewModel = ViewModelProvider(this, container.viewModelFactory)[ArchiveViewModel::class.java]
        val pickerController = appViewModel.placeSearchController

        setContent {
            val state by appViewModel.uiState.collectAsStateWithLifecycle()
            val archiveState by archiveViewModel.uiState.collectAsStateWithLifecycle()
            val pickerFlow = remember(pickerController) {
                pickerController?.state ?: MutableStateFlow(PlacePickerUiState())
            }
            val pickerState by pickerFlow.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            var showSaveDialog by remember { mutableStateOf(false) }

            val exportCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/csv"),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        val bytes = archiveViewModel.exportCsvBytes()
                        withContext(Dispatchers.IO) {
                            contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                ?: error("无法打开目标文件")
                        }
                        archiveViewModel.reportStatus("已导出 CSV 表格")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        archiveViewModel.reportError("导出 CSV 失败：${e.message ?: "写入异常"}")
                    }
                }
            }

            val exportJsonLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json"),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        val bytes = archiveViewModel.exportJsonBytes()
                        withContext(Dispatchers.IO) {
                            contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                ?: error("无法打开目标文件")
                        }
                        archiveViewModel.reportStatus("已导出 JSON 备份")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        archiveViewModel.reportError("导出 JSON 失败：${e.message ?: "写入异常"}")
                    }
                }
            }

            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        val bytes = withContext(Dispatchers.IO) {
                            contentResolver.openInputStream(uri)?.use { stream ->
                                ProfileJsonCodec.readBytesWithLimit(stream)
                            } ?: error("无法读取所选文件")
                        }
                        archiveViewModel.inspectImportBytes(bytes)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        archiveViewModel.reportError("读取导入文件失败：${e.message ?: "文件异常"}")
                    }
                }
            }

            AppRoot(
                state = state,
                pickerState = pickerState,
                onSelectMainTab = appViewModel::selectMainTab,
                onNameChange = appViewModel::updateName,
                onYearChange = appViewModel::updateYear,
                onMonthChange = appViewModel::updateMonth,
                onDayChange = appViewModel::updateDay,
                onHourChange = appViewModel::updateHour,
                onMinuteChange = appViewModel::updateMinute,
                onFillCurrentTime = appViewModel::fillCurrentTime,
                onLongitudeChange = appViewModel::updateLongitude,
                onHemisphereChange = appViewModel::updateLongitudeHemisphere,
                onManualTimeZoneChange = appViewModel::updateManualTimeZone,
                onGenderChange = appViewModel::updateGender,
                onCalendarModeChange = appViewModel::updateCalendarMode,
                onLeapMonthChange = appViewModel::updateLeapMonth,
                onPlaceModeChange = appViewModel::updatePlaceMode,
                onOpenPlacePicker = { pickerController?.open() },
                onDismissPlacePicker = { pickerController?.close() },
                onPlaceQueryChange = { q -> pickerController?.updateQuery(q) },
                onPlaceScopeChange = { s -> pickerController?.updateScope(s) },
                onPlaceProvinceClick = { prov ->
                    pickerController?.selectProvince(prov) { appViewModel.selectPlace(it) }
                },
                onPlaceCityClick = { city ->
                    pickerController?.selectCity(city) { appViewModel.selectPlace(it) }
                },
                onPlaceCountryClick = { cc -> pickerController?.selectCountry(cc) },
                onPlaceNavigateUp = { pickerController?.navigateUp() },
                onPickPlace = appViewModel::selectPlace,
                onDaylightSavingChange = appViewModel::updateDaylightSaving,
                onOverseasDstChoiceChange = appViewModel::updateOverseasDstChoice,
                onSubmit = appViewModel::submit,
                onOpenInput = appViewModel::openInput,
                onCloseChart = appViewModel::closeChart,
                onOpenSettings = appViewModel::openSettings,
                onCloseSettings = appViewModel::closeSettings,
                onSelectLuckStep = appViewModel::selectLuckStep,
                onSelectFlowYear = appViewModel::selectFlowYear,
                onJumpToToday = appViewModel::jumpToToday,
                onToggleSixPillars = appViewModel::setShowSixPillars,
                onLoadMoreFortunes = appViewModel::loadMoreFortunes,
                onSaveChartClick = { showSaveDialog = true },
                onZiHourRuleChange = appViewModel::updateZiHourRule,
                onAppearanceModeChange = appViewModel::updateAppearanceMode,
                chartFeedback = archiveState.chartFeedback,
                onDismissChartFeedback = archiveViewModel::clearChartFeedback,
                overlayContent = {
                    if (showSaveDialog) {
                        SaveProfileDialog(
                            initialName = state.activeChartMeta.name.ifBlank { state.draft.name },
                            initialTags = state.activeChartMeta.tags.ifEmpty { state.draft.activeProfileTags },
                            initialNote = state.activeChartMeta.note.ifBlank { state.draft.activeProfileNote },
                            existingTags = archiveState.availableTags,
                            isExistingProfile = state.activeChartMeta.profileId != null,
                            onDismiss = { showSaveDialog = false },
                            onConfirm = { name, tags, note, saveAsNew ->
                                val draftSnapshot = state.draft
                                val submittedSnapshot = state.lastSubmittedInput
                                val metaSnapshot = state.activeChartMeta
                                showSaveDialog = false
                                archiveViewModel.saveFromDraft(
                                    draft = draftSnapshot,
                                    name = name,
                                    tags = tags,
                                    note = note,
                                    saveAsNew = saveAsNew,
                                    onSaved = { saved ->
                                        appViewModel.markActiveProfileSaved(
                                            expectedDraft = draftSnapshot,
                                            expectedSubmittedInput = submittedSnapshot,
                                            expectedChartMeta = metaSnapshot,
                                            profileId = saved.id,
                                            name = saved.name,
                                            tags = saved.tags,
                                            note = saved.note,
                                        )
                                    },
                                )
                            },
                        )
                    }
                },
                archiveContent = {
                    ArchiveScreen(
                        state = archiveState,
                        onSearchQueryChange = archiveViewModel::updateSearchQuery,
                        onToggleTag = archiveViewModel::toggleTag,
                        onClearFilters = archiveViewModel::clearFilters,
                        onNewProfile = appViewModel::startNewInput,
                        onOpenProfile = { profile ->
                            val autoSubmit = !profile.placeNeedsReselect
                            appViewModel.openSavedDraft(profile.toInputDraft(), autoSubmit = autoSubmit)
                            if (profile.placeNeedsReselect) {
                                pickerController?.open()
                            }
                        },
                        onEditProfile = { profile ->
                            appViewModel.openSavedDraft(profile.toInputDraft(), autoSubmit = false)
                        },
                        onRequestDelete = archiveViewModel::requestDelete,
                        onCancelDelete = archiveViewModel::cancelDelete,
                        onConfirmDelete = archiveViewModel::confirmDelete,
                        onExportCsv = {
                            exportCsvLauncher.launch("涉川八字档案-${LocalDate.now()}.csv")
                        },
                        onExportJson = {
                            exportJsonLauncher.launch("涉川八字备份-${LocalDate.now()}.json")
                        },
                        onImportClick = {
                            importLauncher.launch(arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                        },
                        onConfirmImport = archiveViewModel::confirmImport,
                        onCancelImport = archiveViewModel::cancelImport,
                        onDismissMessage = archiveViewModel::clearMessages,
                    )
                },
            )
        }
    }
}
