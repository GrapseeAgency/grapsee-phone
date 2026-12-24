package com.grapsee.phone

import android.content.Context
import org.json.JSONObject

/** App-level preferences only. Account handles are selected from currently available Telecom lines. */
data class PhoneRoutingState(
    val defaultLineKey:String="",
    val rememberPerContact:Boolean=false,
    val workLineKey:String="",
    val remembered:Map<String,String> = emptyMap()
) {
    fun reconcile(saved:List<SavedLine>):PhoneRoutingState {
        val keys=saved.map{it.number}.toSet()
        return copy(remembered=remembered.filterKeys{it in keys})
    }
    fun rememberConfirmed(contactNumber:String,lineKey:String,availableKeys:Set<String>):PhoneRoutingState {
        if(!rememberPerContact || DialRules.normalize(contactNumber)!=contactNumber ||
            lineKey.isBlank() || lineKey !in availableKeys || !validKey(lineKey) ||
            (remembered.size>=DialRules.capacity && contactNumber !in remembered)) return this
        return copy(remembered=remembered+(contactNumber to lineKey))
    }
}
data class RoutingDecision(val lineKey:String?,val reason:String)

/** Resolve the preference, never place a call. Stale high-priority rules require explicit selection. */
fun resolveRouting(
    state:PhoneRoutingState,contactNumber:String?,meta:ContactMeta?,availableKeys:Set<String>,
    explicitLineKey:String?=null
):RoutingDecision {
    if(explicitLineKey != null && explicitLineKey.isBlank()) return RoutingDecision(null,"Choose a calling line")
    val work=meta?.let{it.label.equals("Work",true)||it.group.equals("Work",true)}==true
    val choices=listOf(
        explicitLineKey to "Selected calling line",
        meta?.preferredLineKey to "Contact exception",
        state.workLineKey.takeIf{work} to "Work contacts rule",
        contactNumber?.let{state.remembered[it]}.takeIf{state.rememberPerContact} to "Remembered calling line",
        state.defaultLineKey to "App default calling line"
    )
    val selected=choices.firstOrNull{!it.first.isNullOrBlank()} ?: return RoutingDecision(null,"Ask every time")
    val key=selected.first ?: return RoutingDecision(null,"Ask every time")
    return if(key in availableKeys) RoutingDecision(key,selected.second)
        else RoutingDecision(null,selected.second+" unavailable; choose a calling line")
}
private fun validKey(value:String):Boolean = value.length<=512 && value.none{it.isISOControl()}

class PhoneRoutingStore(context:Context) {
    private val prefs=context.getSharedPreferences("phone-routing-v1",Context.MODE_PRIVATE)
    fun read():PhoneRoutingState {
        val raw=JSONObject(prefs.getString("routing","{}")?:"{}")
        val remembered=raw.optJSONObject("remembered")?:JSONObject()
        require(remembered.length()<=DialRules.capacity)
        val entries=remembered.keys().asSequence().associateWith{remembered.getString(it)}
        val state=PhoneRoutingState(raw.optString("defaultLineKey"),raw.optBoolean("rememberPerContact"),
            raw.optString("workLineKey"),entries)
        require(valid(state)){"Invalid stored routing preferences"}
        return state
    }
    fun write(state:PhoneRoutingState):Boolean {
        if(!valid(state))return false
        val remembered=JSONObject()
        state.remembered.forEach{(number,key)->remembered.put(number,key)}
        return prefs.edit().putString("routing",JSONObject().put("defaultLineKey",state.defaultLineKey)
            .put("rememberPerContact",state.rememberPerContact).put("workLineKey",state.workLineKey)
            .put("remembered",remembered).toString()).commit()
    }
    private fun valid(state:PhoneRoutingState):Boolean =
        validKey(state.defaultLineKey)&&validKey(state.workLineKey)&&
            state.remembered.size<=DialRules.capacity&&state.remembered.all{(number,key)->
                DialRules.normalize(number)==number && key.isNotBlank() && validKey(key)
            }
}
