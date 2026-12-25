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
import androidx.compose.ui.platform.LocalDensity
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
    val parentScroll=rememberScrollState()
    if(panel.isBlank())Column(modifier.fillMaxSize().background(p.page)){
        Row(Modifier.fillMaxWidth().heightIn(min=75.dp).padding(start=4.dp,end=4.dp,top=5.dp),verticalAlignment=Alignment.CenterVertically){
            AudioIconButton("back","Back",onBack)
            Text(if(accessibility)"Accessibility" else "Sounds & Vibration",Modifier.weight(1f).padding(start=6.dp,end=3.dp),fontSize=17.5.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold,color=p.ink)
            AudioIconButton(if(accessibility)"info" else "wave","About settings",{panel="info"})
            AudioIconButton("overflow","More options",{panel="menu"})
        }
        Column(Modifier.weight(1f).verticalScroll(parentScroll).padding(start=14.5.dp,end=14.5.dp,top=0.dp,bottom=16.dp)){
            if(warning.isNotBlank()||issue.isNotBlank()) Text(listOf(warning,issue).filter{it.isNotBlank()}.joinToString("\n"),color=p.danger,fontSize=11.5.sp)
            if(!accessibility){
                AudioSection("RINGING",first=true)
                AudioCard{
                    AudioSystemRow("Phone Ringtone","Managed by Android sound settings","",::systemSound,"bell")
                    AudioDivider()
                    AudioSystemRow("Calling Line Ringtones","Availability depends on your device","",::systemSound,"bell")
                    AudioDivider()
                    RingVolumeRow(volume,::systemSound)
                    AudioDivider()
                    AudioSystemRow("Vibrate on Ring","Incoming-call vibration is managed by Android","System",::systemSound)
                }
                AudioSection("SYSTEM & CALL AUDIO")
                AudioCard{
                    AudioToggle("Keypad Tones","Play local dialpad tones when Android permits",state.keypadTones,{onChange(state.copy(keypadTones=it))})
                    AudioDivider()
                    AudioSystemRow("Call Waiting Chime","Carrier and Android manage second-call alerts","System",::systemSound)
                    AudioDivider()
                    AudioHaptic(state.haptic,{onChange(state.copy(haptic=it))})
                    AudioDivider()
                    AudioSystemRow("Dialpad Audio Route","Android controls the output for keypad tones","System",::systemSound)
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
                    AudioSystemRow("Live Call Captions","System caption support varies by device; no call recording","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("TTY/RTT Mode","Real-time text depends on device and carrier","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("Real-Time Transcription Language","Grapsee has no call transcription service","Unavailable",null)
                }
                AudioSection("AUDIO & HEARING")
                AudioCard{
                    AudioSystemRow("Hearing Aid Compatibility","Review hearing options in Android settings","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("Mono Audio for Calls","Android manages audio accessibility","System",::systemAccess)
                    AudioDivider()
                    AudioSystemRow("Enhance Voice Clarity","No call-audio processing in Grapsee","Unavailable",null)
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
    if(panel.isNotBlank()) PhoneWorkflowSurface(fullPage=true,modifier=modifier,onDismissRequest={panel=""},title={Text(if(panel=="info")"About these settings" else "Settings options")},
        text={
            Text("Grapsee controls only its own dialpad and interaction preferences. Device-wide sound, ringing, caption and hearing options are managed by Android. Availability varies by device.")
            TextButton(onClick={panel="";if(accessibility)systemAccess() else systemSound()}){Text(if(accessibility)"Open Android accessibility settings" else "Open Android sound settings")}
        },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
}
@Composable private fun AudioSection(title:String,first:Boolean=false){
    Text(title,Modifier.padding(start=15.dp,top=if(first)0.dp else 15.dp,bottom=7.dp),fontSize=10.5.sp,lineHeight=13.5.sp,color=phonePalette().muted,fontWeight=FontWeight.Medium)
}
@Composable private fun AudioCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun AudioDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)}
@Composable private fun AudioLabels(title:String,detail:String,modifier:Modifier){
    val p=phonePalette()
    Column(modifier,verticalArrangement=Arrangement.spacedBy(1.5.dp)){
        Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
        Text(detail,color=p.muted,fontSize=10.5.sp,lineHeight=13.5.sp)
    }
}
@Composable private fun AudioToggle(title:String,detail:String,checked:Boolean,onChange:(Boolean)->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().toggleable(value=checked,onValueChange=onChange,role=Role.Switch).heightIn(min=43.5.dp).padding(horizontal=15.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        AudioLabels(title,detail,Modifier.weight(1f))
        Box(Modifier.size(width=35.dp,height=21.dp).clip(CircleShape).background(if(checked)p.accent else p.chip).border(0.65.dp,if(checked)p.accent else p.border,CircleShape).padding(2.dp)){
            Box(Modifier.align(if(checked)Alignment.CenterEnd else Alignment.CenterStart).size(17.dp).clip(CircleShape).background(if(checked)Color.White else p.card).border(if(checked)0.dp else 0.6.dp,if(checked)Color.Transparent else p.border,CircleShape))
        }
    }
}
@Composable private fun AudioSystemRow(title:String,detail:String,value:String,onClick:(()->Unit)?,icon:String?=null){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(enabled=onClick!=null,role=Role.Button){onClick?.invoke()}.heightIn(min=43.5.dp).padding(horizontal=15.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        if(icon!=null) AudioGraphic(icon,p.muted,Modifier.size(21.dp))
        AudioLabels(title,detail,Modifier.weight(1f))
        if(value.isNotBlank()) Box(Modifier.widthIn(max=85.dp).clip(RoundedCornerShape(5.dp)).background(p.chip).padding(horizontal=5.dp,vertical=3.dp)){
            Text(value,color=p.muted,fontSize=10.sp,lineHeight=12.5.sp)
        }
        if(onClick!=null&&value.isBlank()) AudioGraphic("right",p.muted.copy(alpha=0.65f),Modifier.size(13.dp))
    }
}
@Composable private fun AudioHaptic(selected:PhoneHaptic,onChange:(PhoneHaptic)->Unit){
    val p=phonePalette()
    Column(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(horizontal=15.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            val compact=maxWidth<310.dp || LocalDensity.current.fontScale>1.15f
            if(compact){
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Text("Haptic Feedback Strength",color=p.ink,fontSize=12.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium)
                    AudioHapticOptions(selected,onChange)
                }
            } else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Haptic Feedback Strength",Modifier.weight(1f),color=p.ink,fontSize=12.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium)
                AudioHapticOptions(selected,onChange)
            }
        }
        Text("Keypad feedback follows Android haptic settings",color=p.muted,fontSize=10.5.sp,lineHeight=13.5.sp)
    }
}
@Composable private fun AudioHapticOptions(selected:PhoneHaptic,onChange:(PhoneHaptic)->Unit){
    val p=phonePalette()
    val choices=listOf(PhoneHaptic.OFF to "Off",PhoneHaptic.SOFT to "Soft Tactile",PhoneHaptic.CRISP to "Crisp")
    if(LocalDensity.current.fontScale>1.5f){
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            choices.forEach{(value,label)->
                Text(label,color=if(selected==value)MaterialTheme.colorScheme.onPrimary else p.muted,fontSize=10.sp,lineHeight=13.sp,
                    modifier=Modifier.clip(CircleShape).background(if(selected==value)p.accent else p.page).border(0.65.dp,p.border,CircleShape)
                        .selectable(selected=selected==value,role=Role.RadioButton){onChange(value)}.padding(horizontal=9.dp,vertical=5.dp))
            }
        }
    }else Row(Modifier.clip(CircleShape).background(p.page).border(0.65.dp,p.border,CircleShape)){
        choices.forEach{(value,label)->
            Text(label,color=if(selected==value)MaterialTheme.colorScheme.onPrimary else p.muted,fontSize=10.sp,lineHeight=13.sp,
                modifier=Modifier.heightIn(min=22.dp).clip(CircleShape).background(if(selected==value)p.accent else Color.Transparent)
                    .selectable(selected=selected==value,role=Role.RadioButton){onChange(value)}.padding(horizontal=8.dp,vertical=4.dp))
        }
    }
}
@Composable private fun RingVolumeRow(volume:Float?,onClick:()->Unit){
    val p=phonePalette()
    BoxWithConstraints(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick)
        .semantics{contentDescription="Ring Volume. "+(volume?.let{"Android volume "+(it*100).toInt()+" percent"}?:"Volume unavailable")+". Open Android sound settings."}
        .heightIn(min=39.dp).padding(horizontal=15.dp,vertical=6.dp)){
        val compact=maxWidth<250.dp || LocalDensity.current.fontScale>1.25f
        if(compact){
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)){
                Text("Ring Volume",color=p.ink,fontWeight=FontWeight.Medium,fontSize=12.sp,lineHeight=15.sp)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    AudioGraphic("volume",p.muted,Modifier.size(18.dp))
                    Box(Modifier.weight(1f)){if(volume!=null)RingLevel(volume) else Text("System managed",color=p.muted,fontSize=10.5.sp,lineHeight=13.sp)}
                    AudioGraphic("volume",p.muted,Modifier.size(18.dp))
                }
            }
        }else Row(Modifier.fillMaxWidth().align(Alignment.Center),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            AudioGraphic("volume",p.muted,Modifier.size(18.dp))
            Text("Ring Volume",color=p.ink,fontWeight=FontWeight.Medium,fontSize=12.sp,lineHeight=15.sp)
            Box(Modifier.weight(1f),contentAlignment=Alignment.Center){if(volume!=null)RingLevel(volume) else Text("System managed",color=p.muted,fontSize=10.5.sp,lineHeight=13.sp)}
            AudioGraphic("volume",p.muted,Modifier.size(18.dp))
        }
    }
}
@Composable private fun RingLevel(value:Float){
    val p=phonePalette()
    Canvas(Modifier.fillMaxWidth().height(17.dp)){
        val radius=7.dp.toPx().coerceAtMost(size.width/2f)
        val center=size.height/2
        val start=radius
        val end=(size.width-radius).coerceAtLeast(start)
        val thumb=start+(end-start)*value.coerceIn(0f,1f)
        drawLine(p.border,Offset(start,center),Offset(end,center),strokeWidth=3.5.dp.toPx(),cap=StrokeCap.Round)
        drawLine(p.accent,Offset(start,center),Offset(thumb,center),strokeWidth=3.5.dp.toPx(),cap=StrokeCap.Round)
        drawCircle(p.accent,radius,Offset(thumb,center))
    }
}
@Composable private fun AudioFoot(detail:String){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=9.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)){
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
                "wave"->listOf(3.5f to 6f,7f to 13f,10.5f to 20f,14f to 16f,17.5f to 11f,21f to 5f).forEach{(x,h)->line(Offset(x,12f-h/2),Offset(x,12f+h/2))}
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
