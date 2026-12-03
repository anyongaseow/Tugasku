package id.tugasku.core

import java.security.SecureRandom

/** UUIDv7: 48-bit Unix millis prefix keeps ids roughly time-ordered across devices. */
object Ids {
    private val random = SecureRandom()

    fun uuid7(nowMillis: Long = System.currentTimeMillis()): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        for (i in 0 until 6) {
            bytes[i] = (nowMillis ushr (40 - 8 * i)).toByte()
        }
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
    }
}

/** Monotonic version counter; never goes backwards even if the wall clock does. */
class VersionClock(private val now: () -> Long = System::currentTimeMillis) {
    private var last = 0L

    @Synchronized
    fun next(): Long {
        last = maxOf(now(), last + 1)
        return last
    }
}
