package com.grapsee.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog.Calls
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Read-only snapshot. No writes, persistence, uploads, contact lookup or background observation. */
object PhoneHistory {
    private const val limit = 200
    fun canRead(context: Context): Boolean = PhoneRole.isDefault(context) &&
        context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    /** Must run off the main thread. Null cursor or role/permission loss is not an empty call log. */
    fun read(context: Context): List<DisplayCall> {
        check(canRead(context)) { "Call history access unavailable" }
        val uri = Calls.CONTENT_URI.buildUpon().appendQueryParameter(Calls.LIMIT_PARAM_KEY, limit.toString()).build()
        val columns = arrayOf(Calls.NUMBER, Calls.CACHED_NAME, Calls.DATE, Calls.TYPE, Calls.NUMBER_PRESENTATION)
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        val rows = mutableListOf<DisplayCall>()
        val cursor = context.contentResolver.query(uri, columns, null, null, "${Calls.DATE} DESC")
            ?: error("Call history provider unavailable")
        cursor.use {
            while (rows.size < limit && it.moveToNext()) {
                check(canRead(context)) { "Call history access unavailable" }
                val visible = it.getInt(4) == Calls.PRESENTATION_ALLOWED
                val providerNumber = if (visible) it.getString(0).orEmpty() else ""
                val raw = providerNumber.take(80)
                val name = if (visible) it.getString(1).orEmpty().trim().take(80) else ""
                val safe = if (visible) DialRules.normalize(providerNumber).orEmpty() else ""
                val date = Instant.ofEpochMilli(it.getLong(2)).atZone(zone)
                val type = it.getInt(3)
                val outgoing = type == Calls.OUTGOING_TYPE
                val missed = type == Calls.MISSED_TYPE
                val direction = when (type) {
                    Calls.INCOMING_TYPE -> "Incoming"
                    Calls.OUTGOING_TYPE -> "Outgoing"
                    Calls.MISSED_TYPE -> "Missed"
                    Calls.REJECTED_TYPE -> "Declined"
                    Calls.BLOCKED_TYPE -> "Blocked"
                    Calls.VOICEMAIL_TYPE -> "Voicemail"
                    Calls.ANSWERED_EXTERNALLY_TYPE -> "Answered elsewhere"
                    else -> "Call"
                }
                val group = when (date.toLocalDate()) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    else -> "Older"
                }
                val time = if (group == "Older") "${dateFormat.format(date)} · ${timeFormat.format(date)}"
                    else timeFormat.format(date)
                val title = name.ifBlank { raw.ifBlank { "Private or unknown number" } }
                rows += DisplayCall(
                    number = safe, title = title, detail = "$direction · $time", carrier = "",
                    group = group, initials = if (name.isNotBlank()) name.take(1).uppercase() else if (safe.isNotBlank()) safe.take(3) else "?",
                    outgoing = outgoing, missed = missed, spam = false, contact = name.isNotBlank(), actions = false
                )
            }
        }
        check(canRead(context)) { "Call history access unavailable" }
        return rows.toList()
    }
}
