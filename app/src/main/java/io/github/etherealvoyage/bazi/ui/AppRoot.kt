package io.github.etherealvoyage.bazi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.etherealvoyage.bazi.R
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.data.AppearanceMode
import io.github.etherealvoyage.bazi.data.CountryGroup
import io.github.etherealvoyage.bazi.data.PlaceRecord
import io.github.etherealvoyage.bazi.ui.chart.ChartScreen
import io.github.etherealvoyage.bazi.ui.input.InputScreen
import io.github.etherealvoyage.bazi.ui.input.PlacePickerSheet
import io.github.etherealvoyage.bazi.ui.settings.SettingsScreen
import io.github.etherealvoyage.bazi.ui.theme.BaziAppBackdrop
import io.github.etherealvoyage.bazi.ui.theme.BaziTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    state: AppUiState,
    pickerState: PlacePickerUiState,
    onSelectMainTab: (MainTab) -> Unit,
    onNameChange: (String) -> Unit,
    onYearChange: (String) -> Unit,
    onMonthChange: (String) -> Unit,
    onDayChange: (String) -> Unit,
    onHourChange: (String) -> Unit,
    onMinuteChange: (String) -> Unit,
    onFillCurrentTime: () -> Unit,
    onLongitudeChange: (String) -> Unit,
    onHemisphereChange: (LongitudeHemisphere) -> Unit,
    onManualTimeZoneChange: (TimeZoneSpec) -> Unit,
    onGenderChange: (Gender) -> Unit,
    onCalendarModeChange: (CalendarMode) -> Unit,
    onLeapMonthChange: (Boolean) -> Unit,
    onPlaceModeChange: (PlaceMode) -> Unit,
    onOpenPlacePicker: () -> Unit,
    onDismissPlacePicker: () -> Unit,
    onPlaceQueryChange: (String) -> Unit,
    onPlaceScopeChange: (PlaceBrowseScope) -> Unit,
    onPlaceProvinceClick: (PlaceRecord) -> Unit,
    onPlaceCityClick: (PlaceRecord) -> Unit,
    onPlaceCountryClick: (CountryGroup) -> Unit,
    onPlaceNavigateUp: () -> Unit,
    onPickPlace: (PlaceRecord) -> Unit,
    onDaylightSavingChange: (Boolean) -> Unit,
    onOverseasDstChoiceChange: (OverseasDstChoice) -> Unit,
    onSubmit: () -> Unit,
    onOpenInput: () -> Unit,
    onCloseChart: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onSelectLuckStep: (Int) -> Unit,
    onSelectFlowYear: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onToggleSixPillars: (Boolean) -> Unit,
    onLoadMoreFortunes: () -> Unit,
    onSaveChartClick: () -> Unit,
    onZiHourRuleChange: (ZiHourRule) -> Unit,
    onAppearanceModeChange: (AppearanceMode) -> Unit,
    chartFeedback: ChartFeedback? = null,
    onDismissChartFeedback: (Long) -> Unit = {},
    overlayContent: @Composable () -> Unit = {},
    archiveContent: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "档案库将在下一阶段接入",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    },
) {
    BaziTheme(appearanceMode = state.appearanceMode) {
        val ext = BaziTheme.extendedColors
        BackHandler(enabled = state.currentScreen == Screen.CHART) {
            onCloseChart()
        }
        BackHandler(enabled = state.currentScreen == Screen.SETTINGS) {
            onCloseSettings()
        }

        BaziAppBackdrop {
            when (state.currentScreen) {
                Screen.CHART -> ChartScreen(
                    state = state,
                    onBack = onCloseChart,
                    onSaveClick = onSaveChartClick,
                    onEditClick = onOpenInput,
                    onSelectLuckStep = onSelectLuckStep,
                    onSelectFlowYear = onSelectFlowYear,
                    onJumpToToday = onJumpToToday,
                    onToggleSixPillars = onToggleSixPillars,
                    onLoadMoreFortunes = onLoadMoreFortunes,
                    feedback = chartFeedback,
                    onDismissFeedback = onDismissChartFeedback,
                )
                Screen.SETTINGS -> SettingsScreen(
                    state = state,
                    onBack = onCloseSettings,
                    onZiHourRuleChange = onZiHourRuleChange,
                    onAppearanceModeChange = onAppearanceModeChange,
                )
                Screen.MAIN -> {
                    val navItemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        topBar = {
                            Column {
                                TopAppBar(
                                    title = { Text(stringResource(R.string.app_name)) },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = ext.topBarBackground,
                                        titleContentColor = ext.topBarContent,
                                        actionIconContentColor = ext.topBarContent,
                                    ),
                                    actions = {
                                        IconButton(onClick = onOpenSettings) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_settings),
                                                contentDescription = "设置",
                                            )
                                        }
                                    },
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)
                            }
                        },
                        bottomBar = {
                            Column {
                                HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)
                                NavigationBar(containerColor = ext.bottomBarBackground) {
                                    val inputSelected = state.mainTab == MainTab.INPUT
                                    NavigationBarItem(
                                        selected = inputSelected,
                                        onClick = { onSelectMainTab(MainTab.INPUT) },
                                        colors = navItemColors,
                                        icon = {
                                            Icon(
                                                painter = painterResource(
                                                    if (inputSelected) R.drawable.ic_compass_filled else R.drawable.ic_compass,
                                                ),
                                                contentDescription = null,
                                            )
                                        },
                                        label = { Text("排盘") },
                                    )
                                    val archiveSelected = state.mainTab == MainTab.ARCHIVE
                                    NavigationBarItem(
                                        selected = archiveSelected,
                                        onClick = { onSelectMainTab(MainTab.ARCHIVE) },
                                        colors = navItemColors,
                                        icon = {
                                            Icon(
                                                painter = painterResource(
                                                    if (archiveSelected) R.drawable.ic_folder else R.drawable.ic_folder_outlined,
                                                ),
                                                contentDescription = null,
                                            )
                                        },
                                        label = { Text("档案") },
                                    )
                                }
                            }
                        },
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            when (state.mainTab) {
                                MainTab.INPUT -> InputScreen(
                                    state = state,
                                    onNameChange = onNameChange,
                                    onYearChange = onYearChange,
                                    onMonthChange = onMonthChange,
                                    onDayChange = onDayChange,
                                    onHourChange = onHourChange,
                                    onMinuteChange = onMinuteChange,
                                    onFillCurrentTime = onFillCurrentTime,
                                    onLongitudeChange = onLongitudeChange,
                                    onHemisphereChange = onHemisphereChange,
                                    onManualTimeZoneChange = onManualTimeZoneChange,
                                    onGenderChange = onGenderChange,
                                    onCalendarModeChange = onCalendarModeChange,
                                    onLeapMonthChange = onLeapMonthChange,
                                    onPlaceModeChange = onPlaceModeChange,
                                    onOpenPlacePicker = onOpenPlacePicker,
                                    onDaylightSavingChange = onDaylightSavingChange,
                                    onOverseasDstChoiceChange = onOverseasDstChoiceChange,
                                    onSubmit = onSubmit,
                                )
                                MainTab.ARCHIVE -> archiveContent()
                            }
                        }
                    }
                }
            }
        }

        if (pickerState.isOpen && state.currentScreen == Screen.MAIN) {
            PlacePickerSheet(
                pickerState = pickerState,
                onDismiss = onDismissPlacePicker,
                onQueryChange = onPlaceQueryChange,
                onScopeChange = onPlaceScopeChange,
                onProvinceClick = onPlaceProvinceClick,
                onCityClick = onPlaceCityClick,
                onCountryClick = onPlaceCountryClick,
                onNavigateUp = onPlaceNavigateUp,
                onPickPlace = onPickPlace,
            )
        }

        overlayContent()
    }
}
