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
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable internal fun PhoneContactDetail(
    line:SavedLine,meta:ContactMeta,favorite:Boolean,history:List<DisplayCall>?,
    availableLines:List<AvailableLine>,onBack:()->Unit,onFavorite:()->Unit,onEditName:()->Unit,
    onSaveMeta:(ContactMeta)->Unit,onCall:(String)->Unit,onMessage:(String)->Unit,onEmail:(String)->Unit,
    onCalendar:(String,String)->Unit,onShare:(SavedLine,ContactMeta)->Unit,onRemove:()->Unit,
    onHistory:(String)->Unit,onBlock:(String)->Unit={},modifier:Modifier=Modifier,warning:String=""
) {
    val p=phonePalette()
    val context=LocalContext.current
    val store=remember(context.applicationContext){CallNoteStore(context.applicationContext)}
    val scope=rememberCoroutineScope()
    var note by remember(line.number){mutableStateOf("")}
    var noteAvailable by remember(line.number){mutableStateOf(false)}
    var noteEdit by rememberSaveable(line.number){mutableStateOf("")}
    var panel by rememberSaveable(line.number){mutableStateOf("")}
    var draft by rememberSaveable(line.number,stateSaver=listSaver<ContactMeta,String>(
        save={listOf(it.label,it.group,it.secondaryNumber,it.secondaryLabel,it.email,it.birthday,it.preferredLineKey)},
        restore={ContactMeta(it[0],it[1],it[2],it[3],it[4],it[5],it[6])}
    )){mutableStateOf(meta)}
    var error by rememberSaveable(line.number){mutableStateOf("")}
    var notice by remember(line.number){mutableStateOf("")}
    var busy by remember(line.number){mutableStateOf(false)}
    val latest=history?.filter{it.number==line.number}?.maxByOrNull{it.timestampMillis}
    val preferred=availableLines.firstOrNull{it.contactKey()==meta.preferredLineKey}
    val birthday=runCatching{LocalDate.parse(meta.birthday).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))}.getOrDefault("")
    LaunchedEffect(line.number){
        withContext(Dispatchers.IO){runCatching{store.read(line.number)}}.onSuccess{note=it;noteAvailable=true}.onFailure{notice="Contact note unavailable."}
    }
    fun editFields(){draft=meta;error="";panel="edit"}
    fun info(message:String){error=message;panel="information"}
    val workflowPage=panel in setOf("edit","note","line")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
            DetailIcon("back","Back",p.muted,onBack)
            Text("Contact Details",Modifier.weight(1f).semantics{heading()},fontWeight=FontWeight.Medium,fontSize=19.sp,color=p.ink)
            DetailIcon("star",if(favorite)"Remove favorite" else "Add favorite",if(favorite)Color(0xFFE0B34D) else p.muted,onFavorite)
            DetailIcon("edit","Edit contact",p.muted,{editFields()})
            DetailIcon("overflow","More options",p.muted,{panel="menu"})
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(parentScroll).padding(horizontal=15.dp,vertical=9.dp),
            verticalArrangement=Arrangement.spacedBy(13.dp)){
            DetailCard {
                Column(Modifier.fillMaxWidth().padding(15.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Box(Modifier.size(61.dp).border(2.dp,p.border,CircleShape).padding(3.dp).clip(CircleShape).background(Color(0xFF147BBB)),contentAlignment=Alignment.Center){
                        Text(line.name.take(1).uppercase(),fontSize=30.sp,color=Color.White)
                    }
                    Text(line.name,fontSize=22.sp,fontWeight=FontWeight.Medium,color=p.ink)
                    if(meta.group.isNotBlank() || favorite) Text(listOf(meta.group,if(favorite)"Favorite Contact" else "").filter{it.isNotBlank()}.joinToString(" · "),fontSize=12.sp,color=p.muted,modifier=Modifier.clip(CircleShape).background(p.chip).padding(horizontal=9.dp,vertical=3.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth()){
                        val compact=maxWidth<305.dp || LocalDensity.current.fontScale>1.15f
                        Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(if(compact)7.dp else 5.dp)){
                                // Reference normal-width single row: Call 62, Message 86,
                                // Video 70 and GrapMail 88dp, not four equal pills.
                                DetailPill("phone","Call",{onCall(line.number)},Modifier.weight(if(compact)1f else .85f),true)
                                DetailPill("message","Message",{onMessage(line.number)},Modifier.weight(if(compact)1f else 1.15f))
                                if(!compact){
                                    DetailPill("video","Video",{info("Video calling is not supported in this version.")},Modifier.weight(.95f))
                                    DetailPill("email","GrapMail",{if(meta.email.isNotBlank())onEmail(meta.email) else editFields()},Modifier.weight(1.2f))
                                }
                            }
                            if(compact) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                                DetailPill("video","Video",{info("Video calling is not supported in this version.")},Modifier.weight(1f))
                                DetailPill("email","GrapMail",{if(meta.email.isNotBlank())onEmail(meta.email) else editFields()},Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            DetailSection("CONTACT INFORMATION")
            DetailCard {
                DetailRow(meta.label+" · Primary",line.number,preferred?.label ?: if(meta.preferredLineKey.isBlank())"System calling line" else "Preferred line unavailable",
                    trailing={DetailCircle("phone","Call primary number",{onCall(line.number)});DetailCircle("message","Message primary number",{onMessage(line.number)})})
                DetailDivider()
                DetailRow(meta.secondaryLabel.ifBlank{"Secondary number"},meta.secondaryNumber.ifBlank{"Add number"},null,
                    trailing={DetailCircle(if(meta.secondaryNumber.isBlank())"plus" else "phone","Secondary number",{if(meta.secondaryNumber.isBlank())editFields()else onCall(meta.secondaryNumber)})},onClick={editFields()})
                DetailDivider()
                DetailRow("Ecosystem email",meta.email.ifBlank{"Add email"},"Local only · Not synced",
                    trailing={DetailCircle("email","Email composer",{if(meta.email.isBlank())editFields()else onEmail(meta.email)})},onClick={editFields()})
                DetailDivider()
                DetailRow("Birthday",birthday.ifBlank{"Add birthday"},if(birthday.isNotBlank())"Open Calendar to review reminder" else null,
                    trailing={DetailCircle("calendar","Calendar birthday draft",{if(birthday.isBlank())editFields()else onCalendar(meta.birthday,line.name)})},onClick={editFields()})
            }
            DetailSection("RECENT ACTIVITY & NOTES")
            DetailCard {
                DetailRow("Last Interaction",latest?.detail ?: if(history==null)"Call history unavailable" else "No calls in loaded history",latest?.carrier?.takeIf{it.isNotBlank()},
                    trailing={if(latest!=null)DetailIcon("back","Open call history",p.muted,{onHistory(line.number)})},onClick={if(latest!=null)onHistory(line.number)else info("No authorized call history is available for this contact.")})
                DetailDivider()
                DetailRow("Notes",note.ifBlank{if(noteAvailable)"Add a private note" else "Note unavailable"},"Private note · Local-only",
                    trailing={DetailIcon("edit","Edit note",p.muted,{if(noteAvailable){noteEdit=note;panel="note"}else info("Local note could not be loaded.")})},
                    onClick={if(noteAvailable){noteEdit=note;panel="note"}else info("Local note could not be loaded.")})
            }
            DetailSection("PREFERENCES & ROUTING")
            DetailCard {
                DetailPreference("Preferred SIM Line",preferred?.label ?: if(meta.preferredLineKey.isBlank())"App routing rules" else "Unavailable", "down",{panel="line"})
                DetailDivider();DetailPreference("Custom Ringtone","System-managed","chevron",{info("Per-contact ringtone changes are not available in this app.")})
                DetailDivider();DetailPreference("Route Directly to Voicemail","Unavailable","block",{info("This app cannot modify system voicemail routing.")})
                DetailDivider();DetailPreference("Block this Caller","Review system block","block",{onBlock(line.number)},true)
            }
            if(warning.isNotBlank()) Text(warning,color=p.danger,fontSize=12.sp)
            if(notice.isNotBlank()) Text(notice,color=p.danger,fontSize=12.sp)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                DetailPill("contacts","Share Contact",{panel="share"},Modifier.weight(1f))
                DetailPill("delete","Delete Contact",{panel="delete"},Modifier.weight(1f),danger=true)
            }
        }
    }
    if(panel.isNotBlank()) PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={if(!busy)panel=""},title={Text(when(panel){
        "edit"->"Edit contact details";"note"->"Private note";"line"->"Preferred calling line";"delete"->"Delete saved contact?"
        "share"->"Share contact?";"menu"->"Contact options";else->"Contact information"
    })},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            when(panel){
                "edit"->{
                    TextButton(onClick={panel="";onEditName()}){Text("Edit name")}
                    PhoneTactileField(draft.label,{draft=draft.copy(label=it.take(30))},"Primary label","Enter a label")
                    PhoneTactileField(draft.group,{draft=draft.copy(group=it.take(40))},"Group / label","Optional group")
                    PhoneTactileField(draft.secondaryNumber,{draft=draft.copy(secondaryNumber=it.take(80))},"Secondary phone number","Enter another number")
                    PhoneTactileField(draft.secondaryLabel,{draft=draft.copy(secondaryLabel=it.take(30))},"Secondary label","Optional label")
                    PhoneTactileField(draft.email,{draft=draft.copy(email=it.take(254))},"Email","Enter an optional email")
                    PhoneTactileField(draft.birthday,{draft=draft.copy(birthday=it.take(10))},"Birthday","YYYY-MM-DD")
                    if(error.isNotEmpty()) Text(error,color=p.danger)
                }
                "note"-> {
                    PhoneTactileField(noteEdit,{noteEdit=it.take(4000)},"Local call note","Write a private note",minLines=3,maxLines=7,enabled=!busy)
                    if(notice.isNotBlank()) Text(notice,color=p.danger)
                }
                "line"->{
                    Text("Choose an actual available calling line. This preference is local and does not change system routing.")
                    TextButton(onClick={onSaveMeta(meta.copy(preferredLineKey=""));panel=""}){Text("Use app routing rules")}
                    availableLines.forEach{a->TextButton(onClick={onSaveMeta(meta.copy(preferredLineKey=a.contactKey()));panel=""}){Text(a.label)}}
                    if(availableLines.isEmpty())Text("No calling lines are currently available.")
                }
                "menu"->{
                    TextButton(onClick={editFields()}){Text("Edit details")}
                    TextButton(onClick={panel="share"}){Text("Share contact")}
                    TextButton(onClick={panel="delete"}){Text("Delete saved contact",color=p.danger)}
                }
                "delete"->Text("Remove this locally saved contact and its contact details? System contacts and call history will not be changed.")
                "share"->Text("Open the system share chooser for this saved contact. Nothing is sent automatically.")
                else->Text(error)
            }
        }
    },confirmButton={
        fun applyChoice(){
            when(panel){
                "edit"->{val checked=draft.validated();if(checked==null){error=if(DialRules.inspect(draft.secondaryNumber).requiresInternationalFormat) "Remove the optional international (0) marker and enter the exact number." else "Check the phone number, email and date."}else{onSaveMeta(checked);panel=""}}
                "note"->{busy=true;scope.launch{val ok=withContext(Dispatchers.IO){runCatching{store.save(line.number,noteEdit)}.getOrDefault(false)}
                    busy=false;if(ok){note=noteEdit;panel="";notice=""}else notice="Could not save the note."}}
                "delete"->{panel="";onRemove()}
                "share"->{panel="";onShare(line,meta)}
                else->panel=""
            }
        }
        if(panel=="edit"||panel=="note")PhoneEditorAction("Save",!busy,::applyChoice)
        else TextButton(enabled=!busy,onClick=::applyChoice){
            Text(if(panel=="delete")"Delete" else if(panel=="share")"Share" else "Close",color=if(panel=="delete")p.danger else p.accent)
        }
    },dismissButton={if(panel in listOf("edit","note","delete","share"))TextButton(enabled=!busy,onClick={panel=""}){Text("Cancel")}})
}

@Composable private fun DetailCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(13.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun DetailSection(text:String){Text(text,Modifier.padding(start=14.dp),color=phonePalette().muted,fontSize=11.5.sp,fontWeight=FontWeight.Medium)}
@Composable private fun DetailDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)}
@Composable private fun DetailRow(label:String,value:String,subtitle:String?,trailing:@Composable RowScope.()->Unit,onClick:(()->Unit)?=null){
    val p=phonePalette()
    Row((if(onClick==null)Modifier else Modifier.clickable(onClick=onClick)).fillMaxWidth().padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(label,fontSize=11.5.sp,color=p.muted)
            Text(value,fontSize=14.sp,color=p.ink,fontWeight=FontWeight.Medium)
            if(!subtitle.isNullOrBlank())Text(subtitle,fontSize=11.5.sp,color=p.muted)
        }
        trailing()
    }
}
@Composable private fun DetailPreference(title:String,value:String,icon:String,action:()->Unit,danger:Boolean=false){
    val p=phonePalette();Row(Modifier.fillMaxWidth().clickable(onClick=action).padding(horizontal=14.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
        Text(title,Modifier.weight(1f),fontSize=13.5.sp,color=if(danger)p.danger else p.ink)
        Text(value,Modifier.weight(0.8f),fontSize=12.sp,color=p.muted,maxLines=2,overflow=TextOverflow.Ellipsis)
        DetailGlyph(icon,if(danger)p.danger else p.muted,Modifier.size(16.dp))
    }
}
@Composable private fun DetailPill(icon:String,label:String,action:()->Unit,modifier:Modifier=Modifier,primary:Boolean=false,danger:Boolean=false){
    val p=phonePalette();val shape=RoundedCornerShape(20.dp);val tone=if(primary)Color.White else if(danger)p.danger else p.ink
    Row(modifier.heightIn(min=36.dp).clip(shape).background(if(primary)p.accent else p.card).border(0.65.dp,if(primary)p.accent else p.border,shape).clickable(onClick=action).padding(horizontal=5.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
        DetailGlyph(icon,tone,Modifier.size(15.dp));Spacer(Modifier.width(4.dp));Text(label,fontSize=11.5.sp,color=tone,maxLines=2)
    }
}
@Composable private fun DetailIcon(icon:String,label:String,tone:Color,action:()->Unit){IconButton(onClick=action,modifier=Modifier.size(43.dp).semantics{contentDescription=label}){DetailGlyph(icon,tone,Modifier.size(22.dp))}}
@Composable private fun DetailCircle(icon:String,label:String,action:()->Unit){
    val p=phonePalette();Box(Modifier.size(36.dp).clip(CircleShape).background(p.badge).clickable(onClick=action).semantics{contentDescription=label},contentAlignment=Alignment.Center){DetailGlyph(icon,p.badgeInk,Modifier.size(19.dp))}
}
@Composable private fun DetailGlyph(name:String,color:Color,modifier:Modifier){
    if(name !in listOf("edit","calendar","email")){PhoneGlyph(name,color,modifier);return}
    Canvas(modifier){scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
        fun line(x:Float,y:Float,xx:Float,yy:Float)=drawLine(color,Offset(x,y),Offset(xx,yy),1.8f)
        when(name){
            "edit"->{drawPath(Path().apply{moveTo(4f,16f);lineTo(16f,4f);lineTo(20f,8f);lineTo(8f,20f);lineTo(3f,21f);close()},color,style=Stroke(1.8f));line(13f,7f,17f,11f)}
            "email"->{drawRect(color,Offset(2f,5f),Size(20f,14f),style=Stroke(1.8f));line(2f,5f,12f,12f);line(12f,12f,22f,5f)}
            "calendar"->{drawRect(color,Offset(3f,5f),Size(18f,16f),style=Stroke(1.8f));line(3f,10f,21f,10f);line(7f,2f,7f,7f);line(17f,2f,17f,7f)}
        }
    }}
}
