package fr.m3ds.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * v0.2.0 : test « Le téléphone peut-il servir de souris Bluetooth ? ».
 * Android 9+ propose le profil HID Device, mais certains fabricants le désactivent.
 * Le test enregistre brièvement M3DS Remote comme souris puis se désenregistre aussitôt :
 * rien n'est appairé, rien ne change sur la télé.
 */
enum class BtMouseStatus(val ok: Boolean, val title: String, val detail: String) {
    COMPATIBLE(true, "Compatible ✓", "Ton téléphone peut servir de souris Bluetooth. Pour l'essayer : Réglages › Disposition › Souris Bluetooth."),
    OLD_ANDROID(false, "Non compatible", "Il faut Android 9 ou plus récent pour la souris Bluetooth."),
    NO_BLUETOOTH(false, "Non compatible", "Cet appareil n'a pas de Bluetooth."),
    BT_OFF(false, "Bluetooth désactivé", "Active le Bluetooth du téléphone puis relance le test."),
    NO_PERMISSION(false, "Autorisation refusée", "Autorise « Appareils à proximité » pour M3DS Remote (Paramètres du téléphone › Applis) puis relance le test."),
    NOT_AVAILABLE(false, "Non compatible", "Le fabricant de ton téléphone a désactivé cette fonction, ou une autre appli l'utilise déjà (dans ce cas, ferme-la et relance le test)."),
}

object BtMouseCheck {

    /** Android 12+ : l'autorisation « Appareils à proximité » (BLUETOOTH_CONNECT) se demande à l'utilisateur. */
    fun needsPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED

    suspend fun run(ctx: Context): BtMouseStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return BtMouseStatus.OLD_ANDROID
        val app = ctx.applicationContext
        val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter ?: return BtMouseStatus.NO_BLUETOOTH
        if (needsPermission(app)) return BtMouseStatus.NO_PERMISSION
        val on = try {
            adapter.isEnabled
        } catch (_: SecurityException) {
            return BtMouseStatus.NO_PERMISSION
        }
        if (!on) return BtMouseStatus.BT_OFF
        return try {
            tryRegister(app, adapter)
        } catch (_: SecurityException) {
            BtMouseStatus.NO_PERMISSION
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private suspend fun tryRegister(ctx: Context, adapter: BluetoothAdapter): BtMouseStatus {
        val hid = withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine<BluetoothHidDevice?> { cont ->
                val listener = object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        if (cont.isActive) cont.resume(proxy as? BluetoothHidDevice)
                        else runCatching { adapter.closeProfileProxy(profile, proxy) } // test déjà abandonné
                    }

                    override fun onServiceDisconnected(profile: Int) {}
                }
                val asked = adapter.getProfileProxy(ctx, listener, BluetoothProfile.HID_DEVICE)
                if (!asked && cont.isActive) cont.resume(null)
            }
        } ?: return BtMouseStatus.NOT_AVAILABLE

        try {
            val registered = withTimeoutOrNull(4_000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    val callback = object : BluetoothHidDevice.Callback() {
                        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                            if (cont.isActive) cont.resume(registered)
                        }
                    }
                    val started = hid.registerApp(sdpSettings(), null, null, ctx.mainExecutor, callback)
                    if (!started && cont.isActive) cont.resume(false)
                }
            }
            return if (registered == true) BtMouseStatus.COMPATIBLE else BtMouseStatus.NOT_AVAILABLE
        } finally {
            runCatching { hid.unregisterApp() }
            runCatching { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid) }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    internal fun sdpSettings() = BluetoothHidDeviceAppSdpSettings(
        "M3DS Remote",
        "Souris M3DS Remote",
        "M3DS",
        BluetoothHidDevice.SUBCLASS1_MOUSE,
        MOUSE_REPORT_DESCRIPTOR,
    )

    /** Souris classique : 3 boutons, déplacement X/Y relatif, molette (rapport n° 1). */
    private val MOUSE_REPORT_DESCRIPTOR = byteArrayOf(
        0x05, 0x01,                     // Usage Page (Generic Desktop)
        0x09, 0x02,                     // Usage (Mouse)
        0xA1.toByte(), 0x01,            // Collection (Application)
        0x85.toByte(), 0x01,            //   Report ID (1)
        0x09, 0x01,                     //   Usage (Pointer)
        0xA1.toByte(), 0x00,            //   Collection (Physical)
        0x05, 0x09,                     //     Usage Page (Buttons)
        0x19, 0x01,                     //     Usage Minimum (1)
        0x29, 0x03,                     //     Usage Maximum (3)
        0x15, 0x00,                     //     Logical Minimum (0)
        0x25, 0x01,                     //     Logical Maximum (1)
        0x95.toByte(), 0x03,            //     Report Count (3)
        0x75, 0x01,                     //     Report Size (1)
        0x81.toByte(), 0x02,            //     Input (Data, Variable, Absolute)
        0x95.toByte(), 0x01,            //     Report Count (1)
        0x75, 0x05,                     //     Report Size (5)
        0x81.toByte(), 0x03,            //     Input (Constant) : bourrage
        0x05, 0x01,                     //     Usage Page (Generic Desktop)
        0x09, 0x30,                     //     Usage (X)
        0x09, 0x31,                     //     Usage (Y)
        0x09, 0x38,                     //     Usage (Wheel)
        0x15, 0x81.toByte(),            //     Logical Minimum (-127)
        0x25, 0x7F,                     //     Logical Maximum (127)
        0x75, 0x08,                     //     Report Size (8)
        0x95.toByte(), 0x03,            //     Report Count (3)
        0x81.toByte(), 0x06,            //     Input (Data, Variable, Relative)
        0xC0.toByte(),                  //   End Collection
        0xC0.toByte(),                  // End Collection
    )
}

/** Rubrique À propos : bouton « Tester la souris Bluetooth » et résultat. */
@Composable
internal fun BtMouseTestSection() {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<BtMouseStatus?>(null) }

    fun startTest() {
        testing = true
        result = null
        scope.launch {
            result = BtMouseCheck.run(ctx)
            testing = false
        }
    }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startTest()
        } else {
            result = BtMouseStatus.NO_PERMISSION
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Text("Souris Bluetooth (test)", color = p.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            "Vérifie si ton téléphone peut servir de souris Bluetooth pour la télé (vrai curseur). Rien n'est appairé ni modifié.",
            color = p.mu, fontSize = 13.sp,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                if (!testing) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && BtMouseCheck.needsPermission(ctx)) {
                        askPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        startTest()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (testing) "Test en cours…" else "Tester la souris Bluetooth") }
        result?.let { r ->
            Spacer(Modifier.height(6.dp))
            Text(r.title, color = if (r.ok) p.accent else p.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(r.detail, color = p.mu, fontSize = 13.sp)
            Text(
                "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                color = p.mu, fontSize = 12.sp,
            )
        }
    }
}
