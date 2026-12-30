package io.github.etherealvoyage.bazi.ui

import io.github.etherealvoyage.bazi.data.CountryGroup
import io.github.etherealvoyage.bazi.data.PlaceLevel
import io.github.etherealvoyage.bazi.data.PlaceRecord
import io.github.etherealvoyage.bazi.data.PlaceRepository
import io.github.etherealvoyage.bazi.data.PlaceSearchMatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PlaceBrowseScope { CHINA, OVERSEAS }

data class PlacePickerUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val query: String = "",
    val searchResults: List<PlaceSearchMatch> = emptyList(),
    val scope: PlaceBrowseScope = PlaceBrowseScope.CHINA,
    val provinces: List<PlaceRecord> = emptyList(),
    val selectedProvince: PlaceRecord? = null,
    val cities: List<PlaceRecord> = emptyList(),
    val selectedCity: PlaceRecord? = null,
    val counties: List<PlaceRecord> = emptyList(),
    val countries: List<CountryGroup> = emptyList(),
    val selectedCountry: CountryGroup? = null,
    val overseasCities: List<PlaceRecord> = emptyList(),
)

// 独立管理地区底部面板的懒加载、搜索与层级浏览（省→市→区县 / 城市本级直选 / 海外国家→城市）。
class PlaceSearchController(
    private val placeRepository: PlaceRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PlacePickerUiState())
    val state: StateFlow<PlacePickerUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var browseJob: Job? = null

    fun open() {
        _state.update { it.copy(isOpen = true, loadError = null) }
        if (_state.value.provinces.isNotEmpty()) return
        browseJob?.cancel()
        browseJob = scope.launch {
            _state.update { it.copy(isLoading = true, loadError = null) }
            try {
                val provinces = placeRepository.chinaProvinces()
                val countries = placeRepository.overseasCountries()
                _state.update {
                    it.copy(
                        isLoading = false,
                        provinces = provinces,
                        countries = countries,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(isLoading = false, loadError = "地区库加载失败，请改用手输经度") }
            }
        }
    }

    fun close() {
        searchJob?.cancel()
        _state.update { it.copy(isOpen = false) }
    }

    fun updateScope(browseScope: PlaceBrowseScope) {
        _state.update { it.copy(scope = browseScope) }
    }

    fun updateQuery(newQuery: String) {
        _state.update { it.copy(query = newQuery) }
        searchJob?.cancel()
        if (newQuery.isBlank()) {
            _state.update { it.copy(searchResults = emptyList(), isLoading = false) }
            return
        }
        searchJob = scope.launch {
            try {
                val results = placeRepository.search(newQuery, limit = 60)
                if (_state.value.query == newQuery) {
                    _state.update { it.copy(searchResults = results, loadError = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(loadError = "搜索失败，请重试") }
            }
        }
    }

    fun selectProvince(province: PlaceRecord, onDirectPick: (PlaceRecord) -> Unit = {}) {
        browseJob?.cancel()
        browseJob = scope.launch {
            val children = try {
                placeRepository.childrenOf(province.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 读取异常时明确报错，绝不返回空列表误触发港澳直选分支。
                _state.update { it.copy(loadError = "读取下级地区失败，请重试") }
                return@launch
            }
            val cities = children.filter { it.level == PlaceLevel.CITY }
            val directCounties = children.filter { it.level == PlaceLevel.COUNTY }
            when {
                // 香港/澳门特别行政区无下级城市和区县，直接选中。
                cities.isEmpty() && directCounties.isEmpty() -> onDirectPick(province)
                // 直辖市（京津沪渝）直接展开区县并把市本级放第一项供直选。
                cities.isEmpty() -> _state.update {
                    it.copy(
                        selectedProvince = province,
                        selectedCity = province,
                        cities = emptyList(),
                        counties = directCounties,
                        loadError = null,
                    )
                }
                else -> _state.update {
                    it.copy(
                        selectedProvince = province,
                        selectedCity = null,
                        cities = cities,
                        counties = emptyList(),
                        loadError = null,
                    )
                }
            }
        }
    }

    fun selectCity(city: PlaceRecord, onDirectPick: (PlaceRecord) -> Unit) {
        browseJob?.cancel()
        browseJob = scope.launch {
            val counties = try {
                placeRepository.childrenOf(city.id).filter { it.level == PlaceLevel.COUNTY }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 读取异常时明确报错，绝不误把普通地级市当成无区县直筒子市直接选中。
                _state.update { it.copy(loadError = "读取区县列表失败，请重试") }
                return@launch
            }
            // 直筒子市（东莞/中山/儋州/嘉峪关）和台湾县市无下级区县时直接选中。
            if (counties.isEmpty()) {
                onDirectPick(city)
            } else {
                _state.update {
                    it.copy(
                        selectedCity = city,
                        counties = counties,
                        loadError = null,
                    )
                }
            }
        }
    }

    fun selectCountry(country: CountryGroup) {
        browseJob?.cancel()
        browseJob = scope.launch {
            val cities = try {
                placeRepository.overseasCitiesOf(country.countryCode)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(loadError = "读取城市列表失败，请重试") }
                return@launch
            }
            _state.update {
                it.copy(
                    selectedCountry = country,
                    overseasCities = cities,
                    loadError = null,
                )
            }
        }
    }

    fun navigateUp() {
        _state.update { cur ->
            when {
                cur.scope == PlaceBrowseScope.OVERSEAS && cur.selectedCountry != null ->
                    cur.copy(selectedCountry = null, overseasCities = emptyList())
                cur.scope == PlaceBrowseScope.CHINA && cur.selectedCity != null && cur.cities.isNotEmpty() ->
                    cur.copy(selectedCity = null, counties = emptyList())
                cur.scope == PlaceBrowseScope.CHINA && cur.selectedProvince != null ->
                    cur.copy(selectedProvince = null, selectedCity = null, cities = emptyList(), counties = emptyList())
                else -> cur
            }
        }
    }
}
