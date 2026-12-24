package com.grapsee.phone

import android.content.Context
import java.security.MessageDigest

/** User-authored notes only. No system call-log mutation, sync or automatic number import. */
internal class CallNoteStore(context: Context) {
    private val storage = context.getSharedPreferences("phone-call-notes-v1", Context.MODE_PRIVATE)
    private fun key(number: String): String {
        require(DialRules.normalize(number) == number)
        return MessageDigest.getInstance("SHA-256").digest(number.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
    fun read(number: String): String = storage.getString(key(number), "").orEmpty()
    fun save(number: String, text: String): Boolean {
        require(text.length <= 4000)
        val edit = storage.edit()
        if (text.isEmpty()) edit.remove(key(number)) else edit.putString(key(number), text)
        return edit.commit()
    }
}
