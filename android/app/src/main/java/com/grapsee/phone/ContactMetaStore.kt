package com.grapsee.phone

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

private fun bounded(value:String, max:Int):String? =
    value.takeIf { it.length<=max && it.none { c->c.isISOControl() || Character.getType(c)==Character.FORMAT.toInt() } }?.trim()
private fun validEmail(value:String):String? {
    val v=bounded(value,254)?:return null
    if(v.isEmpty()) return v
    return v.takeIf { Regex("^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+$").matches(it) }
}

data class ContactMeta(
    val label:String="Phone",val group:String="",val secondaryNumber:String="",
    val secondaryLabel:String="",val email:String="",val birthday:String="",val preferredLineKey:String=""
) {
    fun validated():ContactMeta? {
        val l=bounded(label,30)?.ifBlank{"Phone"}?:return null
        val g=bounded(group,40)?:return null
        val input=bounded(secondaryNumber,80)?:return null
        val n=if(input.isBlank()) "" else DialRules.normalize(input)?:return null
        val sl=bounded(secondaryLabel,30)?:return null
        val e=validEmail(email)?:return null
        val b=bounded(birthday,10)?:return null
        if(b.isNotEmpty() && (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(b) || (runCatching { LocalDate.parse(b) }.getOrNull()?.year ?: 0) !in 1..9999)) return null
        val k=bounded(preferredLineKey,512)?:return null
        return ContactMeta(l,g,n,sl,e,b,k)
    }
}
data class LocalPhoneProfile(val name:String="",val email:String="") {
    fun validated():LocalPhoneProfile? { return LocalPhoneProfile(bounded(name,40)?:return null,validEmail(email)?:return null) }
}
internal fun AvailableLine.contactKey():String = handle.componentName.flattenToString()+"|"+handle.id

/** Private, local metadata only; never reads OS contacts or accounts. */
class ContactMetaStore(context:Context) {
    private val prefs=context.getSharedPreferences("phone-contact-meta-v1",Context.MODE_PRIVATE)
    fun read(lines:List<SavedLine>):Map<String,ContactMeta> {
        val raw=JSONObject(prefs.getString("metadata","{}")?:"{}")
        return lines.mapNotNull { line ->
            if(!raw.has(line.number)) return@mapNotNull null
            val o=requireNotNull(raw.optJSONObject(line.number)) {"Invalid stored contact row"}
            val m=ContactMeta(o.optString("label","Phone"),o.optString("group"),o.optString("secondaryNumber"),
                o.optString("secondaryLabel"),o.optString("email"),o.optString("birthday"),o.optString("preferredLineKey"))
            line.number to requireNotNull(m.validated()) {"Invalid stored contact metadata"}
        }.toMap()
    }
    fun write(map:Map<String,ContactMeta>):Boolean {
        if(map.size>DialRules.capacity) return false
        val out=JSONObject()
        for((number,value) in map) {
            if(DialRules.normalize(number)!=number) return false
            val m=value.validated()?:return false
            out.put(number,JSONObject().put("label",m.label).put("group",m.group).put("secondaryNumber",m.secondaryNumber)
                .put("secondaryLabel",m.secondaryLabel).put("email",m.email).put("birthday",m.birthday).put("preferredLineKey",m.preferredLineKey))
        }
        return prefs.edit().putString("metadata",out.toString()).commit()
    }
    fun readProfile():LocalPhoneProfile {
        val o=JSONObject(prefs.getString("profile","{}")?:"{}")
        return requireNotNull(LocalPhoneProfile(o.optString("name"),o.optString("email")).validated()) {"Invalid stored local profile"}
    }
    fun writeProfile(profile:LocalPhoneProfile):Boolean {
        val p=profile.validated()?:return false
        return prefs.edit().putString("profile",JSONObject().put("name",p.name).put("email",p.email).toString()).commit()
    }
}
