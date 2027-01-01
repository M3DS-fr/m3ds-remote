package fr.m3ds.remote

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.truncate

enum class MouseState { OFF, NO_PERMISSION, BT_OFF, UNAVAILABLE, STARTING, READY, CONNECTING, CONNECTED }

/** Appareil proposé pour l'appairage lancé depuis le téléphone. */
data class MouseHost(val address: String, val name: String, val bonded: Boolean) {
    /** Fin de l'adresse : distingue deux télés du même nom. */
    val suffix: String get() = address.takeLast(5)
}

object BtAddress {
    private val PATTERN = Regex("(?<![0-9A-Fa-f:])(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}(?![0-9A-Fa-f:])")

    /** Première adresse Bluetooth du texte ; null si absente ou factice (02:00:00:00:00:00, que des zéros…). */
    fun find(text: String): String? = PATTERN.findAll(text).map { it.value.uppercase(Locale.ROOT) }
        .firstOrNull { it != "02:00:00:00:00:00" && it != "00:00:00:00:00:00" && it != "FF:FF:FF:FF:FF:FF" }
}

/**
 * Souris Bluetooth (essai v0.2.1) : le téléphone se présente à la télé comme une souris.
 * Active seulement tant que l'écran « Souris Bluetooth » est affiché (start / stop) : Android coupe
 * de toute façon ce profil dès que l'appli n'est plus au premier plan.
 *
 * Deux façons d'appairer :
 * - depuis la télé : le téléphone est rendu visible et la télé l'ajoute ;
 * - depuis le téléphone (secours) : la télé reste sur son écran d'ajout, qui la rend visible.
 *
 * Toutes les fonctions s'appellent sur le thread principal.
 */
@SuppressLint("MissingPermission") // autorisations vérifiées dans start() ; SecurityException attrapée par safe()
class BtMouse(private val app: Application, private val scope: CoroutineScope) {

    private val prefs = app.getSharedPreferences("m3ds_remote", Context.MODE_PRIVATE)
    private val adapter: BluetoothAdapter? = app.getSystemService(BluetoothManager::class.java)?.adapter

    var state by mutableStateOf(MouseState.OFF)
        private set
    /** Télé associée (adresse mémorisée au premier branchement réussi). */
    var hostName by mutableStateOf(prefs.getString(KEY_NAME, null))
        private set
    private var hostAddress: String? = prefs.getString(KEY_ADDRESS, null)

    /** Adresse Bluetooth de la TV choisie en Wi-Fi, si elle est connue (voir aim). */
    var target by mutableStateOf<String?>(null)
        private set

    /** Une télé est mémorisée, et c'est bien celle qui est choisie en Wi-Fi. */
    val hasHost: Boolean get() = hostName != null && (target == null || target == hostAddress)

    /** Appairage en cours : on accepte une nouvelle télé. */
    var pairing by mutableStateOf(false)
        private set
    /** Appairage direct avec la TV choisie, sans liste. */
    var direct by mutableStateOf(false)
        private set
    var scanning by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    val found = mutableStateListOf<MouseHost>()

    /** Écran gardé allumé pendant l'appairage et l'utilisation. */
    val keepAwake: Boolean get() = state == MouseState.CONNECTED || (pairing && state != MouseState.OFF)

    private var active = false
    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var session = 0 // les réponses tardives d'une session précédente sont ignorées
    private var registerJob: Job? = null
    private var connectJob: Job? = null
    private var lostRegistrations = 0
    private var bondTarget: String? = null
    private var pairOnly: String? = null // appairage direct : seule cette télé est acceptée

    // ---------- journal de l'essai (copié par l'utilisateur, jamais envoyé) ----------

    private val log = ArrayDeque<String>()

    private fun note(text: String) {
        if (log.size >= 60) log.removeFirst()
        log.addLast(SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date()) + " " + text)
    }

    fun report(): String =
        "M3DS Remote ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n" +
            "État : $state\n" + log.joinToString("\n")

    // ---------- marche / arrêt ----------

    fun start() {
        if (active) return
        active = true
        lostRegistrations = 0
        ContextCompat.registerReceiver(
            app, receiver,
            IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            },
            ContextCompat.RECEIVER_EXPORTED, // diffusions réservées au système, émises par le service Bluetooth
        )
        open()
    }

    fun stop() {
        if (!active) return
        active = false
        pairing = false
        message = null
        stopScan()
        runCatching { app.unregisterReceiver(receiver) }
        close()
        state = MouseState.OFF
    }

    /** TV choisie en Wi-Fi. Si elle change pendant que l'écran est ouvert, on quitte l'ancienne. */
    fun aim(address: String?) {
        if (address == target) return
        target = address
        if (!active || address == null) return
        note("télé choisie en Wi-Fi : …${address.takeLast(5)}")
        val current = host?.address ?: hostAddress
        if (!pairing && current != null && current != address) retry()
    }

    /** Bouton « Réessayer », ou autorisation accordée. */
    fun retry() {
        if (!active) return
        close()
        lostRegistrations = 0
        open()
    }

    private fun open() {
        val a = adapter
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || a == null) {
            state = MouseState.UNAVAILABLE
            return
        }
        if (BtMouseCheck.needsPermission(app)) {
            state = MouseState.NO_PERMISSION
            return
        }
        if (!a.isEnabled) {
            state = MouseState.BT_OFF
            return
        }
        state = MouseState.STARTING
        register(a)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun register(a: BluetoothAdapter) {
        val mine = ++session
        val proxyFlow = MutableStateFlow<BluetoothHidDevice?>(null)
        val registered = MutableStateFlow(false)
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (mine == session) {
                    hid = proxy as? BluetoothHidDevice
                    proxyFlow.value = hid
                } else {
                    runCatching { a.closeProfileProxy(profile, proxy) }
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                if (mine == session) {
                    note("service souris arrêté par Android")
                    hid = null
                    host = null
                    registerJob?.cancel()
                    connectJob?.cancel()
                    if (active && state != MouseState.BT_OFF) state = MouseState.UNAVAILABLE
                }
            }
        }
        registerJob = scope.launch {
            a.getProfileProxy(app, listener, BluetoothProfile.HID_DEVICE)
            val h = withTimeoutOrNull(3_000L) { proxyFlow.first { it != null } }
            if (h == null) {
                note("profil souris absent")
                state = MouseState.UNAVAILABLE
                return@launch
            }
            // Juste après un arrêt, Android peut mettre un instant à libérer le profil : quelques essais.
            repeat(3) { attempt ->
                val cb = callback(mine, registered)
                val asked = safe { h.registerApp(BtMouseCheck.sdpSettings(), null, null, app.mainExecutor, cb) } == true
                if (asked && withTimeoutOrNull(2_500L) { registered.first { it } } == true) {
                    note("souris enregistrée (essai ${attempt + 1})")
                    onRegistered()
                    return@launch
                }
                note("enregistrement refusé (essai ${attempt + 1})")
                safe { h.unregisterApp() }
                delay(700)
            }
            state = MouseState.UNAVAILABLE
        }
    }

    private fun close() {
        session++
        registerJob?.cancel()
        connectJob?.cancel()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val h = hid ?: return
        hid = null
        // Bouton relâché avant de couper : jamais de clic bloqué sur la télé.
        host?.let { d -> safe { h.sendReport(d, REPORT_ID, ByteArray(4)) } }
        host = null
        safe { h.unregisterApp() }
        runCatching { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, h) }
    }

    private fun onRegistered() {
        state = MouseState.READY
        val saved = target ?: hostAddress ?: return
        if (pairing) return
        val bonded = safe { adapter?.bondedDevices }.orEmpty().firstOrNull { it.address == saved }
        if (bonded == null) {
            if (saved != hostAddress) return // autre télé choisie en Wi-Fi, jamais appairée : l'écran propose de le faire
            note("télé mémorisée, mais plus associée au téléphone")
            message = "La télé n'est plus associée au téléphone : relance l'appairage."
        } else {
            connect(bonded)
        }
    }

    // ---------- liaison avec la télé ----------

    @RequiresApi(Build.VERSION_CODES.P)
    private fun callback(mine: Int, registered: MutableStateFlow<Boolean>) = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, isRegistered: Boolean) {
            if (mine != session) return
            if (isRegistered) {
                registered.value = true
                return
            }
            // « false » pendant l'enregistrement = fin de la session précédente : l'essai suivant décide.
            if (!registered.value || registerJob?.isActive == true) return
            note("enregistrement retiré par Android")
            if (active && adapter?.isEnabled == true && lostRegistrations++ < 3) {
                close()
                open()
            } else {
                host = null
                state = MouseState.UNAVAILABLE
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, newState: Int) {
            if (mine != session) return
            val name = nameOf(device)
            when (newState) {
                BluetoothProfile.STATE_CONNECTING -> note("connexion à $name…")
                BluetoothProfile.STATE_CONNECTED -> {
                    note("connecté à $name")
                    val expected = if (pairing) pairOnly else target ?: hostAddress
                    if (expected != null && expected != device.address) {
                        // Un autre appareil déjà associé (PC…) : la souris est réservée à la télé choisie.
                        note("appareil refusé (autre que la télé choisie)")
                        safe { hid?.disconnect(device) }
                        return
                    }
                    connectJob?.cancel()
                    stopScan()
                    host = device
                    hostAddress = device.address
                    hostName = name
                    prefs.edit().putString(KEY_ADDRESS, device.address).putString(KEY_NAME, name).apply()
                    pairing = false
                    message = null
                    state = MouseState.CONNECTED
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    note("déconnecté de $name")
                    if (host != null && host != device) return
                    host = null
                    // Pendant les essais de connexion, c'est connectJob qui conclut.
                    if (connectJob?.isActive != true && hid != null) {
                        state = MouseState.READY
                        if (!pairing && hostAddress == device.address) message = "Souris déconnectée de la télé."
                    }
                }
            }
        }

        // Certaines télés demandent l'état de la souris avant de l'accepter : au repos.
        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            if (mine != session) return
            safe { hid?.replyReport(device, type, id, ByteArray(4)) }
        }
    }

    fun reconnect() {
        if (state != MouseState.READY) return
        message = null
        onRegistered()
    }

    private fun connect(device: BluetoothDevice) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        connectJob?.cancel()
        state = MouseState.CONNECTING
        connectJob = scope.launch {
            repeat(3) { attempt ->
                val asked = safe { hid?.connect(device) } == true
                note("demande de connexion ${attempt + 1} : ${if (asked) "envoyée" else "refusée"}")
                delay(6_000) // annulé par onConnectionStateChanged dès que la télé répond
            }
            state = MouseState.READY
            message = if (pairing) {
                "La télé n'a pas accepté la souris. Supprime l'association dans les réglages Bluetooth du téléphone et de la télé, puis réessaie."
            } else {
                "La télé n'a pas accepté la souris. Vérifie qu'elle est allumée, puis réessaie."
            }
        }
    }

    // ---------- appairage ----------

    /** Le téléphone est visible (demande faite par l'écran) : on attend la télé. */
    fun beginPairing(visibleSeconds: Int) {
        note("appairage : téléphone visible $visibleSeconds s")
        message = null
        pairOnly = null
        bondTarget = null
        direct = false
        pairing = true
        found.clear()
    }

    /** Appairage direct avec la TV choisie en Wi-Fi, sans passer par une liste. */
    fun pairDirect(name: String) {
        val address = target ?: return
        found.clear()
        pairing = true
        direct = true
        pairWith(MouseHost(address, name, false))
    }

    fun visibilityRefused() {
        note("visibilité refusée")
        message = "Le téléphone doit être visible pour que la télé le trouve."
    }

    fun cancelPairing() {
        pairing = false
        bondTarget = null
        pairOnly = null
        message = null
        connectJob?.cancel()
        if (state == MouseState.CONNECTING) state = MouseState.READY
        stopScan()
    }

    /** Nom sous lequel la télé voit le téléphone. */
    fun phoneName(): String = safe { adapter?.name } ?: Build.MODEL

    /** Secours : chercher la télé depuis le téléphone (Android 12 ou plus : pas besoin de la localisation). */
    fun startScan() {
        val a = adapter ?: return
        found.clear()
        safe { a.bondedDevices }.orEmpty().forEach { addFound(it) }
        scanning = safe { a.startDiscovery() } == true
        note("recherche de la télé : ${if (scanning) "lancée" else "refusée"}")
        if (!scanning) message = "La recherche Bluetooth n'a pas démarré. Réessaie dans un instant."
    }

    fun stopScan() {
        if (!scanning) return
        scanning = false
        safe { adapter?.cancelDiscovery() }
    }

    fun pairWith(choice: MouseHost) {
        val a = adapter ?: return
        stopScan()
        message = null
        val device = runCatching { a.getRemoteDevice(choice.address) }.getOrNull() ?: return
        if (safe { device.bondState } == BluetoothDevice.BOND_BONDED) {
            note("${choice.name} (…${choice.suffix}) déjà associé : connexion directe")
            connectWhenReady(device, 0)
            return
        }
        bondTarget = choice.address
        pairOnly = choice.address
        val asked = safe { device.createBond() } == true
        note("association avec ${choice.name} (…${choice.suffix}) : ${if (asked) "demandée" else "refusée"}")
        if (!asked) {
            bondTarget = null
            message = "Le téléphone n'a pas pu lancer l'association. Réessaie."
        }
    }

    private fun addFound(d: BluetoothDevice) {
        val name = safe { d.name }?.takeIf { it.isNotBlank() } ?: return
        if (found.any { it.address == d.address } || !mayBeTv(d)) return
        found.add(MouseHost(d.address, name, safe { d.bondState } == BluetoothDevice.BOND_BONDED))
    }

    /** Écarte les annonces Bluetooth LE (doublons d'un même Player, souris impossible) et ce qui n'est pas une télé. */
    private fun mayBeTv(d: BluetoothDevice): Boolean {
        if (d.address == target) return true
        if (safe { d.type } == BluetoothDevice.DEVICE_TYPE_LE) return false
        val c = safe { d.bluetoothClass } ?: return true
        return when (c.majorDeviceClass) {
            BluetoothClass.Device.Major.PHONE, BluetoothClass.Device.Major.PERIPHERAL, BluetoothClass.Device.Major.WEARABLE,
            BluetoothClass.Device.Major.HEALTH, BluetoothClass.Device.Major.TOY -> false
            else -> c.deviceClass != BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES &&
                c.deviceClass != BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!active) return
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                    BluetoothAdapter.STATE_ON -> if (state == MouseState.BT_OFF) open()
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> if (state != MouseState.BT_OFF) {
                        note("Bluetooth coupé")
                        scanning = false
                        pairing = false
                        close()
                        state = MouseState.BT_OFF
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> scanning = false
                BluetoothDevice.ACTION_FOUND -> deviceOf(intent)?.let { d ->
                    if (scanning) {
                        if (found.none { it.address == d.address }) {
                            note("trouvé : ${nameOf(d)} …${d.address.takeLast(5)} (type ${safe { d.type }}, classe ${safe { d.bluetoothClass }?.let(BluetoothClass::hashCode)?.toString(16)})")
                        }
                        addFound(d)
                    }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> deviceOf(intent)?.let { onBond(it, intent) }
            }
        }
    }

    private fun onBond(d: BluetoothDevice, intent: Intent) {
        if (!pairing) return
        val target = bondTarget
        if (target != null && target != d.address) return
        when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0)) {
            BluetoothDevice.BOND_BONDED -> {
                note("associé à ${nameOf(d)}")
                bondTarget = null
                // La télé se connecte souvent d'elle-même ; sinon le téléphone le demande.
                connectWhenReady(d, 2_000)
            }
            BluetoothDevice.BOND_NONE -> {
                note("association avec ${nameOf(d)} échouée ou annulée")
                bondTarget = null
                if (!direct) pairOnly = null
                message = "Association refusée ou annulée. Réessaie."
            }
        }
    }

    private fun connectWhenReady(d: BluetoothDevice, wait: Long) {
        connectJob?.cancel()
        connectJob = scope.launch {
            delay(wait)
            // L'enregistrement de la souris peut encore être en cours.
            repeat(40) { if (state == MouseState.STARTING) delay(250) }
            if (pairing && state == MouseState.READY) connect(d)
        }
    }

    @Suppress("DEPRECATION")
    private fun deviceOf(intent: Intent): BluetoothDevice? =
        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    private fun nameOf(d: BluetoothDevice): String = safe { d.name } ?: "télé"

    // ---------- curseur ----------

    private val sender = Executors.newSingleThreadExecutor()
    private val lock = Any()
    private var pendingX = 0f
    private var pendingY = 0f
    private var queued = false

    /** Déplace le curseur. Les mouvements rapprochés sont regroupés : la liaison ne prend jamais de retard. */
    fun move(dx: Float, dy: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val h = hid ?: return
        val d = host ?: return
        synchronized(lock) {
            pendingX += dx
            pendingY += dy
            if (queued) return
            queued = true
        }
        sender.execute { flush(h, d) }
    }

    /** Nouveau geste : on oublie le reste d'arrondi du précédent. */
    fun resetMove() = synchronized(lock) {
        pendingX = 0f
        pendingY = 0f
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun flush(h: BluetoothHidDevice, d: BluetoothDevice) {
        while (true) {
            val x: Int
            val y: Int
            synchronized(lock) {
                x = truncate(pendingX).toInt().coerceIn(-127, 127)
                y = truncate(pendingY).toInt().coerceIn(-127, 127)
                pendingX -= x
                pendingY -= y
                if (x == 0 && y == 0) {
                    queued = false
                    return
                }
            }
            if (safe { h.sendReport(d, REPORT_ID, byteArrayOf(0, x.toByte(), y.toByte(), 0)) } != true) {
                synchronized(lock) {
                    pendingX = 0f
                    pendingY = 0f
                    queued = false
                }
                return
            }
        }
    }

    fun release() {
        stop()
        sender.shutdown()
    }

    /** Appel Bluetooth protégé : autorisation retirée en cours de route ou service absent = null. */
    private inline fun <T> safe(block: () -> T): T? = try {
        block()
    } catch (e: SecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    companion object {
        private const val REPORT_ID = 1
        private const val KEY_ADDRESS = "bt_mouse_address"
        private const val KEY_NAME = "bt_mouse_name"
        const val VISIBLE_SECONDS = 300

        /** Android 9 ou plus et Bluetooth présent : sinon le choix « Souris Bluetooth » est masqué. */
        fun isOffered(ctx: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)

        /** Recherche depuis le téléphone : réservée à Android 12+, où elle ne demande pas la localisation. */
        val canScan: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        /** Autorisations « Appareils à proximité » (une seule question posée par Android 12+). */
        fun permissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_SCAN)
            } else {
                emptyArray()
            }

        fun missingPermissions(ctx: Context): Boolean =
            permissions().any { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }
}
