package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun PhoneQuickResponses(onBack:()->Unit,modifier:Modifier=Modifier) {
    val p=phonePalette()
    val context=LocalContext.current
    val largeText=LocalDensity.current.fontScale>1.15f
    val store=remember(context.applicationContext){QuickReplyStore(context.applicationContext)}
    val scope=rememberCoroutineScope()
    var state by remember{mutableStateOf<QuickReplyState?>(null)}
    var busy by remember{mutableStateOf(false)}
    var notice by remember{mutableStateOf("")}
    var panel by rememberSaveable{mutableStateOf("")}
    var index by rememberSaveable{mutableIntStateOf(-1)}
    var draft by rememberSaveable{mutableStateOf("")}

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

    // Ref 672×1456 -> 390dp: card insets 14.5dp, header title starts x50dp.
    // Major panels in global coordinates: 102–211, 246–518, 553–697, 732–820dp.
    // Keep the order/insets at compact widths and let actual text and larger font scales grow.
    val workflowPage=panel in setOf("edit","reorder","gesture")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.fillMaxWidth().heightIn(min=74.dp).padding(start=5.dp,end=6.dp,top=6.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.width(45.dp),contentAlignment=Alignment.CenterStart) { PhoneListButton("back","Back",onBack) }
            Text("Quick Responses",color=p.ink,fontSize=18.sp,lineHeight=23.sp,letterSpacing=(-0.35).sp,
                fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f).semantics{heading()})
            PhoneListButton("plus","Add custom response",{edit(-1)},enabled=!busy&&state!=null&&(state?.templates?.size?:20)<20)
            PhoneListButton("overflow","Quick response options",{panel="menu"})
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(parentScroll)
            .padding(start=14.5.dp,end=14.5.dp,top=4.dp,bottom=8.dp)) {
            val current=state
            if(current==null) QuickCard {
                Text(if(notice.isBlank())"Loading quick replies…"else notice,color=p.muted,modifier=Modifier.padding(14.dp))
            } else {
                QuickCard(introduction=true) {
                    Row(Modifier.fillMaxWidth().padding(start=14.dp,end=14.dp,top=14.dp,bottom=10.dp)
                        .heightIn(min=41.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        QuickIcon("reply",p.muted,Modifier.padding(top=2.dp).size(25.dp))
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                            Text("Quick Decline with Message",color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium)
                            Text("Send preset text with one tap when declining a supported incoming call.",color=p.muted,fontSize=11.sp,lineHeight=13.5.sp,letterSpacing=0.sp)
                        }
                    }
                    HorizontalDivider(color=p.border,thickness=0.65.dp,modifier=Modifier.padding(horizontal=14.dp))
                    Box(Modifier.padding(horizontal=14.dp)) {
                        QuickToggleRow("Enable Quick Replies",null,current.enabled,!busy,minHeight=43.dp){persist(current.copy(enabled=it))}
                    }
                }
                QuickHeading("QUICK REPLY TEMPLATES")
                QuickCard {
                    current.templates.forEachIndexed{row,text->
                        if(row>0)HorizontalDivider(color=p.border,thickness=0.55.dp)
                        Row(Modifier.fillMaxWidth().heightIn(min=if(largeText)48.dp else 37.dp).padding(horizontal=4.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(0.dp)) {
                            IconButton(onClick={index=row;panel="reorder"},enabled=!busy,
                                modifier=Modifier.size(width=if(largeText)48.dp else 36.dp,height=if(largeText)48.dp else 37.dp).semantics{contentDescription="Reorder response ${row+1}"}) {
                                QuickIcon("reorder",p.muted,Modifier.size(18.dp))
                            }
                            Text(text,color=p.ink,fontSize=12.8.sp,lineHeight=16.sp,letterSpacing=0.sp,
                                modifier=Modifier.weight(1f).padding(vertical=7.dp))
                            IconButton(onClick={edit(row)},enabled=!busy,
                                modifier=Modifier.size(width=if(largeText)48.dp else 36.dp,height=if(largeText)48.dp else 37.dp).semantics{contentDescription="Edit response ${row+1}"}) {
                                QuickIcon("edit",p.muted,Modifier.size(17.dp))
                            }
                        }
                    }
                    if(current.templates.isNotEmpty())HorizontalDivider(color=p.border,thickness=0.55.dp)
                    Box(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=10.dp)) {
                        val enabled=!busy&&current.templates.size<20
                        Row(Modifier.fillMaxWidth().heightIn(min=28.dp).clip(CircleShape).border(0.75.dp,p.border,CircleShape)
                            .clickable(enabled=enabled,role=Role.Button){edit(-1)}.padding(horizontal=10.dp,vertical=5.dp),
                            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                            val tone=if(enabled)p.accent else p.muted
                            PhoneGlyph("plus",tone,Modifier.size(15.dp));Spacer(Modifier.width(6.dp))
                            Text("Add Custom Response",fontSize=12.5.sp,lineHeight=15.sp,color=tone,fontWeight=FontWeight.Medium,letterSpacing=0.sp)
                        }
                    }
                }
                QuickHeading("SMART RESPONSES & AUTOMATION")
                QuickCard {
                    Box(Modifier.padding(horizontal=14.dp)) {
                        QuickCapabilityRow("Smart Reply Recommendations","Calendar-based suggestions are unavailable on this device.",minHeight=56.dp)
                    }
                    HorizontalDivider(color=p.border,thickness=0.55.dp)
                    Box(Modifier.padding(horizontal=14.dp)) {
                        QuickCapabilityRow("Auto-Send on Repeated Decline","Automatic sending is unavailable. Choose every reply.")
                    }
                    HorizontalDivider(color=p.border,thickness=0.55.dp)
                    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=7.dp)){
                        Text("Default SIM for Text Replies",color=p.ink,fontSize=12.5.sp,fontWeight=FontWeight.Medium)
                        Text("System managed · Android Telecom chooses the supported sending line.",color=p.muted,fontSize=11.sp,lineHeight=14.sp)
                    }
                }
                QuickHeading("TRIGGER GESTURES")
                QuickCard {
                    QuickChoiceRow("Swipe Up on Incoming Call",
                        if(current.effectiveSwipe()==QuickSwipeUp.OpenReplies)"Show response choices without sending."else "Swipe up to answer; tap Accept is always available.",
                        if(current.effectiveSwipe()==QuickSwipeUp.OpenReplies)"Open Quick Replies"else "Answer",!busy,minHeight=43.dp){panel="gesture"}
                    HorizontalDivider(color=p.border,thickness=0.55.dp)
                    Box(Modifier.padding(horizontal=14.dp)) {
                        QuickCapabilityRow("Flip to Silence & Text","Sensor-triggered responses are unavailable.")
                    }
                }
                if(notice.isNotBlank())Text(notice,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
            }
        }
    }
    val current=state
    if(panel.isNotBlank()) PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={if(!busy)panel=""},title={Text(when(panel){"edit"->if(index<0)"Add Custom Response"else "Edit response";"reorder"->"Reorder response";"gesture"->"Swipe Up on Incoming Call";else->"Quick Responses"})},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                when(panel) {
                    "edit"->{
                        PhoneTactileField(draft,{if(it.length<=160)draft=it},"Response","Write a response template",minLines=2,maxLines=4,enabled=!busy)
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
                        if(current!=null&&panel!="reset")TextButton(onClick={panel="reset"},enabled=!busy){Text("Restore default templates")}
                        if(panel=="reset")Text("Restore only Grapsee's original templates? Your custom response edits will be replaced.")
                    }
                }
                if(notice.isNotBlank())Text(notice,color=p.danger,fontSize=12.sp)
            }
        },confirmButton={
            when(panel){
                "edit"->PhoneEditorAction("Save",enabled=!busy&&current?.withTemplate(index.takeIf{it>=0},draft)!=null,onClick={current?.withTemplate(index.takeIf{it>=0},draft)?.let(::persist)})
                "reset"->TextButton(onClick={current?.let{persist(it.copy(templates=defaultQuickReplyTemplates()))}},enabled=!busy&&current!=null){Text("Restore")}
                else->TextButton(onClick={panel=""},enabled=!busy){Text("Close")}
            }
        },dismissButton={if(panel=="edit"||panel=="reset")TextButton(onClick={panel=""},enabled=!busy){Text("Cancel")}})
}

@Composable private fun QuickHeading(label:String) {
    val p=phonePalette()
    Text(label,color=p.muted,fontSize=11.5.sp,lineHeight=14.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium,
        modifier=Modifier.padding(start=14.dp,top=14.dp,bottom=7.dp).semantics{heading()})
}

@Composable private fun QuickCard(introduction:Boolean=false,content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    val surface=if(introduction){if(isSystemInDarkTheme())p.chip else Color(0xFFF8F2ED)}else p.card
    Column(Modifier.fillMaxWidth().shadow(1.0.dp,shape).clip(shape).background(surface).border(0.7.dp,p.border,shape),content=content)
}

@Composable private fun QuickCapabilityRow(title:String,description:String,minHeight:Dp=43.dp){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=minHeight).padding(vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
            Text(description,color=p.muted,fontSize=11.sp,lineHeight=13.5.sp)
        }
        PhoneCapabilityStatus("Unavailable")
    }
}
@Composable private fun QuickToggleRow(title:String,description:String?,checked:Boolean,enabled:Boolean,minHeight:Dp=43.dp,onToggle:(Boolean)->Unit) {
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=minHeight).toggleable(value=checked,enabled=enabled,role=Role.Switch,onValueChange=onToggle)
        .padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium)
            if(description!=null)Text(description,color=p.muted,fontSize=11.sp,lineHeight=13.5.sp,letterSpacing=0.sp)
        }
        val track=if(checked)Color(0xFF2C63E9)else if(isSystemInDarkTheme())p.chip else Color(0xFFE1DFD8)
        Box(Modifier.size(width=35.dp,height=21.dp).clip(CircleShape).background(track)
            .border(0.75.dp,if(checked)Color(0xFF255EE3)else p.border,CircleShape).padding(2.dp),
            contentAlignment=if(checked)Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(17.dp).shadow(0.6.dp,CircleShape).background(Color.White,CircleShape))
        }
    }
}

@Composable private fun QuickChoiceRow(title:String,description:String,value:String,enabled:Boolean,minHeight:Dp=43.dp,click:()->Unit) {
    val p=phonePalette()
    Column(Modifier.fillMaxWidth().heightIn(min=minHeight).clickable(enabled=enabled,onClick=click,role=Role.Button)
        .padding(horizontal=14.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(2.dp,Alignment.CenterVertically)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact=maxWidth<285.dp||LocalDensity.current.fontScale>1.2f
            if(compact) {
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium,letterSpacing=0.sp)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically) {
                        Text(value,color=p.muted,fontSize=11.5.sp,lineHeight=14.sp,textAlign=TextAlign.End)
                        Spacer(Modifier.width(5.dp));QuickIcon("caret",p.muted,Modifier.size(11.dp))
                    }
                }
            } else {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(title,color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium,letterSpacing=0.sp,modifier=Modifier.weight(1.15f))
                    Text(value,color=p.muted,fontSize=11.5.sp,lineHeight=14.sp,textAlign=TextAlign.End,modifier=Modifier.weight(1f))
                    QuickIcon("caret",p.muted,Modifier.size(11.dp))
                }
            }
        }
        Text(description,color=p.muted,fontSize=11.sp,lineHeight=13.5.sp,letterSpacing=0.sp)
    }
}

@Composable private fun QuickIcon(icon:String,tone:Color,modifier:Modifier) {
    Canvas(modifier) {
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero) {
            fun line(a:Float,b:Float,c:Float,d:Float)=drawLine(tone,Offset(a,b),Offset(c,d),1.7f,androidx.compose.ui.graphics.StrokeCap.Round)
            when(icon){
                "caret"->drawPath(Path().apply{moveTo(5f,9f);lineTo(19f,9f);lineTo(12f,16f);close()},tone)
                "reorder"->{line(7f,9f,12f,4f);line(12f,4f,17f,9f);line(7f,15f,12f,20f);line(12f,20f,17f,15f)}
                "edit"->{
                    drawPath(Path().apply{moveTo(4f,16f);lineTo(16f,4f);lineTo(20f,8f);lineTo(8f,20f);lineTo(3f,21f);close()},tone,style=Stroke(1.6f))
                    line(13.5f,6.5f,17.5f,10.5f)
                    line(4f,16f,8f,20f)
                }
                else->{
                    drawPath(Path().apply{moveTo(3f,2f);lineTo(21f,2f);lineTo(23f,4f);lineTo(23f,18f);lineTo(10f,18f);lineTo(4f,23f);lineTo(4f,18f);lineTo(1f,18f);lineTo(1f,4f);close()},tone,style=Stroke(1.5f))
                    drawPath(Path().apply{moveTo(13f,4f);lineTo(7f,11f);lineTo(11f,11f);lineTo(10f,16f);lineTo(17f,8f);lineTo(13f,8f);close()},tone)
                }
            }
        }
    }
}
