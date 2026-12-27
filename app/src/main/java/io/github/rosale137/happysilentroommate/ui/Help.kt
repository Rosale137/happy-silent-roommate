package io.github.rosale137.happysilentroommate.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.alerts.AlertPolicy
import io.github.rosale137.happysilentroommate.settings.Settings
import io.github.rosale137.happysilentroommate.ui.theme.Amber
import io.github.rosale137.happysilentroommate.ui.theme.TextMuted
import io.github.rosale137.happysilentroommate.ui.theme.TextPrimary
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Opens the help screen at a question; provided by the activity, used by "More…" in [InfoButton]. */
val LocalOpenHelp = staticCompositionLocalOf<(HelpTopic?) -> Unit> { {} }

/**
 * The questions of the help screen, in display order, grouped by [section]. Answers may use the
 * current settings, so numbers in them match what the user has set.
 */
enum class HelpTopic(val section: String, val question: String, val answer: (Settings) -> String) {
    WhatItDoes(
        "Basics",
        "What does the app do?",
        {
            "It vibrates when you get louder than you want to be, for example in the evening, " +
                "when a roommate, your family or the neighbours should not be disturbed.\n\n" +
                "Put the phone near you. It measures the noise level and buzzes as soon as it " +
                "goes above the noise limit you set."
        },
    ),
    Privacy(
        "Basics",
        "Is my voice recorded?",
        {
            "No. Ten times a second the app calculates a single number, the noise level, on this " +
                "phone. Only the last 30 seconds are kept, for the plot.\n\n" +
                "The app has no internet access, so nothing is sent anywhere."
        },
    ),
    WhenListening(
        "Basics",
        "How do I start and stop?",
        {
            "Tap the round ▶ next to the number. The app then listens with the screen off and " +
                "while you use other apps, until you tap ■ or Stop in the notification.\n\n" +
                "Each start begins from zero: no buzzes counted, empty plot, gentle first buzz.\n\n" +
                "With the quiet time on, the line under the number says when the app starts or " +
                "stops by itself."
        },
    ),
    SetLimit(
        "Basics",
        "How do I find a good noise limit?",
        {
            "Start listening and talk at a volume that is fine. Move the yellow handle of the " +
                "dashed line a little above the thick line.\n\n" +
                "Then talk louder to check that it buzzes. The limit is saved."
        },
    ),
    Microphone(
        "Microphone",
        "Which microphone does the app use?",
        {
            "The one you choose in Settings:\n\n" +
                "Automatic: Android decides, usually the phone's microphone. A plugged-in headset " +
                "takes over, a Bluetooth one never does.\n\n" +
                "Phone's microphone: always the built-in one.\n\n" +
                "Headset or USB: a plugged-in headset, otherwise the phone's.\n\n" +
                "Bluetooth: the Bluetooth device whenever it is connected, otherwise the phone's."
        },
    ),
    Bluetooth(
        "Microphone",
        "What should I know about Bluetooth?",
        {
            "Put the headset or speakerphone where the noise matters, for example by the door. " +
                "The phone stays with you and buzzes.\n\n" +
                "The app uses the device's call connection. Meanwhile it plays no music and its " +
                "battery drains faster. Speakers without a microphone don't work.\n\n" +
                "Many headsets filter noise, so set the noise limit anew for it."
        },
    ),
    MicSymbol(
        "Microphone",
        "What does the symbol next to the number mean?",
        {
            "It shows the microphone that measures: phone, headset or Bluetooth. White while " +
                "listening, grey while not.\n\n" +
                "Red and crossed out with a small phone: the chosen microphone was lost and the " +
                "phone's measures instead.\n\n" +
                "Tap it for details. A long press opens the settings."
        },
    ),
    MicValues(
        "Microphone",
        "Does each microphone have its own noise limit?",
        {
            "Yes, and its own averaging time. Each Bluetooth device is recognised by its name. " +
                "Set them in the plot while that microphone is in use.\n\n" +
                "A microphone used for the first time starts with the values in use."
        },
    ),
    MicLost(
        "Microphone",
        "What if the microphone gets disconnected?",
        {
            "The phone's microphone takes over, with its own values. A rattle of short pulses " +
                "and a message tell you.\n\n" +
                "The rattle comes again every 5 minutes until you close the message.\n\n" +
                "When the microphone is back: three short pulses, and the app uses it again."
        },
    ),
    Elephant(
        "The elephant",
        "What do the elephant and the mouse show?",
        {
            "The mouse is you, quiet as a mouse. It tiptoes while it is quiet, hums near the " +
                "noise limit and hops and sings when it is too loud.\n\n" +
                "The elephant is the one you might disturb. It sleeps while it is quiet. With the " +
                "buzzes it says \"Shhh!\", then trumpets, then stamps. When it is quiet again, it " +
                "slowly calms down and goes back to sleep.\n\n" +
                "Hiding the elephant in Settings saves a little battery while the app is open. " +
                "Otherwise it costs nothing: it only moves while you look at it."
        },
    ),
    PlotLines(
        "The plot",
        "What do the lines in the plot mean?",
        {
            "Noise level of the last 30 s, newest on the right.\n\n" +
                "Thin grey line: measured 10 times a second.\n" +
                "Thick line: averaged noise level, coral above the limit.\n" +
                "Dashed line: noise limit.\n" +
                "Dotted line: calm-down margin.\n\n" +
                "Move the yellow handles to set the noise limit and the averaging time."
        },
    ),
    Band(
        "The plot",
        "What is the averaging time (shaded band)?",
        {
            "The thick line averages over the shaded stretch, now ${fmt(it.windowSeconds)} s. " +
                "Move its yellow handle to change it.\n\n" +
                "Longer: a short laugh or a door bang doesn't count, only lasting loud talk.\n" +
                "Shorter: it reacts faster and calms down sooner."
        },
    ),
    Dbfs(
        "The plot",
        "What does dBFS mean?",
        {
            "Decibels below the loudest sound the microphone can take: 0 is the maximum, so all " +
                "values are negative.\n\n" +
                "They differ between phones and microphones. That's why you set the limit by " +
                "trying it out."
        },
    ),
    WhenBuzz(
        "Buzzing",
        "When does the phone buzz?",
        {
            "When the thick line goes above the dashed line. While it stays above, the buzzes " +
                "come faster and stronger: a soft tap, two taps, a long buzz.\n\n" +
                "With your settings: buzz, then after ${reminderSequenceText(it)}.\n\n" +
                "The screen can flash along: the number (and the elephant's sky), the whole " +
                "screen, or nothing."
        },
    ),
    CalmDown(
        "Buzzing",
        "What does the calm-down margin do?",
        {
            "To count as quiet again, you have to get below the dotted line, ${it.hysteresisDb.toInt()} dB " +
                "under the limit.\n\n" +
                "A voice often hovers around the limit. Without the margin, every small rise " +
                "would start a new loud phase."
        },
    ),
    KeepsBuzzing(
        "Buzzing",
        "Why does it keep buzzing fast after I got quieter?",
        {
            "Below the dotted line, the buzzes get gentler one step every 10 seconds. If you get " +
                "loud again soon, they go on where they were.\n\n" +
                "A shorter averaging time makes the thick line drop sooner."
        },
    ),
    NoVibration(
        "Buzzing",
        "Why did the phone not vibrate?",
        {
            "Check that the app is listening (■ next to the number) and that the thick line went " +
                "above the dashed line.\n\n" +
                "With Do Not Disturb on, Android blocks the vibration."
        },
    ),
    BuzzNoTalk(
        "Buzzing",
        "Why does it buzz when nobody is talking?",
        {
            "The microphone hears every sound: music, TV, dishes, a door.\n\n" +
                "Raise the noise limit a little or make the averaging time longer. For a call or " +
                "a film, simply stop listening."
        },
    ),
    Profiles(
        "Profiles",
        "What are profiles?",
        {
            "A profile keeps your settings for one place or situation, for example Home and " +
                "Work: noise limits, buzzing, microphone, elephant and plot. The quiet times " +
                "belong to no profile.\n\n" +
                "Switch with the name below the \"?\" next to the number, or at the top of " +
                "Settings. Changes save by themselves.\n\n" +
                "Standard is the app's original setting and never changes. Changing it offers to " +
                "save a new profile."
        },
    ),
    QuietTime(
        "Quiet times",
        "What are quiet times?",
        {
            "Hours in which the app listens by itself, for example 22:00 to 07:00 on weekdays. " +
                "You can have up to five.\n\n" +
                "A quiet time past midnight belongs to the day it starts: Fri 22:00–07:00 ends " +
                "on Saturday morning.\n\n" +
                "Outside them, ▶ starts listening by hand. During them, ■ stops until the next " +
                "quiet time starts, also when that one overlaps."
        },
    ),
    QuietTimeOptions(
        "Quiet times",
        "Can a quiet time start differently or use another profile?",
        {
            "Yes. Tap the quiet time: Start sets Standby or Reminder just for it, Profile the " +
                "profile it listens with.\n\n" +
                "If two overlap, the one that started last sets the profile. Afterwards the app " +
                "goes back to the profile used before."
        },
    ),
    Standby(
        "Quiet times",
        "What does Standby do?",
        {
            "The app waits in the background and starts listening by itself at the start time.\n\n" +
                "Meanwhile a small silent notification stays, with the microphone off."
        },
    ),
    Reminder(
        "Quiet times",
        "What does Reminder do?",
        {
            "Nothing runs during the day. At the start time a notification appears; one tap " +
                "starts listening."
        },
    ),
    Notification(
        "Background",
        "Why is there a notification?",
        {
            "Android requires it while an app uses the microphone in the background.\n\n" +
                "It shows the buzzes, turns coral while it is too loud and has a Stop button."
        },
    ),
    Restart(
        "Background",
        "What happens after the phone restarts?",
        {
            "Android doesn't let the app switch on the microphone by itself after a restart. " +
                "In Standby, a notification asks for one tap; opening the app works too."
        },
    ),
}

/** "8 → 5.6 → 3.9 → 2.7 → 2 s, then every 2 s". */
internal fun reminderSequenceText(settings: Settings): String {
    val gaps = AlertPolicy.reminderGapsMs(
        (settings.remindSeconds * 1000).toLong(),
        (settings.fastestRemindSeconds * 1000).toLong(),
    )
    return gaps.joinToString(" → ") { fmt(it / 1000f) } + " s, then every ${fmt(gaps.last() / 1000f)} s"
}

private fun fmt(seconds: Float): String =
    String.format(Locale.getDefault(), "%.1f", seconds)
        .removeSuffix("${DecimalFormatSymbols.getInstance().decimalSeparator}0")

/** All questions, tap to open; [openTopic] starts opened and scrolled into view. */
@Composable
fun HelpScreen(settings: Settings, openTopic: HelpTopic?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val opened = remember { mutableStateListOf<HelpTopic>().apply { openTopic?.let(::add) } }
    // Each section adds a header row before its first question.
    val rows = remember {
        buildList {
            HelpTopic.entries.groupBy { it.section }.forEach { (section, topics) ->
                add(section)
                addAll(topics)
            }
        }
    }
    val listState = rememberLazyListState(
        // Show the topic with its section header when it is the first of its section.
        initialFirstVisibleItemIndex = openTopic?.let { topic ->
            val i = rows.indexOf(topic)
            if (i > 0 && rows[i - 1] is String) i - 1 else i
        }?.coerceAtLeast(0) ?: 0,
    )
    Column(modifier.fillMaxSize()) {
        SubScreenHeader(title = "Q&A", onBack = onBack)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rows) { row ->
                when (row) {
                    is String -> Text(
                        row,
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                    )
                    is HelpTopic -> QuestionCard(
                        topic = row,
                        settings = settings,
                        open = row in opened,
                        onToggle = { if (row in opened) opened.remove(row) else opened.add(row) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestionCard(topic: HelpTopic, settings: Settings, open: Boolean, onToggle: () -> Unit) {
    Card(spacing = 8.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(topic.question, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(if (open) "–" else "+", color = Amber, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            if (open) Text(topic.answer(settings), color = TextMuted)
        }
    }
}
