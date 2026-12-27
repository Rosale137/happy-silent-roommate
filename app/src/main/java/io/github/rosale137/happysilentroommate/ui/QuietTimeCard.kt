package io.github.rosale137.happysilentroommate.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import io.github.rosale137.happysilentroommate.settings.AutoMode
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.schedule.QuietWindow
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.ui.theme.Amber
import io.github.rosale137.happysilentroommate.ui.theme.OnAmber
import io.github.rosale137.happysilentroommate.ui.theme.TextMuted
import io.github.rosale137.happysilentroommate.ui.theme.Track

/** Quiet time: switch, start and end time, and how listening starts. */
@Composable
fun QuietTimeCard(settings: Settings, onSettingsChange: (Settings) -> Unit) {
    val context = LocalContext.current
    fun pickTime(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            current / 60,
            current % 60,
            DateFormat.is24HourFormat(context),
        ).show()
    }

    Card(spacing = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quiet time", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            InfoButton(
                title = "Quiet time",
                text = "Listening starts and stops on its own at these times. Standby starts by " +
                    "itself; Reminder asks for one tap at the start time.",
                more = HelpTopic.QuietTime,
            )
            Spacer(Modifier.weight(1f))
            Switch(
                checked = settings.autoEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(autoEnabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnAmber,
                    checkedTrackColor = Amber,
                    uncheckedTrackColor = Track,
                    uncheckedThumbColor = TextMuted,
                    uncheckedBorderColor = TextMuted,
                ),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("From", color = TextMuted)
            OutlinedButton(onClick = {
                pickTime(settings.quietStartMin) { onSettingsChange(settings.copy(quietStartMin = it)) }
            }) { Text(QuietWindow.format(settings.quietStartMin), color = Amber, fontWeight = FontWeight.Bold) }
            Text("to", color = TextMuted)
            OutlinedButton(onClick = {
                pickTime(settings.quietEndMin) { onSettingsChange(settings.copy(quietEndMin = it)) }
            }) { Text(QuietWindow.format(settings.quietEndMin), color = Amber, fontWeight = FontWeight.Bold) }
        }
        if (settings.quietWindow.isEmpty) {
            Text("Same start and end: no quiet time", color = TextMuted, fontSize = 13.sp)
        }
        Column(Modifier.selectableGroup()) {
            ModeOption(
                selected = settings.autoMode == AutoMode.Standby,
                title = "Standby",
                detail = "Starts by itself, small notification all day",
                onSelect = { onSettingsChange(settings.copy(autoMode = AutoMode.Standby)) },
            )
            ModeOption(
                selected = settings.autoMode == AutoMode.Reminder,
                title = "Reminder",
                detail = "One tap on a notification at the start time",
                onSelect = { onSettingsChange(settings.copy(autoMode = AutoMode.Reminder)) },
            )
        }
    }
}
