package com.grapsee.phone

import android.provider.CallLog.Calls
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal enum class RecentFilter(val label:String) {
    All("All Calls"), Missed("Missed"), Outgoing("Outgoing"), Incoming("Incoming"), Spam("Spam"), Recorded("Recorded");
    fun accepts(call:DisplayCall):Boolean=when(this) {
        All->true
        Missed->call.callType==Calls.MISSED_TYPE
        Outgoing->call.callType==Calls.OUTGOING_TYPE
        Incoming->call.callType==Calls.INCOMING_TYPE
        Spam,Recorded->false // No classification or recording provider is authorized.
    }
}

internal fun recentRows(calls:List<DisplayCall>?,filter:RecentFilter):List<DisplayCall> =
    calls.orEmpty().filter(filter::accepts).sortedByDescending{it.timestampMillis}

@Composable internal fun PhoneRecentCalls(
    calls:List<DisplayCall>?, onBack:()->Unit,onSearch:()->Unit,onKeypad:()->Unit,
    onCall:(String)->Unit,onInfo:(DisplayCall)->Unit,onSave:(String)->Unit,onBlock:(String)->Unit={},modifier:Modifier=Modifier,warning:String=""
) {
    val p=phonePalette()
    var filter by remember{mutableStateOf(RecentFilter.All)}
    var sheet by remember{mutableStateOf("")}
    val rows=remember(calls,filter){recentRows(calls,filter)}
    val groups=remember(rows){rows.groupBy{it.group.ifBlank{"Older"}}.entries.toList()}
    val missed=calls.orEmpty().count{it.callType==Calls.MISSED_TYPE}
    Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.fillMaxWidth().heightIn(min=62.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
            PhoneListButton("back","Back",onBack)
            Text("Recent Calls",fontSize=20.sp,color=p.ink,fontWeight=FontWeight.SemiBold,
                modifier=Modifier.weight(1f).semantics{heading()})
            PhoneListButton("search","Search calls",onSearch)
            PhoneListButton("overflow","Recent call options",{sheet="options"})
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=7.dp).selectableGroup(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            RecentFilter.entries.forEach{item->
                PhoneListChip(item.label,selected=filter==item,onClick={filter=item},
                    icon=when(item){RecentFilter.Spam->"spam";RecentFilter.Recorded->"voicemail";else->null},
                    count=if(item==RecentFilter.Missed && missed>0)missed else null)
            }
        }
        if(warning.isNotBlank())Text(warning,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(horizontal=14.dp,vertical=4.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=14.dp,end=14.dp,top=2.dp,bottom=78.dp),
                verticalArrangement=Arrangement.spacedBy(13.dp)) {
                if(rows.isEmpty()) item {
                    PhoneListCard {
                        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text(when(filter){
                                RecentFilter.Spam->"Spam classification unavailable"
                                RecentFilter.Recorded->"Recorded calls unavailable"
                                else->if(calls==null)"Call history unavailable" else "No matching calls"
                            },fontSize=15.sp,fontWeight=FontWeight.Medium,color=p.ink)
                            Text(when(filter){
                                RecentFilter.Spam->"No spam detection or reporting service is enabled."
                                RecentFilter.Recorded->"Call audio is not recorded or imported by Grapsee Phone."
                                else->if(calls==null)"Enable authorized call history in Phone setup." else "Calls from this filter will appear here when returned by Android."
                            },fontSize=12.sp,color=p.muted)
                        }
                    }
                } else items(groups) { group->
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(group.key.uppercase(),fontSize=12.sp,fontWeight=FontWeight.Medium,color=p.muted,
                            modifier=Modifier.padding(start=9.dp).semantics{heading()})
                        PhoneListCard {
                            group.value.forEachIndexed{i,row->
                                if(i!=0) HorizontalDivider(color=p.border,thickness=0.6.dp)
                                RecentCallRow(row,onCall,onInfo,onSave,{onBlock(row.number)})
                            }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end=14.dp,bottom=14.dp).size(52.dp)
                .shadow(5.dp,CircleShape).clip(CircleShape).background(Color(0xFF255EE3))
                .clickable(role=Role.Button,onClick=onKeypad).semantics{contentDescription="Open keypad"},
                contentAlignment=Alignment.Center) {
                PhoneGlyph("keypad",Color.White,Modifier.size(30.dp))
            }
        }
    }
    if(sheet.isNotEmpty()) PhoneSheet(onDismissRequest={sheet=""},title={Text(if(sheet=="block")"Block or report" else "Recent Calls")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if(sheet=="block") Text("Blocking and reporting are unavailable. No number was blocked or reported.")
                else {
                    Text("Recent calls reflect only the currently authorized Android call list.")
                    TextButton(onClick={sheet="";onSearch()}){Text("Search recent calls")}
                    Text("System call history is read-only. Recording and spam classification are unavailable.")
                }
            }
        },confirmButton={TextButton(onClick={sheet=""}){Text("Close")}})
}

@Composable private fun RecentCallRow(row:DisplayCall,onCall:(String)->Unit,onInfo:(DisplayCall)->Unit,onSave:(String)->Unit,onBlock:()->Unit) {
    val p=phonePalette()
    val safe=DialRules.normalize(row.number)==row.number
    val missed=row.callType==Calls.MISSED_TYPE
    Column(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=11.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
            PhoneListAvatar(row.initials,known=row.contact,missed=missed,modifier=Modifier.size(36.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(row.title,fontSize=14.sp,fontWeight=FontWeight.Medium,color=p.ink)
                PhoneListCallDetail(row,showGroup=false)
                if(row.carrier.isNotBlank()) Text(row.carrier,fontSize=12.sp,color=p.muted)
            }
            PhoneListButton("phone","Review number", {onCall(row.number)},enabled=safe,circle=true)
            PhoneListButton("info","Call history detail",{onInfo(row)},enabled=safe)
        }
        if(safe && row.actions) Row(Modifier.fillMaxWidth().padding(start=40.dp).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            PhoneListPill("addperson","Add contact",{onSave(row.number)})
            PhoneListPill("block","Block or report",onBlock)
        }
    }
}

@Composable internal fun PhoneListCallDetail(row:DisplayCall,showGroup:Boolean) {
    val p=phonePalette()
    val tone=if(row.callType==Calls.MISSED_TYPE)p.danger else p.muted
    val direction=when(row.callType) {
        Calls.INCOMING_TYPE->"Incoming";Calls.OUTGOING_TYPE->"Outgoing";Calls.MISSED_TYPE->"Missed"
        Calls.REJECTED_TYPE->"Declined";Calls.BLOCKED_TYPE->"Blocked";Calls.VOICEMAIL_TYPE->"Voicemail"
        Calls.ANSWERED_EXTERNALLY_TYPE->"Answered elsewhere";else->"Call"
    }
    val whenCalled=Instant.ofEpochMilli(row.timestampMillis).atZone(ZoneId.systemDefault())
    val time=whenCalled.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    val date=when {
        row.group=="Today" -> if(showGroup)"Today, " else ""
        row.group=="Yesterday" && showGroup -> "Yesterday, "
        else -> whenCalled.format(DateTimeFormatter.ofPattern("EEE, MMM d"))+", "
    }
    val duration=if(row.durationSeconds>0)" · ${formatCallDuration(row.durationSeconds)}" else ""
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        PhoneGlyph(if(row.callType==Calls.OUTGOING_TYPE)"out" else "in",tone,Modifier.size(13.dp))
        Text("$direction · $date$time$duration",color=tone,fontSize=11.5.sp)
    }
}

@Composable internal fun PhoneListCard(content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().shadow(1.dp,shape).clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}

@Composable internal fun PhoneListChip(label:String,selected:Boolean,onClick:()->Unit,icon:String?=null,count:Int?=null) {
    val p=phonePalette();val shape=RoundedCornerShape(8.dp)
    Box {
        Row(Modifier.clip(shape).background(if(selected)Color(0xFF255EE3) else p.chip).border(0.65.dp,if(selected)Color(0xFF255EE3)else p.border,shape)
            .selectable(selected=selected,onClick=onClick,role=Role.Tab).heightIn(min=33.dp)
            .padding(horizontal=10.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            val tone=if(selected)Color.White else p.ink
            if(icon!=null) PhoneGlyph(icon,tone,Modifier.size(13.dp))
            Text(label,fontSize=12.sp,color=tone,fontWeight=FontWeight.Medium)
            if(count!=null) Text(count.toString(),fontSize=10.sp,color=Color.White,
                modifier=Modifier.background(Color(0xFFC13C3C),CircleShape).padding(horizontal=5.dp,vertical=2.dp))
        }
    }
}

@Composable internal fun PhoneListButton(icon:String,description:String,onClick:()->Unit,enabled:Boolean=true,circle:Boolean=false) {
    val p=phonePalette()
    val tone=if(!enabled)p.border else if(circle)p.badgeInk else p.muted
    IconButton(onClick=onClick,enabled=enabled,modifier=Modifier.size(40.dp).semantics{contentDescription=description}) {
        Box(Modifier.size(if(circle)32.dp else 26.dp).clip(CircleShape).then(if(circle)Modifier.background(p.badge)else Modifier),
            contentAlignment=Alignment.Center) {
            if(icon=="info") {
                Box(Modifier.size(21.dp).border(1.7.dp,tone,CircleShape),contentAlignment=Alignment.Center) {
                    Text("i",fontWeight=FontWeight.Bold,color=tone,fontSize=13.sp)
                }
            } else PhoneGlyph(icon,tone,Modifier.size(20.dp))
        }
    }
}

@Composable internal fun PhoneListAvatar(initials:String,known:Boolean,missed:Boolean=false,modifier:Modifier=Modifier.size(35.dp),favorite:Boolean=false) {
    val p=phonePalette()
    val bg=if(missed)p.danger.copy(alpha=0.16f) else if(known)Color(0xFF147BBB) else p.chip
    val ink=if(missed)p.danger else if(known)Color.White else p.muted
    Box(modifier) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(bg).then(if(!known&&!missed)Modifier.border(0.65.dp,p.border,CircleShape)else Modifier),
            contentAlignment=Alignment.Center) {
            Text(initials.take(3).ifBlank{"?"},color=ink,fontSize=16.sp)
        }
        if(favorite) Box(Modifier.align(Alignment.BottomEnd).size(14.dp).background(p.card,CircleShape),contentAlignment=Alignment.Center) {
            PhoneGlyph("star",Color(0xFFE0A830),Modifier.size(12.dp))
        }
    }
}

@Composable private fun PhoneListPill(icon:String,label:String,click:()->Unit) {
    val p=phonePalette()
    Row(Modifier.clip(CircleShape).border(0.65.dp,p.border,CircleShape).clickable(onClick=click,role=Role.Button)
        .heightIn(min=33.dp).padding(horizontal=10.dp,vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {
        PhoneGlyph(icon,p.muted,Modifier.size(15.dp));Text(label,fontSize=11.5.sp,color=p.ink)
    }
}
