package fr.m3ds.remote

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect

/** Unités souris par dp de doigt (essai) : la télé ajoute sa propre accélération. */
private const val CURSOR_SPEED = 2f

/**
 * Zone « Souris Bluetooth » (essai v0.2.1), commune aux thèmes sobres et Néon.
 * La souris n'existe que tant que cette zone est à l'écran et l'appli au premier plan.
 */
@Composable
internal fun MousePad(vm: RemoteViewModel) {
    val p = LocalPalette.current
    val mouse = vm.mouse
    LaunchedEffect(vm.hostBt) { mouse.aim(vm.hostBt) }
    LifecycleStartEffect(vm.hostBt == null) {
        // Adresse Bluetooth de la TV encore inconnue : on la cherche sur le réseau local tant que l'écran est ouvert.
        vm.searchHostBt(vm.hostBt == null)
        onStopOrDispose { vm.searchHostBt(false) }
    }
    LifecycleStartEffect(mouse) {
        mouse.aim(vm.hostBt)
        mouse.start()
        onStopOrDispose { mouse.stop() }
    }
    val shape = RoundedCornerShape(24.dp)
    val frame = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp).let {
        if (p.neon) it.neonBorder(p.accent, radius = 24.dp).clip(shape)
        else it.clip(shape).background(p.s1).border(1.dp, p.ln, shape)
    }
    if (mouse.state == MouseState.CONNECTED) {
        Box(frame.cursorPad(mouse), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Souris Bluetooth", color = p.tx, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Connectée à ${mouse.hostName}", color = p.accent, fontSize = 13.sp)
                Text("Essai : glisse pour déplacer le curseur", color = p.mu, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                CopyReport(mouse)
            }
        }
    } else {
        Box(frame, contentAlignment = Alignment.Center) { MouseSetup(mouse, if (mouse.target != null) vm.deviceName else mouse.hostName ?: vm.deviceName) }
    }
}

/** Glisser = curseur. Chaque mouvement est consommé pour que la page ne change pas. */
private fun Modifier.cursorPad(mouse: BtMouse): Modifier = pointerInput(mouse) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        mouse.resetMove()
        while (true) {
            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (!ch.pressed) break
            val d = ch.positionChange()
            if (d != Offset.Zero) {
                ch.consume()
                mouse.move(d.x / density * CURSOR_SPEED, d.y / density * CURSOR_SPEED)
            }
        }
    }
}

@Composable
private fun MouseSetup(mouse: BtMouse, tvName: String) {
    val p = LocalPalette.current
    val ctx = LocalContext.current

    val askVisible = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        // Le résultat est la durée de visibilité accordée, ou « annulé ».
        if (r.resultCode == Activity.RESULT_CANCELED) mouse.visibilityRefused() else mouse.beginPairing(r.resultCode)
    }
    fun makeVisible() {
        runCatching {
            askVisible.launch(
                Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, BtMouse.VISIBLE_SECONDS)
            )
        }.onFailure { mouse.visibilityRefused() }
    }
    // Action demandée avant la question d'autorisation : appairage direct ou téléphone visible.
    var direct by remember { mutableStateOf(true) }
    fun proceed() {
        if (direct && mouse.target != null) mouse.pairDirect(tvName) else makeVisible()
    }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (!BtMouse.missingPermissions(ctx)) {
            if (mouse.state == MouseState.NO_PERMISSION) mouse.retry()
            proceed()
        }
    }
    val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    fun pair(toTarget: Boolean) {
        direct = toTarget
        if (BtMouse.missingPermissions(ctx)) askPermissions.launch(BtMouse.permissions()) else proceed()
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Souris Bluetooth", color = p.tx, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        when (mouse.state) {
            MouseState.NO_PERMISSION -> {
                Info("Autorise « Appareils à proximité » pour utiliser la souris. Si Android ne pose plus la question : Paramètres du téléphone › Applis › M3DS Remote.")
                Button(onClick = { pair(true) }) { Text("Autoriser et appairer") }
            }
            MouseState.BT_OFF -> {
                Info("Le Bluetooth du téléphone est désactivé.")
                Button(onClick = {
                    runCatching { askBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                }) { Text("Activer le Bluetooth") }
            }
            MouseState.UNAVAILABLE -> {
                Info("La souris n'a pas pu démarrer : fonction absente de ce téléphone, ou déjà utilisée par une autre appli.")
                OutlinedButton(onClick = { mouse.retry() }) { Text("Réessayer") }
            }
            MouseState.OFF, MouseState.STARTING -> Info("Démarrage…")
            MouseState.CONNECTING -> {
                Info(if (mouse.pairing) "Connexion à la télé…" else "Connexion à $tvName…")
                if (mouse.pairing) TextButton(onClick = { mouse.cancelPairing() }) { Text("Annuler") }
            }
            MouseState.READY, MouseState.CONNECTED -> if (mouse.pairing) {
                PairingSteps(mouse, tvName)
            } else {
                mouse.message?.let { Info(it) }
                if (mouse.refused) Info("La télé a coupé la liaison. Touche « Appairer de nouveau ».")
                if (mouse.hasHost) {
                    Button(onClick = { mouse.reconnect() }) { Text("Reconnecter $tvName") }
                    TextButton(onClick = { pair(true) }) { Text("Appairer de nouveau") }
                } else if (mouse.target != null) {
                    Info("Allume « $tvName » (la TV choisie en Wi-Fi), puis accepte la demande sur la télé et sur le téléphone.")
                    Button(onClick = { pair(true) }) { Text("Appairer avec $tvName") }
                    TextButton(onClick = { pair(false) }) { Text("Autre méthode") }
                } else {
                    Info("Garde la télécommande du Player sous la main, puis appaire le téléphone.")
                    Button(onClick = { pair(false) }) { Text("Appairer la souris") }
                }
            }
        }
        CopyReport(mouse)
    }
}

@Composable
private fun PairingSteps(mouse: BtMouse, tvName: String) {
    val p = LocalPalette.current
    if (mouse.refused) {
        Text("La télé refuse la souris", color = p.tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Info(
            "1. Sur le Player : Paramètres › Télécommandes et accessoires › « ${mouse.phoneName()} ».\n" +
                "2. Si « Connecter » est proposé, choisis-le et garde cet écran ouvert.\n" +
                "3. Sinon, supprime cet appareil sur le Player, puis touche :"
        )
        OutlinedButton(onClick = { if (mouse.target != null) mouse.pairDirect(tvName) else mouse.cancelPairing() }) {
            Text("Recommencer l'association")
        }
        TextButton(onClick = { mouse.cancelPairing() }) { Text("Annuler") }
        return
    }
    if (mouse.direct) {
        Info(
            "Accepte la demande sur « $tvName » et sur le téléphone.\n" +
                "Rien sur la télé ? Ouvre Paramètres › Télécommandes et accessoires › Ajouter un accessoire, puis réessaie."
        )
        mouse.message?.let { Text(it, color = p.tx, fontSize = 13.sp, textAlign = TextAlign.Center) }
        OutlinedButton(onClick = { mouse.pairDirect(tvName) }) { Text("Réessayer") }
        TextButton(onClick = { mouse.cancelPairing() }) { Text("Annuler") }
        return
    }
    Info(
        "1. Sur le Player : Paramètres › Télécommandes et accessoires › Ajouter un accessoire.\n" +
            "2. Choisis « ${mouse.phoneName()} », puis accepte sur la télé et sur le téléphone."
    )
    mouse.message?.let { Text(it, color = p.tx, fontSize = 13.sp, textAlign = TextAlign.Center) }
    if (BtMouse.canScan) {
        Info("Le téléphone n'apparaît pas ? Laisse le Player sur cet écran et touche :")
        OutlinedButton(onClick = { if (mouse.scanning) mouse.stopScan() else mouse.startScan() }) {
            Text(if (mouse.scanning) "Recherche… (arrêter)" else "Chercher la télé depuis le téléphone")
        }
        mouse.found.forEach { h ->
            TextButton(onClick = { mouse.pairWith(h) }) {
                Text(
                    "${h.name} · …${h.suffix}" + when {
                        h.address == mouse.target -> " (ta TV)"
                        h.bonded -> " (déjà associé)"
                        else -> ""
                    }
                )
            }
        }
    }
    TextButton(onClick = { mouse.cancelPairing() }) { Text("Annuler") }
}

@Composable
private fun Info(text: String) {
    Text(
        text, color = LocalPalette.current.mu, fontSize = 13.sp, textAlign = TextAlign.Center,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/** Essai : copie le journal Bluetooth dans le presse-papiers, pour le coller dans la discussion. */
@Composable
private fun CopyReport(mouse: BtMouse) {
    val ctx = LocalContext.current
    TextButton(onClick = {
        ctx.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("Journal souris M3DS Remote", mouse.report()))
    }) { Text("Copier le journal d'essai", fontSize = 12.sp) }
}
