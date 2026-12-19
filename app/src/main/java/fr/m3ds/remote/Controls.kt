package fr.m3ds.remote

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** Réglage « Retour haptique » (v0.1.9), fourni par RemoteApp. */
val LocalHapticsOn = compositionLocalOf { true }

/** Petite vibration, seulement si le retour haptique est activé. */
@Composable
internal fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    val on by rememberUpdatedState(LocalHapticsOn.current)
    return remember(haptic) { { if (on) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

/**
 * Flèche de la croix (v0.1.9) :
 * - option « Flèches maintenues » activée : appui court = une touche ; appui long = vraie touche
 *   maintenue (START_LONG puis END_LONG au relâchement), pour que le curseur des navigateurs accélère ;
 * - option désactivée : comportement d'avant (appuis répétés).
 */
@Composable
internal fun Modifier.arrowKey(vm: RemoteViewModel, keyCode: Int, shape: Shape): Modifier =
    if (vm.holdArrows) {
        holdable(
            shape = shape,
            onShort = { vm.key(keyCode) },
            onHoldStart = { vm.keyHoldStart(keyCode) },
            onHoldEnd = { vm.keyHoldEnd(keyCode) },
        )
    } else {
        pressable(repeat = true, shape = shape) { vm.key(keyCode) }
    }

/**
 * Appui court ou maintenu. onHoldEnd est toujours appelé après onHoldStart : au relâchement,
 * si le doigt glisse hors du bouton, ou si le bouton disparaît (changement de page, Réglages…).
 */
@Composable
internal fun Modifier.holdable(
    shape: Shape,
    onShort: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
): Modifier {
    val tick = rememberTick()
    val doShort by rememberUpdatedState(onShort)
    val doStart by rememberUpdatedState(onHoldStart)
    val doEnd by rememberUpdatedState(onHoldEnd)
    var pressed by remember { mutableStateOf(false) }
    val highlight = LocalPalette.current.accent.copy(alpha = 0.12f)
    return this
        .clip(shape)
        .background(if (pressed) highlight else Color.Transparent)
        .semantics { role = Role.Button }
        .pointerInput(Unit) {
            coroutineScope {
                awaitEachGesture {
                    awaitFirstDown()
                    pressed = true
                    var holding = false
                    val job = launch {
                        delay(HOLD_DELAY_MS)
                        holding = true
                        tick()
                        doStart()
                    }
                    try {
                        val up = waitForUpOrCancellation()
                        job.cancel()
                        if (!holding && up != null) {
                            tick()
                            doShort()
                        }
                    } finally {
                        job.cancel()
                        pressed = false
                        if (holding) doEnd()
                    }
                }
            }
        }
}

/**
 * Pavé tactile par balayage (v0.1.9) : glisser le doigt envoie des flèches (une par pas),
 * garder le doigt posé après un glissement continue dans la même direction,
 * toucher sans glisser = OK. Fonctionne sur toute TV Android, sans rien installer dessus.
 */
@Composable
internal fun Modifier.swipePad(vm: RemoteViewModel): Modifier {
    val tick = rememberTick()
    val model by rememberUpdatedState(vm)
    return this.pointerInput(Unit) {
        val stepPx = 42.dp.toPx()
        val stillPx = 3.dp.toPx()
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val downAt = SystemClock.uptimeMillis()
            var acc = Offset.Zero
            var moved = 0f
            var lastDir: Int? = null
            var lastStepAt = 0L
            var stillSince = downAt
            fun send(dir: Int) {
                tick()
                model.key(dir)
                lastDir = dir
                lastStepAt = SystemClock.uptimeMillis()
            }
            while (true) {
                val ev = if (lastDir != null) withTimeoutOrNull(40L) { awaitPointerEvent() } else awaitPointerEvent()
                val now = SystemClock.uptimeMillis()
                if (ev != null) {
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    val d = ch.positionChange()
                    if (d != Offset.Zero) {
                        ch.consume()
                        moved += d.getDistance()
                        acc += d
                        if (d.getDistance() > stillPx) stillSince = now
                    }
                    val ax = abs(acc.x)
                    val ay = abs(acc.y)
                    if (maxOf(ax, ay) >= stepPx) {
                        if (ax >= ay) {
                            send(if (acc.x > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
                            acc = Offset(acc.x - sign(acc.x) * stepPx, 0f)
                        } else {
                            send(if (acc.y > 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP)
                            acc = Offset(0f, acc.y - sign(acc.y) * stepPx)
                        }
                        stillSince = now
                    }
                }
                // Doigt immobile après un glissement : on continue dans la même direction.
                val dir = lastDir
                if (dir != null && now - stillSince >= SWIPE_REPEAT_AFTER_MS && now - lastStepAt >= SWIPE_REPEAT_EVERY_MS) {
                    send(dir)
                }
            }
            if (lastDir == null && moved < slop && SystemClock.uptimeMillis() - downAt < TAP_MAX_MS) {
                tick()
                model.key(KeyEvent.KEYCODE_DPAD_CENTER)
            }
        }
    }
}

/** Touches du bandeau « Boutons multimédias » (v0.1.9). */
internal val MEDIA_KEYS: List<Triple<ImageVector, String, Int>> = listOf(
    Triple(Icons.Filled.SkipPrevious, "Précédent", KeyEvent.KEYCODE_MEDIA_PREVIOUS),
    Triple(Icons.Filled.FastRewind, "Retour rapide", KeyEvent.KEYCODE_MEDIA_REWIND),
    Triple(Icons.Filled.PlayArrow, "Lecture / pause", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
    Triple(Icons.Filled.FastForward, "Avance rapide", KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
    Triple(Icons.Filled.SkipNext, "Suivant", KeyEvent.KEYCODE_MEDIA_NEXT),
)

private const val HOLD_DELAY_MS = 400L
private const val SWIPE_REPEAT_AFTER_MS = 350L
private const val SWIPE_REPEAT_EVERY_MS = 120L
private const val TAP_MAX_MS = 450L
