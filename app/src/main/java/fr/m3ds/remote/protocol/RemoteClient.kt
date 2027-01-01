package fr.m3ds.remote.protocol

import android.util.Log
import fr.m3ds.remote.BtAddress
import java.io.IOException
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket

/**
 * Connexion de commande (port 6466) : envoi des touches, lancement d'applis,
 * texte, et réception de l'état (veille, volume, appli en cours).
 */
class RemoteClient(
    private val host: String,
    private val identity: Identity,
    private val listener: Listener,
) {
    interface Listener {
        fun onPower(on: Boolean)
        fun onVolume(level: Int, max: Int, isMuted: Boolean)
        fun onCurrentApp(pkg: String)
        fun onDisconnected(client: RemoteClient, error: Exception?)

        /** v0.2.1 : la télé a signalé un champ de saisie (compteurs IME reçus) : le texte direct est possible. */
        fun onImeField(client: RemoteClient) {}
    }

    @Volatile private var socket: SSLSocket? = null
    private val closed = AtomicBoolean(false)
    private val writer = Executors.newSingleThreadExecutor()
    /** Adresse Bluetooth lue dans le certificat de la télé, si elle y figure (v0.2.1). */
    @Volatile var btAddress: String? = null
        private set
    @Volatile private var imeCounter = 0
    @Volatile private var fieldCounter = 0

    /**
     * Bloquant : à appeler hors du thread principal.
     * Lève une SSLException si le Player ne reconnaît pas notre certificat (appairage à refaire).
     */
    fun connect() {
        try {
            val s = identity.openSocket(host, PORT)
            socket = s
            btAddress = runCatching {
                (s.session.peerCertificates.firstOrNull() as? X509Certificate)?.let { BtAddress.find(it.subjectX500Principal.name) }
            }.getOrNull()
            s.soTimeout = 8_000
            val first = Frame.read(s.inputStream) ?: throw IOException("le Player a fermé la connexion")
            handle(ProtoMsg.parse(first))
            s.soTimeout = 20_000 // le Player envoie un ping toutes les ~5 s
            Thread({ readLoop(s) }, "m3ds-remote-lecture").apply { isDaemon = true }.start()
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    /** Touche maintenue en cours (START_LONG envoyé, END_LONG pas encore), pour la relâcher à la fermeture. */
    @Volatile private var heldKey: Int? = null

    fun sendKey(keyCode: Int, direction: Int = DIRECTION_SHORT) {
        when (direction) {
            DIRECTION_START_LONG -> heldKey = keyCode
            DIRECTION_END_LONG -> if (heldKey == keyCode) heldKey = null
        }
        send(keyMessage(keyCode, direction))
    }

    private fun keyMessage(keyCode: Int, direction: Int) =
        ProtoWriter().message(10, ProtoWriter().varint(1, keyCode).varint(2, direction))

    fun launchApp(link: String) =
        send(ProtoWriter().message(90, ProtoWriter().string(1, link)))

    /** Remplace le texte du champ actif sur la télé. */
    fun sendText(text: String) {
        val pos = text.length - 1
        val obj = ProtoWriter().varint(1, pos).varint(2, pos).string(3, text)
        val edit = ProtoWriter().varint(1, 1).message(2, obj)
        val batch = ProtoWriter().varint(1, imeCounter).varint(2, fieldCounter).message(3, edit)
        send(ProtoWriter().message(21, batch))
    }

    fun close() {
        closed.set(true)
        // Une flèche encore maintenue est relâchée avant de couper, pour ne pas laisser la télé défiler seule.
        val held = heldKey
        heldKey = null
        if (held != null) {
            val bytes = keyMessage(held, DIRECTION_END_LONG).toByteArray()
            try {
                writer.execute {
                    runCatching { socket?.let { Frame.write(it.outputStream, bytes) } }
                    shutdown()
                }
                return
            } catch (_: RejectedExecutionException) {
                // file d'envoi déjà fermée : on coupe directement
            }
        }
        shutdown()
    }

    private fun readLoop(s: SSLSocket) {
        try {
            val input = s.inputStream
            while (!closed.get()) {
                val data = Frame.read(input) ?: throw IOException("le Player a fermé la connexion")
                handle(ProtoMsg.parse(data))
            }
        } catch (e: Exception) {
            fail(e)
        }
    }

    private fun handle(m: ProtoMsg) {
        when {
            m.has(1) -> send(
                ProtoWriter().message(
                    1, ProtoWriter()
                        .varint(1, FEATURES)
                        .message(
                            2, ProtoWriter()
                                .string(1, "M3DS Remote")
                                .string(2, "M3DS")
                                .varint(3, 1)
                                .string(4, "1")
                                .string(5, "atvremote")
                                .string(6, "1.0.0")
                        )
                )
            )
            m.has(2) -> send(ProtoWriter().message(2, ProtoWriter().varint(1, FEATURES)))
            m.has(8) -> send(ProtoWriter().message(9, ProtoWriter().varint(1, m.msg(8)?.int(1) ?: 0L)))
            m.has(40) -> listener.onPower((m.msg(40)?.int(1) ?: 0L) != 0L)
            m.has(50) -> m.msg(50)?.let { v ->
                listener.onVolume(v.int(7).toInt(), v.int(6).toInt(), v.int(8) != 0L)
            }
            m.has(20) -> m.msg(20)?.msg(1)?.string(12)?.takeIf { it.isNotBlank() }?.let { listener.onCurrentApp(it) }
            m.has(21) -> m.msg(21)?.let { b ->
                imeCounter = b.int(1).toInt()
                fieldCounter = b.int(2).toInt()
                listener.onImeField(this)
            }
            m.has(3) -> Log.w(TAG, "Le Player a signalé une erreur")
        }
    }

    private fun send(msg: ProtoWriter) {
        val bytes = msg.toByteArray()
        try {
            writer.execute {
                try {
                    val s = socket ?: return@execute
                    Frame.write(s.outputStream, bytes)
                } catch (e: Exception) {
                    fail(e)
                }
            }
        } catch (_: RejectedExecutionException) {
            // connexion déjà fermée
        }
    }

    private fun fail(e: Exception) {
        if (!closed.compareAndSet(false, true)) return
        Log.w(TAG, "Connexion perdue : ${e.message}")
        shutdown()
        listener.onDisconnected(this, e)
    }

    private fun shutdown() {
        writer.shutdownNow()
        val s = socket ?: return
        socket = null
        Thread { runCatching { s.close() } }.start()
    }

    companion object {
        const val PORT = 6466
        const val DIRECTION_START_LONG = 1
        const val DIRECTION_END_LONG = 2
        const val DIRECTION_SHORT = 3
        private const val TAG = "M3DSRemote"
        // PING + KEY + IME + POWER + VOLUME + APP_LINK
        private const val FEATURES = 1 + 2 + 4 + 32 + 64 + 512
    }
}
