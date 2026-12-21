package com.grapsee.phone

data class SavedLine(val number: String, val name: String)

/** Accept human formatting, never drop letters or dial modifiers to make an input look valid. */
object DialRules {
    const val capacity = 50
    fun normalize(raw: String): String? {
        if (raw.length > 80) return null
        val plain = StringBuilder(raw.length)
        var digitCount = 0
        for (char in raw) {
            when (char) {
                ' ', '(', ')', '-', '.', '\u00A0', '\u202F' -> continue
                '+', '\uFF0B' -> {
                    if (plain.isNotEmpty()) return null
                    plain.append('+')
                }
                else -> {
                    // Map exact decimal blocks, never infer digits from general Unicode numbers.
                    val digit = when (char) {
                        in '0'..'9' -> char - '0'
                        in '\u0660'..'\u0669' -> char - '\u0660'
                        in '\u06F0'..'\u06F9' -> char - '\u06F0'
                        in '\u09E6'..'\u09EF' -> char - '\u09E6'
                        in '\uFF10'..'\uFF19' -> char - '\uFF10'
                        else -> return null
                    }
                    if (++digitCount > 15) return null
                    plain.append('0' + digit)
                }
            }
        }
        return if (digitCount > 0) plain.toString() else null
    }
    fun saved(current: List<SavedLine>, raw: String, label: String): List<SavedLine>? {
        val number = normalize(raw) ?: return null
        val name = label.trim()
        if (name.isEmpty() || name.codePointCount(0, name.length) > 40 || name.any { it.isISOControl() }) return null
        if (current.none { it.number == number } && current.size >= capacity) return null
        return (current.filterNot { it.number == number } + SavedLine(number,name)).sortedWith(compareBy({ it.name.lowercase() }, { it.number }))
    }
}
