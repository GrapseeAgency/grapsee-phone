package com.grapsee.phone

import android.provider.CallLog.Calls
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Metadata from the already-authorized ordinary call log only. Never query a
 * voicemail content URI or pretend ordinary missed calls are voicemail. */
internal fun voicemailEntries(history:List<DisplayCall>?):List<DisplayCall>? =
    history?.filter { it.callType==Calls.VOICEMAIL_TYPE }

@Composable internal fun PhoneVoicemail(
    lines:List<AvailableLine>,history:List<DisplayCall>?,saved:List<SavedLine>,
    ready:Boolean,detail:Boolean,onDetail:(Boolean)->Unit,onBack:()->Unit,
    onCarrier:(AvailableLine)->Unit,onCall:(String)->Unit,onMessage:(String)->Unit,
    onContact:(String)->Unit,onSettings:()->Unit,modifier:Modifier=Modifier
) {
    val p=phonePalette()
    val entries=voicemailEntries(history)
    var filter by rememberSaveable{mutableIntStateOf(2)}
    var query by rememberSaveable{mutableStateOf("")}
    var searching by rememberSaveable{mutableStateOf(false)}
    var selected by remember{mutableStateOf<DisplayCall?>(null)}
    var selectedLineKey by remember{mutableStateOf<String?>(null)}
    var panel by rememberSaveable{mutableStateOf("")}
    val currentEntry=entries.orEmpty().firstOrNull{it==selected}
    val currentLine=lines.firstOrNull{it.contactKey()==selectedLineKey}
    val names=saved.associateBy{it.number}
    fun openLine(line:AvailableLine){ selected=null; selectedLineKey=line.contactKey(); onDetail(true) }
    fun openEntry(entry:DisplayCall){selected=entry;selectedLineKey=null;onDetail(true)}
    LaunchedEffect(detail,entries,lines){
        if(detail && selected!=null && currentEntry==null){selected=null;onDetail(false)}
        if(detail && selectedLineKey!=null && currentLine==null){selectedLineKey=null;onDetail(false)}
    }
    Column(modifier.background(p.page)) {
        Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=7.dp).heightIn(min=50.dp),verticalAlignment=Alignment.CenterVertically){
            VoiceIcon("back","Back",onClick={if(detail)onDetail(false) else onBack()})
            Column(Modifier.weight(1f)){
                Text(if(detail)"Voicemail Detail" else "Voicemail",color=p.ink,fontSize=20.sp,fontWeight=FontWeight.Medium,
                    modifier=Modifier.semantics{heading()})
                if(!detail) Text(if(entries==null)"Carrier voicemail" else "${entries.size} returned history entries",
                    color=p.muted,fontSize=12.sp)
            }
            if(!detail) VoiceIcon("search","Search voicemail",onClick={searching=!searching;if(!searching)query=""})
            if(detail) VoiceIcon("star","Saving voicemail unavailable",onClick={panel="saved"})
            VoiceIcon("overflow","Voicemail options",onClick={panel="options"})
        }
        if(!detail){
            if(searching) OutlinedTextField(query,{query=it.take(120)},Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=5.dp),
                label={Text("Search returned voicemail history")},singleLine=true,
                leadingIcon={PhoneGlyph("search",p.muted,Modifier.size(18.dp))})
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start=15.dp,end=15.dp,bottom=12.dp),
                horizontalArrangement=Arrangement.spacedBy(7.dp)){
                listOf("Unread","Saved","All Voicemails","Transcripts","Blocked/Spam").forEachIndexed{i,label->
                    val active=filter==i
                    val s=RoundedCornerShape(8.dp)
                    Box(Modifier.clip(s).background(if(active)Color(0xFF255EE3) else p.chip)
                        .border(0.7.dp,if(active)Color(0xFF255EE3) else p.border,s)
                        .clickable(role=Role.Tab){filter=i}.heightIn(min=33.dp)
                        .padding(horizontal=10.dp,vertical=7.dp),contentAlignment=Alignment.Center){
                        Text(label,color=if(active)Color.White else p.ink,fontSize=12.sp,fontWeight=FontWeight.Medium)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=5.dp),
            verticalArrangement=Arrangement.spacedBy(13.dp)){
            if(!detail){
                VoiceCard {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
                        PhoneGlyph("voicemail",p.muted,Modifier.size(27.dp))
                        Column(Modifier.weight(1f)){
                            Text("Carrier Voicemail Status",color=p.ink,fontSize=15.sp,fontWeight=FontWeight.Medium)
                            Text(when {
                                !ready->"Choose Grapsee as default and enable calling to detect lines."
                                lines.isEmpty()->"Android returned no calling lines."
                                lines.none{it.voicemail!=null}->"No carrier voicemail number returned."
                                else->"Carrier access available · Visual voicemail not connected"
                            },color=p.muted,fontSize=12.sp)
                        }
                        VoicePill("Greeting","voicemail",onClick={panel="greeting"})
                    }
                    lines.forEach { line->
                        HorizontalDivider(color=p.border,thickness=0.6.dp)
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f).clickable(role=Role.Button){openLine(line)}.padding(vertical=6.dp)){
                                Text(line.label,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                                Text(if(line.voicemail!=null)"Carrier voicemail configured" else "Voicemail number unavailable",color=p.muted,fontSize=12.sp)
                            }
                            VoicePill("Open","phone",enabled=line.voicemail!=null,onClick={onCarrier(line)})
                            VoiceIcon("chevron","Carrier voicemail details",onClick={openLine(line)})
                        }
                    }
                }
                VoiceSection(when(filter){0->"NEW VOICEMAILS";1->"SAVED VOICEMAILS";3->"TRANSCRIPTS";4->"BLOCKED / SPAM";else->"VOICEMAIL HISTORY"})
                val filtered=if(filter==2)entries.orEmpty().filter{
                    val name=names[it.number]?.name?:it.title
                    name.contains(query,true)||it.number.contains(query)||it.detail.contains(query,true)
                }else emptyList()
                if(filtered.isEmpty()) VoiceCard {
                    Text(when(filter){
                        0->"Unread status unavailable"
                        1->"Saved voicemail unavailable"
                        3->"Transcripts unavailable"
                        4->"Voicemail spam classification unavailable"
                        else->if(entries==null)"Voicemail history unavailable" else if(query.isNotBlank())"No matching history entries" else "No voicemail history returned"
                    },color=p.ink,fontSize=15.sp,fontWeight=FontWeight.Medium)
                    Text(if(filter==2)"Android's ordinary call log does not provide a carrier mailbox. Use your configured carrier voicemail to hear or manage messages."
                        else "Visual voicemail access is not connected. Carrier message state, stored audio and transcripts are not exposed to Grapsee.",color=p.muted,fontSize=13.sp)
                }
                filtered.forEach {entry->
                    VoiceCard {
                        Row(Modifier.fillMaxWidth().clickable(role=Role.Button){openEntry(entry)},verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            VoiceAvatar(names[entry.number]?.name?:entry.title,entry.number.isNotBlank())
                            Column(Modifier.weight(1f)){
                                Text(names[entry.number]?.name?:entry.title,color=p.ink,fontWeight=FontWeight.Medium,fontSize=15.sp)
                                Text(listOf(entry.group,entry.detail,entry.carrier).filter{it.isNotBlank()}.joinToString(" · "),color=p.muted,fontSize=12.sp)
                                Text("Audio not provided",color=p.muted,fontSize=12.sp)
                            }
                            PhoneGlyph("voicemail",p.muted,Modifier.size(19.dp))
                        }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                            VoicePill("Call back","phone",Modifier.weight(1f),enabled=entry.number.isNotBlank(),onClick={onCall(entry.number)})
                            VoicePill("Message","message",Modifier.weight(1f),enabled=entry.number.isNotBlank(),onClick={onMessage(entry.number)})
                            VoicePill("More","overflow",Modifier.weight(1f),onClick={openEntry(entry)})
                        }
                    }
                }
            }else {
                VoiceCard {
                    val title=currentEntry?.let{names[it.number]?.name?:it.title}?:currentLine?.label?:"Carrier voicemail"
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        VoiceAvatar(title,currentEntry?.number?.isNotBlank()==true)
                        Column(Modifier.weight(1f)){
                            Text(title,color=p.ink,fontSize=17.sp,fontWeight=FontWeight.Medium)
                            Text(currentEntry?.let{listOf(it.number,it.carrier).filter{v->v.isNotBlank()}.joinToString(" · ")}
                                ?: "Carrier-provided access",color=p.muted,fontSize=12.sp)
                        }
                    }
                    currentEntry?.let{Text(listOf(it.group,it.detail).joinToString(" · "),color=p.muted,fontSize=12.sp)}
                    HorizontalDivider(color=p.border,thickness=0.6.dp)
                    val number=currentEntry?.number.orEmpty()
                    if(number.isNotBlank()){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                            VoiceIcon("phone","Call back",onClick={onCall(number)})
                            VoiceIcon("message","Message",onClick={onMessage(number)})
                            VoiceIcon("video","Video unavailable",onClick={panel="video"})
                            VoiceIcon("person","Contact",onClick={onContact(number)})
                        }
                    }else currentLine?.let{line->
                        VoicePill("Call carrier voicemail","phone",Modifier.fillMaxWidth(),enabled=line.voicemail!=null,onClick={onCarrier(line)})
                    }
                }
                VoiceCard {
                    VoiceSection("VOICEMAIL AUDIO","voicemail")
                    Text("Audio unavailable",color=p.ink,fontWeight=FontWeight.Medium,fontSize=15.sp)
                    Text("Your carrier has not supplied a playable audio file to Grapsee. No audio has been downloaded or recorded.",color=p.muted,fontSize=13.sp)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        VoicePill("Save to device","note",Modifier.weight(1f),enabled=false,onClick={})
                        VoicePill("Share audio","share",Modifier.weight(1f),enabled=false,onClick={})
                        VoicePill("Delete","delete",Modifier.weight(1f),enabled=false,onClick={})
                    }
                }
                VoiceCard {
                    VoiceSection("SMART TRANSCRIPT","note")
                    Text("No transcript available",color=p.ink,fontSize=15.sp,fontWeight=FontWeight.Medium)
                    Text("No local or cloud transcription service is connected. Grapsee does not invent message text.",color=p.muted,fontSize=13.sp)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        VoicePill("Copy text","note",Modifier.weight(1f),enabled=false,onClick={})
                        VoicePill("Report error","info",Modifier.weight(1f),enabled=false,onClick={})
                    }
                }
                VoiceSection("CALENDAR INTEGRATION")
                VoiceCard {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        PhoneGlyph("calendar",p.muted,Modifier.size(20.dp))
                        Text("No message event available",color=p.ink,fontSize=14.sp)
                    }
                    VoicePill("Add to Grapsee Calendar","calendar",Modifier.fillMaxWidth(),enabled=false,onClick={})
                }
                currentEntry?.number?.takeIf{it.isNotBlank()}?.let{number->
                    VoicePill("Call back","phone",Modifier.fillMaxWidth(),onClick={onCall(number)})
                }
                VoicePill("Manage with carrier","voicemail",Modifier.fillMaxWidth(),onClick={panel="greeting"})
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    if(panel.isNotBlank()) PhoneSheet(onDismissRequest={panel=""},title={Text(when(panel){
        "greeting"->"Carrier voicemail";"saved"->"Save voicemail";"video"->"Video call";else->"Voicemail options"
    })},text={
        Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text(when(panel){
                "greeting"->"Greeting, playback and deletion are managed by your carrier. Review the configured voicemail number before a carrier call."
                "saved"->"Saving and starring voicemail requires access to the actual carrier message."
                "video"->"No video service is connected."
                else->"Visual voicemail requires supported carrier provisioning and additional system access. This app currently uses the configured carrier access number only."
            })
            if(panel=="greeting"||panel=="options"){
                lines.filter{it.voicemail!=null}.forEach{line->TextButton(onClick={panel="";onCarrier(line)}){Text("Review voicemail call · ${line.label}")}}
                TextButton(onClick={panel="";onSettings()}){Text("SIM & Calling Line")}
            }
        }
    },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
}

@Composable private fun VoiceCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun VoiceSection(title:String,icon:String?=null){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        if(icon!=null)PhoneGlyph(icon,p.muted,Modifier.size(16.dp))
        Text(title,color=p.muted,fontSize=12.sp,fontWeight=FontWeight.Medium,modifier=Modifier.semantics{heading()})
    }
}
@Composable private fun VoiceIcon(icon:String,label:String,onClick:()->Unit){
    val p=phonePalette()
    IconButton(onClick=onClick,modifier=Modifier.semantics{contentDescription=label}){PhoneGlyph(icon,p.muted,Modifier.size(22.dp))}
}
@Composable private fun VoicePill(label:String,icon:String,modifier:Modifier=Modifier,enabled:Boolean=true,onClick:()->Unit){
    val p=phonePalette()
    OutlinedButton(onClick=onClick,modifier=modifier.heightIn(min=44.dp),enabled=enabled,shape=RoundedCornerShape(22.dp),
        contentPadding=PaddingValues(horizontal=9.dp,vertical=7.dp)){
        PhoneGlyph(icon,if(enabled)p.muted else p.border,Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp));Text(label,fontSize=12.sp)
    }
}
@Composable private fun VoiceAvatar(title:String,known:Boolean){
    val p=phonePalette()
    Box(Modifier.size(36.dp).clip(CircleShape).background(if(known)Color(0xFF147BBB) else p.chip),contentAlignment=Alignment.Center){
        if(known)Text(title.take(1).uppercase(),color=Color.White,fontSize=19.sp) else PhoneGlyph("voicemail",p.muted,Modifier.size(21.dp))
    }
}
