package io.github.rosale137.happysilentroommate.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.rosale137.happysilentroommate.audio.AudioLevelMeter
import io.github.rosale137.happysilentroommate.audio.MicChoice
import io.github.rosale137.happysilentroommate.audio.MicTarget
import io.github.rosale137.happysilentroommate.schedule.MINUTES_PER_DAY
import io.github.rosale137.happysilentroommate.schedule.QuietSchedule
import io.github.rosale137.happysilentroommate.schedule.QuietTime
import io.github.rosale137.happysilentroommate.settings.Settings.Companion.REMIND_MAX_S
import io.github.rosale137.happysilentroommate.settings.Settings.Companion.REMIND_MIN_S
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** How listening starts at the beginning of a quiet time. */
enum class AutoMode {
    /** The service waits in the background all day (small notification) and starts by itself. */
    Standby,

    /** A notification at the start time; one tap starts listening. */
    Reminder,
}

/** What lights up coral along with a buzz. */
enum class FlashMode {
    /** The elephant's sky and the box with the number (default). */
    Boxes,

    /** A coral wash over the whole screen. */
    WholeScreen,

    Off,
}

/** Noise limit and averaging time of one microphone. */
data class MicValues(val limitDb: Float, val windowSeconds: Float)

/**
 * Everything the user can adjust. The first block belongs to the active profile (see [Profile]):
 * these are its live values. The rest is global. Raw dBFS, as shown on the scope.
 */
data class Settings(
    val limitDb: Float = -35f,
    val windowSeconds: Float = 4f,
    /** First reminder while staying too loud. */
    val remindSeconds: Float = 8f,
    /** Reminders speed up until they come this often. Never more than [remindSeconds]. */
    val fastestRemindSeconds: Float = 2f,
    val hysteresisDb: Float = 3f,
    /** Main screen: the elephant scene and the plot, each above or below the number. */
    val showElephant: Boolean = true,
    val showPlot: Boolean = true,
    val elephantOnTop: Boolean = true,
    val flashMode: FlashMode = FlashMode.Boxes,
    val mic: MicChoice = MicChoice.Automatic,
    /**
     * The microphone [limitDb] and [windowSeconds] belong to, as a [MicTarget.key]: the one in
     * use, or the one last used.
     */
    val activeMic: String = MicTarget.AUTOMATIC,
    /** Saved limit and averaging time of every microphone used so far, by [MicTarget.key]. */
    val micValues: Map<String, MicValues> = emptyMap(),

    // ---- Global ----
    /** Listen on its own during the quiet times (master switch). */
    val autoEnabled: Boolean = false,
    val quietTimes: List<QuietTime> = listOf(QuietTime(1, 22 * 60, 7 * 60)),
    /** How quiet times start unless they say otherwise. */
    val autoMode: AutoMode = AutoMode.Standby,
    /** The user's own profiles. The active one's stored copy may lag behind: see [savedProfiles]. */
    val profiles: List<Profile> = emptyList(),
    /** [Profile.STANDARD_ID] or the id of one of [profiles]. */
    val activeProfileId: Int = Profile.STANDARD_ID,
    /** While a quiet time listens with its own profile: the profile to go back to afterwards. */
    val profileReturnId: Int? = null,
    /** Quiet times that started up to then were stopped by hand, see [QuietSchedule]. Not saved. */
    val quietStoppedAtMs: Long = 0L,
) {
    /**
     * Makes [key] the microphone in use: the current values are kept for the previous one, and
     * [key] gets its own back. A microphone used for the first time starts with the current values.
     * The standard profile never changes: there only the microphone in use is noted.
     */
    fun withActiveMic(key: String): Settings {
        if (key == activeMic) return this
        if (isStandard) return copy(activeMic = key)
        val current = MicValues(limitDb, windowSeconds)
        val next = micValues[key] ?: current
        return copy(
            activeMic = key,
            limitDb = next.limitDb,
            windowSeconds = next.windowSeconds,
            micValues = micValues + (activeMic to current) + (key to next),
        )
    }

    /** The values of microphone [key]: live for the one in use, saved for the others. */
    fun valuesOf(key: String): MicValues? =
        if (key == activeMic) MicValues(limitDb, windowSeconds) else micValues[key]

    val schedule: QuietSchedule
        get() = QuietSchedule(if (autoEnabled) quietTimes else emptyList(), autoMode, quietStoppedAtMs)

    /** The integration time in 100 ms chunks. */
    val windowChunks: Int
        get() = (windowSeconds * 1000 / AudioLevelMeter.CHUNK_MS).roundToInt().coerceAtLeast(1)

    // ---- Profiles ----

    val isStandard: Boolean get() = activeProfileId == Profile.STANDARD_ID

    val profileValues: ProfileValues
        get() = ProfileValues(
            limitDb, windowSeconds, remindSeconds, fastestRemindSeconds, hysteresisDb,
            showElephant, showPlot, elephantOnTop, flashMode, mic, activeMic, micValues,
        )

    fun withProfileValues(v: ProfileValues): Settings = copy(
        limitDb = v.limitDb, windowSeconds = v.windowSeconds, remindSeconds = v.remindSeconds,
        fastestRemindSeconds = v.fastestRemindSeconds, hysteresisDb = v.hysteresisDb,
        showElephant = v.showElephant, showPlot = v.showPlot, elephantOnTop = v.elephantOnTop,
        flashMode = v.flashMode, mic = v.mic, activeMic = v.activeMic, micValues = v.micValues,
    )

    /** The own profiles, the active one with its live values. */
    val savedProfiles: List<Profile>
        get() = profiles.map { if (it.id == activeProfileId) it.copy(values = profileValues) else it }

    fun profileName(id: Int): String? =
        if (id == Profile.STANDARD_ID) Profile.STANDARD_NAME else profiles.firstOrNull { it.id == id }?.name

    val activeProfileName: String get() = profileName(activeProfileId) ?: Profile.STANDARD_NAME

    /** Switches to profile [id], keeping the current values in the profile left behind. */
    fun withProfile(id: Int): Settings {
        if (id == activeProfileId) return this
        val saved = savedProfiles
        val target = if (id == Profile.STANDARD_ID) Profile.STANDARD_VALUES else saved.firstOrNull { it.id == id }?.values ?: return this
        return copy(profiles = saved, activeProfileId = id).withProfileValues(target)
    }

    val canAddProfile: Boolean get() = profiles.size < Profile.MAX_OWN

    /** A new profile named [name], from the current values or the standard ones; it becomes active. */
    fun withNewProfile(name: String, fromCurrent: Boolean): Settings {
        if (!canAddProfile) return this
        val id = (profiles.maxOfOrNull { it.id } ?: 0) + 1
        val values = if (fromCurrent) profileValues else Profile.STANDARD_VALUES
        return copy(profiles = savedProfiles + Profile(id, name.trim(), values)).withProfile(id)
    }

    fun withRenamedProfile(id: Int, name: String): Settings =
        copy(profiles = profiles.map { if (it.id == id) it.copy(name = name.trim()) else it })

    /**
     * Deletes profile [id]. If it was active, the first remaining profile (or the standard one)
     * takes over; quiet times that used it keep the active profile from now on.
     */
    fun withoutProfile(id: Int): Settings {
        if (id == Profile.STANDARD_ID) return this
        var s = this
        if (id == activeProfileId) {
            val next = profiles.firstOrNull { it.id != id }?.id ?: Profile.STANDARD_ID
            s = s.withProfile(next)
        }
        return s.copy(
            profiles = s.profiles.filter { it.id != id },
            quietTimes = s.quietTimes.map { if (it.profileId == id) it.copy(profileId = null) else it },
            profileReturnId = s.profileReturnId.takeIf { it != id },
        )
    }

    /** The active own profile back to the standard values, keeping its name. */
    fun withProfileReset(): Settings = if (isStandard) this else withProfileValues(Profile.STANDARD_VALUES)

    /** [other] changes something the profile holds (not only which microphone is in use). */
    fun changesProfile(other: Settings): Boolean =
        profileValues.copy(activeMic = "", micValues = emptyMap()) !=
            other.profileValues.copy(activeMic = "", micValues = emptyMap())

    // ---- Quiet times ----

    val canAddQuietTime: Boolean get() = quietTimes.size < QuietTime.MAX_COUNT

    fun withQuietTime(t: QuietTime): Settings = copy(quietTimes = quietTimes.map { if (it.id == t.id) t else it })

    fun withNewQuietTime(): Settings {
        if (!canAddQuietTime) return this
        val id = (quietTimes.maxOfOrNull { it.id } ?: 0) + 1
        return copy(quietTimes = quietTimes + QuietTime(id, 22 * 60, 7 * 60))
    }

    fun withoutQuietTime(id: Int): Settings = copy(quietTimes = quietTimes.filter { it.id != id })

    companion object {
        const val REMIND_MIN_S = 1f
        const val REMIND_MAX_S = 30f
        const val HYSTERESIS_MAX_DB = 10f
    }
}

/** What a profile holds: everything for measuring, buzzing and showing, not the quiet times. */
data class ProfileValues(
    val limitDb: Float,
    val windowSeconds: Float,
    val remindSeconds: Float,
    val fastestRemindSeconds: Float,
    val hysteresisDb: Float,
    val showElephant: Boolean,
    val showPlot: Boolean,
    val elephantOnTop: Boolean,
    val flashMode: FlashMode,
    val mic: MicChoice,
    val activeMic: String,
    val micValues: Map<String, MicValues>,
)

/** A named set of [ProfileValues], e.g. Home or Work. */
data class Profile(val id: Int, val name: String, val values: ProfileValues) {
    companion object {
        /** The fixed standard profile: the app's original settings, never changed. */
        const val STANDARD_ID = 0
        const val STANDARD_NAME = "Standard"
        const val MAX_OWN = 5
        const val MAX_NAME = 20
        val STANDARD_VALUES: ProfileValues = Settings().profileValues
    }
}

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Keeps [Settings] on this phone only (app-private storage). */
class SettingsStore(private val context: Context) {

    suspend fun load(): Settings {
        val defaults = Settings()
        return context.dataStore.data.map { p ->
            val loaded = Settings(
                limitDb = p[LIMIT] ?: defaults.limitDb,
                windowSeconds = p[WINDOW] ?: defaults.windowSeconds,
                remindSeconds = (p[REMIND] ?: defaults.remindSeconds).coerceIn(REMIND_MIN_S, REMIND_MAX_S),
                fastestRemindSeconds = p[FASTEST] ?: defaults.fastestRemindSeconds,
                hysteresisDb = p[HYSTERESIS] ?: defaults.hysteresisDb,
                showElephant = p[SHOW_ELEPHANT] ?: defaults.showElephant,
                showPlot = p[SHOW_PLOT] ?: defaults.showPlot,
                elephantOnTop = p[ELEPHANT_ON_TOP] ?: defaults.elephantOnTop,
                flashMode = FlashMode.entries.firstOrNull { it.name == p[FLASH_MODE] } ?: defaults.flashMode,
                mic = MicChoice.entries.firstOrNull { it.name == p[MIC] } ?: defaults.mic,
                activeMic = p[ACTIVE_MIC] ?: defaults.activeMic,
                micValues = decodeMicValues(p[MIC_VALUES]?.let { runCatching { JSONObject(it) }.getOrNull() }),
                autoEnabled = p[AUTO] ?: defaults.autoEnabled,
                autoMode = AutoMode.entries.firstOrNull { it.name == p[AUTO_MODE] } ?: defaults.autoMode,
                quietTimes = p[QUIET_TIMES]?.let(::decodeQuietTimes)
                    // Before several quiet times: the one daily window becomes the first, every day.
                    ?: listOfNotNull(p[QUIET_START]?.let { start ->
                        QuietTime(1, start.mod(MINUTES_PER_DAY), (p[QUIET_END] ?: start).mod(MINUTES_PER_DAY))
                    }).ifEmpty { defaults.quietTimes },
                profiles = p[PROFILES]?.let(::decodeProfiles) ?: emptyList(),
                activeProfileId = p[ACTIVE_PROFILE] ?: Profile.STANDARD_ID,
                profileReturnId = p[PROFILE_RETURN],
            )
            // Before profiles: the settings so far become the profile "Home".
            if (p[PROFILES] == null) {
                loaded.copy(profiles = listOf(Profile(1, "Home", loaded.profileValues)), activeProfileId = 1)
            } else {
                loaded
            }
        }.first()
    }

    suspend fun save(settings: Settings) {
        context.dataStore.edit { p ->
            p[LIMIT] = settings.limitDb
            p[WINDOW] = settings.windowSeconds
            p[REMIND] = settings.remindSeconds
            p[FASTEST] = settings.fastestRemindSeconds
            p[HYSTERESIS] = settings.hysteresisDb
            p[SHOW_ELEPHANT] = settings.showElephant
            p[SHOW_PLOT] = settings.showPlot
            p[ELEPHANT_ON_TOP] = settings.elephantOnTop
            p[FLASH_MODE] = settings.flashMode.name
            p[MIC] = settings.mic.name
            p[ACTIVE_MIC] = settings.activeMic
            p[MIC_VALUES] = encodeMicValues(settings.micValues).toString()
            p[AUTO] = settings.autoEnabled
            p[AUTO_MODE] = settings.autoMode.name
            p[QUIET_TIMES] = encodeQuietTimes(settings.quietTimes)
            p[PROFILES] = encodeProfiles(settings.savedProfiles)
            p[ACTIVE_PROFILE] = settings.activeProfileId
            val back = settings.profileReturnId
            if (back == null) p.remove(PROFILE_RETURN) else p[PROFILE_RETURN] = back
        }
    }

    private companion object {
        val LIMIT = floatPreferencesKey("limit_db")
        val WINDOW = floatPreferencesKey("window_seconds")
        val REMIND = floatPreferencesKey("remind_seconds")
        val FASTEST = floatPreferencesKey("fastest_remind_seconds")
        val HYSTERESIS = floatPreferencesKey("hysteresis_db")
        val AUTO = booleanPreferencesKey("auto_enabled")
        /** Before several quiet times; only read once, to carry the old window over. */
        val QUIET_START = intPreferencesKey("quiet_start_min")
        val QUIET_END = intPreferencesKey("quiet_end_min")
        val QUIET_TIMES = stringPreferencesKey("quiet_times")
        val AUTO_MODE = stringPreferencesKey("auto_mode")
        val SHOW_ELEPHANT = booleanPreferencesKey("show_elephant")
        val SHOW_PLOT = booleanPreferencesKey("show_plot")
        val ELEPHANT_ON_TOP = booleanPreferencesKey("elephant_on_top")
        val FLASH_MODE = stringPreferencesKey("flash_mode")
        val MIC = stringPreferencesKey("mic")
        val ACTIVE_MIC = stringPreferencesKey("active_mic")
        val MIC_VALUES = stringPreferencesKey("mic_values")
        val PROFILES = stringPreferencesKey("profiles")
        val ACTIVE_PROFILE = intPreferencesKey("active_profile")
        val PROFILE_RETURN = intPreferencesKey("profile_return")

        /** {"Phone": [-35.0, 4.0], ...}. */
        fun encodeMicValues(values: Map<String, MicValues>) = JSONObject().apply {
            values.forEach { (key, v) -> put(key, JSONArray().put(v.limitDb.toDouble()).put(v.windowSeconds.toDouble())) }
        }

        /** Back into a map; anything unreadable is skipped. */
        fun decodeMicValues(json: JSONObject?): Map<String, MicValues> {
            if (json == null) return emptyMap()
            return json.keys().asSequence().mapNotNull { key ->
                val a = json.optJSONArray(key) ?: return@mapNotNull null
                if (a.length() < 2) null else key to MicValues(a.optDouble(0).toFloat(), a.optDouble(1).toFloat())
            }.filter { (_, v) -> !v.limitDb.isNaN() && !v.windowSeconds.isNaN() }.toMap()
        }

        fun encodeQuietTimes(times: List<QuietTime>): String = JSONArray().apply {
            times.forEach { t ->
                put(
                    JSONObject().put("id", t.id).put("start", t.startMin).put("end", t.endMin)
                        .put("days", t.days).put("on", t.enabled)
                        .put("mode", t.mode?.name ?: JSONObject.NULL)
                        .put("profile", t.profileId ?: JSONObject.NULL),
                )
            }
        }.toString()

        fun decodeQuietTimes(text: String): List<QuietTime>? = runCatching {
            val a = JSONArray(text)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                QuietTime(
                    id = o.getInt("id"),
                    startMin = o.getInt("start").mod(MINUTES_PER_DAY),
                    endMin = o.getInt("end").mod(MINUTES_PER_DAY),
                    days = o.optInt("days", QuietTime.ALL_DAYS) and QuietTime.ALL_DAYS,
                    enabled = o.optBoolean("on", true),
                    mode = AutoMode.entries.firstOrNull { it.name == o.optString("mode") },
                    profileId = if (o.isNull("profile")) null else o.optInt("profile"),
                )
            }
        }.getOrNull()

        fun encodeProfiles(profiles: List<Profile>): String = JSONArray().apply {
            profiles.forEach { pr ->
                val v = pr.values
                put(
                    JSONObject().put("id", pr.id).put("name", pr.name)
                        .put("limit", v.limitDb.toDouble()).put("window", v.windowSeconds.toDouble())
                        .put("remind", v.remindSeconds.toDouble()).put("fastest", v.fastestRemindSeconds.toDouble())
                        .put("hysteresis", v.hysteresisDb.toDouble())
                        .put("elephant", v.showElephant).put("plot", v.showPlot).put("elephantOnTop", v.elephantOnTop)
                        .put("flash", v.flashMode.name).put("mic", v.mic.name).put("activeMic", v.activeMic)
                        .put("micValues", encodeMicValues(v.micValues)),
                )
            }
        }.toString()

        fun decodeProfiles(text: String): List<Profile>? = runCatching {
            val d = Profile.STANDARD_VALUES
            val a = JSONArray(text)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Profile(
                    id = o.getInt("id"),
                    name = o.optString("name", "Profile"),
                    values = ProfileValues(
                        limitDb = o.optDouble("limit", d.limitDb.toDouble()).toFloat(),
                        windowSeconds = o.optDouble("window", d.windowSeconds.toDouble()).toFloat(),
                        remindSeconds = o.optDouble("remind", d.remindSeconds.toDouble()).toFloat().coerceIn(REMIND_MIN_S, REMIND_MAX_S),
                        fastestRemindSeconds = o.optDouble("fastest", d.fastestRemindSeconds.toDouble()).toFloat(),
                        hysteresisDb = o.optDouble("hysteresis", d.hysteresisDb.toDouble()).toFloat(),
                        showElephant = o.optBoolean("elephant", d.showElephant),
                        showPlot = o.optBoolean("plot", d.showPlot),
                        elephantOnTop = o.optBoolean("elephantOnTop", d.elephantOnTop),
                        flashMode = FlashMode.entries.firstOrNull { it.name == o.optString("flash") } ?: d.flashMode,
                        mic = MicChoice.entries.firstOrNull { it.name == o.optString("mic") } ?: d.mic,
                        activeMic = o.optString("activeMic", d.activeMic),
                        micValues = decodeMicValues(o.optJSONObject("micValues")),
                    ),
                )
            }
        }.getOrNull()
    }
}
