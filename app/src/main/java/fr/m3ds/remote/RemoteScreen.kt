package fr.m3ds.remote

import android.graphics.RectF
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalContext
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
    // v0.1.9 : écran du téléphone toujours allumé si l'option est activée.
    // v0.2.1 : et pendant l'utilisation de la souris, qu'Android coupe dès que l'écran s'éteint.
    val awake = vm.keepScreenOn || vm.mouse.keepAwake
    DisposableEffect(view, awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }
    CompositionLocalProvider(LocalHapticsOn provides vm.hapticOn) {
        RemoteAppContent(vm)
    }
}

@Composable
private fun RemoteAppContent(vm: RemoteViewModel) {
    val p = LocalPalette.current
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
        if (vm.state != ConnState.CONNECTED || vm.notice != null) {
            Spacer(Modifier.height(8.dp))
            StatusBanner(vm)
        }
        Spacer(Modifier.height(10.dp))
        when (vm.quickBar) {
            QuickBar.TUILES -> TileRow(vm)
            QuickBar.MULTIMEDIA -> MediaRow(vm)
            QuickBar.AUCUN -> Unit
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            if (page == 0) {
                when (vm.navStyle) {
                    NavStyle.CROIX -> DPad(vm)
                    NavStyle.PAVE -> TouchPad(vm)
                    NavStyle.SOURIS -> MousePad(vm)
                }
            } else {
                NumPad(vm)
            }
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
    val text = vm.notice ?: vm.message ?: when (vm.state) {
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
        if (vm.notice != null) {
            TextButton(onClick = { vm.dismissNotice() }) { Text("OK") }
        } else if (vm.state != ConnState.CONNECTING) {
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
                    .pressable(repeat = false, shape = RoundedCornerShape(8.dp)) { vm.openTile(t) }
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
            ArrowZone(Icons.Filled.KeyboardArrowUp, "Haut", Modifier.align(Alignment.TopCenter).padding(top = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_UP)
            ArrowZone(Icons.Filled.KeyboardArrowDown, "Bas", Modifier.align(Alignment.BottomCenter).padding(bottom = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_DOWN)
            ArrowZone(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Gauche", Modifier.align(Alignment.CenterStart).padding(start = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_LEFT)
            ArrowZone(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Droite", Modifier.align(Alignment.CenterEnd).padding(end = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_RIGHT)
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
private fun ArrowZone(icon: ImageVector, label: String, modifier: Modifier, vm: RemoteViewModel, keyCode: Int) {
    Box(modifier.arrowKey(vm, keyCode, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Cyan, modifier = Modifier.size(42.dp))
    }
}

// ---------- pavé tactile par balayage (v0.1.9) ----------

@Composable
private fun TouchPad(vm: RemoteViewModel) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 12.dp)
            .neonBorder(Cyan, radius = 24.dp, stroke = 1.5.dp, glow = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .swipePad(vm),
    ) {
        Icon(Icons.Filled.KeyboardArrowUp, null, tint = Cyan.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(30.dp))
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Cyan.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).size(30.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Cyan.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(30.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Cyan.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(30.dp))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("PAVÉ TACTILE", color = Pink, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, style = glowText(Pink))
            Spacer(Modifier.height(6.dp))
            Text("Glisse pour te déplacer · touche pour OK", color = Muted, fontSize = 12.sp)
        }
    }
}

// ---------- boutons multimédias (v0.1.9) ----------

@Composable
private fun MediaRow(vm: RemoteViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MEDIA_KEYS.forEach { (icon, label, code) ->
            NeonCircle(icon, label, color = Cyan, size = 44.dp, glow = 5.dp) { vm.key(code) }
        }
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
            PadKey("TV", BTN_TV, alt = true),
            PadKey("0", KeyEvent.KEYCODE_0),
            PadKey("Menu", BTN_MENU, alt = true),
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
                            .pressable(repeat = false, shape = RoundedCornerShape(14.dp)) { vm.padPress(k.code) },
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
    val tick = rememberTick()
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
                                tick()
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
                        tick()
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
                Text("Sélectionne d'abord le champ de saisie sur la télé avec OK, puis écris ici.", fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (vm.keyTyping) "Mode touches : lettres sans accents (é → e), en minuscules."
                    else "Mode direct : le texte s'écrit tel quel, accents compris.",
                    fontSize = 12.sp, color = LocalPalette.current.mu,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        val old = text
                        text = it
                        vm.typeText(old, it)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        vm.key(KeyEvent.KEYCODE_ENTER)
                        onClose()
                    }),
                )
                if (vm.imeDirect) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Forcer le mode touches", fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Switch(checked = vm.forceKeyMode, onCheckedChange = { vm.chooseForceKeyMode(it) })
                    }
                }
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

// ---------- réglages (v0.1.9 : page d'accueil + rubriques) ----------

private enum class SettingsPage(val title: String) {
    HOME("Réglages"),
    DISPOSITION("Disposition"),
    COMPORTEMENT("Comportement"),
    BOUTONS("Boutons TV et Menu"),
    APPLIS("Applis et tuiles"),
    TV("Télévision"),
    APPARENCE("Apparence"),
    A_PROPOS("À propos"),
}

@Composable
private fun SettingsScreen(vm: RemoteViewModel, onClose: () -> Unit) {
    val p = LocalPalette.current
    // Premier lancement (aucune TV) : on ouvre directement la rubrique Télévision.
    var page by rememberSaveable { mutableStateOf(if (vm.host.isBlank()) SettingsPage.TV else SettingsPage.HOME) }
    BackHandler(enabled = page != SettingsPage.HOME) { page = SettingsPage.HOME }
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(scroll)
            .padding(24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (page != SettingsPage.HOME) {
                IconButton(onClick = { page = SettingsPage.HOME }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour aux Réglages", tint = p.tx, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(
                page.title, color = if (p.neon) p.accent else p.tx,
                fontSize = if (page == SettingsPage.HOME) 30.sp else 24.sp, fontWeight = FontWeight.Black,
                style = p.glow(p.accent), modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, "Fermer", tint = p.tx, modifier = Modifier.size(30.dp))
            }
        }

        when (page) {
            SettingsPage.HOME -> SettingsHome(vm) { page = it }
            SettingsPage.DISPOSITION -> DispositionSettings(vm)
            SettingsPage.COMPORTEMENT -> BehaviorSettings(vm)
            SettingsPage.BOUTONS -> ButtonsSettings(vm)
            SettingsPage.APPLIS -> AppsSettings(vm)
            SettingsPage.TV -> TvSettings(vm, onClose)
            SettingsPage.APPARENCE -> AppearanceSettings(vm)
            SettingsPage.A_PROPOS -> AboutSettings(vm)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsHome(vm: RemoteViewModel, open: (SettingsPage) -> Unit) {
    val uri = LocalUriHandler.current
    SectionTitle("Télécommande")
    MenuRow(
        "Disposition",
        when (vm.navStyle) {
            NavStyle.CROIX -> "Croix directionnelle"
            NavStyle.PAVE -> "Pavé tactile"
            NavStyle.SOURIS -> "Souris Bluetooth"
        } + " · " + when (vm.quickBar) {
            QuickBar.TUILES -> "tuiles"
            QuickBar.MULTIMEDIA -> "boutons multimédias"
            QuickBar.AUCUN -> "sans accès rapide"
        },
    ) { open(SettingsPage.DISPOSITION) }
    MenuRow("Comportement", "Flèches et pavé maintenus, vibration, écran allumé") { open(SettingsPage.COMPORTEMENT) }
    MenuRow("Boutons TV et Menu", "TV : ${vm.tvAction.describe()}") { open(SettingsPage.BOUTONS) }
    MenuRow("Applis et tuiles", "${vm.tiles.size} tuile(s)" + if (vm.viaLauncher) " · via M3DS Launcher" else "") { open(SettingsPage.APPLIS) }
    MenuRow(
        "Télévision",
        when {
            vm.host.isBlank() -> "Aucune TV choisie"
            vm.isPaired -> "${vm.deviceName} · appairée"
            else -> "${vm.deviceName} · à appairer"
        },
    ) { open(SettingsPage.TV) }

    SectionTitle("Application")
    MenuRow("Apparence", "Thème ${vm.themeMode.label}" + if (vm.themeMode != ThemeMode.NEON) " · accent ${vm.accent.label}" else "") {
        open(SettingsPage.APPARENCE)
    }
    MenuRow("Offrir un café à M3DS", "Soutenir l'appli sur Ko-fi", icon = Icons.Filled.LocalCafe) { uri.openSafe(M3dsLinks.KOFI) }
    MenuRow("À propos", "M3DS Remote v${BuildConfig.VERSION_NAME}") { open(SettingsPage.A_PROPOS) }
}

/** Ligne de la page d'accueil des Réglages : titre, valeur actuelle, flèche (ou icône). */
@Composable
private fun MenuRow(title: String, subtitle: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(repeat = false, shape = RoundedCornerShape(10.dp), onPress = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.tx, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = p.mu, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            icon ?: Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
            tint = if (icon != null) p.accent2 else p.mu, modifier = Modifier.size(26.dp),
        )
    }
}

/** Carte à choix unique (rubrique Disposition). */
@Composable
private fun OptionCard(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .then(
                if (p.neon) Modifier.neonBorder(if (selected) p.accent else p.ln, radius = 14.dp, stroke = if (selected) 1.5.dp else 1.dp, glow = if (selected) 6.dp else 0.dp)
                else Modifier.clip(shape).background(p.s1).border(if (selected) 1.5.dp else 1.dp, if (selected) p.accent else p.ln, shape)
            )
            .pressable(repeat = false, shape = shape, onPress = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.tx, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(description, color = p.mu, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Text(if (selected) "●" else "○", color = if (selected) p.accent else p.mu, fontSize = 20.sp)
    }
}

/** Ligne avec interrupteur (rubrique Comportement, ouverture des applis). */
@Composable
private fun ToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.tx, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(description, color = p.mu, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DispositionSettings(vm: RemoteViewModel) {
    SectionTitle("Navigation")
    OptionCard(
        "Croix directionnelle",
        "Flèches et OK, comme sur la télécommande du Player.",
        vm.navStyle == NavStyle.CROIX,
    ) { vm.chooseNavStyle(NavStyle.CROIX) }
    OptionCard(
        "Pavé tactile",
        if (vm.swipeHold) "Glisse le doigt pour te déplacer, touche pour OK. Un long glissement garde la flèche enfoncée (curseur des navigateurs)."
        else "Glisse le doigt pour te déplacer, touche pour OK. Garde le doigt posé pour continuer dans la même direction.",
        vm.navStyle == NavStyle.PAVE,
    ) { vm.chooseNavStyle(NavStyle.PAVE) }
    if (BtMouse.isOffered(LocalContext.current)) {
        OptionCard(
            "Souris Bluetooth (essai)",
            "Le téléphone devient une vraie souris pour la télé. L'appairage se fait ensuite sur l'écran de la télécommande.",
            vm.navStyle == NavStyle.SOURIS,
        ) { vm.chooseNavStyle(NavStyle.SOURIS) }
    }

    SectionTitle("Accès rapide")
    OptionCard("Tuiles", "Tes raccourcis d'applis (Netflix, YouTube, OQEE…).", vm.quickBar == QuickBar.TUILES) {
        vm.chooseQuickBar(QuickBar.TUILES)
    }
    OptionCard("Boutons multimédias", "Précédent, retour rapide, lecture/pause, avance rapide, suivant.", vm.quickBar == QuickBar.MULTIMEDIA) {
        vm.chooseQuickBar(QuickBar.MULTIMEDIA)
    }
    OptionCard("Aucun", "La zone de navigation s'agrandit.", vm.quickBar == QuickBar.AUCUN) {
        vm.chooseQuickBar(QuickBar.AUCUN)
    }
    val p = LocalPalette.current
    Text(
        "Le pavé numérique reste accessible en glissant vers la gauche ou avec son bouton en bas de l'écran.",
        color = p.mu, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
    )
}

@Composable
private fun BehaviorSettings(vm: RemoteViewModel) {
    Spacer(Modifier.height(12.dp))
    ToggleRow(
        "Flèches maintenues",
        "Croix directionnelle : appui long sur une flèche = touche gardée enfoncée sur la télé, comme la vraie télécommande : le curseur des navigateurs accélère. Désactivé : appuis répétés.",
        vm.holdArrows,
    ) { vm.chooseHoldArrows(it) }
    ToggleRow(
        "Pavé tactile : mode maintenu",
        "Tant que ton doigt glisse dans une direction, la flèche reste enfoncée sur la télé (le curseur des navigateurs file) ; elle est relâchée quand le doigt s'arrête ou change de direction. Désactivé : une flèche par pas, doigt posé = appuis répétés.",
        vm.swipeHold,
    ) { vm.chooseSwipeHold(it) }
    ToggleRow("Retour haptique", "Une légère vibration à chaque appui.", vm.hapticOn) { vm.chooseHaptic(it) }
    ToggleRow(
        "Garder l'écran allumé",
        "L'écran du téléphone reste allumé tant que M3DS Remote est ouverte.",
        vm.keepScreenOn,
    ) { vm.chooseKeepScreenOn(it) }
}

@Composable
private fun ButtonsSettings(vm: RemoteViewModel) {
    val p = LocalPalette.current
    var editButton by remember { mutableStateOf<String?>(null) }
    Spacer(Modifier.height(12.dp))
    Text("Choisis ce que font ces deux boutons du pavé numérique : une touche, une appli ou un lien.", color = p.mu, fontSize = 13.sp)
    Spacer(Modifier.height(6.dp))
    listOf("TV" to vm.tvAction, "Menu" to vm.menuAction).forEach { (label, action) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Bouton $label", color = p.tx, fontSize = 16.sp)
                Text(action.describe(), color = p.mu, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { editButton = label }) {
                Icon(Icons.Filled.Edit, "Modifier le bouton $label", tint = p.accent)
            }
        }
    }
    editButton?.let { label ->
        ButtonActionDialog(
            vm = vm,
            label = label,
            current = if (label == "TV") vm.tvAction else vm.menuAction,
            onSave = {
                if (label == "TV") vm.chooseTvAction(it) else vm.chooseMenuAction(it)
                editButton = null
            },
            onClose = { editButton = null },
        )
    }
}

@Composable
private fun AppsSettings(vm: RemoteViewModel) {
    val p = LocalPalette.current
    var showAdd by remember { mutableStateOf(false) }
    var renameIndex by remember { mutableIntStateOf(-1) }

    SectionTitle("Ouverture des applis")
    ToggleRow(
        "Ouvrir les applis avec M3DS Launcher",
        "Pour les tuiles et les boutons réglés sur « Appli ». À activer si M3DS Launcher (v0.1.31 ou plus) " +
            "est installé, par exemple sur le Freebox Player Pop.",
        vm.viaLauncher,
    ) { vm.chooseViaLauncher(it) }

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
    if (vm.quickBar != QuickBar.TUILES) {
        Text(
            "Les tuiles sont masquées sur la télécommande : choisis « Tuiles » dans Disposition › Accès rapide pour les afficher.",
            color = p.mu, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
        )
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
private fun TvSettings(vm: RemoteViewModel, onClose: () -> Unit) {
    val p = LocalPalette.current
    var host by remember { mutableStateOf(vm.host) }
    var name by remember { mutableStateOf(vm.deviceName) }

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
}

@Composable
private fun AppearanceSettings(vm: RemoteViewModel) {
    val p = LocalPalette.current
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
}

@Composable
private fun AboutSettings(vm: RemoteViewModel) {
    val p = LocalPalette.current
    val uri = LocalUriHandler.current
    Spacer(Modifier.height(18.dp))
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
    Spacer(Modifier.height(18.dp))
    BtMouseTestSection()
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
private fun ButtonActionDialog(
    vm: RemoteViewModel,
    label: String,
    current: ButtonAction,
    onSave: (ButtonAction) -> Unit,
    onClose: () -> Unit,
) {
    val p = LocalPalette.current
    var type by remember { mutableStateOf(current.type) }
    var keyCode by remember { mutableIntStateOf(if (current.type == ActionType.KEY) current.value.toIntOrNull() ?: KeyChoices.ALL[0].second else KeyChoices.ALL[0].second) }
    var pkg by remember { mutableStateOf(if (current.type == ActionType.APP) current.value else "") }
    var link by remember { mutableStateOf(if (current.type == ActionType.LINK) current.value else "") }

    val result: ButtonAction? = when (type) {
        ActionType.KEY -> ButtonAction.key(keyCode)
        ActionType.APP -> pkg.trim().takeIf { it.isNotEmpty() && !it.contains("://") }?.let { ButtonAction(ActionType.APP, it) }
        ActionType.LINK -> link.trim().takeIf { it.contains("://") }?.let { ButtonAction(ActionType.LINK, it) }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Bouton $label") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.s2).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ActionType.entries.forEach { t ->
                        val sel = type == t
                        Box(
                            Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (sel) p.s1 else Color.Transparent)
                                .pressable(repeat = false, shape = RoundedCornerShape(9.dp)) { type = t },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(t.label, color = if (sel) p.tx else p.mu, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                when (type) {
                    ActionType.KEY -> {
                        KeyChoices.ALL.forEach { (name, code) ->
                            ActionChoice(name, keyCode == code) { keyCode = code }
                        }
                    }
                    ActionType.APP -> {
                        Text("Tes tuiles", color = p.mu, fontSize = 13.sp)
                        vm.tiles.filter { it.pkg != null }.forEach { t ->
                            ActionChoice("${t.name} (${t.pkg})", pkg == t.pkg) { pkg = t.pkg!! }
                        }
                        val now = vm.currentApp
                        if (now != null && vm.state == ConnState.CONNECTED) {
                            Spacer(Modifier.height(6.dp))
                            Text("Appli affichée sur la télé", color = p.mu, fontSize = 13.sp)
                            ActionChoice("${TilePresets.byPackage(now)?.name ?: guessName(now)} ($now)", pkg == now) { pkg = now }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = pkg, onValueChange = { pkg = it.trim() },
                            label = { Text("Identifiant de l'appli") },
                            placeholder = { Text(ButtonAction.OQEE) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    ActionType.LINK -> {
                        Text(
                            "Un lien que le Player sait ouvrir, par exemple celui d'un launcher qui le prend en charge.",
                            color = p.mu, fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = link, onValueChange = { link = it.trim() },
                            label = { Text("Lien") },
                            placeholder = { Text("m3dslauncher://options") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { result?.let { vm.runAction(it, force = true) } }, enabled = result != null) {
                    Text("Tester sur la télé")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { result?.let(onSave) }, enabled = result != null) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Annuler") } },
    )
}

@Composable
private fun ActionChoice(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) p.s2 else Color.Transparent)
            .pressable(repeat = false, shape = RoundedCornerShape(8.dp), onPress = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (selected) "●" else "○", color = if (selected) p.accent else p.mu, fontSize = 14.sp)
        Spacer(Modifier.width(10.dp))
        Text(text, color = p.tx, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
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
