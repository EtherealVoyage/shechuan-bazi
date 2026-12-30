package io.github.etherealvoyage.bazi.ui.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaveProfileDialog(
    initialName: String,
    initialTags: List<String>,
    initialNote: String,
    existingTags: List<String>,
    isExistingProfile: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, tags: List<String>, note: String, saveAsNew: Boolean) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var tagsText by remember(initialTags) { mutableStateOf(initialTags.joinToString("，")) }
    var note by remember(initialNote) { mutableStateOf(initialNote) }

    fun parsedTags(): List<String> = tagsText
        .split('，', ',', '|', ';', '；')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isExistingProfile) "更新或另存档案" else "保存命盘档案") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("姓名 / 称呼") },
                    placeholder = { Text("例如：张三、女儿") },
                    singleLine = true,
                )

                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("标签（多个用逗号分隔）") },
                    placeholder = { Text("例如：家人，朋友") },
                    singleLine = true,
                )

                if (existingTags.isNotEmpty()) {
                    val currentSet = parsedTags().toSet()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        existingTags.forEach { tag ->
                            val selected = tag in currentSet
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) currentSet - tag else currentSet + tag
                                    tagsText = next.joinToString("，")
                                },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("备注（选填）") },
                    placeholder = { Text("记录出生来源、核实情况等") },
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isExistingProfile) {
                    TextButton(
                        onClick = { onConfirm(name, parsedTags(), note, true) },
                    ) {
                        Text("另存为新档案")
                    }
                }
                Button(
                    onClick = { onConfirm(name, parsedTags(), note, false) },
                ) {
                    Text(if (isExistingProfile) "更新" else "保存")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
