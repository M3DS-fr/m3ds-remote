package fr.m3ds.remote.protocol

import java.io.IOException
import java.math.BigInteger
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.SSLSocket

class PairingException(status: Int) : IOException(
    when (status) {
        402 -> "le Player a refusé le code"
        401 -> "configuration refusée par le Player"
        else -> "le Player a répondu une erreur ($status)"
    }
)

class WrongCodeException : IOException("Code incorrect")

/**
 * Appairage (port 6467) : le Player affiche un code à 6 caractères,
 * on le combine avec les deux clés publiques pour prouver qu'on le connaît.
 */
class PairingClient(private val host: String, private val identity: Identity) {
    @Volatile private var socket: SSLSocket? = null

    /** Connexion + échanges jusqu'à l'affichage du code sur la télé. */
    fun start(clientName: String) {
        val s = identity.openSocket(host, PORT)
        socket = s
        send(s, outer().message(10, ProtoWriter().string(1, SERVICE_NAME).string(2, clientName)))
        expect(s, 11)
        send(s, outer().message(20, ProtoWriter().message(1, encoding()).varint(3, ROLE_INPUT)))
        expect(s, 20)
        send(s, outer().message(30, ProtoWriter().message(1, encoding()).varint(2, ROLE_INPUT)))
        expect(s, 31)
    }

    /** Envoie le code saisi. Lève WrongCodeException si le code ne correspond pas. */
    fun finish(code: String) {
        val s = socket ?: throw IOException("Appairage non démarré")
        val clean = code.trim().uppercase()
        if (clean.length != 6 || clean.any { it !in "0123456789ABCDEF" }) throw WrongCodeException()

        val clientKey = identity.certificate.publicKey as RSAPublicKey
        val serverKey = (s.session.peerCertificates[0] as X509Certificate).publicKey as RSAPublicKey
        val md = MessageDigest.getInstance("SHA-256")
        md.update(clientKey.modulus.unsignedBytes())
        md.update(clientKey.publicExponent.unsignedBytes())
        md.update(serverKey.modulus.unsignedBytes())
        md.update(serverKey.publicExponent.unsignedBytes())
        md.update(hexToBytes(clean.substring(2)))
        val hash = md.digest()

        // Le 1er octet du code sert de contrôle : on vérifie avant d'envoyer.
        if ((hash[0].toInt() and 0xFF) != clean.substring(0, 2).toInt(16)) throw WrongCodeException()

        send(s, outer().message(40, ProtoWriter().bytes(1, hash)))
        expect(s, 41)
    }

    fun close() {
        val s = socket ?: return
        socket = null
        Thread { runCatching { s.close() } }.start()
    }

    private fun outer() = ProtoWriter().varint(1, 2).varint(2, STATUS_OK)
    private fun encoding() = ProtoWriter().varint(1, ENCODING_HEX).varint(2, 6)

    private fun send(s: SSLSocket, msg: ProtoWriter) = Frame.write(s.outputStream, msg.toByteArray())

    private fun expect(s: SSLSocket, field: Int): ProtoMsg {
        val data = Frame.read(s.inputStream) ?: throw IOException("le Player a fermé la connexion")
        val m = ProtoMsg.parse(data)
        val status = m.int(2).toInt()
        if (status != STATUS_OK) throw PairingException(status)
        if (!m.has(field)) throw IOException("réponse inattendue du Player")
        return m
    }

    private fun BigInteger.unsignedBytes(): ByteArray {
        val b = toByteArray()
        var i = 0
        while (i < b.size - 1 && b[i] == 0.toByte()) i++
        return b.copyOfRange(i, b.size)
    }

    private fun hexToBytes(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    companion object {
        const val PORT = 6467
        private const val SERVICE_NAME = "atvremote"
        private const val STATUS_OK = 200
        private const val ENCODING_HEX = 3
        private const val ROLE_INPUT = 1
    }
}
