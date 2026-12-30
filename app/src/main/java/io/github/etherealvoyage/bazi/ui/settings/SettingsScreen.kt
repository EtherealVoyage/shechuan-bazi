package io.github.etherealvoyage.bazi.ui.settings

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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.etherealvoyage.bazi.R
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import io.github.etherealvoyage.bazi.data.AppearanceMode
import io.github.etherealvoyage.bazi.data.SettingsLoadState
import io.github.etherealvoyage.bazi.ui.AppUiState
import io.github.etherealvoyage.bazi.ui.DisplayMapper
import io.github.etherealvoyage.bazi.ui.theme.BaziPanelCard
import io.github.etherealvoyage.bazi.ui.theme.BaziTheme

// 设置页收敛为唯一宋瓷视觉方案，仅保留早晚子时两派、深浅模式与静态历法说明。
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onZiHourRuleChange: (ZiHourRule) -> Unit,
    onAppearanceModeChange: (AppearanceMode) -> Unit,
) {
    val readySettings = (state.settingsLoadState as? SettingsLoadState.Ready)?.settings
    val controlsEnabled = readySettings != null
    val ext = BaziTheme.extendedColors

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("设置") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ext.topBarBackground,
                        titleContentColor = ext.topBarContent,
                        navigationIconContentColor = ext.topBarContent,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = "返回",
                            )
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val loadState = state.settingsLoadState) {
                SettingsLoadState.Loading -> SettingsNoticeBanner("正在读取设置，请稍候…")
                is SettingsLoadState.Failed -> SettingsErrorBanner("${loadState.reason}\n原设置文件已保留未覆盖。")
                is SettingsLoadState.Ready -> Unit
            }

            state.settingsSaveError?.let { SettingsErrorBanner(it) }

            if (state.settingsSaving) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = "正在保存设置…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            SettingsSectionCard(title = "早晚子时规则") {
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(ZiHourRule.NEXT_DAY_AT_23, ZiHourRule.MIDNIGHT).forEach { rule ->
                        SettingsOptionRow(
                            title = DisplayMapper.ziHourRuleLabel(rule),
                            subtitle = DisplayMapper.ziHourRuleSubtitle(rule),
                            selected = readySettings?.ziHourRule == rule,
                            enabled = controlsEnabled,
                            onClick = { onZiHourRuleChange(rule) },
                        )
                    }
                }
            }

            SettingsSectionCard(title = "外观") {
                Column(modifier = Modifier.selectableGroup()) {
                    listOf(
                        AppearanceMode.SYSTEM to "跟随系统",
                        AppearanceMode.LIGHT to "浅色",
                        AppearanceMode.DARK to "深色",
                    ).forEach { (mode, label) ->
                        SettingsOptionRow(
                            title = label,
                            subtitle = null,
                            selected = readySettings?.appearanceMode == mode,
                            enabled = controlsEnabled,
                            onClick = { onAppearanceModeChange(mode) },
                        )
                    }
                }
            }

            SettingsSectionCard(title = "关于与历法说明") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "涉川八字 · 纯离线专业八字排盘工具（无联网权限、无存储权限）。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "日期范围：支持公历 1600-01-01 至 2200-12-31（避开 1582 改历错位，覆盖现代儿童百年大运）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "时区与夏令时：中国大陆固定按 UTC+8 与手动夏令时开关换算（1949 年前不建模历史时区）；海外城市按标准 IANA 时区自动折算历史夏令时，并支持手动覆盖。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "排盘与岁运口径：固定采用传统按秒折算比例（三天折一年），年龄按农历虚岁，大运年份标签按立春划年，生肖取年柱地支，流年按公历年列示，流月按十二节气划分；干支关系仅标客观字面关系与柱位，不判合化与吉凶。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "开源组件：tyme4j（MIT）；AndroidX / Jetpack Compose / Activity / Lifecycle（Apache-2.0）；Kotlin 标准库 / Kotlinx Coroutines / Kotlinx Serialization（Apache-2.0）；传递依赖 Guava listenablefuture / JetBrains annotations / JSpecify（Apache-2.0）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "地区数据来源与致谢：xiangyuecn/AreaCity-JsSpider-StatsGov（MIT，坐标已由 GCJ-02 转为 WGS-84）；yescallop/areacodes（CC0 1.0）；GeoNames cities15000 / countryInfo / admin1CodesASCII（CC BY 4.0，geonames.org，经筛选重组为离线索引；许可详见 creativecommons.org/licenses/by/4.0/）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    BaziPanelCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            content()
        }
    }
}

@Composable
private fun SettingsOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, enabled = enabled, onClick = null)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsNoticeBanner(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(text = text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SettingsErrorBanner(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(12.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
