package com.grapsee.phone

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Only public system Settings entry points. No carrier commands or private settings APIs. */
internal fun openPublicPhoneSettings(context:Context,wifi:Boolean=false):Boolean = runCatching {
    val action=if(wifi)Settings.ACTION_WIFI_SETTINGS else Settings.ACTION_WIRELESS_SETTINGS
    val intent=Intent(action)
    val resolved=intent.resolveActivity(context.packageManager)?:return false
    val info=context.packageManager.getActivityInfo(resolved,0).applicationInfo
    if((info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0)return false
    intent.component=ComponentName(resolved.packageName,resolved.className)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    true
}.getOrDefault(false)

@Composable internal fun PhoneForwardingSettings(lines:List<AvailableLine>,onBack:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette();val context=LocalContext.current
    var key by rememberSaveable{mutableStateOf("")}
    var panel by rememberSaveable{mutableStateOf("")}
    var notice by remember{mutableStateOf("")}
    val selected=lines.firstOrNull{it.contactKey()==key}?:lines.singleOrNull()
    fun settings(){notice=if(openPublicPhoneSettings(context))"" else "Android network Settings is unavailable on this device."}
    val workflowPage=panel.isNotBlank()&&panel !in setOf("Carrier-managed settings","About Wi-Fi Calling")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        NetworkHeader("Call Forwarding & Waiting",onBack,{panel="Carrier-managed settings"})
        NetworkBody(Modifier.weight(1f),parentScroll){
            Spacer(Modifier.height(7.dp))
            NetworkCard(chip=true){
                if(lines.isEmpty())Text("No authorized calling lines available",Modifier.padding(14.dp),fontSize=12.sp,color=p.muted)
                else Row(Modifier.fillMaxWidth().then(if(lines.size>2)Modifier.horizontalScroll(rememberScrollState()) else Modifier).padding(3.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                    lines.forEach{line->
                        val active=selected?.contactKey()==line.contactKey()
                        val shape=RoundedCornerShape(8.dp)
                        Box((if(lines.size<=2)Modifier.weight(1f) else Modifier.widthIn(min=135.dp,max=250.dp)).heightIn(min=30.dp).clip(shape).background(if(active)p.accent else p.chip).clickable{key=line.contactKey()}.padding(horizontal=10.dp,vertical=7.dp),contentAlignment=Alignment.Center){
                            Text(line.label,fontSize=12.sp,color=if(active)MaterialTheme.colorScheme.onPrimary else p.ink,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
                        }
                    }
                }
            }
            NetworkSection("CALL WAITING",top=20)
            NetworkCard{
                NetworkManaged("Call Waiting","Incoming second-call behavior is managed by your carrier.",toggle=true,action={panel="Call Waiting"})
                NetworkDivider();NetworkManaged("Play Call Waiting Tone","Tone availability is managed by the device.",toggle=true,action={panel="Call Waiting Tone"})
            }
            NetworkSection("CALL FORWARDING"+(selected?.label?.let{" · "+it}?:""))
            NetworkCard{
                listOf("Always Forward" to "Forward all incoming calls","Forward When Busy" to "Forward calls while the line is busy","Forward When Unanswered" to "Forward unanswered calls","Forward When Unreachable" to "Forward when out of coverage or unavailable").forEachIndexed{i,item->
                    if(i>0)NetworkDivider()
                    NetworkManaged(item.first,item.second+" · Carrier managed","forward",value="Managed",chevron=true,action={panel=item.first})
                }
            }
            NetworkSection("VOICEMAIL ROUTING")
            NetworkCard{
                NetworkManaged("Carrier Voicemail Number","Number returned by Android for selected calling account",value=selected?.voicemail?.takeIf{it.isNotBlank()}?:"Unavailable",action={panel="Voicemail routing"})
                NetworkDivider();NetworkManaged("Ringtone Duration Before Forwarding","Forwarding delay is managed by the carrier",chevron=true,action={panel="Forwarding delay"})
            }
            NetworkSection("CARRIER STATUS")
            NetworkCard{
                NetworkManaged("Carrier Settings","Forwarding status cannot be verified here.","shield",value="Settings",accentValue=true,action={settings()})
            }
            if(notice.isNotBlank())Text(notice,Modifier.padding(9.dp),fontSize=11.sp,color=p.danger)
            Spacer(Modifier.weight(1f))
            NetworkFooter("Cellular Call Divert · Forwarding is registered by your carrier. Standard forwarding charges may apply. Grapsee does not send network codes.",boxed=false)
        }
    }
    if(panel.isNotBlank())PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={panel=""},title={Text(panel)},text={Text("Android and your carrier manage this setting. This app cannot read or modify its state. Open network Settings and use your carrier's available controls; no change is made automatically.")},
        confirmButton={TextButton(onClick={panel="";settings()}){Text("Open network Settings")}},dismissButton={TextButton(onClick={panel=""}){Text("Close")}})
}

@Composable internal fun PhoneWifiCallingSettings(lines:List<AvailableLine>,onBack:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette();val context=LocalContext.current
    var key by rememberSaveable{mutableStateOf("")}
    var panel by rememberSaveable{mutableStateOf("")}
    var notice by remember{mutableStateOf("")}
    fun settings(wifi:Boolean=false){notice=if(openPublicPhoneSettings(context,wifi))"" else "Android Settings is unavailable on this device."}
    val workflowPage=panel.isNotBlank()&&panel !in setOf("Carrier-managed settings","About Wi-Fi Calling")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        NetworkHeader("Wi-Fi Calling",onBack,{panel="About Wi-Fi Calling"})
        NetworkBody(Modifier.weight(1f),parentScroll){
            NetworkSection("SIM LINE SELECTION",top=2)
            NetworkCard{
                if(lines.isEmpty())Text("No authorized calling lines available",Modifier.padding(14.dp),fontSize=12.sp,color=p.muted)
                lines.forEachIndexed{i,line->
                    if(i>0)NetworkDivider()
                    val selected=key==line.contactKey()||lines.size==1
                    NetworkManaged(line.label,if(selected)"Selected for review · Wi-Fi calling status unavailable" else "Calling account · status unavailable","sim",toggle=true,action={key=line.contactKey();panel=line.label})
                }
            }
            NetworkSection("CALLING PREFERENCE")
            NetworkCard{
                NetworkManaged("Wi-Fi Preferred","Use Wi-Fi where supported; cellular as fallback.",radio=true,action={panel="Wi-Fi Preferred"})
                NetworkDivider();NetworkManaged("Cellular Preferred","Use cellular where supported; Wi-Fi as fallback.",radio=true,action={panel="Cellular Preferred"})
                NetworkDivider();NetworkManaged("Wi-Fi Only","Availability depends on device and carrier.",radio=true,action={panel="Wi-Fi Only"})
            }
            NetworkSection("NETWORK & AVAILABILITY")
            NetworkCard{
                NetworkManaged("Current Network","Network identity and signal unavailable","wifi",value="",action={settings(true)})
                NetworkDivider();NetworkManaged("IMS Registration Status","Carrier-managed registration status unavailable","registration",value="",action={panel="IMS Registration"})
                NetworkDivider();NetworkManaged("Wi-Fi Call Quality","No latency or voice quality measurements","wifiPhone",value="",action={panel="Wi-Fi Call Quality"})
            }
            if(notice.isNotBlank())Text(notice,Modifier.padding(9.dp),fontSize=11.sp,color=p.danger)
            Spacer(Modifier.weight(1f))
            NetworkFooter("Carrier Requirement · Wi-Fi calling requires an active cellular subscription and carrier provisioning. Emergency routing remains under Android and carrier control.")
        }
    }
    if(panel.isNotBlank())PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={panel=""},title={Text(panel)},text={Text("Wi-Fi calling, registration and calling preference are controlled by your carrier and Android. These values are unavailable to this app. Open network Settings to review supported choices.")},
        confirmButton={TextButton(onClick={panel="";settings()}){Text("Open network Settings")}},dismissButton={TextButton(onClick={panel=""}){Text("Close")}})
}

/** Width-normalized settings layout; scrolls when the real text cannot fit. */
@Composable internal fun NetworkBody(modifier:Modifier=Modifier,scrollState:ScrollState=rememberScrollState(),content:@Composable ColumnScope.()->Unit){
    BoxWithConstraints(modifier.fillMaxWidth()){
        val viewport=maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(scrollState).heightIn(min=viewport).padding(horizontal=14.dp,vertical=3.dp),content=content)
    }
}
@Composable internal fun NetworkHeader(title:String,back:()->Unit,info:()->Unit,actionIcon:String="info"){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=69.dp).padding(start=2.dp,end=2.dp,top=5.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=back,modifier=Modifier.size(48.dp).semantics{contentDescription="Back"}){PhoneGlyph("back",p.muted,Modifier.size(22.dp))}
        Text(title,Modifier.weight(1f),fontSize=17.5.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold,color=p.ink)
        IconButton(onClick=info,modifier=Modifier.size(44.dp).semantics{contentDescription="Information"}){NetworkGlyph(actionIcon,p.muted,Modifier.size(22.dp))}
        IconButton(onClick=info,modifier=Modifier.size(40.dp).semantics{contentDescription="More options"}){PhoneGlyph("overflow",p.muted,Modifier.size(20.dp))}
    }
}
@Composable internal fun NetworkCard(chip:Boolean=false,content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(11.dp)
    Column(Modifier.fillMaxWidth().shadow(if(chip)0.dp else 1.dp,shape).clip(shape).background(if(chip)p.chip else p.card).border(0.7.dp,p.border,shape),content=content)
}
@Composable internal fun NetworkSection(label:String,top:Int=15){Text(label,Modifier.padding(start=15.dp,top=top.dp,bottom=7.dp),fontSize=10.5.sp,lineHeight=13.sp,color=phonePalette().muted,fontWeight=FontWeight.Medium)}
@Composable internal fun NetworkDivider(){HorizontalDivider(thickness=0.6.dp,color=phonePalette().border)}
@Composable internal fun NetworkFooter(message:String,boxed:Boolean=true){
    val p=phonePalette()
    Box(Modifier.padding(top=18.dp,bottom=13.dp)){
        val body:@Composable ()->Unit={
            Row(Modifier.fillMaxWidth().padding(horizontal=if(boxed)12.dp else 2.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.Top){
                PhoneGlyph("check",p.muted,Modifier.padding(top=1.dp).size(15.dp))
                Text(message,Modifier.weight(1f),fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
            }
        }
        if(boxed)NetworkCard{body()} else body()
    }
}
@Composable internal fun NetworkManaged(title:String,detail:String,icon:String?=null,value:String="Managed",toggle:Boolean=false,radio:Boolean=false,chevron:Boolean=false,accentValue:Boolean=false,action:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=49.dp).clickable(onClick=action).padding(horizontal=15.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
        if(icon!=null)NetworkGlyph(icon,p.muted,Modifier.size(19.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,fontSize=12.5.sp,lineHeight=15.sp,color=p.ink,fontWeight=FontWeight.Medium)
            Text(detail,fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
        }
        if(toggle||radio) PhoneCapabilityStatus(value)
        else {
            if(value.isNotEmpty())Text(value,Modifier.widthIn(max=101.dp),fontSize=11.sp,lineHeight=13.sp,color=if(accentValue)p.accent else p.muted,textAlign=TextAlign.End)
            NetworkGlyph("chevron",p.muted.copy(alpha=.65f),Modifier.size(13.dp))
        }
    }
}
/** A read-only capability is not an off toggle or unselected radio. */
@Composable internal fun PhoneCapabilityStatus(label:String){
    val p=phonePalette(); val shape=RoundedCornerShape(5.dp)
    Text(label,Modifier.widthIn(max=92.dp).clip(shape).background(p.chip).padding(horizontal=6.dp,vertical=4.dp),
        fontSize=10.sp,lineHeight=13.sp,color=p.muted,textAlign=TextAlign.End)
}
@Composable internal fun NetworkSwitch(checked:Boolean,enabled:Boolean,onChange:(Boolean)->Unit){
    val p=phonePalette();val shape=CircleShape
    Box(Modifier.width(39.dp).height(24.dp).clip(shape).background(if(checked)p.accent else p.chip).border(0.65.dp,p.border,shape)
        .then(if(enabled)Modifier.toggleable(value=checked,role=Role.Switch,onValueChange=onChange)else Modifier.semantics{contentDescription=if(checked)"On; editing unavailable" else "Off; editing unavailable"}).padding(2.dp),contentAlignment=if(checked)Alignment.CenterEnd else Alignment.CenterStart){
        Box(Modifier.size(20.dp).clip(shape).background(if(checked)Color.White else p.card).border(0.55.dp,p.border,shape))
    }
}
@Composable internal fun NetworkGlyph(name:String,color:Color,modifier:Modifier){
    if(name !in listOf("forward","wifi","sim","shield","database","info","registration","wifiPhone","chevron")){PhoneGlyph(name,color,modifier);return}
    Canvas(modifier){scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
        fun l(x:Float,y:Float,xx:Float,yy:Float)=drawLine(color,Offset(x,y),Offset(xx,yy),1.7f,cap=StrokeCap.Round)
        when(name){
            "forward"->{drawPath(Path().apply{moveTo(4f,20f);lineTo(4f,15f);quadraticBezierTo(4f,10f,9f,10f);lineTo(21f,10f);moveTo(15f,4f);lineTo(21f,10f);lineTo(15f,16f)},color,style=Stroke(1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round))}
            "wifi"->{drawPath(Path().apply{moveTo(2f,8f);cubicTo(8f,2f,16f,2f,22f,8f);moveTo(6f,12f);cubicTo(10f,8f,14f,8f,18f,12f);moveTo(9f,16f);cubicTo(11f,14f,13f,14f,15f,16f)},color,style=Stroke(1.8f));drawCircle(color,1.5f,Offset(12f,20f))}
            "sim"->{drawPath(Path().apply{moveTo(5f,2f);lineTo(15f,2f);lineTo(20f,7f);lineTo(20f,22f);lineTo(5f,22f);close()},color,style=Stroke(1.8f));l(9f,12f,16f,12f);l(9f,16f,16f,16f)}
            "shield"->{drawPath(Path().apply{moveTo(12f,2f);lineTo(21f,6f);lineTo(21f,12f);cubicTo(20f,18f,16f,21f,12f,23f);cubicTo(8f,21f,4f,18f,3f,12f);lineTo(3f,6f);close()},color,style=Stroke(1.7f));l(7f,12f,10f,15f);l(10f,15f,17f,8f)}
            "chevron"->{l(9f,5f,16f,12f);l(16f,12f,9f,19f)}
            "info"->{drawCircle(color,10f,Offset(12f,12f),style=Stroke(1.8f));drawCircle(color,1.15f,Offset(12f,7f));l(12f,11f,12f,17f);l(10f,17f,14f,17f)}
            "registration"->{drawPath(Path().apply{moveTo(12f,2f);lineTo(16f,4f);lineTo(20f,5f);lineTo(21f,10f);lineTo(23f,13f);lineTo(20f,17f);lineTo(18f,21f);lineTo(13f,21f);lineTo(9f,23f);lineTo(5f,20f);lineTo(4f,16f);lineTo(2f,12f);lineTo(4f,8f);lineTo(5f,4f);lineTo(9f,4f);close()},color,style=Stroke(1.7f,join=StrokeJoin.Round));l(8f,12f,11f,15f);l(11f,15f,17f,9f)}
            "wifiPhone"->{drawPath(Path().apply{moveTo(4f,3f);lineTo(8f,3f);lineTo(10f,8f);lineTo(7f,10f);quadraticBezierTo(10f,16f,15f,17f);lineTo(17f,14f);lineTo(22f,16f);lineTo(22f,20f);quadraticBezierTo(21f,23f,16f,22f);quadraticBezierTo(4f,19f,2f,7f);close();moveTo(13f,3f);quadraticBezierTo(19f,1f,23f,6f);moveTo(14f,7f);quadraticBezierTo(18f,5f,21f,9f)},color,style=Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round))}
            "database"->{drawOval(color,Offset(3f,2f),androidx.compose.ui.geometry.Size(18f,6f),style=Stroke(1.7f));l(3f,5f,3f,19f);l(21f,5f,21f,19f);drawPath(Path().apply{moveTo(3f,12f);cubicTo(8f,17f,16f,17f,21f,12f);moveTo(3f,19f);cubicTo(8f,24f,16f,24f,21f,19f)},color,style=Stroke(1.7f))}
        }
    }}
}
