package com.grapsee.phone

data class SavedLine(val number: String, val name: String)

/** Accept human formatting, never drop letters or dial modifiers to make an input look valid. */
object DialRules {
    const val capacity = 50
    fun normalize(raw: String): String? {
        if (raw.length > 80) return null
        val plain = raw.filterNot { it in " ()-." }
        val digits = plain.removePrefix("+")
        if (digits.length !in 1..15 || digits.any { it !in '0'..'9' }) return null
        return plain
    }
    fun saved(current: List<SavedLine>, raw: String, label: String): List<SavedLine>? {
        val number = normalize(raw) ?: return null
        val name = label.trim()
        if (name.isEmpty() || name.codePointCount(0, name.length) > 40 || name.any { it.isISOControl() }) return null
        if (current.none { it.number == number } && current.size >= capacity) return null
        return (current.filterNot { it.number == number } + SavedLine(number,name)).sortedWith(compareBy({ it.name.lowercase() }, { it.number }))
    }
}
