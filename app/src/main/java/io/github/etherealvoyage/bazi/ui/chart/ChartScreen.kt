package io.github.etherealvoyage.bazi.ui.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.etherealvoyage.bazi.R
import io.github.etherealvoyage.bazi.data.SettingsLoadState
import io.github.etherealvoyage.bazi.ui.AppUiState
import io.github.etherealvoyage.bazi.ui.CalculationState
import io.github.etherealvoyage.bazi.ui.ChartFeedback
import io.github.etherealvoyage.bazi.ui.theme.BaziTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onSaveClick: () -> Unit,
    onEditClick: () -> Unit,
    onSelectLuckStep: (Int) -> Unit,
    onSelectFlowYear: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onToggleSixPillars: (Boolean) -> Unit,
    onLoadMoreFortunes: () -> Unit,
    feedback: ChartFeedback? = null,
    onDismissFeedback: (Long) -> Unit = {},
) {
    val chart = state.lastChart
    val settingsLoading = state.settingsLoadState is SettingsLoadState.Loading
    val isLoading = state.calculationState is CalculationState.Loading
    val titleText = state.activeChartMeta.name.ifBlank { "命盘" }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedback?.id) {
        val current = feedback ?: return@LaunchedEffect
        try {
            snackbarHostState.showSnackbar(
                message = current.message,
                actionLabel = if (current.isError) "知道了" else null,
                withDismissAction = !current.isError,
                duration = if (current.isError) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        } finally {
            onDismissFeedback(current.id)
        }
    }

    val ext = BaziTheme.extendedColors
    val topBarActionColors = ButtonDefaults.textButtonColors(contentColor = ext.topBarContent)
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                val isError = feedback?.isError == true
                Snackbar(
                    snackbarData = data,
                    containerColor = if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.inverseSurface
                    },
                    contentColor = if (isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.inverseOnSurface
                    },
                    actionColor = if (isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.inversePrimary
                    },
                    dismissActionContentColor = if (isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.inverseOnSurface
                    },
                )
            }
        },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(titleText) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ext.topBarBackground,
                        titleContentColor = ext.topBarContent,
                        navigationIconContentColor = ext.topBarContent,
                        actionIconContentColor = ext.topBarContent,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = "返回",
                            )
                        }
                    },
                    actions = {
                        if (chart != null) {
                            TextButton(onClick = onSaveClick, colors = topBarActionColors) {
                                Text("保存")
                            }
                            TextButton(onClick = onEditClick, colors = topBarActionColors) {
                                Text("修改")
                            }
                        }
                    },
                )
                HorizontalDivider(thickness = 0.5.dp, color = ext.hairlineDivider)
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.settingsLoadState is SettingsLoadState.Failed) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        text = "${state.settingsLoadState.reason}\n原设置文件已保留未覆盖。",
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (isLoading || settingsLoading) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (settingsLoading) "正在读取设置…" else "正在计算…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            if (state.calculationState is CalculationState.Error) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        text = state.calculationState.message,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (chart != null) {
                ChartHeaderCard(chart = chart, meta = state.activeChartMeta)
                FourPillarsCard(
                    chart = chart,
                    fortuneOverlay = state.fortuneOverlay,
                    showSixPillars = state.showSixPillars,
                    onToggleSixPillars = onToggleSixPillars,
                )
                LuckSectionCard(
                    chart = chart,
                    fortuneOverlay = state.fortuneOverlay,
                    selectedLuckIndex = state.selectedLuckIndex,
                    selectedFlowYear = state.selectedFlowYear,
                    canJumpToToday = state.canJumpToToday,
                    jumpToTodayTrigger = state.jumpToTodayTrigger,
                    isLoading = isLoading,
                    onSelectLuckStep = onSelectLuckStep,
                    onSelectFlowYear = onSelectFlowYear,
                    onJumpToToday = onJumpToToday,
                    onLoadMoreFortunes = onLoadMoreFortunes,
                )
                AuxiliaryRelationsCard(
                    chart = chart,
                    fortuneOverlay = state.fortuneOverlay,
                )
            } else if (!isLoading && !settingsLoading) {
                Text(text = "尚未生成盘面", style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onBack) { Text("返回") }
            }
        }
    }
}
