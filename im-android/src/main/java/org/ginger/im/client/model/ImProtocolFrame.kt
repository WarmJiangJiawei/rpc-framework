package org.ginger.im.client.model

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * Android 客户端 Kotlin 自定义 TCP 二进制协议报文实体
 * 报文结构: Magic(4B) + Version(1B) + Command(1B) + BodyLength(4B) + Payload(NB)
 *
 * @author ginger
 */
data class ImProtocolFrame(
    var magicNumber: Int = MAGIC_NUMBER,
    var version: Byte = VERSION,
    var command: Byte = 0,
    var length: Int = 0,
    var payload: ByteArray = ByteArray(0)
) {
    companion object {
        const val MAGIC_NUMBER: Int = 0xCAFEBABE.toInt()
        const val VERSION: Byte = 1

        const val CMD_RECALL: Byte = 0x0C.toByte()
        const val CMD_READ_ACK: Byte = 0x0D.toByte()
        const val CMD_RTC_SIGNAL: Byte = 0x0E.toByte()

        @Throws(IOException::class)

        fun readFromStream(`in`: DataInputStream): ImProtocolFrame {
            val magic = `in`.readInt()
            if (magic != MAGIC_NUMBER) {
                throw IOException("Invalid Magic Number: 0x${Integer.toHexString(magic)}")
            }

            val version = `in`.readByte()
            val command = `in`.readByte()
            val length = `in`.readInt()

            val payload = ByteArray(length)
            if (length > 0) {
                `in`.readFully(payload)
            }

            return ImProtocolFrame(
                magicNumber = magic,
                version = version,
                command = command,
                length = length,
                payload = payload
            )
        }
    }

    @Throws(IOException::class)
    fun writeToStream(out: DataOutputStream) {
        out.writeInt(magicNumber)
        out.writeByte(version.toInt())
        out.writeByte(command.toInt())
        out.writeInt(payload.size)
        if (payload.isNotEmpty()) {
            out.write(payload)
        }
        out.flush()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ImProtocolFrame

        if (magicNumber != other.magicNumber) return false
        if (version != other.version) return false
        if (command != other.command) return false
        if (length != other.length) return false
        if (!payload.contentEquals(other.payload)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = magicNumber
        result = 31 * result + version
        result = 31 * result + command
        result = 31 * result + length
        result = 31 * result + payload.contentHashCode()
        return result
    }
}
