package com.grapsee.phone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Independent local preferences. Removing a favorite never removes a saved number. */
data class FavoriteState(
    val order: List<String> = emptyList(),
    val speed: Map<Int, String> = emptyMap()
) {
    fun reconcile(lines: List<SavedLine>): FavoriteState {
        val valid = lines.map { it.number }.toSet()
        return FavoriteState(order.distinct().filter { it in valid },
            speed.filter { (slot, number) -> slot in 2..9 && number in valid })
    }
}

class FavoriteStore(context: Context) {
    private val storage = context.getSharedPreferences("phone-favorites", Context.MODE_PRIVATE)
    fun read(lines: List<SavedLine>): FavoriteState {
        // Migrate the previously displayed genuine Saved favorites once only.
        val raw = storage.getString("v1", null)
        if(raw == null) return FavoriteState(lines.map { it.number })
        val json = JSONObject(raw)
        val order = json.getJSONArray("order")
        val speed = json.getJSONObject("speed")
        val slots = (2..9).mapNotNull { i ->
            if(speed.has(i.toString())) i to speed.getString(i.toString()) else null
        }.toMap()
        return FavoriteState((0 until order.length()).map { order.getString(it) },slots).reconcile(lines)
    }
    fun write(state: FavoriteState):Boolean {
        val order=JSONArray()
        state.order.distinct().forEach { order.put(it) }
        val speed=JSONObject()
        state.speed.filterKeys { it in 2..9 }.forEach { (slot,number) -> speed.put(slot.toString(),number) }
        return storage.edit().putString("v1",JSONObject().put("order",order).put("speed",speed).toString()).commit()
    }
}
