package com.grapsee.phone

import android.content.Context
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class CallerIdentity(val name:String="", val number:String="",val subtitle:String="",val favorite:Boolean=false)

internal fun formatConnectedTime(connectedAt:Long,now:Long):String? {
    if(connectedAt<=0L || now<connectedAt)return null
    val seconds=(now-connectedAt)/1000
    val h=seconds/3600;val m=seconds/60%60;val s=seconds%60
    return if(h>0)"%d:%02d:%02d".format(java.util.Locale.ROOT,h,m,s) else "%02d:%02d".format(java.util.Locale.ROOT,m,s)
}

private fun permittedNumber(call:Call,locked:Boolean):String =
    if(!locked && call.details.handlePresentation==TelecomManager.PRESENTATION_ALLOWED)
        call.details.handle?.takeIf{it.scheme=="tel"}?.schemeSpecificPart?.takeIf{it.length<=80}.orEmpty() else ""

private fun permittedName(call:Call,locked:Boolean):String =
    if(!locked && call.details.callerDisplayNamePresentation==TelecomManager.PRESENTATION_ALLOWED)
        call.details.callerDisplayName?.take(80).orEmpty() else ""

private fun isPresent(call:Call):Boolean=CallSession.calls.any{it==call || call in it.children} && call.state!=Call.STATE_DISCONNECTED

@Composable private fun callerIdentity(call:Call,locked:Boolean,revision:Int):CallerIdentity {
    val context=LocalContext.current
    val raw=permittedNumber(call,locked)
    val name=permittedName(call,locked)
    val normalized=DialRules.normalize(raw)
    var local by remember(normalized,locked){mutableStateOf<CallerIdentity?>(null)}
    LaunchedEffect(normalized,locked) {
        local=null
        if(!locked && normalized!=null && PhoneRole.isDefault(context)) {
            val loaded=withContext(Dispatchers.IO){runCatching {
                val lines=LineStore(context.applicationContext).read()
                val saved=lines.firstOrNull{it.number==normalized}?:return@runCatching null
                val meta=ContactMetaStore(context.applicationContext).read(lines)[normalized]
                val favorite=normalized in FavoriteStore(context.applicationContext).read(lines).order
                CallerIdentity(saved.name,raw,listOfNotNull(meta?.label?.takeIf{it.isNotBlank()},meta?.group?.takeIf{it.isNotBlank()}).joinToString(" · "),favorite)
            }.getOrNull()}
            if(PhoneRole.isDefault(context))local=loaded
        }
    }
    return if(locked) CallerIdentity("Caller details hidden") else
        local?.copy(number=raw)?:CallerIdentity(name.ifBlank{raw.ifBlank{"Unknown caller"}},raw)
}

@Composable private fun actualLine(call:Call,revision:Int):String {
    val context=LocalContext.current
    val handle=call.details.accountHandle
    return remember(handle,revision) {
        if(!PhoneRole.isDefault(context)||handle==null)"" else runCatching{
            context.getSystemService(TelecomManager::class.java)?.getPhoneAccount(handle)?.label?.toString().orEmpty()
        }.getOrDefault("")
    }
}

@Composable internal fun RealPhoneCallScreen(calls:List<Call>,locked:Boolean,onAddCaller:()->Unit,onReturn:()->Unit) {
    val context=LocalContext.current
    val revision=CallSession.revision
    val p=phonePalette()
    val roots=calls.filter{it.parent==null}
    val call=roots.firstOrNull{it.state==Call.STATE_RINGING}
        ?:roots.firstOrNull{it.details.hasProperty(Call.Details.PROPERTY_CONFERENCE)}
        ?:roots.firstOrNull{it.state==Call.STATE_ACTIVE}
        ?:roots.firstOrNull{it.state==Call.STATE_SELECT_PHONE_ACCOUNT}
        ?:roots.firstOrNull{it.state==Call.STATE_DIALING||it.state==Call.STATE_CONNECTING}
        ?:roots.firstOrNull() ?: calls.firstOrNull()
    if(call==null)return
    val state=call.state
    val conference=call.details.hasProperty(Call.Details.PROPERTY_CONFERENCE)
    val incoming=state==Call.STATE_RINGING
    val active=state==Call.STATE_ACTIVE
    val holding=state==Call.STATE_HOLDING
    val ending=state==Call.STATE_DISCONNECTING||state==Call.STATE_DISCONNECTED
    val hdAudio=call.details.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO)
    val identity=callerIdentity(call,locked,revision)
    val line=if(locked)"" else actualLine(call,revision)
    var time by remember(call){mutableStateOf<Long>(System.currentTimeMillis())}
    LaunchedEffect(call,state){while(true){time=System.currentTimeMillis();delay(1000)}}
    val elapsed=if(active||holding)formatConnectedTime(call.details.connectTimeMillis,time)else null
    var panel by remember(call,locked){mutableStateOf("")}
    var failure by remember(call){mutableStateOf("")}
    val scope=rememberCoroutineScope()
    val canAdd=CallSession.addAllowed && !locked && !incoming && !ending
    val audio=CallSession.audio
    val service=CallSession.service
    val noteNumber=DialRules.normalize(identity.number)
    var edited by remember(noteNumber,locked){mutableStateOf("")}
    var noteReady by remember(noteNumber,locked){mutableStateOf(false)}
    var saving by remember(noteNumber){mutableStateOf(false)}
    val notes=remember(context.applicationContext){CallNoteStore(context.applicationContext)}
    val responses=if(!locked && call.details.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT))
        call.cannedTextResponses.orEmpty().filter{it.isNotBlank()}.distinct().take(6)else emptyList()

    fun perform(action:()->Unit) {
        if(!PhoneRole.isDefault(context)||!isPresent(call))return
        runCatching(action).onSuccess{failure=""}.onFailure{failure="That action was not accepted by Android Telecom."}
    }
    fun useResponse(response:String) {
        if(!locked && call.state==Call.STATE_RINGING && call.details.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT) &&
            response in call.cannedTextResponses.orEmpty()) perform{call.reject(true,response)}
    }
    fun openNote() {
        if(noteNumber==null||locked)return
        panel="note";noteReady=false
        scope.launch {
            val r=withContext(Dispatchers.IO){runCatching{notes.read(noteNumber)}}
            r.onSuccess{edited=it;noteReady=true}.onFailure{failure="Call note could not be loaded."}
        }
    }
    fun mergeWith(other:Call) {
        if(!locked && other in call.conferenceableCalls && isPresent(other))perform{call.conference(other)}
    }
    val children=if(conference)call.children.filter{isPresent(it)}else emptyList()
    val otherRoots=roots.filter{it!=call && it.state!=Call.STATE_DISCONNECTED}
    val heading=when {
        conference -> "ACTIVE CONFERENCE CALL"
        incoming -> "INCOMING CALL"
        active -> "ACTIVE CALL"
        holding -> "CALL ON HOLD"
        ending -> "ENDING CALL"
        state==Call.STATE_SELECT_PHONE_ACCOUNT -> "CHOOSE CALLING LINE"
        else -> "CALLING"
    }
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().background(
        Brush.verticalGradient(listOf(p.card,p.page,p.page)))) {
        val minimum=maxHeight
        val compact=maxWidth<350.dp
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min=minimum)
            .padding(horizontal=if(compact)12.dp else 16.dp,vertical=14.dp),
            verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.CenterHorizontally) {
            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(9.dp),modifier=Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(if(conference)18.dp else 30.dp))
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    PhoneGlyph(if(conference)"contacts" else "phone",p.muted,Modifier.size(14.dp))
                    Text(listOf(heading,line).filter{it.isNotBlank()}.joinToString(" · "),fontSize=12.sp,color=p.muted,textAlign=TextAlign.Center)
                }
                if(conference) {
                    Text(if(children.isNotEmpty())"Conference Call (${children.size} People)" else "Conference Call",color=p.ink,
                        fontWeight=FontWeight.SemiBold,fontSize=25.sp,textAlign=TextAlign.Center)
                    if(elapsed!=null)ActiveTime(elapsed)
                    Text(if(children.isEmpty())"Participant details unavailable from carrier" else if(hdAudio)"HD Voice · Android Telecom" else "Managed by Android Telecom",color=p.muted,fontSize=13.sp)
                } else {
                    CallAvatarHero(identity,compact)
                    Text(identity.name.ifBlank{"Phone call"},color=p.ink,fontSize=32.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
                    if(elapsed!=null)ActiveTime(elapsed)
                    if(identity.number.isNotBlank() && identity.number!=identity.name)Text(identity.number+(if(hdAudio)" · HD Voice"else ""),fontSize=17.sp,color=p.muted,textAlign=TextAlign.Center)
                    if(!incoming&&!active&&!holding)Text(if(ending)"Ending…" else "Calling…",color=p.muted,fontSize=14.sp)
                    val subtitle=listOf(identity.subtitle,if(identity.favorite)"Favorite" else "").filter{it.isNotBlank()}.joinToString(" · ")
                    if(subtitle.isNotBlank())Text(subtitle,fontSize=13.sp,color=p.muted,textAlign=TextAlign.Center)
                }
                if(incoming) Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(top=10.dp)) {
                    OutlinedButton(onClick={panel="reminder"},contentPadding=PaddingValues(horizontal=12.dp,vertical=5.dp)) {
                        PhoneGlyph("clock",p.muted,Modifier.size(15.dp));Spacer(Modifier.width(5.dp));Text("Remind me",fontSize=12.sp)
                    }
                    OutlinedButton(onClick={panel="reply"},contentPadding=PaddingValues(horizontal=12.dp,vertical=5.dp),enabled=responses.isNotEmpty()) {
                        PhoneGlyph("message",p.muted,Modifier.size(15.dp));Spacer(Modifier.width(5.dp));Text("Message reply",fontSize=12.sp)
                    }
                }
            }
            Spacer(Modifier.height(if(incoming)28.dp else 16.dp))
            if(conference) {
                CallPanel {
                    Text("PARTICIPANTS",color=p.muted,fontSize=12.sp,modifier=Modifier.padding(horizontal=12.dp,vertical=9.dp))
                    if(children.isEmpty())Text("The carrier has not exposed participants individually.",color=p.muted,modifier=Modifier.padding(12.dp))
                    children.forEach { child->
                        HorizontalDivider(color=p.border,thickness=0.6.dp)
                        val participant=callerIdentity(child,locked,revision)
                        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            PhoneListAvatar(participant.name.take(1).uppercase(),known=participant.favorite||participant.number.isNotBlank(),favorite=participant.favorite,modifier=Modifier.size(36.dp))
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                Text(participant.name,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                                if(participant.number.isNotBlank()&&participant.number!=participant.name)Text(participant.number,color=p.muted,fontSize=11.sp)
                                if(participant.subtitle.isNotBlank())Text(participant.subtitle,color=p.muted,fontSize=11.sp)
                            }
                            Text(callStateLabel(child.state),color=p.muted,fontSize=11.sp)
                            PhoneListButton("phone","Remove participant",{if(!locked && isPresent(child)&&child.details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE))perform{child.disconnect()}},
                                enabled=!locked&&child.details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE),circle=true)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick=onAddCaller,enabled=canAdd,modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("Add Caller",fontSize=11.sp)}
                    OutlinedButton(onClick={panel="split"},enabled=!locked&&children.any{it.details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("Split Call",fontSize=11.sp)}
                    OutlinedButton(onClick={panel="manage"},modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("Manage",fontSize=11.sp)}
                }
            }
            if(otherRoots.isNotEmpty()) CallPanel {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Other calls",color=p.ink,fontWeight=FontWeight.Medium)
                    otherRoots.forEach{other->
                        val otherIdentity=callerIdentity(other,locked,revision)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)){Text(otherIdentity.name,color=p.ink);Text(callStateLabel(other.state),color=p.muted,fontSize=12.sp)}
                            if(other.state==Call.STATE_HOLDING)TextButton(onClick={if(isPresent(other)&&other.state==Call.STATE_HOLDING&&other.details.can(Call.Details.CAPABILITY_HOLD))perform{other.unhold()}}){Text("Resume")}
                            if(!locked&&other in call.conferenceableCalls)TextButton(onClick={mergeWith(other)}){Text("Merge")}
                        }
                    }
                }
            }
            if(state==Call.STATE_SELECT_PHONE_ACCOUNT) CallPanel {
                val accounts=remember(call,revision){PhoneRole.availableLines(context)}
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(accounts.isEmpty())Text("No accessible calling lines. Android may require a carrier account.",color=p.muted)
                    accounts.forEach{account->OutlinedButton(onClick={
                        if(call.state==Call.STATE_SELECT_PHONE_ACCOUNT && PhoneRole.availableLines(context).any{it.handle==account.handle})
                            perform{call.phoneAccountSelected(account.handle,false)}
                    },modifier=Modifier.fillMaxWidth(),enabled=!locked){Text(account.label)}}
                }
            }
            if(!incoming) {
                Column(verticalArrangement=Arrangement.spacedBy(12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                        CallRoundControl("speaker",if(audio?.route==CallAudioState.ROUTE_SPEAKER)"Speaker on" else "Speaker",
                            enabled=active&&audio!=null&&service!=null,selected=audio?.route==CallAudioState.ROUTE_SPEAKER){
                            if(audio!=null&&service!=null) {
                                val preferred=if(audio.route==CallAudioState.ROUTE_SPEAKER)CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER
                                if(audio.supportedRouteMask and preferred==preferred)perform{service.chooseAudioRoute(preferred)} else panel="audio"
                            }
                        }
                        CallRoundControl("keypad","Keypad",enabled=active){panel="keypad"}
                        CallRoundControl("mic",if(audio?.isMuted==true)"Unmute" else "Mute",enabled=active&&audio!=null&&service!=null,selected=audio?.isMuted==true){perform{service?.toggleMute()}}
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                        if(active||holding||conference) {
                            CallRoundControl("hold",if(holding)"Resume" else if(conference)"Hold conference" else "Hold",
                                enabled=call.details.can(Call.Details.CAPABILITY_HOLD)&&(active||holding),selected=holding) {
                                perform { if(call.state==Call.STATE_ACTIVE&&call.details.can(Call.Details.CAPABILITY_HOLD))call.hold()
                                    else if(call.state==Call.STATE_HOLDING&&call.details.can(Call.Details.CAPABILITY_HOLD))call.unhold() }
                            }
                            CallRoundControl("plus","Add call",enabled=canAdd,onClick=onAddCaller)
                        } else {
                            CallRoundControl("plus","Add call",enabled=canAdd,onClick=onAddCaller)
                            CallRoundControl("video","Video",enabled=false){}
                        }
                        CallRoundControl("note","Note",enabled=!locked&&noteNumber!=null,onClick=::openNote)
                    }
                }
                if(active && audio!=null && service!=null) TextButton(onClick={panel="audio"}){Text("Audio output",fontSize=11.sp)}
                if(active && call.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
                    TextButton(onClick={if(!locked&&call.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE))perform{call.mergeConference()}},enabled=!locked){Text("Merge conference")}
                }
            }
            if(failure.isNotBlank())Text(failure,color=p.danger,fontSize=12.sp,textAlign=TextAlign.Center,modifier=Modifier.padding(vertical=5.dp))
            Spacer(Modifier.height(15.dp))
            if(incoming) {
                Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    EndOrAnswer("Decline",false){perform{if(call.state==Call.STATE_RINGING)call.reject(false,null)}}
                    IncomingSwipeBar(Modifier.weight(1f).padding(horizontal=8.dp),onAccept={perform{if(call.state==Call.STATE_RINGING)call.answer(VideoProfile.STATE_AUDIO_ONLY)}},
                        onDecline={perform{if(call.state==Call.STATE_RINGING)call.reject(false,null)}})
                    EndOrAnswer("Accept",true){perform{if(call.state==Call.STATE_RINGING)call.answer(VideoProfile.STATE_AUDIO_ONLY)}}
                }
                Spacer(Modifier.height(20.dp))
                CallPanel {
                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("Quick response with message:",color=p.ink,fontWeight=FontWeight.Medium)
                        if(responses.isEmpty()) Text(if(locked)"Unlock to view approved carrier responses." else "Text response unavailable for this call.",color=p.muted,fontSize=12.sp)
                        else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            responses.forEach{response->OutlinedButton(onClick={useResponse(response)},contentPadding=PaddingValues(horizontal=10.dp,vertical=5.dp)){Text(response,fontSize=12.sp)}}
                        }
                    }
                }
            } else {
                EndOrAnswer(if(conference)"End Call (All)" else "End call",false,enabled=!ending){
                    perform{if(call.state!=Call.STATE_RINGING&&call.state!=Call.STATE_DISCONNECTED)call.disconnect()}
                }
                if(line.isNotBlank())Text(line,color=p.muted,fontSize=12.sp,modifier=Modifier.border(0.7.dp,p.border,CircleShape).padding(horizontal=12.dp,vertical=6.dp))
                Text("Android Telecom · Call recording not enabled",color=p.muted,fontSize=11.sp,textAlign=TextAlign.Center,
                    modifier=Modifier.padding(top=12.dp).border(0.7.dp,p.border,RoundedCornerShape(18.dp)).padding(horizontal=10.dp,vertical=6.dp))
                TextButton(onClick=onReturn){Text("Return to phone",fontSize=12.sp)}
            }
        }
    }

    if(panel.isNotBlank()) PhoneSheet(onDismissRequest={if(!saving)panel=""},title={Text(when(panel){
        "reply"->"Message reply";"reminder"->"Remind me";"audio"->"Audio output";"keypad"->"Touch tones"
        "note"->"Call note";"split"->"Split call";else->"Manage conference"
    })},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            when(panel) {
                "reply"->responses.forEach{response->OutlinedButton(onClick={useResponse(response);panel=""},modifier=Modifier.fillMaxWidth()){Text(response)}}
                "reminder"->Text("Call reminders are not available. No reminder was scheduled.")
                "audio"->{
                    if(audio==null||service==null)Text("No audio output reported by Android.")
                    else listOf(CallAudioState.ROUTE_EARPIECE to "Earpiece",CallAudioState.ROUTE_SPEAKER to "Speaker",CallAudioState.ROUTE_WIRED_HEADSET to "Wired headset",CallAudioState.ROUTE_BLUETOOTH to "Bluetooth")
                        .filter{(route,_)->audio.supportedRouteMask and route==route}.forEach{(route,name)->
                            OutlinedButton(onClick={perform{service.chooseAudioRoute(route)};panel=""},enabled=audio.route!=route,modifier=Modifier.fillMaxWidth()){Text(if(audio.route==route)"$name (selected)"else name)}
                        }
                }
                "keypad"->CallTouchTones(call)
                "note"->{
                    Text("Private call note saved on this device.")
                    OutlinedTextField(edited,{if(it.length<=4000)edited=it},modifier=Modifier.fillMaxWidth(),enabled=noteReady&&!saving&&!locked,minLines=3,maxLines=6)
                }
                "split"->children.filter{it.details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)}.forEach{child->
                    val childIdentity=callerIdentity(child,locked,revision)
                    OutlinedButton(onClick={if(!locked&&isPresent(child)&&child.details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE))perform{child.splitFromConference()};panel=""}){Text(childIdentity.name)}
                }
                else->Text("Conference participants and capabilities are supplied by Android Telecom. Individual remote microphone activity and encryption status are not available.")
            }
        }
    },confirmButton={
        if(panel=="note")TextButton(onClick={
            if(!locked&&noteNumber!=null&&noteReady&&!saving) {
                saving=true;val value=edited
                scope.launch {
                    val ok=withContext(Dispatchers.IO){runCatching{notes.save(noteNumber,value)}.getOrDefault(false)}
                    saving=false
                    if(ok)panel="" else failure="Could not save call note."
                }
            }
        },enabled=noteReady&&!saving&&!locked){Text("Save")}
        else TextButton(onClick={panel=""}){Text("Close")}
    },dismissButton={if(panel=="note")TextButton(onClick={panel=""},enabled=!saving){Text("Cancel")}})
}

private fun callStateLabel(state:Int)=when(state) {
    Call.STATE_ACTIVE->"Active";Call.STATE_HOLDING->"On hold";Call.STATE_RINGING->"Ringing"
    Call.STATE_DIALING,Call.STATE_CONNECTING->"Calling";Call.STATE_DISCONNECTING->"Ending";else->"Call"
}

@Composable private fun ActiveTime(elapsed:String) {
    val p=phonePalette()
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).background(Color(0xFF16A879),CircleShape));Text(elapsed,fontSize=20.sp,color=p.ink)
    }
}

@Composable private fun CallAvatarHero(identity:CallerIdentity,compact:Boolean) {
    val p=phonePalette()
    Box(Modifier.fillMaxWidth().height(if(compact)184.dp else 215.dp),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val base=size.height*0.26f
            listOf(1.15f,1.35f,1.55f,1.9f,2.3f,2.7f,3.1f).forEachIndexed{i,factor->
                drawCircle(if(i<3)p.accent.copy(alpha=0.12f-i*0.02f)else p.border.copy(alpha=(7-i)*0.12f),base*factor,center,style=Stroke(if(i<2)2.5f else 1.5f))
            }
        }
        Box(Modifier.size(if(compact)103.dp else 112.dp).shadow(8.dp,CircleShape).border(4.dp,p.card,CircleShape)
            .clip(CircleShape).background(Color(0xFF0879CF)),contentAlignment=Alignment.Center) {
            Text(identity.name.takeIf{identity.number.isNotBlank()||identity.favorite}?.take(1)?.uppercase() ?: "?",color=Color.White,fontSize=54.sp,fontWeight=FontWeight.Normal)
        }
        if(identity.favorite)Box(Modifier.offset(x=43.dp,y=42.dp).size(27.dp).shadow(2.dp,CircleShape).clip(CircleShape).background(Color(0xFF0879CF)).border(2.dp,p.card,CircleShape),contentAlignment=Alignment.Center){
            PhoneGlyph("star",Color.White,Modifier.size(17.dp))
        }
    }
}

@Composable private fun CallPanel(content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette();val shape=RoundedCornerShape(13.dp)
    Column(Modifier.fillMaxWidth().shadow(1.dp,shape).clip(shape).background(p.card).border(0.7.dp,p.border,shape),content=content)
}

@Composable private fun CallRoundControl(icon:String,label:String,enabled:Boolean,selected:Boolean=false,onClick:()->Unit) {
    val p=phonePalette()
    val tone=if(!enabled)p.muted.copy(alpha=0.5f) else if(selected)p.accent else p.muted
    Column(Modifier.widthIn(min=84.dp,max=107.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(58.dp).shadow(if(enabled)2.dp else 0.dp,CircleShape).clip(CircleShape).background(if(selected)p.badge else p.card)
            .border(0.9.dp,if(selected)p.accent else p.border,CircleShape).clickable(enabled=enabled,role=Role.Button,onClick=onClick).semantics{contentDescription=label},
            contentAlignment=Alignment.Center) {
            if(icon=="hold")Canvas(Modifier.size(24.dp)){
                drawLine(tone,Offset(size.width*0.32f,size.height*0.17f),Offset(size.width*0.32f,size.height*0.83f),size.width*0.22f)
                drawLine(tone,Offset(size.width*0.68f,size.height*0.17f),Offset(size.width*0.68f,size.height*0.83f),size.width*0.22f)
            } else if(icon=="speaker")Canvas(Modifier.size(25.dp)){
                val mid=size.height/2
                drawLine(tone,Offset(size.width*0.12f,mid),Offset(size.width*0.32f,mid),size.width*0.27f)
                drawLine(tone,Offset(size.width*0.34f,size.height*0.27f),Offset(size.width*0.34f,size.height*0.73f),size.width*0.20f)
                drawArc(tone,-65f,130f,false,Offset(size.width*0.23f,size.height*0.28f),androidx.compose.ui.geometry.Size(size.width*0.48f,size.height*0.44f),style=Stroke(2.4f))
                drawArc(tone,-65f,130f,false,Offset(size.width*0.13f,size.height*0.12f),androidx.compose.ui.geometry.Size(size.width*0.8f,size.height*0.76f),style=Stroke(2.4f))
            } else PhoneGlyph(icon,tone,Modifier.size(25.dp))
        }
        Text(label,color=if(enabled)p.ink else p.muted,fontSize=12.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
    }
}

@Composable private fun EndOrAnswer(label:String,accept:Boolean,enabled:Boolean=true,click:()->Unit) {
    val p=phonePalette();val tone=if(accept)Color(0xFF14AD7D) else Color(0xFFE52331)
    Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(58.dp).shadow(7.dp,CircleShape).clip(CircleShape).background(if(enabled)tone else p.muted)
            .clickable(enabled=enabled,role=Role.Button,onClick=click).semantics{contentDescription=label},contentAlignment=Alignment.Center) {
            if(accept)PhoneGlyph("phone",Color.White,Modifier.size(30.dp))
            else Canvas(Modifier.size(31.dp)) {
                val path=androidx.compose.ui.graphics.Path().apply{
                    val w=size.width;val h=size.height
                    moveTo(w*0.02f,h*0.49f);cubicTo(w*0.2f,h*0.15f,w*0.8f,h*0.15f,w*0.98f,h*0.49f)
                    lineTo(w*0.83f,h*0.69f);lineTo(w*0.64f,h*0.55f);lineTo(w*0.64f,h*0.45f)
                    cubicTo(w*0.55f,h*0.39f,w*0.45f,h*0.39f,w*0.36f,h*0.45f)
                    lineTo(w*0.36f,h*0.55f);lineTo(w*0.17f,h*0.69f);close()
                };drawPath(path,Color.White)
            }
        }
        Text(label,color=p.ink,fontSize=13.sp,fontWeight=FontWeight.Medium)
    }
}

@Composable private fun CallTouchTones(call:Call) {
    val context=LocalContext.current
    var sending by remember(call){mutableStateOf(false)}
    var failed by remember(call){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    DisposableEffect(call){onDispose{if(sending)runCatching{call.stopDtmfTone()}}}
    if(failed)Text("Touch tone unavailable.")
    listOf("123","456","789","*0#").forEach{row->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            row.forEach{digit->OutlinedButton(onClick={
                if(!sending&&PhoneRole.isDefault(context)&&isPresent(call)&&call.state==Call.STATE_ACTIVE){
                    sending=true;failed=false
                    scope.launch{
                        try{call.playDtmfTone(digit);delay(180)}
                        catch(_:SecurityException){failed=true}
                        catch(_:IllegalStateException){failed=true}
                        finally{runCatching{call.stopDtmfTone()};sending=false}
                    }
                }
            },enabled=!sending&&call.state==Call.STATE_ACTIVE,modifier=Modifier.weight(1f)){Text(digit.toString())}}
        }
    }
}

/** The gesture is deliberately thresholded and the adjacent buttons are accessibility alternatives. */
@Composable private fun IncomingSwipeBar(modifier:Modifier,onAccept:()->Unit,onDecline:()->Unit) {
    val p=phonePalette()
    val accept by rememberUpdatedState(onAccept)
    val decline by rememberUpdatedState(onDecline)
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(56.dp).pointerInput(Unit){
            var dy=0f
            val threshold=48.dp.toPx()
            detectVerticalDragGestures(onDragStart={dy=0f},onDragCancel={dy=0f},onDragEnd={
                if(dy < -threshold) accept() else if(dy > threshold)decline()
                dy=0f
            }){change,dragAmount->change.consume();dy+=dragAmount}
        }.semantics{contentDescription="Swipe up to accept, swipe down to decline; or use the buttons"},contentAlignment=Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.chip).border(0.6.dp,p.border,CircleShape))
            Box(Modifier.size(21.dp).shadow(1.dp,CircleShape).background(p.card,CircleShape).border(2.dp,p.border,CircleShape))
        }
        Text("Swipe up to accept · down to decline",color=p.muted,fontSize=10.sp,textAlign=TextAlign.Center)
    }
}
