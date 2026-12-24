package com.grapsee.phone

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private fun currentRingVolume(context:Context):Float?=runCatching{
    val audio=context.getSystemService(AudioManager::class.java) ?: return@runCatching null
    val max=audio.getStreamMaxVolume(AudioManager.STREAM_RING)
    if(max<=0) null else (audio.getStreamVolume(AudioManager.STREAM_RING).toFloat()/max).coerceIn(0f,1f)
}.getOrNull()

@Composable internal fun PhoneAudioAccessibility(
    accessibility:Boolean,state:PhoneInteractionState,onChange:(PhoneInteractionState)->Unit,
    onBack:()->Unit,modifier:Modifier=Modifier,warning:String=""
){
    val p=phonePalette();val context=LocalContext.current
    var panel by rememberSaveable{mutableStateOf("")}
    var issue by rememberSaveable{mutableStateOf("")}
    var volume by remember{mutableStateOf<Float?>(null)}
    fun openSystem(action:String){
        val ok=runCatching{
            val intent=Intent(action)
            val result=intent.resolveActivity(context.packageManager)?:return@runCatching false
            @Suppress("DEPRECATION")
            val app=context.packageManager.getActivityInfo(result,0).applicationInfo
            val mask=android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            if(app.flags and mask==0)return@runCatching false
            context.startActivity(intent.setComponent(result));true
        }.getOrDefault(false)
        issue=if(ok)"" else "The requested system settings are unavailable on this device."
    }
    fun systemSound(){openSystem(Settings.ACTION_SOUND_SETTINGS)}
    fun systemAccess(){openSystem(Settings.ACTION_ACCESSIBILITY_SETTINGS)}
    LaunchedEffect(accessibility){
        if(!accessibility) while(true){volume=currentRingVolume(context);delay(1500)}
    }
    Column(modifier.fillMaxSize().background(p.page)){
        Row(Modifier.fillMaxWidth().heightIn(min=63.dp).padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
            AudioIconButton("back","Back",onBack)
            Text(if(accessibility)"Accessibility" else "Sounds & Vibration",Modifier.weight(1f).padding(start=6.dp,end=3.dp),fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium,color=p.ink)
            AudioIconButton(if(accessibility)"info" else "wave","About settings",{panel="info"})
            AudioIconButton("overflow","More options",{panel="menu"})
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start=15.dp,end=15.dp,top=12.dp,bottom=16.dp)){
            if(warning.isNotBlank()||issue.isNotBlank()) Text(listOf(warning,issue).filter{it.isNotBlank()}.joinToString("\n"),color=p.danger,fontSize=11.5.sp)
            if(!accessibility){
                AudioSection("RINGING",first=true)
                AudioCard{
                    AudioSystemRow("Phone Ringtone","Managed by Android sound settings","",::systemSound,"bell")
                    AudioDivider()
                    AudioSystemRow("Calling Line Ringtones","Per-account tones depend on your device","",::systemSound,"bell")
                    AudioDivider()
                    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=::systemSound).heightIn(min=40.dp).padding(horizontal=15.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        AudioGraphic("volume",p.muted,Modifier.size(18.dp))
                        Text("Ring Volume",color=p.ink,fontWeight=FontWeight.Medium,fontSize=12.5.sp)
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            if(volume!=null) {
                                val v=volume!!
                                Box(Modifier.fillMaxWidth().height(14.dp),contentAlignment=Alignment.CenterStart){
                                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(p.border))
                                    Box(Modifier.fillMaxWidth(v).height(4.dp).clip(CircleShape).background(p.accent))
                                    BoxWithConstraints(Modifier.fillMaxWidth()){
                                        Box(Modifier.offset(x=(maxWidth-13.dp).coerceAtLeast(0.dp)*v).size(13.dp).clip(CircleShape).background(p.accent))
                                    }
                                }
                                Text("Android · ${(v*100).toInt()}%",color=p.muted,fontSize=9.5.sp)
                            }else Text("System managed",color=p.muted,fontSize=10.5.sp)
                        }
                        AudioGraphic("volume",p.muted,Modifier.size(18.dp))
                    }
                    AudioDivider()
                    AudioSystemRow("Vibrate on Ring","Incoming-call vibration is controlled by Android","System",::systemSound)
                }
                AudioSection("SYSTEM & CALL AUDIO")
                AudioCard{
                    AudioToggle("Keypad Tones","Play local dialpad tones when Android permits",state.keypadTones,{onChange(state.copy(keypadTones=it))})
                    AudioDivider()
                    AudioSystemRow("Call Waiting Chime","Carrier and system manage second-call alerts","System",::systemSound)
                    AudioDivider()
                    AudioHaptic(state.haptic,{onChange(state.copy(haptic=it))})
                    AudioDivider()
                    AudioSystemRow("Dialpad Audio Route","Android controls audio output for local tones","System",::systemSound)
                }
                AudioSection("DO NOT DISTURB & SILENCE")
                AudioCard{
                    AudioSystemRow("Flip to Silence","Grapsee does not monitor device motion","Unavailable",null)
                    AudioDivider()
                    AudioSystemRow("Ring During Active Call","Android manages the sound of subsequent calls","System",::systemSound)
                }
                Spacer(Modifier.height(15.dp))
                AudioCard{
                    AudioFoot("Local-only audio preferences. System sound settings remain under your control. No call audio is recorded or uploaded.")
                }
            } else {
                AudioSection("REAL-TIME TEXT & CAPTIONS",first=true)
                AudioCard{
                    AudioSystemRow("Live Call Captions","System caption support varies by device; Grapsee does not record calls","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("TTY/RTT Mode","Real-time text depends on Android and carrier support","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("Real-Time Transcription Language","Grapsee has no call transcription service","Unavailable",null)
                }
                AudioSection("AUDIO & HEARING")
                AudioCard{
                    AudioSystemRow("Hearing Aid Compatibility","Review hearing accessibility in Android settings","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("Mono Audio for Calls","Audio accessibility is managed by Android","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("Enhance Voice Clarity","Grapsee does not process or alter call audio","Unavailable",null)
                }
                AudioSection("VISUAL & INTERACTION")
                AudioCard{
                    AudioToggle("Large Dialpad Buttons","Increase size and contrast of local phone keypad",state.largeDialpad,{onChange(state.copy(largeDialpad=it))})
                    AudioDivider()
                    AudioSystemRow("Flash on Incoming Call","Review Android's flash notification support","System",::systemAccess)
                    AudioDivider()
                    AudioToggle("Hold to Answer","Require a one-second hold instead of a single tap to accept calls",state.holdToAnswer,{onChange(state.copy(holdToAnswer=it))})
                }
                Spacer(Modifier.height(15.dp))
                AudioCard{AudioFoot("Local-only interaction settings. No call audio or transcription is captured or shared by Grapsee Phone.")}
            }
        }
    }
    if(panel.isNotBlank()) PhoneSheet(onDismissRequest={panel=""},title={Text(if(panel=="info")"About these settings" else "Settings options")},
        text={
            Text("Grapsee controls only its own dialpad and interaction preferences. Device-wide sound, ringing, caption and hearing options are managed by Android. Availability varies by device.")
            TextButton(onClick={panel="";if(accessibility)systemAccess() else systemSound()}){Text(if(accessibility)"Open Android accessibility settings" else "Open Android sound settings")}
        },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
}
@Composable private fun AudioSection(title:String,first:Boolean=false){
    Text(title,Modifier.padding(start=15.dp,top=if(first)0.dp else 16.dp,bottom=7.dp),fontSize=10.5.sp,lineHeight=14.sp,color=phonePalette().muted,fontWeight=FontWeight.Medium)
}
@Composable private fun AudioCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun AudioDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)}
@Composable private fun AudioLabels(title:String,detail:String,modifier:Modifier){
    val p=phonePalette()
    Column(modifier,verticalArrangement=Arrangement.spacedBy(2.dp)){
        Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
        Text(detail,color=p.muted,fontSize=10.8.sp,lineHeight=14.sp)
    }
}
@Composable private fun AudioToggle(title:String,detail:String,checked:Boolean,onChange:(Boolean)->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().toggleable(value=checked,onValueChange=onChange,role=Role.Switch).heightIn(min=44.dp).padding(horizontal=15.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        AudioLabels(title,detail,Modifier.weight(1f))
        Box(Modifier.size(width=36.dp,height=22.dp).clip(CircleShape).background(if(checked)p.accent else p.chip).border(0.65.dp,if(checked)p.accent else p.border,CircleShape).padding(2.dp)){
            Box(Modifier.align(if(checked)Alignment.CenterEnd else Alignment.CenterStart).size(18.dp).clip(CircleShape).background(if(checked)Color.White else p.muted))
        }
    }
}
@Composable private fun AudioSystemRow(title:String,detail:String,value:String,onClick:(()->Unit)?,icon:String?=null){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(enabled=onClick!=null,role=Role.Button){onClick?.invoke()}.heightIn(min=44.dp).padding(horizontal=15.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        if(icon!=null) AudioGraphic(icon,p.muted,Modifier.size(21.dp))
        AudioLabels(title,detail,Modifier.weight(1f))
        if(value.isNotBlank())Text(value,color=p.muted,fontSize=10.5.sp,lineHeight=14.sp,modifier=Modifier.widthIn(max=95.dp))
        if(onClick!=null) AudioGraphic("right",p.muted,Modifier.size(13.dp))
    }
}
@Composable private fun AudioHaptic(selected:PhoneHaptic,onChange:(PhoneHaptic)->Unit){
    val p=phonePalette()
    Column(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            val compact=maxWidth<315.dp
            if(compact){
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Text("Haptic Feedback Strength",color=p.ink,fontSize=12.5.sp,fontWeight=FontWeight.Medium)
                    AudioHapticOptions(selected,onChange)
                }
            } else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Haptic Feedback Strength",Modifier.weight(1f),color=p.ink,fontSize=12.5.sp,fontWeight=FontWeight.Medium)
                AudioHapticOptions(selected,onChange)
            }
        }
        Text("Keypad feedback follows Android haptic settings",color=p.muted,fontSize=10.8.sp,lineHeight=14.sp)
    }
}
@Composable private fun AudioHapticOptions(selected:PhoneHaptic,onChange:(PhoneHaptic)->Unit){
    val p=phonePalette()
    Row(Modifier.clip(CircleShape).background(p.page).border(0.65.dp,p.border,CircleShape)){
        listOf(PhoneHaptic.OFF to "Off",PhoneHaptic.SOFT to "Soft Tactile",PhoneHaptic.CRISP to "Crisp").forEach{(value,label)->
            Text(label,color=if(selected==value)Color.White else p.muted,fontSize=10.sp,
                modifier=Modifier.clip(CircleShape).background(if(selected==value)p.accent else Color.Transparent)
                    .selectable(selected=selected==value,role=Role.RadioButton){onChange(value)}.padding(horizontal=9.dp,vertical=5.dp))
        }
    }
}
@Composable private fun AudioFoot(detail:String){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=10.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        PhoneGlyph("check",p.muted,Modifier.size(13.dp))
        Text(detail,color=p.muted,fontSize=10.5.sp,lineHeight=14.sp,modifier=Modifier.weight(1f))
    }
}
@Composable private fun AudioIconButton(icon:String,description:String,onClick:()->Unit){
    val p=phonePalette()
    Box(Modifier.size(43.dp).clip(CircleShape).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=description},contentAlignment=Alignment.Center){AudioGraphic(icon,p.muted,Modifier.size(21.dp))}
}
@Composable private fun AudioGraphic(name:String,color:Color,modifier:Modifier=Modifier){
    if(name in listOf("back","info","overflow")){PhoneGlyph(name,color,modifier);return}
    Canvas(modifier){
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
            fun line(a:Offset,b:Offset,width:Float=1.8f)=drawLine(color,a,b,width,StrokeCap.Round)
            when(name){
                "right"->{line(Offset(9f,5f),Offset(15f,12f));line(Offset(15f,12f),Offset(9f,19f))}
                "wave"->listOf(5f to 6f,9f to 12f,13f to 18f,17f to 12f,21f to 6f).forEach{(x,h)->line(Offset(x,12f-h/2),Offset(x,12f+h/2))}
                "volume"->{
                    val path=Path().apply{moveTo(3f,9f);lineTo(7f,9f);lineTo(12f,4f);lineTo(12f,20f);lineTo(7f,15f);lineTo(3f,15f);close()}
                    drawPath(path,color,style=Stroke(1.8f))
                    val waves=Path().apply{moveTo(15f,8f);quadraticBezierTo(19f,12f,15f,16f);moveTo(18.5f,5f);quadraticBezierTo(24f,12f,18.5f,19f)}
                    drawPath(waves,color,style=Stroke(1.7f,cap=StrokeCap.Round))
                }
                "bell"->{
                    val bell=Path().apply{moveTo(4f,18f);lineTo(6.5f,15f);lineTo(6.5f,9f);cubicTo(6.5f,2.5f,17.5f,2.5f,17.5f,9f);lineTo(17.5f,15f);lineTo(20f,18f);close()}
                    drawPath(bell,color,style=Stroke(1.8f));line(Offset(12f,1.5f),Offset(12f,4f));drawCircle(color,1.5f,Offset(12f,20.5f))
                }
            }
        }
    }
}
