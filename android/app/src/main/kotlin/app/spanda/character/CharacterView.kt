package app.spanda.character

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.spanda.core.character.Pose
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Blink and idle-variety timing. Advanced from the frame clock; drawing only reads it. */
private class Liveliness {
    private var nextBlink = 0L
    private var blinkEnd = 0L
    private var secondBlink = 0L
    private var nextAct = 0L
    private var actEnd = 0L
    var act: String? = null
        private set
    var blinking = false
        private set

    fun advance(now: Long, idleActs: List<String>) {
        if (nextBlink == 0L) {
            nextBlink = now + 2500
            nextAct = now + 7000
        }
        if (now >= nextBlink) {
            blinkEnd = now + BLINK_MS
            if (Random.nextFloat() < 0.1f) secondBlink = now + BLINK_MS * 2
            nextBlink = now + Random.nextLong(2500, 6000)
        }
        if (secondBlink != 0L && now >= secondBlink) {
            blinkEnd = now + BLINK_MS
            secondBlink = 0
        }
        blinking = now < blinkEnd
        if (now >= nextAct) {
            act = idleActs.random()
            actEnd = now + 2200
            nextAct = now + Random.nextLong(8000, 15000)
        }
        if (now >= actEnd) act = null
    }

    private companion object {
        const val BLINK_MS = 140L
    }
}

private val PANDA_IDLE = listOf("idle_look", "idle_munch", "idle_yawn")
private val SPIDER_IDLE = listOf("idle_look", "idle_dangle", "idle_spin_web", "idle_yawn")
private val BLINKABLE = setOf(Pose.IDLE, Pose.LISTENING, Pose.SPEAKING, Pose.WORKING, Pose.THINKING)

/**
 * Draws one character. The frame time is read only inside the draw block, so animation
 * redraws the canvas without recomposing anything.
 *
 * [playState] temporarily overrides the pose for touch reactions such as "giggle".
 */
@Composable
fun CharacterView(
    character: String,
    skin: String,
    pose: Pose,
    mouth: () -> String?,
    micLevel: () -> Float,
    animate: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    playState: String? = null,
) {
    val context = LocalContext.current
    val art = remember(character) { CharacterArt.load(context.applicationContext, character) }
    val life = remember(character) { Liveliness() }
    var time by remember { mutableLongStateOf(0L) }
    val currentPose by rememberUpdatedState(pose)

    LaunchedEffect(animate, character) {
        if (!animate) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                // Calm poses need only half the frame rate, which saves battery.
                val step = if (currentPose == Pose.IDLE || currentPose == Pose.SLEEPING) 32L else 15L
                if (now - last >= step) {
                    life.advance(now, if (character == "spider") SPIDER_IDLE else PANDA_IDLE)
                    last = now
                    time = now
                }
            }
        }
    }

    Canvas(modifier.semantics { contentDescription = description }) {
        val now = time
        val artSkin = art.skin(skin)
        val stateName = playState ?: if (pose == Pose.IDLE) life.act ?: pose.id else pose.id
        val frame = artSkin.states[stateName] ?: artSkin.states.getValue("idle")
        var layers = frame.layers

        if (playState == null && pose == Pose.SPEAKING) {
            mouth()?.let { shape ->
                artSkin.variants["mouth_$shape"]?.firstOrNull()?.let { replacement ->
                    layers = layers.map { if (it.name == "mouth") replacement else it }
                }
            }
        }
        if (playState == null && life.blinking && pose in BLINKABLE) {
            artSkin.variants["eyelid_closed"]?.let { lids ->
                val base = layers.filterNot { it.name.startsWith("eyelid_") }
                val after = base.indexOfLast { it.name.startsWith("pupil_") }
                if (after >= 0) layers = base.take(after + 1) + lids + base.drop(after + 1)
            }
        }

        val unit = size.minDimension / 96f
        scale(unit, unit, Offset.Zero) {
            drawCharacter(art, frame.dim, layers, pose, now, micLevel())
        }
    }
}

private fun wave(now: Long, periodMs: Int): Float = sin((now % periodMs) / periodMs.toFloat() * 2f * PI).toFloat()

private fun DrawScope.drawCharacter(
    art: CharacterArt,
    dim: Float,
    layers: List<ArtLayer>,
    pose: Pose,
    now: Long,
    level: Float,
) {
    val (body, effects) = layers.partition { !it.name.startsWith("effect_") }
    val breathPeriod = if (pose == Pose.SLEEPING) 5200 else 3200
    val breath = 1f + 0.022f * wave(now, breathPeriod)
    val jump = if (pose == Pose.HAPPY) -5f * abs(wave(now, 700)) else 0f
    val sway = if (pose == Pose.DANCING) 8f * wave(now, 900) else 0f
    val headBob = if (pose == Pose.SPEAKING) 1.2f * wave(now, 520) else 0f
    val twitching = now % 6400 < 260

    fun drawBody() {
        withTransform({
            translate(0f, jump)
            rotate(sway, Offset(48f, 84f))
            scale(1f, breath, Offset(48f, 90f))
        }) {
            for (layer in body) {
                val pivot = art.pivots[layer.name]
                var angle = 0f
                if (twitching && layer.name == "ear_left") angle = -9f * wave(now, 260)
                if (pivot != null && layer.name.startsWith("leg_") && pose != Pose.SLEEPING) {
                    val number = layer.name.substringAfter('_').substringBefore('_').toIntOrNull() ?: 0
                    val speed = if (pose == Pose.THINKING) 600 else 2600
                    angle = 2.5f * wave(now + number * 370L, speed)
                }
                val dy = if (layer.name in art.headGroup) headBob else 0f
                translate(0f, dy) {
                    if (angle != 0f && pivot != null) {
                        withTransform({ rotate(angle, Offset(pivot.first, pivot.second)) }) { drawLayer(layer) }
                    } else {
                        drawLayer(layer)
                    }
                }
            }
        }
    }

    if (dim < 1f) {
        // One transparent layer keeps overlapping parts from showing through each other.
        drawIntoCanvas { it.saveLayer(Rect(0f, 0f, 96f, 96f), Paint().apply { alpha = dim }) }
        drawBody()
        drawIntoCanvas { it.restore() }
    } else {
        drawBody()
    }

    for (layer in effects) {
        val pulse = when (layer.name) {
            "effect_sound_rings", "effect_web_rings" -> 0.94f + 0.12f * level
            "effect_sparkles", "effect_heart" -> 1f + 0.05f * wave(now, 600)
            else -> 1f
        }
        val drift = when (layer.name) {
            "effect_zzz" -> 2.5f * wave(now, 2600)
            "effect_music_notes" -> 2f * wave(now, 900)
            else -> 0f
        }
        withTransform({
            translate(0f, drift)
            scale(pulse, pulse, Offset(48f, 48f))
        }) { drawLayer(layer) }
    }
}

private fun DrawScope.drawLayer(layer: ArtLayer) {
    for (shape in layer.shapes) {
        shape.fill?.let { drawPath(shape.path, it, alpha = shape.alpha) }
        shape.stroke?.let {
            drawPath(
                shape.path,
                it,
                alpha = shape.alpha,
                style = Stroke(shape.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}
