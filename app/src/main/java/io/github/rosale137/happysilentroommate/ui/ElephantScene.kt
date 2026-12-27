package io.github.rosale137.happysilentroommate.ui

import android.os.SystemClock
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import io.github.rosale137.happysilentroommate.alerts.AlertPolicy
import io.github.rosale137.happysilentroommate.alerts.AlertStrength
import kotlinx.coroutines.flow.Flow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** What the scene follows; numbers only. */
class SceneInput(
    val listening: Boolean,
    /** Averaged level in dBFS, null without readings. */
    val levelDb: Double?,
    val limitDb: Float,
    val marginDb: Float,
    val urgencyStage: Int,
    val loudStretch: Boolean,
    val quietSinceMs: Long?,
)

/**
 * The elephant mascot, mockup: docs/mockups/09-elephant.html. The elephant is the one who gets
 * disturbed, the little mouse is you ("quiet as a mouse").
 *
 * The mouse follows the level directly: it tiptoes while it is quiet, hums close to the limit,
 * hops from the calm-down line on and sings above the limit; its notes drift to the elephant's
 * ear. The elephant follows the alert order of [AlertPolicy]: gentle buzz "Shhh!", medium it
 * trumpets, strong it stamps, and while the urgency fades it calms down smoothly. Every buzz,
 * also a test buzz, starts its move. Silent: all sounds are only drawn.
 */
@Composable
fun ElephantScene(
    input: SceneInput,
    buzzes: Flow<AlertStrength>,
    modifier: Modifier = Modifier,
    /** The buzz flash, 0..1: tints only the sky and the ground, never the animals. */
    flash: () -> Float = { 0f },
) {
    val scene = remember { ElephantAnimator() }
    val measurer = rememberTextMeasurer()
    val current by rememberUpdatedState(input)
    var frameNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(buzzes) { buzzes.collect { scene.onBuzz(it) } }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                // 30 frames a second are smooth enough for this scene and half the work (battery);
                // 15 while everything rests: the elephant sleeps and the mouse stands still
                val interval = if (scene.resting) RESTING_FRAME_NANOS else FRAME_NANOS
                if (last != 0L && now - last < interval) return@withFrameNanos
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                scene.step(dt, current, SystemClock.elapsedRealtime())
                frameNanos = now
            }
        }
    }
    Canvas(modifier.semantics { contentDescription = "Elephant and mouse" }) {
        @Suppress("UNUSED_EXPRESSION") frameNanos // redraw every frame
        scene.draw(this, measurer, flash())
    }
}

/** Slightly under 1/30 s, so a 60 Hz display shows every second frame. */
private const val FRAME_NANOS = 30_000_000L
private const val RESTING_FRAME_NANOS = 63_000_000L

/** The still pictures for the notification, one per mood. */
enum class ScenePicture { Sleeping, Awake, Shush, Trumpet, Stamp }

/** Which still picture fits the state: the same order as the animation, in fewer steps. */
fun scenePicture(
    listening: Boolean, aboveLimit: Boolean, urgencyStage: Int, loudStretch: Boolean, quietSinceMs: Long?, nowMs: Long,
): ScenePicture {
    if (!listening) return ScenePicture.Sleeping
    // The stage has already gone up by one with each buzz.
    if ((aboveLimit || loudStretch) && urgencyStage > 0) {
        return when {
            urgencyStage <= 2 -> ScenePicture.Shush
            urgencyStage <= 4 -> ScenePicture.Trumpet
            else -> ScenePicture.Stamp
        }
    }
    return if (AlertPolicy.smoothUrgency(urgencyStage, loudStretch, quietSinceMs, nowMs) > 0.0) ScenePicture.Awake
    else ScenePicture.Sleeping
}

/** Scene sections for the pictures: wide for the expanded notification, square for the icon. */
val WIDE_VIEW = Rect(45f, 40f, 275f, 155f)
val SQUARE_VIEW = Rect(84f, 34f, 220f, 170f)

/** Draws [picture] into a new bitmap of [width] x [height] pixels, showing [view] of the scene. */
fun renderScenePicture(context: Context, picture: ScenePicture, width: Int, height: Int, view: Rect): Bitmap {
    val density = Density(context)
    val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
    val image = ImageBitmap(width, height, ImageBitmapConfig.Argb8888)
    val scene = ElephantAnimator().apply { still(picture) }
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(width.toFloat(), height.toFloat())) {
        scene.draw(this, measurer, 0f, view)
    }
    return image.asAndroidBitmap()
}

private enum class Mood { Off, Sleep, Dozing, Drowsy, Calming, Upset, Shush, Trumpet, Stampede }

private enum class Zone { Quiet, Near, Loud }

private class Action(val kind: Mood, val start: Float) {
    var seen = false
}

private class Dust(var x: Float, var y: Float, var r: Float, var a: Float, val vx: Float)

private class Note(
    val x0: Float, val y0: Float, val born: Float, val size: Float, val color: Color, val glyph: String,
) {
    var poof = 0f
}

private class Star(val x: Float, val y: Float, val r: Float, val phase: Float)

// Scene coordinates, the same as the mockup's SVG viewBox.
private val FULL_VIEW = Rect(45f, 20f, 275f, 160f)
private const val EL_X = 135f
private const val HEAD_X = EL_X + 32f
private const val HOLE = 246f
private const val LEFT = 62f
private const val RIGHT = 232f
private const val GROUND = 156f
private const val GRAVITY = 320f

/** The mockup was tuned at its default speed, where the moves ran this much faster. */
private const val PACE = 1.5f

private val Body = Color(0xFF9AA4C4)
private val BodyDark = Color(0xFF7E88AA)
private val Tusk = Color(0xFFF2EEE4)
private val Ink = Color(0xFF0F1424)
private val Ground = Color(0xFF2A3358)
private val HoleRim = Color(0xFF323B63)
private val Muted = Color(0xFFA3AACB)
private val CoralNote = Color(0xFFFF8A7A)
private val StarColor = Color(0xFFC9CEE6)
private val MouseFur = Color(0xFFE3CBA8)
private val MouseFeet = Color(0xFFCDB28E)
private val MouseTail = Color(0xFFD9BE98)
private val MousePink = Color(0xFFF2B8C6)
private val BubbleColor = Color(0xFFEEF0F8)
private val BubbleText = Color(0xFF1B1E2B)
private val Sky = Brush.verticalGradient(
    0f to Color(0xFF141B33), 0.7f to Color(0xFF1B2342), 1f to Color(0xFF222A4C),
)

private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun ease(cur: Float, target: Float, k: Float) = cur + (target - cur) * k
private fun rot(x: Float, y: Float, a: Float) = Pair(x * cos(a) - y * sin(a), x * sin(a) + y * cos(a))

// Trunk shapes: start point, then two relative quadratic segments (control, end).
private val TRUNK_DOWN = floatArrayOf(54f, -64f, 12f, 6f, 10f, 26f, -1f, 10f, 7f, 12f)  // hangs, tip curled
private val TRUNK_HIGH = floatArrayOf(54f, -70f, 10f, -10f, 9f, -26f, 0f, -7f, 8f, -7f) // high in the air
private val TRUNK_HUSH = floatArrayOf(54f, -64f, 9f, -2f, 8f, -18f, 0f, -6f, -5f, -8f)  // in front of the mouth
private fun tipAngle(v: FloatArray) = atan2(v[5] + v[9], v[4] + v[8])
private val SWING = tipAngle(TRUNK_HIGH) - tipAngle(TRUNK_DOWN)

/** The high trunk turned back down: blending towards it changes only the curl, rotating swings it. */
private val HIGH_AS_DOWN = TRUNK_HIGH.copyOf().also { v ->
    for (i in 2 until 10 step 2) rot(v[i], v[i + 1], -SWING).let { (x, y) -> v[i] = x; v[i + 1] = y }
}

// Shapes that never change, built once instead of every frame.
private val TAIL = Path().apply { moveTo(-48f, -58f); quadraticTo(-58f, -52f, -57f, -36f) }
private val TUSK = Path().apply { moveTo(49f, -55f); quadraticTo(55f, -49f, 61f, -52f) }
private val EYE_SHUT = Path().apply { moveTo(42f, -74f); quadraticTo(45f, -71.5f, 48f, -74f) }
private val MOUSE_TAIL = Path().apply { moveTo(8f, -5f); quadraticTo(16f, -6f, 19f, -13f) }
private val BUBBLE_TAIL = Path().apply { moveTo(185f, 60f); lineTo(180f, 68f); lineTo(191f, 60f); close() }
private val NoteInk = Color(0xFF0F1424)

/** The mouse is hidden below the ground line, except in its hole. */
private val HOLE_CLIP = Path().apply {
    addRect(Rect(-40f, 0f, 360f, GROUND))
    addOval(Rect(HOLE - 7.5f, GROUND - 3.4f, HOLE + 7.5f, GROUND + 3.4f))
}

/** All the moving parts; [step] advances them, [draw] paints them. */
internal class ElephantAnimator {
    private var t = 0f
    private val rnd = Random(7)

    // the elephant's pose, eased towards the mood's targets
    private var lie = 1f
    private var trunkUp = 0f
    private var shush = 0f
    private var earAmp = 0f
    private var spread = 0f
    private var turn = 0f
    private var anger = 0f
    private var headTilt = 0f
    private var stomp = 0f
    private var bubble = 0f
    private var eye = 0f

    private var mood = Mood.Sleep
    private var prevMood = Mood.Sleep
    private var calmFrom = 0f
    private var action: Action? = null
    private var lastUrgentT = -100f
    private var nextBlink = 2f
    private var blinkUntil = 0f
    private var lastStompSign = 0f
    private var quake = 0f
    private var quakeX = 0f
    private var quakeY = 0f
    private var landed = false
    private var phase = 0f
    private val dust = mutableListOf<Dust>()
    private val zs = mutableListOf<Float>()
    private val stars = List(18) {
        Star(45f + rnd.nextFloat() * 230f, 24f + rnd.nextFloat() * 95f, rnd.nextFloat() * 1.1f + 0.4f, rnd.nextFloat() * 6f)
    }

    // the mouse
    private var mx = 215f
    private var face = -1f
    private var target = 120f
    private var pauseUntil = 0f
    private var inHole = false
    private var holeUntil = 0f
    private var sink = 0f
    private var edge = 0f
    private var fallV = 0f
    private var h = 0f
    private var v = 0f
    private var hopH = 0f
    private var ground = 0f
    private var rear = 0f
    private var paw = 0f
    private var freeze = false
    private var stepPhase = 0f
    private var nextNote = 0f
    private var zone = Zone.Quiet
    private var moving = false
    private val notes = mutableListOf<Note>()
    private val trunkPath = Path()

    /** Each text laid out once at [TEXT_REF] pixels, then only scaled: laying out text is slow. */
    private val texts = HashMap<String, TextLayoutResult>()

    /** Nothing moves fast: the elephant sleeps, the mouse stands still (sniffing or in its hole). */
    val resting: Boolean
        get() = (mood == Mood.Sleep || mood == Mood.Off) && !moving && h == 0f && notes.isEmpty() &&
            dust.isEmpty() && (sink < 0.01f || sink >= 1f) && lie > 0.99f && trunkUp < 0.01f && bubble < 0.01f

    /** Puts everything into the fixed pose of [picture], for a still picture. */
    fun still(picture: ScenePicture) {
        t = 10f
        mx = 200f; face = -1f; zone = Zone.Quiet; moving = false; earAmp = 0f; eye = 1f
        when (picture) {
            ScenePicture.Sleeping -> {
                mood = Mood.Sleep; lie = 1f; eye = 0f
                zs += listOf(t - 0.5f, t - 1.9f)
            }
            ScenePicture.Awake -> { mood = Mood.Calming; lie = 1f }
            ScenePicture.Shush -> {
                mood = Mood.Shush; lie = 0f; shush = 1f; bubble = 1f; spread = 0.5f
                freeze = true; zone = Zone.Loud
            }
            ScenePicture.Trumpet -> {
                mood = Mood.Trumpet; lie = 0f; trunkUp = 1f; headTilt = -16f; spread = 1f; anger = 0.7f
                paw = 1f; zone = Zone.Loud
                notes += Note(mx - 12f, GROUND - 16f, t - 1.0f, 12f, CoralNote, "♪")
            }
            ScenePicture.Stamp -> {
                mood = Mood.Stampede; lie = 0f; trunkUp = 1f; headTilt = -12f; spread = 1f; anger = 1f
                stomp = 1f; phase = 1f; zone = Zone.Loud; h = 6f; hopH = 12f; rear = 1f
                notes += Note(mx - 12f, GROUND - 22f, t - 0.7f, 13f, CoralNote, "♫")
                notes += Note(mx - 12f, GROUND - 22f, t - 1.6f, 14f, CoralNote, "♪")
                dust += Dust(EL_X - 21f, 149f, 7f, 0.4f, 0f)
                dust += Dust(EL_X + 17f, 149f, 6f, 0.35f, 0f)
            }
        }
    }

    fun onBuzz(strength: AlertStrength) {
        val kind = when (strength) {
            AlertStrength.Gentle -> Mood.Shush
            AlertStrength.Medium -> Mood.Trumpet
            AlertStrength.Strong -> Mood.Stampede
        }
        action = Action(kind, t)
    }

    fun step(dt: Float, input: SceneInput, nowMs: Long) {
        t += dt
        val listening = input.listening
        val level = if (listening) (input.levelDb ?: -90.0).toFloat() else -90f
        val limit = input.limitDb
        val margin = input.marginDb
        val uc = AlertPolicy.smoothUrgency(input.urgencyStage, input.loudStretch, input.quietSinceMs, nowMs).toFloat()
        val stage = input.urgencyStage
        if (listening && uc > 0f) lastUrgentT = t

        mood = currentMood(listening, level, limit, margin, uc, stage, input.loudStretch)
        if (mood == Mood.Calming && prevMood != Mood.Calming) calmFrom = max(uc, 3.5f)
        prevMood = mood

        // pose targets
        var tLie = 0f; var tTrunk = 0f; var tShush = 0f; var tEar = 4f; var tAnger = 0f
        var tTilt = 0f; var tStomp = 0f; var tBubble = 0f
        when (mood) {
            Mood.Sleep, Mood.Off, Mood.Dozing, Mood.Drowsy -> { tLie = 1f; tEar = 0f }
            Mood.Calming -> { // the alert order backwards, without jumps; the trunk sinks right away
                val trunk = clamp01((uc - 3f) / max(0.5f, calmFrom - 3f))
                tTrunk = trunk; tTilt = -10f * trunk; tLie = clamp01((3f - uc) / 1.5f)
                tEar = 2f + 8f * clamp01(uc / 6f); tAnger = clamp01((uc - 4f) / 4f)
            }
            Mood.Upset -> {
                tTrunk = if (stage >= 5) 1f else if (stage >= 3) 0.45f else 0f
                tTilt = if (stage >= 5) -10f else 0f; tEar = 8f; tAnger = clamp01((stage - 2f) / 5f)
            }
            Mood.Shush -> { tShush = 1f; tEar = 4f; tBubble = 1f }
            Mood.Trumpet -> { tTrunk = 1f; tTilt = -16f; tEar = 14f; tAnger = 0.7f }
            Mood.Stampede -> { tTrunk = 1f; tTilt = -12f; tEar = 18f; tAnger = 1f; tStomp = 1f }
        }
        // ears open wider the closer the level gets to the limit, and turn towards the mouse
        val tSpread = if (listening) max(clamp01((level - (limit - 12f)) / 12f), tAnger) else 0f
        val attention = if (mood == Mood.Sleep || mood == Mood.Off) 0f else max(tSpread, 0.5f)
        val tTurn = ((mx - HEAD_X) / 50f).coerceIn(-1f, 1f) * attention

        val sec = dt * PACE
        fun rate(tau: Float) = 1f - exp(-sec / tau)
        lie = ease(lie, tLie, rate(if (tLie > lie) 1.6f else 0.35f))                 // lies down gently
        trunkUp = ease(trunkUp, tTrunk, rate(if (tTrunk > trunkUp) 0.06f else 0.8f))  // snaps up
        shush = ease(shush, tShush, rate(if (tShush > shush) 0.15f else 0.5f))
        earAmp = ease(earAmp, tEar, rate(0.3f))
        spread = ease(spread, tSpread, rate(0.3f))
        turn = ease(turn, tTurn, rate(0.3f))
        anger = ease(anger, tAnger, rate(0.3f))
        headTilt = ease(headTilt, tTilt, rate(0.3f))
        stomp = ease(stomp, tStomp, rate(0.3f))
        bubble = ease(bubble, tBubble, rate(0.3f))
        eye = ease(eye, eyeTarget(), 1f - exp(-dt / 0.02f))

        // stamping: one back leg and the diagonal front leg together, then the other pair
        phase = sin(t * 2f * PI.toFloat() * 2.2f)
        val sign = sign(phase)
        landed = false
        if (stomp > 0.5f && sign != lastStompSign && lastStompSign != 0f) {
            val feet = if (lastStompSign > 0f) floatArrayOf(-33f, 26f) else floatArrayOf(-23f, 19f)
            feet.forEach { fx -> dust += Dust(EL_X + fx * 0.9f, 149f, 3f, 0.6f, (rnd.nextFloat() - 0.5f) * 30f) }
            quake = 2.5f
            landed = true
        }
        lastStompSign = sign
        quake *= 0.02f.pow(dt)
        quakeX = (rnd.nextFloat() - 0.5f) * quake
        quakeY = (rnd.nextFloat() - 0.5f) * quake

        stepMouse(sec, listening, level, limit, margin)

        val iter = dust.iterator()
        while (iter.hasNext()) {
            val d = iter.next()
            d.r += dt * 18f; d.a -= dt * 1.1f; d.y -= dt * 4f; d.x += d.vx * dt
            if (d.a <= 0f) iter.remove()
        }
        val asleep = mood == Mood.Sleep || mood == Mood.Off
        if (asleep && (zs.isEmpty() || t - zs.last() > 1.4f)) zs += t
        zs.removeAll { t - it > 4f }
        notes.removeAll { n -> (t - n.born) / NOTE_LIFE >= 1f || (n.poof > 0f && (t - n.poof) / 0.35f >= 1f) }
    }

    private fun currentMood(
        listening: Boolean, level: Float, limit: Float, margin: Float, uc: Float, stage: Int, loudStretch: Boolean,
    ): Mood {
        action?.let { a ->
            val len = when (a.kind) { Mood.Shush -> 3f; Mood.Trumpet -> 2.2f; else -> 3.5f }
            if (listening && (t - a.start < len || (a.kind == Mood.Stampede && level > limit))) return a.kind
        }
        action = null
        if (!listening) return Mood.Off
        val loud = level > limit || loudStretch
        return when {
            loud && stage > 0 -> Mood.Upset
            uc > 0f -> Mood.Calming
            level > limit - margin -> Mood.Drowsy
            t - lastUrgentT < 6f -> Mood.Dozing
            else -> Mood.Sleep
        }
    }

    /** How open the eyes are: awake ones blink, dozing ones close, drowsy ones peek. */
    private fun eyeTarget(): Float = when (mood) {
        Mood.Sleep, Mood.Off -> 0f
        Mood.Drowsy -> if (t % 4.5f < 0.7f) 1f else 0f
        Mood.Dozing -> {
            val s = min(1f, (t - lastUrgentT) / 6f)
            if ((t % 1.6f) / 1.6f < 0.15f + 0.85f * s) 0f else 1f
        }
        else -> {
            if (t > nextBlink) { blinkUntil = t + 0.14f; nextBlink = t + 2.5f + rnd.nextFloat() * 3f }
            if (t < blinkUntil) 0f else 1f
        }
    }

    private fun hop(height: Float) {
        // lands on all fours, a short pause, then the next hop
        if (h <= 0.01f && ground > 0.15f) { v = sqrt(2f * GRAVITY * height); hopH = height }
    }

    private fun stepMouse(sec: Float, listening: Boolean, level: Float, limit: Float, margin: Float) {
        zone = when {
            !listening -> Zone.Quiet
            level > limit - margin -> Zone.Loud   // hops already before the elephant reacts at the limit
            level > limit - 14f -> Zone.Near
            else -> Zone.Quiet
        }
        val calmElephant = mood == Mood.Sleep || mood == Mood.Off || mood == Mood.Drowsy || mood == Mood.Dozing
        val startled = mood == Mood.Trumpet || mood == Mood.Stampede
        action?.let { a ->
            if (!a.seen) {
                a.seen = true
                if (a.kind == Mood.Trumpet || a.kind == Mood.Stampede) {
                    h = max(h, 0.01f); v = sqrt(2f * GRAVITY * 14f); hopH = 14f   // startled hop
                }
                notes.forEach { it.poof = t }                                    // the notes go "poof"
            }
        }
        freeze = mood == Mood.Shush
        paw = ease(paw, if (startled) 1f else 0f, 1f - exp(-sec / 0.2f))

        // out of the hole as soon as it makes noise
        if (inHole && zone != Zone.Quiet) inHole = false
        if (inHole && t > holeUntil) { inHole = false; target = LEFT + rnd.nextFloat() * (RIGHT - LEFT) }
        if (inHole) { // rises upright, a short moment on the edge, then drops in like falling
            if (sink < 0.3f) {
                sink = min(0.3f, sink + sec * 1.5f)
            } else {
                edge += sec
                if (edge > 0.15f) { fallV += sec * 10f; sink = min(1f, sink + fallV * sec) }
            }
        } else { // climbs back out calmly
            edge = 0f; fallV = 0f
            sink = ease(sink, 0f, 1f - exp(-sec / 0.35f))
        }

        moving = false
        val loud = zone == Zone.Loud
        if (!freeze && !inHole && sink < 0.2f && (loud || t > pauseUntil)) {
            val speed = if (loud) 30f else if (zone == Zone.Near) 26f else 18f
            val d = target - mx
            if (abs(d) < 1f) {
                if (target == HOLE) { inHole = true; holeUntil = t + 2f + rnd.nextFloat() * 3f }
                if (!loud) pauseUntil = t + 1f + rnd.nextFloat() * 2f                  // stops to sniff
                // walks over to the other side of the scene, or sometimes into its hole
                target = when {
                    zone == Zone.Quiet && calmElephant && rnd.nextFloat() < 0.25f -> HOLE
                    mx > (LEFT + RIGHT) / 2f -> LEFT + rnd.nextFloat() * 25f
                    else -> RIGHT - rnd.nextFloat() * 35f
                }
            } else if (!loud || h > 0.3f) {                                            // loud: hop by hop
                mx += sign(d) * min(abs(d), speed * sec)
                face = if (d < 0f) -1f else 1f
                moving = true
                stepPhase += sec * if (zone == Zone.Near) 9f else 6f
            }
        }
        if (loud && !freeze) hop(3f + clamp01((level - (limit - margin)) / 15f) * 9f * (1f - paw * 0.5f))
        if (landed && mood == Mood.Stampede) hop(4f)                                  // bounces with the stamps
        v -= GRAVITY * sec
        h = max(0f, h + v * sec)
        if (h == 0f) v = 0f
        ground = if (h == 0f) ground + sec else 0f
        // only high jumps are upright: it rears up in the air the higher the jump, lands on all fours
        val highJump = if (h > 0f) clamp01((hopH - 6f) / 4f) else 0f
        rear = ease(rear, highJump * clamp01(h / 3f), 1f - exp(-sec / 0.035f))

        // notes: hums when close, sings above the limit (coral); they drift to the elephant's ear
        val humming = zone == Zone.Near || loud
        if (humming && !freeze && sink < 0.3f && t > nextNote) {
            val over = level > limit
            val x = clamp01((level - limit) / 10f)
            val size = (if (over) 12f + x * 5f else if (loud) 10.5f else 9f + rnd.nextFloat() * 2f) * (1f - paw * 0.4f)
            notes += Note(mx + face * 12f, GROUND - h - 16f, t, size, if (over) CoralNote else NoteInk,
                if (rnd.nextBoolean()) "♪" else "♫")
            nextNote = t + (if (over) 0.7f - x * 0.35f else if (loud) 1.1f else 1.6f) * (1f + paw)
        }
    }

    // ---------- drawing ----------

    fun draw(scope: DrawScope, measurer: TextMeasurer, flash: Float, view: Rect = FULL_VIEW) = with(scope) {
        drawRect(Sky)
        val s = min(size.width / view.width, size.height / view.height)
        val ox = (size.width - view.width * s) / 2f - view.left * s
        val oy = (size.height - view.height * s) / 2f - view.top * s
        withTransform({ translate(ox, oy); scale(s, s, Offset.Zero) }) {
            val calm = mood == Mood.Sleep || mood == Mood.Off || mood == Mood.Drowsy || mood == Mood.Dozing
            stars.forEach {
                drawCircle(StarColor, it.r, Offset(it.x, it.y), alpha = (if (calm) 0.8f else 0.25f) * (0.6f + 0.4f * sin(t * 2f + it.phase)))
            }
            drawRect(Ground, Offset(-40f, 138f), Size(400f, 40f))
            if (flash > 0f) drawRect(CoralNote, Offset(-40f, 0f), Size(400f, 180f), alpha = flash)
            withTransform({ translate(quakeX, quakeY) }) {
                drawArc(HoleRim, 180f, 180f, true, Offset(HOLE - 10f, GROUND - 7f), Size(20f, 14f))
                drawOval(Ink, Offset(HOLE - 7f, GROUND - 3.2f), Size(14f, 6.4f))
                val shadowRx = 49f - lie * 4f
                drawOval(Color.Black, Offset(EL_X - shadowRx, 146f), Size(shadowRx * 2f, 10f), alpha = 0.22f)
                dust.forEach { drawCircle(Muted, it.r, Offset(it.x, it.y), alpha = it.a.coerceIn(0f, 1f)) }
                drawElephant()
                drawMouse(measurer)
                drawBubble(measurer)
            }
            // z z z, outside the shaking ground
            val asleep = mood == Mood.Sleep || mood == Mood.Off
            zs.forEach { born ->
                val life = t - born
                drawSceneText(
                    measurer, "z", EL_X + 30f + life * 6f + sin(life * 3f) * 4f, 150f - 62f - life * 13f,
                    9f + life * 3f, Muted, max(0f, 1f - life / 4f) * (if (asleep) 1f else 0.3f), bold = true,
                )
            }
        }
    }

    private fun DrawScope.drawElephant() {
        val liftA = max(0f, phase) * 13f * stomp
        val liftB = max(0f, -phase) * 13f * stomp
        val bob = -(liftA + liftB) * 0.25f
        val asleep = mood == Mood.Sleep || mood == Mood.Off
        val breathe = 1f + sin(t * if (asleep) 1.6f else 3f) * 0.025f
        val lieY = lie * 22f
        val legH = lerp(46f, 14f, lie)
        withTransform({ translate(EL_X, 150f + bob); scale(0.9f, 0.9f, Offset.Zero) }) {
            fun leg(x: Float, w: Float, lift: Float, color: Color) =
                drawRoundRect(color, Offset(x, -legH - lift), Size(w, legH), CornerRadius(6f))
            leg(-30f, 13f, liftB, BodyDark)
            leg(20f, 13f, liftA, BodyDark)
            withTransform({ translate(0f, lieY); rotate(sin(t * (2f + stomp * 8f)) * 12f, Offset(-48f, -58f)) }) {
                drawPath(TAIL, Body,
                    style = Stroke(3f, cap = StrokeCap.Round))
            }
            val ry = 30f * breathe * (1f - lie * 0.08f) * (1f + anger * 0.03f)
            drawOval(Body, Offset(-5f - 44f, -52f + lieY - ry), Size(88f, ry * 2f))
            leg(-40f, 14f, liftA, Body)
            leg(12f, 14f, liftB, Body)

            val nod = if (asleep) 6f + sin(t * 1.6f) * 1.5f else 0f
            val headShake = (if (mood == Mood.Trumpet) sin(t * 60f) * 1.5f else 0f) + stomp * phase * 3f
            withTransform({ translate(0f, lieY); rotate(headTilt + nod + headShake, Offset(30f, -60f)) }) {
                drawCircle(Body, 22f, Offset(36f, -68f))
                val sniff = if (mood == Mood.Calming || mood == Mood.Upset) sin(t * 5f) * 3f * clamp01(trunkUp * 1.5f) else 0f
                val tip = drawTrunk(sniff)
                drawPath(TUSK, Tusk,
                    style = Stroke(3f, cap = StrokeCap.Round))
                // ears: flap, open wide (backwards, so the face stays free), turn a little towards the mouse
                val twitch = if (mood == Mood.Drowsy && t % 2.4f < 0.25f) 12f else 0f
                val pivot = Offset(24f, -82f)
                withTransform({
                    rotate(sin(t * 9f) * earAmp - twitch + spread * 16f - turn * 9f, pivot)
                    scale(1f + spread * 0.22f, 1f + spread * 0.22f, pivot)
                }) { drawOval(BodyDark, Offset(25f - 13f, -66f - 18f), Size(26f, 36f)) }
                if (eye > 0.2f) {
                    drawOval(Ink, Offset(45f - 3f, -74f - 3f * eye), Size(6f, 6f * eye))
                } else {
                    drawPath(EYE_SHUT, Ink,
                        style = Stroke(1.8f, cap = StrokeCap.Round))
                }
                // the silent trumpet: coral sound arcs at the trunk tip
                if (mood == Mood.Trumpet || mood == Mood.Stampede) {
                    withTransform({ rotate(-60f, tip) }) {
                        for (i in 0 until 3) {
                            val r = 6f + i * 7f + (t * 24f % 7f)
                            drawArc(CoralNote, -45f, 90f, false, Offset(tip.x - r, tip.y - r), Size(2f * r, 2f * r),
                                alpha = 1f - i * 0.28f, style = Stroke(3f, cap = StrokeCap.Round))
                        }
                    }
                }
            }
        }
    }

    /** Draws the trunk, swinging around its base at the face; returns the tip. */
    private fun DrawScope.drawTrunk(sniff: Float): Offset {
        val v = FloatArray(10) { lerp(TRUNK_DOWN[it], HIGH_AS_DOWN[it], trunkUp) }
        v[1] = lerp(TRUNK_DOWN[1], TRUNK_HIGH[1], trunkUp)
        for (i in 2 until 10 step 2) rot(v[i], v[i + 1], SWING * trunkUp).let { (x, y) -> v[i] = x; v[i + 1] = y }
        for (i in 0 until 10) v[i] = lerp(v[i], TRUNK_HUSH[i], shush)
        v[6] += sniff; v[8] += sniff * 1.6f; v[9] += abs(sniff) * 0.4f   // the tip sniffs for sounds
        val mid = Offset(v[0] + v[4], v[1] + v[5])
        val tip = Offset(mid.x + v[8], mid.y + v[9])
        drawPath(trunkPath.apply {
            reset()
            moveTo(v[0], v[1])
            quadraticTo(v[0] + v[2], v[1] + v[3], mid.x, mid.y)
            quadraticTo(mid.x + v[6], mid.y + v[7], tip.x, tip.y)
        }, Body, style = Stroke(9f, cap = StrokeCap.Round))
        return tip
    }

    private fun DrawScope.drawMouse(measurer: TextMeasurer) {
        val tiptoe = if (zone == Zone.Quiet && moving) 1.6f else 0f
        val stepBob = if (moving) abs(sin(stepPhase * PI.toFloat())) * (if (zone == Zone.Near) 1f else 0.6f) else 0f
        val humming = zone != Zone.Quiet
        val sway = if (zone == Zone.Near && !moving) sin(t * 4f) * 6f else 0f
        val sniffing = if (!moving && !humming && !inHole) sin(t * 18f) * 0.6f else 0f
        val upright = clamp01(sink / 0.3f) * 40f                      // in and out of the hole upright
        val drop = clamp01((sink - 0.3f) / 0.7f) * 38f
        val y = GROUND - h - tiptoe - stepBob + drop

        val shadowRx = 9f * (1f - sink) / (1f + h * 0.06f)
        drawOval(Color.Black, Offset(mx - shadowRx, GROUND - 1.8f), Size(shadowRx * 2f, 3.6f), alpha = 0.25f)
        val body: DrawScope.() -> Unit = {
            withTransform({
                translate(mx, y)
                scale(-face * 1.15f, 1.15f, Offset.Zero)
                rotate(sway + max(rear * 32f, upright), Offset(5f, 0f))
            }) {
                withTransform({ rotate(sin(t * 2.5f) * 10f, Offset(8f, -5f)) }) {
                    drawPath(MOUSE_TAIL, MouseTail,
                        style = Stroke(1.6f, cap = StrokeCap.Round))
                }
                val step = if (moving) sin(stepPhase * PI.toFloat()) * 1.2f else 0f
                val toe = if (tiptoe > 0f) 0.8f else 0f
                drawRoundRect(MouseFeet, Offset(-6f - rear * 2.5f, -2f - rear * 3f + step + toe), Size(3f, 2f), CornerRadius(1f))
                drawRoundRect(MouseFeet, Offset(3f, -2f - step + toe), Size(3f, 2f), CornerRadius(1f))
                drawOval(MouseFur, Offset(-9f, -12f), Size(18f, 12f))
                withTransform({ translate(sniffing, 0f) }) {
                    drawCircle(MouseFur, 5f, Offset(-8f, -9f))
                    withTransform({ rotate(if (freeze) 28f else 0f, Offset(-6f, -11f)) }) {
                        drawCircle(MouseFur, 3.4f, Offset(-6f, -14f))
                        drawCircle(MousePink, 1.9f, Offset(-6f, -14f))
                    }
                    drawCircle(MousePink, 1.3f + abs(sniffing) * 0.5f, Offset(-13f, -8.5f))
                    drawCircle(Ink, 1f, Offset(-10f, -10.5f))
                    if (paw > 0.01f) drawOval(MouseFeet, Offset(-14.7f, -8.7f), Size(4.4f, 3.4f), alpha = paw)
                }
            }
        }
        if (sink > 0.01f) clipPath(HOLE_CLIP) { body() } else body()

        val earX = EL_X + 18f
        val earY = 150f + (-76f + lie * 22f) * 0.9f
        notes.forEach { n ->
            val p = (t - n.born) / NOTE_LIFE
            val poofAge = if (n.poof > 0f) (t - n.poof) / 0.35f else 0f
            if (p >= 1f || poofAge >= 1f) return@forEach
            val nx = lerp(n.x0, earX, p)
            val ny = lerp(n.y0, earY, p) - sin(PI.toFloat() * p) * 22f
            val alpha = min(1f, p / 0.12f) * (if (p > 0.9f) (1f - p) / 0.1f else 1f) * (1f - poofAge)
            // black notes, coral above the limit
            drawSceneText(measurer, n.glyph, nx, ny, n.size * (1f + poofAge * 0.8f), n.color, alpha, bold = true)
        }
    }

    private fun DrawScope.drawBubble(measurer: TextMeasurer) {
        if (bubble < 0.01f) return
        withTransform({ translate(0f, (1f - bubble) * 6f) }) {
            drawRoundRect(BubbleColor, Offset(175f, 40f), Size(48f, 21f), CornerRadius(10f), alpha = bubble)
            drawPath(BUBBLE_TAIL, BubbleColor, alpha = bubble)
            drawSceneText(measurer, "Shhh!", 199f, 55f, 11f, BubbleText, bubble, bold = true)
        }
    }

    /** Text centred on [x], baseline at [y], [size] in scene units. */
    private fun DrawScope.drawSceneText(
        measurer: TextMeasurer, text: String, x: Float, y: Float, size: Float, color: Color, alpha: Float,
        bold: Boolean,
    ) {
        if (alpha <= 0.01f) return
        val key = if (bold) "b$text" else text
        val layout = texts.getOrPut(key) {
            measurer.measure(
                text,
                TextStyle(
                    fontSize = (TEXT_REF / (density * fontScale)).sp,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                ),
            )
        }
        val k = size / TEXT_REF
        val a = alpha.coerceIn(0f, 1f)
        withTransform({ translate(x, y); scale(k, k, Offset.Zero) }) {
            drawText(layout, color = color, topLeft = Offset(-layout.size.width / 2f, -layout.firstBaseline), alpha = a)
        }
    }

    private companion object {
        const val NOTE_LIFE = 2.4f
        const val TEXT_REF = 40f
    }
}
