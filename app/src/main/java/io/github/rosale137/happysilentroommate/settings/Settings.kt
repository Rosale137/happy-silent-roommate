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
import io.github.rosale137.happysilentroommate.schedule.QuietWindow
import io.github.rosale137.happysilentroommate.settings.Settings.Companion.REMIND_MAX_S
import io.github.rosale137.happysilentroommate.settings.Settings.Companion.REMIND_MIN_S
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** How listening starts at the beginning of the quiet time. */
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

/** Everything the user can adjust on the monitor screen. Raw dBFS, as shown on the scope. */
data class Settings(
    val limitDb: Float = -35f,
    val windowSeconds: Float = 4f,
    /** First reminder while staying too loud. */
    val remindSeconds: Float = 8f,
    /** Reminders speed up until they come this often. Never more than [remindSeconds]. */
    val fastestRemindSeconds: Float = 2f,
    val hysteresisDb: Float = 3f,
    /** Listen on its own during the quiet time. */
    val autoEnabled: Boolean = false,
    /** Quiet time, in minutes after midnight. */
    val quietStartMin: Int = 21 * 60,
    val quietEndMin: Int = 23 * 60 + 30,
    val autoMode: AutoMode = AutoMode.Standby,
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
) {
    /**
     * Makes [key] the microphone in use: the current values are kept for the previous one, and
     * [key] gets its own back. A microphone used for the first time starts with the current values.
     */
    fun withActiveMic(key: String): Settings {
        if (key == activeMic) return this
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

    val quietWindow: QuietWindow get() = QuietWindow(quietStartMin, quietEndMin)

    /** The integration time in 100 ms chunks. */
    val windowChunks: Int
        get() = (windowSeconds * 1000 / AudioLevelMeter.CHUNK_MS).roundToInt().coerceAtLeast(1)

    companion object {
        const val REMIND_MIN_S = 1f
        const val REMIND_MAX_S = 30f
        const val HYSTERESIS_MAX_DB = 10f
    }
}

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Keeps [Settings] on this phone only (app-private storage). */
class SettingsStore(private val context: Context) {

    suspend fun load(): Settings {
        val defaults = Settings()
        return context.dataStore.data.map { p ->
            Settings(
                limitDb = p[LIMIT] ?: defaults.limitDb,
                windowSeconds = p[WINDOW] ?: defaults.windowSeconds,
                remindSeconds = (p[REMIND] ?: defaults.remindSeconds).coerceIn(REMIND_MIN_S, REMIND_MAX_S),
                fastestRemindSeconds = p[FASTEST] ?: defaults.fastestRemindSeconds,
                hysteresisDb = p[HYSTERESIS] ?: defaults.hysteresisDb,
                autoEnabled = p[AUTO] ?: defaults.autoEnabled,
                quietStartMin = (p[QUIET_START] ?: defaults.quietStartMin).mod(MINUTES_PER_DAY),
                quietEndMin = (p[QUIET_END] ?: defaults.quietEndMin).mod(MINUTES_PER_DAY),
                autoMode = AutoMode.entries.firstOrNull { it.name == p[AUTO_MODE] } ?: defaults.autoMode,
                showElephant = p[SHOW_ELEPHANT] ?: defaults.showElephant,
                showPlot = p[SHOW_PLOT] ?: defaults.showPlot,
                elephantOnTop = p[ELEPHANT_ON_TOP] ?: defaults.elephantOnTop,
                flashMode = FlashMode.entries.firstOrNull { it.name == p[FLASH_MODE] } ?: defaults.flashMode,
                mic = MicChoice.entries.firstOrNull { it.name == p[MIC] } ?: defaults.mic,
                activeMic = p[ACTIVE_MIC] ?: defaults.activeMic,
                micValues = decodeMicValues(p[MIC_VALUES]),
            )
        }.first()
    }

    suspend fun save(settings: Settings) {
        context.dataStore.edit { p ->
            p[LIMIT] = settings.limitDb
            p[WINDOW] = settings.windowSeconds
            p[REMIND] = settings.remindSeconds
            p[FASTEST] = settings.fastestRemindSeconds
            p[HYSTERESIS] = settings.hysteresisDb
            p[AUTO] = settings.autoEnabled
            p[QUIET_START] = settings.quietStartMin
            p[QUIET_END] = settings.quietEndMin
            p[AUTO_MODE] = settings.autoMode.name
            p[SHOW_ELEPHANT] = settings.showElephant
            p[SHOW_PLOT] = settings.showPlot
            p[ELEPHANT_ON_TOP] = settings.elephantOnTop
            p[FLASH_MODE] = settings.flashMode.name
            p[MIC] = settings.mic.name
            p[ACTIVE_MIC] = settings.activeMic
            p[MIC_VALUES] = JSONObject().apply {
                settings.micValues.forEach { (key, v) ->
                    put(key, JSONArray().put(v.limitDb.toDouble()).put(v.windowSeconds.toDouble()))
                }
            }.toString()
        }
    }

    private companion object {
        val LIMIT = floatPreferencesKey("limit_db")
        val WINDOW = floatPreferencesKey("window_seconds")
        val REMIND = floatPreferencesKey("remind_seconds")
        val FASTEST = floatPreferencesKey("fastest_remind_seconds")
        val HYSTERESIS = floatPreferencesKey("hysteresis_db")
        val AUTO = booleanPreferencesKey("auto_enabled")
        val QUIET_START = intPreferencesKey("quiet_start_min")
        val QUIET_END = intPreferencesKey("quiet_end_min")
        val AUTO_MODE = stringPreferencesKey("auto_mode")
        val SHOW_ELEPHANT = booleanPreferencesKey("show_elephant")
        val SHOW_PLOT = booleanPreferencesKey("show_plot")
        val ELEPHANT_ON_TOP = booleanPreferencesKey("elephant_on_top")
        val FLASH_MODE = stringPreferencesKey("flash_mode")
        val MIC = stringPreferencesKey("mic")
        val ACTIVE_MIC = stringPreferencesKey("active_mic")
        val MIC_VALUES = stringPreferencesKey("mic_values")

        /** {"Phone": [-35.0, 4.0], ...} back into a map; anything unreadable is skipped. */
        fun decodeMicValues(text: String?): Map<String, MicValues> {
            val json = runCatching { JSONObject(text ?: return emptyMap()) }.getOrNull() ?: return emptyMap()
            return json.keys().asSequence().mapNotNull { key ->
                val a = json.optJSONArray(key) ?: return@mapNotNull null
                if (a.length() < 2) null else key to MicValues(a.optDouble(0).toFloat(), a.optDouble(1).toFloat())
            }.filter { (_, v) -> !v.limitDb.isNaN() && !v.windowSeconds.isNaN() }.toMap()
        }
    }
}
