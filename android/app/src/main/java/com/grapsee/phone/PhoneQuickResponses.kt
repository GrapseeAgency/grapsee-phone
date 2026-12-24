package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun PhoneQuickResponses(onBack:()->Unit,modifier:Modifier=Modifier) {
    val p=phonePalette()
    val context=LocalContext.current
    val store=remember(context.applicationContext){QuickReplyStore(context.applicationContext)}
    val scope=rememberCoroutineScope()
    var state by remember{mutableStateOf<QuickReplyState?>(null)}
    var busy by remember{mutableStateOf(false)}
    var notice by remember{mutableStateOf("")}
    var panel by remember{mutableStateOf("")}
    var index by remember{mutableIntStateOf(-1)}
    var draft by remember{mutableStateOf("")}

    LaunchedEffect(store) {
        val loaded=withContext(Dispatchers.IO){runCatching{store.read()}}
        loaded.onSuccess{state=it}.onFailure{notice="Quick reply settings could not be read. Existing settings have not been changed."}
    }
    fun persist(next:QuickReplyState) {
        if(busy||state==null)return
        busy=true
        scope.launch {
            val ok=withContext(Dispatchers.IO){runCatching{store.write(next)}.getOrDefault(false)}
            busy=false
            if(ok){state=next;notice="";panel=""}else notice="Could not save settings. Nothing has changed."
        }
    }
    fun edit(which:Int) {
        val current=state?:return
        if(busy)return
        index=which;draft=if(which<0)""else current.templates.getOrNull(which).orEmpty();panel="edit"
    }

    Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.fillMaxWidth().heightIn(min=62.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
            PhoneListButton("back","Back",onBack)
            Text("Quick Responses",color=p.ink,fontSize=20.sp,lineHeight=24.sp,letterSpacing=(-0.25).sp,fontWeight=FontWeight.SemiBold,
                modifier=Modifier.weight(1f).semantics{heading()})
            PhoneListButton("plus","Add custom response",{edit(-1)},enabled=!busy&&state!=null&&(state?.templates?.size?:20)<20)
            PhoneListButton("overflow","Quick response options",{panel="menu"})
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal=14.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(13.dp)) {
            val current=state
            if(current==null) QuickCard {
                Text(if(notice.isBlank())"Loading quick replies…"else notice,color=p.muted,modifier=Modifier.padding(14.dp))
            } else {
                QuickCard {
                    Column(Modifier.padding(horizontal=14.dp,vertical=11.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            QuickIcon("reply",p.muted,Modifier.size(26.dp))
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                Text("Quick Decline with Message",color=p.ink,fontSize=14.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium)
                                Text("Send a preset text with one tap when declining a supported incoming call.",color=p.muted,fontSize=12.sp,lineHeight=16.sp)
                            }
                        }
                        HorizontalDivider(color=p.border,thickness=0.6.dp)
                        QuickToggleRow("Enable Quick Replies",null,current.enabled,!busy){persist(current.copy(enabled=it))}
                    }
                }
                QuickHeading("QUICK REPLY TEMPLATES")
                QuickCard {
                    current.templates.forEachIndexed{row,text->
                        if(row>0)HorizontalDivider(color=p.border,thickness=0.6.dp)
                        Row(Modifier.fillMaxWidth().heightIn(min=38.dp).padding(horizontal=11.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            IconButton(onClick={index=row;panel="reorder"},enabled=!busy,modifier=Modifier.size(31.dp).semantics{contentDescription="Reorder response"}) {
                                QuickIcon("reorder",p.muted,Modifier.size(19.dp))
                            }
                            Text(text,color=p.ink,fontSize=14.sp,lineHeight=18.sp,modifier=Modifier.weight(1f))
                            IconButton(onClick={edit(row)},enabled=!busy,modifier=Modifier.size(34.dp).semantics{contentDescription="Edit response"}) {
                                QuickIcon("edit",p.muted,Modifier.size(18.dp))
                            }
                        }
                    }
                    if(current.templates.isNotEmpty())HorizontalDivider(color=p.border,thickness=0.6.dp)
                    OutlinedButton(onClick={edit(-1)},enabled=!busy&&current.templates.size<20,modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=8.dp).heightIn(min=32.dp),contentPadding=PaddingValues(horizontal=10.dp,vertical=5.dp)) {
                        PhoneGlyph("plus",p.accent,Modifier.size(16.dp));Spacer(Modifier.width(5.dp));Text("Add Custom Response",fontSize=14.sp,color=p.accent)
                    }
                }
                QuickHeading("SMART RESPONSES & AUTOMATION")
                QuickCard {
                    Column(Modifier.padding(horizontal=14.dp,vertical=8.dp)) {
                        QuickToggleRow("Smart Reply Recommendations","Calendar-based suggestions are unavailable.",false,false){}
                    }
                    HorizontalDivider(color=p.border,thickness=0.6.dp)
                    Column(Modifier.padding(horizontal=14.dp,vertical=8.dp)) {
                        QuickToggleRow("Auto-Send on Repeated Decline","Automatic text sending is unavailable; every reply needs a tap.",false,false){}
                    }
                    HorizontalDivider(color=p.border,thickness=0.6.dp)
                    QuickChoiceRow("Default SIM for Text Replies","Android Telecom chooses the supported sending line.","System managed",false){}
                }
                QuickHeading("TRIGGER GESTURES")
                QuickCard {
                    QuickChoiceRow("Swipe Up on Incoming Call",
                        if(current.effectiveSwipe()==QuickSwipeUp.OpenReplies)"Show response choices without sending."else "Swipe up to answer; tap Accept is always available.",
                        if(current.effectiveSwipe()==QuickSwipeUp.OpenReplies)"Open Quick Replies"else "Answer",!busy){panel="gesture"}
                    HorizontalDivider(color=p.border,thickness=0.6.dp)
                    Column(Modifier.padding(horizontal=14.dp,vertical=8.dp)) {
                        QuickToggleRow("Flip to Silence & Text","Sensor-triggered responses are unavailable.",false,false){}
                    }
                }
                if(notice.isNotBlank())Text(notice,color=p.danger,fontSize=12.sp)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
    val current=state
    if(panel.isNotBlank()) PhoneSheet(onDismissRequest={if(!busy)panel=""},title={Text(when(panel){"edit"->if(index<0)"Add Custom Response"else "Edit response";"reorder"->"Reorder response";"gesture"->"Swipe Up on Incoming Call";else->"Quick Responses"})},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                when(panel) {
                    "edit"->{
                        OutlinedTextField(draft,{if(it.length<=160)draft=it},label={Text("Response")},minLines=2,maxLines=4,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                        Text("Saved on this device. Never sent until you choose it on a supported incoming call.",fontSize=12.sp)
                        if(index>=0&&current!=null)TextButton(onClick={persist(current.removed(index))},enabled=!busy){Text("Remove response",color=p.danger)}
                    }
                    "reorder"->if(current!=null&&index in current.templates.indices){
                        Text(current.templates[index])
                        TextButton(onClick={persist(current.moved(index,-1))},enabled=!busy&&index>0){Text("Move up")}
                        TextButton(onClick={persist(current.moved(index,1))},enabled=!busy&&index<current.templates.lastIndex){Text("Move down")}
                    }
                    "gesture"->if(current!=null){
                        Text("A swipe only opens the reply list or answers. It never sends a text.")
                        QuickSwipeUp.entries.forEach{choice->
                            Row(Modifier.fillMaxWidth().clickable(enabled=!busy && (choice==QuickSwipeUp.Answer||current.enabled),role=Role.RadioButton){persist(current.copy(swipeUp=choice))},verticalAlignment=Alignment.CenterVertically){
                                RadioButton(selected=current.effectiveSwipe()==choice,onClick=null,enabled=!busy&&(choice==QuickSwipeUp.Answer||current.enabled))
                                Text(if(choice==QuickSwipeUp.Answer)"Answer call"else "Open Quick Replies",modifier=Modifier.padding(start=7.dp))
                            }
                        }
                    }
                    else->{
                        Text("Grapsee's response templates stay local and never overwrite Android's canned responses.")
                        if(current!=null)TextButton(onClick={panel="reset"},enabled=!busy){Text("Restore default templates")}
                        if(panel=="reset")Text("Restore only Grapsee's original templates? Your custom response edits will be replaced.")
                    }
                }
                if(notice.isNotBlank())Text(notice,color=p.danger,fontSize=12.sp)
            }
        },confirmButton={
            when(panel){
                "edit"->TextButton(onClick={current?.withTemplate(index.takeIf{it>=0},draft)?.let(::persist)},enabled=!busy&&current?.withTemplate(index.takeIf{it>=0},draft)!=null){Text("Save")}
                "reset"->TextButton(onClick={current?.let{persist(it.copy(templates=defaultQuickReplyTemplates()))}},enabled=!busy&&current!=null){Text("Restore")}
                else->TextButton(onClick={panel=""},enabled=!busy){Text("Close")}
            }
        },dismissButton={if(panel=="edit"||panel=="reset")TextButton(onClick={panel=""},enabled=!busy){Text("Cancel")}})
}

@Composable private fun QuickHeading(label:String) {
    val p=phonePalette()
    Text(label,color=p.muted,fontSize=12.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(start=14.dp,top=2.dp).semantics{heading()})
}

@Composable private fun QuickCard(content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().shadow(1.dp,shape).clip(shape).background(p.card).border(0.7.dp,p.border,shape),content=content)
}

@Composable private fun QuickToggleRow(title:String,description:String?,checked:Boolean,enabled:Boolean,onToggle:(Boolean)->Unit) {
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=30.dp).toggleable(value=checked,enabled=enabled,role=Role.Switch,onValueChange=onToggle),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(title,color=p.ink,fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium)
            if(description!=null)Text(description,color=p.muted,fontSize=11.5.sp,lineHeight=15.sp)
        }
        Box(Modifier.size(width=35.dp,height=22.dp).clip(CircleShape)
            .background(if(checked)Color(0xFF255EE3)else p.chip).border(0.7.dp,if(checked)Color(0xFF255EE3)else p.border,CircleShape).padding(2.dp),
            contentAlignment=if(checked)Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(18.dp).shadow(1.dp,CircleShape).background(Color.White,CircleShape))
        }
    }
}

@Composable private fun QuickChoiceRow(title:String,description:String,value:String,enabled:Boolean,click:()->Unit) {
    val p=phonePalette()
    Column(Modifier.fillMaxWidth().clickable(enabled=enabled,onClick=click,role=Role.Button).padding(horizontal=14.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(title,color=p.ink,fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1f))
            Text(value,color=p.muted,fontSize=12.sp,lineHeight=16.sp)
            PhoneGlyph("down",p.muted,Modifier.size(12.dp))
        }
        Text(description,color=p.muted,fontSize=11.5.sp,lineHeight=15.sp)
    }
}

@Composable private fun QuickIcon(icon:String,tone:Color,modifier:Modifier) {
    Canvas(modifier) {
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero) {
            fun line(a:Float,b:Float,c:Float,d:Float)=drawLine(tone,Offset(a,b),Offset(c,d),1.7f,androidx.compose.ui.graphics.StrokeCap.Round)
            when(icon){
                "reorder"->{line(8f,9f,12f,5f);line(12f,5f,16f,9f);line(8f,15f,12f,19f);line(12f,19f,16f,15f)}
                "edit"->{
                    drawPath(Path().apply{moveTo(4f,16f);lineTo(16f,4f);lineTo(20f,8f);lineTo(8f,20f);lineTo(3f,21f);close()},tone,style=Stroke(1.8f))
                    line(13.5f,6.5f,17.5f,10.5f)
                }
                else->{
                    drawPath(Path().apply{moveTo(3f,2f);lineTo(21f,2f);lineTo(23f,4f);lineTo(23f,18f);lineTo(10f,18f);lineTo(4f,23f);lineTo(4f,18f);lineTo(1f,18f);lineTo(1f,4f);close()},tone,style=Stroke(1.5f))
                    drawPath(Path().apply{moveTo(13f,4f);lineTo(7f,11f);lineTo(11f,11f);lineTo(10f,16f);lineTo(17f,8f);lineTo(13f,8f);close()},tone)
                }
            }
        }
    }
}
