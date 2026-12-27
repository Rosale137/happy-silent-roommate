package io.github.rosale137.happysilentroommate

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.rosale137.happysilentroommate.alerts.AlertStrength
import io.github.rosale137.happysilentroommate.monitor.MonitorEngine
import io.github.rosale137.happysilentroommate.monitor.MonitorService
import io.github.rosale137.happysilentroommate.monitor.ServiceStatus
import io.github.rosale137.happysilentroommate.audio.MicChoice
import io.github.rosale137.happysilentroommate.settings.FlashMode
import io.github.rosale137.happysilentroommate.ui.NameDialog
import io.github.rosale137.happysilentroommate.ui.freeName
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.ui.HelpScreen
import io.github.rosale137.happysilentroommate.ui.HelpTopic
import io.github.rosale137.happysilentroommate.ui.LocalOpenHelp
import io.github.rosale137.happysilentroommate.ui.MonitorScreen
import io.github.rosale137.happysilentroommate.ui.Screen
import io.github.rosale137.happysilentroommate.ui.SettingsScreen
import io.github.rosale137.happysilentroommate.ui.theme.Coral
import io.github.rosale137.happysilentroommate.ui.theme.HappysilentroommateTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The screen shows and adjusts what [MonitorEngine] does. Opening it does not listen: only
 * [MonitorService] does, started with the Start button or by the quiet time, and it keeps going
 * with the screen off and in other apps until Stop.
 */
class MainActivity : ComponentActivity() {

    private var micGranted by mutableStateOf(false)

    /** The test button plays the patterns in turn. */
    private var nextTestStrength by mutableStateOf(AlertStrength.Gentle)

    /** A change to the fixed standard profile, waiting for "Save as a new profile?". */
    private var standardChange by mutableStateOf<StandardChange?>(null)

    private class StandardChange(val settings: Settings, val mic: MicChoice?)

    /** Screens opened on top of the main screen; back pops the last one. */
    private val backStack = mutableStateListOf<Screen>()

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }

    /** What to do once the notification permission was answered; it goes ahead either way. */
    private var afterNotificationPermission: (() -> Unit)? = null
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            afterNotificationPermission?.invoke()
            afterNotificationPermission = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        MonitorEngine.init(this)
        micGranted = hasPermission(Manifest.permission.RECORD_AUDIO)
        handleIntent(intent)

        // Opening the app switches standby on again if it is not running (e.g. after a restart).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val s = MonitorEngine.awaitSettings()
                if (micGranted && s.schedule.usesStandby &&
                    MonitorEngine.serviceStatus.value == ServiceStatus.Off
                ) {
                    MonitorService.startAuto(this@MainActivity)
                }
            }
        }

        setContent {
            HappysilentroommateTheme {
                val state by MonitorEngine.state.collectAsState()
                val settings by MonitorEngine.settings.collectAsState()
                val status by MonitorEngine.serviceStatus.collectAsState()
                val micMessage by MonitorEngine.micMessage.collectAsState()

                // Visual twin of the vibration, fading out: by default the elephant's sky and the
                // number box turn coral (never the animals), or the whole screen, or nothing.
                val flash = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    MonitorEngine.buzzes.collectLatest { strength ->
                        if (MonitorEngine.settings.value.flashMode == FlashMode.Off) return@collectLatest
                        flash.snapTo(
                            when (strength) {
                                AlertStrength.Gentle -> 0.3f
                                AlertStrength.Medium -> 0.45f
                                AlertStrength.Strong -> 0.6f
                            },
                        )
                        flash.animateTo(0f, tween(FLASH_FADE_MS))
                    }
                }
                val background = MaterialTheme.colorScheme.background
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind { drawRect(background) }
                        .drawWithContent {
                            drawContent()
                            if (settings.flashMode == FlashMode.WholeScreen && flash.value > 0f) {
                                drawRect(Coral.copy(alpha = flash.value))
                            }
                        },
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) { innerPadding ->
                    val openHelp: (HelpTopic?) -> Unit =
                        { backStack.add(Screen.Help(it)) }
                    val pop: () -> Unit = { backStack.removeLastOrNull() }
                    BackHandler(enabled = backStack.isNotEmpty(), onBack = pop)
                    CompositionLocalProvider(LocalOpenHelp provides openHelp) {
                        val content = Modifier.padding(innerPadding)
                        when (val screen = backStack.lastOrNull() ?: Screen.Main) {
                            Screen.Main -> MonitorScreen(
                                micGranted = micGranted,
                                state = state,
                                settings = settings,
                                onSettingsChange = ::changeSettings,
                                onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                status = status,
                                onStartListening = { withNotificationPermission { MonitorService.startManual(this) } },
                                onStopListening = { MonitorService.stop(this) },
                                onStopForTonight = { MonitorService.stopForTonight(this) },
                                onOpenSettings = { backStack.add(Screen.Settings) },
                                onResetCount = MonitorEngine::resetCount,
                                modifier = content,
                                buzzes = MonitorEngine.buzzes,
                                flash = { if (settings.flashMode == FlashMode.Boxes) flash.value else 0f },
                                micMessage = micMessage,
                                onCloseMicMessage = MonitorEngine::closeMicMessage,
                                onShowMicMessage = MonitorEngine::showMicMessage,
                                onSwitchProfile = MonitorEngine::switchProfile,
                            )
                            Screen.Settings -> SettingsScreen(
                                settings = settings,
                                onSettingsChange = ::changeSettings,
                                onMicChoose = ::chooseMic,
                                onSwitchProfile = MonitorEngine::switchProfile,
                                nextTestStrength = nextTestStrength,
                                onTestVibration = {
                                    MonitorEngine.testBuzz(nextTestStrength)
                                    nextTestStrength = AlertStrength.entries[
                                        (nextTestStrength.ordinal + 1) % AlertStrength.entries.size,
                                    ]
                                },
                                onBack = pop,
                                modifier = content,
                            )
                            is Screen.Help -> HelpScreen(
                                settings = settings,
                                openTopic = screen.topic,
                                onBack = pop,
                                modifier = content,
                            )
                        }
                    }
                }
                standardChange?.let { change ->
                    NameDialog(
                        title = "Standard can't be changed",
                        text = "Save the change as a new profile?",
                        initial = freeName(settings, "Profile"),
                        settings = settings,
                        onConfirm = { name ->
                            MonitorEngine.updateSettings(change.settings.withNewProfile(name, fromCurrent = true))
                            change.mic?.let(MonitorEngine::chooseMic)
                        },
                        onDismiss = { standardChange = null },
                    )
                }
            }
        }
    }

    /** Settings: a microphone chosen. On the standard profile, ask first. */
    private fun chooseMic(choice: MicChoice) {
        val s = MonitorEngine.settings.value
        if (s.isStandard && choice != s.mic) {
            if (s.canAddProfile) standardChange = StandardChange(s.copy(mic = choice), choice)
            return
        }
        MonitorEngine.chooseMic(choice)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** The reminder notification opens the app with this action: start the quiet time now. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_START_QUIET_TIME && micGranted) {
            MonitorService.startQuietTimeNow(this)
            intent.action = null
        }
    }

    private fun changeSettings(new: Settings) {
        val old = MonitorEngine.settings.value
        // The standard profile never changes: offer to keep the change in a new profile.
        if (old.isStandard && new.isStandard && old.changesProfile(new)) {
            if (old.canAddProfile && standardChange == null) standardChange = StandardChange(new, null)
            return
        }
        MonitorEngine.updateSettings(new)
        val quietTimeChanged = new.autoEnabled != old.autoEnabled || new.autoMode != old.autoMode ||
            new.quietTimes != old.quietTimes
        if (!quietTimeChanged || !new.autoEnabled || !micGranted) return
        // Both modes need notifications; standby starts its service now, while the app is open.
        withNotificationPermission {
            if (new.schedule.usesStandby &&
                MonitorEngine.serviceStatus.value == ServiceStatus.Off
            ) {
                MonitorService.startAuto(this)
            }
        }
    }

    private fun withNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            afterNotificationPermission = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_START_QUIET_TIME = "io.github.rosale137.happysilentroommate.START_QUIET_TIME"
        private const val FLASH_FADE_MS = 1200
    }
}
