package io.github.rosale137.happysilentroommate.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.ui.theme.Surface2
import io.github.rosale137.happysilentroommate.ui.theme.TextPrimary

/** The screens of the app; the activity keeps a small back stack of them. */
sealed interface Screen {
    data object Main : Screen
    data object Settings : Screen
    data class Help(val topic: HelpTopic? = null) : Screen
}

/** Back arrow and title, on top of the settings and help screens. */
@Composable
fun SubScreenHeader(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
            Canvas(Modifier.size(20.dp)) {
                val w = 2.dp.toPx()
                val cy = size.height / 2
                drawLine(TextPrimary, Offset(size.width * 0.15f, cy), Offset(size.width * 0.85f, cy), w, StrokeCap.Round)
                drawLine(TextPrimary, Offset(size.width * 0.15f, cy), Offset(size.width * 0.45f, cy - size.height * 0.3f), w, StrokeCap.Round)
                drawLine(TextPrimary, Offset(size.width * 0.15f, cy), Offset(size.width * 0.45f, cy + size.height * 0.3f), w, StrokeCap.Round)
            }
        }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Round button in the main header: [content] draws the symbol. */
@Composable
fun RoundButton(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Surface2),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** A simple gear, so no icon library is needed. */
@Composable
fun GearSymbol(color: Color = TextPrimary) {
    Canvas(Modifier.size(20.dp)) {
        val c = center
        val r = size.minDimension * 0.30f
        val tooth = size.minDimension * 0.14f
        repeat(8) { i ->
            rotate(i * 45f, c) {
                drawLine(color, Offset(c.x, c.y - r), Offset(c.x, c.y - r - tooth), size.minDimension * 0.16f, StrokeCap.Butt)
            }
        }
        drawCircle(color, r, c, style = Stroke(size.minDimension * 0.14f))
    }
}
