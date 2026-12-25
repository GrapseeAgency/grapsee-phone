package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** An app-level preference is never described as the device's default SIM. */
internal fun simNetworkDefaultLabel(routing:PhoneRoutingState,labels:Map<String,String>):String =
    if(routing.defaultLineKey.isBlank()) "App preference · Ask every time"
    else labels[routing.defaultLineKey]?.let{"App preference · "+it} ?: "App preference unavailable · Review line"

@Composable internal fun PhoneSimNetwork(
    availableLines:List<AvailableLine>,routing:PhoneRoutingState,roleReady:Boolean,
    onCallingLines:()->Unit,onBack:()->Unit,modifier:Modifier=Modifier,warning:String=""
){
    val p=phonePalette()
    val context=LocalContext.current
    var panel by rememberSaveable{mutableStateOf("")}
    var notice by rememberSaveable{mutableStateOf("")}
    val labels=availableLines.associate{it.contactKey() to it.label}
    fun openSettings(){
        notice=if(openPublicPhoneSettings(context))"" else "Android network Settings is unavailable on this device."
    }
    val workflowPage=panel.isNotBlank()&&panel !in setOf("About SIM & Network","SIM & Network options")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        Row(Modifier.fillMaxWidth().heightIn(min=75.dp).padding(start=4.dp,end=4.dp,top=5.dp),verticalAlignment=Alignment.CenterVertically){
            SimNetworkIconButton("back","Back",onBack)
            Text("SIM & Network",Modifier.weight(1f).padding(start=6.dp,end=3.dp),color=p.ink,fontSize=17.5.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold)
            SimNetworkIconButton("info","About SIM and network",{panel="About SIM & Network"})
            SimNetworkIconButton("overflow","More options",{panel="SIM & Network options"})
        }
        Column(Modifier.weight(1f).verticalScroll(parentScroll).padding(start=14.5.dp,end=14.5.dp,top=0.dp,bottom=16.dp)){
            if(warning.isNotBlank()||notice.isNotBlank()) Text(listOf(warning,notice).filter{it.isNotBlank()}.joinToString("\n"),color=p.danger,fontSize=11.sp,lineHeight=14.sp,modifier=Modifier.padding(bottom=6.dp))
            SimNetworkSection("SIM CARDS",first=true)
            SimNetworkCard{
                if(availableLines.isEmpty()){
                    SimNetworkRow("sim","No calling lines available",if(roleReady)"Android has not supplied any usable calling accounts." else "Select Grapsee as the default phone app and allow calling access to review accounts.",null,null)
                }else availableLines.forEachIndexed{i,line->
                    if(i>0)SimNetworkDivider()
                    SimNetworkRow("sim",line.label,"Telecom calling account","Available",{panel="Calling accounts"})
                }
            }
            SimNetworkSection("DEFAULT CALLING & DATA")
            SimNetworkCard{
                SimNetworkRow("phone","App Default Calling Line",simNetworkDefaultLabel(routing,labels),null,onCallingLines)
                SimNetworkDivider()
                SimNetworkRow("message","Default SMS SIM","Android-managed preference",null,{panel="Default SMS SIM"})
                SimNetworkDivider()
                SimNetworkRow("network","Mobile Data","Android-managed preference",null,{panel="Mobile Data"})
            }
            SimNetworkSection("NETWORK & CARRIER")
            SimNetworkCard{
                SimNetworkRow("network","Preferred Network Type","Device and carrier managed",null,{panel="Preferred Network Type"})
                SimNetworkDivider()
                SimNetworkRow("hd","VoLTE HD Calls","Support and configuration depend on carrier","System",{panel="VoLTE HD Calls"})
                SimNetworkDivider()
                SimNetworkRow("roaming","Data Roaming","Android manages mobile data roaming","System",{panel="Data Roaming"})
                SimNetworkDivider()
                SimNetworkRow("tower","Carrier Selection","Device and carrier managed",null,{panel="Carrier Selection"})
            }
            Spacer(Modifier.height(15.dp))
            SimNetworkCard{
                Row(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=10.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    PhoneGlyph("check",p.muted,Modifier.size(13.dp))
                    Text("Local-only privacy · Grapsee stores its own calling preferences on this device. Android and your carrier manage SIM profiles and network configuration.",Modifier.weight(1f),fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
                }
            }
        }
    }
    if(panel.isNotBlank()) PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,
        onDismissRequest={panel=""},
        title={Text(panel)},
        text={
            Text(when(panel){
                "About SIM & Network","Calling accounts"->"Only usable calling accounts supplied by Android Telecom appear here. Grapsee cannot verify physical SIM slots, line numbers, active data SIM, network mode, roaming, signal strength or VoLTE status with the available access."
                "SIM & Network options"->"App calling-line rules are stored locally. Android and your carrier manage device SIM and network settings; no settings change is made by opening this page."
                else->"This preference is managed by Android and your carrier. Grapsee does not read or change it. You can review supported device options in Android network Settings; availability depends on your device."
            })
            if(panel=="SIM & Network options") TextButton(onClick={panel="";onCallingLines()}){Text("App calling-line rules")}
        },
        confirmButton={TextButton(onClick={panel="";openSettings()}){Text("Open Android network Settings")}},
        dismissButton={TextButton(onClick={panel=""}){Text("Close")}}
    )
}

@Composable private fun SimNetworkSection(title:String,first:Boolean=false){
    Text(title,Modifier.padding(start=15.dp,top=if(first)0.dp else 15.dp,bottom=7.dp),fontSize=10.5.sp,lineHeight=13.5.sp,color=phonePalette().muted,fontWeight=FontWeight.Medium)
}
@Composable private fun SimNetworkCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun SimNetworkDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)}

@Composable private fun SimNetworkRow(icon:String,title:String,detail:String,value:String?,onClick:(()->Unit)?){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().then(if(onClick!=null)Modifier.clickable(role=Role.Button,onClick=onClick) else Modifier)
        .heightIn(min=49.dp).padding(horizontal=15.dp,vertical=7.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        SimNetworkGraphic(icon,p.muted,Modifier.size(19.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
            Text(detail,color=p.muted,fontSize=10.5.sp,lineHeight=13.5.sp)
        }
        if(value!=null) Box(Modifier.widthIn(max=85.dp).clip(RoundedCornerShape(5.dp))
            .background(if(value=="Available")p.badge else p.chip).padding(horizontal=7.dp,vertical=4.dp)){
            Text(value,fontSize=10.5.sp,lineHeight=13.sp,color=if(value=="Available")p.badgeInk else p.muted)
        }
        if(onClick!=null&&value==null) SimNetworkGraphic("right",p.muted.copy(alpha=0.65f),Modifier.size(15.dp))
    }
}
@Composable private fun SimNetworkIconButton(icon:String,description:String,onClick:()->Unit){
    Box(Modifier.size(43.dp).clip(CircleShape).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=description},contentAlignment=Alignment.Center){
        PhoneGlyph(icon,phonePalette().muted,Modifier.size(21.dp))
    }
}
@Composable private fun SimNetworkGraphic(icon:String,color:Color,modifier:Modifier=Modifier){
    if(icon=="phone"||icon=="message"){PhoneGlyph(icon,color,modifier);return}
    Canvas(modifier){
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
            fun line(x:Float,y:Float,xx:Float,yy:Float,width:Float=1.9f)=drawLine(color,Offset(x,y),Offset(xx,yy),width,StrokeCap.Round)
            when(icon){
                "right"->{line(9f,5f,15.5f,12f);line(15.5f,12f,9f,19f)}
                "sim"->{
                    val outline=Path().apply{
                        moveTo(5.5f,2.5f);lineTo(15f,2.5f);lineTo(19.7f,7.3f);lineTo(19.7f,21.5f);lineTo(5.5f,21.5f);close()
                    }
                    drawPath(outline,color,style=Stroke(1.8f,join=StrokeJoin.Round))
                    drawRoundRect(color,Offset(8.5f,10f),Size(8f,8f),CornerRadius(1f),style=Stroke(1.3f))
                    line(12.5f,10f,12.5f,18f,1.2f);line(8.5f,14f,16.5f,14f,1.2f)
                }
                "network"->listOf(5f to 5f,9.5f to 9f,14f to 14f,18.5f to 19f).forEach{(x,h)->line(x,21f-h,x,21f,2.2f)}
                "hd"->{
                    drawRoundRect(color,Offset(2.5f,4.5f),Size(19f,15f),CornerRadius(2.2f),style=Stroke(1.7f))
                    line(6.5f,8.5f,6.5f,15.5f,1.5f);line(10f,8.5f,10f,15.5f,1.5f);line(6.5f,12f,10f,12f,1.5f)
                    val d=Path().apply{moveTo(13f,8.5f);lineTo(15f,8.5f);cubicTo(19f,8.5f,19f,15.5f,15f,15.5f);lineTo(13f,15.5f);close()}
                    drawPath(d,color,style=Stroke(1.4f,join=StrokeJoin.Round))
                }
                "roaming"->{
                    val plane=Path().apply{moveTo(3f,3.5f);lineTo(9f,5f);lineTo(12f,2f);lineTo(13f,2.5f);lineTo(12.5f,6.4f);lineTo(20f,8.5f);lineTo(17.5f,11f);lineTo(11f,9.4f);lineTo(7f,12f);lineTo(4.5f,11f);lineTo(7.5f,8.3f);close()}
                    drawPath(plane,color)
                    drawCircle(color,4.7f,Offset(17f,17f),style=Stroke(1.4f));line(12.3f,17f,21.7f,17f,1.1f)
                    val arc=Path().apply{moveTo(17f,12.3f);cubicTo(13.5f,14f,13.5f,20f,17f,21.7f);cubicTo(20.5f,20f,20.5f,14f,17f,12.3f)}
                    drawPath(arc,color,style=Stroke(1.1f));line(3f,18f,9f,18f,1.5f)
                }
                "tower"->{
                    line(12f,8f,6f,21f);line(12f,8f,18f,21f);line(8.2f,16.5f,15.8f,16.5f,1.5f)
                    drawCircle(color,1.7f,Offset(12f,8f))
                    val arcs=Path().apply{moveTo(8.3f,4.6f);quadraticBezierTo(5.4f,8f,8.3f,11.4f);moveTo(15.7f,4.6f);quadraticBezierTo(18.6f,8f,15.7f,11.4f);moveTo(5.6f,2.3f);quadraticBezierTo(0.9f,8f,5.6f,14f);moveTo(18.4f,2.3f);quadraticBezierTo(23.1f,8f,18.4f,14f)}
                    drawPath(arcs,color,style=Stroke(1.5f,cap=StrokeCap.Round))
                }
            }
        }
    }
}
