package com.grapsee.phone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

interface Lines {
    fun read(): List<SavedLine>
    fun write(lines: List<SavedLine>): Boolean
}

class LineStore(context: Context) : Lines {
    private val storage = context.getSharedPreferences("saved-lines", Context.MODE_PRIVATE)
    override fun read(): List<SavedLine> {
        val data = JSONArray(storage.getString("v1", "[]"))
        require(data.length() <= DialRules.capacity)
        val seen = mutableSetOf<String>()
        var lines = emptyList<SavedLine>()
        for (index in 0 until data.length()) {
            val o = data.getJSONObject(index)
            val number = o.getString("number")
            val name = o.getString("name")
            require(DialRules.normalize(number) == number && seen.add(number)) { "Invalid or duplicate saved number" }
            val next = requireNotNull(DialRules.saved(lines, number, name))
            require(next.any { it.number == number && it.name == name }) { "Invalid saved name" }
            lines = next
        }
        return lines
    }
    override fun write(lines: List<SavedLine>): Boolean {
        if (lines.size > DialRules.capacity || lines.map { it.number }.distinct().size != lines.size ||
            lines.any { line -> DialRules.saved(emptyList(),line.number,line.name)?.singleOrNull() != line }) return false
        val data = JSONArray()
        lines.forEach { data.put(JSONObject().put("name", it.name).put("number", it.number)) }
        return storage.edit().putString("v1", data.toString()).commit()
    }
}
