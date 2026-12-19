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
 * Pavé tactile par balayage : glisser le doigt envoie des flèches (une par pas),
 * toucher sans glisser = OK. Fonctionne sur toute TV Android, sans rien installer dessus.
 *
 * - Option « Pavé tactile : mode maintenu » désactivée (comportement v0.1.9) : garder le doigt posé
 *   après un glissement continue dans la même direction (appuis répétés).
 * - Option activée (v0.2.0) : quand le glissement continue dans une direction, la flèche reste
 *   enfoncée sur la télé (START_LONG) tant que le doigt avance ; elle est relâchée (END_LONG) dès que
 *   le doigt s'arrête, change de direction ou se lève. Petit glissement ou toucher = comme avant.
 */
@Composable
internal fun Modifier.swipePad(vm: RemoteViewModel): Modifier {
    val tick = rememberTick()
    val model by rememberUpdatedState(vm)
    return this.pointerInput(Unit) {
        val stepPx = 42.dp.toPx()
        val stillPx = 3.dp.toPx()
        val segmentPx = 10.dp.toPx()
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val holdMode = model.swipeHold
            val down = awaitFirstDown(requireUnconsumed = false)
            val downAt = SystemClock.uptimeMillis()
            var acc = Offset.Zero
            var moved = 0f
            var lastDir: Int? = null
            var lastStepAt = 0L
            var stillSince = downAt
            // Mode maintenu
            var held: Int? = null          // flèche actuellement enfoncée sur la télé
            var runDir: Int? = null        // direction des derniers pas
            var runCount = 0               // nombre de pas consécutifs dans runDir
            var pos = down.position        // position actuelle du doigt
            var anchor = down.position     // début du dernier segment de mouvement
            var anchorAt = downAt
            fun release() {
                val k = held ?: return
                held = null
                model.keyHoldEnd(k)
            }
            fun send(dir: Int) {
                lastDir = dir
                lastStepAt = SystemClock.uptimeMillis()
                if (!holdMode) {
                    tick()
                    model.key(dir)
                    return
                }
                if (held == dir) return // flèche déjà enfoncée : la télé avance toute seule
                runCount = if (runDir == dir) runCount + 1 else 1
                runDir = dir
                tick()
                if (runCount >= SWIPE_HOLD_AFTER_STEPS) {
                    held = dir
                    model.keyHoldStart(dir)
                } else {
                    model.key(dir)
                }
            }
            try {
                while (true) {
                    val waitShort = lastDir != null || held != null
                    val ev = if (waitShort) withTimeoutOrNull(40L) { awaitPointerEvent() } else awaitPointerEvent()
                    val now = SystemClock.uptimeMillis()
                    if (ev != null) {
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val d = ch.positionChange()
                        if (d != Offset.Zero) {
                            ch.consume()
                            moved += d.getDistance()
                            acc += d
                            pos += d
                            if (d.getDistance() > stillPx) stillSince = now
                        }
                        if (holdMode) {
                            val seg = pos - anchor
                            if (seg.getDistance() >= segmentPx) {
                                // Changement de direction : on relâche tout de suite, sans attendre un pas complet.
                                val h = held
                                if (h != null && leftDirection(h, seg)) {
                                    release()
                                    runDir = null
                                    runCount = 0
                                    acc = Offset.Zero
                                }
                                anchor = pos
                                anchorAt = now
                            }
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
                    if (holdMode) {
                        // Doigt arrêté : on relâche la flèche ; il faudra reglisser pour repartir.
                        if (held != null && now - anchorAt >= SWIPE_HOLD_RELEASE_MS) {
                            release()
                            runDir = null
                            runCount = 0
                            acc = Offset.Zero
                        }
                    } else {
                        // Doigt immobile après un glissement : on continue dans la même direction (v0.1.9).
                        val dir = lastDir
                        if (dir != null && now - stillSince >= SWIPE_REPEAT_AFTER_MS && now - lastStepAt >= SWIPE_REPEAT_EVERY_MS) {
                            send(dir)
                        }
                    }
                }
            } finally {
                // Doigt levé, geste annulé ou pavé retiré de l'écran : jamais de flèche bloquée.
                release()
            }
            if (lastDir == null && moved < slop && SystemClock.uptimeMillis() - downAt < TAP_MAX_MS) {
                tick()
                model.key(KeyEvent.KEYCODE_DPAD_CENTER)
            }
        }
    }
}

/**
 * Le segment de mouvement [seg] quitte-t-il la direction de la flèche enfoncée [key] ?
 * Oui s'il recule, ou s'il part franchement de côté (plus de 2 fois plus que vers l'avant) :
 * une diagonale légère ne relâche pas la flèche.
 */
private fun leftDirection(key: Int, seg: Offset): Boolean {
    val (along, cross) = when (key) {
        KeyEvent.KEYCODE_DPAD_RIGHT -> seg.x to abs(seg.y)
        KeyEvent.KEYCODE_DPAD_LEFT -> -seg.x to abs(seg.y)
        KeyEvent.KEYCODE_DPAD_DOWN -> seg.y to abs(seg.x)
        else -> -seg.y to abs(seg.x)
    }
    return along <= 0f || cross > 2f * along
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
private const val SWIPE_HOLD_AFTER_STEPS = 2
private const val SWIPE_HOLD_RELEASE_MS = 150L
