package eu.kanade.tachiyomi.data.preference

import androidx.annotation.StringRes
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.source.model.SManga
import yokai.i18n.MR
import yokai.util.lang.getString

// Library
const val MANGA_NON_COMPLETED = "manga_ongoing"
const val MANGA_HAS_UNREAD = "manga_fully_read"
const val MANGA_NON_READ = "manga_started"
const val MANGA_CANCELLED = "manga_cancelled"
const val MANGA_OUTSIDE_RELEASE_PERIOD = "manga_outside_release_period"

/** Sources without a status of their own for dropped series list them as cancelled. */
val CANCELLED_STATUSES = setOf(SManga.CANCELLED, SManga.DROPPED)

// Sentinel value for `libraryUpdateInterval`: update once every 24 hours at a user-picked
// time of day (`libraryUpdateCustomTimeOfDay`) instead of a fixed hour interval.
const val LIBRARY_UPDATE_INTERVAL_CUSTOM = -1

// Device
const val DEVICE_ONLY_ON_WIFI = "wifi"
const val DEVICE_CHARGING = "ac"
const val DEVICE_BATTERY_NOT_LOW = "battery_not_low"

object PreferenceValues {
    enum class SecureScreenMode(val titleResId: StringResource) {
        ALWAYS(MR.strings.always),
        INCOGNITO(MR.strings.incognito_mode),
        NEVER(MR.strings.never),
    }

    enum class ReaderHideThreshold(val titleResId: StringResource, val threshold: Int) {
        HIGHEST(MR.strings.pref_highest, 5),
        HIGH(MR.strings.pref_high, 13),
        LOW(MR.strings.pref_low, 31),
        LOWEST(MR.strings.pref_lowest, 47),
    }

    enum class MigrationSourceOrder(val value: Int, val titleResId: StringResource) {
        Alphabetically(0, MR.strings.alphabetically),
        MostEntries(1, MR.strings.most_entries),
        Obsolete(2, MR.strings.obsolete),
        ;

        companion object {
            fun fromValue(preference: Int) = entries.find { it.value == preference } ?: Alphabetically
            fun fromPreference(pref: PreferencesHelper) = fromValue(pref.migrationSourceOrder().get())
        }
    }
}
