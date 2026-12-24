package com.grapsee.phone

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** App-owned templates, separate from Android's carrier/system canned responses. */
internal enum class QuickSwipeUp { Answer, OpenReplies }

internal data class QuickReplyState(
    val enabled:Boolean=true,
    val templates:List<String> = defaultQuickReplyTemplates(),
    val swipeUp:QuickSwipeUp=QuickSwipeUp.Answer
) {
    fun validated():QuickReplyState? {
        if(templates.size>20)return null
        val cleaned=templates.map{validQuickReply(it)?:return null}
        if(cleaned.distinct().size!=cleaned.size)return null
        return copy(templates=cleaned)
    }
    fun withTemplate(index:Int?,raw:String):QuickReplyState? {
        val text=validQuickReply(raw)?:return null
        val next=templates.toMutableList()
        if(index==null){if(next.size>=20)return null;next.add(text)}
        else {if(index !in next.indices)return null;next[index]=text}
        return copy(templates=next).validated()
    }
    fun moved(index:Int,direction:Int):QuickReplyState {
        if(direction !in listOf(-1,1) || index !in templates.indices || index+direction !in templates.indices)return this
        val next=templates.toMutableList()
        val value=next.removeAt(index)
        next.add(index+direction,value)
        return copy(templates=next)
    }
    fun removed(index:Int):QuickReplyState =
        if(index in templates.indices)copy(templates=templates.filterIndexed{i,_->i!=index})else this
    fun choices(carrier:List<String>):List<String> =
        if(!enabled)emptyList()else (templates+carrier.filter{it.isNotBlank()}).distinct()
    fun effectiveSwipe():QuickSwipeUp=if(enabled)swipeUp else QuickSwipeUp.Answer
}

internal fun defaultQuickReplyTemplates()=listOf(
    "I'll call you right back.",
    "In a meeting. Can I call you later?",
    "On my way. I'll reach out soon.",
    "Can't talk right now. Please text me.",
    "Driving right now. Call you in 15 mins.",
    "Busy at work. Is it urgent?"
)

internal fun validQuickReply(raw:String):String? {
    val value=raw.trim()
    if(value.isBlank()||value.length>160||value.any{it.isISOControl()||Character.getType(it)==Character.FORMAT.toInt()})return null
    return value
}

/** Local prefs only. No writes to the OS template store, contacts, SMS provider or network. */
internal class QuickReplyStore(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("phone-quick-replies-v1",Context.MODE_PRIVATE)
    fun read():QuickReplyState {
        val raw=prefs.getString("v1",null)?:return QuickReplyState()
        val json=JSONObject(raw)
        val enabled=json.get("enabled") as? Boolean ?: error("Invalid quick reply preference")
        val swipe=QuickSwipeUp.valueOf(json.getString("swipeUp"))
        val array=json.getJSONArray("templates")
        val templates=(0 until array.length()).map{array.get(it) as? String ?: error("Invalid quick reply template")}
        return QuickReplyState(enabled,templates,swipe).validated()?:error("Invalid quick reply settings")
    }
    fun write(value:QuickReplyState):Boolean {
        val state=value.validated()?:return false
        val templates=JSONArray()
        state.templates.forEach{templates.put(it)}
        return prefs.edit().putString("v1",JSONObject().put("enabled",state.enabled).put("swipeUp",state.swipeUp.name).put("templates",templates).toString()).commit()
    }
    fun observe(change:()->Unit):AutoCloseable {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->if(key=="v1")change()}
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return AutoCloseable{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
}
