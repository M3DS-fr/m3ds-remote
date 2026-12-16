package fr.m3ds.remote.protocol

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Encodeur protobuf minimal : juste ce qu'il faut pour le protocole
 * Android TV Remote v2 (pas besoin du plugin protobuf de Gradle).
 */
class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun varint(field: Int, value: Long): ProtoWriter {
        tag(field, 0)
        writeVarint(out, value)
        return this
    }

    fun varint(field: Int, value: Int): ProtoWriter = varint(field, value.toLong())

    fun bytes(field: Int, value: ByteArray): ProtoWriter {
        tag(field, 2)
        writeVarint(out, value.size.toLong())
        out.write(value)
        return this
    }

    fun string(field: Int, value: String): ProtoWriter = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun message(field: Int, value: ProtoWriter): ProtoWriter = bytes(field, value.toByteArray())

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun tag(field: Int, wireType: Int) = writeVarint(out, ((field shl 3) or wireType).toLong())

    companion object {
        fun writeVarint(out: OutputStream, value: Long) {
            var v = value
            while (true) {
                if ((v and 0x7FL.inv()) == 0L) {
                    out.write(v.toInt())
                    return
                }
                out.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
        }
    }
}

/** Message protobuf décodé : champ -> liste de valeurs (Long ou ByteArray). */
class ProtoMsg private constructor(private val fields: Map<Int, List<Any>>) {

    fun has(field: Int): Boolean = fields.containsKey(field)

    fun int(field: Int): Long = (fields[field]?.firstOrNull() as? Long) ?: 0L

    fun bytes(field: Int): ByteArray? = fields[field]?.firstOrNull() as? ByteArray

    fun string(field: Int): String? = bytes(field)?.toString(Charsets.UTF_8)

    fun msg(field: Int): ProtoMsg? = bytes(field)?.let { runCatching { parse(it) }.getOrNull() }

    companion object {
        fun parse(data: ByteArray): ProtoMsg {
            val map = HashMap<Int, MutableList<Any>>()
            var i = 0

            fun readVarint(): Long {
                var result = 0L
                var shift = 0
                while (true) {
                    if (i >= data.size) throw IOException("Message tronqué")
                    val b = data[i++].toInt() and 0xFF
                    result = result or ((b and 0x7F).toLong() shl shift)
                    if ((b and 0x80) == 0) return result
                    shift += 7
                    if (shift > 63) throw IOException("Varint invalide")
                }
            }

            while (i < data.size) {
                val key = readVarint()
                val field = (key ushr 3).toInt()
                val value: Any = when (val wireType = (key and 7L).toInt()) {
                    0 -> readVarint()
                    1 -> { i += 8; 0L }
                    2 -> {
                        val len = readVarint().toInt()
                        if (len < 0 || i + len > data.size) throw IOException("Longueur invalide")
                        val chunk = data.copyOfRange(i, i + len)
                        i += len
                        chunk
                    }
                    5 -> { i += 4; 0L }
                    else -> throw IOException("Type protobuf inconnu : $wireType")
                }
                map.getOrPut(field) { mutableListOf() }.add(value)
            }
            return ProtoMsg(map)
        }
    }
}

/** Chaque message est précédé de sa longueur (varint). */
object Frame {
    fun write(out: OutputStream, payload: ByteArray) {
        val buf = ByteArrayOutputStream()
        ProtoWriter.writeVarint(buf, payload.size.toLong())
        buf.write(payload)
        out.write(buf.toByteArray())
        out.flush()
    }

    fun read(input: InputStream): ByteArray? {
        var len = 0
        var shift = 0
        while (true) {
            val b = input.read()
            if (b < 0) return null
            len = len or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
            if (shift > 28) throw IOException("Trame invalide")
        }
        val data = ByteArray(len)
        DataInputStream(input).readFully(data)
        return data
    }
}
