package io.github.rosale137.happysilentroommate.monitor

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import io.github.rosale137.happysilentroommate.alerts.AlertPolicy
import io.github.rosale137.happysilentroommate.alerts.AlertStrength
import io.github.rosale137.happysilentroommate.audio.AudioLevelMeter
import io.github.rosale137.happysilentroommate.audio.HISTORY_SECONDS
import io.github.rosale137.happysilentroommate.audio.averageDbOrNull
import io.github.rosale137.happysilentroommate.audio.MicChoice
import io.github.rosale137.happysilentroommate.audio.MicKind
import io.github.rosale137.happysilentroommate.audio.MicRoute
import io.github.rosale137.happysilentroommate.audio.MicTarget
import io.github.rosale137.happysilentroommate.haptics.Haptics
import io.github.rosale137.happysilentroommate.haptics.MicSignal
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.settings.SettingsStore
import io.github.rosale137.happysilentroommate.schedule.QuietTimeScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the background service is doing. */
enum class ServiceStatus {
    Off,

    /** Running in standby, outside the quiet time: microphone off. */
    Waiting,

    /** Started by hand with "Start listening". */
    ListeningManual,

    /** Started by the quiet time; stops on its own at the end. */
    ListeningAuto;

    val listening: Boolean get() = this == ListeningManual || this == ListeningAuto
}

/** Everything the screen and the notification show. Numbers only, never audio. */
data class MonitorState(
    /** One mean-square power per 100 ms, oldest first. */
    val powers: List<Double> = emptyList(),
    val micError: String? = null,
    /** The integrated level is above the limit right now. */
    val aboveLimit: Boolean = false,
    val alertCount: Int = 0,
    /** Wall-clock time of the last buzz. */
    val lastAlertAt: Long? = null,
    val lastAlertStrength: AlertStrength? = null,
    /** Urgency stage of the alerts, see [AlertPolicy]: for the elephant. */
    val urgencyStage: Int = 0,
    val loudStretch: Boolean = false,
    /** [SystemClock.elapsedRealtime] when the last loud stretch ended, while calming down. */
    val quietSinceMs: Long? = null,
    /** Which microphone is in use, when it is not Android's own choice, or a stand-in notice. */
    val micNote: String? = null,
    /** The chosen microphone was connected earlier in this session and is gone now. */
    val micLost: Boolean = false,
    /** The kind of microphone recording right now, while listening. */
    val micKind: MicKind? = null,
    /** The kind that was lost, while [micLost]. */
    val lostKind: MicKind? = null,
    /** The user closed the message about the lost microphone: show the phone's as normal. */
    val lostSeen: Boolean = false,
) {
    /** Show the lost microphone (red symbol, notification) until the user has seen it. */
    val showLost: Boolean get() = micLost && !lostSeen
}

/**
 * The one place that listens, decides and buzzes. Lives as long as the app process, so the
 * screen and the background service share it. Only [MonitorService] listens; the screen shows.
 *
 * Every call of [listen] is a new session: buzz counter, plot and urgency start from zero.
 * Only one caller holds the microphone at a time ([listen] waits for the previous one to let go).
 */
object MonitorEngine {

    private const val SAVE_DELAY_MS = 500L
    private const val HISTORY_CHUNKS = HISTORY_SECONDS * 1000 / AudioLevelMeter.CHUNK_MS

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val meter = AudioLevelMeter()
    private val policy = AlertPolicy()
    private val micLock = Mutex()

    /** Readings before this time are ignored: they contain our own vibration. */
    private var ignoreUntilMs = 0L

    /**
     * Extra time ignored after the vibration ends: the motor rings out, and each reading
     * arrives a little after the sound it contains.
     */
    private const val IGNORE_AFTER_BUZZ_MS = 400L

    /** While the chosen microphone stays lost, the rattle comes again this often. */
    private const val LOST_REPEAT_MS = 5 * 60 * 1000L

    private lateinit var haptics: Haptics
    private lateinit var appContext: Context
    private var initialized = false

    private val _state = MutableStateFlow(MonitorState())
    val state: StateFlow<MonitorState> = _state.asStateFlow()

    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    /** Set by [MonitorService]. */
    val serviceStatus = MutableStateFlow(ServiceStatus.Off)

    private val settingsLoaded = CompletableDeferred<Unit>()

    private val _buzzes = MutableSharedFlow<AlertStrength>(extraBufferCapacity = 8)

    /** Every buzz (alerts and tests), so the screen can flash along. */
    val buzzes: SharedFlow<AlertStrength> = _buzzes

    /** Call before anything else; cheap to call again. Loads the saved settings. */
    @OptIn(FlowPreview::class)
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        appContext = app
        haptics = Haptics(app)
        val store = SettingsStore(app)
        scope.launch {
            _settings.value = store.load()
            settingsLoaded.complete(Unit)
            _settings.drop(1).debounce(SAVE_DELAY_MS).collect { store.save(it) }
        }
        // Keep the quiet-time alarm in step with the settings.
        scope.launch {
            settingsLoaded.await()
            _settings
                .map { listOf(it.autoEnabled, it.quietTimes, it.autoMode) }
                .distinctUntilChanged()
                .collect { QuietTimeScheduler.update(app, _settings.value) }
        }
    }

    /** The saved settings, once they are loaded. Call [init] first. */
    suspend fun awaitSettings(): Settings {
        settingsLoaded.await()
        return _settings.value
    }

    fun updateSettings(settings: Settings) {
        _settings.value = settings
    }

    fun testBuzz(strength: AlertStrength) = buzz(strength)

    /** Reset button on the main screen: clears the buzz count only, the urgency stays. */
    fun resetCount() {
        _state.update { it.copy(alertCount = 0, lastAlertAt = null, lastAlertStrength = null) }
    }

    /**
     * Listens until the calling coroutine is cancelled, as a new session. Needs the RECORD_AUDIO
     * permission. If another caller is listening, waits until it stops.
     */
    suspend fun listen() = micLock.withLock { try { listenInner() } finally { currentTarget = null } }

    private suspend fun listenInner() {
        policy.clear()
        _state.value = MonitorState()
        val audio = appContext.getSystemService(AudioManager::class.java)
        var previous: MicTarget? = null
        // Was the chosen microphone connected at some point of this session?
        var hadChosen = false
        // A different microphone chosen, or one connected or gone: record again with the right one.
        combine(_settings.map { it.mic }.distinctUntilChanged(), MicRoute.deviceChanges(audio)) { mic, _ ->
            MicRoute.resolve(audio, mic)
        }.distinctUntilChanged().collectLatest { target ->
            val before = previous
            previous = target
            currentTarget = target
            if (before?.choice != target.choice) hadChosen = false
            val lost = target.standIn && hadChosen
            if (before != null && before.choice == target.choice) {
                if (lost && !before.standIn) micSignal(MicSignal.Lost)
                // Back again, or connected for the first time after listening started.
                if (before.standIn && !target.standIn) micSignal(MicSignal.Found)
            }
            if (!target.standIn) hadChosen = true
            _settings.update { it.withActiveMic(target.key) }
            val lostKind = if (lost) before?.takeIf { !it.standIn }?.let { MicKind.ofKey(it.key) } ?: _state.value.lostKind else null
            _state.update {
                it.copy(micNote = micNote(target, lost), micLost = lost, lostKind = lostKind, lostSeen = false, micError = null, micKind = MicKind.ofKey(target.key))
            }
            popupFor(before, target, lost)?.let { _micMessage.value = it }
            coroutineScope {
                if (lost) {
                    launch {
                        // Until the user closes the message: then they know.
                        while (true) {
                            delay(LOST_REPEAT_MS)
                            if (_state.value.lostSeen) break
                            micSignal(MicSignal.Lost)
                        }
                    }
                }
                meter.powers(appContext, target) { kind -> _state.update { it.copy(micKind = kind) } }
                    .catch { e -> _state.update { it.copy(micError = e.message ?: "Microphone error") } }
                    .collect { power -> onPower(power) }
            }
        }
    }

    /** The microphone in use while listening, so a profile switch takes that one's values. */
    private var currentTarget: MicTarget? = null

    /** Switches to profile [id], with the values of the microphone in use. */
    fun switchProfile(id: Int) {
        _settings.update { s ->
            val switched = s.withProfile(id)
            switched.withActiveMic(currentTarget?.key ?: MicRoute.resolve(audioManager(), switched.mic).key)
        }
    }

    /** A quiet time starts with its own profile: remember the active one to come back to. */
    fun enterQuietProfile(id: Int) {
        val before = _settings.value.activeProfileId
        switchProfile(id)
        _settings.update { it.copy(profileReturnId = before) }
    }

    /** The quiet time is over: back to the profile used before it. */
    fun leaveQuietProfile() {
        val back = _settings.value.profileReturnId ?: return
        _settings.update { it.copy(profileReturnId = null) }
        if (_settings.value.profileName(back) != null) switchProfile(back)
    }

    private fun audioManager(): AudioManager = appContext.getSystemService(AudioManager::class.java)

    /** Settings: choosing a microphone also brings its values, even while not listening. */
    fun chooseMic(choice: MicChoice) {
        val target = MicRoute.resolve(appContext.getSystemService(AudioManager::class.java), choice)
        _settings.update { it.copy(mic = choice).withActiveMic(target.key) }
    }

    private fun micNote(target: MicTarget, lost: Boolean): String? {
        val wanted = when (target.choice) {
            MicChoice.Automatic, MicChoice.Phone -> return null
            MicChoice.Headset -> "headset microphone"
            MicChoice.Bluetooth -> "Bluetooth microphone"
        }
        return when {
            lost -> "${wanted.replaceFirstChar { it.uppercase() }} lost – using the phone's"
            target.standIn -> "No $wanted connected – using the phone's"
            else -> target.bluetoothName?.let { "Bluetooth: $it" } ?: "Headset microphone"
        }
    }

    private val _micMessage = MutableStateFlow<String?>(null)

    /** A microphone message for the popup, until the user closes it. */
    val micMessage: StateFlow<String?> = _micMessage.asStateFlow()

    fun closeMicMessage() {
        _micMessage.value = null
        _state.update { if (it.micLost) it.copy(lostSeen = true) else it }
    }

    /** Shows [text] in the popup again, e.g. after a tap on the microphone symbol. */
    fun showMicMessage(text: String) {
        _micMessage.value = text
    }

    /** What the popup says when the microphone changes; null when nothing is worth saying. */
    private fun popupFor(before: MicTarget?, target: MicTarget, lost: Boolean): String? {
        val name = target.bluetoothName ?: if (target.key == MicTarget.HEADSET) "the headset microphone" else null
        val sameChoice = before != null && before.choice == target.choice
        return when {
            lost -> before?.bluetoothName?.let { "$it lost – using the phone's microphone" } ?: micNote(target, lost = true)
            sameChoice && before!!.standIn && !target.standIn -> "${name?.replaceFirstChar { it.uppercase() }} is back"
            sameChoice -> null
            target.standIn -> micNote(target, lost = false)
            name != null -> "Listening with $name"
            before != null -> if (target.choice == MicChoice.Automatic) "Android chooses the microphone" else "Listening with the phone's microphone"
            else -> null
        }
    }

    private fun micSignal(signal: MicSignal) {
        ignoreUntilMs = SystemClock.elapsedRealtime() + Haptics.durationMs(signal) + IGNORE_AFTER_BUZZ_MS
        haptics.signal(signal)
    }

    private fun onPower(measured: Double) {
        val nowMs = SystemClock.elapsedRealtime()
        // The microphone hears our own vibration (about -25 dBFS with the phone on a table),
        // which would look like loud talking and trigger the next buzz. Ignore it.
        val ignored = nowMs < ignoreUntilMs
        val power = if (ignored) Double.NaN else measured
        val s = _settings.value
        val powers = (_state.value.powers + power).takeLast(HISTORY_CHUNKS)
        val level = averageDbOrNull(powers, s.windowChunks)
        if (ignored || level == null) {
            _state.update { it.copy(powers = powers) }
            return
        }
        val strength = policy.update(
            levelDb = level,
            limitDb = s.limitDb.toDouble(),
            hysteresisDb = s.hysteresisDb.toDouble(),
            firstRemindMs = (s.remindSeconds * 1000).toLong(),
            fastestRemindMs = (s.fastestRemindSeconds * 1000).toLong(),
            nowMs = nowMs,
        )
        _state.update {
            val base = it.copy(
                powers = powers,
                aboveLimit = level > s.limitDb,
                urgencyStage = policy.stage,
                loudStretch = policy.loud,
                quietSinceMs = policy.quietSince,
            )
            if (strength == null) {
                base
            } else {
                base.copy(
                    alertCount = it.alertCount + 1,
                    lastAlertAt = System.currentTimeMillis(),
                    lastAlertStrength = strength,
                )
            }
        }
        if (strength != null) buzz(strength)
    }

    private fun buzz(strength: AlertStrength) {
        ignoreUntilMs = SystemClock.elapsedRealtime() + Haptics.durationMs(strength) + IGNORE_AFTER_BUZZ_MS
        haptics.buzz(strength)
        _buzzes.tryEmit(strength)
    }
}
