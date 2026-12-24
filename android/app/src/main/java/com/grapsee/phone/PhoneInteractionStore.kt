package com.grapsee.phone

import android.content.Context

enum class PhoneHaptic { OFF, SOFT, CRISP }
data class PhoneInteractionState(
    val keypadTones:Boolean=false,
    val haptic:PhoneHaptic=PhoneHaptic.SOFT,
    val largeDialpad:Boolean=false,
    val holdToAnswer:Boolean=false
)

/** These are only local app interaction preferences; no OS audio or accessibility setting is written. */
class PhoneInteractionStore(context:Context){
    private val prefs=context.getSharedPreferences("phone-interaction-v1",Context.MODE_PRIVATE)
    fun read():PhoneInteractionState=PhoneInteractionState(
        keypadTones=prefs.getBoolean("keypadTones",false),
        haptic=runCatching{PhoneHaptic.valueOf(prefs.getString("haptic","SOFT")?:"SOFT")}.getOrDefault(PhoneHaptic.SOFT),
        largeDialpad=prefs.getBoolean("largeDialpad",false),
        holdToAnswer=prefs.getBoolean("holdToAnswer",false)
    )
    fun write(state:PhoneInteractionState):Boolean=prefs.edit()
        .putBoolean("keypadTones",state.keypadTones)
        .putString("haptic",state.haptic.name)
        .putBoolean("largeDialpad",state.largeDialpad)
        .putBoolean("holdToAnswer",state.holdToAnswer)
        .commit()
}
