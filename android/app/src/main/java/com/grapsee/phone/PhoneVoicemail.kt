package com.grapsee.phone

import android.provider.CallLog.Calls
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Metadata from the already-authorized ordinary call log only. Never query a
 * voicemail content URI or pretend ordinary missed calls are voicemail. */
internal fun voicemailEntries(history:List<DisplayCall>?):List<DisplayCall>? =
    history?.filter { it.callType==Calls.VOICEMAIL_TYPE }

/** Reference artboard 672 × 1456; at 390dp the outer x=25px inset is 14.5dp,
 * radius=21px is 12dp, chip height=45px is 26dp, card inset=25px is 14.5dp.
 * Native system bars are not recreated or included in these content anchors. */
@Composable internal fun PhoneVoicemail(
    lines:List<AvailableLine>,history:List<DisplayCall>?,saved:List<SavedLine>,
    ready:Boolean,detail:Boolean,onDetail:(Boolean)->Unit,onBack:()->Unit,
    onCarrier:(AvailableLine)->Unit,onCall:(String)->Unit,onMessage:(String)->Unit,
    onContact:(String)->Unit,onSettings:()->Unit,modifier:Modifier=Modifier,onSubpageChanged:(Boolean)->Unit={}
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
    val inboxScroll=rememberScrollState()
    val detailScroll=rememberScrollState()
    val scrollScope=rememberCoroutineScope()
    fun openLine(line:AvailableLine){scrollScope.launch{detailScroll.scrollTo(0)};selected=null;selectedLineKey=line.contactKey();onDetail(true)}
    fun openEntry(entry:DisplayCall){scrollScope.launch{detailScroll.scrollTo(0)};selected=entry;selectedLineKey=null;onDetail(true)}
    fun openStatus(){scrollScope.launch{detailScroll.scrollTo(0)};selected=null;selectedLineKey=lines.singleOrNull()?.contactKey();onDetail(true)}
    LaunchedEffect(detail,entries,lines){
        if(detail && selected!=null && currentEntry==null){selected=null;onDetail(false)}
        if(detail && selectedLineKey!=null && currentLine==null){selectedLineKey=null;onDetail(false)}
    }
    val visible=entries.orEmpty().filter{
        query.isBlank() || phoneSearchMatches(query,names[it.number]?.name?:it.title,it.number,it.detail,it.carrier)
    }
    val workflowPage=panel=="greeting"
    DisposableEffect(workflowPage){onSubpageChanged(workflowPage);onDispose{onSubpageChanged(false)}}
    if(!workflowPage) Column(modifier.background(p.page).testTag(if(detail)"voicemailDetail" else "voicemailInbox")){
        // Inbox title is left-aligned; only the detail page has a back arrow.
        Row(Modifier.fillMaxWidth().heightIn(min=if(detail)65.dp else 76.dp)
            .padding(start=if(detail)4.dp else 14.5.dp,end=5.dp,top=if(detail)0.dp else 12.dp,bottom=8.dp),
            verticalAlignment=Alignment.CenterVertically){
            if(detail)VoiceIcon("back","Back",onClick={onDetail(false)})
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                Text(if(detail)"Voicemail Detail" else "Voicemail",color=p.ink,fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium,
                    modifier=Modifier.semantics{heading()})
                if(!detail) Text(if(entries==null)"Carrier voicemail" else "${entries.size} history entries",
                    color=p.muted,fontSize=11.sp,lineHeight=14.sp)
            }
            if(!detail)VoiceIcon("search","Search voicemail",onClick={searching=!searching;if(searching)filter=2 else query=""})
            else VoiceIcon("star","Saving voicemail unavailable",onClick={panel="saved"})
            VoiceIcon("overflow","Voicemail options",onClick={panel="options"})
        }
        if(!detail){
            if(searching)OutlinedTextField(query,{query=it.take(120)},Modifier.fillMaxWidth().padding(horizontal=14.5.dp,vertical=5.dp),
                label={Text("Search returned voicemail history")},singleLine=true,
                leadingIcon={PhoneGlyph("search",p.muted,Modifier.size(18.dp))},shape=RoundedCornerShape(9.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start=14.5.dp,end=14.5.dp,bottom=14.dp),
                horizontalArrangement=Arrangement.spacedBy(7.dp)){
                listOf("Unread","Saved","All Voicemails","Transcripts","Blocked/Spam").forEachIndexed{i,label->
                    val active=filter==i;val shape=RoundedCornerShape(8.dp)
                    Box(Modifier.heightIn(min=32.dp).selectable(active,onClick={filter=i},role=Role.Tab),
                        contentAlignment=Alignment.Center){
                        Box(Modifier.clip(shape).background(if(active)Color(0xFF255EE3) else p.chip)
                            .border(0.7.dp,if(active)Color(0xFF255EE3) else p.border,shape)
                            .heightIn(min=26.dp).padding(horizontal=8.dp,vertical=5.dp),contentAlignment=Alignment.Center){
                            Text(label,color=if(active)Color.White else p.ink,fontSize=11.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium)
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(if(detail)detailScroll else inboxScroll).padding(horizontal=14.5.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)){
            if(!detail){
                VoiceCard(minHeight=73){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
                        PhoneGlyph("voicemail",p.muted,Modifier.size(22.dp))
                        Column(Modifier.weight(1f).clickable(role=Role.Button){openStatus()}) {
                            VoiceTitle("Carrier Voicemail Status")
                            Text(when {
                                !ready->"Choose default Phone and enable calling."
                                lines.isEmpty()->"No calling lines returned by Android."
                                lines.none{it.voicemail!=null}->"Carrier access number unavailable."
                                else->"Carrier access available · Visual voicemail not connected"
                            },color=p.muted,fontSize=11.sp,lineHeight=14.sp)
                        }
                        VoicePill("Greeting","speaker",onClick={panel="greeting"})
                    }
                    if(lines.isNotEmpty()){
                        lines.forEach{line->
                            HorizontalDivider(color=p.border,thickness=0.6.dp)
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f).clickable(role=Role.Button){openLine(line)}.padding(vertical=3.dp)){
                                    VoiceTitle(line.label)
                                    Text(if(line.voicemail!=null)"Carrier access configured" else "Voicemail number unavailable",color=p.muted,fontSize=11.sp,lineHeight=14.sp)
                                }
                                VoicePill("Call","phone",enabled=line.voicemail!=null,onClick={onCarrier(line)})
                                VoiceIcon("chevron","Carrier voicemail details",onClick={openLine(line)})
                            }
                        }
                    }
                }
                VoiceSection(when(filter){0->"NEW VOICEMAILS";1->"SAVED VOICEMAILS";3->"TRANSCRIPTS";4->"BLOCKED / SPAM";else->"VOICEMAIL HISTORY"})
                // The design has grouped new/saved rows. Unread or saved status cannot be inferred
                // from an ordinary call-log entry, so the empty sections are explicit.
                if(filter==2 && visible.isNotEmpty()){
                    VoiceCard{
                        visible.forEachIndexed{i,entry->
                            if(i>0)HorizontalDivider(color=p.border,thickness=0.55.dp)
                            Row(Modifier.fillMaxWidth().clickable(role=Role.Button){openEntry(entry)},verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(14.dp)){
                                VoiceAvatar(names[entry.number]?.name?:entry.title,entry.contact||names.containsKey(entry.number))
                                Column(Modifier.weight(1f)){
                                    VoiceTitle(names[entry.number]?.name?:entry.title)
                                    Text(listOf(entry.group,entry.detail,entry.carrier).filter{it.isNotBlank()}.joinToString(" · "),fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
                                    Text("Audio not provided",fontSize=11.sp,lineHeight=14.sp,color=p.muted)
                                }
                                VoiceIcon("voicemail","Voicemail detail",onClick={openEntry(entry)})
                            }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                VoicePill("Call back","phone",Modifier.weight(1f),enabled=entry.number.isNotBlank(),onClick={onCall(entry.number)})
                                VoicePill("Message","message",Modifier.weight(1f),enabled=entry.number.isNotBlank(),onClick={onMessage(entry.number)})
                            }
                        }
                    }
                }else VoiceCard(minHeight=86){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)){
                        VoiceAvatar("",false)
                        Column(Modifier.weight(1f)){
                            VoiceTitle(when(filter){
                                0->"Unread status unavailable"
                                1->"Saved voicemail unavailable"
                                3->"Transcripts unavailable"
                                4->"Voicemail spam status unavailable"
                                else->if(entries==null)"Voicemail history unavailable" else if(query.isNotBlank())"No matching history entries" else "No voicemail history returned"
                            })
                            Text(if(filter==2)"Use your carrier mailbox to hear or manage messages."
                                else "Carrier message state is not exposed to Grapsee.",color=p.muted,fontSize=11.sp,lineHeight=15.sp)
                        }
                        VoiceIcon("chevron","Voicemail detail availability",onClick={openStatus()})
                    }
                    if(filter==0 || filter==1)VoiceUnavailableAudio(compact=true)
                    if(filter==0 || filter==1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        VoicePill("Carrier mailbox","voicemail",Modifier.weight(1f),onClick={panel="greeting"})
                        VoicePill("More","overflow",Modifier.weight(1f),onClick={openStatus()})
                    }
                    if(filter!=2 && visible.isNotEmpty()) TextButton(onClick={filter=2}){Text("View returned history")}
                }
                if(filter==0){
                    VoiceSection("SAVED VOICEMAILS")
                    VoiceCard(minHeight=70){
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            VoiceAvatar("",false)
                            Column(Modifier.weight(1f)){
                                VoiceTitle("Saved status unavailable")
                                Text("Manage saved messages in your carrier mailbox.",color=p.muted,fontSize=11.sp,lineHeight=14.sp)
                            }
                            VoiceIcon("star","Save availability",onClick={panel="saved"})
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }else{
                VoiceCard(minHeight=143){
                    val title=currentEntry?.let{names[it.number]?.name?:it.title}?:currentLine?.label?:"Carrier voicemail"
                    val number=currentEntry?.number.orEmpty()
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                        VoiceAvatar(title,currentEntry?.let{it.contact||names.containsKey(it.number)}==true)
                        Column(Modifier.weight(1f)){
                            VoiceTitle(title)
                            Text(currentEntry?.let{listOf(it.number,it.carrier).filter{v->v.isNotBlank()}.joinToString(" · ")}
                                ?: "Carrier-managed mailbox",fontSize=11.sp,lineHeight=15.sp,color=p.muted)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(currentEntry?.let{listOf(it.group,it.detail).joinToString(" · ")}
                        ?: "Message details are not provided to Grapsee.",fontSize=11.sp,lineHeight=15.sp,color=p.muted)
                    Spacer(Modifier.height(3.dp));HorizontalDivider(color=p.border,thickness=0.6.dp)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        VoiceIcon("phone","Call back",enabled=number.isNotBlank(),onClick={onCall(number)})
                        VoiceIcon("message","Message",enabled=number.isNotBlank(),onClick={onMessage(number)})
                        VoiceIcon("video","Video unavailable",enabled=false,onClick={})
                        VoiceIcon("person","Contact",enabled=number.isNotBlank(),onClick={onContact(number)})
                    }
                }
                VoiceCard(minHeight=201){
                    VoiceSection("VOICEMAIL AUDIO","voicemail",inset=false)
                    VoiceUnavailableAudio(compact=false)
                    HorizontalDivider(color=p.border,thickness=0.6.dp)
                    VoiceMediaActions()
                }
                VoiceCard(minHeight=180){
                    VoiceSection("SMART TRANSCRIPT","sparkles",inset=false)
                    Spacer(Modifier.height(3.dp))
                    Text("No transcript available",color=p.ink,fontSize=13.sp,lineHeight=19.sp,fontWeight=FontWeight.Medium)
                    Text("No voicemail recording or transcript has been supplied by the carrier.",color=p.muted,fontSize=12.sp,lineHeight=17.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        PhoneGlyph("info",p.muted,Modifier.size(14.dp));Text("Transcription unavailable",color=p.muted,fontSize=11.sp)
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        VoicePill("Copy text","copy",Modifier.weight(1f),enabled=false,outlined=false,onClick={})
                        VoicePill("Report error","flag",Modifier.weight(1f),enabled=false,outlined=false,onClick={})
                    }
                }
                VoiceSection("CALENDAR INTEGRATION")
                VoiceCard(minHeight=85){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        PhoneGlyph("calendar",p.muted,Modifier.size(17.dp))
                        Text("No message event available",color=p.ink,fontSize=13.sp,lineHeight=17.sp)
                    }
                    Box(Modifier.fillMaxWidth().heightIn(min=34.dp).clip(RoundedCornerShape(8.dp)).background(p.badge.copy(alpha=0.55f)),
                        contentAlignment=Alignment.Center){
                        Row(Modifier.padding(7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            PhoneGlyph("calendar",p.muted,Modifier.size(16.dp))
                            Text("Add to Grapsee Calendar",color=p.muted,fontSize=12.sp,lineHeight=16.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(bottom=8.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    VoicePill(if(currentEntry?.number?.isNotBlank()==true)"Call back" else "Carrier mailbox","phone",Modifier.weight(1f),tone=p.accent,rect=true,
                        onClick={currentEntry?.number?.takeIf{it.isNotBlank()}?.let{onCall(it)}?:run{currentLine?.takeIf{it.voicemail!=null}?.let(onCarrier)?:run{panel="greeting"}}})
                    VoicePill("Delete voicemail","delete",Modifier.weight(1f),enabled=false,rect=true,tone=p.danger,onClick={})
                }
            }
        }
    }
    if(panel.isNotBlank())PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={panel=""},title={Text(when(panel){"greeting"->"Carrier voicemail";"saved"->"Save voicemail";else->"Voicemail options"})},text={
        Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text(when(panel){
                "greeting"->"Greeting, playback and deletion are managed by your carrier. Review the configured voicemail number before calling."
                "saved"->"Saving and starring voicemail require access to the actual carrier message."
                else->"Visual voicemail requires supported carrier provisioning and additional system access. No carrier content is read here."
            })
            if(panel!="saved"){
                lines.filter{it.voicemail!=null}.forEach{line->TextButton(onClick={panel="";onCarrier(line)}){Text("Review voicemail call · ${line.label}")}}
                TextButton(onClick={panel="";onSettings()}){Text("SIM & Calling Line")}
                if(!detail)TextButton(onClick={panel="";onBack()}){Text("Back to Phone")}
            }
        }
    },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
}

@Composable private fun VoiceUnavailableAudio(compact:Boolean){
    val p=phonePalette()
    val shape=RoundedCornerShape(10.dp)
    Column(Modifier.fillMaxWidth().then(if(compact)Modifier.clip(shape).background(p.chip.copy(alpha=0.35f)).border(0.6.dp,p.border,shape).padding(10.dp) else Modifier.padding(vertical=4.dp)),
        verticalArrangement=Arrangement.spacedBy(if(compact)7.dp else 13.dp)){
        // A neutral unavailable track, never a fabricated waveform, duration or playhead.
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            VoicePlayButton(size=if(compact)24 else 30)
            Text("Audio unavailable",color=p.muted,fontSize=11.sp,lineHeight=15.sp,modifier=Modifier.weight(1f))
            VoiceGlyph("speaker",p.muted,Modifier.size(16.dp))
        }
        if(!compact){
            Box(Modifier.fillMaxWidth().heightIn(min=27.dp),contentAlignment=Alignment.Center){
                Canvas(Modifier.fillMaxWidth().height(2.dp)){drawLine(p.border,Offset.Zero,Offset(size.width,0f),strokeWidth=2f)}
            }
            BoxWithConstraints(Modifier.fillMaxWidth()){
                val narrow=maxWidth<300.dp||LocalDensity.current.fontScale>1.2f
                Column {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                        if(!narrow)VoicePill("Speed","down",enabled=false,onClick={})
                        VoiceIcon("skipback","Rewind unavailable",enabled=false,onClick={})
                        VoicePlayButton(size=44)
                        VoiceIcon("skipforward","Skip unavailable",enabled=false,onClick={})
                        if(!narrow)VoicePill("Speaker","speaker",enabled=false,onClick={})
                    }
                    if(narrow)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                        VoicePill("Speed","down",enabled=false,onClick={});VoicePill("Speaker","speaker",enabled=false,onClick={})
                    }
                }
            }
        }
        Text("Use carrier voicemail for playback.",fontSize=11.sp,lineHeight=15.sp,color=p.muted)
    }
}

@Composable private fun VoiceMediaActions(){
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val narrow=maxWidth<300.dp||LocalDensity.current.fontScale>1.2f
        if(narrow)Column {
            Row(Modifier.fillMaxWidth()){
                VoicePill("Save to device","save",Modifier.weight(1f),enabled=false,outlined=false,onClick={})
                VoicePill("Share audio","share",Modifier.weight(1f),enabled=false,outlined=false,onClick={})
            }
            VoicePill("Delete","delete",Modifier.fillMaxWidth(),enabled=false,outlined=false,onClick={})
        }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            VoicePill("Save to device","save",Modifier.weight(1.2f),enabled=false,outlined=false,onClick={})
            VoicePill("Share audio","share",Modifier.weight(1f),enabled=false,outlined=false,onClick={})
            VoicePill("Delete","delete",Modifier.weight(0.7f),enabled=false,outlined=false,onClick={})
        }
    }
}
@Composable private fun VoiceCard(minHeight:Int=0,content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().heightIn(min=minHeight.dp).clip(shape).background(p.card).border(0.65.dp,p.border,shape).padding(14.5.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp),content=content)
}
@Composable private fun VoiceTitle(title:String){
    Text(title,color=phonePalette().ink,fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium)
}
@Composable private fun VoiceSection(title:String,icon:String?=null,inset:Boolean=true){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().padding(start=if(inset)9.dp else 0.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
        if(icon!=null)VoiceGlyph(icon,p.muted,Modifier.size(15.dp))
        Text(title,color=p.muted,fontSize=11.5.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium,modifier=Modifier.semantics{heading()})
    }
}
@Composable private fun VoiceIcon(icon:String,label:String,enabled:Boolean=true,onClick:()->Unit){
    val p=phonePalette()
    IconButton(onClick=onClick,enabled=enabled,modifier=Modifier.semantics{contentDescription=label}){
        VoiceGlyph(icon,if(enabled)p.muted else p.muted.copy(alpha=0.58f),Modifier.size(21.dp))
    }
}
@Composable private fun VoicePill(label:String,icon:String,modifier:Modifier=Modifier,enabled:Boolean=true,outlined:Boolean=true,rect:Boolean=false,tone:Color=phonePalette().muted,onClick:()->Unit){
    val p=phonePalette();val shape=if(rect)RoundedCornerShape(7.dp) else CircleShape
    Box(modifier.heightIn(min=44.dp).clickable(enabled=enabled,role=Role.Button,onClick=onClick),contentAlignment=Alignment.Center){
        Row(Modifier.then(if(outlined)Modifier.border(0.7.dp,p.border,shape) else Modifier)
            .heightIn(min=if(rect)32.dp else 26.dp).padding(horizontal=7.dp,vertical=4.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            VoiceGlyph(icon,if(enabled)tone else p.muted.copy(alpha=0.6f),Modifier.size(14.dp))
            Text(label,color=if(enabled)if(rect)tone else p.ink else p.muted,fontSize=11.sp,lineHeight=15.sp,textAlign=TextAlign.Center)
        }
    }
}
@Composable private fun VoiceAvatar(title:String,known:Boolean){
    val p=phonePalette()
    Box(Modifier.size(35.dp).clip(CircleShape).background(if(known)Color(0xFF147BC5) else p.chip).border(0.6.dp,p.border,CircleShape),contentAlignment=Alignment.Center){
        if(known)Text(title.take(1).uppercase(),color=Color.White,fontSize=19.sp)else PhoneGlyph("voicemail",p.muted,Modifier.size(20.dp))
    }
}
@Composable private fun VoicePlayButton(size:Int){
    val p=phonePalette()
    Box(Modifier.size(size.dp).clip(CircleShape).background(p.badge).semantics{contentDescription="Playback unavailable"},contentAlignment=Alignment.Center){
        VoiceGlyph("play",p.muted,Modifier.size((size*0.5f).dp))
    }
}
/** Small authored transport glyphs preserve the reference silhouettes. */
@Composable private fun VoiceGlyph(name:String,color:Color,modifier:Modifier=Modifier.size(20.dp)){
    if(name !in setOf("speaker","play","skipback","skipforward","copy","flag","sparkles","save")){
        PhoneGlyph(name,color,modifier);return
    }
    Canvas(modifier){
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
            fun line(x:Float,y:Float,xx:Float,yy:Float,w:Float=1.8f)=drawLine(color,Offset(x,y),Offset(xx,yy),w)
            when(name){
                "speaker"->{
                    drawPath(Path().apply{moveTo(3f,9f);lineTo(7f,9f);lineTo(12f,4f);lineTo(12f,20f);lineTo(7f,15f);lineTo(3f,15f);close()},color)
                    drawArc(color,-65f,130f,false,Offset(7f,5f),Size(12f,14f),style=Stroke(1.8f))
                    drawArc(color,-65f,130f,false,Offset(4f,1f),Size(18f,22f),style=Stroke(1.8f))
                }
                "play"->drawPath(Path().apply{moveTo(8f,4f);lineTo(20f,12f);lineTo(8f,20f);close()},color)
                "skipback","skipforward"->{
                    val back=name=="skipback"
                    drawArc(color,if(back)-100f else -80f,if(back)300f else -300f,false,Offset(3f,4f),Size(18f,18f),style=Stroke(2f))
                    if(back){line(11f,2f,6f,6f);line(6f,6f,11f,11f)}else{line(13f,2f,18f,6f);line(18f,6f,13f,11f)}
                }
                "copy"->{drawRoundRect(color,topLeft=Offset(6f,3f),size=Size(13f,16f),cornerRadius=androidx.compose.ui.geometry.CornerRadius(1.5f),style=Stroke(1.8f));line(3f,7f,3f,22f);line(3f,22f,15f,22f)}
                "flag"->{line(5f,3f,5f,21f);drawPath(Path().apply{moveTo(5f,4f);lineTo(12f,4f);lineTo(14f,7f);lineTo(21f,7f);lineTo(21f,15f);lineTo(14f,15f);lineTo(12f,12f);lineTo(5f,12f)},color,style=Stroke(1.8f))}
                "sparkles"->{drawPath(Path().apply{moveTo(12f,3f);lineTo(14f,9f);lineTo(20f,11f);lineTo(14f,13f);lineTo(12f,19f);lineTo(10f,13f);lineTo(4f,11f);lineTo(10f,9f);close()},color);line(20f,1f,20f,7f,1.3f);line(17f,4f,23f,4f,1.3f)}
                "save"->{drawRoundRect(color,topLeft=Offset(3f,3f),size=Size(18f,18f),cornerRadius=androidx.compose.ui.geometry.CornerRadius(2f),style=Stroke(2f));line(7f,4f,7f,10f);line(7f,10f,17f,10f);line(17f,10f,17f,4f);drawCircle(color,2.3f,Offset(12f,16f))}
            }
        }
    }
}
