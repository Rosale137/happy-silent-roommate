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
import io.github.rosale137.happysilentroommate.audio.averageDb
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
 * Main screen: listening and the live level with the scope (which is also where the limit is
 * set). Everything set only once lives in [SettingsScreen], explanations in [HelpScreen].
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
) {
    val openHelp = LocalOpenHelp.current
    val powers = state.powers
    val micError = state.micError
    val alertCount = state.alertCount
    val lastAlertAt = state.lastAlertAt
    val average = averageDb(powers, settings.windowChunks)
    val above = average > settings.limitDb
    val levelColor = if (above) Coral else Teal

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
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

        ListeningCard(
            status = status,
            settings = settings,
            onStartListening = onStartListening,
            onStopListening = onStopListening,
            onStopForTonight = onStopForTonight,
        )

        Card(spacing = 8.dp, padding = 20.dp) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (powers.isEmpty()) "–" else average.roundToInt().toString(),
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (powers.isEmpty()) TextMuted else levelColor,
                    modifier = Modifier.semantics {
                        stateDescription = if (above) "above the limit" else "below the limit"
                    },
                )
                Text(
                    "  dBFS",
                    color = TextMuted,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 10.dp).weight(1f),
                )
                InfoButton(
                    title = "The plot",
                    text = "The noise level of the last 30 seconds. Drag the dashed line to set the " +
                        "noise limit, and the edge of the shaded band to set the averaging time.",
                    more = HelpTopic.PlotLines,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            // Fixed height, so the plot does not jump when the Reset button appears.
            Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (lastAlertAt) {
                        null -> "No buzz yet"
                        else -> {
                            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastAlertAt))
                            val count = if (alertCount == 1) "1 buzz" else "$alertCount buzzes"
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

            ScopeView(
                powers = powers,
                windowSeconds = settings.windowSeconds,
                onWindowSecondsChange = { onSettingsChange(settings.copy(windowSeconds = it)) },
                limitDb = settings.limitDb,
                onLimitChange = { onSettingsChange(settings.copy(limitDb = it)) },
                hysteresisDb = settings.hysteresisDb,
            )

            if (micError != null) {
                Text("Microphone problem: $micError", color = Coral, fontSize = 13.sp)
            }
        }
    }
}

/** Status line and the one button that fits it: start, stop, or stop for tonight. */
@Composable
private fun ListeningCard(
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
    Card(spacing = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                fontWeight = FontWeight.SemiBold,
                color = if (status.listening) Teal else TextPrimary,
                modifier = Modifier.weight(1f),
            )
            InfoButton(
                title = "Listening",
                text = "Start listening: the app checks the noise level and buzzes, also with the screen " +
                    "off and in other apps, until you tap Stop.",
                more = HelpTopic.WhenListening,
            )
        }
        val (label, onClick) = when (status) {
            ServiceStatus.Off -> "Start listening" to onStartListening
            ServiceStatus.Waiting -> "Start now" to onStartListening
            ServiceStatus.ListeningAuto -> "Stop for tonight" to onStopForTonight
            ServiceStatus.ListeningManual -> "Stop" to onStopListening
        }
        Button(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (status.listening) Surface2 else Teal,
                contentColor = if (status.listening) TextPrimary else MaterialTheme.colorScheme.onPrimary,
            ),
        ) { Text(label, fontWeight = FontWeight.Bold) }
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
