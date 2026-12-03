package id.tugasku.core

object Phones {
    /**
     * Turns what people type (0812-3456-789, +62 812 3456 789, 812345678) into the digits-only
     * international form wa.me expects. Numbers without a country code are taken as Indonesian.
     * Returns null when it cannot be a phone number.
     */
    fun toWhatsApp(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val intl = when {
            raw.trim().startsWith("+") -> digits
            digits.startsWith("62") -> digits
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("8") -> "62$digits"
            else -> digits
        }
        return intl.takeIf { it.length in 9..15 }
    }
}
