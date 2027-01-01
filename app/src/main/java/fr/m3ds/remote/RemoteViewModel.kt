package fr.m3ds.remote

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.m3ds.remote.protocol.Identity
import fr.m3ds.remote.protocol.PairingClient
import fr.m3ds.remote.protocol.RemoteClient
import fr.m3ds.remote.protocol.WrongCodeException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.net.Uri
import android.view.KeyEvent
import javax.net.ssl.SSLException

enum class ConnState { DISCONNECTED, CONNECTING, CONNECTED, NEED_PAIRING, ERROR }
enum class PairingStep { IDLE, STARTING, WAITING_CODE, CHECKING }

/** v0.1.9 : zone de navigation (croix directionnelle, pavé tactile par balayage ou, en v0.2.1, souris Bluetooth). */
enum class NavStyle { CROIX, PAVE, SOURIS }

/** v0.1.9 : bandeau d'accès rapide au-dessus de la navigation. */
enum class QuickBar { TUILES, MULTIMEDIA, AUCUN }

class RemoteViewModel(app: Application) : AndroidViewModel(app), RemoteClient.Listener {

    private val prefs = app.getSharedPreferences("m3ds_remote", Context.MODE_PRIVATE)
    private val identity = Identity(app)

    /** v0.2.1 : souris Bluetooth, active seulement quand sa zone est affichée. */
    val mouse = BtMouse(app, viewModelScope)

    init {
        // Reprise des versions 0.1.0 / 0.1.1 : l'IP et le nom étaient des valeurs par défaut non enregistrées.
        val legacyPaired = prefs.getString(KEY_PAIRED, null)
        if (!prefs.contains(KEY_HOST) && legacyPaired != null) {
            prefs.edit()
                .putString(KEY_HOST, legacyPaired)
                .putString(KEY_NAME, prefs.getString(KEY_NAME, null) ?: LEGACY_NAME)
                .apply()
        }
    }

    var host by mutableStateOf(prefs.getString(KEY_HOST, null) ?: prefs.getString(KEY_PAIRED, null) ?: "")
        private set
    var deviceName by mutableStateOf(
        prefs.getString(KEY_NAME, null) ?: if (prefs.contains(KEY_PAIRED)) LEGACY_NAME else DEFAULT_NAME
    )
        private set

    /** Apparence choisie dans les Réglages (v0.1.5). Par défaut : Auto, accent bleu. */
    var themeMode by mutableStateOf(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: ThemeMode.AUTO.name) }.getOrDefault(ThemeMode.AUTO)
    )
        private set
    var accent by mutableStateOf(
        runCatching { Accent.valueOf(prefs.getString(KEY_ACCENT, null) ?: Accent.BLEU.name) }.getOrDefault(Accent.BLEU)
    )
        private set

    fun chooseTheme(mode: ThemeMode) {
        themeMode = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun chooseAccent(value: Accent) {
        accent = value
        prefs.edit().putString(KEY_ACCENT, value.name).apply()
    }

    /** TV Android trouvées sur le réseau (détection automatique). */
    val foundTvs = mutableStateListOf<TvDiscovery.FoundTv>()
    var scanning by mutableStateOf(false)
        private set
    private val discovery = TvDiscovery(app) { list ->
        foundTvs.clear()
        foundTvs.addAll(list)
        learnBt(list)
    }
    var pairedHost by mutableStateOf(prefs.getString(KEY_PAIRED, null))
        private set
    var state by mutableStateOf(if (pairedHost == host) ConnState.DISCONNECTED else ConnState.NEED_PAIRING)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var powerOn by mutableStateOf<Boolean?>(null)
        private set
    var volumeLevel by mutableStateOf<Int?>(null)
        private set
    var muted by mutableStateOf(false)
        private set
    var currentApp by mutableStateOf<String?>(null)
        private set
    var pairingStep by mutableStateOf(PairingStep.IDLE)
        private set
    var pairingMessage by mutableStateOf<String?>(null)
        private set

    val isPaired: Boolean get() = pairedHost == host

    /** Tuiles de raccourcis, enregistrées dans le téléphone. */
    val tiles = mutableStateListOf<Tile>().apply { addAll(loadTiles()) }

    /** Boutons configurables TV et Menu (v0.1.6). */
    var tvAction by mutableStateOf(
        ButtonAction.decode(prefs.getString(KEY_BTN_TV, null))
            ?: if (tiles.any { it.pkg == ButtonAction.OQEE }) ButtonAction(ActionType.APP, ButtonAction.OQEE)
            else ButtonAction.key(KeyEvent.KEYCODE_TV)
    )
        private set
    var menuAction by mutableStateOf(
        ButtonAction.decode(prefs.getString(KEY_BTN_MENU, null)) ?: ButtonAction.key(KeyEvent.KEYCODE_INFO)
    )
        private set

    fun chooseTvAction(a: ButtonAction) {
        failedLinks.clear()
        tvAction = a
        prefs.edit().putString(KEY_BTN_TV, a.encode()).apply()
    }

    fun chooseMenuAction(a: ButtonAction) {
        failedLinks.clear()
        menuAction = a
        prefs.edit().putString(KEY_BTN_MENU, a.encode()).apply()
    }

    fun pressTv() = runAction(tvAction)
    fun pressMenu() = runAction(menuAction)

    /** force = bouton « Tester » : on réessaie même un lien qui a déjà échoué. */
    fun runAction(a: ButtonAction, force: Boolean = false) {
        when (a.type) {
            ActionType.KEY -> a.value.toIntOrNull()?.let { key(it) }
            ActionType.APP -> launchApp(appLink(a.value), force)
            ActionType.LINK -> launchApp(a.value, force)
        }
    }

    /** v0.1.7 : ouvrir les applis via M3DS Launcher (le Player Pop ne gère pas market://launch). */
    var viaLauncher by mutableStateOf(prefs.getBoolean(KEY_VIA_LAUNCHER, false))
        private set

    fun chooseViaLauncher(on: Boolean) {
        viaLauncher = on
        prefs.edit().putBoolean(KEY_VIA_LAUNCHER, on).apply()
        failedLinks.clear()
        notice = null
    }

    // ---------- disposition et comportement (v0.1.9) ----------

    var navStyle by mutableStateOf(
        runCatching { NavStyle.valueOf(prefs.getString(KEY_NAV, null) ?: NavStyle.CROIX.name) }.getOrDefault(NavStyle.CROIX)
    )
        private set
    var quickBar by mutableStateOf(
        runCatching { QuickBar.valueOf(prefs.getString(KEY_QUICK, null) ?: QuickBar.TUILES.name) }.getOrDefault(QuickBar.TUILES)
    )
        private set

    /** Vibration à l'appui des boutons (activée par défaut, comme avant). */
    var hapticOn by mutableStateOf(prefs.getBoolean(KEY_HAPTIC, true))
        private set

    /** Appui long sur les flèches = vraie touche maintenue (sinon appuis répétés comme avant). */
    var holdArrows by mutableStateOf(prefs.getBoolean(KEY_HOLD_ARROWS, true))
        private set

    /** v0.2.0 : pavé tactile, la flèche reste enfoncée tant que le doigt glisse (activé par défaut). */
    var swipeHold by mutableStateOf(prefs.getBoolean(KEY_SWIPE_HOLD, true))
        private set

    /** Écran du téléphone toujours allumé pendant l'utilisation (désactivé par défaut). */
    var keepScreenOn by mutableStateOf(prefs.getBoolean(KEY_SCREEN_ON, false))
        private set

    fun chooseNavStyle(v: NavStyle) {
        navStyle = v
        prefs.edit().putString(KEY_NAV, v.name).apply()
    }

    fun chooseQuickBar(v: QuickBar) {
        quickBar = v
        prefs.edit().putString(KEY_QUICK, v.name).apply()
    }

    fun chooseHaptic(on: Boolean) {
        hapticOn = on
        prefs.edit().putBoolean(KEY_HAPTIC, on).apply()
    }

    fun chooseHoldArrows(on: Boolean) {
        holdArrows = on
        prefs.edit().putBoolean(KEY_HOLD_ARROWS, on).apply()
    }

    fun chooseSwipeHold(on: Boolean) {
        swipeHold = on
        prefs.edit().putBoolean(KEY_SWIPE_HOLD, on).apply()
    }

    fun chooseKeepScreenOn(on: Boolean) {
        keepScreenOn = on
        prefs.edit().putBoolean(KEY_SCREEN_ON, on).apply()
    }

    fun appLink(pkg: String): String =
        if (viaLauncher) "m3dslauncher://open?pkg=${Uri.encode(pkg)}" else "market://launch?id=$pkg"

    fun openTile(t: Tile) = launchApp(t.pkg?.let { appLink(it) } ?: t.link)

    /** Message affiché même connecté (lien refusé par le Player), fermé par « OK ». */
    var notice by mutableStateOf<String?>(null)
        private set

    fun dismissNotice() {
        notice = null
    }

    private val failedLinks = mutableSetOf<String>()
    private var lastLink: String? = null
    private var lastLinkAt = 0L

    private fun failMessage(link: String): String = when {
        link.startsWith("market://") ->
            "Le Player n'a pas pu ouvrir cette appli. Avec M3DS Launcher, active « Ouvrir les applis avec M3DS Launcher » dans les Réglages."
        link.startsWith("m3dslauncher://") ->
            "Le Player n'a pas pu ouvrir ce lien : vérifie que M3DS Launcher est installé et à jour (v0.1.31 ou plus)."
        else -> "Le Player n'a pas pu ouvrir ce lien : $link. Vérifie-le dans les Réglages."
    }

    /** Appui sur Marche pendant que le Player était injoignable (veille) : on le rejoue à la reconnexion. */
    private var pendingPowerAt = 0L

    @Volatile private var client: RemoteClient? = null
    private var pairing: PairingClient? = null
    private var active = false
    private var reconnectJob: Job? = null

    // ---------- cycle de vie ----------

    fun onAppVisible() {
        active = true
        connect()
    }

    fun onAppHidden() {
        active = false
        reconnectJob?.cancel()
        closeClient()
        if (state != ConnState.NEED_PAIRING) state = ConnState.DISCONNECTED
    }

    fun connect() {
        if (state == ConnState.CONNECTING || state == ConnState.CONNECTED) return
        if (pairingStep != PairingStep.IDLE) return
        if (host.isBlank()) {
            state = ConnState.NEED_PAIRING
            message = "Aucune TV choisie : ouvre les Réglages pour la sélectionner."
            return
        }
        if (!isPaired) {
            state = ConnState.NEED_PAIRING
            message = "Appairage nécessaire avec le Player"
            return
        }
        reconnectJob?.cancel()
        state = ConnState.CONNECTING
        message = null
        val target = host
        viewModelScope.launch {
            try {
                val c = withContext(Dispatchers.IO) {
                    RemoteClient(target, identity, this@RemoteViewModel).also { it.connect() }
                }
                if (!active || target != host) {
                    c.close()
                    state = ConnState.DISCONNECTED
                    return@launch
                }
                client = c
                state = ConnState.CONNECTED
                message = null
                c.btAddress?.let { saveHostBt(it) }
                replayPendingPower(c)
            } catch (e: SSLException) {
                state = ConnState.NEED_PAIRING
                message = "Le Player ne reconnaît pas cette télécommande : relance l'appairage."
            } catch (e: Exception) {
                state = ConnState.ERROR
                message = if (pendingPowerAt != 0L)
                    "Player en veille ou injoignable : il s'allumera dès qu'il répond. Nouvel essai…"
                else
                    "Player injoignable (${e.message ?: e.javaClass.simpleName}). Nouvel essai…"
                scheduleReconnect()
            }
        }
    }

    private fun replayPendingPower(c: RemoteClient) {
        val at = pendingPowerAt
        pendingPowerAt = 0L
        if (at == 0L || System.currentTimeMillis() - at > POWER_PENDING_MS) return
        viewModelScope.launch {
            // Le Player annonce son état juste après la connexion : on ne l'éteint pas s'il est déjà allumé.
            delay(1_200)
            if (client === c && state == ConnState.CONNECTED && powerOn != true) c.sendKey(KeyEvent.KEYCODE_POWER)
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        if (!active) return
        reconnectJob = viewModelScope.launch {
            delay(3_000)
            if (active && (state == ConnState.ERROR || state == ConnState.DISCONNECTED)) connect()
        }
    }

    private fun closeClient() {
        client?.close()
        client = null
        imeDirect = false
    }

    // ---------- commandes ----------

    fun key(keyCode: Int) {
        val c = client
        if (c != null && state == ConnState.CONNECTED) {
            c.sendKey(keyCode)
            return
        }
        if (keyCode == KeyEvent.KEYCODE_POWER && isPaired) {
            pendingPowerAt = System.currentTimeMillis()
            powerOn = null
            message = "Player en veille ? Il s'allumera dès qu'il répond."
            if (state == ConnState.ERROR) {
                reconnectJob?.cancel()
                state = ConnState.DISCONNECTED
            }
        }
        connect()
    }

    /** Flèche maintenue : START_LONG maintenant, END_LONG au relâchement (keyHoldEnd). */
    private var heldKey: Int? = null
    private var heldClient: RemoteClient? = null

    fun keyHoldStart(keyCode: Int) {
        val c = client
        if (c != null && state == ConnState.CONNECTED) {
            c.sendKey(keyCode, RemoteClient.DIRECTION_START_LONG)
            heldKey = keyCode
            heldClient = c
        } else {
            connect()
        }
    }

    fun keyHoldEnd(keyCode: Int) {
        val c = heldClient
        if (heldKey == keyCode && c != null && c === client) c.sendKey(keyCode, RemoteClient.DIRECTION_END_LONG)
        if (heldKey == keyCode) {
            heldKey = null
            heldClient = null
        }
    }

    fun launchApp(link: String, force: Boolean = false) {
        if (!force && link in failedLinks) {
            // Ce lien a déjà fait couper la connexion : on ne le renvoie pas en boucle.
            notice = failMessage(link)
            return
        }
        val c = client
        if (c != null && state == ConnState.CONNECTED) {
            lastLink = link
            lastLinkAt = System.currentTimeMillis()
            c.launchApp(link)
        } else connect()
    }

    /** Ancienne méthode (texte direct), gardée pour les télés qui envoient les compteurs IME. */
    fun sendText(text: String) {
        client?.sendText(text)
    }

    // ---------- clavier (v0.2.1) ----------

    /** La télé a signalé un champ de saisie : le mode direct (avec accents) est possible. */
    var imeDirect by mutableStateOf(false)
        private set

    /** Réglage : toujours envoyer des touches, même si la télé propose le mode direct. */
    var forceKeyMode by mutableStateOf(prefs.getBoolean(KEY_FORCE_KEYS, false))
        private set

    fun chooseForceKeyMode(on: Boolean) {
        forceKeyMode = on
        prefs.edit().putBoolean(KEY_FORCE_KEYS, on).apply()
    }

    /** Mode utilisé par la fenêtre Clavier : touches si la télé n'a rien signalé (Player Pop) ou si c'est forcé. */
    val keyTyping: Boolean get() = forceKeyMode || !imeDirect

    /**
     * Le champ du téléphone est passé de [old] à [new].
     * Mode direct : on remplace tout le texte du champ de la télé (comme avant).
     * Mode touches : on efface ce qui a changé (touche Effacer) puis on tape les nouveaux caractères,
     * comme un clavier branché sur la télé. Accents remplacés par la lettre simple.
     */
    fun typeText(old: String, new: String) {
        val c = client
        if (c == null || state != ConnState.CONNECTED) {
            connect()
            return
        }
        if (!keyTyping) {
            c.sendText(new)
            return
        }
        val common = old.commonPrefixWith(new).length
        repeat(old.length - common) { c.sendKey(KeyEvent.KEYCODE_DEL) }
        for (ch in new.substring(common)) {
            for (k in KeyMap.keysFor(ch)) c.sendKey(k)
        }
    }

    override fun onImeField(client: RemoteClient) {
        viewModelScope.launch { if (this@RemoteViewModel.client === client) imeDirect = true }
    }

    // ---------- tuiles ----------

    private fun loadTiles(): List<Tile> {
        val raw = prefs.getString(KEY_TILES, null) ?: return TilePresets.DEFAULTS
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Tile(o.getString("name"), o.getString("link"), o.optString("pkg").ifBlank { null })
            }
        }.getOrElse { TilePresets.DEFAULTS }
    }

    private fun saveTiles() {
        val arr = JSONArray()
        tiles.forEach { arr.put(JSONObject().put("name", it.name).put("link", it.link).put("pkg", it.pkg ?: "")) }
        prefs.edit().putString(KEY_TILES, arr.toString()).apply()
    }

    fun addTile(tile: Tile) {
        tiles.add(tile)
        saveTiles()
    }

    fun addCustomTile(name: String, id: String) {
        val v = id.trim()
        if (v.isEmpty()) return
        val isLink = v.contains("://")
        val link = if (isLink) v else "market://launch?id=$v"
        addTile(Tile(name.trim().ifEmpty { guessName(v) }, link, if (isLink) null else v))
    }

    fun addCurrentAppTile() {
        val pkg = currentApp ?: return
        addTile(TilePresets.byPackage(pkg) ?: Tile(guessName(pkg), "market://launch?id=$pkg", pkg))
    }

    fun removeTile(index: Int) {
        if (index !in tiles.indices) return
        tiles.removeAt(index)
        saveTiles()
    }

    fun moveTile(index: Int, delta: Int) {
        val target = index + delta
        if (index !in tiles.indices || target !in tiles.indices) return
        val t = tiles.removeAt(index)
        tiles.add(target, t)
        saveTiles()
    }

    fun renameTile(index: Int, name: String) {
        if (index !in tiles.indices || name.isBlank()) return
        tiles[index] = tiles[index].copy(name = name.trim())
        saveTiles()
    }

    // ---------- réglages ----------

    fun saveSettings(newHost: String, newName: String) {
        val h = newHost.trim()
        val n = newName.trim().ifEmpty { DEFAULT_NAME }
        val hostChanged = h != host
        prefs.edit().putString(KEY_HOST, h).putString(KEY_NAME, n).apply()
        host = h
        deviceName = n
        if (hostChanged) {
            hostBt = null
            prefs.edit().remove(KEY_HOST_BT).apply()
            learnBt(foundTvs)
            closeClient()
            state = if (isPaired) ConnState.DISCONNECTED else ConnState.NEED_PAIRING
            powerOn = null
            volumeLevel = null
        }
        if (active) connect()
    }

    fun resetIdentity() {
        closeClient()
        identity.reset()
        prefs.edit().remove(KEY_PAIRED).apply()
        pairedHost = null
        state = ConnState.NEED_PAIRING
        message = "Identité réinitialisée : relance l'appairage."
    }

    // ---------- appairage ----------

    fun startPairing() {
        if (pairingStep != PairingStep.IDLE) return
        if (host.isBlank()) {
            message = "Aucune TV choisie : ouvre les Réglages pour la sélectionner."
            return
        }
        reconnectJob?.cancel()
        closeClient()
        state = ConnState.NEED_PAIRING
        pairingStep = PairingStep.STARTING
        pairingMessage = "Connexion au Player…"
        val target = host
        viewModelScope.launch {
            try {
                val p = withContext(Dispatchers.IO) {
                    PairingClient(target, identity).also { it.start(CLIENT_NAME) }
                }
                pairing = p
                pairingStep = PairingStep.WAITING_CODE
                pairingMessage = "Saisis le code à 6 caractères affiché sur la télé."
            } catch (e: Exception) {
                pairingStep = PairingStep.IDLE
                message = "Appairage impossible : ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun submitCode(code: String) {
        val p = pairing ?: return
        pairingStep = PairingStep.CHECKING
        pairingMessage = "Vérification du code…"
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { p.finish(code) }
                p.close()
                pairing = null
                prefs.edit().putString(KEY_PAIRED, host).apply()
                pairedHost = host
                pairingStep = PairingStep.IDLE
                state = ConnState.DISCONNECTED
                message = null
                connect()
            } catch (e: WrongCodeException) {
                pairingStep = PairingStep.WAITING_CODE
                pairingMessage = "Code incorrect, vérifie-le et réessaie."
            } catch (e: Exception) {
                p.close()
                pairing = null
                pairingStep = PairingStep.IDLE
                message = "Appairage échoué : ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun cancelPairing() {
        pairing?.close()
        pairing = null
        pairingStep = PairingStep.IDLE
    }

    // ---------- retours du Player (thread réseau -> thread principal) ----------

    override fun onPower(on: Boolean) {
        viewModelScope.launch { powerOn = on }
    }

    override fun onVolume(level: Int, max: Int, isMuted: Boolean) {
        viewModelScope.launch {
            volumeLevel = level
            muted = isMuted
        }
    }

    override fun onCurrentApp(pkg: String) {
        viewModelScope.launch { currentApp = pkg }
    }

    override fun onDisconnected(client: RemoteClient, error: Exception?) {
        viewModelScope.launch {
            if (this@RemoteViewModel.client !== client) return@launch
            this@RemoteViewModel.client = null
            imeDirect = false
            // Le Player coupe la connexion juste après un lien qu'il ne sait pas ouvrir.
            val link = lastLink
            lastLink = null
            if (link != null && System.currentTimeMillis() - lastLinkAt < LINK_FAIL_MS) {
                failedLinks.add(link)
                notice = failMessage(link)
            }
            if (!active) return@launch
            state = ConnState.ERROR
            message = "Connexion perdue, reconnexion…"
            scheduleReconnect()
        }
    }

    // ---------- adresse Bluetooth de la TV choisie (v0.2.1) ----------

    /** Adresse Bluetooth de la TV choisie en Wi-Fi : la souris s'appaire avec elle, pas avec une voisine du même nom. */
    var hostBt by mutableStateOf(prefs.getString(KEY_HOST_BT, null))
        private set

    private fun saveHostBt(address: String) {
        if (address == hostBt) return
        hostBt = address
        prefs.edit().putString(KEY_HOST_BT, address).apply()
    }

    private fun learnBt(list: List<TvDiscovery.FoundTv>) {
        list.firstOrNull { it.host == host && host.isNotBlank() }?.bt?.let { saveHostBt(it) }
    }

    /** Écran souris : si l'adresse est encore inconnue, on la cherche dans les annonces du réseau local. */
    private val btDiscovery = TvDiscovery(app) { learnBt(it) }

    fun searchHostBt(on: Boolean) = if (on) btDiscovery.start() else btDiscovery.stop()

    // ---------- détection des TV ----------

    fun startScan() {
        scanning = true
        discovery.start()
    }

    fun stopScan() {
        scanning = false
        discovery.stop()
    }

    override fun onCleared() {
        discovery.stop()
        btDiscovery.stop()
        closeClient()
        pairing?.close()
        mouse.release()
        super.onCleared()
    }

    private companion object {
        const val KEY_HOST = "host"
        const val KEY_NAME = "name"
        const val KEY_PAIRED = "paired_host"
        const val KEY_TILES = "tiles"
        const val KEY_THEME = "theme"
        const val KEY_ACCENT = "accent"
        const val KEY_BTN_TV = "btn_tv"
        const val KEY_BTN_MENU = "btn_menu"
        const val POWER_PENDING_MS = 60_000L
        const val KEY_VIA_LAUNCHER = "via_launcher"
        const val KEY_NAV = "nav_style"
        const val KEY_HOST_BT = "host_bt"
        const val KEY_QUICK = "quick_bar"
        const val KEY_HAPTIC = "haptic"
        const val KEY_HOLD_ARROWS = "hold_arrows"
        const val KEY_SWIPE_HOLD = "swipe_hold"
        const val KEY_FORCE_KEYS = "force_key_mode"
        const val KEY_SCREEN_ON = "keep_screen_on"
        const val LINK_FAIL_MS = 2_500L
        const val DEFAULT_NAME = "Ma TV"
        const val LEGACY_NAME = "pop"
        const val CLIENT_NAME = "M3DS Remote"
    }
}
