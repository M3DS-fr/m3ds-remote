package fr.m3ds.remote.protocol

import android.annotation.SuppressLint
import android.content.Context
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/**
 * Identité de la télécommande : une clé RSA + un certificat auto-signé,
 * créés au premier lancement et gardés dans l'appli.
 * C'est ce certificat que le Player mémorise lors de l'appairage.
 */
class Identity(context: Context) {
    private val prefs = context.getSharedPreferences("m3ds_identity", Context.MODE_PRIVATE)
    private var cachedKey: PrivateKey? = null
    private var cachedCert: X509Certificate? = null

    val certificate: X509Certificate get() = load().second

    @Synchronized
    private fun load(): Pair<PrivateKey, X509Certificate> {
        val k = cachedKey
        val c = cachedCert
        if (k != null && c != null) return k to c

        val storedKey = prefs.getString("key", null)
        val storedCert = prefs.getString("cert", null)
        val pair = if (storedKey != null && storedCert != null) {
            val key = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(Base64.decode(storedKey, Base64.NO_WRAP)))
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(Base64.decode(storedCert, Base64.NO_WRAP))) as X509Certificate
            key to cert
        } else {
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048)
            val kp = kpg.generateKeyPair()
            val cert = SelfSignedCert.create(kp, "atvremote")
            prefs.edit()
                .putString("key", Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP))
                .putString("cert", Base64.encodeToString(cert.encoded, Base64.NO_WRAP))
                .apply()
            kp.private to cert
        }
        cachedKey = pair.first
        cachedCert = pair.second
        return pair
    }

    /** Efface la clé : un nouvel appairage sera nécessaire. */
    @Synchronized
    fun reset() {
        prefs.edit().clear().apply()
        cachedKey = null
        cachedCert = null
    }

    /** Ouvre une connexion TLS vers le Player en présentant notre certificat. */
    fun openSocket(host: String, port: Int, timeoutMs: Int = 6000): SSLSocket {
        val (key, cert) = load()
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(arrayOf<KeyManager>(FixedKeyManager(key, cert)), arrayOf<TrustManager>(TrustAll), SecureRandom())
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(host, port), timeoutMs)
            val s = ctx.socketFactory.createSocket(plain, host, port, true) as SSLSocket
            s.soTimeout = 10_000
            s.startHandshake()
            return s
        } catch (e: Exception) {
            runCatching { plain.close() }
            throw e
        }
    }
}

/** Présente toujours notre certificat, quoi que demande le Player. */
private class FixedKeyManager(
    private val key: PrivateKey,
    private val cert: X509Certificate,
) : X509ExtendedKeyManager() {
    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = arrayOf(ALIAS)
    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String = ALIAS
    override fun chooseEngineClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, engine: SSLEngine?): String = ALIAS
    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
    override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(cert)
    override fun getPrivateKey(alias: String?): PrivateKey = key

    private companion object {
        const val ALIAS = "m3ds"
    }
}

/** Le Player utilise un certificat auto-signé : on l'accepte (usage interne, réseau local). */
@SuppressLint("CustomX509TrustManager")
private object TrustAll : X509TrustManager {
    @SuppressLint("TrustAllX509TrustManager")
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}

    @SuppressLint("TrustAllX509TrustManager")
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** Petit générateur de certificat X.509 auto-signé (encodage DER à la main). */
private object SelfSignedCert {
    fun create(kp: KeyPair, commonName: String): X509Certificate {
        val algId = seq(oid("1.2.840.113549.1.1.11"), byteArrayOf(0x05, 0x00)) // sha256WithRSA
        val name = seq(set(seq(oid("2.5.4.3"), tlv(0x0C, commonName.toByteArray(Charsets.UTF_8)))))
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val notBefore = fmt.format(Date(System.currentTimeMillis() - 86_400_000L))
        val validity = seq(
            tlv(0x17, notBefore.toByteArray(Charsets.US_ASCII)),
            tlv(0x17, "491231235959Z".toByteArray(Charsets.US_ASCII)),
        )
        val serial = BigInteger(62, SecureRandom()).add(BigInteger.ONE)
        val tbs = seq(
            tlv(0xA0, tlv(0x02, byteArrayOf(2))), // version v3
            tlv(0x02, serial.toByteArray()),
            algId,
            name,
            validity,
            name,
            kp.public.encoded,
        )
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(kp.private)
            update(tbs)
            sign()
        }
        val der = seq(tbs, algId, tlv(0x03, byteArrayOf(0) + signature))
        return CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(der)) as X509Certificate
    }

    private fun tlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        if (len < 0x80) {
            out.write(len)
        } else {
            val lenBytes = BigInteger.valueOf(len.toLong()).toByteArray().dropWhile { it == 0.toByte() }
            out.write(0x80 or lenBytes.size)
            lenBytes.forEach { out.write(it.toInt() and 0xFF) }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(parts: Array<out ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun seq(vararg parts: ByteArray) = tlv(0x30, concat(parts))
    private fun set(vararg parts: ByteArray) = tlv(0x31, concat(parts))

    private fun oid(dotted: String): ByteArray {
        val nums = dotted.split('.').map { it.toLong() }
        val body = ByteArrayOutputStream()
        body.write((nums[0] * 40 + nums[1]).toInt())
        for (n in nums.drop(2)) {
            val groups = ArrayList<Int>()
            var v = n
            groups.add((v and 0x7F).toInt())
            v = v ushr 7
            while (v > 0) {
                groups.add(((v and 0x7F) or 0x80).toInt())
                v = v ushr 7
            }
            groups.reversed().forEach { body.write(it) }
        }
        return tlv(0x06, body.toByteArray())
    }
}
