package io.github.etherealvoyage.bazi.ui.input

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.etherealvoyage.bazi.R
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.InputField
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.data.CommonTimeZones
import io.github.etherealvoyage.bazi.data.SettingsLoadState
import io.github.etherealvoyage.bazi.ui.AppUiState
import io.github.etherealvoyage.bazi.ui.CalculationState
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.DisplayMapper
import io.github.etherealvoyage.bazi.ui.LongitudeHemisphere
import io.github.etherealvoyage.bazi.ui.OverseasDstChoice
import io.github.etherealvoyage.bazi.ui.PlaceMode
import io.github.etherealvoyage.bazi.ui.theme.BaziTheme

@Composable
fun InputScreen(
    state: AppUiState,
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
    onDaylightSavingChange: (Boolean) -> Unit,
    onOverseasDstChoiceChange: (OverseasDstChoice) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLoading = state.calculationState is CalculationState.Loading
    val settingsReady = state.settingsLoadState is SettingsLoadState.Ready
    val invalidIssues = (state.calculationState as? CalculationState.Invalid)?.issues.orEmpty()
    val issuesByField = invalidIssues.groupBy { it.field }

    fun errorsFor(field: InputField): String? {
        val messages = buildList {
            state.inputFormatErrors[field]?.let(::add)
            issuesByField[field]?.forEach { add(DisplayMapper.issueMessage(it)) }
        }
        return messages.takeIf { it.isNotEmpty() }?.joinToString("；")
    }

    val yearError = errorsFor(InputField.DATE)
    val monthError = errorsFor(InputField.MONTH)
    val dayError = errorsFor(InputField.DAY)
    val hourError = errorsFor(InputField.HOUR)
    val minuteError = errorsFor(InputField.MINUTE)
    val placeError = errorsFor(InputField.PLACE)
    val longitudeError = errorsFor(InputField.LONGITUDE)
    val dstError = errorsFor(InputField.DAYLIGHT_SAVING)

    val draft = state.draft
    val effectiveTimeZone = when (draft.placeMode) {
        PlaceMode.SELECT_PLACE -> draft.selectedPlace?.timeZone ?: TimeZoneSpec.ChinaMainlandUtc8
        PlaceMode.MANUAL_LONGITUDE -> draft.manualTimeZone
        PlaceMode.DIRECT_SOLAR -> TimeZoneSpec.ChinaMainlandUtc8
    }

    val timeHints = remember(
        draft.year,
        draft.month,
        draft.day,
        draft.hour,
        draft.placeMode,
        draft.calendarMode,
        effectiveTimeZone,
    ) {
        DstHistoryHint.computeHints(
            yearText = draft.year,
            monthText = draft.month,
            dayText = draft.day,
            hourText = draft.hour,
            placeMode = draft.placeMode,
            calendarMode = draft.calendarMode,
            selectedTimeZone = effectiveTimeZone,
        )
    }

    // 输满位数自动跳格（仅当长度增加并到达上限时触发，退格删除不会卡死焦点）。
    val monthFocus = remember { FocusRequester() }
    val dayFocus = remember { FocusRequester() }
    val hourFocus = remember { FocusRequester() }
    val minuteFocus = remember { FocusRequester() }

    var tzMenuExpanded by remember { mutableStateOf(false) }
    val ext = BaziTheme.extendedColors

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (val loadState = state.settingsLoadState) {
            SettingsLoadState.Loading -> NoticeBanner("正在读取设置…")
            is SettingsLoadState.Failed -> ErrorBanner("${loadState.reason}\n原设置文件已保留未覆盖。")
            is SettingsLoadState.Ready -> Unit
        }

        // 选填姓名/称呼，方便保存档案与盘面头栏展示
        OutlinedTextField(
            value = draft.name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            label = { Text("姓名 / 称呼（选填）") },
            placeholder = { Text("保存档案时自动带入") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )

        // 性别 + 历法 + 「此刻」快填
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Gender.entries.forEach { gender ->
                    FilterChip(
                        selected = draft.gender == gender,
                        enabled = !isLoading,
                        onClick = { onGenderChange(gender) },
                        label = { Text(DisplayMapper.genderLabel(gender)) },
                    )
                }
            }
            TextButton(
                onClick = onFillCurrentTime,
                enabled = !isLoading,
            ) {
                Text("此刻")
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = draft.calendarMode == CalendarMode.SOLAR,
                enabled = !isLoading,
                onClick = { onCalendarModeChange(CalendarMode.SOLAR) },
                label = { Text("公历") },
            )
            FilterChip(
                selected = draft.calendarMode == CalendarMode.LUNAR,
                enabled = !isLoading,
                onClick = { onCalendarModeChange(CalendarMode.LUNAR) },
                label = { Text("农历") },
            )
            if (draft.calendarMode == CalendarMode.LUNAR) {
                FilterChip(
                    selected = draft.leapMonth,
                    enabled = !isLoading,
                    onClick = { onLeapMonthChange(!draft.leapMonth) },
                    label = { Text("闰月") },
                )
            }
        }

        // 五个时间框统一使用范围提示，输满自动跳下一格。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft.year,
                onValueChange = { next ->
                    val filtered = next.filter { it.isDigit() }.take(4)
                    val shouldAdvance = filtered.length == 4 && draft.year.length < 4
                    onYearChange(filtered)
                    if (shouldAdvance) monthFocus.requestFocus()
                },
                modifier = Modifier.weight(1.45f),
                enabled = !isLoading,
                label = { Text("年") },
                placeholder = { Text("1600–2200") },
                singleLine = true,
                isError = yearError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
            )
            OutlinedTextField(
                value = draft.month,
                onValueChange = { next ->
                    val filtered = next.filter { it.isDigit() }.take(2)
                    val shouldAdvance = filtered.length == 2 && draft.month.length < 2
                    onMonthChange(filtered)
                    if (shouldAdvance) dayFocus.requestFocus()
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(monthFocus),
                enabled = !isLoading,
                label = { Text("月") },
                placeholder = { Text("1–12") },
                singleLine = true,
                isError = monthError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
            )
            OutlinedTextField(
                value = draft.day,
                onValueChange = { next ->
                    val filtered = next.filter { it.isDigit() }.take(2)
                    val shouldAdvance = filtered.length == 2 && draft.day.length < 2
                    onDayChange(filtered)
                    if (shouldAdvance) hourFocus.requestFocus()
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(dayFocus),
                enabled = !isLoading,
                label = { Text("日") },
                placeholder = { Text("1–31") },
                singleLine = true,
                isError = dayError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft.hour,
                onValueChange = { next ->
                    val filtered = next.filter { it.isDigit() }.take(2)
                    val shouldAdvance = filtered.length == 2 && draft.hour.length < 2
                    onHourChange(filtered)
                    if (shouldAdvance) minuteFocus.requestFocus()
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(hourFocus),
                enabled = !isLoading,
                label = { Text("时") },
                placeholder = { Text("0–23") },
                singleLine = true,
                isError = hourError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
            )
            OutlinedTextField(
                value = draft.minute,
                onValueChange = { next ->
                    val filtered = next.filter { it.isDigit() }.take(2)
                    onMinuteChange(filtered)
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(minuteFocus),
                enabled = !isLoading,
                label = { Text("分") },
                placeholder = { Text("0–59") },
                singleLine = true,
                isError = minuteError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
            )
        }

        listOfNotNull(yearError, monthError, dayError, hourError, minuteError).forEach { msg ->
            FieldErrorText(msg)
        }

        if (timeHints.isNotEmpty()) {
            HintBanner(timeHints)
        }

        // 出生地点模式：默认“选择地区”
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "出生地点",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = draft.placeMode == PlaceMode.SELECT_PLACE,
                    enabled = !isLoading,
                    onClick = { onPlaceModeChange(PlaceMode.SELECT_PLACE) },
                    label = { Text("选择地区") },
                )
                FilterChip(
                    selected = draft.placeMode == PlaceMode.MANUAL_LONGITUDE,
                    enabled = !isLoading,
                    onClick = { onPlaceModeChange(PlaceMode.MANUAL_LONGITUDE) },
                    label = { Text("手输经度") },
                )
                FilterChip(
                    selected = draft.placeMode == PlaceMode.DIRECT_SOLAR,
                    enabled = !isLoading,
                    onClick = { onPlaceModeChange(PlaceMode.DIRECT_SOLAR) },
                    label = { Text("直接真太阳时") },
                )
            }
        }

        when (draft.placeMode) {
            PlaceMode.SELECT_PLACE -> {
                val sel = draft.selectedPlace
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isLoading, onClick = onOpenPlacePicker),
                    shape = RoundedCornerShape(10.dp),
                    color = ext.chartCardBackground,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(0.75.dp, ext.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_place),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sel?.displayName ?: "点击选择省 / 市 / 区县或海外城市",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (sel != null) FontWeight.Medium else FontWeight.Normal,
                                color = if (sel != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (sel != null) {
                                Text(
                                    text = "${sel.adminPath} · ${sel.longitude.stripTrailingZeros().toPlainString()}° · ${CommonTimeZones.labelFor(sel.timeZone)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                FieldErrorText(placeError)

                if (sel != null && sel.isOverseasIana) {
                    OverseasDstChoiceSection(
                        selected = draft.overseasDstChoice,
                        enabled = !isLoading,
                        onSelect = onOverseasDstChoiceChange,
                    )
                } else if (sel == null || sel.isChinaMainland) {
                    SwitchOptionRow(
                        title = "夏令时（-1小时）",
                        subtitle = "默认关闭；仅手动开启时扣减",
                        checked = draft.daylightSaving,
                        enabled = !isLoading,
                        onCheckedChange = onDaylightSavingChange,
                    )
                }
            }

            PlaceMode.MANUAL_LONGITUDE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = draft.longitudeHemisphere == LongitudeHemisphere.EAST,
                        enabled = !isLoading,
                        onClick = { onHemisphereChange(LongitudeHemisphere.EAST) },
                        label = { Text("东经") },
                    )
                    FilterChip(
                        selected = draft.longitudeHemisphere == LongitudeHemisphere.WEST,
                        enabled = !isLoading,
                        onClick = { onHemisphereChange(LongitudeHemisphere.WEST) },
                        label = { Text("西经") },
                    )
                    OutlinedTextField(
                        value = draft.longitudeText,
                        onValueChange = onLongitudeChange,
                        modifier = Modifier.weight(1f),
                        enabled = !isLoading,
                        label = { Text("经度") },
                        placeholder = { Text("0–180") },
                        singleLine = true,
                        isError = longitudeError != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                    )
                }
                FieldErrorText(longitudeError)

                // 时区选择器
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ext.chartCardBackground,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(0.75.dp, ext.cardBorder),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isLoading) { tzMenuExpanded = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "所输时间时区",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = CommonTimeZones.labelFor(draft.manualTimeZone),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = tzMenuExpanded,
                            onDismissRequest = { tzMenuExpanded = false },
                        ) {
                            CommonTimeZones.options.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        tzMenuExpanded = false
                                        onManualTimeZoneChange(option.spec)
                                    },
                                )
                            }
                        }
                    }
                }
                FieldErrorText(placeError)

                if (draft.manualTimeZone is TimeZoneSpec.Iana) {
                    OverseasDstChoiceSection(
                        selected = draft.overseasDstChoice,
                        enabled = !isLoading,
                        onSelect = onOverseasDstChoiceChange,
                    )
                } else {
                    SwitchOptionRow(
                        title = "夏令时（-1小时）",
                        subtitle = "默认关闭；仅手动开启时扣减",
                        checked = draft.daylightSaving,
                        enabled = !isLoading,
                        onCheckedChange = onDaylightSavingChange,
                    )
                }
            }

            PlaceMode.DIRECT_SOLAR -> {
                NoticeBanner("所输时间直接视作真太阳时，不做经度、均时差与夏令时换算。")
            }
        }

        FieldErrorText(dstError)

        if (state.calculationState is CalculationState.Error) {
            ErrorBanner(state.calculationState.message)
        }

        // 唯一主按钮（删掉重复的「查看当前盘面」）
        Button(
            onClick = onSubmit,
            enabled = !isLoading && settingsReady,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        ) {
            if (isLoading || state.settingsLoadState is SettingsLoadState.Loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isLoading) "正在排盘…" else "正在读取设置…")
            } else {
                Text(if (state.isDirty && state.lastChart != null) "重新排盘" else "开始排盘")
            }
        }
    }
}

@Composable
private fun OverseasDstChoiceSection(
    selected: OverseasDstChoice,
    enabled: Boolean,
    onSelect: (OverseasDstChoice) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "当地夏令时",
            style = MaterialTheme.typography.labelLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                OverseasDstChoice.AUTO to "自动（IANA）",
                OverseasDstChoice.FORCE_ON to "强制开启",
                OverseasDstChoice.FORCE_OFF to "强制关闭",
            ).forEach { (choice, label) ->
                FilterChip(
                    selected = selected == choice,
                    enabled = enabled,
                    onClick = { onSelect(choice) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun SwitchOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

@Composable
private fun HintBanner(hints: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            hints.forEach { hint ->
                Text(
                    text = hint,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun FieldErrorText(message: String?) {
    if (message == null) return
    Text(
        text = message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun NoticeBanner(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(12.dp),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ErrorBanner(text: String) {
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
