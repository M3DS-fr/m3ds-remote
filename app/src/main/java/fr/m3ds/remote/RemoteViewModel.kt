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
import javax.net.ssl.SSLException

enum class ConnState { DISCONNECTED, CONNECTING, CONNECTED, NEED_PAIRING, ERROR }
enum class PairingStep { IDLE, STARTING, WAITING_CODE, CHECKING }

class RemoteViewModel(app: Application) : AndroidViewModel(app), RemoteClient.Listener {

    private val prefs = app.getSharedPreferences("m3ds_remote", Context.MODE_PRIVATE)
    private val identity = Identity(app)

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
            } catch (e: SSLException) {
                state = ConnState.NEED_PAIRING
                message = "Le Player ne reconnaît pas cette télécommande : relance l'appairage."
            } catch (e: Exception) {
                state = ConnState.ERROR
                message = "Player injoignable (${e.message ?: e.javaClass.simpleName}). Nouvel essai…"
                scheduleReconnect()
            }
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
    }

    // ---------- commandes ----------

    fun key(keyCode: Int) {
        val c = client
        if (c != null && state == ConnState.CONNECTED) c.sendKey(keyCode) else connect()
    }

    fun launchApp(link: String) {
        val c = client
        if (c != null && state == ConnState.CONNECTED) c.launchApp(link) else connect()
    }

    fun sendText(text: String) {
        client?.sendText(text)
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
            if (!active) return@launch
            state = ConnState.ERROR
            message = "Connexion perdue, reconnexion…"
            scheduleReconnect()
        }
    }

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
        closeClient()
        pairing?.close()
        super.onCleared()
    }

    private companion object {
        const val KEY_HOST = "host"
        const val KEY_NAME = "name"
        const val KEY_PAIRED = "paired_host"
        const val KEY_TILES = "tiles"
        const val KEY_THEME = "theme"
        const val KEY_ACCENT = "accent"
        const val DEFAULT_NAME = "Ma TV"
        const val LEGACY_NAME = "pop"
        const val CLIENT_NAME = "M3DS Remote"
    }
}
