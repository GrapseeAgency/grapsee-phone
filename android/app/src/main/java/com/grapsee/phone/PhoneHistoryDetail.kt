package com.grapsee.phone

import android.provider.CallLog.Calls
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun PhoneHistoryDetail(
    entry: DisplayCall, calls: List<DisplayCall>?, onBack: () -> Unit,
    onCall: (String) -> Unit, onMessage: (String) -> Unit, onContact: (String) -> Unit,
    onVideo: ((String) -> Unit)? = null,onBlock:(String)->Unit={},onReport:(String)->Unit={}, modifier: Modifier = Modifier, warning:String=""
) {
    val p = phonePalette()
    val context = LocalContext.current
    val notes = remember(context.applicationContext) { CallNoteStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val number = entry.number.takeIf { DialRules.normalize(it) == it && calls != null }.orEmpty()
    val history = remember(number, calls) { historyRowsFor(number,calls) }
    var note by remember(number) { mutableStateOf("") }
    var noteReady by remember(number) { mutableStateOf(false) }
    var edited by rememberSaveable(number) { mutableStateOf("") }
    var panel by rememberSaveable(number) { mutableStateOf("") }
    var busy by remember(number) { mutableStateOf(false) }
    var notice by remember(number) { mutableStateOf("") }
    LaunchedEffect(number) {
        if (number.isNotBlank()) {
            val result = withContext(Dispatchers.IO) { runCatching { notes.read(number) } }
            result.onSuccess { note = it; noteReady = true }.onFailure { notice = "Call note unavailable." }
        }
    }
    val workflowPage=panel=="note"
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.fillMaxWidth().heightIn(min=60.dp).padding(horizontal=12.dp), verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack, modifier=Modifier.semantics{contentDescription="Back"}) { PhoneGlyph("back",p.muted,Modifier.size(23.dp)) }
            Text("Call History", Modifier.weight(1f).semantics { heading() }, fontSize=20.sp, fontWeight=FontWeight.SemiBold, color=p.ink)
            IconButton(onClick={panel="menu"},modifier=Modifier.semantics{contentDescription="Call history options"}) { PhoneGlyph("overflow",p.muted,Modifier.size(23.dp)) }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(parentScroll).padding(horizontal=14.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            if(warning.isNotBlank()) Text(warning,color=p.danger,fontSize=12.sp)
            if(number.isBlank()) {
                HistoryCard { Text("Call history unavailable",color=p.ink,fontWeight=FontWeight.Medium);Text("No reviewable number or call history access.",color=p.muted) }
            } else {
                HistoryCard {
                    Row(horizontalArrangement=Arrangement.spacedBy(15.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(57.dp).clip(CircleShape).background(Color(0xFF147BBB)),contentAlignment=Alignment.Center) {
                            Text(entry.initials.take(3).ifBlank { "?" },color=Color.White,fontSize=25.sp)
                        }
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                            Text(entry.title,color=p.ink,fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                            Text(number,color=p.muted,fontSize=14.sp)
                            if(entry.carrier.isNotBlank()) Text(entry.carrier,color=p.muted,fontSize=12.sp)
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val compact = maxWidth < 325.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
                        if(compact) {
                            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    HistoryAction("Call",Modifier.weight(1f),true){onCall(number)}
                                    HistoryAction("Message",Modifier.weight(1f)){onMessage(number)}
                                }
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    HistoryAction("Video",Modifier.weight(1f),enabled=onVideo!=null){onVideo?.invoke(number)}
                                    HistoryAction("Contact",Modifier.weight(1f)){onContact(number)}
                                }
                            }
                        } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            HistoryAction("Call",Modifier.weight(1f),true){onCall(number)}
                            HistoryAction("Message",Modifier.weight(1.22f)){onMessage(number)}
                            HistoryAction("Video",Modifier.weight(1f),enabled=onVideo!=null){onVideo?.invoke(number)}
                            HistoryAction("Contact",Modifier.weight(1.15f)){onContact(number)}
                        }
                    }
                    if(onVideo==null) Text("Video calling unavailable on this line.",color=p.muted,fontSize=11.sp)
                }
                Text("CALL HISTORY WITH ${entry.title.uppercase()}",color=p.muted,fontSize=12.sp,modifier=Modifier.padding(start=8.dp))
                HistoryCard {
                    val zone=ZoneId.systemDefault()
                    val today=LocalDate.now(zone)
                    val grouped=history.groupBy { Instant.ofEpochMilli(it.timestampMillis).atZone(zone).toLocalDate() }
                    if(grouped.isEmpty()) Text("No matching calls in the loaded history.",color=p.muted)
                    grouped.entries.forEachIndexed { index,(day,rows)->
                        if(index>0) Spacer(Modifier.height(8.dp))
                        val weekday=when(day){today->"Today";today.minusDays(1)->"Yesterday";else->day.format(DateTimeFormatter.ofPattern("EEEE"))}
                        Text("$weekday · ${day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}",color=p.ink,fontWeight=FontWeight.Medium,fontSize=13.sp)
                        rows.forEachIndexed { i,row->HistoryTimeline(row,i<rows.lastIndex) }
                    }
                }
                HistoryCard {
                    Text("TOTAL LOADED HISTORY",fontSize=12.sp,color=p.muted,fontWeight=FontWeight.Medium)
                    Text("${history.size} calls · Total duration: ${formatCallDuration(history.sumOf{it.durationSeconds})}",color=p.ink,fontSize=14.sp)
                    Text("${history.count{it.callType==Calls.OUTGOING_TYPE}} Outgoing · ${history.count{it.callType==Calls.INCOMING_TYPE}} Incoming · ${history.count{it.callType==Calls.MISSED_TYPE}} Missed",color=p.muted,fontSize=12.sp)
                    Text("Recent device history only; older calls may not be loaded.",color=p.muted,fontSize=11.sp)
                }
                if(noteReady && note.isNotBlank()) HistoryCard {
                    Text("CALL NOTE",color=p.muted,fontSize=12.sp)
                    Text(note,color=p.ink)
                }
                if(notice.isNotBlank()) Text(notice,color=p.danger)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={panel="clear"},modifier=Modifier.weight(1.4f),shape=RoundedCornerShape(8.dp),contentPadding=PaddingValues(7.dp)) {
                        Text("Clear call history for this number",color=p.danger,fontSize=12.sp)
                    }
                    OutlinedButton(onClick={edited=note;panel="note"},modifier=Modifier.weight(1f),enabled=noteReady,shape=RoundedCornerShape(8.dp),contentPadding=PaddingValues(7.dp)) {
                        PhoneGlyph("note",p.muted,Modifier.size(15.dp));Spacer(Modifier.width(4.dp));Text(if(note.isBlank()) "Add call note" else "Edit call note",fontSize=12.sp)
                    }
                }
            }
        }
    }
    if(panel.isNotBlank()) PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,
        onDismissRequest={if(!busy)panel=""},
        title={Text(when(panel){"note"->"Call note";"clear"->"Clear call history";else->"Call history"})},
        text={
            when(panel) {
                "note" -> Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Private to this device. Saving does not change the Android call log.")
                    PhoneTactileField(edited,{if(it.length<=4000)edited=it},"Note","Write a private call note",minLines=3,maxLines=6,enabled=!busy)
                    if(notice.isNotBlank()) Text(notice,color=p.danger)
                }
                "clear" -> Text("System call history is read-only here. No calls have been removed. Manage it in a supported system phone application.")
                else -> Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Text("This view reflects the recent call records returned by Android. Call recording and unsupported video services are not available.")
                    if(number.isNotBlank()){
                        TextButton(onClick={panel="";onBlock(number)}){Text("Review system block")}
                        TextButton(onClick={panel="";onReport(number)}){Text("Flag locally as spam")}
                    }
                }
            }
        },
        confirmButton={
            if(panel=="note") PhoneEditorAction("Save",enabled=!busy,onClick={
                if(number.isBlank()||busy||!PhoneHistory.canRead(context))return@PhoneEditorAction
                busy=true
                val value=edited
                scope.launch {
                    val saved=withContext(Dispatchers.IO){runCatching{notes.save(number,value)}.getOrDefault(false)}
                    if(saved){note=value;panel="";notice=""}else notice="Could not save the call note."
                    busy=false
                }
            })
            else TextButton(onClick={panel=""}){Text("Close")}
        },
        dismissButton={if(panel=="note")TextButton(onClick={panel=""},enabled=!busy){Text("Cancel")}}
    )
}

@Composable private fun HistoryCard(content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette()
    val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().shadow(1.dp,shape).background(p.card,shape).border(0.8.dp,p.border,shape).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
}

@Composable private fun HistoryAction(title:String,modifier:Modifier=Modifier,primary:Boolean=false,enabled:Boolean=true,click:()->Unit) {
    val p=phonePalette()
    if(primary) Button(onClick=click,modifier=modifier.heightIn(min=42.dp),enabled=enabled,
        contentPadding=PaddingValues(5.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF255EE3),contentColor=Color.White)) {
        PhoneGlyph("phone",Color.White,Modifier.size(15.dp));Spacer(Modifier.width(4.dp));Text(title,fontSize=12.sp)
    } else OutlinedButton(onClick=click,modifier=modifier.heightIn(min=42.dp),enabled=enabled,contentPadding=PaddingValues(5.dp)) {
        val tone=if(enabled)p.ink else p.muted
        DetailIcon(title,tone)
        Spacer(Modifier.width(4.dp))
        Text(title,fontSize=12.sp,color=tone)
    }
}

@Composable private fun DetailIcon(name:String,tone:Color) {
    PhoneGlyph(when(name){"Message"->"message";"Video"->"video";else->"addperson"},tone,Modifier.size(15.dp))
}

@Composable private fun HistoryTimeline(row:DisplayCall,continuation:Boolean) {
    val p=phonePalette()
    val day=Instant.ofEpochMilli(row.timestampMillis).atZone(ZoneId.systemDefault())
    val time=day.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    val type=when(row.callType){
        Calls.OUTGOING_TYPE->"Outgoing";Calls.INCOMING_TYPE->"Incoming";Calls.MISSED_TYPE->"Missed"
        Calls.REJECTED_TYPE->"Declined";Calls.BLOCKED_TYPE->"Blocked";Calls.VOICEMAIL_TYPE->"Voicemail"
        Calls.ANSWERED_EXTERNALLY_TYPE->"Answered elsewhere";else->"Call"
    }
    val status=when(row.callType) {
        Calls.MISSED_TYPE->"Missed";Calls.REJECTED_TYPE->"Declined";Calls.BLOCKED_TYPE->"Blocked"
        Calls.VOICEMAIL_TYPE->"Voicemail";Calls.ANSWERED_EXTERNALLY_TYPE->"Answered elsewhere"
        else->if(row.durationSeconds>0)"Completed" else "No duration"
    }
    val tone=if(row.missed)p.danger else p.ink
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.Top) {
        Text(time,color=p.muted,fontSize=11.sp,modifier=Modifier.weight(0.9f))
        Column(Modifier.width(10.dp).padding(top=4.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Box(Modifier.size(7.dp).background(if(row.missed)p.danger else p.muted,CircleShape))
            if(continuation)Box(Modifier.padding(top=2.dp).width(1.dp).height(31.dp).background(p.border))
        }
        Column(Modifier.weight(2f)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                PhoneGlyph(if(row.outgoing)"out" else "in",tone,Modifier.size(13.dp))
                Text("$type · ${formatCallDuration(row.durationSeconds)}",color=tone,fontSize=13.sp)
            }
            if(row.carrier.isNotBlank())Text(row.carrier,color=p.muted,fontSize=11.sp)
        }
        Text(status,color=if(row.missed)p.danger else p.muted,fontSize=11.sp,modifier=Modifier.weight(0.9f))
    }
}

internal fun formatCallDuration(seconds:Long):String {
    val value=seconds.coerceAtLeast(0)
    val hours=value/3600
    val minutes=value/60%60
    val secs=value%60
    return buildString {
        if(hours>0) append("${hours}h ")
        if(minutes>0) append("${minutes}m ")
        append("${secs}s")
    }
}

/** Only reviewable exact numbers, newest first; private/unavailable rows never become a group. */
internal fun historyRowsFor(number:String,calls:List<DisplayCall>?):List<DisplayCall> =
    if(DialRules.normalize(number)!=number) emptyList()
    else calls.orEmpty().filter { it.number==number }.sortedByDescending { it.timestampMillis }
