package io.github.etherealvoyage.bazi.ui.input

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.etherealvoyage.bazi.R
import io.github.etherealvoyage.bazi.data.CountryGroup
import io.github.etherealvoyage.bazi.data.PlaceLevel
import io.github.etherealvoyage.bazi.data.PlaceRecord
import io.github.etherealvoyage.bazi.data.PlaceSearchMatch
import io.github.etherealvoyage.bazi.ui.PlaceBrowseScope
import io.github.etherealvoyage.bazi.ui.PlacePickerUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePickerSheet(
    pickerState: PlacePickerUiState,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onScopeChange: (PlaceBrowseScope) -> Unit,
    onProvinceClick: (PlaceRecord) -> Unit,
    onCityClick: (PlaceRecord) -> Unit,
    onCountryClick: (CountryGroup) -> Unit,
    onNavigateUp: () -> Unit,
    onPickPlace: (PlaceRecord) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "选择出生地点",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "关闭",
                    )
                }
            }

            OutlinedTextField(
                value = pickerState.query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜中英文、国内拼音/首字母/旧县名") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (pickerState.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "清空搜索",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
            )

            pickerState.loadError?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (pickerState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
            } else if (pickerState.query.isNotBlank()) {
                SearchResultsList(
                    results = pickerState.searchResults,
                    onPickPlace = onPickPlace,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = pickerState.scope == PlaceBrowseScope.CHINA,
                        onClick = { onScopeChange(PlaceBrowseScope.CHINA) },
                        label = { Text("中国省市区") },
                    )
                    FilterChip(
                        selected = pickerState.scope == PlaceBrowseScope.OVERSEAS,
                        onClick = { onScopeChange(PlaceBrowseScope.OVERSEAS) },
                        label = { Text("海外城市") },
                    )
                }

                when (pickerState.scope) {
                    PlaceBrowseScope.CHINA -> ChinaBrowseList(
                        state = pickerState,
                        onProvinceClick = onProvinceClick,
                        onCityClick = onCityClick,
                        onNavigateUp = onNavigateUp,
                        onPickPlace = onPickPlace,
                    )
                    PlaceBrowseScope.OVERSEAS -> OverseasBrowseList(
                        state = pickerState,
                        onCountryClick = onCountryClick,
                        onNavigateUp = onNavigateUp,
                        onPickPlace = onPickPlace,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultsList(
    results: List<PlaceSearchMatch>,
    onPickPlace: (PlaceRecord) -> Unit,
) {
    if (results.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "未找到匹配地区，可换拼音或改用手输经度",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        items(items = results, key = { it.place.id }) { match ->
            val p = match.place
            val levelBadge = when (p.level) {
                PlaceLevel.CITY -> "全市/本级"
                PlaceLevel.PROVINCE -> "省级"
                else -> null
            }
            PlaceListRow(
                title = p.name,
                subtitle = buildString {
                    append(p.subtitle)
                    if (!match.matchedAlias.isNullOrBlank()) {
                        append(" · 旧称：")
                        append(match.matchedAlias)
                    }
                },
                badge = levelBadge,
                trailing = "${p.longitude.stripTrailingZeros().toPlainString()}°",
                showChevron = false,
                onClick = { onPickPlace(p) },
            )
            HorizontalDivider(thickness = 0.5.dp)
        }
    }
}

@Composable
private fun ChinaBrowseList(
    state: PlacePickerUiState,
    onProvinceClick: (PlaceRecord) -> Unit,
    onCityClick: (PlaceRecord) -> Unit,
    onNavigateUp: () -> Unit,
    onPickPlace: (PlaceRecord) -> Unit,
) {
    val selectedProv = state.selectedProvince
    val selectedCity = state.selectedCity

    if (selectedProv != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onNavigateUp) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "返回上一级",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (selectedCity != null && state.cities.isNotEmpty()) selectedProv.name else "全部省市",
                )
            }
            Text(
                text = listOfNotNull(selectedProv.name, selectedCity?.takeIf { it.id != selectedProv.id }?.name)
                    .joinToString(" / "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        when {
            selectedProv == null -> {
                items(items = state.provinces, key = { it.id }) { prov ->
                    PlaceListRow(
                        title = prov.name,
                        subtitle = if (prov.isChinaMainland) "中国大陆" else "固定 UTC+8",
                        badge = null,
                        trailing = null,
                        showChevron = true,
                        onClick = { onProvinceClick(prov) },
                    )
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
            selectedCity == null -> {
                items(items = state.cities, key = { it.id }) { city ->
                    PlaceListRow(
                        title = city.name,
                        subtitle = "${city.longitude.stripTrailingZeros().toPlainString()}°",
                        badge = null,
                        trailing = null,
                        showChevron = true,
                        onClick = { onCityClick(city) },
                    )
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
            else -> {
                // 关键要求：第一项即为城市本级直选，不确定具体区县的用户可直接选定。
                item(key = "city_self_${selectedCity.id}") {
                    PlaceListRow(
                        title = "${selectedCity.name}（全市 / 市中心）",
                        subtitle = "不确定具体区县时直接选此项 · ${selectedCity.longitude.stripTrailingZeros().toPlainString()}°",
                        badge = "推荐",
                        trailing = null,
                        showChevron = false,
                        onClick = { onPickPlace(selectedCity) },
                    )
                    HorizontalDivider(thickness = 1.dp)
                }
                items(items = state.counties, key = { it.id }) { county ->
                    PlaceListRow(
                        title = county.name,
                        subtitle = county.adminPath,
                        badge = null,
                        trailing = "${county.longitude.stripTrailingZeros().toPlainString()}°",
                        showChevron = false,
                        onClick = { onPickPlace(county) },
                    )
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun OverseasBrowseList(
    state: PlacePickerUiState,
    onCountryClick: (CountryGroup) -> Unit,
    onNavigateUp: () -> Unit,
    onPickPlace: (PlaceRecord) -> Unit,
) {
    val country = state.selectedCountry
    if (country != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onNavigateUp) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "返回国家列表",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("全部国家")
            }
            Text(
                text = country.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        if (country == null) {
            items(items = state.countries, key = { it.countryCode }) { item ->
                PlaceListRow(
                    title = item.displayName,
                    subtitle = "${item.countryCode} · ${item.cityCount} 个城市",
                    badge = null,
                    trailing = null,
                    showChevron = true,
                    onClick = { onCountryClick(item) },
                )
                HorizontalDivider(thickness = 0.5.dp)
            }
        } else {
            items(items = state.overseasCities, key = { it.id }) { city ->
                PlaceListRow(
                    title = city.name,
                    subtitle = city.subtitle,
                    badge = null,
                    trailing = "${city.longitude.stripTrailingZeros().toPlainString()}°",
                    showChevron = false,
                    onClick = { onPickPlace(city) },
                )
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun PlaceListRow(
    title: String,
    subtitle: String,
    badge: String?,
    trailing: String?,
    showChevron: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (badge != null) FontWeight.Medium else FontWeight.Normal,
                )
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showChevron) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
