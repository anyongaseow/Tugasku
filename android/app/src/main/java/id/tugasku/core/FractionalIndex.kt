package id.tugasku.core

/**
 * Base-62 fractional keys: a new key between two neighbours means only the moved row changes.
 * Keys never end in the zero digit, so a key strictly between any two distinct keys always exists.
 */
object FractionalIndex {
    private const val DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"

    fun between(a: String?, b: String?): String {
        val lo = a ?: ""
        require(b == null || lo < b) { "Keys out of order: $a >= $b" }
        return midpoint(lo, b)
    }

    fun after(a: String?): String = between(a, null)

    fun before(b: String?): String = between(null, b)

    private fun midpoint(a: String, b: String?): String {
        if (b != null) {
            var n = 0
            while ((a.getOrNull(n) ?: '0') == b[n]) n++
            if (n > 0) return b.substring(0, n) + midpoint(a.drop(n), b.substring(n))
        }
        val digitA = if (a.isNotEmpty()) DIGITS.indexOf(a[0]) else 0
        val digitB = if (b != null) DIGITS.indexOf(b[0]) else DIGITS.length
        return if (digitB - digitA > 1) {
            DIGITS[(digitA + digitB + 1) / 2].toString()
        } else if (b != null && b.length > 1) {
            b.substring(0, 1)
        } else {
            DIGITS[digitA] + midpoint(a.drop(1), null)
        }
    }
}
