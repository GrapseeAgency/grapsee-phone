package com.grapsee.phone

data class SavedLine(val number: String, val name: String)

/** Accept human formatting, never drop letters or dial modifiers to make an input look valid. */
object DialRules {
    data class Draft(val number: String? = null, val requiresInternationalFormat: Boolean = false)

    const val capacity = 50
    fun normalize(raw: String): String? = inspect(raw).number

    fun inspect(raw: String): Draft {
        if (raw.length > 80) return Draft()
        val plain = StringBuilder(raw.length)
        val withGroups = StringBuilder(raw.length)
        var digitCount = 0
        var groupOpen = false
        var groupDigits = 0
        var sawGroup = false
        for (char in raw) {
            when (char) {
                ' ', '-', '.', '\u00A0', '\u202F' -> continue
                '(' -> {
                    if (groupOpen) return Draft()
                    groupOpen = true
                    groupDigits = 0
                    sawGroup = true
                    withGroups.append(char)
                }
                ')' -> {
                    if (!groupOpen || groupDigits == 0) return Draft()
                    groupOpen = false
                    withGroups.append(char)
                }
                '+', '\uFF0B' -> {
                    if (plain.isNotEmpty() || sawGroup) return Draft()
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
                        else -> return Draft()
                    }
                    if (++digitCount > 15) return Draft()
                    val ascii = '0' + digit
                    if (groupOpen) groupDigits++
                    plain.append(ascii)
                    withGroups.append(ascii)
                }
            }
        }
        if (digitCount == 0 || groupOpen) return Draft()
        // A parenthesized zero can mean an optional national prefix. Never guess which number to dial.
        if (plain[0] == '+' && withGroups.contains("(0)")) return Draft(requiresInternationalFormat = true)
        return Draft(number = plain.toString())
    }
    fun saved(current: List<SavedLine>, raw: String, label: String): List<SavedLine>? {
        val number = normalize(raw) ?: return null
        val name = label.trim()
        if (name.isEmpty() || name.codePointCount(0, name.length) > 40 || name.any { it.isISOControl() }) return null
        if (current.none { it.number == number } && current.size >= capacity) return null
        return (current.filterNot { it.number == number } + SavedLine(number,name)).sortedWith(compareBy({ it.name.lowercase() }, { it.number }))
    }
}
