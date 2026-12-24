package com.grapsee.phone

import android.provider.CallLog.Calls
import java.time.Instant

/** Export only the already authorized DisplayCall snapshot, with no further provider query.
 * Spreadsheet-safe text numbers preserve leading +/0; private and invalid numbers stay blank.
 * Names, cached caller identity, account handles, notes and arbitrary strings are omitted. */
internal fun phoneHistoryCsv(rows:List<DisplayCall>):String=buildString{
    append("displayed_number_text,timestamp_utc,call_type,duration_seconds\r\n")
    for(row in rows.take(200)){
        val number=row.number.takeIf{DialRules.normalize(it)==it}.orEmpty()
        val type=when(row.callType){
            Calls.INCOMING_TYPE->"incoming";Calls.OUTGOING_TYPE->"outgoing";Calls.MISSED_TYPE->"missed"
            Calls.REJECTED_TYPE->"declined";Calls.BLOCKED_TYPE->"blocked";Calls.VOICEMAIL_TYPE->"voicemail"
            Calls.ANSWERED_EXTERNALLY_TYPE->"answered_elsewhere";else->"other"
        }
        // Only exact normalized digits and optional leading + can enter this field.
        if(number.isNotBlank())append('"').append('\'').append(number).append('"')
        append(',').append(Instant.ofEpochMilli(row.timestampMillis)).append(',').append(type).append(',')
            .append(row.durationSeconds.coerceAtLeast(0)).append("\r\n")
    }
}

/** Explicitly allowlisted nonpersonal settings summary, not a backup of contacts,
 * custom message bodies, account identifiers, phone numbers or flags. */
internal fun phoneSettingsJson(routing:PhoneRoutingState,interaction:PhoneInteractionState,quick:QuickReplyState,warnings:Boolean):String =
    """{"schema":1,"routingMode":"${if(routing.defaultLineKey.isBlank())"ask" else "app_preference"}","rememberLine":${routing.rememberPerContact},"workRuleConfigured":${routing.workLineKey.isNotBlank()},"keypadTones":${interaction.keypadTones},"haptics":"${interaction.haptic.name}","largeDialpad":${interaction.largeDialpad},"holdToAnswer":${interaction.holdToAnswer},"quickReplies":${quick.enabled},"swipeUp":"${quick.swipeUp.name}","localSpamWarnings":$warnings}"""
