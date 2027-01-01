package fr.m3ds.remote

import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SobreKey(val label: String, val code: Int, val outlined: Boolean = false)

/** Télécommande en thème sobre (clair ou sombre, une couleur d'accent). */
@Composable
fun SobreRemoteScreen(vm: RemoteViewModel, onSettings: () -> Unit, onKeyboard: () -> Unit) {
    val p = LocalPalette.current
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    Column(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .systemBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        SobreTopBar(vm, onSettings)
        if (vm.state != ConnState.CONNECTED || vm.notice != null) {
            Spacer(Modifier.height(8.dp))
            SobreBanner(vm)
        }
        Spacer(Modifier.height(8.dp))
        when (vm.quickBar) {
            QuickBar.TUILES -> SobreTiles(vm)
            QuickBar.MULTIMEDIA -> SobreMediaRow(vm)
            QuickBar.AUCUN -> Unit
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            if (page == 0) {
                when (vm.navStyle) {
                    NavStyle.CROIX -> SobreDPad(vm)
                    NavStyle.PAVE -> SobreTouchPad(vm)
                    NavStyle.SOURIS -> MousePad(vm)
                }
            } else {
                SobreNumPad(vm)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(2) { i ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (i == pager.currentPage) 18.dp else 6.dp, 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (i == pager.currentPage) p.accent else p.ln)
                )
            }
        }
        SobreBottom(
            vm = vm,
            padShown = pager.currentPage == 0,
            onKeyboard = onKeyboard,
            onTogglePad = { scope.launch { pager.animateScrollToPage(1 - pager.currentPage) } },
        )
    }
}

@Composable
private fun SobreTopBar(vm: RemoteViewModel, onSettings: () -> Unit) {
    val p = LocalPalette.current
    val uri = LocalUriHandler.current
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        SobreIconButton(Icons.Filled.Tune, "Réglages", tint = p.tx, size = 44.dp, onClick = onSettings)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(vm.deviceName, color = p.tx, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dot = when (vm.state) {
                    ConnState.CONNECTED -> Color(0xFF2FA866)
                    ConnState.CONNECTING -> Color(0xFFE0A030)
                    else -> Color(0xFFD9534F)
                }
                Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(6.dp))
                val status = when (vm.state) {
                    ConnState.CONNECTED -> "Connecté"
                    ConnState.CONNECTING -> "Connexion…"
                    ConnState.NEED_PAIRING -> "À appairer"
                    else -> "Hors ligne"
                }
                Text("$status · M3DS Remote v${BuildConfig.VERSION_NAME}", color = p.mu, fontSize = 12.sp, maxLines = 1)
            }
        }
        SobreIconButton(Icons.Filled.LocalCafe, "Offrir un café à M3DS", tint = p.mu, size = 40.dp) {
            uri.openSafe(M3dsLinks.KOFI)
        }
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (vm.powerOn == false) p.s2 else p.accent)
                .pressable(repeat = false, shape = CircleShape) { vm.key(KeyEvent.KEYCODE_POWER) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.PowerSettingsNew, "Marche / veille",
                tint = if (vm.powerOn == false) p.mu else p.onAccent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SobreIconButton(icon: ImageVector, label: String, tint: Color, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).pressable(repeat = false, shape = CircleShape, onPress = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun SobreBanner(vm: RemoteViewModel) {
    val p = LocalPalette.current
    val text = vm.notice ?: vm.message ?: when (vm.state) {
        ConnState.CONNECTING -> "Connexion au Player…"
        ConnState.NEED_PAIRING -> "Appairage nécessaire avec la TV"
        else -> "Déconnecté"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.s1)
            .border(1.dp, p.ln, RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = p.tx, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (vm.notice != null) {
            TextButton(onClick = { vm.dismissNotice() }) { Text("OK") }
        } else if (vm.state != ConnState.CONNECTING) {
            if (vm.isPaired) TextButton(onClick = { vm.connect() }) { Text("Réessayer") }
            if (vm.state == ConnState.NEED_PAIRING || vm.state == ConnState.ERROR) {
                TextButton(onClick = { vm.startPairing() }) { Text("Appairer") }
            }
        }
    }
}

@Composable
private fun SobreTiles(vm: RemoteViewModel) {
    val p = LocalPalette.current
    if (vm.tiles.isEmpty()) {
        Text(
            "Aucune tuile : ajoute-les dans Réglages.",
            color = p.mu, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        )
        return
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(vm.tiles) { t ->
            val active = t.pkg != null && t.pkg == vm.currentApp
            val shape = RoundedCornerShape(19.dp)
            Box(
                Modifier
                    .height(38.dp)
                    .clip(shape)
                    .background(p.s1)
                    .border(if (active) BorderStroke(1.5.dp, p.accent) else BorderStroke(1.dp, p.ln), shape)
                    .pressable(repeat = false, shape = shape) { vm.openTile(t) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(t.name, color = p.tx, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SobreDPad(vm: RemoteViewModel) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d = minOf(maxWidth * 0.82f, maxHeight * 0.92f)
        Box(
            Modifier
                .size(d)
                .clip(CircleShape)
                .background(p.s1)
                .border(1.dp, p.ln, CircleShape)
        ) {
            val zone = d * 0.26f
            val edge = d * 0.03f
            SobreArrow(Icons.Filled.KeyboardArrowUp, "Haut", Modifier.align(Alignment.TopCenter).padding(top = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_UP)
            SobreArrow(Icons.Filled.KeyboardArrowDown, "Bas", Modifier.align(Alignment.BottomCenter).padding(bottom = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_DOWN)
            SobreArrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Gauche", Modifier.align(Alignment.CenterStart).padding(start = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_LEFT)
            SobreArrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Droite", Modifier.align(Alignment.CenterEnd).padding(end = edge).size(zone), vm, KeyEvent.KEYCODE_DPAD_RIGHT)
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(d * 0.38f)
                    .clip(CircleShape)
                    .background(p.accent)
                    .pressable(repeat = false, shape = CircleShape) { vm.key(KeyEvent.KEYCODE_DPAD_CENTER) },
                contentAlignment = Alignment.Center,
            ) {
                Text("OK", color = p.onAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SobreArrow(icon: ImageVector, label: String, modifier: Modifier, vm: RemoteViewModel, keyCode: Int) {
    val p = LocalPalette.current
    Box(modifier.arrowKey(vm, keyCode, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = p.tx, modifier = Modifier.size(38.dp))
    }
}

/** Pavé tactile par balayage (v0.1.9). */
@Composable
private fun SobreTouchPad(vm: RemoteViewModel) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .clip(shape)
            .background(p.s1)
            .border(1.dp, p.ln, shape)
            .swipePad(vm),
    ) {
        val hint = p.mu.copy(alpha = 0.5f)
        Icon(Icons.Filled.KeyboardArrowUp, null, tint = hint, modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(28.dp))
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = hint, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).size(28.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = hint, modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(28.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = hint, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(28.dp))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Pavé tactile", color = p.tx, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Glisse pour te déplacer · touche pour OK", color = p.mu, fontSize = 12.sp)
        }
    }
}

/** Bandeau « Boutons multimédias » (v0.1.9). */
@Composable
private fun SobreMediaRow(vm: RemoteViewModel) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MEDIA_KEYS.forEach { (icon, label, code) ->
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(p.s2)
                    .pressable(repeat = false, shape = CircleShape) { vm.key(code) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, label, tint = p.tx, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun SobreNumPad(vm: RemoteViewModel) {
    val p = LocalPalette.current
    val rows = listOf(
        listOf(SobreKey("1", KeyEvent.KEYCODE_1), SobreKey("2", KeyEvent.KEYCODE_2), SobreKey("3", KeyEvent.KEYCODE_3)),
        listOf(SobreKey("4", KeyEvent.KEYCODE_4), SobreKey("5", KeyEvent.KEYCODE_5), SobreKey("6", KeyEvent.KEYCODE_6)),
        listOf(SobreKey("7", KeyEvent.KEYCODE_7), SobreKey("8", KeyEvent.KEYCODE_8), SobreKey("9", KeyEvent.KEYCODE_9)),
        listOf(
            SobreKey("TV", BTN_TV, outlined = true),
            SobreKey("0", KeyEvent.KEYCODE_0),
            SobreKey("Menu", BTN_MENU, outlined = true),
        ),
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { k ->
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(if (k.outlined) Color.Transparent else p.s1)
                            .border(1.dp, if (k.outlined) p.ln else Color.Transparent, shape)
                            .pressable(repeat = false, shape = shape) { vm.padPress(k.code) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            k.label, color = p.tx, fontWeight = FontWeight.Medium,
                            fontSize = if (k.label.length > 1) 18.sp else 28.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SobreBottom(vm: RemoteViewModel, padShown: Boolean, onKeyboard: () -> Unit, onTogglePad: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(184.dp), verticalAlignment = Alignment.CenterVertically) {
        SobreRail(
            label = "VOL",
            value = vm.volumeLevel?.toString() ?: "",
            upIcon = Icons.Filled.Add,
            downIcon = Icons.Filled.Remove,
            onUp = { vm.key(KeyEvent.KEYCODE_VOLUME_UP) },
            onDown = { vm.key(KeyEvent.KEYCODE_VOLUME_DOWN) },
        )
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SobreRound(Icons.Filled.Keyboard, "Clavier", onKeyboard)
                SobreRound(Icons.Outlined.Home, "Accueil") { vm.key(KeyEvent.KEYCODE_HOME) }
                SobreRound(if (padShown) Icons.Filled.Dialpad else Icons.Filled.OpenWith, "Changer de pavé", onTogglePad)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SobreRound(
                    if (vm.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    "Sourdine",
                ) { vm.key(KeyEvent.KEYCODE_VOLUME_MUTE) }
                SobreRound(Icons.Filled.PlayArrow, "Lecture / pause") { vm.key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
                SobreRound(Icons.AutoMirrored.Filled.Undo, "Retour") { vm.key(KeyEvent.KEYCODE_BACK) }
            }
        }
        SobreRail(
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
private fun SobreRail(
    label: String,
    value: String,
    upIcon: ImageVector,
    downIcon: ImageVector,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier
            .width(64.dp)
            .fillMaxHeight()
            .clip(shape)
            .background(p.s1)
            .border(1.dp, p.ln, shape),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).pressable(repeat = true, onPress = onUp), contentAlignment = Alignment.Center) {
            Icon(upIcon, "$label +", tint = p.tx, modifier = Modifier.size(26.dp))
        }
        Text(label, color = p.mu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        if (value.isNotEmpty()) Text(value, color = p.tx, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().weight(1f).pressable(repeat = true, onPress = onDown), contentAlignment = Alignment.Center) {
            Icon(downIcon, "$label -", tint = p.tx, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun SobreRound(icon: ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(p.s2)
            .pressable(repeat = false, shape = CircleShape, onPress = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = p.tx, modifier = Modifier.size(22.dp))
    }
}

/**
 * Démarrage sobre : le logo M3DS apparaît en fondu (blanc sur sombre, noir sur clair).
 * Un toucher le passe. Sans animation si les animations d'Android sont coupées.
 */
@Composable
fun SobreIntro(onDone: () -> Unit) {
    val p = LocalPalette.current
    val done = rememberUpdatedState(onDone)
    val context = LocalContext.current
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val animScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        if (animScale == 0f) {
            fade.snapTo(1f)
            delay(700)
        } else {
            fade.animateTo(1f, tween(600))
            delay(500)
        }
        done.value()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .pointerInput(Unit) { detectTapGestures { done.value() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(fade.value)) {
            Image(
                painter = painterResource(if (p.dark) R.drawable.logo_blanc else R.drawable.logo_noir),
                contentDescription = "M3DS, modélisation et impression 3D",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(0.58f),
            )
            Spacer(Modifier.height(28.dp))
            Text("M3DS Remote", color = p.tx, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("v${BuildConfig.VERSION_NAME}", color = p.mu, fontSize = 13.sp)
        }
    }
}
