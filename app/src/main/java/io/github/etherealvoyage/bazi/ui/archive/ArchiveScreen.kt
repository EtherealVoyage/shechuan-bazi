package io.github.etherealvoyage.bazi.ui.archive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.etherealvoyage.bazi.R
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.data.BirthProfile
import io.github.etherealvoyage.bazi.data.ImportConflictStrategy
import io.github.etherealvoyage.bazi.data.ProfilesLoadState
import io.github.etherealvoyage.bazi.ui.ArchiveUiState
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.DisplayMapper
import io.github.etherealvoyage.bazi.ui.theme.BaziPanelCard
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArchiveScreen(
    state: ArchiveUiState,
    onSearchQueryChange: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onClearFilters: () -> Unit,
    onNewProfile: () -> Unit,
    onOpenProfile: (BirthProfile) -> Unit,
    onEditProfile: (BirthProfile) -> Unit,
    onRequestDelete: (BirthProfile) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onImportClick: () -> Unit,
    onConfirmImport: (ImportConflictStrategy) -> Unit,
    onCancelImport: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showExportMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 搜索框
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("搜姓名、备注、标签或地点") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "清空",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )

        // 操作栏：新建 / 导出 / 导入
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onNewProfile,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("新建")
            }

            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { showExportMenu = true },
                    enabled = state.allProfiles.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_upload),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("导出")
                }
                DropdownMenu(
                    expanded = showExportMenu,
                    onDismissRequest = { showExportMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("导出为 Excel 表格 (.csv)") },
                        onClick = {
                            showExportMenu = false
                            onExportCsv()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("导出为无损备份 (.json)") },
                        onClick = {
                            showExportMenu = false
                            onExportJson()
                        },
                    )
                }
            }

            OutlinedButton(
                onClick = onImportClick,
                enabled = state.loadState is ProfilesLoadState.Ready,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("导入")
            }
        }

        // 单层多标签筛选条
        if (state.availableTags.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(items = state.availableTags, key = { it }) { tag ->
                    FilterChip(
                        selected = tag in state.selectedTags,
                        onClick = { onToggleTag(tag) },
                        label = { Text(tag) },
                    )
                }
                if (state.selectedTags.isNotEmpty() || state.searchQuery.isNotBlank()) {
                    item(key = "clear_filters") {
                        TextButton(onClick = onClearFilters) {
                            Text("清空筛选")
                        }
                    }
                }
            }
        }

        // 状态/错误提示条
        state.errorMessage?.let { msg ->
            BannerCard(
                text = msg,
                isError = true,
                onDismiss = onDismissMessage,
            )
        }
        state.statusMessage?.let { msg ->
            BannerCard(
                text = msg,
                isError = false,
                onDismiss = onDismissMessage,
            )
        }

        when (val load = state.loadState) {
            ProfilesLoadState.Loading -> {
                Text("正在读取档案库…", style = MaterialTheme.typography.bodyMedium)
            }
            is ProfilesLoadState.Failed -> {
                BannerCard(
                    text = "${load.reason}\n原档案文件已保护未被覆盖。",
                    isError = true,
                    onDismiss = null,
                )
            }
            is ProfilesLoadState.Ready -> {
                if (state.allProfiles.isEmpty()) {
                    BaziPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("还没有保存的档案", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "排盘后点击右上角「保存」，或点击上方「导入」从 CSV 表格 / JSON 备份恢复。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (state.filteredProfiles.isEmpty()) {
                    BaziPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("没有匹配的档案", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = onClearFilters) {
                                Text("重置搜索与标签")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(items = state.filteredProfiles, key = { it.id }) { profile ->
                            ProfileCard(
                                profile = profile,
                                onOpen = { onOpenProfile(profile) },
                                onEdit = { onEditProfile(profile) },
                                onDelete = { onRequestDelete(profile) },
                            )
                        }
                    }
                }
            }
        }
    }

    // 删除二次确认弹窗
    state.pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = onCancelDelete,
            title = { Text("删除档案") },
            text = { Text("确定要删除「${target.name.ifBlank { "未命名" }}」吗？此操作无法撤销。") },
            confirmButton = {
                Button(onClick = onConfirmDelete) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelDelete) {
                    Text("取消")
                }
            },
        )
    }

    // 导入同 ID 冲突策略弹窗
    state.pendingImport?.let { preview ->
        AlertDialog(
            onDismissRequest = onCancelImport,
            title = { Text("发现重复档案 ID") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${preview.formatLabel} 文件共 ${preview.incoming.size} 条：新增 ${preview.newCount} 条，与本机已有 ID 冲突 ${preview.conflictCount} 条。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (preview.reselectCount > 0) {
                        Text(
                            text = "另有 ${preview.reselectCount} 条外部地区存在重名或未匹配，导入后会标记「地点需重选」。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = { onConfirmImport(ImportConflictStrategy.SKIP_EXISTING) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("仅导入新增（默认保留本机已有）")
                    }
                    OutlinedButton(
                        onClick = { onConfirmImport(ImportConflictStrategy.OVERWRITE_EXISTING) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("用备份覆盖同 ID 档案")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelImport) {
                    Text("取消")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileCard(
    profile: BirthProfile,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateLine = when (profile.calendarMode) {
        CalendarMode.SOLAR -> String.format(
            Locale.ROOT,
            "公历 %04d-%02d-%02d %02d:%02d",
            profile.year, profile.month, profile.day, profile.hour, profile.minute,
        )
        CalendarMode.LUNAR -> String.format(
            Locale.ROOT,
            "农历 %s %02d:%02d",
            DisplayMapper.formatTraditionalLunar(LunarDate(profile.year, profile.month, profile.day, profile.leapMonth)),
            profile.hour, profile.minute,
        )
    }

    BaziPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = profile.name.ifBlank { "未命名" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = DisplayMapper.genderTitleLabel(profile.gender),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (profile.placeNeedsReselect) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Text(
                                text = "地点需重选",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "$dateLine · ${profile.placeName.ifBlank { "未指定地点" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (profile.note.isNotBlank()) {
                    Text(
                        text = profile.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                    )
                }
                if (profile.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        profile.tags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            IconButton(onClick = onEdit) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = "编辑",
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "删除",
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun BannerCard(
    text: String,
    isError: Boolean,
    onDismiss: (() -> Unit)?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "关闭提示",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
