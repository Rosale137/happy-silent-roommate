package io.github.rosale137.happysilentroommate.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.schedule.QuietTime
import io.github.rosale137.happysilentroommate.schedule.QuietWindow
import io.github.rosale137.happysilentroommate.settings.AutoMode
import io.github.rosale137.happysilentroommate.settings.Profile
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.ui.theme.Amber
import io.github.rosale137.happysilentroommate.ui.theme.OnAmber
import io.github.rosale137.happysilentroommate.ui.theme.Surface2
import io.github.rosale137.happysilentroommate.ui.theme.Teal
import io.github.rosale137.happysilentroommate.ui.theme.TextMuted
import io.github.rosale137.happysilentroommate.ui.theme.TextPrimary
import io.github.rosale137.happysilentroommate.ui.theme.Track

/**
 * The quiet times: master switch, one row per quiet time (times, weekdays, own switch; tap the row
 * for its start mode, profile and delete), "+ Add quiet time", and how they start by default.
 */
@Composable
fun QuietTimeCard(settings: Settings, onSettingsChange: (Settings) -> Unit) {
    var openId by remember { mutableStateOf<Int?>(null) }

    Card(spacing = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quiet times", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            InfoButton(
                title = "Quiet times",
                text = "The app listens by itself during these times, on the chosen days.\n\n" +
                    "Tap a quiet time for how it starts and which profile it uses.",
                more = HelpTopic.QuietTime,
            )
            Spacer(Modifier.weight(1f))
            AmberSwitch(settings.autoEnabled, "Quiet times") { onSettingsChange(settings.copy(autoEnabled = it)) }
        }
        settings.quietTimes.forEach { t ->
            QuietTimeRow(
                time = t,
                settings = settings,
                open = openId == t.id,
                onToggleOpen = { openId = if (openId == t.id) null else t.id },
                onChange = { onSettingsChange(settings.withQuietTime(it)) },
                onDelete = {
                    openId = null
                    onSettingsChange(settings.withoutQuietTime(t.id))
                },
            )
        }
        if (settings.canAddQuietTime) {
            Text(
                "+ Add quiet time",
                color = Amber,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                modifier = Modifier
                    .clickable(role = Role.Button) {
                        val added = settings.withNewQuietTime()
                        openId = added.quietTimes.lastOrNull()?.id
                        onSettingsChange(added)
                    }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
            )
        }
        Text("Start for all", color = TextMuted, fontSize = 13.sp)
        Column(Modifier.selectableGroup()) {
            ModeOption(
                selected = settings.autoMode == AutoMode.Standby,
                title = "Standby",
                onSelect = { onSettingsChange(settings.copy(autoMode = AutoMode.Standby)) },
            )
            ModeOption(
                selected = settings.autoMode == AutoMode.Reminder,
                title = "Reminder",
                onSelect = { onSettingsChange(settings.copy(autoMode = AutoMode.Reminder)) },
            )
        }
    }
}

@Composable
private fun QuietTimeRow(
    time: QuietTime,
    settings: Settings,
    open: Boolean,
    onToggleOpen: () -> Unit,
    onChange: (QuietTime) -> Unit,
    onDelete: () -> Unit,
) {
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
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .then(if (open) Modifier.border(1.5.dp, Amber, shape) else Modifier)
            .clickable(onClickLabel = if (open) "Close" else "Open", onClick = onToggleOpen)
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(Modifier.alpha(if (time.isActive) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TimeText(time.startMin, "Start") { pickTime(time.startMin) { onChange(time.copy(startMin = it)) } }
                Text("–", color = TextMuted, modifier = Modifier.padding(horizontal = 6.dp))
                TimeText(time.endMin, "End") { pickTime(time.endMin) { onChange(time.copy(endMin = it)) } }
                Spacer(Modifier.weight(1f))
                AmberSwitch(time.enabled, "This quiet time") { onChange(time.copy(enabled = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                for (day in 0 until 7) {
                    DayCircle(day, time.hasDay(day)) { onChange(time.withDay(day, it)) }
                }
            }
            // Only what differs: its own start mode, its own profile.
            val profileName = time.profileId?.let { settings.profileName(it) }
            if (time.mode != null || profileName != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    time.mode?.let { Tag(it.name, Teal) }
                    profileName?.let { Tag(it, Amber) }
                }
            }
            if (time.isEmpty) Text("Same start and end: no quiet time", color = TextMuted, fontSize = 13.sp)
        }
        if (open) {
            HorizontalDivider(color = Track)
            ChoiceRow(
                label = "Start",
                value = time.mode?.name ?: "As set for all",
                choices = listOf<Pair<String, AutoMode?>>("As set for all" to null) + AutoMode.entries.map { it.name to it },
                onChoose = { onChange(time.copy(mode = it)) },
            )
            HorizontalDivider(color = Track)
            ChoiceRow(
                label = "Profile",
                value = time.profileId?.let { settings.profileName(it) } ?: "Keep the active one",
                choices = listOf<Pair<String, Int?>>("Keep the active one" to null, Profile.STANDARD_NAME to Profile.STANDARD_ID) +
                    settings.profiles.map { it.name to it.id },
                onChoose = { onChange(time.copy(profileId = it)) },
            )
            Row {
                Spacer(Modifier.weight(1f))
                Text(
                    "Delete",
                    color = Amber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onDelete)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun TimeText(minuteOfDay: Int, label: String, onClick: () -> Unit) {
    Text(
        QuietWindow.format(minuteOfDay),
        color = Amber,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = "Change $label", role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
    )
}

@Composable
private fun DayCircle(day: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (on) Amber else Color.Transparent)
            .border(1.5.dp, if (on) Amber else Track, CircleShape)
            .clickable(role = Role.Checkbox) { onChange(!on) }
            .semantics {
                contentDescription = QuietTime.DAY_NAMES[day]
                stateDescription = if (on) "on" else "off"
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(QuietTime.DAY_LETTERS[day], color = if (on) OnAmber else TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, color, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** "Start    As set for all ▾": a tap opens the choices. */
@Composable
private fun <T> ChoiceRow(label: String, value: String, choices: List<Pair<String, T>>, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Change $label", role = Role.Button) { open = true }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Box {
            Text("$value ▾", color = Amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                choices.forEach { (name, choice) ->
                    DropdownMenuItem(text = { Text(name) }, onClick = {
                        open = false
                        onChoose(choice)
                    })
                }
            }
        }
    }
}

@Composable
private fun AmberSwitch(checked: Boolean, description: String, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        modifier = Modifier.semantics { contentDescription = description },
        colors = SwitchDefaults.colors(
            checkedThumbColor = OnAmber,
            checkedTrackColor = Amber,
            uncheckedTrackColor = Track,
            uncheckedThumbColor = TextMuted,
            uncheckedBorderColor = TextMuted,
        ),
    )
}
