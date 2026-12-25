package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun PhoneCallingLines(
    availableLines:List<AvailableLine>, saved:List<SavedLine>, metadata:Map<String,ContactMeta>,
    state:PhoneRoutingState, roleReady:Boolean, onChange:(PhoneRoutingState)->Unit,
    onSaveMeta:(String,ContactMeta)->Unit,onBack:()->Unit,
    modifier:Modifier=Modifier,warning:String="",onNetworkSettings:()->Unit={}
) {
    val p=phonePalette()
    val accounts=availableLines.associateBy{it.contactKey()}
    var panel by rememberSaveable{mutableStateOf("")}
    var selected by rememberSaveable{mutableStateOf("")}
    val exceptions=saved.filter{!metadata[it.number]?.preferredLineKey.isNullOrBlank()}
    fun label(key:String,empty:String="Ask every time")=if(key.isBlank())empty else accounts[key]?.label ?: "Unavailable line"
    val workflowPage=panel in setOf("work","add","edit")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        Row(Modifier.fillMaxWidth().heightIn(min=64.dp).padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically) {
            RoutingIcon("back","Back",onBack)
            Text("SIM & Calling Line",Modifier.weight(1f).padding(start=6.dp,end=3.dp),fontSize=17.sp,lineHeight=21.sp,color=p.ink,fontWeight=FontWeight.Medium)
            RoutingIcon("info","About calling lines",{panel="info"})
            RoutingIcon("overflow","Calling line options",{panel="menu"})
        }
        Column(Modifier.weight(1f).verticalScroll(parentScroll).padding(start=15.dp,end=15.dp,top=14.dp,bottom=16.dp)) {
            if(warning.isNotBlank()) Text(warning,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(bottom=8.dp))
            RoutingCard{
                Text("DETECTED CARDS & LINES",Modifier.fillMaxWidth().heightIn(min=27.dp).padding(horizontal=14.dp,vertical=6.dp),fontSize=10.5.sp,lineHeight=14.sp,color=p.muted,fontWeight=FontWeight.Medium)
                HorizontalDivider(color=p.border,thickness=0.5.dp)
                if(availableLines.isEmpty()) Column(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=14.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Text("No calling lines available",color=p.ink,fontSize=14.sp)
                    Text(if(roleReady)"Android has not provided any usable calling accounts." else "Calling accounts are available after Grapsee becomes the default phone app and calling access is granted.",color=p.muted,fontSize=11.5.sp)
                }
                availableLines.forEachIndexed{i,line->
                    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(line.label,color=p.ink,fontSize=13.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
                            Text("Calling account",color=p.muted,fontSize=11.5.sp,lineHeight=14.sp)
                        }
                        val statusBg=if(isSystemInDarkTheme()) Color(0xFF294738) else Color(0xFFDCEADD)
                        val statusInk=if(isSystemInDarkTheme()) Color(0xFFBDE6CD) else Color(0xFF26563A)
                        Box(Modifier.clip(RoundedCornerShape(5.dp)).background(statusBg).padding(horizontal=7.dp,vertical=3.dp)){
                            Text("Available",color=statusInk,fontSize=10.5.sp,lineHeight=13.sp)
                        }
                    }
                    if(i!=availableLines.lastIndex) HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
            }
            RoutingSection("DEFAULT CALLING LINE")
            RoutingCard{
                availableLines.forEach{line->
                    RoutingChoice(state.defaultLineKey==line.contactKey(),"Always use "+line.label,"App default for calls without a more specific rule",roleReady,false,{onChange(state.copy(defaultLineKey=line.contactKey()))})
                    HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
                if(state.defaultLineKey.isNotBlank() && state.defaultLineKey !in accounts){
                    Text("Previously selected line unavailable. Choose an available line or ask every time.",color=p.danger,fontSize=11.5.sp,modifier=Modifier.padding(13.dp))
                    HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
                RoutingChoice(state.defaultLineKey.isBlank(),"Ask every time before calling","Review the calling account before continuing",true,true,{onChange(state.copy(defaultLineKey=""))})
            }
            RoutingSection("SMART ROUTING RULES")
            RoutingCard{
                Row(Modifier.fillMaxWidth().heightIn(min=45.dp).padding(horizontal=14.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        Text("Remember SIM per Contact",fontSize=12.5.sp,lineHeight=16.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        Text("Use the line from the last confirmed call submission for a saved contact",fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
                    }
                    RoutingSwitch(checked=state.rememberPerContact,onCheckedChange={onChange(state.copy(rememberPerContact=it,remembered=if(it)state.remembered else emptyMap()))})
                }
                HorizontalDivider(color=p.border,thickness=0.5.dp)
                RoutingRule("Work Contacts Rule","For contacts labeled or grouped Work",label(state.workLineKey,"Use other rules"),roleReady,{panel="work"})
                HorizontalDivider(color=p.border,thickness=0.5.dp)
                RoutingRule("International Roaming Line","Roaming state requires unavailable device information","Unavailable",false,{})
            }
            RoutingSection("CONTACT EXCEPTIONS (${exceptions.size} OVERRIDES)")
            RoutingCard{
                if(exceptions.isEmpty()) Text("No contact routing exceptions yet.",modifier=Modifier.padding(14.dp),color=p.muted,fontSize=12.sp)
                exceptions.forEach{line->
                    Row(Modifier.fillMaxWidth().clickable(role=Role.Button){selected=line.number;panel="edit"}.heightIn(min=46.dp).padding(horizontal=14.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Box(Modifier.size(29.dp).clip(CircleShape).background(p.badge),contentAlignment=Alignment.Center){Text(line.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",color=p.badgeInk,fontSize=15.sp)}
                        Column(Modifier.weight(1f)){
                            Text(line.name,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                            Text(label(metadata[line.number]?.preferredLineKey.orEmpty()),color=p.muted,fontSize=11.5.sp)
                        }
                        RoutingGraphic("edit",p.muted,Modifier.size(19.dp))
                    }
                    HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
                Box(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=10.dp).clip(RoundedCornerShape(7.dp)).border(0.65.dp,p.accent,RoundedCornerShape(7.dp))
                    .clickable(role=Role.Button){panel="add"}.heightIn(min=26.dp).padding(horizontal=6.dp,vertical=4.dp),contentAlignment=Alignment.Center){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        PhoneGlyph("plus",p.accent,Modifier.size(14.dp));Text("Add contact routing rule",color=p.accent,fontSize=12.sp,fontWeight=FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(15.dp))
            RoutingCard{
                Row(Modifier.padding(horizontal=12.dp,vertical=9.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    PhoneGlyph("check",p.muted,Modifier.size(16.dp))
                    Text("Calling rules apply only inside Grapsee Phone. Android manages SIM technology, emergency routing, network status and incoming call availability.",color=p.muted,fontSize=11.sp,lineHeight=15.sp)
                }
            }
        }
    }
    if(panel.isNotBlank()) PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,
        onDismissRequest={panel=""},
        title={Text(when(panel){"work"->"Work calling line";"add"->"Select saved contact";"edit"->saved.find{it.number==selected}?.name ?: "Contact routing";"info"->"About calling accounts";"reset"->"Reset routing preferences?";else->"Calling line options"})},
        text={
            when(panel){
                "work"->{
                    TextButton(onClick={onChange(state.copy(workLineKey=""));panel=""}){Text("Use other routing rules")}
                    availableLines.forEach{line->TextButton(onClick={onChange(state.copy(workLineKey=line.contactKey()));panel=""}){Text(line.label)}}
                }
                "add"->{
                    if(saved.isEmpty()) Text("Save a contact before adding an exception.")
                    saved.forEach{line->TextButton(onClick={selected=line.number;panel="edit"}){Text(line.name)}}
                }
                "edit"->{
                    val m=metadata[selected]?:ContactMeta()
                    TextButton(onClick={onSaveMeta(selected,m.copy(preferredLineKey=""));panel=""}){Text("Clear contact exception")}
                    if(roleReady) availableLines.forEach{line->TextButton(onClick={onSaveMeta(selected,m.copy(preferredLineKey=line.contactKey()));panel=""}){Text(line.label)}}
                    if(availableLines.isEmpty())Text("No calling lines are available to select.")
                }
                "reset"-> Text("Clear the app default, Work rule, and remembered lines? Saved contact exceptions and Android SIM settings are unchanged.")
                "info"-> Text("Available accounts are supplied by Android Telecom. Grapsee cannot verify whether a line is a physical SIM or eSIM, its phone number, primary data status, signal strength or roaming with the available access. Android makes the final call routing decision.")
                else->{
                    TextButton(onClick={panel="";onNetworkSettings()}){Text("SIM & Network")}
                    TextButton(onClick={panel="reset"}){Text("Reset app routing preferences")}
                    Text("Resetting the app defaults does not remove contact exceptions.")
                }
            }
        },
        confirmButton={
            if(panel=="reset") TextButton(onClick={
                onChange(state.copy(defaultLineKey="",workLineKey="",rememberPerContact=false,remembered=emptyMap()));panel=""
            }){Text("Reset")}
            else TextButton(onClick={panel=""}){Text("Close")}
        },
        dismissButton={if(panel=="reset")TextButton(onClick={panel=""}){Text("Cancel")}}
    )
}

@Composable private fun RoutingSection(title:String){
    Text(title,Modifier.padding(start=8.dp,top=16.dp,bottom=7.dp),color=phonePalette().muted,fontSize=10.5.sp,fontWeight=FontWeight.Medium)
}
@Composable private fun RoutingCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun RoutingIcon(icon:String,description:String,onClick:()->Unit){
    Box(Modifier.size(43.dp).clip(CircleShape).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=description},contentAlignment=Alignment.Center){
        PhoneGlyph(icon,phonePalette().muted,Modifier.size(21.dp))
    }
}
@Composable private fun RoutingChoice(selected:Boolean,title:String,detail:String,enabled:Boolean,ask:Boolean,onClick:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().selectable(selected=selected,enabled=enabled,role=Role.RadioButton,onClick=onClick)
        .heightIn(min=if(ask)45.dp else 57.dp).padding(horizontal=15.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.size(17.dp).border(1.6.dp,if(selected)p.accent else p.muted,CircleShape),contentAlignment=Alignment.Center){
            if(selected)Box(Modifier.size(10.5.dp).clip(CircleShape).background(p.accent))
        }
        RoutingGraphic(if(ask)"ask" else "line",p.muted,Modifier.size(18.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,color=p.ink,fontSize=13.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
            Text(detail,color=p.muted,fontSize=11.5.sp,lineHeight=14.sp)
        }
    }
}
@Composable private fun RoutingSwitch(checked:Boolean,onCheckedChange:(Boolean)->Unit){
    val p=phonePalette()
    Box(Modifier.size(width=45.dp,height=30.dp).toggleable(value=checked,role=Role.Switch,onValueChange=onCheckedChange),contentAlignment=Alignment.Center){
        Box(Modifier.size(width=42.dp,height=25.dp).clip(CircleShape).background(if(checked)p.accent else p.chip).border(0.65.dp,if(checked)p.accent else p.border,CircleShape).padding(2.dp)){
            Box(Modifier.align(if(checked)Alignment.CenterEnd else Alignment.CenterStart).size(20.dp).clip(CircleShape).background(if(checked)Color.White else p.muted))
        }
    }
}
@Composable private fun RoutingGraphic(name:String,color:Color,modifier:Modifier=Modifier){
    Canvas(modifier){
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
            fun line(a:Offset,b:Offset,width:Float=1.8f)=drawLine(color,a,b,width,StrokeCap.Round)
            when(name){
                "line"->{
                    val outline=Path().apply{moveTo(6f,2.5f);lineTo(15f,2.5f);lineTo(20.5f,8f);lineTo(20.5f,21.5f);lineTo(6f,21.5f);close()}
                    drawPath(outline,color,style=Stroke(1.8f))
                    drawRoundRect(color,Offset(9f,10f),Size(8.5f,8f),CornerRadius(1f),style=Stroke(1.3f))
                    line(Offset(13.25f,10f),Offset(13.25f,18f),1.2f);line(Offset(9f,14f),Offset(17.5f,14f),1.2f)
                }
                "ask"->{
                    drawCircle(color,9f,Offset(12f,12f),style=Stroke(1.8f))
                    val hook=Path().apply{moveTo(9f,8f);cubicTo(10f,4.5f,16f,5.5f,15.5f,9.3f);cubicTo(15.2f,11.3f,11.8f,12f,12f,14.5f)}
                    drawPath(hook,color,style=Stroke(1.9f,cap=StrokeCap.Round));drawCircle(color,1.1f,Offset(12f,17.5f))
                }
                "edit"->{
                    val pencil=Path().apply{moveTo(5f,15.5f);lineTo(15.5f,5f);lineTo(19f,8.5f);lineTo(8.5f,19f);lineTo(4f,20f);close()}
                    drawPath(pencil,color);line(Offset(14f,6.5f),Offset(17.5f,10f),1.2f)
                }
            }
        }
    }
}
@Composable private fun RoutingRule(title:String,detail:String,value:String,enabled:Boolean,onClick:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(enabled=enabled,role=Role.Button,onClick=onClick).heightIn(min=45.dp).padding(horizontal=14.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Text(title,color=p.ink,fontSize=13.5.sp,fontWeight=FontWeight.Medium)
            Text(detail,color=p.muted,fontSize=11.sp)
        }
        Text(value,Modifier.widthIn(max=118.dp),color=p.muted,fontSize=11.5.sp,lineHeight=14.sp)
        if(enabled)PhoneGlyph("down",p.muted,Modifier.size(13.dp))
    }
}
