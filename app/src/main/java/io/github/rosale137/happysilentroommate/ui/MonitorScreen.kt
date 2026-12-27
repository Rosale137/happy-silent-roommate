package io.github.rosale137.happysilentroommate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import io.github.rosale137.happysilentroommate.audio.MicChoice
import io.github.rosale137.happysilentroommate.audio.MicKind
import io.github.rosale137.happysilentroommate.audio.MicTarget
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
import io.github.rosale137.happysilentroommate.schedule.QuietSchedule
import java.util.TimeZone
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
 * in the settings; the plot is also where the limit is set). Start and stop sit in the number box.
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
    micMessage: String? = null,
    onCloseMicMessage: () -> Unit = {},
    onShowMicMessage: (String) -> Unit = {},
    onSwitchProfile: (Int) -> Unit = {},
) {
    val openHelp = LocalOpenHelp.current
    val powers = state.powers
    val average = averageDbOrNull(powers, settings.windowChunks)

    Box(modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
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
            LevelCard(
                state = state,
                settings = settings,
                average = average,
                status = status,
                onResetCount = onResetCount,
                onStartListening = onStartListening,
                onStopListening = onStopListening,
                onStopForTonight = onStopForTonight,
                onMicSymbolTap = { onShowMicMessage(micStatusText(state, settings, status)) },
                onMicSymbolLongPress = onOpenSettings,
                onSwitchProfile = onSwitchProfile,
                onManageProfiles = onOpenSettings,
                flash = flash,
            )
            if (settings.elephantOnTop) plot() else elephant()
            state.micError?.let { Text("Microphone problem: $it", color = Coral, fontSize = 13.sp) }
            // Room for the popup, so it never covers the last box for good.
            if (micMessage != null) Spacer(Modifier.height(72.dp))
        }
    }
        micMessage?.let { MicPopup(it, onCloseMicMessage, Modifier.align(Alignment.BottomCenter).padding(16.dp)) }
    }
}

/** "Autostart Fri 23:30" while waiting, "Autostop at 07:00" while a quiet time listens. */
private fun quietTimeLine(status: ServiceStatus, settings: Settings): String? {
    val now = System.currentTimeMillis()
    val zone = TimeZone.getDefault()
    return when (status) {
        ServiceStatus.Waiting -> settings.schedule.nextStart(now, zone)?.let {
            val at = QuietSchedule.dayClock(it.startMs, now, zone)
            if (at.first().isDigit()) "Autostart at $at" else "Autostart $at"
        }
        ServiceStatus.ListeningAuto -> settings.schedule.blockAt(now, zone)?.let {
            "Autostop at ${QuietSchedule.clock(it.endMs, zone)}"
        }
        else -> null
    }
}

/** What the microphone symbol means, in words. */
private fun micStatusText(state: MonitorState, settings: Settings, status: ServiceStatus): String {
    if (!status.listening) {
        val chosen = when (settings.mic) {
            MicChoice.Automatic -> "automatic"
            MicChoice.Phone -> "the phone's"
            MicChoice.Headset -> "headset or USB"
            MicChoice.Bluetooth -> "Bluetooth"
        }
        return "Not listening. Microphone in Settings: $chosen"
    }
    val note = state.micNote
    return when {
        state.micLost && note != null -> note
        note != null && note.startsWith("No ") -> note
        state.micKind == MicKind.Bluetooth ->
            "Listening with " + (MicTarget.bluetoothName(settings.activeMic) ?: "a Bluetooth microphone")
        state.micKind == MicKind.Headset -> "Listening with the headset microphone"
        settings.mic == MicChoice.Automatic -> "Listening with the phone's microphone (chosen by Android)"
        else -> "Listening with the phone's microphone"
    }
}

/** A message about the microphone; stays until closed, so it is not missed. */
@Composable
private fun MicPopup(text: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Surface2)
            .padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "Close message" }) {
            Text("×", color = Amber, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * The averaged level, big, with the round start/stop button on the left, the microphone symbol
 * before the number, and beneath: autostart/autostop and the buzz count with its Reset.
 */
@Composable
private fun LevelCard(
    state: MonitorState,
    settings: Settings,
    average: Double?,
    status: ServiceStatus,
    onResetCount: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStopForTonight: () -> Unit,
    onMicSymbolTap: () -> Unit,
    onMicSymbolLongPress: () -> Unit,
    onSwitchProfile: (Int) -> Unit,
    onManageProfiles: () -> Unit,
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
            .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StartStopButton(status, onStartListening, onStopListening, onStopForTonight)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MicSymbol(
                        kind = if (status.listening) state.micKind ?: MicKind.Phone else MicKind.ofKey(settings.activeMic),
                        lostKind = if (status.listening && state.showLost) state.lostKind else null,
                        active = status.listening,
                        onClick = onMicSymbolTap,
                        onLongClick = onMicSymbolLongPress,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (average == null) "–" else average.roundToInt().toString(),
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (average == null) TextMuted else if (above) Coral else Teal,
                        modifier = Modifier.semantics {
                            stateDescription = if (above) "above the limit" else "below the limit"
                        },
                    )
                    Text("  dBFS", color = TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp))
                }
                quietTimeLine(status, settings)?.let { Text(it, color = TextPrimary, fontSize = 13.sp) }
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
            Column(Modifier.align(Alignment.Top), horizontalAlignment = Alignment.End) {
            InfoButton(
                title = "Listening",
                text = "▶ starts listening, ■ stops it. The app also listens with the screen off.\n\n" +
                    "The symbol shows which microphone measures. Tap it for details.\n\n" +
                    "In the plot, move the yellow handles to set the noise limit and the averaging time.",
                more = HelpTopic.WhenListening,
            )
            ProfileChooser(settings, onSwitchProfile, onManage = onManageProfiles, maxWidth = 76.dp)
            }
        }
    }
}

/** Big round ▶ (start) or ■ (stop; during a quiet time: stop until the next one). */
@Composable
private fun StartStopButton(
    status: ServiceStatus,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStopForTonight: () -> Unit,
) {
    val (label, onClick) = when (status) {
        ServiceStatus.Off -> "Start listening" to onStartListening
        ServiceStatus.Waiting -> "Start listening now" to onStartListening
        ServiceStatus.ListeningAuto -> "Stop until next time" to onStopForTonight
        ServiceStatus.ListeningManual -> "Stop listening" to onStopListening
    }
    val listening = status.listening
    val symbol = MaterialTheme.colorScheme.onPrimary
    Box(
        Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(if (listening) Amber else Teal)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(30.dp)) {
            val w = size.width
            if (listening) {
                drawRoundRect(symbol, topLeft = Offset(w * .12f, w * .12f), size = Size(w * .76f, w * .76f), cornerRadius = CornerRadius(w * .1f))
            } else {
                val path = Path().apply {
                    moveTo(w * .22f, w * .08f)
                    lineTo(w * .95f, w * .5f)
                    lineTo(w * .22f, w * .92f)
                    close()
                }
                drawPath(path, symbol, style = Fill)
                drawPath(path, symbol, style = Stroke(w * .08f, join = StrokeJoin.Round))
            }
        }
    }
}

/**
 * The microphone measuring: phone, headset or Bluetooth. White while listening, grey otherwise;
 * [lostKind] in red, crossed out, with a small phone beside it, while the chosen one is lost.
 */
@Composable
private fun MicSymbol(kind: MicKind, lostKind: MicKind?, active: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val description = when {
        lostKind != null -> "Microphone lost, using the phone's"
        else -> when (kind) {
            MicKind.Phone -> "Phone microphone"
            MicKind.Headset -> "Headset microphone"
            MicKind.Bluetooth -> "Bluetooth microphone"
        }
    }
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClickLabel = "Show microphone details",
                onLongClickLabel = "Open the microphone settings",
                role = Role.Button,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val u = size.width / 24f
            if (lostKind != null) {
                drawMicKind(lostKind, Coral, u, Offset.Zero)
                drawLine(Coral, Offset(3 * u, 3 * u), Offset(21 * u, 21 * u), strokeWidth = 2.4f * u, cap = StrokeCap.Round)
                // The small phone that measures instead, bottom right on a dark disc.
                drawCircle(Surface1, radius = 7.5f * u, center = Offset(20 * u, 20 * u))
                drawMicKind(MicKind.Phone, TextPrimary, u * .55f, Offset(13.4f * u, 13.4f * u))
            } else {
                drawMicKind(kind, if (active) TextPrimary else TextMuted, u, Offset.Zero)
            }
        }
    }
}

/** One microphone symbol on a 24-unit grid of size [u], from [at]. */
private fun DrawScope.drawMicKind(kind: MicKind, color: Color, u: Float, at: Offset) {
    fun p(x: Float, y: Float) = Offset(at.x + x * u, at.y + y * u)
    val stroke = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (kind) {
        MicKind.Phone -> {
            drawRoundRect(color, topLeft = p(6.5f, 2f), size = Size(11f * u, 20f * u), cornerRadius = CornerRadius(2.5f * u), style = stroke)
            drawLine(color, p(10.5f, 18.5f), p(13.5f, 18.5f), strokeWidth = 2f * u, cap = StrokeCap.Round)
        }
        MicKind.Headset -> {
            drawArc(color, 180f, 180f, false, topLeft = p(4f, 4f), size = Size(16f * u, 16f * u), style = stroke)
            drawRoundRect(color, topLeft = p(2.5f, 12f), size = Size(5f * u, 8f * u), cornerRadius = CornerRadius(1.5f * u))
            drawRoundRect(color, topLeft = p(16.5f, 12f), size = Size(5f * u, 8f * u), cornerRadius = CornerRadius(1.5f * u))
        }
        MicKind.Bluetooth -> {
            val path = Path().apply {
                moveTo(p(6.5f, 7.5f).x, p(6.5f, 7.5f).y)
                lineTo(p(17f, 17f).x, p(17f, 17f).y)
                lineTo(p(12f, 22f).x, p(12f, 22f).y)
                lineTo(p(12f, 2f).x, p(12f, 2f).y)
                lineTo(p(17f, 7f).x, p(17f, 7f).y)
                lineTo(p(6.5f, 16.5f).x, p(6.5f, 16.5f).y)
            }
            drawPath(path, color, style = stroke)
        }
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
