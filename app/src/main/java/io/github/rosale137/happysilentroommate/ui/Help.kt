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
            "It helps you notice when you get louder than you want to be. For example in the " +
                "evening, when a roommate, your family or the neighbours should not be disturbed, " +
                "or when you simply want to keep your own voice down.\n\n" +
                "The phone measures the noise level around it and vibrates as soon as it goes " +
                "above the noise limit you set. Put the phone near you."
        },
    ),
    Privacy(
        "Basics",
        "Is my voice recorded?",
        {
            "No sound is recorded. Ten times a second the app calculates only the noise level, " +
                "a single number, on this phone. The levels of the last 30 seconds are kept for " +
                "the plot; older ones are thrown away. The app has no internet access, so nothing " +
                "is sent anywhere."
        },
    ),
    SetLimit(
        "Basics",
        "How do I find a good noise limit?",
        {
            "Tap ▶ next to the number and talk at a volume that is fine for your surroundings. Watch the thick " +
                "line in the plot and drag the dashed line a little above it. Then talk louder " +
                "to check that it buzzes. The limit is saved. If the phone lies somewhere else, " +
                "the right limit may change."
        },
    ),
    Microphone(
        "Basics",
        "Which microphone does the app use?",
        {
            "You choose in Settings, under Microphone. Automatic: Android decides, usually the " +
                "phone's own microphone; a plugged-in headset takes over. A Bluetooth microphone is " +
                "never used here: Android saves it for calls. Phone's microphone: always the " +
                "built-in one. Headset or USB microphone: a wired or USB headset if one is plugged " +
                "in, otherwise the phone's.\n\n" +
                "Bluetooth (experimental): the Bluetooth device whenever it is connected, otherwise " +
                "the phone's microphone; it switches by itself when the device comes or goes. For a " +
                "headset or speakerphone with a microphone. " +
                "Put it where the noise matters, for example by the wall or the door, while the " +
                "phone stays with you and buzzes. The app uses the device's call connection: the " +
                "sound quality is lower (enough for measuring), the device can't play music " +
                "meanwhile, and its battery drains faster. Many headsets filter noise and even out " +
                "the volume, so check the noise limit for it. Speakers without a microphone can't be used."
        },
    ),
    MicSymbol(
        "Basics",
        "What does the symbol next to the number mean?",
        {
            "It shows which microphone measures: a phone, a headset, or the Bluetooth sign. With " +
                "Automatic it shows the one Android really uses, so you notice when a plugged-in " +
                "headset takes over. White while listening, grey while not.\n\n" +
                "Red and crossed out, with a small phone next to it: the chosen microphone got lost " +
                "and the phone's is measuring instead. Once you close the message, the symbol shows " +
                "the phone again and the reminders stop.\n\n" +
                "Tap the symbol to see it in words; a long press opens the microphone settings. A message also pops up whenever the microphone " +
                "changes; it stays until you close it with ×, so you don't miss it."
        },
    ),
    MicValues(
        "Basics",
        "Does each microphone have its own noise limit?",
        {
            "Yes: each microphone keeps its own noise limit and averaging time, and each Bluetooth " +
                "device too, recognised by its name. You change them as usual in the plot while " +
                "that microphone is in use; Settings lists them under each microphone.\n\n" +
                "A microphone used for the first time starts with the values in use at that moment, " +
                "so you can adjust from there.\n\n" +
                "If the chosen microphone is not connected, the app listens with the phone's own " +
                "microphone and its values, and says so under the plot."
        },
    ),
    MicLost(
        "Buzzing",
        "What if the Bluetooth microphone gets disconnected?",
        {
            "The app goes on listening with the phone's microphone and its values, and the " +
                "notification says so. You feel a rattle of many short pulses, and again every " +
                "5 minutes until you close the message in the app (or the microphone is back). " +
                "When it is back, three short " +
                "pulses, and the app listens with it again. The same happens with an unplugged " +
                "headset. These pulses don't count as buzzes, and the elephant ignores them."
        },
    ),
    WhenListening(
        "Basics",
        "When does the app listen?",
        {
            "Only after you tap the round ▶ button next to the number, or during the quiet time. " +
                "Then it keeps going with the screen off and while you use other apps, until you " +
                "tap ■ (or Stop in the notification). Opening the app alone does not start it.\n\n" +
                "Under the number: \"Autostart at …\" while the app waits for the quiet time " +
                "(▶ starts it now), \"Autostop at …\" while the quiet time runs (■ stops it for " +
                "tonight).\n\n" +
                "Each start begins from zero: the buzz count and the plot are cleared, and the " +
                "first buzz is gentle again."
        },
    ),
    Elephant(
        "The elephant",
        "What do the elephant and the mouse show?",
        {
            "The mouse is you, quiet as a mouse. It tiptoes while it is quiet, hums when you get " +
                "close to the noise limit, hops from the calm-down line on and sings when it is " +
                "too loud. Its notes fly to the elephant's ear.\n\n" +
                "The elephant is the one you might disturb. It sleeps while it is quiet. At the " +
                "first buzzes it says \"Shhh!\", then it trumpets, then it stamps, the same order " +
                "as the buzzes get stronger. When it is quiet again it calms down slowly, one step " +
                "per 10 seconds, lies down and goes back to sleep.\n\n" +
                "In the settings you can hide the elephant or the plot, and choose which one is on top. " +
                "Hiding the elephant saves a little battery while the app is open. In the background " +
                "and with the screen off it costs nothing: it only moves while you look at it."
        },
    ),
    PlotLines(
        "The plot",
        "What do the lines in the plot mean?",
        {
            "The plot shows the noise level of the last 30 seconds, newest on the right.\n\n" +
                "Thin grey line: the noise level of each tenth of a second.\n" +
                "Thick line: the noise level averaged over the averaging time. This is what is " +
                "compared with the limit; it turns coral above it.\n" +
                "Dashed line: the noise limit. Drag it up or down.\n" +
                "Dotted line: the end of the calm-down margin."
        },
    ),
    Band(
        "The plot",
        "What is the averaging time (shaded band)?",
        {
            "The thick line is the average noise level over the shaded stretch at the right " +
                "end of the plot, now ${fmt(it.windowSeconds)} s. Drag its left edge to change it.\n\n" +
                "Longer: a short laugh, cough or door bang does not reach the limit, only " +
                "lasting loud talk does. Shorter: it reacts faster, and also stops buzzing " +
                "sooner once you are quieter.\n\n" +
                "Technical term: integration time."
        },
    ),
    Dbfs(
        "The plot",
        "What does dBFS mean?",
        {
            "Decibels relative to the loudest sound the microphone can capture: 0 is the maximum, " +
                "everything else is negative. It is not the same as dB on a sound meter and " +
                "differs between phones, which is why you set the limit by trying it out. The " +
                "plot shows -80 to -10; anything outside sits on the edge."
        },
    ),
    WhenBuzz(
        "Buzzing",
        "When does the phone buzz?",
        {
            "As soon as the averaged noise level (the thick line) goes above the noise limit " +
                "(the dashed line). While it stays above, the phone reminds you again, faster " +
                "and stronger each time: first a soft tap, then two taps, then a long buzz.\n\n" +
                "The screen flashes along, as set in Settings: the elephant's sky and the number " +
                "(only the number if the elephant is hidden), the whole screen in coral, or off " +
                "(only the vibration).\n\n" +
                "With your settings: buzz, then after ${reminderSequenceText(it)}.\n\n" +
                "You can change the speed in Settings."
        },
    ),
    CalmDown(
        "Buzzing",
        "What does the calm-down margin do?",
        {
            "It decides when you count as quiet again. Above the noise limit the phone buzzes; " +
                "to end the loud phase you have to get below the dotted line, the margin below " +
                "the limit (now ${it.hysteresisDb.toInt()} dB).\n\n" +
                "Why: a voice often hovers around the limit, just above, just below, just " +
                "above. Without a margin, every rise would be a new loud phase and could buzz " +
                "right away. With the margin it stays one phase: the reminders keep their pace, " +
                "and the urgency only starts to fade once you are below the dotted line.\n\n" +
                "Larger margin: you have to get clearly quieter. 0 dB: only the limit counts.\n\n" +
                "Technical term: hysteresis."
        },
    ),
    KeepsBuzzing(
        "Buzzing",
        "Why does it keep buzzing fast after I got quieter?",
        {
            "Once you are below the dotted line, the urgency fades one step every 10 seconds. " +
                "If you get loud again soon, it goes on fast and strong where it was; after a " +
                "longer quiet stretch it starts gently again. A shorter averaging time makes the " +
                "thick line drop sooner once you are quieter."
        },
    ),
    NoVibration(
        "Buzzing",
        "Why did the phone not vibrate?",
        {
            "Check that the app is listening (the ■ button next to the number) and that the thick line " +
                "really went above the dashed line. With Do Not Disturb on, Android blocks the " +
                "vibration; the screen and the notification still show when it is too loud."
        },
    ),
    BuzzNoTalk(
        "Buzzing",
        "Why does it buzz when nobody is talking?",
        {
            "The microphone measures every sound, not only voices: music, a TV, dishes, a door. " +
                "If that happens often, raise the noise limit a little or make the averaging time " +
                "longer. When you knowingly make noise, for example a call or a film, tap Stop."
        },
    ),
    Notification(
        "Background",
        "Why is there a notification?",
        {
            "Android requires a notification while an app uses the microphone in the background. " +
                "It shows the number of buzzes, turns coral while it is too loud and has a Stop " +
                "button. In standby a small silent notification stays all day, with the " +
                "microphone off."
        },
    ),
    QuietTime(
        "Background",
        "What is the quiet time?",
        {
            "The hours in which the app listens on its own, e.g. 22:00 to 07:00 (it may run past " +
                "midnight). Outside them the microphone is off unless you tap ▶. During the quiet time, ■ " +
                "(or \"Stop for tonight\" in the notification) ends it until the next quiet time.\n\n" +
                "You set it in Settings, and how it starts:\n" +
                "Standby: waits in the background and starts by itself.\n" +
                "Reminder: nothing runs during the day; at the start time one tap on a " +
                "notification starts it."
        },
    ),
    Restart(
        "Background",
        "What happens after a phone restart?",
        {
            "Android does not let the app switch on the microphone by itself after a restart. " +
                "In standby, a notification asks for one tap; opening the app works too."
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
