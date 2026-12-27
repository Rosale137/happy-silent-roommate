package io.github.rosale137.happysilentroommate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TextButton
import io.github.rosale137.happysilentroommate.ui.theme.Amber
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.audio.averageDbOrNull
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.ui.theme.Coral
import io.github.rosale137.happysilentroommate.ui.theme.HappysilentroommateTheme
import io.github.rosale137.happysilentroommate.monitor.MonitorState
import io.github.rosale137.happysilentroommate.monitor.ServiceStatus
import io.github.rosale137.happysilentroommate.schedule.QuietWindow
import io.github.rosale137.happysilentroommate.ui.theme.Surface1
import io.github.rosale137.happysilentroommate.ui.theme.Surface2
import io.github.rosale137.happysilentroommate.ui.theme.TextPrimary
import io.github.rosale137.happysilentroommate.ui.theme.Teal
import io.github.rosale137.happysilentroommate.ui.theme.TextMuted
import io.github.rosale137.happysilentroommate.alerts.AlertStrength
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Main screen: the live level in the middle, the elephant and the plot above and below it (as set
 * in the settings; the plot is also where the limit is set), the listening button at the bottom.
 * Everything set only once lives in [SettingsScreen], explanations in [HelpScreen].
 */
@Composable
fun MonitorScreen(
    micGranted: Boolean,
    state: MonitorState,
    settings: Settings,
    onSettingsChange: (Settings) -> Unit,
    onRequestMic: () -> Unit,
    status: ServiceStatus,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStopForTonight: () -> Unit,
    onOpenSettings: () -> Unit,
    onResetCount: () -> Unit,
    modifier: Modifier = Modifier,
    buzzes: Flow<AlertStrength> = emptyFlow(),
    flash: () -> Float = { 0f },
) {
    val openHelp = LocalOpenHelp.current
    val powers = state.powers
    val average = averageDbOrNull(powers, settings.windowChunks)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Happy Silent Roommate", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            RoundButton("Q&A", onClick = { openHelp(null) }) {
                Text("?", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            RoundButton("Settings", onClick = onOpenSettings) { GearSymbol() }
        }

        if (!micGranted) {
            Card(spacing = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "The app needs the microphone to measure how loud it is.",
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    InfoButton(
                        title = "Privacy",
                        text = "No sound is recorded. The app only calculates the noise level, on this phone.",
                        more = HelpTopic.Privacy,
                    )
                }
                Button(onClick = onRequestMic) { Text("Allow microphone") }
            }
            return@Column
        }

        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val elephant: @Composable () -> Unit = {
                if (settings.showElephant) {
                    ElephantScene(
                        input = SceneInput(
                            listening = status.listening,
                            levelDb = average,
                            limitDb = settings.limitDb,
                            marginDb = settings.hysteresisDb,
                            urgencyStage = state.urgencyStage,
                            loudStretch = state.loudStretch,
                            quietSinceMs = state.quietSinceMs,
                        ),
                        buzzes = buzzes,
                        flash = flash,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(22.dp)),
                    )
                }
            }
            val plot: @Composable () -> Unit = {
                if (settings.showPlot) {
                    Card(padding = 12.dp) {
                        ScopeView(
                            powers = powers,
                            windowSeconds = settings.windowSeconds,
                            onWindowSecondsChange = { onSettingsChange(settings.copy(windowSeconds = it)) },
                            limitDb = settings.limitDb,
                            onLimitChange = { onSettingsChange(settings.copy(limitDb = it)) },
                            hysteresisDb = settings.hysteresisDb,
                            plotHeight = if (settings.showElephant) 190.dp else 260.dp,
                        )
                    }
                }
            }
            // The number sits in the middle: one view above it, the other below.
            if (settings.elephantOnTop) elephant() else plot()
            LevelCard(state = state, settings = settings, average = average, onResetCount = onResetCount, flash = flash)
            if (settings.elephantOnTop) plot() else elephant()
            state.micError?.let { Text("Microphone problem: $it", color = Coral, fontSize = 13.sp) }
            if (status.listening) state.micNote?.let { Text(it, color = TextMuted, fontSize = 13.sp) }
            // The last box, right after the others.
            ListeningButton(
                status = status,
                settings = settings,
                onStartListening = onStartListening,
                onStopListening = onStopListening,
                onStopForTonight = onStopForTonight,
            )
        }
    }
}

/** The averaged level, big, with the buzz count and its Reset. */
@Composable
private fun LevelCard(
    state: MonitorState,
    settings: Settings,
    average: Double?,
    onResetCount: () -> Unit,
    flash: () -> Float,
) {
    val above = average != null && average > settings.limitDb
    val lastAlertAt = state.lastAlertAt
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .drawBehind {
                drawRect(Surface1)
                val f = flash()
                if (f > 0f) drawRect(Coral.copy(alpha = f))
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (average == null) "–" else average.roundToInt().toString(),
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (average == null) TextMuted else if (above) Coral else Teal,
                    modifier = Modifier.semantics {
                        stateDescription = if (above) "above the limit" else "below the limit"
                    },
                )
                Text("  dBFS", color = TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 9.dp))
            }
            // Fixed height, so nothing jumps when the Reset button appears.
            Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (lastAlertAt) {
                        null -> "No buzz yet"
                        else -> {
                            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastAlertAt))
                            val count = if (state.alertCount == 1) "1 buzz" else "${state.alertCount} buzzes"
                            "$count · last $time"
                        }
                    },
                    color = TextMuted,
                    fontSize = 13.sp,
                )
                if (lastAlertAt != null) {
                    TextButton(
                        onClick = onResetCount,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .height(32.dp)
                            .semantics { contentDescription = "Reset buzz count" },
                    ) { Text("Reset", color = Amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        InfoButton(
            title = "Elephant and plot",
            text = "The mouse is you, the elephant is the one you might disturb. The plot shows the noise " +
                "level of the last 30 seconds: drag the dashed line to set the noise limit.",
            more = HelpTopic.Elephant,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

/** The one button that fits the status, with the status on it, and its "?" beneath. */
@Composable
private fun ListeningButton(
    status: ServiceStatus,
    settings: Settings,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStopForTonight: () -> Unit,
) {
    val start = QuietWindow.format(settings.quietStartMin)
    val end = QuietWindow.format(settings.quietEndMin)
    val title = when (status) {
        ServiceStatus.Off -> "Not listening"
        ServiceStatus.Waiting -> "Waits for $start–$end"
        ServiceStatus.ListeningAuto -> "Listening until $end"
        ServiceStatus.ListeningManual -> "Listening"
    }
    val (label, onClick) = when (status) {
        ServiceStatus.Off -> "Start listening" to onStartListening
        ServiceStatus.Waiting -> "Start now" to onStartListening
        ServiceStatus.ListeningAuto -> "Stop for tonight" to onStopForTonight
        ServiceStatus.ListeningManual -> "Stop listening" to onStopListening
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            shape = RoundedCornerShape(30.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (status.listening) Surface2 else Teal,
                contentColor = if (status.listening) TextPrimary else MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(title, fontSize = 12.sp, modifier = Modifier.alpha(0.8f))
            }
        }
        InfoButton(
            title = "Listening",
            text = "Start listening: the app checks the noise level and buzzes, also with the screen " +
                "off and in other apps, until you tap Stop.",
            more = HelpTopic.WhenListening,
        )
    }
}

@Composable
internal fun Card(
    spacing: Dp = 4.dp,
    padding: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Surface1)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) { content() }
}

@Preview(showBackground = true, backgroundColor = 0xFF0F1424, heightDp = 900)
@Composable
fun MonitorScreenPreview() {
    // Quiet talk with one loud burst, 100 ms per sample.
    val powers = List(HISTORY_CHUNKS) { i ->
        val base = 1e-4 * (1.2 + sin(i / 6.0))
        if (i in 150..175) base * 40 else base
    }
    HappysilentroommateTheme {
        MonitorScreen(
            micGranted = true,
            state = MonitorState(
                powers = powers,
                alertCount = 3,
                lastAlertAt = 0L,
                lastAlertStrength = AlertStrength.Medium,
            ),
            settings = Settings(),
            onSettingsChange = {},
            onRequestMic = {},
            status = ServiceStatus.Off,
            onStartListening = {},
            onStopListening = {},
            onStopForTonight = {},
            onOpenSettings = {},
            onResetCount = {},
        )
    }
}
