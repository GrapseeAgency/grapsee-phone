package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Reference 756×1344 mapped to 390dp. Global panel anchors (status bar included):
 * intro 99–161, account section 193–281, routing 348–478, advanced 512–642, footer 654.
 * No SIP stack, registration, credential store or VoIP network exists in this app.
 */
@Composable internal fun PhoneSipSettings(
    routingLabel:String,onBack:()->Unit,onRouting:()->Unit,modifier:Modifier=Modifier
) {
    val p=phonePalette()
    var panel by remember{mutableStateOf("")}
    val route=routingLabel.trim().ifBlank{"Android-managed calling line"}
    Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.fillMaxWidth().heightIn(min=72.dp).padding(start=5.dp,end=6.dp,top=6.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.width(45.dp),contentAlignment=Alignment.CenterStart) { PhoneListButton("back","Back",onBack) }
            Text("SIP & Internet Calling",fontSize=18.sp,lineHeight=22.sp,letterSpacing=(-0.25).sp,color=p.ink,
                fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f).semantics{heading()})
            PhoneListButton("plus","Add SIP Account",{panel="Add SIP Account"})
            PhoneListButton("overflow","SIP settings options",{panel="About SIP Calling"})
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
            .padding(start=14.5.dp,end=14.5.dp,top=3.dp,bottom=12.dp)) {
            SipCard {
                Row(Modifier.fillMaxWidth().heightIn(min=61.dp).clickable(role=Role.Button){panel="Internet & VoIP Calling (SIP)"}
                    .padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
                    SipGlyph("internetPhone",p.muted,Modifier.size(24.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                        Text("Internet & VoIP Calling (SIP)",color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium)
                        Text("SIP calling over Wi-Fi or mobile data is unavailable in Grapsee.",fontSize=11.sp,lineHeight=13.5.sp,letterSpacing=0.sp,color=p.muted)
                    }
                    Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        SipUnavailableSwitch()
                        Text("SIP unavailable",color=p.muted,fontSize=10.5.sp,lineHeight=13.sp,textAlign=TextAlign.Center)
                    }
                }
            }
            SipSection("CONFIGURED ACCOUNTS (0)")
            SipCard {
                Row(Modifier.fillMaxWidth().heightIn(min=87.dp).padding(horizontal=14.dp,vertical=15.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
                    SipGlyph("account",p.muted,Modifier.size(24.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text("No configured SIP accounts",color=p.ink,fontSize=13.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
                        Text("Grapsee Phone has no SIP registrar or account connection.",color=p.muted,fontSize=11.sp,lineHeight=14.sp)
                    }
                    IconButton(onClick={panel="SIP accounts"},modifier=Modifier.size(34.dp)) {
                        SipGlyph("settings",p.muted,Modifier.size(20.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=10.dp,bottom=4.dp),horizontalArrangement=Arrangement.Center) {
                Row(Modifier.heightIn(min=27.dp).clip(CircleShape).border(0.75.dp,p.border,CircleShape)
                    .clickable(role=Role.Button){panel="Add SIP Account"}.padding(horizontal=14.dp,vertical=5.dp),
                    horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                    PhoneGlyph("plus",p.accent,Modifier.size(15.dp))
                    Text("Add SIP Account",color=p.accent,fontSize=12.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium)
                }
            }
            SipSection("CALL ROUTING PREFERENCES")
            SipCard {
                SipRow("Outgoing Call Routing",route,"keypad",trailing=SipTrailing.Chevron,click=onRouting)
                SipDivider()
                SipRow("SIP Network Preference","Wi-Fi and mobile data routing unavailable","globe",trailing=SipTrailing.Chevron){panel="SIP Network Preference"}
                SipDivider()
                SipRow("Use SIP for International Calls","International calls are routed by Android Telecom","outgoing",trailing=SipTrailing.Switch){panel="Use SIP for International Calls"}
            }
            SipSection("ADVANCED SIP SETTINGS")
            SipCard {
                SipRow("Receive Incoming SIP Calls","No SIP background registration service",trailing=SipTrailing.Switch){panel="Receive Incoming SIP Calls"}
                SipDivider()
                SipRow("SIP Transport Protocol","No SIP transport configured",trailing=SipTrailing.Value,value="Unavailable"){panel="SIP Transport Protocol"}
                SipDivider()
                SipRow("Audio Codecs Priority","No Grapsee SIP codecs active",trailing=SipTrailing.Chevron){panel="Audio Codecs Priority"}
            }
            Spacer(Modifier.height(12.dp))
            SipCard {
                Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.Top) {
                    PhoneGlyph("check",p.muted,Modifier.padding(top=2.dp).size(15.dp))
                    Text("Local-only privacy · Grapsee Phone does not collect SIP usernames, credentials or server passwords. Existing calls remain under Android Telecom; no Grapsee SIP audio or network traffic is created.",
                        color=p.ink,fontSize=10.5.sp,lineHeight=14.sp,letterSpacing=0.sp)
                }
            }
        }
    }
    if(panel.isNotBlank())PhoneSheet(onDismissRequest={panel=""},title={Text(panel)},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(when(panel) {
                "Add SIP Account","SIP accounts"->"This app does not yet implement a SIP client, registration service or credential store. No account or password has been requested, saved or transmitted."
                "SIP Network Preference"->"There is no Grapsee SIP network connection. Existing system calling and carrier Wi-Fi calling remain managed by Android and your carrier."
                "Use SIP for International Calls"->"No SIP line or automatic routing is configured. Review outgoing calls through the existing supported calling-line preferences."
                "Receive Incoming SIP Calls"->"No SIP registration, background VoIP connection or SIP incoming-call service is available."
                "SIP Transport Protocol"->"No SIP transport is active. Choosing UDP, TCP or TLS here would not configure an actual SIP service."
                "Audio Codecs Priority"->"No SIP media engine is available, so the app cannot select or report SIP codec priorities."
                else->"Grapsee Phone manages supported calls through Android Telecom. SIP account setup, internet calling and media security are not implemented; no network or audio service has been started."
            })
            if(panel=="Use SIP for International Calls"||panel=="About SIP Calling") TextButton(onClick={panel="";onRouting()}){Text("Open calling-line preferences")}
        }
    },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
}

private enum class SipTrailing { Chevron,Switch,Value }

@Composable private fun SipCard(content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().shadow(1.dp,shape).clip(shape).background(p.card).border(0.7.dp,p.border,shape),content=content)
}

@Composable private fun SipSection(title:String) {
    val p=phonePalette()
    Text(title,color=p.muted,fontSize=11.5.sp,lineHeight=14.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium,
        modifier=Modifier.padding(start=15.dp,top=14.dp,bottom=7.dp).semantics{heading()})
}

@Composable private fun SipDivider() {
    HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)
}

@Composable private fun SipRow(title:String,description:String,icon:String?=null,trailing:SipTrailing,value:String="",click:()->Unit) {
    val p=phonePalette()
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min=43.dp).clickable(role=Role.Button,onClick=click).padding(horizontal=14.dp,vertical=8.dp)) {
        val compact=maxWidth<285.dp||LocalDensity.current.fontScale>1.2f
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
            if(icon!=null)SipGlyph(icon,p.muted,Modifier.size(24.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium)
                Text(description,color=p.muted,fontSize=11.sp,lineHeight=13.5.sp,letterSpacing=0.sp)
                if(trailing==SipTrailing.Value&&compact)Text(value,color=p.muted,fontSize=11.sp,lineHeight=14.sp)
            }
            when(trailing) {
                SipTrailing.Chevron->SipGlyph("chevron",p.muted.copy(alpha=0.65f),Modifier.size(13.dp))
                SipTrailing.Switch->SipUnavailableSwitch()
                SipTrailing.Value->if(!compact)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(value,color=p.muted,fontSize=11.5.sp,lineHeight=14.sp)
                    SipGlyph("caret",p.muted,Modifier.size(11.dp))
                } else SipGlyph("caret",p.muted,Modifier.size(11.dp))
            }
        }
    }
}

@Composable private fun SipUnavailableSwitch() {
    val p=phonePalette()
    Box(Modifier.size(width=35.dp,height=21.dp).clip(CircleShape).background(if(isSystemInDarkTheme())p.chip else Color(0xFFE1DFD8))
        .border(0.75.dp,p.border,CircleShape).padding(2.dp).semantics{disabled();stateDescription="SIP unavailable; off"},contentAlignment=Alignment.CenterStart) {
        Box(Modifier.size(17.dp).shadow(0.5.dp,CircleShape).background(Color.White,CircleShape))
    }
}

@Composable private fun SipGlyph(name:String,tone:Color,modifier:Modifier) {
    if(name=="keypad"){PhoneGlyph(name,tone,modifier);return}
    Canvas(modifier) {
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero) {
            fun line(x:Float,y:Float,a:Float,b:Float,w:Float=1.6f)=drawLine(tone,Offset(x,y),Offset(a,b),w,StrokeCap.Round)
            fun globe(cx:Float,cy:Float,r:Float) {
                drawCircle(tone,r,Offset(cx,cy),style=Stroke(1.4f))
                drawOval(tone,Offset(cx-r*0.49f,cy-r),Size(r*0.98f,r*2),style=Stroke(1.2f))
                line(cx-r,cy,cx+r,cy,1.2f);line(cx-r*0.85f,cy-r*0.42f,cx+r*0.85f,cy-r*0.42f,1.1f);line(cx-r*0.85f,cy+r*0.42f,cx+r*0.85f,cy+r*0.42f,1.1f)
            }
            fun receiver() {
                drawPath(Path().apply{moveTo(4f,6f);lineTo(7f,7f);lineTo(8.5f,11f);lineTo(6.5f,13f);quadraticBezierTo(8.5f,16f,12f,18f);lineTo(14f,16f);lineTo(18f,17.5f);lineTo(19f,20.5f);quadraticBezierTo(19f,22f,17f,22f);cubicTo(8f,21f,2f,15f,2f,8f);quadraticBezierTo(2f,6f,4f,6f);close()},tone,style=Stroke(1.6f,cap=StrokeCap.Round))
            }
            when(name) {
                "globe"->globe(12f,12f,9f)
                "internetPhone"->{receiver();globe(17f,7f,5.6f)}
                "outgoing"->{receiver();line(15f,2f,22f,2f);line(22f,2f,22f,9f);line(22f,2f,13f,11f)}
                "chevron"->{line(9f,5f,16f,12f,2f);line(16f,12f,9f,19f,2f)}
                "caret"->drawPath(Path().apply{moveTo(5f,9f);lineTo(19f,9f);lineTo(12f,16f);close()},tone)
                "account"->{drawCircle(tone,10f,Offset(12f,12f),style=Stroke(1.4f));drawCircle(tone,3.1f,Offset(12f,8f),style=Stroke(1.4f));drawArc(tone,188f,164f,false,Offset(5f,12f),Size(14f,11f),style=Stroke(1.4f))}
                else->{
                    val path=Path()
                    (0 until 24).forEach{i->
                        val angle=i*Math.PI/12.0
                        val r=if(i%3==0||i%3==1)10.2 else 7.9
                        val x=(12+Math.cos(angle)*r).toFloat();val y=(12+Math.sin(angle)*r).toFloat()
                        if(i==0)path.moveTo(x,y)else path.lineTo(x,y)
                    }
                    path.close();drawPath(path,tone,style=Stroke(1.5f));drawCircle(tone,3.3f,Offset(12f,12f),style=Stroke(1.5f))
                }
            }
        }
    }
}
