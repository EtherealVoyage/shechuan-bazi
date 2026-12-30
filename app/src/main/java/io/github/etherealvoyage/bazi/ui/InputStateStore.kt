package io.github.etherealvoyage.bazi.ui

import androidx.lifecycle.SavedStateHandle
import io.github.etherealvoyage.bazi.core.model.BirthInput
import io.github.etherealvoyage.bazi.core.model.CalendarInput
import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.LunarDate
import io.github.etherealvoyage.bazi.core.model.PlaceInput
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.data.PLACES_DATASET_ID
import io.github.etherealvoyage.bazi.data.PLACES_DATA_VERSION
import java.math.BigDecimal

// 独立负责 SavedStateHandle 存取、严格数字解析与脏检查，避免 AppViewModel 膨胀。
internal class InputStateStore(
    private val savedStateHandle: SavedStateHandle,
) {
    data class RestoredState(
        val screen: Screen,
        val mainTab: MainTab,
        val chartReturnTab: MainTab,
        val draft: InputDraft,
        val submittedInput: BirthInput?,
        val submittedLongitude: BigDecimal?,
        val activeChartMeta: ActiveChartMeta,
        val fortunesThroughIndex: Int,
        val selectedLuckIndex: Int,
        val selectedFlowYear: Int?,
        val showSixPillars: Boolean,
    )

    fun restore(): RestoredState {
        val calendarMode = parseEnum(savedStateHandle[KEY_DRAFT_CALENDAR_MODE], CalendarMode.SOLAR)
        val placeMode = parseEnum(savedStateHandle[KEY_DRAFT_PLACE_MODE], PlaceMode.SELECT_PLACE)
        val selectedPlace = restoreSelectedPlace(
            id = savedStateHandle[KEY_DRAFT_PLACE_ID],
            name = savedStateHandle[KEY_DRAFT_PLACE_NAME],
            path = savedStateHandle[KEY_DRAFT_PLACE_PATH],
            lon = savedStateHandle[KEY_DRAFT_PLACE_LON],
            tz = savedStateHandle[KEY_DRAFT_PLACE_TZ],
        )
        val draft = InputDraft(
            name = savedStateHandle[KEY_DRAFT_NAME] ?: "",
            year = savedStateHandle[KEY_DRAFT_YEAR] ?: "",
            month = savedStateHandle[KEY_DRAFT_MONTH] ?: "",
            day = savedStateHandle[KEY_DRAFT_DAY] ?: "",
            hour = savedStateHandle[KEY_DRAFT_HOUR] ?: "",
            minute = savedStateHandle[KEY_DRAFT_MINUTE] ?: "",
            leapMonth = if (calendarMode == CalendarMode.LUNAR) {
                savedStateHandle.get<Boolean>(KEY_DRAFT_LEAP_MONTH) ?: false
            } else {
                false
            },
            gender = parseEnum(savedStateHandle[KEY_DRAFT_GENDER], Gender.MALE),
            calendarMode = calendarMode,
            placeMode = placeMode,
            selectedPlace = selectedPlace,
            longitudeText = savedStateHandle[KEY_DRAFT_LONGITUDE] ?: "",
            longitudeHemisphere = parseEnum(savedStateHandle[KEY_DRAFT_HEMISPHERE], LongitudeHemisphere.EAST),
            manualTimeZone = decodeTimeZone(savedStateHandle[KEY_DRAFT_MANUAL_TZ]) ?: TimeZoneSpec.ChinaMainlandUtc8,
            daylightSaving = if (placeMode == PlaceMode.DIRECT_SOLAR) {
                false
            } else {
                savedStateHandle.get<Boolean>(KEY_DRAFT_DST) ?: false
            },
            overseasDstChoice = parseEnum(savedStateHandle[KEY_DRAFT_OVERSEAS_DST], OverseasDstChoice.AUTO),
            activeProfileId = savedStateHandle[KEY_DRAFT_PROFILE_ID],
            activeProfileTags = savedStateHandle.get<ArrayList<String>>(KEY_DRAFT_PROFILE_TAGS)?.toList().orEmpty(),
            activeProfileNote = savedStateHandle[KEY_DRAFT_PROFILE_NOTE] ?: "",
        )

        val (submitted, submittedLon) = restoreSubmittedInput()
        val rawScreen = parseEnum(savedStateHandle[KEY_SCREEN], Screen.MAIN)
        val effectiveScreen = when {
            rawScreen == Screen.CHART && submitted == null -> Screen.MAIN
            rawScreen == Screen.SETTINGS -> Screen.MAIN
            else -> rawScreen
        }
        val mainTab = parseEnum(savedStateHandle[KEY_MAIN_TAB], MainTab.INPUT)
        val chartReturnTab = parseEnum(savedStateHandle[KEY_CHART_RETURN_TAB], MainTab.INPUT)
        val fortunesThroughIndex = (savedStateHandle.get<Int>(KEY_FORTUNES_THROUGH) ?: DEFAULT_FORTUNES_THROUGH_INDEX)
            .coerceAtLeast(0)
        val selectedLuckIndex = (savedStateHandle.get<Int>(KEY_SELECTED_LUCK) ?: 0)
            .coerceAtLeast(LUCK_BEFORE_START_INDEX)
        val selectedFlowYear = savedStateHandle.get<Int>(KEY_SELECTED_FLOW_YEAR)
        val showSixPillars = savedStateHandle.get<Boolean>(KEY_SHOW_SIX_PILLARS) ?: false
        val chartMeta = ActiveChartMeta(
            name = savedStateHandle[KEY_CHART_NAME] ?: "",
            placeDisplay = savedStateHandle[KEY_CHART_PLACE_DISPLAY] ?: "",
            profileId = savedStateHandle[KEY_CHART_PROFILE_ID],
            tags = savedStateHandle.get<ArrayList<String>>(KEY_CHART_TAGS)?.toList().orEmpty(),
            note = savedStateHandle[KEY_CHART_NOTE] ?: "",
        )

        return RestoredState(
            screen = effectiveScreen,
            mainTab = mainTab,
            chartReturnTab = chartReturnTab,
            draft = draft,
            submittedInput = submitted,
            submittedLongitude = submittedLon,
            activeChartMeta = chartMeta,
            fortunesThroughIndex = fortunesThroughIndex,
            selectedLuckIndex = selectedLuckIndex,
            selectedFlowYear = selectedFlowYear,
            showSixPillars = showSixPillars,
        )
    }

    fun persistDraft(draft: InputDraft) {
        savedStateHandle[KEY_DRAFT_NAME] = draft.name
        savedStateHandle[KEY_DRAFT_YEAR] = draft.year
        savedStateHandle[KEY_DRAFT_MONTH] = draft.month
        savedStateHandle[KEY_DRAFT_DAY] = draft.day
        savedStateHandle[KEY_DRAFT_HOUR] = draft.hour
        savedStateHandle[KEY_DRAFT_MINUTE] = draft.minute
        savedStateHandle[KEY_DRAFT_GENDER] = draft.gender.name
        savedStateHandle[KEY_DRAFT_CALENDAR_MODE] = draft.calendarMode.name
        savedStateHandle[KEY_DRAFT_LEAP_MONTH] = draft.leapMonth
        savedStateHandle[KEY_DRAFT_PLACE_MODE] = draft.placeMode.name
        savedStateHandle[KEY_DRAFT_PLACE_ID] = draft.selectedPlace?.placeId
        savedStateHandle[KEY_DRAFT_PLACE_NAME] = draft.selectedPlace?.displayName
        savedStateHandle[KEY_DRAFT_PLACE_PATH] = draft.selectedPlace?.adminPath
        savedStateHandle[KEY_DRAFT_PLACE_LON] = draft.selectedPlace?.longitude?.toPlainString()
        savedStateHandle[KEY_DRAFT_PLACE_TZ] = draft.selectedPlace?.timeZone?.let(::encodeTimeZone)
        savedStateHandle[KEY_DRAFT_LONGITUDE] = draft.longitudeText
        savedStateHandle[KEY_DRAFT_HEMISPHERE] = draft.longitudeHemisphere.name
        savedStateHandle[KEY_DRAFT_MANUAL_TZ] = encodeTimeZone(draft.manualTimeZone)
        savedStateHandle[KEY_DRAFT_DST] = draft.daylightSaving
        savedStateHandle[KEY_DRAFT_OVERSEAS_DST] = draft.overseasDstChoice.name
        savedStateHandle[KEY_DRAFT_PROFILE_ID] = draft.activeProfileId
        savedStateHandle[KEY_DRAFT_PROFILE_TAGS] = ArrayList(draft.activeProfileTags)
        savedStateHandle[KEY_DRAFT_PROFILE_NOTE] = draft.activeProfileNote
    }

    fun persistSubmitted(input: BirthInput, resolvedLongitude: BigDecimal?, meta: ActiveChartMeta) {
        val (calMode, year, month, day, leapMonth) = when (val date = input.date) {
            is CalendarInput.Solar -> DateTuple(CalendarMode.SOLAR, date.year, date.month, date.day, false)
            is CalendarInput.Lunar -> DateTuple(CalendarMode.LUNAR, date.date.year, date.date.month, date.date.day, date.date.leapMonth)
        }
        savedStateHandle[KEY_HAS_SUBMITTED] = true
        savedStateHandle[KEY_SUBMITTED_CALENDAR_MODE] = calMode.name
        savedStateHandle[KEY_SUBMITTED_YEAR] = year
        savedStateHandle[KEY_SUBMITTED_MONTH] = month
        savedStateHandle[KEY_SUBMITTED_DAY] = day
        savedStateHandle[KEY_SUBMITTED_LEAP_MONTH] = leapMonth
        savedStateHandle[KEY_SUBMITTED_HOUR] = input.hour
        savedStateHandle[KEY_SUBMITTED_MINUTE] = input.minute
        savedStateHandle[KEY_SUBMITTED_GENDER] = input.gender.name
        savedStateHandle[KEY_SUBMITTED_DST] = input.daylightSaving
        savedStateHandle[KEY_SUBMITTED_DST_OVERRIDE] = when (input.dstOverride) {
            null -> "AUTO"
            true -> "ON"
            false -> "OFF"
        }

        when (val place = input.place) {
            is PlaceInput.County -> {
                savedStateHandle[KEY_SUBMITTED_PLACE_MODE] = PlaceMode.SELECT_PLACE.name
                savedStateHandle[KEY_SUBMITTED_PLACE_ID] = place.placeId
                savedStateHandle[KEY_SUBMITTED_PLACE_NAME] = place.displayName
                savedStateHandle[KEY_SUBMITTED_PLACE_PATH] = place.adminPath
                savedStateHandle[KEY_SUBMITTED_PLACE_DATASET] = place.datasetId
                savedStateHandle[KEY_SUBMITTED_PLACE_VERSION] = place.dataVersion
                savedStateHandle[KEY_SUBMITTED_LONGITUDE] = resolvedLongitude?.toPlainString()
                savedStateHandle[KEY_SUBMITTED_TZ] = encodeTimeZone(place.timeZone)
            }
            is PlaceInput.ManualLongitude -> {
                savedStateHandle[KEY_SUBMITTED_PLACE_MODE] = PlaceMode.MANUAL_LONGITUDE.name
                savedStateHandle[KEY_SUBMITTED_PLACE_ID] = null
                savedStateHandle[KEY_SUBMITTED_PLACE_NAME] = null
                savedStateHandle[KEY_SUBMITTED_PLACE_PATH] = null
                savedStateHandle[KEY_SUBMITTED_LONGITUDE] = place.decimalDegrees.toPlainString()
                savedStateHandle[KEY_SUBMITTED_TZ] = encodeTimeZone(place.timeZone)
            }
            PlaceInput.DirectSolar -> {
                savedStateHandle[KEY_SUBMITTED_PLACE_MODE] = PlaceMode.DIRECT_SOLAR.name
                savedStateHandle[KEY_SUBMITTED_PLACE_ID] = null
                savedStateHandle[KEY_SUBMITTED_PLACE_NAME] = null
                savedStateHandle[KEY_SUBMITTED_PLACE_PATH] = null
                savedStateHandle[KEY_SUBMITTED_LONGITUDE] = null
                savedStateHandle[KEY_SUBMITTED_TZ] = null
            }
        }
        persistChartMeta(meta)
    }

    fun persistChartMeta(meta: ActiveChartMeta) {
        savedStateHandle[KEY_CHART_NAME] = meta.name
        savedStateHandle[KEY_CHART_PLACE_DISPLAY] = meta.placeDisplay
        savedStateHandle[KEY_CHART_PROFILE_ID] = meta.profileId
        savedStateHandle[KEY_CHART_TAGS] = ArrayList(meta.tags)
        savedStateHandle[KEY_CHART_NOTE] = meta.note
    }

    fun persistNavigation(
        screen: Screen,
        mainTab: MainTab,
        chartReturnTab: MainTab,
        fortunesThroughIndex: Int,
        selectedLuckIndex: Int,
        selectedFlowYear: Int?,
        showSixPillars: Boolean,
    ) {
        savedStateHandle[KEY_SCREEN] = screen.name
        savedStateHandle[KEY_MAIN_TAB] = mainTab.name
        savedStateHandle[KEY_CHART_RETURN_TAB] = chartReturnTab.name
        savedStateHandle[KEY_FORTUNES_THROUGH] = fortunesThroughIndex
        savedStateHandle[KEY_SELECTED_LUCK] = selectedLuckIndex
        savedStateHandle[KEY_SELECTED_FLOW_YEAR] = selectedFlowYear
        savedStateHandle[KEY_SHOW_SIX_PILLARS] = showSixPillars
    }

    private fun restoreSubmittedInput(): Pair<BirthInput?, BigDecimal?> {
        if (savedStateHandle.get<Boolean>(KEY_HAS_SUBMITTED) != true) return null to null
        val calendarMode = parseEnum(savedStateHandle[KEY_SUBMITTED_CALENDAR_MODE], CalendarMode.SOLAR)
        val year = savedStateHandle.get<Int>(KEY_SUBMITTED_YEAR) ?: return null to null
        val month = savedStateHandle.get<Int>(KEY_SUBMITTED_MONTH) ?: return null to null
        val day = savedStateHandle.get<Int>(KEY_SUBMITTED_DAY) ?: return null to null
        val leapMonth = savedStateHandle.get<Boolean>(KEY_SUBMITTED_LEAP_MONTH) ?: false
        val hour = savedStateHandle.get<Int>(KEY_SUBMITTED_HOUR) ?: return null to null
        val minute = savedStateHandle.get<Int>(KEY_SUBMITTED_MINUTE) ?: return null to null
        val gender = parseEnum(savedStateHandle[KEY_SUBMITTED_GENDER], Gender.MALE)
        val placeMode = parseEnum(savedStateHandle[KEY_SUBMITTED_PLACE_MODE], PlaceMode.MANUAL_LONGITUDE)
        val tz = decodeTimeZone(savedStateHandle[KEY_SUBMITTED_TZ]) ?: TimeZoneSpec.ChinaMainlandUtc8
        val dst = savedStateHandle.get<Boolean>(KEY_SUBMITTED_DST) ?: false
        val dstOverride = when (savedStateHandle.get<String>(KEY_SUBMITTED_DST_OVERRIDE)) {
            "ON" -> true
            "OFF" -> false
            else -> null
        }

        val (place, resolvedLon) = when (placeMode) {
            PlaceMode.SELECT_PLACE -> {
                val id = savedStateHandle.get<String>(KEY_SUBMITTED_PLACE_ID) ?: return null to null
                val name = savedStateHandle.get<String>(KEY_SUBMITTED_PLACE_NAME) ?: return null to null
                val path = savedStateHandle.get<String>(KEY_SUBMITTED_PLACE_PATH) ?: return null to null
                val dataset = savedStateHandle.get<String>(KEY_SUBMITTED_PLACE_DATASET) ?: PLACES_DATASET_ID
                val version = savedStateHandle.get<String>(KEY_SUBMITTED_PLACE_VERSION) ?: PLACES_DATA_VERSION
                val lon = savedStateHandle.get<String>(KEY_SUBMITTED_LONGITUDE)?.let(::parseDecimalStrict) ?: return null to null
                PlaceInput.County(dataset, version, id, name, path, tz) to lon
            }
            PlaceMode.MANUAL_LONGITUDE -> {
                val lon = savedStateHandle.get<String>(KEY_SUBMITTED_LONGITUDE)?.let(::parseDecimalStrict) ?: return null to null
                PlaceInput.ManualLongitude(lon, tz) to null
            }
            PlaceMode.DIRECT_SOLAR -> PlaceInput.DirectSolar to null
        }

        val dateInput = when (calendarMode) {
            CalendarMode.SOLAR -> CalendarInput.Solar(year, month, day)
            CalendarMode.LUNAR -> CalendarInput.Lunar(LunarDate(year, month, day, leapMonth))
        }
        return BirthInput(
            date = dateInput,
            hour = hour,
            minute = minute,
            gender = gender,
            place = place,
            daylightSaving = if (placeMode == PlaceMode.DIRECT_SOLAR) false else dst,
            dstOverride = dstOverride,
        ) to resolvedLon
    }

    private fun restoreSelectedPlace(
        id: String?,
        name: String?,
        path: String?,
        lon: String?,
        tz: String?,
    ): SelectedPlaceDraft? {
        if (id.isNullOrBlank() || name.isNullOrBlank() || path.isNullOrBlank() || lon.isNullOrBlank()) return null
        val decimal = parseDecimalStrict(lon) ?: return null
        val zone = decodeTimeZone(tz) ?: TimeZoneSpec.ChinaMainlandUtc8
        return SelectedPlaceDraft(id, name, path, decimal, zone)
    }

    private data class DateTuple(
        val mode: CalendarMode,
        val year: Int,
        val month: Int,
        val day: Int,
        val leapMonth: Boolean,
    )

    companion object {
        const val DEFAULT_FORTUNES_THROUGH_INDEX = 9
        private const val MAX_LONGITUDE_TEXT_LENGTH = 32
        private val INTEGER_REGEX = Regex("^[0-9]+$")
        private val DECIMAL_REGEX = Regex("^[+-]?[0-9]+(\\.[0-9]+)?$")

        fun parseIntStrict(raw: String): Int? {
            val trimmed = raw.trim()
            if (!INTEGER_REGEX.matches(trimmed)) return null
            return trimmed.toIntOrNull()
        }

        fun parseDecimalStrict(raw: String): BigDecimal? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > MAX_LONGITUDE_TEXT_LENGTH) return null
            if (!DECIMAL_REGEX.matches(trimmed)) return null
            return trimmed.toBigDecimalOrNull()
        }

        fun parseManualLongitude(raw: String, hemisphere: LongitudeHemisphere): BigDecimal? {
            val trimmed = raw.trim()
            val num = parseDecimalStrict(trimmed) ?: return null
            // 用户显式输入了正负号时保留原符号；否则按东经/西经切换片赋予符号。
            return if (trimmed.startsWith("+") || trimmed.startsWith("-")) {
                num
            } else {
                if (hemisphere == LongitudeHemisphere.WEST) num.abs().negate() else num.abs()
            }
        }

        fun encodeTimeZone(spec: TimeZoneSpec): String = when (spec) {
            TimeZoneSpec.ChinaMainlandUtc8 -> "CN_UTC8"
            is TimeZoneSpec.FixedOffset -> "OFFSET:${spec.offsetSeconds}"
            is TimeZoneSpec.Iana -> "IANA:${spec.zoneId}"
        }

        fun decodeTimeZone(raw: String?): TimeZoneSpec? = when {
            raw.isNullOrBlank() -> null
            raw == "CN_UTC8" -> TimeZoneSpec.ChinaMainlandUtc8
            raw.startsWith("OFFSET:") -> raw.removePrefix("OFFSET:").toIntOrNull()?.let(TimeZoneSpec::FixedOffset)
            raw.startsWith("IANA:") -> raw.removePrefix("IANA:").takeIf { it.isNotBlank() }?.let(TimeZoneSpec::Iana)
            else -> null
        }

        fun draftDiffersFrom(draft: InputDraft, submitted: BirthInput): Boolean {
            if (draft.gender != submitted.gender) return true
            if (parseIntStrict(draft.hour) != submitted.hour) return true
            if (parseIntStrict(draft.minute) != submitted.minute) return true

            when (val date = submitted.date) {
                is CalendarInput.Solar -> {
                    if (draft.calendarMode != CalendarMode.SOLAR) return true
                    if (parseIntStrict(draft.year) != date.year) return true
                    if (parseIntStrict(draft.month) != date.month) return true
                    if (parseIntStrict(draft.day) != date.day) return true
                }
                is CalendarInput.Lunar -> {
                    if (draft.calendarMode != CalendarMode.LUNAR) return true
                    if (parseIntStrict(draft.year) != date.date.year) return true
                    if (parseIntStrict(draft.month) != date.date.month) return true
                    if (parseIntStrict(draft.day) != date.date.day) return true
                    if (draft.leapMonth != date.date.leapMonth) return true
                }
            }

            return when (val place = submitted.place) {
                PlaceInput.DirectSolar -> draft.placeMode != PlaceMode.DIRECT_SOLAR
                is PlaceInput.ManualLongitude -> {
                    if (draft.placeMode != PlaceMode.MANUAL_LONGITUDE) return true
                    if (draft.manualTimeZone != place.timeZone) return true
                    if (place.timeZone is TimeZoneSpec.Iana) {
                        val draftOverride = when (draft.overseasDstChoice) {
                            OverseasDstChoice.AUTO -> null
                            OverseasDstChoice.FORCE_ON -> true
                            OverseasDstChoice.FORCE_OFF -> false
                        }
                        if (draftOverride != submitted.dstOverride) return true
                    } else if (draft.daylightSaving != submitted.daylightSaving) {
                        return true
                    }
                    val parsedLon = parseManualLongitude(draft.longitudeText, draft.longitudeHemisphere) ?: return true
                    parsedLon.compareTo(place.decimalDegrees) != 0
                }
                is PlaceInput.County -> {
                    if (draft.placeMode != PlaceMode.SELECT_PLACE) return true
                    val selected = draft.selectedPlace ?: return true
                    if (selected.placeId != place.placeId) return true
                    if (place.timeZone is TimeZoneSpec.Iana) {
                        val draftOverride = when (draft.overseasDstChoice) {
                            OverseasDstChoice.AUTO -> null
                            OverseasDstChoice.FORCE_ON -> true
                            OverseasDstChoice.FORCE_OFF -> false
                        }
                        draftOverride != submitted.dstOverride
                    } else if (place.timeZone == TimeZoneSpec.ChinaMainlandUtc8) {
                        draft.daylightSaving != submitted.daylightSaving
                    } else {
                        // 港澳台固定东八区不适用大陆夏令时开关，避免隐藏残留状态触发误脏。
                        false
                    }
                }
            }
        }

        private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T =
            raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

        private const val KEY_DRAFT_NAME = "draft_name"
        private const val KEY_DRAFT_YEAR = "draft_year"
        private const val KEY_DRAFT_MONTH = "draft_month"
        private const val KEY_DRAFT_DAY = "draft_day"
        private const val KEY_DRAFT_HOUR = "draft_hour"
        private const val KEY_DRAFT_MINUTE = "draft_minute"
        private const val KEY_DRAFT_GENDER = "draft_gender"
        private const val KEY_DRAFT_CALENDAR_MODE = "draft_calendar_mode"
        private const val KEY_DRAFT_LEAP_MONTH = "draft_leap_month"
        private const val KEY_DRAFT_PLACE_MODE = "draft_place_mode"
        private const val KEY_DRAFT_PLACE_ID = "draft_place_id"
        private const val KEY_DRAFT_PLACE_NAME = "draft_place_name"
        private const val KEY_DRAFT_PLACE_PATH = "draft_place_path"
        private const val KEY_DRAFT_PLACE_LON = "draft_place_lon"
        private const val KEY_DRAFT_PLACE_TZ = "draft_place_tz"
        private const val KEY_DRAFT_LONGITUDE = "draft_longitude"
        private const val KEY_DRAFT_HEMISPHERE = "draft_hemisphere"
        private const val KEY_DRAFT_MANUAL_TZ = "draft_manual_tz"
        private const val KEY_DRAFT_DST = "draft_dst"
        private const val KEY_DRAFT_OVERSEAS_DST = "draft_overseas_dst"
        private const val KEY_DRAFT_PROFILE_ID = "draft_profile_id"
        private const val KEY_DRAFT_PROFILE_TAGS = "draft_profile_tags"
        private const val KEY_DRAFT_PROFILE_NOTE = "draft_profile_note"

        private const val KEY_HAS_SUBMITTED = "has_submitted"
        private const val KEY_SUBMITTED_CALENDAR_MODE = "submitted_calendar_mode"
        private const val KEY_SUBMITTED_YEAR = "submitted_year"
        private const val KEY_SUBMITTED_MONTH = "submitted_month"
        private const val KEY_SUBMITTED_DAY = "submitted_day"
        private const val KEY_SUBMITTED_LEAP_MONTH = "submitted_leap_month"
        private const val KEY_SUBMITTED_HOUR = "submitted_hour"
        private const val KEY_SUBMITTED_MINUTE = "submitted_minute"
        private const val KEY_SUBMITTED_GENDER = "submitted_gender"
        private const val KEY_SUBMITTED_PLACE_MODE = "submitted_place_mode"
        private const val KEY_SUBMITTED_PLACE_ID = "submitted_place_id"
        private const val KEY_SUBMITTED_PLACE_NAME = "submitted_place_name"
        private const val KEY_SUBMITTED_PLACE_PATH = "submitted_place_path"
        private const val KEY_SUBMITTED_PLACE_DATASET = "submitted_place_dataset"
        private const val KEY_SUBMITTED_PLACE_VERSION = "submitted_place_version"
        private const val KEY_SUBMITTED_LONGITUDE = "submitted_longitude"
        private const val KEY_SUBMITTED_TZ = "submitted_tz"
        private const val KEY_SUBMITTED_DST = "submitted_dst"
        private const val KEY_SUBMITTED_DST_OVERRIDE = "submitted_dst_override"

        private const val KEY_CHART_NAME = "chart_name"
        private const val KEY_CHART_PLACE_DISPLAY = "chart_place_display"
        private const val KEY_CHART_PROFILE_ID = "chart_profile_id"
        private const val KEY_CHART_TAGS = "chart_tags"
        private const val KEY_CHART_NOTE = "chart_note"

        private const val KEY_SCREEN = "screen"
        private const val KEY_MAIN_TAB = "main_tab"
        private const val KEY_CHART_RETURN_TAB = "chart_return_tab"
        private const val KEY_FORTUNES_THROUGH = "fortunes_through"
        private const val KEY_SELECTED_LUCK = "selected_luck"
        private const val KEY_SELECTED_FLOW_YEAR = "selected_flow_year"
        private const val KEY_SHOW_SIX_PILLARS = "show_six_pillars"
    }
}
