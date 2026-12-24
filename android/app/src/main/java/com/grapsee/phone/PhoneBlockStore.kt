package com.grapsee.phone

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import android.telephony.PhoneNumberUtils
import org.json.JSONObject

internal data class SystemBlockedNumber(val id:Long,val number:String,val normalized:String?)
internal object BlockNumberRules {
    /** Explicit complete ordinary number only. Never normalize modifiers into a blocked address. */
    fun normalized(value:String):String? = DialRules.normalize(value)
}
internal class PhoneBlockStore(private val context:Context) {
    fun available():Boolean=runCatching{
        PhoneRole.isDefault(context)&&BlockedNumberContract.canCurrentUserBlockNumbers(context)
    }.getOrDefault(false)
    private fun requireAccess(){check(available()){ "System blocklist access unavailable" }}
    fun read():List<SystemBlockedNumber>{
        requireAccess()
        val rows=mutableListOf<SystemBlockedNumber>()
        context.contentResolver.query(BlockedNumbers.CONTENT_URI,
            arrayOf(BlockedNumbers.COLUMN_ID,BlockedNumbers.COLUMN_ORIGINAL_NUMBER,BlockedNumbers.COLUMN_E164_NUMBER),
            null,null,null)?.use{cursor->
            while(cursor.moveToNext()){
                val original=cursor.getString(1)?:continue
                rows.add(SystemBlockedNumber(cursor.getLong(0),original, cursor.getString(2)?.let(DialRules::normalize)?:DialRules.normalize(original)))
            }
        }?:error("System blocklist unavailable")
        requireAccess()
        return rows
    }
    @Suppress("DEPRECATION")
    fun add(raw:String):Boolean {
        requireAccess()
        val number=BlockNumberRules.normalized(raw)?:return false
        if(PhoneNumberUtils.isEmergencyNumber(number))return false
        if(BlockedNumberContract.isBlocked(context,number))return true
        requireAccess()
        return context.contentResolver.insert(BlockedNumbers.CONTENT_URI,ContentValues().apply{
            put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER,number)
        })!=null
    }
    fun remove(row:SystemBlockedNumber):Boolean {
        requireAccess()
        return context.contentResolver.delete(BlockedNumbers.CONTENT_URI,
            "${BlockedNumbers.COLUMN_ID} = ? AND ${BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?",arrayOf(row.id.toString(),row.number))>0
    }
}
/** The user's own local flags, never a spam database, identity assertion or external report. */
internal class LocalSpamFlags(context:Context){
    private val prefs=context.getSharedPreferences("phone-manual-spam-flags",Context.MODE_PRIVATE)
    fun read():Map<String,Long>{
        val json=JSONObject(prefs.getString("v1","{}")?:"{}")
        return json.keys().asSequence().mapNotNull{n->if(DialRules.normalize(n)==n) n to json.optLong(n,0) else null}.toMap()
    }
    fun mark(raw:String):Boolean{
        val number=BlockNumberRules.normalized(raw)?:return false
        val current=read().toMutableMap()
        if(number !in current && current.size>=1000)return false
        current[number]=System.currentTimeMillis()
        return persist(current)
    }
    fun remove(number:String):Boolean=persist(read().filterKeys{it!=number})
    private fun persist(value:Map<String,Long>):Boolean{
        val json=JSONObject()
        value.forEach{(n,t)->json.put(n,t)}
        return prefs.edit().putString("v1",json.toString()).commit()
    }
}
