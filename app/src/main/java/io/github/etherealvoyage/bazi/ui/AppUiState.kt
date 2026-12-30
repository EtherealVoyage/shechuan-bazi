package io.github.etherealvoyage.bazi.ui

import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalculationSettings
import io.github.etherealvoyage.bazi.core.model.ChartResult
import io.github.etherealvoyage.bazi.core.model.FortuneOverlay
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.InputIssue
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.data.AppearanceMode
import io.github.etherealvoyage.bazi.data.SettingsLoadState
import java.math.BigDecimal

enum class Screen { MAIN, CHART, SETTINGS }

enum class MainTab { INPUT, ARCHIVE }

enum class CalendarMode { SOLAR, LUNAR }

enum class PlaceMode { SELECT_PLACE, MANUAL_LONGITUDE, DIRECT_SOLAR }

enum class LongitudeHemisphere { EAST, WEST }

enum class OverseasDstChoice { AUTO, FORCE_ON, FORCE_OFF }

data class SelectedPlaceDraft(
    val placeId: String,
    val displayName: String,
    val adminPath: String,
    val longitude: BigDecimal,
    val timeZone: TimeZoneSpec,
) {
    val isChinaMainland: Boolean get() = timeZone == TimeZoneSpec.ChinaMainlandUtc8
    val isOverseasIana: Boolean get() = timeZone is TimeZoneSpec.Iana
}

// 未提交的表单草稿；默认“选择地区”，经度保持为空不预填 120°。
data class InputDraft(
    val name: String = "",
    val year: String = "",
    val month: String = "",
    val day: String = "",
    val hour: String = "",
    val minute: String = "",
    val leapMonth: Boolean = false,
    val gender: Gender = Gender.MALE,
    val calendarMode: CalendarMode = CalendarMode.SOLAR,
    val placeMode: PlaceMode = PlaceMode.SELECT_PLACE,
    val selectedPlace: SelectedPlaceDraft? = null,
    val longitudeText: String = "",
    val longitudeHemisphere: LongitudeHemisphere = LongitudeHemisphere.EAST,
    val manualTimeZone: TimeZoneSpec = TimeZoneSpec.ChinaMainlandUtc8,
    val daylightSaving: Boolean = false,
    val overseasDstChoice: OverseasDstChoice = OverseasDstChoice.AUTO,
    val activeProfileId: String? = null,
    val activeProfileTags: List<String> = emptyList(),
    val activeProfileNote: String = "",
)

sealed interface CalculationState {
    data object Idle : CalculationState
    data object Loading : CalculationState
    data class Success(val chart: ChartResult) : CalculationState
    data class Invalid(val issues: List<InputIssue>) : CalculationState
    data class Error(val message: String) : CalculationState
}

const val LUCK_BEFORE_START_INDEX: Int = -1

// 用于核对返回结果是否仍属于最新请求，防止异步晚返回覆盖新输入或新设置。
data class CalculationKey(
    val input: BirthInput,
    val resolvedCountyLongitude: BigDecimal?,
    val settings: CalculationSettings,
    val fortunesThroughIndex: Int,
)

// 当前已排盘面关联的展示元数据（姓名、出生地名、档案 ID/标签/备注）。
data class ActiveChartMeta(
    val name: String = "",
    val placeDisplay: String = "",
    val profileId: String? = null,
    val tags: List<String> = emptyList(),
    val note: String = "",
)

data class AppUiState(
    val currentScreen: Screen = Screen.MAIN,
    val mainTab: MainTab = MainTab.INPUT,
    val draft: InputDraft = InputDraft(),
    val inputFormatErrors: Map<InputField, String> = emptyMap(),
    val lastSubmittedInput: BirthInput? = null,
    val lastSubmittedLongitude: BigDecimal? = null,
    val activeChartMeta: ActiveChartMeta = ActiveChartMeta(),
    val isDirty: Boolean = false,
    val calculationState: CalculationState = CalculationState.Idle,
    // 单独保留上一份有效盘面，方便用户修改草稿但尚未重算时继续核对。
    val lastChart: ChartResult? = null,
    val fortunesThroughIndex: Int = 9,
    // -1 表示选中“起运前”，0 及以上对应大运步序号。
    val selectedLuckIndex: Int = 0,
    val selectedFlowYear: Int? = null,
    val showSixPillars: Boolean = false,
    val fortuneOverlay: FortuneOverlay? = null,
    val canJumpToToday: Boolean = false,
    val jumpToTodayTrigger: Long = 0L,
    val settingsLoadState: SettingsLoadState = SettingsLoadState.Loading,
    val settingsSaveError: String? = null,
    val settingsSaving: Boolean = false,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
)
