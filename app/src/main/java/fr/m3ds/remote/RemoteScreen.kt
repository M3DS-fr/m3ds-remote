package fr.m3ds.remote

import android.graphics.RectF
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ---------- couleurs Néon ----------

private val Bg = Color(0xFF07070B)
private val Cyan = Color(0xFF3EF2FF)
private val Pink = Color(0xFFFF3EA5)
private val Txt = Color(0xFFE9E9F2)
private val Muted = Color(0xFFA0A0B4)
private val Line = Color(0xFF2A2A3A)
private val Faint = Color(0xFF1A1A26)

private fun glowText(color: Color) = TextStyle(shadow = Shadow(color = color, offset = Offset.Zero, blurRadius = 18f))

/** Contour lumineux. radius = null : forme ronde (cercle ou pilule). */
internal fun Modifier.neonBorder(color: Color, radius: Dp? = null, stroke: Dp = 1.5.dp, glow: Dp = 8.dp): Modifier =
    drawBehind {
        val s = stroke.toPx()
        val half = s / 2f
        val r = radius?.toPx() ?: (minOf(size.width, size.height) / 2f)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = s
            this.color = color.toArgb()
            if (glow.value > 0f) setShadowLayer(glow.toPx(), 0f, 0f, color.copy(alpha = 0.85f).toArgb())
        }
        drawIntoCanvas { it.nativeCanvas.drawRoundRect(half, half, size.width - half, size.height - half, r, r, paint) }
    }

/** Ouvre un lien dans le navigateur sans planter si aucun navigateur n'est disponible. */
internal fun UriHandler.openSafe(url: String) {
    runCatching { openUri(url) }
}

private data class PadKey(val label: String, val code: Int, val alt: Boolean = false)

// ---------- écran principal ----------

@Composable
fun RemoteApp(vm: RemoteViewModel) {
    // Intro néon seulement à l'ouverture de l'appli (pas au retour depuis une autre appli).
    val p = LocalPalette.current
    // Icônes de la barre d'état lisibles en thème clair comme en sombre.
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !p.dark
            isAppearanceLightNavigationBars = !p.dark
        }
    }
    var showIntro by rememberSaveable { mutableStateOf(true) }
    if (showIntro) {
        if (p.neon) IntroScreen(onDone = { showIntro = false }) else SobreIntro(onDone = { showIntro = false })
        return
    }
    // Premier lancement : aucune TV choisie, on ouvre directement les Réglages.
    var showSettings by remember { mutableStateOf(vm.host.isBlank()) }
    var showKeyboard by remember { mutableStateOf(false) }
    BackHandler(enabled = showSettings) { showSettings = false }

    Surface(Modifier.fillMaxSize(), color = p.bg) {
        if (showSettings) {
            SettingsScreen(vm, onClose = { showSettings = false })
        } else if (p.neon) {
            RemoteScreen(vm, onSettings = { showSettings = true }, onKeyboard = { showKeyboard = true })
        } else {
            SobreRemoteScreen(vm, onSettings = { showSettings = true }, onKeyboard = { showKeyboard = true })
        }
    }
    if (showKeyboard) KeyboardDialog(vm, onClose = { showKeyboard = false })
    if (vm.pairingStep != PairingStep.IDLE) PairingDialog(vm)
}

@Composable
private fun RemoteScreen(vm: RemoteViewModel, onSettings: () -> Unit, onKeyboard: () -> Unit) {
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        TopBar(vm, onSettings)
        if (vm.state != ConnState.CONNECTED) {
            Spacer(Modifier.height(8.dp))
            StatusBanner(vm)
        }
        Spacer(Modifier.height(10.dp))
        TileRow(vm)
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            if (page == 0) DPad(vm) else NumPad(vm)
        }
        Dots(current = pager.currentPage, count = 2)
        Spacer(Modifier.height(8.dp))
        BottomControls(
            vm = vm,
            padShown = pager.currentPage == 0,
            onKeyboard = onKeyboard,
            onTogglePad = { scope.launch { pager.animateScrollToPage(1 - pager.currentPage) } },
        )
    }
}

@Composable
private fun TopBar(vm: RemoteViewModel, onSettings: () -> Unit) {
    val uri = LocalUriHandler.current
    Row(Modifier.fillMaxWidth().height(78.dp), verticalAlignment = Alignment.CenterVertically) {
        NeonCircle(Icons.Filled.Settings, "Réglages", color = Muted, border = Line, glow = 0.dp, size = 46.dp, onClick = onSettings)
        Spacer(Modifier.width(8.dp))
        NeonCircle(
            Icons.Filled.LocalCafe, "Offrir un café à M3DS",
            color = Pink.copy(alpha = 0.85f), border = Line, glow = 0.dp, size = 38.dp,
        ) { uri.openSafe(M3dsLinks.KOFI) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "M3DS",
                color = Pink, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp,
                style = glowText(Pink),
            )
            Text(
                vm.deviceName.uppercase(),
                color = Cyan, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp,
                style = glowText(Cyan), maxLines = 1,
            )
            val status = when (vm.state) {
                ConnState.CONNECTED -> "en ligne"
                ConnState.CONNECTING -> "connexion…"
                ConnState.NEED_PAIRING -> "à appairer"
                else -> "hors ligne"
            }
            Text("$status · v${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 12.sp, letterSpacing = 1.sp)
        }
        Spacer(Modifier.width(46.dp)) // équilibre avec Réglages + tasse à gauche
        NeonCircle(
            Icons.Filled.PowerSettingsNew, "Marche / veille",
            color = if (vm.powerOn == false) Muted else Pink,
            size = 46.dp, strong = true,
        ) { vm.key(KeyEvent.KEYCODE_POWER) }
    }
}

@Composable
private fun StatusBanner(vm: RemoteViewModel) {
    val text = vm.message ?: when (vm.state) {
        ConnState.CONNECTING -> "Connexion au Player…"
        ConnState.NEED_PAIRING -> "Appairage nécessaire avec le Player"
        else -> "Déconnecté"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .neonBorder(Pink, radius = 12.dp, stroke = 1.dp, glow = 4.dp)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Txt, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (vm.state != ConnState.CONNECTING) {
            if (vm.isPaired) TextButton(onClick = { vm.connect() }) { Text("Réessayer") }
            if (vm.state == ConnState.NEED_PAIRING || vm.state == ConnState.ERROR) {
                TextButton(onClick = { vm.startPairing() }) { Text("Appairer", color = Pink) }
            }
        }
    }
}

@Composable
private fun TileRow(vm: RemoteViewModel) {
    if (vm.tiles.isEmpty()) {
        Text(
            "Aucune tuile : ajoute-les dans Réglages.",
            color = Muted, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        )
        return
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(vm.tiles) { t ->
            val active = t.pkg != null && t.pkg == vm.currentApp
            Box(
                Modifier
                    .height(42.dp)
                    .widthIn(min = 78.dp)
                    .neonBorder(if (active) Cyan else Line, radius = 8.dp, stroke = 1.dp, glow = if (active) 8.dp else 0.dp)
                    .pressable(repeat = false, shape = RoundedCornerShape(8.dp)) { vm.launchApp(t.link) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(t.name, color = Txt, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

// ---------- pavé directionnel ----------

@Composable
private fun DPad(vm: RemoteViewModel) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d = minOf(maxWidth * 0.86f, maxHeight * 0.94f)
        Box(Modifier.size(d)) {
            Canvas(Modifier.fillMaxSize()) {
                val c = center
                val outer = size.minDimension / 2f
                drawCircle(Faint, radius = outer * 0.97f, style = Stroke(1.dp.toPx()))
                val ringR = outer * 0.84f
                val rect = RectF(c.x - ringR, c.y - ringR, c.x + ringR, c.y + ringR)
                val arc = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 2.dp.toPx()
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    color = Cyan.toArgb()
                    setShadowLayer(8.dp.toPx(), 0f, 0f, Cyan.copy(alpha = 0.85f).toArgb())
                }
                val okR = outer * 0.38f
                val ring = android.graphics.Paint(arc).apply {
                    color = Pink.toArgb()
                    setShadowLayer(10.dp.toPx(), 0f, 0f, Pink.copy(alpha = 0.85f).toArgb())
                }
                drawIntoCanvas { cv ->
                    listOf(-90f, 0f, 90f, 180f).forEach { a -> cv.nativeCanvas.drawArc(rect, a - 25f, 50f, false, arc) }
                    cv.nativeCanvas.drawCircle(c.x, c.y, okR, ring)
                }
                drawCircle(Pink.copy(alpha = 0.35f), radius = okR * 0.83f, style = Stroke(1.dp.toPx()))
            }
            val zone = d * 0.26f
            val edge = d * 0.04f
            ArrowZone(Icons.Filled.KeyboardArrowUp, "Haut", Modifier.align(Alignment.TopCenter).padding(top = edge).size(zone)) {
                vm.key(KeyEvent.KEYCODE_DPAD_UP)
            }
            ArrowZone(Icons.Filled.KeyboardArrowDown, "Bas", Modifier.align(Alignment.BottomCenter).padding(bottom = edge).size(zone)) {
                vm.key(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            ArrowZone(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Gauche", Modifier.align(Alignment.CenterStart).padding(start = edge).size(zone)) {
                vm.key(KeyEvent.KEYCODE_DPAD_LEFT)
            }
            ArrowZone(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Droite", Modifier.align(Alignment.CenterEnd).padding(end = edge).size(zone)) {
                vm.key(KeyEvent.KEYCODE_DPAD_RIGHT)
            }
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(d * 0.38f)
                    .pressable(repeat = false, shape = CircleShape) { vm.key(KeyEvent.KEYCODE_DPAD_CENTER) },
                contentAlignment = Alignment.Center,
            ) {
                Text("OK", color = Pink, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, style = glowText(Pink))
            }
        }
    }
}

@Composable
private fun ArrowZone(icon: ImageVector, label: String, modifier: Modifier, onPress: () -> Unit) {
    Box(modifier.pressable(repeat = true, shape = CircleShape, onPress = onPress), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Cyan, modifier = Modifier.size(42.dp))
    }
}

// ---------- pavé numérique ----------

@Composable
private fun NumPad(vm: RemoteViewModel) {
    val rows = listOf(
        listOf(PadKey("1", KeyEvent.KEYCODE_1), PadKey("2", KeyEvent.KEYCODE_2), PadKey("3", KeyEvent.KEYCODE_3)),
        listOf(PadKey("4", KeyEvent.KEYCODE_4), PadKey("5", KeyEvent.KEYCODE_5), PadKey("6", KeyEvent.KEYCODE_6)),
        listOf(PadKey("7", KeyEvent.KEYCODE_7), PadKey("8", KeyEvent.KEYCODE_8), PadKey("9", KeyEvent.KEYCODE_9)),
        listOf(
            PadKey("TV", KeyEvent.KEYCODE_TV, alt = true),
            PadKey("0", KeyEvent.KEYCODE_0),
            PadKey("Menu", KeyEvent.KEYCODE_MENU, alt = true),
        ),
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { k ->
                    val color = if (k.alt) Pink else Cyan
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .neonBorder(color, radius = 14.dp, stroke = 1.5.dp, glow = 6.dp)
                            .pressable(repeat = false, shape = RoundedCornerShape(14.dp)) { vm.key(k.code) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            k.label, color = color, fontWeight = FontWeight.Bold,
                            fontSize = if (k.label.length > 1) 20.sp else 30.sp, style = glowText(color),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Dots(current: Int, count: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            Box(
                Modifier
                    .padding(horizontal = 6.dp)
                    .size(if (i == current) 20.dp else 8.dp, 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i == current) Cyan else Line)
            )
        }
    }
}

// ---------- bas de la télécommande ----------

@Composable
private fun BottomControls(vm: RemoteViewModel, padShown: Boolean, onKeyboard: () -> Unit, onTogglePad: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Rail(
            label = "VOL",
            value = vm.volumeLevel?.toString() ?: "",
            upIcon = Icons.Filled.Add,
            downIcon = Icons.Filled.Remove,
            onUp = { vm.key(KeyEvent.KEYCODE_VOLUME_UP) },
            onDown = { vm.key(KeyEvent.KEYCODE_VOLUME_DOWN) },
        )
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                NeonCircle(Icons.Filled.Keyboard, "Clavier", onClick = onKeyboard)
                NeonCircle(Icons.Outlined.Home, "Accueil") { vm.key(KeyEvent.KEYCODE_HOME) }
                NeonCircle(if (padShown) Icons.Filled.Dialpad else Icons.Filled.OpenWith, "Changer de pavé", onClick = onTogglePad)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                NeonCircle(
                    if (vm.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    "Sourdine",
                ) { vm.key(KeyEvent.KEYCODE_VOLUME_MUTE) }
                NeonCircle(Icons.Filled.PlayArrow, "Lecture / pause") { vm.key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
                NeonCircle(Icons.AutoMirrored.Filled.Undo, "Retour") { vm.key(KeyEvent.KEYCODE_BACK) }
            }
        }
        Rail(
            label = "CH",
            value = "",
            upIcon = Icons.Filled.KeyboardArrowUp,
            downIcon = Icons.Filled.KeyboardArrowDown,
            onUp = { vm.key(KeyEvent.KEYCODE_CHANNEL_UP) },
            onDown = { vm.key(KeyEvent.KEYCODE_CHANNEL_DOWN) },
        )
    }
}

@Composable
private fun Rail(
    label: String,
    value: String,
    upIcon: ImageVector,
    downIcon: ImageVector,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    Column(
        Modifier
            .width(64.dp)
            .fillMaxHeight()
            .neonBorder(Pink, stroke = 1.5.dp, glow = 10.dp)
            .clip(RoundedCornerShape(32.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).pressable(repeat = true, onPress = onUp), contentAlignment = Alignment.Center) {
            Icon(upIcon, "$label +", tint = Pink, modifier = Modifier.size(30.dp))
        }
        Text(label, color = Pink, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, style = glowText(Pink))
        if (value.isNotEmpty()) Text(value, color = Txt, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Box(Modifier.fillMaxWidth().weight(1f).pressable(repeat = true, onPress = onDown), contentAlignment = Alignment.Center) {
            Icon(downIcon, "$label -", tint = Pink, modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
private fun NeonCircle(
    icon: ImageVector,
    label: String,
    color: Color = Cyan,
    border: Color = color,
    glow: Dp = 7.dp,
    size: Dp = 58.dp,
    strong: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .neonBorder(border, stroke = 1.5.dp, glow = if (strong) 11.dp else glow)
            .pressable(repeat = false, shape = CircleShape, onPress = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = color, modifier = Modifier.size(24.dp))
    }
}

/**
 * Appui avec vibration. L'action part au relâchement (pour ne pas déclencher
 * une touche quand on glisse entre les pavés) ; avec repeat = true, un appui
 * maintenu répète la touche.
 */
@Composable
internal fun Modifier.pressable(
    repeat: Boolean,
    shape: Shape = RectangleShape,
    onPress: () -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val action by rememberUpdatedState(onPress)
    var pressed by remember { mutableStateOf(false) }
    val highlight = LocalPalette.current.accent.copy(alpha = 0.12f)
    return this
        .clip(shape)
        .background(if (pressed) highlight else Color.Transparent)
        .semantics { role = Role.Button }
        .pointerInput(repeat) {
            coroutineScope {
                awaitEachGesture {
                    awaitFirstDown()
                    pressed = true
                    var fired = false
                    val job = if (repeat) {
                        launch {
                            delay(400)
                            while (isActive) {
                                fired = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                action()
                                delay(110)
                            }
                        }
                    } else {
                        null
                    }
                    val up = waitForUpOrCancellation()
                    job?.cancel()
                    pressed = false
                    if (up != null && !fired) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        action()
                    }
                }
            }
        }
}

// ---------- clavier ----------

@Composable
private fun KeyboardDialog(vm: RemoteViewModel, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Clavier") },
        text = {
            Column {
                Text("Sélectionne d'abord un champ de saisie sur la télé. Le texte s'écrit en direct.", fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        vm.sendText(it)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        vm.key(KeyEvent.KEYCODE_ENTER)
                        onClose()
                    }),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.key(KeyEvent.KEYCODE_ENTER)
                onClose()
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Fermer") } },
    )
    LaunchedEffect(Unit) {
        delay(200)
        runCatching { focus.requestFocus() }
    }
}

// ---------- appairage ----------

@Composable
private fun PairingDialog(vm: RemoteViewModel) {
    var code by remember { mutableStateOf("") }
    val step = vm.pairingStep
    AlertDialog(
        onDismissRequest = { vm.cancelPairing() },
        title = { Text("Appairage avec ${vm.deviceName}") },
        text = {
            Column {
                Text(vm.pairingMessage ?: "", fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                if (step == PairingStep.WAITING_CODE) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { v -> code = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6) },
                        singleLine = true,
                        label = { Text("Code affiché sur la télé") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { if (code.length == 6) vm.submitCode(code) }),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (step == PairingStep.WAITING_CODE) {
                TextButton(onClick = { vm.submitCode(code) }, enabled = code.length == 6) { Text("Valider") }
            }
        },
        dismissButton = { TextButton(onClick = { vm.cancelPairing() }) { Text("Annuler") } },
    )
}

// ---------- réglages ----------

@Composable
private fun SettingsScreen(vm: RemoteViewModel, onClose: () -> Unit) {
    val p = LocalPalette.current
    var host by remember { mutableStateOf(vm.host) }
    var name by remember { mutableStateOf(vm.deviceName) }
    var showAdd by remember { mutableStateOf(false) }
    var renameIndex by remember { mutableIntStateOf(-1) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Réglages", color = if (p.neon) p.accent else p.tx, fontSize = 30.sp, fontWeight = FontWeight.Black,
                style = p.glow(p.accent), modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, "Fermer", tint = p.tx, modifier = Modifier.size(30.dp))
            }
        }

        SectionTitle("Thème")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.s2).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ThemeMode.entries.forEach { m ->
                val sel = vm.themeMode == m
                Box(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (sel) p.s1 else Color.Transparent)
                        .pressable(repeat = false, shape = RoundedCornerShape(9.dp)) { vm.chooseTheme(m) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(m.label, color = if (sel) p.tx else p.mu, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        Text("Auto suit le mode clair ou sombre du téléphone.", color = p.mu, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        if (vm.themeMode != ThemeMode.NEON) {
            SectionTitle("Couleur d'accent")
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Accent.entries.forEach { a ->
                    val sel = vm.accent == a
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(46.dp)
                                .neonBorder(if (sel) p.tx else Color.Transparent, stroke = 2.5.dp, glow = 0.dp)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(a.color)
                                .pressable(repeat = false, shape = CircleShape) { vm.chooseAccent(a) },
                        )
                        Text(a.label, color = p.mu, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }

        DisposableEffect(Unit) {
            vm.startScan()
            onDispose { vm.stopScan() }
        }

        SectionTitle("TV")
        Text(
            if (vm.foundTvs.isEmpty()) "Recherche des TV Android sur le réseau…" else "TV trouvées : touche la tienne.",
            color = p.mu, fontSize = 13.sp,
        )
        Spacer(Modifier.height(6.dp))
        vm.foundTvs.forEach { tv ->
            val selected = tv.host == host
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .neonBorder(if (selected) p.accent else p.ln, radius = 10.dp, stroke = 1.dp, glow = if (selected && p.neon) 6.dp else 0.dp)
                    .pressable(repeat = false, shape = RoundedCornerShape(10.dp)) {
                        host = tv.host
                        if (name.isBlank() || name == vm.deviceName) name = tv.name
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tv.name, color = p.tx, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tv.host, color = p.mu, fontSize = 12.sp)
                }
                if (selected) Text("choisie", color = p.accent, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = host,
            onValueChange = { host = it.trim() },
            label = { Text("Adresse IP de la TV (si elle n'apparaît pas)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nom affiché") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                vm.saveSettings(host, name)
                onClose()
            },
            enabled = host.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Enregistrer") }

        SectionTitle("Tuiles")
        if (vm.tiles.isEmpty()) {
            Text("Aucune tuile pour l'instant.", color = p.mu, fontSize = 14.sp)
        }
        vm.tiles.forEachIndexed { i, t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.name, color = p.tx, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.pkg ?: t.link, color = p.mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val canUp = i > 0
                val canDown = i < vm.tiles.lastIndex
                IconButton(onClick = { vm.moveTile(i, -1) }, enabled = canUp) {
                    Icon(Icons.Filled.KeyboardArrowUp, "Monter", tint = if (canUp) p.tx else p.ln)
                }
                IconButton(onClick = { vm.moveTile(i, 1) }, enabled = canDown) {
                    Icon(Icons.Filled.KeyboardArrowDown, "Descendre", tint = if (canDown) p.tx else p.ln)
                }
                IconButton(onClick = { renameIndex = i }) {
                    Icon(Icons.Filled.Edit, "Renommer", tint = p.accent)
                }
                IconButton(onClick = { vm.removeTile(i) }) {
                    Icon(Icons.Filled.Delete, "Retirer", tint = p.accent2)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) { Text("Ajouter une tuile") }

        SectionTitle("Appairage")
        Text(
            when {
                vm.host.isBlank() -> "Choisis d'abord une TV ci-dessus, puis Enregistrer."
                vm.isPaired -> "Cette télécommande est appairée avec ${vm.host}."
                else -> "Pas encore appairée avec ${vm.host}."
            },
            color = p.tx, fontSize = 15.sp,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                onClose()
                vm.startPairing()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Appairer à nouveau") }
        TextButton(onClick = { vm.resetIdentity() }) {
            Text("Réinitialiser l'identité de la télécommande", color = p.accent2)
        }

        SectionTitle("À propos")
        val uri = LocalUriHandler.current
        Text(
            "M3DS",
            color = p.accent2, fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 8.sp,
            style = p.glow(p.accent2),
        )
        Text("M3DS Remote v${BuildConfig.VERSION_NAME}", color = p.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Une appli M3DS, gratuite et sans publicité.", color = p.mu, fontSize = 14.sp)
        Text("Si elle te rend service, tu peux m'offrir un café.", color = p.mu, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { uri.openSafe(M3dsLinks.KOFI) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = p.accent2, contentColor = p.onAccent),
        ) {
            Icon(Icons.Filled.LocalCafe, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Offrir un café à M3DS", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { uri.openSafe(M3dsLinks.LINKTREE) }, modifier = Modifier.fillMaxWidth()) { Text("M3DS sur Linktree") }
        OutlinedButton(onClick = { uri.openSafe(M3dsLinks.GITHUB) }, modifier = Modifier.fillMaxWidth()) { Text("Code source sur GitHub") }
        Spacer(Modifier.height(12.dp))
        Text("Protocole Android TV Remote v2 (ports 6466 et 6467)", color = p.mu, fontSize = 13.sp)
        vm.currentApp?.let { Text("Appli au premier plan : $it", color = p.mu, fontSize = 13.sp) }
    }

    if (showAdd) AddTileDialog(vm, onClose = { showAdd = false })
    if (renameIndex in vm.tiles.indices) {
        RenameTileDialog(
            current = vm.tiles[renameIndex].name,
            onSave = {
                vm.renameTile(renameIndex, it)
                renameIndex = -1
            },
            onClose = { renameIndex = -1 },
        )
    }
}

@Composable
private fun AddTileDialog(vm: RemoteViewModel, onClose: () -> Unit) {
    val p = LocalPalette.current
    var name by remember { mutableStateOf("") }
    var id by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ajouter une tuile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Applis connues", color = p.mu, fontSize = 13.sp)
                val missing = TilePresets.ALL.filter { p -> vm.tiles.none { it.link == p.link } }
                if (missing.isEmpty()) Text("Elles sont toutes déjà ajoutées.", fontSize = 13.sp)
                missing.forEach { p ->
                    TextButton(onClick = {
                        vm.addTile(p)
                        onClose()
                    }) { Text("+ ${p.name}") }
                }

                Spacer(Modifier.height(10.dp))
                Text("Appli affichée sur la télé", color = p.mu, fontSize = 13.sp)
                val pkg = vm.currentApp
                if (pkg != null && vm.state == ConnState.CONNECTED) {
                    TextButton(onClick = {
                        vm.addCurrentAppTile()
                        onClose()
                    }) { Text("+ ${TilePresets.byPackage(pkg)?.name ?: guessName(pkg)} ($pkg)") }
                } else {
                    Text(
                        "Ouvre l'appli sur la télé avec la télécommande, puis reviens ici.",
                        fontSize = 13.sp,
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text("À la main", color = p.mu, fontSize = 13.sp)
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nom") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = id, onValueChange = { id = it.trim() },
                    label = { Text("Identifiant ou lien") },
                    placeholder = { Text("com.exemple.appli") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    vm.addCustomTile(name, id)
                    onClose()
                },
                enabled = id.isNotBlank(),
            ) { Text("Ajouter") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Fermer") } },
    )
}

@Composable
private fun RenameTileDialog(current: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Renommer la tuile") },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Annuler") } },
    )
}

@Composable
private fun SectionTitle(title: String) {
    val p = LocalPalette.current
    Text(
        title,
        color = if (p.neon) p.accent2 else p.mu,
        fontSize = if (p.neon) 18.sp else 14.sp,
        fontWeight = if (p.neon) FontWeight.Bold else FontWeight.SemiBold,
        style = p.glow(p.accent2), modifier = Modifier.padding(top = 28.dp, bottom = 10.dp),
    )
}
