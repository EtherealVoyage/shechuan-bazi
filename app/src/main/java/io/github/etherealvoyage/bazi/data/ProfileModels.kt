package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.InputDraft
import io.github.etherealvoyage.bazi.ui.LongitudeHemisphere
import io.github.etherealvoyage.bazi.ui.OverseasDstChoice
import io.github.etherealvoyage.bazi.ui.PlaceMode
import io.github.etherealvoyage.bazi.ui.SelectedPlaceDraft
import java.math.BigDecimal

// 档案只持久化原始出生输入与用户元数据，绝不存四柱/大运计算结果；每次打开按最新设置实时排盘。
data class BirthProfile(
    val id: String,
    val name: String,
    val gender: Gender,
    val calendarMode: CalendarMode,
    val year: Int,
    val month: Int,
    val day: Int,
    val leapMonth: Boolean,
    val hour: Int,
    val minute: Int,
    val placeMode: PlaceMode,
    val placeId: String? = null,
    val placeName: String = "",
    val placeAdminPath: String = "",
    val longitude: BigDecimal? = null,
    val timeZone: TimeZoneSpec = TimeZoneSpec.ChinaMainlandUtc8,
    val daylightSaving: Boolean = false,
    val dstOverride: Boolean? = null,
    val tags: List<String> = emptyList(),
    val note: String = "",
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val placeNeedsReselect: Boolean = false,
) {
    fun toInputDraft(): InputDraft {
        val hemisphere = if ((longitude?.signum() ?: 1) < 0) {
            LongitudeHemisphere.WEST
        } else {
            LongitudeHemisphere.EAST
        }
        val selected = if (
            placeMode == PlaceMode.SELECT_PLACE &&
            !placeNeedsReselect &&
            !placeId.isNullOrBlank() &&
            longitude != null
        ) {
            SelectedPlaceDraft(
                placeId = placeId,
                displayName = placeName,
                adminPath = placeAdminPath.ifBlank { placeName },
                longitude = longitude,
                timeZone = timeZone,
            )
        } else {
            null
        }
        val overseasChoice = when (dstOverride) {
            null -> OverseasDstChoice.AUTO
            true -> OverseasDstChoice.FORCE_ON
            false -> OverseasDstChoice.FORCE_OFF
        }
        val effectiveDst = when {
            placeMode == PlaceMode.DIRECT_SOLAR -> false
            placeMode == PlaceMode.SELECT_PLACE && selected != null && !selected.isChinaMainland -> false
            placeMode == PlaceMode.MANUAL_LONGITUDE && timeZone is TimeZoneSpec.Iana -> false
            else -> daylightSaving
        }
        return InputDraft(
            name = name,
            year = year.toString(),
            month = month.toString().padStart(2, '0'),
            day = day.toString().padStart(2, '0'),
            hour = hour.toString().padStart(2, '0'),
            minute = minute.toString().padStart(2, '0'),
            leapMonth = if (calendarMode == CalendarMode.LUNAR) leapMonth else false,
            gender = gender,
            calendarMode = calendarMode,
            placeMode = placeMode,
            selectedPlace = selected,
            longitudeText = longitude?.abs()?.stripTrailingZeros()?.toPlainString() ?: "",
            longitudeHemisphere = hemisphere,
            manualTimeZone = timeZone,
            daylightSaving = effectiveDst,
            overseasDstChoice = overseasChoice,
            activeProfileId = id,
            activeProfileTags = tags,
            activeProfileNote = note,
        )
    }
}

sealed interface ProfilesLoadState {
    data object Loading : ProfilesLoadState
    data class Ready(val profiles: List<BirthProfile>) : ProfilesLoadState
    data class Failed(val reason: String) : ProfilesLoadState
}

sealed interface ProfileSaveOutcome {
    data class Success(val profile: BirthProfile) : ProfileSaveOutcome
    data class Failure(val reason: String) : ProfileSaveOutcome
}

enum class ImportConflictStrategy {
    SKIP_EXISTING,
    OVERWRITE_EXISTING,
}

data class ProfileImportPreview(
    val formatLabel: String,
    val incoming: List<BirthProfile>,
    val conflictCount: Int,
    val newCount: Int,
    val reselectCount: Int,
)

data class ProfileImportOutcome(
    val importedCount: Int,
    val overwrittenCount: Int,
    val skippedCount: Int,
    val error: String? = null,
)
