package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun PhoneFavorites(
    lines:List<SavedLine>, state:FavoriteState, history:List<DisplayCall>?,
    voicemailLabel:String?, onChange:(FavoriteState)->Unit, onBack:()->Unit,
    onAddByDial:()->Unit, onCall:(String)->Unit, onMessage:(String)->Unit,
    modifier:Modifier=Modifier, warning:String="",onSubpageChanged:(Boolean)->Unit={}
) {
    val p=phonePalette()
    val savedByNumber=lines.associateBy { it.number }
    val current=state.reconcile(lines)
    var search by rememberSaveable { mutableStateOf("") }
    var panel by rememberSaveable { mutableStateOf("") }
    var slot by rememberSaveable { mutableStateOf(2) }
    var selected by rememberSaveable { mutableStateOf("") }
    var reorder by rememberSaveable { mutableStateOf(false) }
    val favorites=current.order.mapNotNull(savedByNumber::get)
    val matches=favorites.filter { search.isBlank() || phoneSearchMatches(search,it.name,it.number) }
    fun add(line:SavedLine){ onChange(current.copy(order=current.order+line.number));panel="" }
    fun move(number:String,offset:Int){
        val o=current.order.toMutableList()
        val from=o.indexOf(number); val to=from+offset
        if(from>=0 && to in o.indices){ o.removeAt(from);o.add(to,number);onChange(current.copy(order=o)) }
    }
    val workflowPage=panel in setOf("add","slot")
    DisposableEffect(workflowPage){onSubpageChanged(workflowPage);onDispose{onSubpageChanged(false)}}
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.fillMaxWidth().padding(horizontal=14.dp).heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
            FavIconButton("back","Back",onBack)
            Text("Favorites & Speed Dial",Modifier.weight(1f).padding(start=8.dp),color=p.ink,fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium)
            FavIconButton("plus","Add favorite contact",{panel="add"})
            FavIconButton("more","More options",{panel="menu"})
        }
        Column(Modifier.weight(1f).verticalScroll(parentScroll).padding(horizontal=15.dp,vertical=8.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(Modifier.weight(1f).heightIn(min=36.dp).clip(RoundedCornerShape(9.dp)).background(p.card).border(0.65.dp,p.border,RoundedCornerShape(9.dp)).padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                    FavGlyph("search",p.muted,Modifier.size(17.dp))
                    BasicTextField(search,{search=it.take(256)},singleLine=true,modifier=Modifier.weight(1f).padding(start=8.dp),
                        textStyle=TextStyle(color=p.ink,fontSize=12.sp),cursorBrush=SolidColor(p.accent),
                        decorationBox={ inner -> Box { if(search.isEmpty()) Text("Search favorite contacts...",fontSize=12.sp,color=p.muted,maxLines=1,overflow=TextOverflow.Ellipsis);inner() } })
                }
                FavPill("reorder",if(reorder) "Done" else "Reorder",{reorder=!reorder;search=""})
            }
            if(warning.isNotBlank()) Text(warning,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
            FavSection("FAVORITE CONTACTS")
            if(matches.isEmpty()) {
                FavCard(Modifier.fillMaxWidth()) {
                    Text(if(search.isBlank()) "No favorite contacts yet" else "No matching favorites",color=p.ink,fontSize=14.sp)
                    Text(if(search.isBlank()) "Add a saved contact to keep quick access here." else "Try a different name or number.",color=p.muted,fontSize=12.sp)
                }
            } else BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact=maxWidth<326.dp || LocalDensity.current.fontScale>1.15f || reorder
                val columns=if(compact) 1 else 2
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    matches.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            row.forEach { line ->
                                FavCard(Modifier.weight(1f)) {
                                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                                        FavAvatar(line.name,38)
                                        Column(Modifier.weight(1f)) {
                                            Text(line.name,color=p.ink,fontWeight=FontWeight.Medium,fontSize=14.sp,lineHeight=17.sp,maxLines=2,overflow=TextOverflow.Ellipsis,
                                                modifier=Modifier.clickable { selected=line.number;panel="contact" })
                                            Text(line.number,color=p.muted,fontSize=11.sp,lineHeight=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                                            val latest=history?.firstOrNull { it.number==line.number }
                                            if(latest!=null) Text("Last: "+latest.group+" · "+latest.detail,color=p.muted,fontSize=10.5.sp,lineHeight=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                        }
                                    }
                                    if(reorder) {
                                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                            FavPill("up","Up",{move(line.number,-1)},Modifier.weight(1f))
                                            FavPill("down","Down",{move(line.number,1)},Modifier.weight(1f))
                                        }
                                        TextButton(onClick={selected=line.number;panel="remove"}){Text("Remove favorite",color=p.danger)}
                                    } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                                        FavPill("phone","Call",{onCall(line.number)},Modifier.weight(.88f))
                                        FavPill("message","Message",{onMessage(line.number)},Modifier.weight(1.12f))
                                    }
                                }
                            }
                            if(row.size<columns) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            FavSection("SPEED DIAL KEYPAD ASSIGNMENTS (LONG-PRESS KEYPAD TO CALL)")
            FavCard(Modifier.fillMaxWidth(),padding=13) {
                for(i in 1..9) {
                    val line=current.speed[i]?.let(savedByNumber::get)
                    Row(Modifier.fillMaxWidth().heightIn(min=34.dp).clickable(enabled=i!=1,role=Role.Button){slot=i;panel="slot"},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(17.dp).border(0.65.dp,p.muted,RoundedCornerShape(3.dp)),contentAlignment=Alignment.Center){Text(i.toString(),fontSize=10.sp,color=p.muted)}
                        Text("·",color=p.muted,fontSize=12.sp)
                        if(i==1) FavGlyph("voicemail",p.muted,Modifier.size(20.dp))
                        else if(line!=null) FavAvatar(line.name,20)
                        Text(if(i==1) "Voicemail" else line?.name ?: "Unassigned",modifier=Modifier.weight(1f),fontSize=12.5.sp,fontWeight=FontWeight.Medium,color=p.ink,maxLines=2,overflow=TextOverflow.Ellipsis)
                        if(i==1) Text(voicemailLabel ?: "Unavailable",color=p.muted,fontSize=10.5.sp,modifier=Modifier.widthIn(max=105.dp),maxLines=2,overflow=TextOverflow.Ellipsis)
                        else if(line!=null) Text(line.number,color=p.muted,fontSize=10.5.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        else Row(Modifier.clip(RoundedCornerShape(6.dp)).background(p.badge).border(0.55.dp,p.border,RoundedCornerShape(6.dp)).padding(horizontal=8.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                            FavGlyph("plus",p.accent,Modifier.size(12.dp));Text("Assign Speed Dial",fontSize=10.5.sp,color=p.accent)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top=15.dp,bottom=8.dp),contentAlignment=Alignment.Center){
                FavPill("plus","Add Favorite Contact",{panel="add"})
            }
        }
    }
    if(panel.isNotEmpty()) PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,
        onDismissRequest={panel=""},
        title={Text(when(panel){"add"->"Add Favorite Contact";"slot"->"Speed dial $slot";"contact"->savedByNumber[selected]?.name ?: "Favorite";"remove"->"Remove favorite?";else->"Favorites options"})},
        text={
            when(panel){
                "add" -> {
                    val available=lines.filterNot{it.number in current.order}
                    if(available.isEmpty()) Text("No other saved contacts.")
                    available.forEach { line -> TextButton(onClick={add(line)}){Text(line.name+" · "+line.number)} }
                    TextButton(onClick={panel="";onAddByDial()}){Text("Add a new saved contact")}
                }
                "slot" -> {
                    if(lines.isEmpty()) Text("Save a number before assigning it to speed dial.")
                    lines.forEach { line -> TextButton(onClick={onChange(current.copy(speed=current.speed+(slot to line.number)));panel=""}){Text(line.name+" · "+line.number)} }
                    if(current.speed.containsKey(slot)) TextButton(onClick={onChange(current.copy(speed=current.speed-slot));panel=""}){Text("Clear assignment",color=p.danger)}
                }
                "contact" -> {
                    val line=savedByNumber[selected]
                    if(line!=null) {
                        Text(line.number)
                        TextButton(onClick={panel="";onCall(line.number)}){Text("Review call")}
                        TextButton(onClick={panel="";onMessage(line.number)}){Text("Message")}
                        TextButton(onClick={panel="remove"}){Text("Remove favorite",color=p.danger)}
                    }
                }
                "remove" -> Text("Remove from Favorites only. The saved contact and any speed dial assignments stay unchanged.")
                else -> {
                    TextButton(onClick={panel="add"}){Text("Add favorite")}
                    TextButton(onClick={reorder=true;search="";panel=""}){Text("Reorder favorites")}
                    Text("Long-press keys 2–9 to review an assigned number. The device manages voicemail availability.")
                }
            }
        },
        confirmButton={TextButton(onClick={if(panel=="remove") onChange(current.copy(order=current.order.filterNot{it==selected}));panel=""}){Text(if(panel=="remove")"Remove" else "Close")}},
        dismissButton={if(panel=="remove") TextButton(onClick={panel=""}){Text("Cancel")}}
    )
}

@Composable private fun FavSection(title:String) {
    Text(title,Modifier.padding(top=22.dp,bottom=9.dp),color=phonePalette().muted,fontSize=10.5.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium)
}
@Composable private fun FavCard(modifier:Modifier,padding:Int=11,content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(13.dp)
    Column(modifier.clip(shape).background(p.card).border(0.65.dp,p.border,shape).padding(padding.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun FavAvatar(name:String,size:Int){
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF1681C6)),contentAlignment=Alignment.Center){
        Text(name.trim().split(Regex("\\s+")).take(2).mapNotNull{it.firstOrNull()?.toString()}.joinToString("").uppercase(),fontSize=(size*0.38f).sp,color=Color.White,maxLines=1)
    }
}
@Composable private fun FavPill(icon:String,label:String,onClick:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette();val shape=RoundedCornerShape(8.dp)
    Row(modifier.heightIn(min=29.dp).clip(shape).border(0.65.dp,p.border,shape).clickable(role=Role.Button,onClick=onClick).padding(vertical=5.dp,horizontal=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
        FavGlyph(icon,p.muted,Modifier.size(13.dp));Spacer(Modifier.width(4.dp));Text(label,color=p.ink,fontSize=11.sp,lineHeight=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
@Composable private fun FavIconButton(icon:String,description:String,onClick:()->Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=description},contentAlignment=Alignment.Center){
        FavGlyph(icon,phonePalette().muted,Modifier.size(21.dp))
    }
}
@Composable private fun FavGlyph(icon:String,color:Color,modifier:Modifier=Modifier){
    if(icon=="phone" || icon=="plus"){PhoneGlyph(icon,color,modifier);return}
    Canvas(modifier){
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
            fun line(x:Float,y:Float,xx:Float,yy:Float)=drawLine(color,Offset(x,y),Offset(xx,yy),1.8f,StrokeCap.Round)
            when(icon){
                "back"->{line(15f,3f,6f,12f);line(6f,12f,15f,21f)}
                "more"->listOf(5f,12f,19f).forEach{drawCircle(color,1.7f,Offset(12f,it))}
                "search"->{drawCircle(color,6.5f,Offset(10f,10f),style=Stroke(2f));line(15f,15f,21f,21f)}
                "message"->{val path=Path().apply{moveTo(2f,3f);lineTo(22f,3f);lineTo(22f,18f);lineTo(8f,18f);lineTo(2f,22f);close()};drawPath(path,color,style=Stroke(1.8f));listOf(7f,11f,15f).forEach{line(6f,it,18f,it)}}
                "voicemail"->{drawCircle(color,5.3f,Offset(6f,13f),style=Stroke(1.8f));drawCircle(color,5.3f,Offset(18f,13f),style=Stroke(1.8f));line(6f,18.3f,18f,18.3f)}
                "reorder"->{line(7f,4f,7f,20f);line(3f,8f,7f,4f);line(11f,8f,7f,4f);line(17f,4f,17f,20f);line(13f,16f,17f,20f);line(21f,16f,17f,20f)}
                "up"->{line(12f,5f,12f,20f);line(6f,11f,12f,5f);line(18f,11f,12f,5f)}
                "down"->{line(12f,4f,12f,19f);line(6f,13f,12f,19f);line(18f,13f,12f,19f)}
            }
        }
    }
}
