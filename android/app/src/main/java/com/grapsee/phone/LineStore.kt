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
        var lines = emptyList<SavedLine>()
        for (index in 0 until data.length()) {
            val o = data.getJSONObject(index)
            lines = requireNotNull(DialRules.saved(lines,o.getString("number"),o.getString("name")))
        }
        return lines
    }
    override fun write(lines: List<SavedLine>): Boolean {
        val data = JSONArray()
        lines.forEach { data.put(JSONObject().put("name", it.name).put("number", it.number)) }
        return storage.edit().putString("v1", data.toString()).commit()
    }
}
