package com.grapsee.phone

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
    modifier:Modifier=Modifier,warning:String=""
) {
    val p=phonePalette()
    val accounts=availableLines.associateBy{it.contactKey()}
    var panel by rememberSaveable{mutableStateOf("")}
    var selected by rememberSaveable{mutableStateOf("")}
    val exceptions=saved.filter{!metadata[it.number]?.preferredLineKey.isNullOrBlank()}
    fun label(key:String,empty:String="Ask every time")=if(key.isBlank())empty else accounts[key]?.label ?: "Unavailable line"
    Column(modifier.fillMaxSize().background(p.page)){
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
            RoutingIcon("back","Back",onBack)
            Text("SIM & Calling Line",Modifier.weight(1f).padding(horizontal=7.dp),fontSize=18.sp,color=p.ink,fontWeight=FontWeight.Medium)
            RoutingIcon("info","About calling lines",{panel="info"})
            RoutingIcon("overflow","Calling line options",{panel="menu"})
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(warning.isNotBlank()) Text(warning,color=p.danger,fontSize=12.sp)
            RoutingCard{
                Text("DETECTED CARDS & LINES",Modifier.padding(horizontal=14.dp,vertical=10.dp),fontSize=10.5.sp,color=p.muted,fontWeight=FontWeight.Medium)
                HorizontalDivider(color=p.border,thickness=0.5.dp)
                if(availableLines.isEmpty()) Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text("No calling lines available",color=p.ink,fontSize=14.sp)
                    Text(if(roleReady)"Android has not provided any usable calling accounts." else "Calling accounts are available after Grapsee becomes the default phone app and calling access is granted.",color=p.muted,fontSize=11.5.sp)
                }
                availableLines.forEachIndexed{i,line->
                    Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(line.label,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                            Text("Calling account",color=p.muted,fontSize=11.5.sp)
                        }
                        Box(Modifier.clip(RoundedCornerShape(5.dp)).background(p.badge).padding(horizontal=7.dp,vertical=4.dp)){
                            Text("Available",color=p.badgeInk,fontSize=10.5.sp)
                        }
                    }
                    if(i!=availableLines.lastIndex) HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
            }
            RoutingSection("DEFAULT CALLING LINE")
            RoutingCard{
                availableLines.forEach{line->
                    RoutingChoice(state.defaultLineKey==line.contactKey(),"Always use "+line.label,"App default for calls without a more specific rule",roleReady,{onChange(state.copy(defaultLineKey=line.contactKey()))})
                    HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
                if(state.defaultLineKey.isNotBlank() && state.defaultLineKey !in accounts){
                    Text("Previously selected line unavailable. Choose an available line or ask every time.",color=p.danger,fontSize=11.5.sp,modifier=Modifier.padding(13.dp))
                    HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
                RoutingChoice(state.defaultLineKey.isBlank(),"Ask every time before calling","Review the calling account before continuing",true,{onChange(state.copy(defaultLineKey=""))})
            }
            RoutingSection("SMART ROUTING RULES")
            RoutingCard{
                Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        Text("Remember SIM per Contact",fontSize=13.5.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        Text("Use the line from the last confirmed call submission for a saved contact",fontSize=11.sp,color=p.muted)
                    }
                    Switch(checked=state.rememberPerContact,onCheckedChange={onChange(state.copy(rememberPerContact=it,remembered=if(it)state.remembered else emptyMap()))})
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
                    Row(Modifier.fillMaxWidth().clickable(role=Role.Button){selected=line.number;panel="edit"}.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Box(Modifier.size(29.dp).clip(CircleShape).background(p.badge),contentAlignment=Alignment.Center){Text(line.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",color=p.badgeInk,fontSize=15.sp)}
                        Column(Modifier.weight(1f)){
                            Text(line.name,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                            Text(label(metadata[line.number]?.preferredLineKey.orEmpty()),color=p.muted,fontSize=11.5.sp)
                        }
                        PhoneGlyph("note",p.muted,Modifier.size(19.dp))
                    }
                    HorizontalDivider(color=p.border,thickness=0.5.dp)
                }
                Box(Modifier.fillMaxWidth().padding(14.dp).clip(RoundedCornerShape(7.dp)).border(0.65.dp,p.accent,RoundedCornerShape(7.dp))
                    .clickable(role=Role.Button){panel="add"}.padding(9.dp),contentAlignment=Alignment.Center){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        PhoneGlyph("plus",p.accent,Modifier.size(14.dp));Text("Add contact routing rule",color=p.accent,fontSize=12.sp,fontWeight=FontWeight.Medium)
                    }
                }
            }
            RoutingCard{
                Row(Modifier.padding(13.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    PhoneGlyph("check",p.muted,Modifier.size(16.dp))
                    Text("Calling rules apply only inside Grapsee Phone. Android manages SIM technology, emergency routing, network status and incoming call availability.",color=p.muted,fontSize=11.sp,lineHeight=15.sp)
                }
            }
        }
    }
    if(panel.isNotBlank()) PhoneSheet(
        onDismissRequest={panel=""},
        title={Text(when(panel){"work"->"Work calling line";"add"->"Select saved contact";"edit"->saved.find{it.number==selected}?.name ?: "Contact routing";"info"->"About calling accounts";else->"Calling line options"})},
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
                "info"-> Text("Available accounts are supplied by Android Telecom. Grapsee cannot verify whether a line is a physical SIM or eSIM, its phone number, primary data status, signal strength or roaming with the available access. Android makes the final call routing decision.")
                else->{
                    TextButton(onClick={onChange(state.copy(defaultLineKey="",workLineKey="",rememberPerContact=false,remembered=emptyMap()));panel=""}){Text("Reset app routing preferences")}
                    Text("Resetting the app defaults does not remove contact exceptions.")
                }
            }
        },
        confirmButton={TextButton(onClick={panel=""}){Text("Close")}}
    )
}

@Composable private fun RoutingSection(title:String){
    Text(title,Modifier.padding(start=8.dp,top=11.dp,bottom=1.dp),color=phonePalette().muted,fontSize=10.5.sp,fontWeight=FontWeight.Medium)
}
@Composable private fun RoutingCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun RoutingIcon(icon:String,description:String,onClick:()->Unit){
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=description},contentAlignment=Alignment.Center){
        PhoneGlyph(icon,phonePalette().muted,Modifier.size(20.dp))
    }
}
@Composable private fun RoutingChoice(selected:Boolean,title:String,detail:String,enabled:Boolean,onClick:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(enabled=enabled,role=Role.RadioButton,onClick=onClick).padding(horizontal=13.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        RadioButton(selected=selected,onClick=null,enabled=enabled)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Text(title,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
            Text(detail,color=p.muted,fontSize=11.5.sp)
        }
    }
}
@Composable private fun RoutingRule(title:String,detail:String,value:String,enabled:Boolean,onClick:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=14.dp,vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Text(title,color=p.ink,fontSize=13.5.sp,fontWeight=FontWeight.Medium)
            Text(detail,color=p.muted,fontSize=11.sp)
        }
        Text(value,Modifier.widthIn(max=118.dp),color=p.muted,fontSize=11.5.sp)
        if(enabled)PhoneGlyph("down",p.muted,Modifier.size(13.dp))
    }
}
