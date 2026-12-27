package io.github.rosale137.happysilentroommate.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.alerts.AlertStrength
import io.github.rosale137.happysilentroommate.audio.MicChoice
import io.github.rosale137.happysilentroommate.audio.MicTarget
import io.github.rosale137.happysilentroommate.settings.FlashMode
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.ui.theme.Amber
import io.github.rosale137.happysilentroommate.ui.theme.HappysilentroommateTheme
import io.github.rosale137.happysilentroommate.ui.theme.OnAmber
import io.github.rosale137.happysilentroommate.ui.theme.TextMuted
import io.github.rosale137.happysilentroommate.ui.theme.TextPrimary
import io.github.rosale137.happysilentroommate.ui.theme.Track
import kotlin.math.roundToInt

/** What is set once and then rarely touched: quiet time, reminder speed, calm-down margin. */
@Composable
fun SettingsScreen(
    settings: Settings,
    onSettingsChange: (Settings) -> Unit,
    onMicChoose: (MicChoice) -> Unit,
    onSwitchProfile: (Int) -> Unit,
    nextTestStrength: AlertStrength,
    onTestVibration: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        // The active profile stays in view: almost everything below belongs to it.
        SubScreenHeader(title = "Settings", onBack = onBack) {
            ProfileChooser(settings, onSwitchProfile, prefix = "Profile: ", color = Amber, fontSize = 14.sp)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(spacing = 0.dp) {
                SectionTitle(
                    "Profile",
                    InfoTexts(
                        "Profile",
                        "A profile keeps all settings below, e.g. for home or work.\n\n" +
                            "Standard is fixed. Changes save by themselves.",
                        HelpTopic.Profiles,
                    ),
                )
                ProfileActions(settings, onSettingsChange)
            }


            Card(spacing = 0.dp) {
                SectionTitle(
                    "Display",
                    InfoTexts(
                        "Display",
                        "What the main screen shows above and below the number.",
                        HelpTopic.Elephant,
                    ),
                )
                CheckOption("Show the elephant", settings.showElephant) {
                    onSettingsChange(settings.copy(showElephant = it))
                }
                // Only means something while both are shown.
                CheckOption(
                    "Elephant on top",
                    settings.elephantOnTop,
                    enabled = settings.showElephant && settings.showPlot,
                    modifier = Modifier.padding(start = 28.dp), // a sub-option of the elephant
                ) { onSettingsChange(settings.copy(elephantOnTop = it)) }
                CheckOption("Show the plot", settings.showPlot) {
                    onSettingsChange(settings.copy(showPlot = it))
                }
                if (!settings.showPlot) {
                    Text(
                        "Without the plot, the noise limit and the averaging time can't be changed.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
                    )
                }
            }

            Card(spacing = 0.dp) {
                SectionTitle(
                    "Microphone",
                    InfoTexts(
                        "Microphone",
                        "Which microphone measures. Headset and Bluetooth: whenever connected, " +
                            "otherwise the phone's.\n\n" +
                            "Each microphone keeps its own noise limit and averaging time.",
                        HelpTopic.Microphone,
                    ),
                )
                MicChoice.entries.forEach { choice ->
                    ModeOption(
                        selected = settings.mic == choice,
                        title = when (choice) {
                            MicChoice.Automatic -> "Automatic"
                            MicChoice.Phone -> "Phone's microphone"
                            MicChoice.Headset -> "Headset or USB microphone"
                            MicChoice.Bluetooth -> "Bluetooth microphone (experimental)"
                        },
                        detail = micValuesText(settings, choice),
                        onSelect = { onMicChoose(choice) },
                    )
                }
            }

            Card(spacing = 4.dp) {
                SectionTitle(
                    "Buzzing",
                    InfoTexts(
                        "Buzzing",
                        "Too loud: buzz. Still too loud: the buzzes come faster and stronger.\n\n" +
                            "The screen can flash along with each buzz.",
                        HelpTopic.WhenBuzz,
                    ),
                )
                ReminderRangeSlider(
                    fastestSeconds = settings.fastestRemindSeconds,
                    firstSeconds = settings.remindSeconds,
                    onChange = { fastest, first ->
                        onSettingsChange(settings.copy(fastestRemindSeconds = fastest, remindSeconds = first))
                    },
                )
                LabeledSlider(
                    label = "Calm-down margin",
                    valueText = "${settings.hysteresisDb.roundToInt()} dB",
                    value = settings.hysteresisDb,
                    range = 0f..Settings.HYSTERESIS_MAX_DB,
                    steps = Settings.HYSTERESIS_MAX_DB.roundToInt() - 1,
                    onChange = { onSettingsChange(settings.copy(hysteresisDb = it.roundToInt().toFloat())) },
                    info = InfoTexts(
                        "Calm-down margin",
                        "How far below the noise limit you have to get to count as quiet again: " +
                            "the dotted line in the plot.",
                        HelpTopic.CalmDown,
                    ),
                )
                Text("Flash along with a buzz", modifier = Modifier.padding(top = 8.dp))
                ModeOption(
                    selected = settings.flashMode == FlashMode.Boxes,
                    title = "Number (and elephant's sky)",
                    onSelect = { onSettingsChange(settings.copy(flashMode = FlashMode.Boxes)) },
                )
                ModeOption(
                    selected = settings.flashMode == FlashMode.WholeScreen,
                    title = "Whole screen",
                    onSelect = { onSettingsChange(settings.copy(flashMode = FlashMode.WholeScreen)) },
                )
                ModeOption(
                    selected = settings.flashMode == FlashMode.Off,
                    title = "Off",
                    onSelect = { onSettingsChange(settings.copy(flashMode = FlashMode.Off)) },
                )
                Button(
                    onClick = onTestVibration,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = OnAmber),
                ) { Text("Test vibration: ${nextTestStrength.label}", fontWeight = FontWeight.Bold) }
            }

            // Global: the quiet times belong to no profile.
            QuietTimeCard(settings = settings, onSettingsChange = onSettingsChange)
        }
    }
}

private class InfoTexts(val title: String, val text: String, val more: HelpTopic)

@Composable
private fun SectionTitle(title: String, info: InfoTexts) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        InfoButton(title = info.title, text = info.text, more = info.more)
    }
}

private val AlertStrength.label: String
    get() = when (this) {
        AlertStrength.Gentle -> "gentle"
        AlertStrength.Medium -> "medium"
        AlertStrength.Strong -> "strong"
    }

/**
 * One slider for the reminder gaps: right handle = first reminder (upper limit), left handle =
 * fastest reminder (lower limit). The amber stretch between them carries arrows pointing to the
 * lower limit, because the reminders speed up from right to left.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderRangeSlider(
    fastestSeconds: Float,
    firstSeconds: Float,
    onChange: (fastest: Float, first: Float) -> Unit,
) {
    val range = Settings.REMIND_MIN_S..Settings.REMIND_MAX_S
    Column {
        Row {
            Text("Reminders speed up", modifier = Modifier.weight(1f))
            Text(
                "every ${fastestSeconds.roundToInt()} s ← ${firstSeconds.roundToInt()} s",
                color = Amber,
                fontWeight = FontWeight.Bold,
            )
        }
        RangeSlider(
            value = fastestSeconds..firstSeconds,
            onValueChange = { onChange(it.start.roundToInt().toFloat(), it.endInclusive.roundToInt().toFloat()) },
            valueRange = range,
            steps = (range.endInclusive - range.start).roundToInt() - 1,
            colors = SliderDefaults.colors(thumbColor = Amber),
            track = { state ->
                val span = state.valueRange.endInclusive - state.valueRange.start
                val from = (state.activeRangeStart - state.valueRange.start) / span
                val to = (state.activeRangeEnd - state.valueRange.start) / span
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(14.dp),
                ) {
                    val cy = size.height / 2
                    drawLine(Track, Offset(0f, cy), Offset(size.width, cy), 4.dp.toPx(), StrokeCap.Round)
                    val left = from * size.width
                    val right = to * size.width
                    if (right - left < 1f) return@Canvas
                    drawRoundRect(
                        Amber,
                        topLeft = Offset(left, 0f),
                        size = Size(right - left, size.height),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                    // Chevrons "<" pointing to the lower limit, spread over the amber stretch.
                    val step = 14.dp.toPx()
                    val half = 4.dp.toPx()
                    var x = right - step
                    while (x - half > left + 4.dp.toPx()) {
                        drawLine(OnAmber, Offset(x + half / 2, cy - half), Offset(x - half / 2, cy), 2.dp.toPx(), StrokeCap.Round)
                        drawLine(OnAmber, Offset(x - half / 2, cy), Offset(x + half / 2, cy + half), 2.dp.toPx(), StrokeCap.Round)
                        x -= step
                    }
                }
            },
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    info: InfoTexts? = null,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label)
            info?.let { InfoButton(title = it.title, text = it.text, more = it.more) }
            Spacer(Modifier.weight(1f))
            Text(valueText, color = Amber, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Amber,
                activeTrackColor = Amber,
                inactiveTrackColor = Track,
                activeTickColor = Amber,
                inactiveTickColor = TextMuted,
            ),
        )
    }
}

@Composable
private fun CheckOption(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, onValueChange = onChange, role = Role.Checkbox),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(checkedColor = Amber, checkmarkColor = OnAmber, uncheckedColor = TextMuted),
        )
        Text(title, color = if (enabled) TextPrimary else TextMuted.copy(alpha = 0.6f), modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun ModeOption(selected: Boolean, title: String, detail: String? = null, onSelect: () -> Unit) {
    // The circle sits level with the first line; details go beneath the name.
    Column(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
    ) {
        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(selectedColor = Amber, unselectedColor = TextMuted),
            )
            Text(title, color = TextPrimary, modifier = Modifier.weight(1f).padding(start = 8.dp))
        }
        if (detail != null) {
            Text(
                detail,
                color = TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 32.dp, bottom = 4.dp),
            )
        }
    }
}

/**
 * The saved values under each microphone, "−35 dBFS · 4 s", the one in use marked. Bluetooth lists
 * every device used so far.
 */
private fun micValuesText(settings: Settings, choice: MicChoice): String? {
    fun values(key: String): String? = settings.valuesOf(key)?.let { v ->
        val seconds = if (v.windowSeconds % 1f == 0f) v.windowSeconds.toInt().toString() else "%.1f".format(v.windowSeconds)
        "${v.limitDb.roundToInt().toString().replace('-', '−')} dBFS · $seconds s" +
            if (key == settings.activeMic) " · in use" else ""
    }
    return when (choice) {
        MicChoice.Automatic -> values(MicTarget.AUTOMATIC)
        MicChoice.Phone -> values(MicTarget.PHONE)
        MicChoice.Headset -> values(MicTarget.HEADSET)
        MicChoice.Bluetooth -> {
            val keys = (settings.micValues.keys + settings.activeMic).filter { MicTarget.bluetoothName(it) != null }.sorted()
            keys.takeIf { it.isNotEmpty() }?.joinToString("\n") { "${MicTarget.bluetoothName(it)}: ${values(it)}" }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0F1424, heightDp = 800)
@Composable
fun SettingsScreenPreview() {
    HappysilentroommateTheme {
        SettingsScreen(
            settings = Settings(),
            onSettingsChange = {},
            onMicChoose = {},
            onSwitchProfile = {},
            nextTestStrength = AlertStrength.Gentle,
            onTestVibration = {},
            onBack = {},
        )
    }
}
