package io.github.rosale137.happysilentroommate.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.settings.Profile
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.ui.theme.Amber
import io.github.rosale137.happysilentroommate.ui.theme.TextMuted
import io.github.rosale137.happysilentroommate.ui.theme.TextPrimary

/**
 * The active profile's name with ▾; a tap opens the list of profiles. [onManage] adds
 * "Manage profiles…" at the end (on the main screen, it opens the settings).
 */
@Composable
fun ProfileChooser(
    settings: Settings,
    onSwitch: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onManage: (() -> Unit)? = null,
    prefix: String = "",
    color: androidx.compose.ui.graphics.Color = TextMuted,
    fontSize: TextUnit = 13.sp,
    maxWidth: Dp = 110.dp,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .heightIn(min = 40.dp)
                .clickable(onClickLabel = "Choose a profile", role = Role.Button) { open = true }
                .padding(horizontal = 6.dp)
                .semantics { contentDescription = "Profile: ${settings.activeProfileName}. Tap to change." },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (prefix.isNotEmpty()) Text(prefix, color = TextMuted, fontSize = fontSize)
            Text(
                settings.activeProfileName,
                color = color,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = maxWidth),
            )
            Text(" ▾", color = color, fontSize = fontSize)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val entries = listOf(Profile.STANDARD_ID to Profile.STANDARD_NAME) + settings.profiles.map { it.id to it.name }
            entries.forEach { (id, name) ->
                val active = id == settings.activeProfileId
                DropdownMenuItem(
                    text = { Text(name, color = if (active) Amber else TextPrimary, fontWeight = if (active) FontWeight.SemiBold else null) },
                    trailingIcon = {
                        when {
                            active -> Text("✓", color = Amber)
                            id == Profile.STANDARD_ID -> Text("fixed", color = TextMuted, fontSize = 12.sp)
                        }
                    },
                    onClick = {
                        open = false
                        onSwitch(id)
                    },
                )
            }
            if (onManage != null) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Manage profiles…", color = Amber) },
                    onClick = {
                        open = false
                        onManage()
                    },
                )
            }
        }
    }
}

/** What a profile dialog is about to do. */
private enum class ProfileAction { New, Copy, Rename, Delete, Reset }

/** New · Copy · Rename · Delete · Reset to standard, each with its dialog. */
@Composable
fun ProfileActions(settings: Settings, onSettingsChange: (Settings) -> Unit) {
    var action by remember { mutableStateOf<ProfileAction?>(null) }
    val own = !settings.isStandard
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        SmallAction("New", settings.canAddProfile) { action = ProfileAction.New }
        SmallAction("Copy", settings.canAddProfile) { action = ProfileAction.Copy }
        SmallAction("Rename", own) { action = ProfileAction.Rename }
        SmallAction("Delete", own) { action = ProfileAction.Delete }
        SmallAction("Reset to standard", own) { action = ProfileAction.Reset }
    }
    when (action) {
        ProfileAction.New -> NameDialog(
            title = "New profile",
            initial = freeName(settings, "Profile"),
            settings = settings,
            onConfirm = { onSettingsChange(settings.withNewProfile(it, fromCurrent = false)) },
            onDismiss = { action = null },
        )
        ProfileAction.Copy -> NameDialog(
            title = "Copy profile",
            initial = freeName(settings, "${settings.activeProfileName} copy"),
            settings = settings,
            onConfirm = { onSettingsChange(settings.withNewProfile(it, fromCurrent = true)) },
            onDismiss = { action = null },
        )
        ProfileAction.Rename -> NameDialog(
            title = "Rename profile",
            initial = settings.activeProfileName,
            settings = settings,
            allowName = settings.activeProfileName,
            onConfirm = { onSettingsChange(settings.withRenamedProfile(settings.activeProfileId, it)) },
            onDismiss = { action = null },
        )
        ProfileAction.Delete -> ConfirmDialog(
            title = "Delete \"${settings.activeProfileName}\"?",
            confirm = "Delete",
            onConfirm = { onSettingsChange(settings.withoutProfile(settings.activeProfileId)) },
            onDismiss = { action = null },
        )
        ProfileAction.Reset -> ConfirmDialog(
            title = "Reset \"${settings.activeProfileName}\" to standard?",
            confirm = "Reset",
            onConfirm = { onSettingsChange(settings.withProfileReset()) },
            onDismiss = { action = null },
        )
        null -> Unit
    }
}

@Composable
private fun SmallAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (enabled) Amber else TextMuted.copy(alpha = 0.5f),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 12.dp),
    )
}

/**
 * Asks for a profile name: not empty, at most [Profile.MAX_NAME] characters, not taken.
 * [text] explains the dialog when needed.
 */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    settings: Settings,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    text: String? = null,
    confirm: String = "Save",
    allowName: String? = null,
) {
    var name by remember { mutableStateOf(initial) }
    val trimmed = name.trim()
    val taken = trimmed != allowName &&
        (trimmed.equals(Profile.STANDARD_NAME, ignoreCase = true) || settings.profiles.any { it.name.equals(trimmed, ignoreCase = true) })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            androidx.compose.foundation.layout.Column {
                if (text != null) Text(text, modifier = Modifier.padding(bottom = 12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(Profile.MAX_NAME) },
                    singleLine = true,
                    label = { Text("Name") },
                    supportingText = { if (taken) Text("This name is taken") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(trimmed); onDismiss() }, enabled = trimmed.isNotEmpty() && !taken) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConfirmDialog(title: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "Profile 2", "Home copy 2": a name not taken yet. */
fun freeName(settings: Settings, base: String): String {
    val taken = settings.profiles.map { it.name.lowercase() } + Profile.STANDARD_NAME.lowercase()
    if (base.lowercase() !in taken && base != "Profile") return base.take(Profile.MAX_NAME)
    var n = if (base == "Profile") settings.profiles.size + 1 else 2
    while ("$base $n".lowercase() in taken) n++
    return "$base $n".take(Profile.MAX_NAME)
}
