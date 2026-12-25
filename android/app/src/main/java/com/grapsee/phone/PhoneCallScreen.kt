package com.grapsee.phone

import android.content.Context
import android.app.KeyguardManager
import android.os.SystemClock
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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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

/** Reference artboard 672×1456 scaled to 390dp, excluding status/navigation areas.
 * The small-device layout scrolls rather than compressing touch targets or overlaying text. */
internal data class CallLayoutSpec(
    val top:Float,val heroHeight:Float,val avatarShift:Float,val incomingGap:Float,
    val controlsGap:Float,val conferenceControlsGap:Float,val controlSize:Float,val endSize:Float
)
internal fun callLayoutSpec(width:Float,height:Float,fontScale:Float):CallLayoutSpec {
    val scale=(width/390f).coerceIn(0.82f,1.12f)
    val accessible=fontScale>1.18f
    return CallLayoutSpec(
        top=(48f*scale).coerceAtLeast(30f),
        heroHeight=190f*scale,
        avatarShift=24f*scale,
        incomingGap=if(accessible)48f else (194f*scale+(height-795f*scale)).coerceIn(42f,230f),
        controlsGap=if(accessible)16f else 29f*scale,
        conferenceControlsGap=if(accessible)12f else 7f*scale,
        controlSize=(56f*scale).coerceAtLeast(52f),
        endSize=(58f*scale).coerceAtLeast(52f)
    )
}

private fun permittedNumber(call:Call,locked:Boolean):String =
    if(!locked && call.details.handlePresentation==TelecomManager.PRESENTATION_ALLOWED)
        call.details.handle?.takeIf{it.scheme=="tel"}?.schemeSpecificPart?.takeIf{it.length<=80}.orEmpty() else ""

private fun permittedName(call:Call,locked:Boolean):String =
    if(!locked && call.details.callerDisplayNamePresentation==TelecomManager.PRESENTATION_ALLOWED)
        call.details.callerDisplayName?.take(80).orEmpty() else ""

/** Pending account selection and ringing take precedence over held or active sessions.
 * The displayed active leg is preferred over an unrelated held conference. */
internal fun displayCallPriority(state:Int,conference:Boolean):Int = when(state) {
    Call.STATE_RINGING -> 0
    Call.STATE_SELECT_PHONE_ACCOUNT -> 1
    Call.STATE_DIALING,Call.STATE_CONNECTING -> 2
    Call.STATE_ACTIVE -> if(conference) 3 else 4
    Call.STATE_HOLDING -> 5
    Call.STATE_DISCONNECTING,Call.STATE_DISCONNECTED -> 7
    else -> 6
}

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
    val call=(roots.ifEmpty{calls}).minByOrNull{
        displayCallPriority(it.state,it.details.hasProperty(Call.Details.PROPERTY_CONFERENCE))
    }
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
    val keypadRequested=CallSession.keypadRequested
    LaunchedEffect(call,state,keypadRequested) {
        if (keypadRequested && active) {
            panel="keypad"
            CallSession.keypadRequested=false
        }
        if (panel=="answer"||panel=="reply") { if(!incoming)panel="" }
        if (panel=="keypad"||panel=="audio") { if(!active)panel="" }
        if (panel=="split" && !conference)panel=""
    }
    val scope=rememberCoroutineScope()
    val canAdd=CallSession.addAllowed && !locked && (active||holding)
    val audio=CallSession.audio
    val service=CallSession.service
    val noteNumber=DialRules.normalize(identity.number)
    var edited by remember(noteNumber,locked){mutableStateOf("")}
    var noteReady by remember(noteNumber,locked){mutableStateOf(false)}
    var saving by remember(noteNumber){mutableStateOf(false)}
    val notes=remember(context.applicationContext){CallNoteStore(context.applicationContext)}
    val replies=remember(context.applicationContext){QuickReplyStore(context.applicationContext)}
    var replyState by remember{mutableStateOf(QuickReplyState(enabled=false))}
    var holdToAnswer by remember{mutableStateOf(runCatching{PhoneInteractionStore(context.applicationContext).read().holdToAnswer}.getOrDefault(true))}
    var localSpamWarning by remember(noteNumber,locked){mutableStateOf(false)}
    DisposableEffect(replies) {
        fun refresh(){replyState=runCatching{replies.read()}.getOrDefault(QuickReplyState(enabled=false))}
        refresh()
        val subscription=replies.observe{refresh()}
        onDispose{subscription.close()}
    }
    LaunchedEffect(call,locked) {
        holdToAnswer=withContext(Dispatchers.IO){runCatching{PhoneInteractionStore(context.applicationContext).read().holdToAnswer}.getOrDefault(true)}
    }
    LaunchedEffect(noteNumber,locked) {
        localSpamWarning=false
        if(!locked&&noteNumber!=null&&PhoneRole.isDefault(context)){
            val flagged=withContext(Dispatchers.IO){runCatching{LocalSpamWarnings(context.applicationContext).shouldWarn(noteNumber)}.getOrDefault(false)}
            if(PhoneRole.isDefault(context))localSpamWarning=flagged
        }
    }
    val responses=if(!locked && incoming && call.details.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT))
        replyState.choices(call.cannedTextResponses.orEmpty()) else emptyList()
    val swipeOpensReplies=replyState.effectiveSwipe()==QuickSwipeUp.OpenReplies && responses.isNotEmpty()

    fun perform(action:()->Unit) {
        if(!PhoneRole.isDefault(context)||!isPresent(call))return
        runCatching(action).onSuccess{failure=""}.onFailure{failure="That action was not accepted by Android Telecom."}
    }
    fun useResponse(response:String) {
        val current=runCatching{replies.read()}.getOrNull()?:return
        val nowLocked=context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false
        if(!locked && !nowLocked && call.state==Call.STATE_RINGING && call.details.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT) &&
            response in current.choices(call.cannedTextResponses.orEmpty())) perform{call.reject(true,response)}
    }
    fun answerCall() { perform{if(call.state==Call.STATE_RINGING)call.answer(VideoProfile.STATE_AUDIO_ONLY)} }
    fun requiresHoldNow():Boolean=runCatching{PhoneInteractionStore(context.applicationContext).read().holdToAnswer}.getOrDefault(true)
    fun tapAnswer() { if(requiresHoldNow())panel="answer" else answerCall() }
    fun swipeUpAction() {
        val current=runCatching{replies.read()}.getOrNull()
        if(current?.effectiveSwipe()==QuickSwipeUp.OpenReplies && responses.isNotEmpty()) panel="reply"
        else tapAnswer()
    }
    fun nowUnlocked()= !locked && context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
    fun openNote() {
        if(noteNumber==null||!nowUnlocked()||!PhoneRole.isDefault(context)||!isPresent(call))return
        panel="note";noteReady=false
        scope.launch {
            val r=withContext(Dispatchers.IO){runCatching{notes.read(noteNumber)}}
            r.onSuccess{edited=it;noteReady=true}.onFailure{failure="Call note could not be loaded."}
        }
    }
    fun mergeWith(other:Call) {
        if(nowUnlocked() && other in call.conferenceableCalls && isPresent(other))perform{call.conference(other)}
    }
    val children=if(conference)call.children.filter{isPresent(it)}else emptyList()
    val otherRoots=roots.filter{it!=call && it.state!=Call.STATE_DISCONNECTED}
    val heading=when {
        conference && holding -> "CONFERENCE ON HOLD"
        conference && active -> "ACTIVE CONFERENCE CALL"
        conference && ending -> "ENDING CONFERENCE CALL"
        conference -> "CONFERENCE CALL"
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
        val scale=LocalDensity.current.fontScale
        val spec=callLayoutSpec(maxWidth.value,maxHeight.value,scale)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min=minimum)
            .padding(horizontal=if(compact)12.dp else 14.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Spacer(Modifier.height(spec.top.dp))
            Box(Modifier.fillMaxWidth().heightIn(min=19.dp),contentAlignment=Alignment.Center) {
                Row(Modifier.padding(horizontal=32.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    PhoneGlyph(if(conference)"contacts" else "phone",p.muted,Modifier.size(13.dp))
                    Text(listOf(heading,line).filter{it.isNotBlank()}.joinToString(" · "),fontSize=11.5.sp,lineHeight=14.sp,letterSpacing=0.sp,color=p.muted,textAlign=TextAlign.Center)
                }
                if(!incoming) {
                    IconButton(onClick=onReturn,modifier=Modifier.align(Alignment.CenterStart).size(32.dp).semantics{contentDescription="Return to phone"}) {
                        PhoneGlyph("back",p.muted,Modifier.size(17.dp))
                    }
                    if(active&&audio!=null&&service!=null)IconButton(onClick={panel="audio"},
                        modifier=Modifier.align(Alignment.CenterEnd).size(32.dp).semantics{contentDescription="Choose audio output"}) {
                        CallControlIcon("speaker",p.muted,Modifier.size(19.dp))
                    }
                }
            }
            if(conference) {
                Spacer(Modifier.height(18.dp))
                Text(if(children.isNotEmpty())"Conference Call (${children.size} People)" else "Conference Call",color=p.ink,
                    fontWeight=FontWeight.SemiBold,fontSize=24.sp,lineHeight=29.sp,letterSpacing=0.sp,textAlign=TextAlign.Center)
                if(elapsed!=null){Spacer(Modifier.height(7.dp));ActiveTime(elapsed)}
                Spacer(Modifier.height(7.dp))
                Text(if(children.isEmpty())"Participant details unavailable from carrier" else if(hdAudio)"HD Voice · Android Telecom" else "Managed by Android Telecom",
                    color=p.muted,fontSize=12.sp,lineHeight=16.sp,textAlign=TextAlign.Center)
                Spacer(Modifier.height(22.dp))
            } else {
                CallAvatarHero(identity,spec)
                if(incoming)Spacer(Modifier.height(14.dp))
                Text(identity.name.ifBlank{"Phone call"},color=p.ink,fontSize=32.sp,lineHeight=38.sp,letterSpacing=(-0.7).sp,
                    fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
                if(elapsed!=null){Spacer(Modifier.height(5.dp));ActiveTime(elapsed)}
                if(identity.number.isNotBlank() && identity.number!=identity.name){
                    Spacer(Modifier.height(3.dp))
                    Text(identity.number+(if(hdAudio)" · HD Voice"else ""),fontSize=17.sp,lineHeight=22.sp,color=p.muted,textAlign=TextAlign.Center)
                }
                if(!incoming&&!active&&!holding) {
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        if(!ending)CallingIndicator(p.muted)
                        Text(if(ending)"Ending…" else if(state==Call.STATE_SELECT_PHONE_ACCOUNT)"Choose a calling line below" else "Calling…",color=p.muted,fontSize=13.sp,lineHeight=17.sp)
                    }
                }
                val subtitle=listOf(identity.subtitle,if(identity.favorite)"Favorite" else "").filter{it.isNotBlank()}.joinToString(" · ")
                if(subtitle.isNotBlank()&&!active&&!holding){
                    Spacer(Modifier.height(5.dp))
                    Text(subtitle,fontSize=13.sp,lineHeight=17.sp,color=p.muted,textAlign=TextAlign.Center)
                }
                if(localSpamWarning && !locked) {
                    Spacer(Modifier.height(6.dp))
                    Text("Locally flagged number · Not verified spam",color=p.danger,fontSize=12.sp,lineHeight=15.sp,textAlign=TextAlign.Center,
                        modifier=Modifier.border(0.7.dp,p.border,CircleShape).padding(horizontal=10.dp,vertical=5.dp))
                }
                if(incoming) {
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        CallPill("reminder","Reminders unavailable",false){}
                        CallPill("message","Message reply",responses.isNotEmpty()){panel="reply"}
                    }
                    Spacer(Modifier.height(spec.incomingGap.dp))
                } else Spacer(Modifier.height(if(active||holding)49.dp else 34.dp))
            }
            if(conference) {
                fun remove(child:Call) {
                    if(nowUnlocked() && isPresent(child)&&child.details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE))perform{child.disconnect()}
                }
                CallPanel {
                    Text("PARTICIPANTS",color=p.muted,fontSize=12.sp,lineHeight=15.sp,modifier=Modifier.padding(horizontal=14.dp,vertical=11.dp))
                    if(children.isEmpty())Text("The carrier has not exposed participants individually.",color=p.muted,modifier=Modifier.padding(12.dp))
                    else {
                        HorizontalDivider(color=p.border,thickness=0.6.dp)
                        ConferenceParticipant(children.first(),locked,revision,{remove(children.first())})
                    }
                }
                children.drop(1).forEach { child->
                    Spacer(Modifier.height(5.dp))
                    CallPanel { ConferenceParticipant(child,locked,revision,{remove(child)}) }
                }
                Spacer(Modifier.height(10.dp))
                CallPanel {
                    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        ConferenceTool("plus","Add Caller","Add a person",canAdd,Modifier.weight(1f),onAddCaller)
                        ConferenceTool("split","Split Call","Separate line",!locked&&children.any{it.details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)},Modifier.weight(1f)){panel="split"}
                        ConferenceTool("info","Manage","Call details",true,Modifier.weight(1f)){panel="manage"}
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if(otherRoots.isNotEmpty()) CallPanel {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Other calls",color=p.ink,fontWeight=FontWeight.Medium)
                    otherRoots.forEach{other->
                        val otherIdentity=callerIdentity(other,locked,revision)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)){Text(otherIdentity.name,color=p.ink);Text(callStateLabel(other.state),color=p.muted,fontSize=12.sp)}
                            if(other.state==Call.STATE_HOLDING&&other.details.can(Call.Details.CAPABILITY_HOLD))TextButton(onClick={if(isPresent(other)&&other.state==Call.STATE_HOLDING&&other.details.can(Call.Details.CAPABILITY_HOLD))perform{other.unhold()}}){Text("Resume")}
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
                        if(nowUnlocked() && call.state==Call.STATE_SELECT_PHONE_ACCOUNT && PhoneRole.availableLines(context).any{it.handle==account.handle})
                            perform{call.phoneAccountSelected(account.handle,false)}
                    },modifier=Modifier.fillMaxWidth(),enabled=!locked){Text(account.label)}}
                }
            }
            if(!incoming) {
                Column(verticalArrangement=Arrangement.spacedBy((if(conference)spec.conferenceControlsGap else spec.controlsGap).dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                        CallRoundControl("speaker",if(audio?.route==CallAudioState.ROUTE_SPEAKER)"Speaker on" else "Speaker",
                            enabled=active&&audio!=null&&service!=null,selected=audio?.route==CallAudioState.ROUTE_SPEAKER,size=spec.controlSize.dp){
                            if(audio!=null&&service!=null) {
                                val preferred=if(audio.route==CallAudioState.ROUTE_SPEAKER)CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER
                                if(audio.supportedRouteMask and preferred==preferred)perform{service.chooseAudioRoute(preferred)} else panel="audio"
                            }
                        }
                        CallRoundControl("keypad","Keypad",enabled=active,size=spec.controlSize.dp){panel="keypad"}
                        CallRoundControl("mic",if(audio?.isMuted==true)"Unmute" else "Mute",enabled=active&&audio!=null&&service!=null,selected=audio?.isMuted==true,size=spec.controlSize.dp){perform{service?.toggleMute()}}
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                        if(active||holding||conference) {
                            CallRoundControl("hold",if(holding)"Resume" else if(conference)"Hold conference" else "Hold",
                                enabled=call.details.can(Call.Details.CAPABILITY_HOLD)&&(active||holding),selected=holding,size=spec.controlSize.dp) {
                                perform { if(call.state==Call.STATE_ACTIVE&&call.details.can(Call.Details.CAPABILITY_HOLD))call.hold()
                                    else if(call.state==Call.STATE_HOLDING&&call.details.can(Call.Details.CAPABILITY_HOLD))call.unhold() }
                            }
                            CallRoundControl("plus","Add call",enabled=canAdd,size=spec.controlSize.dp,onClick=onAddCaller)
                        } else {
                            CallRoundControl("plus","Add call",enabled=canAdd,size=spec.controlSize.dp,onClick=onAddCaller)
                            CallRoundControl("video","Video unavailable",enabled=false,size=spec.controlSize.dp){}
                        }
                        CallRoundControl("note","Note",enabled=!locked&&noteNumber!=null,size=spec.controlSize.dp,onClick=::openNote)
                    }
                }
                if(active && call.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
                    TextButton(onClick={if(nowUnlocked()&&call.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE))perform{call.mergeConference()}},enabled=!locked){Text("Merge conference")}
                }
            }
            if(failure.isNotBlank())Text(failure,color=p.danger,fontSize=12.sp,textAlign=TextAlign.Center,modifier=Modifier.padding(vertical=5.dp))
            if(incoming) {
                Row(Modifier.fillMaxWidth().padding(horizontal=15.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    EndOrAnswer("Decline",false,size=spec.endSize.dp){perform{if(call.state==Call.STATE_RINGING)call.reject(false,null)}}
                    IncomingSwipeBar(Modifier.weight(1f).padding(horizontal=8.dp),onAccept=::swipeUpAction,
                        onDecline={perform{if(call.state==Call.STATE_RINGING)call.reject(false,null)}},opensReplies=swipeOpensReplies,holdToAnswer=holdToAnswer)
                    EndOrAnswer(if(holdToAnswer)"Hold to accept"else "Accept",true,size=spec.endSize.dp,
                        holdForAnswer=holdToAnswer,onShortPress={panel="answer"},click={if(holdToAnswer)answerCall()else tapAnswer()})
                }
                Spacer(Modifier.height(29.dp))
                CallPanel {
                    Column(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.align(Alignment.CenterHorizontally).width(31.dp).height(4.dp).background(p.border,CircleShape))
                        Text("Quick response with message:",color=p.ink,fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
                        if(responses.isEmpty()) Text(if(!replyState.enabled)"Quick replies are disabled." else if(locked)"Unlock to view available responses." else "Text response unavailable for this call.",color=p.muted,fontSize=12.sp)
                        else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            responses.forEach{response->CallPill(null,response,true){useResponse(response)}}
                        }
                    }
                }
            } else {
                if(active&&!conference){
                    Spacer(Modifier.height(17.dp))
                    Column(Modifier.clip(RoundedCornerShape(10.dp)).background(p.card).border(0.7.dp,p.border,RoundedCornerShape(10.dp)).padding(horizontal=12.dp,vertical=8.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            Box(Modifier.size(7.dp).background(p.muted,CircleShape));Text("Call recording not enabled",color=p.ink,fontSize=12.sp,fontWeight=FontWeight.Medium)
                        }
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            PhoneGlyph("voicemail",p.muted,Modifier.size(11.dp));Text("Audio managed by Android Telecom",color=p.muted,fontSize=11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(if(conference)6.dp else if(active||holding)20.dp else 40.dp))
                EndOrAnswer(if(conference)"End Call (All)" else "End call",false,enabled=!ending,size=spec.endSize.dp){
                    perform{if(call.state!=Call.STATE_RINGING&&call.state!=Call.STATE_DISCONNECTED)call.disconnect()}
                }
                if(!active&&!conference&&line.isNotBlank()){
                    Spacer(Modifier.height(9.dp))
                    Text(line,color=p.muted,fontSize=12.sp,modifier=Modifier.border(0.7.dp,p.border,CircleShape).background(p.chip,CircleShape).padding(horizontal=12.dp,vertical=6.dp))
                }
                Spacer(Modifier.height(if(conference||active)14.dp else 24.dp))
                Row(Modifier.border(0.7.dp,p.border,RoundedCornerShape(18.dp)).background(p.card,RoundedCornerShape(18.dp))
                    .padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    PhoneGlyph("phone",p.muted,Modifier.size(12.dp))
                    Text(listOf("Android Telecom",line).filter{it.isNotBlank()}.joinToString(" · "),color=p.muted,fontSize=11.sp,textAlign=TextAlign.Center)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if(panel.isNotBlank()) PhoneSheet(onDismissRequest={if(!saving)panel=""},title={Text(when(panel){
        "answer"->"Answer call";"reply"->"Message reply";"reminder"->"Remind me";"audio"->"Audio output";"keypad"->"Touch tones"
        "note"->"Call note";"split"->"Split call";else->"Manage conference"
    })},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            when(panel) {
                "answer"->Text("Hold to answer is enabled. Confirm that you want to answer this incoming call.")
                "reply"->{
                    if(responses.isEmpty())Text("No quick replies available for this call.")
                    else responses.forEach{response->OutlinedButton(onClick={useResponse(response);panel=""},modifier=Modifier.fillMaxWidth()){Text(response)}}
                }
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
                    OutlinedButton(onClick={if(nowUnlocked()&&isPresent(child)&&child.details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE))perform{child.splitFromConference()};panel=""}){Text(childIdentity.name)}
                }
                else->Text("Conference participants and capabilities are supplied by Android Telecom. Individual remote microphone activity and encryption status are not available.")
            }
        }
    },confirmButton={
        if(panel=="note")TextButton(onClick={
            if(nowUnlocked()&&PhoneRole.isDefault(context)&&isPresent(call)&&noteNumber!=null&&noteReady&&!saving) {
                saving=true;val value=edited
                scope.launch {
                    val ok=withContext(Dispatchers.IO){runCatching{notes.save(noteNumber,value)}.getOrDefault(false)}
                    saving=false
                    if(ok)panel="" else failure="Could not save call note."
                }
            }
        },enabled=noteReady&&!saving&&!locked){Text("Save")}
        else if(panel=="answer")TextButton(onClick={panel="";answerCall()},enabled=call.state==Call.STATE_RINGING){Text("Answer")}
        else TextButton(onClick={panel=""}){Text("Close")}
    },dismissButton={if(panel=="note"||panel=="answer")TextButton(onClick={panel=""},enabled=!saving){Text("Cancel")}})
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

@Composable private fun CallAvatarHero(identity:CallerIdentity,spec:CallLayoutSpec) {
    val p=phonePalette()
    val avatarSize=(spec.controlSize/56f*101f).dp
    Box(Modifier.fillMaxWidth().height(spec.heroHeight.dp),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center=Offset(this.size.width/2,this.size.height/2+spec.avatarShift.dp.toPx())
            val base=avatarSize.toPx()/2
            // Two cool concentric rings around the avatar, and the reference's faint warm echo arcs.
            listOf(1.10f,1.29f,1.48f).forEachIndexed{i,factor->
                drawCircle(p.accent.copy(alpha=(0.17f-i*0.04f)),base*factor,center,style=Stroke((2-i*0.45f).dp.toPx()))
            }
            listOf(1.88f,2.36f,2.83f,3.30f).forEachIndexed{i,factor->
                val r=base*factor
                val offset=Offset(center.x-r,center.y-r)
                val diameter=androidx.compose.ui.geometry.Size(r*2,r*2)
                val color=p.border.copy(alpha=0.65f-i*0.14f)
                drawArc(color,142f,76f,false,offset,diameter,style=Stroke(1.dp.toPx()))
                drawArc(color,-38f,76f,false,offset,diameter,style=Stroke(1.dp.toPx()))
            }
        }
        Box(Modifier.offset(y=spec.avatarShift.dp).size(avatarSize).shadow(8.dp,CircleShape).border(4.dp,p.card,CircleShape)
            .clip(CircleShape).background(Color(0xFF0879CF)),contentAlignment=Alignment.Center) {
            Text(identity.name.takeIf{identity.number.isNotBlank()||identity.favorite}?.take(1)?.uppercase() ?: "?",color=Color.White,fontSize=46.sp,lineHeight=52.sp,fontWeight=FontWeight.Normal)
        }
        if(identity.favorite)Box(Modifier.offset(x=avatarSize*0.34f,y=spec.avatarShift.dp+avatarSize*0.34f).size(28.dp).shadow(2.dp,CircleShape)
            .clip(CircleShape).background(Color(0xFF0879CF)).border(2.dp,p.card,CircleShape),contentAlignment=Alignment.Center){
            PhoneGlyph("star",Color.White,Modifier.size(17.dp))
        }
    }
}

@Composable private fun CallingIndicator(tone:Color) {
    Row(horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.CenterVertically) {
        (1..4).forEach{i->Box(Modifier.width(2.dp).height((2+i).dp).background(tone.copy(alpha=0.25f+i*0.14f),CircleShape))}
    }
}

@Composable private fun CallPill(icon:String?,label:String,enabled:Boolean,click:()->Unit) {
    val p=phonePalette()
    Row(Modifier.heightIn(min=32.dp).clip(CircleShape).background(p.card).border(0.7.dp,p.border,CircleShape)
        .clickable(enabled=enabled,role=Role.Button,onClick=click).padding(horizontal=12.dp,vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        val tone=if(enabled)p.ink else p.muted.copy(alpha=0.6f)
        if(icon!=null)CallControlIcon(icon,tone,Modifier.size(15.dp))
        Text(label,color=tone,fontSize=12.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium)
    }
}

@Composable private fun ConferenceParticipant(child:Call,locked:Boolean,revision:Int,onRemove:()->Unit) {
    val p=phonePalette()
    val identity=callerIdentity(child,locked,revision)
    Row(Modifier.fillMaxWidth().heightIn(min=58.dp).padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        PhoneListAvatar(identity.name.take(1).uppercase(),known=identity.favorite||identity.number.isNotBlank(),favorite=identity.favorite,modifier=Modifier.size(35.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(identity.name,color=p.ink,fontSize=14.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium)
            if(identity.number.isNotBlank()&&identity.number!=identity.name)Text(identity.number,color=p.muted,fontSize=11.sp,lineHeight=14.sp)
            if(identity.subtitle.isNotBlank())Text(identity.subtitle,color=p.muted,fontSize=11.sp,lineHeight=14.sp)
        }
        Text(callStateLabel(child.state),color=p.muted,fontSize=11.sp,lineHeight=14.sp)
        val enabled=!locked&&child.details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)
        Box(Modifier.size(32.dp).clip(CircleShape).background(p.chip).border(0.7.dp,p.border,CircleShape)
            .clickable(enabled=enabled,onClick=onRemove,role=Role.Button).semantics{contentDescription="Remove participant"},contentAlignment=Alignment.Center){
            PhoneGlyph("phone",if(enabled)p.danger else p.muted.copy(alpha=0.45f),Modifier.size(18.dp))
        }
    }
}

@Composable private fun ConferenceTool(icon:String,label:String,subtitle:String,enabled:Boolean,modifier:Modifier=Modifier,click:()->Unit) {
    val p=phonePalette();val shape=RoundedCornerShape(8.dp)
    Column(modifier.heightIn(min=44.dp).clip(shape).background(p.chip).border(0.7.dp,p.border,shape)
        .clickable(enabled=enabled,role=Role.Button,onClick=click).padding(horizontal=3.dp,vertical=5.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            CallControlIcon(icon,if(enabled)p.ink else p.muted.copy(alpha=0.45f),Modifier.size(13.dp))
            Text(label,color=if(enabled)p.ink else p.muted,fontSize=11.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium)
        }
        Text(subtitle,color=p.muted,fontSize=9.sp,lineHeight=12.sp,textAlign=TextAlign.Center)
    }
}

@Composable private fun CallPanel(content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette();val shape=RoundedCornerShape(13.dp)
    Column(Modifier.fillMaxWidth().shadow(1.dp,shape).clip(shape).background(p.card).border(0.7.dp,p.border,shape),content=content)
}

@Composable private fun CallRoundControl(icon:String,label:String,enabled:Boolean,selected:Boolean=false,size:Dp=56.dp,onClick:()->Unit) {
    val p=phonePalette()
    val tone=if(!enabled)p.muted.copy(alpha=0.5f) else if(selected)p.accent else p.muted
    Column(Modifier.widthIn(min=84.dp,max=110.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(size).shadow(if(enabled)2.dp else 0.dp,CircleShape).clip(CircleShape).background(if(selected)p.badge else p.card)
            .border(0.85.dp,if(selected)p.accent.copy(alpha=0.45f) else p.border,CircleShape).clickable(enabled=enabled,role=Role.Button,onClick=onClick).semantics{contentDescription=label},
            contentAlignment=Alignment.Center) { CallControlIcon(icon,tone,Modifier.size(24.dp)) }
        Text(label,color=if(enabled)p.ink else p.muted,fontSize=12.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center,letterSpacing=0.sp)
    }
}

@Composable private fun CallControlIcon(icon:String,tone:Color,modifier:Modifier=Modifier.size(24.dp)) {
    if(icon !in setOf("hold","speaker","note","split","reminder","info")) {
        PhoneGlyph(icon,tone,modifier);return
    }
    Canvas(modifier){
        val w=size.width;val h=size.height
        fun line(x:Float,y:Float,a:Float,b:Float,width:Float=0.075f)=drawLine(tone,Offset(w*x,h*y),Offset(w*a,h*b),w*width,androidx.compose.ui.graphics.StrokeCap.Round)
        when(icon){
            "hold"->{
                drawRoundRect(tone,Offset(w*0.28f,h*0.17f),androidx.compose.ui.geometry.Size(w*0.18f,h*0.66f),androidx.compose.ui.geometry.CornerRadius(w*0.055f))
                drawRoundRect(tone,Offset(w*0.58f,h*0.17f),androidx.compose.ui.geometry.Size(w*0.18f,h*0.66f),androidx.compose.ui.geometry.CornerRadius(w*0.055f))
            }
            "speaker"->{
                val path=androidx.compose.ui.graphics.Path().apply{moveTo(w*0.06f,h*0.38f);lineTo(w*0.26f,h*0.38f);lineTo(w*0.54f,h*0.15f);lineTo(w*0.54f,h*0.85f);lineTo(w*0.26f,h*0.62f);lineTo(w*0.06f,h*0.62f);close()};drawPath(path,tone)
                drawArc(tone,-57f,114f,false,Offset(w*0.30f,h*0.28f),androidx.compose.ui.geometry.Size(w*0.46f,h*0.44f),style=Stroke(w*0.078f,cap=androidx.compose.ui.graphics.StrokeCap.Round))
                drawArc(tone,-55f,110f,false,Offset(w*0.22f,h*0.10f),androidx.compose.ui.geometry.Size(w*0.74f,h*0.80f),style=Stroke(w*0.075f,cap=androidx.compose.ui.graphics.StrokeCap.Round))
            }
            "note"->{
                val path=androidx.compose.ui.graphics.Path().apply{moveTo(w*0.54f,h*0.16f);lineTo(w*0.15f,h*0.16f);quadraticBezierTo(w*0.10f,h*0.16f,w*0.10f,h*0.24f);lineTo(w*0.10f,h*0.82f);quadraticBezierTo(w*0.10f,h*0.89f,w*0.18f,h*0.89f);lineTo(w*0.77f,h*0.89f);quadraticBezierTo(w*0.85f,h*0.89f,w*0.85f,h*0.81f);lineTo(w*0.85f,h*0.47f)}
                drawPath(path,tone,style=Stroke(w*0.075f,cap=androidx.compose.ui.graphics.StrokeCap.Round))
                line(0.39f,0.59f,0.90f,0.08f,0.13f);line(0.39f,0.59f,0.34f,0.66f,0.07f)
            }
            "split"->{line(0.10f,0.23f,0.35f,0.23f);line(0.35f,0.23f,0.67f,0.77f);line(0.67f,0.77f,0.90f,0.77f);line(0.73f,0.60f,0.90f,0.77f);line(0.73f,0.94f,0.90f,0.77f);line(0.10f,0.77f,0.35f,0.77f);line(0.35f,0.77f,0.67f,0.23f);line(0.67f,0.23f,0.90f,0.23f);line(0.73f,0.06f,0.90f,0.23f);line(0.73f,0.40f,0.90f,0.23f)}
            "reminder"->{
                val path=androidx.compose.ui.graphics.Path().apply{moveTo(w*0.17f,h*0.72f);lineTo(w*0.27f,h*0.58f);lineTo(w*0.27f,h*0.39f);cubicTo(w*0.27f,h*0.13f,w*0.73f,h*0.13f,w*0.73f,h*0.39f);lineTo(w*0.73f,h*0.58f);lineTo(w*0.83f,h*0.72f);close()};drawPath(path,tone);drawCircle(tone,w*0.075f,Offset(w*0.50f,h*0.83f));drawCircle(tone,w*0.055f,Offset(w*0.50f,h*0.15f))
            }
            "info"->{drawCircle(tone,w*0.40f,center,style=Stroke(w*0.075f));drawCircle(tone,w*0.045f,Offset(w*0.50f,h*0.31f));line(0.50f,0.45f,0.50f,0.68f)}
        }
    }
}

@Composable private fun EndOrAnswer(label:String,accept:Boolean,enabled:Boolean=true,size:Dp=58.dp,
    holdForAnswer:Boolean=false,onShortPress:()->Unit={},click:()->Unit) {
    val heldAction by rememberUpdatedState(click)
    val shortAction by rememberUpdatedState(onShortPress)
    val touch=if(holdForAnswer&&enabled)Modifier.pointerInput(Unit){
        detectTapGestures(onPress={
            val started=SystemClock.elapsedRealtime()
            if(tryAwaitRelease()){
                if(SystemClock.elapsedRealtime()-started>=1000L)heldAction() else shortAction()
            }
        })
    }.semantics {
        role=Role.Button
        onClick(label="Open explicit answer confirmation"){shortAction();true}
    } else Modifier.clickable(enabled=enabled,role=Role.Button,onClick=click)
    val p=phonePalette();val tone=if(accept)Color(0xFF14AD7D) else Color(0xFFE52331)
    Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(size).shadow(7.dp,CircleShape).clip(CircleShape).background(if(enabled)tone else p.muted)
             .then(touch).semantics{contentDescription=label},contentAlignment=Alignment.Center) {
            if(accept)PhoneGlyph("phone",Color.White,Modifier.size(30.dp))
            else Canvas(Modifier.size(31.dp)) {
                val w=this.size.width;val h=this.size.height
                val path=androidx.compose.ui.graphics.Path().apply{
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
@Composable private fun IncomingSwipeBar(modifier:Modifier,onAccept:()->Unit,onDecline:()->Unit,opensReplies:Boolean=false,holdToAnswer:Boolean=false) {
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
        }.semantics{contentDescription="Swipe up to ${if(opensReplies)"open quick replies" else if(holdToAnswer)"confirm answer"else "accept"}, swipe down to decline; or use the buttons"},contentAlignment=Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.chip).border(0.6.dp,p.border,CircleShape))
            Box(Modifier.size(21.dp).shadow(1.dp,CircleShape).background(p.card,CircleShape).border(2.dp,p.border,CircleShape))
        }
        Text("Swipe up to ${if(opensReplies)"open replies" else if(holdToAnswer)"confirm answer"else "accept"} · Swipe down to decline",color=p.muted,fontSize=9.sp,lineHeight=12.sp,textAlign=TextAlign.Center)
    }
}
