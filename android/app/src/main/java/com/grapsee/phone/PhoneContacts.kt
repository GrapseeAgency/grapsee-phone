package com.grapsee.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun PhoneContacts(
    lines:List<SavedLine>, favorites:FavoriteState, metadata:Map<String,ContactMeta>,
    profile:LocalPhoneProfile, onOpen:(String)->Unit,onCall:(String)->Unit,
    onAdd:()->Unit,onProfile:(LocalPhoneProfile)->Unit,onSearch:(String)->Unit,
    onRemove:(String)->Unit,onUse:(String)->Unit,
    modifier:Modifier=Modifier,warning:String="",editProfileRequest:Int=0,onProfileRequestHandled:()->Unit={},onSubpageChanged:(Boolean)->Unit={},onOpenProfile:(()->Unit)?=null
) {
    val p=phonePalette()
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var group by rememberSaveable { mutableStateOf("") }
    var panel by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf("") }
    var editName by rememberSaveable { mutableStateOf("") }
    var editEmail by rememberSaveable { mutableStateOf("") }
    val groups=metadata.values.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()
    val favoriteNumbers=favorites.order.toSet()
    val filtered=lines.filter {
        (filter!="Favorites" || it.number in favoriteNumbers) &&
        (filter!="Groups / Labels" || (if(group.isBlank()) metadata[it.number]?.group.orEmpty().isNotBlank() else metadata[it.number]?.group==group)) &&
        filter!="GrapMail Synced" &&
        (search.isBlank() || phoneSearchMatches(search,it.name,it.number,metadata[it.number]?.secondaryNumber.orEmpty(),metadata[it.number]?.group.orEmpty(),metadata[it.number]?.label.orEmpty()))
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER){it.name})
    val sections=filtered.groupBy { it.name.trim().firstOrNull()?.uppercaseChar()?.takeIf { c -> c.isLetter() }?.toString() ?: "#" }.toList()
    val listState=rememberLazyListState()
    val listScope=rememberCoroutineScope()
    val singleIndex=sections.mapIndexed { i, pair -> pair.first to i+1 }.toMap()
    val indexLetters=(('A'..'Z').map{it.toString()}+sections.map{it.first}).distinct()
    fun editProfile(){if(onOpenProfile!=null){panel="";onOpenProfile();return};editName=profile.name;editEmail=profile.email;panel="profile"}
    LaunchedEffect(editProfileRequest) {
        if(editProfileRequest>0){editProfile();onProfileRequestHandled()}
    }
    val validatedProfile=LocalPhoneProfile(editName,editEmail).validated()
    val workflowPage=panel in setOf("profile","groups")
    DisposableEffect(workflowPage){onSubpageChanged(workflowPage);onDispose{onSubpageChanged(false)}}
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Contacts",color=p.ink,fontSize=18.sp,fontWeight=FontWeight.Medium)
                Text("${lines.size} contacts",color=p.muted,fontSize=12.sp)
            }
            ContactsIcon("plus","Add contact",onAdd)
            ContactsIcon("overflow","Contact options",{panel="menu"})
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=10.dp).clip(RoundedCornerShape(9.dp)).border(0.65.dp,p.border,RoundedCornerShape(9.dp)).background(p.card).heightIn(min=35.dp).padding(horizontal=10.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            PhoneGlyph("search",p.muted,Modifier.size(17.dp))
            BasicTextField(search,{search=it.take(256);listScope.launch{listState.scrollToItem(0)}},Modifier.weight(1f),singleLine=true,
                textStyle=TextStyle(fontSize=13.sp,color=p.ink),cursorBrush=SolidColor(p.accent),
                decorationBox={inner->Box{if(search.isEmpty()) Text("Search ${lines.size} contacts...",color=p.muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis);inner()}})
            ContactsIcon("mic","Voice search",{panel="voice"},32)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            listOf("All","Local / On-Device","GrapMail Synced","Favorites","Groups / Labels").forEach { item ->
                val active=filter==item
                Row(Modifier.clip(RoundedCornerShape(7.dp)).background(if(active)p.accent else p.chip).border(0.65.dp,if(active)p.accent else p.border,RoundedCornerShape(7.dp))
                    .clickable(role=Role.Button){if(filter!=item){listScope.launch{listState.scrollToItem(0)}};filter=item;group="";if(item=="Groups / Labels")panel="groups"}
                    .padding(horizontal=9.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(if(item=="Groups / Labels" && group.isNotBlank()) group else item,color=if(active)Color.White else p.ink,fontSize=10.sp,lineHeight=13.sp)
                    if(item=="Groups / Labels"){Spacer(Modifier.width(4.dp));PhoneGlyph("down",if(active)Color.White else p.muted,Modifier.size(10.dp))}
                }
            }
        }
        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxSize()) {
                LazyColumn(state=listState,modifier=Modifier.weight(1f).fillMaxHeight(),
                    contentPadding=PaddingValues(start=15.dp,end=8.dp,top=10.dp,bottom=68.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
                    item {
                        if(warning.isNotBlank()) Text(warning,color=p.danger,fontSize=12.sp)
                        ContactsCard {
                            Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=::editProfile).padding(15.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(p.chip),contentAlignment=Alignment.Center){
                                    PhoneGlyph("person",p.muted,Modifier.size(26.dp))
                                }
                                Column(Modifier.weight(1f)){
                                    Text(profile.name.ifBlank{"My Card"},fontSize=14.sp,fontWeight=FontWeight.Medium,color=p.ink,maxLines=2,overflow=TextOverflow.Ellipsis)
                                    Text(if(profile.email.isNotBlank()) "My Card · "+profile.email else if(profile.name.isBlank())"Local profile · On device" else "My Card · Local profile",color=p.muted,fontSize=11.5.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                }
                                PhoneGlyph("edit",p.muted,Modifier.size(16.dp))
                                PhoneGlyph("chevron",p.muted,Modifier.size(14.dp))
                            }
                        }
                    }
                    if(sections.isEmpty()) item {
                        ContactsCard {
                            Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Text(when(filter){"GrapMail Synced"->"GrapMail sync is not available";"Favorites"->"No favorite contacts";"Groups / Labels"->"No matching groups";else->if(search.isBlank())"No saved contacts yet" else "No matching contacts"},fontSize=14.sp,fontWeight=FontWeight.Medium,color=p.ink)
                                Text(when(filter){"GrapMail Synced"->"Contacts are stored locally in this app. No account or network connection is configured.";else->if(search.isBlank())"Add a contact to keep their number available locally." else "Try a different name or number."},fontSize=12.sp,color=p.muted)
                                if(filter!="GrapMail Synced") TextButton(onClick=onAdd){Text("Add contact")}
                            }
                        }
                    }
                    items(sections,key={it.first}) { (letter,entries)->
                        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text(letter,color=p.muted,fontSize=12.sp,modifier=Modifier.padding(start=13.dp,top=3.dp))
                            ContactsCard {
                                entries.forEachIndexed { i,line ->
                                    val meta=metadata[line.number]
                                    val favorite=line.number in favoriteNumbers
                                    Row(Modifier.fillMaxWidth().combinedClickable(onClick={onOpen(line.number)},onLongClick={selected=line.number;panel="contact"}).padding(horizontal=13.dp,vertical=12.dp),
                                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                        Box(Modifier.size(35.dp).clip(CircleShape).background(if(favorite)Color(0xFF1681C6) else p.page)
                                            .border(0.65.dp,if(favorite)Color.Transparent else p.border,CircleShape),contentAlignment=Alignment.Center) {
                                            Text(line.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#",fontSize=16.sp,color=if(favorite)Color.White else p.muted)
                                        }
                                        Column(Modifier.weight(1f)){
                                            Text(line.name,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium,lineHeight=17.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                            Row(verticalAlignment=Alignment.CenterVertically){
                                                Text(line.number + (meta?.label?.takeIf{it.isNotBlank()}?.let{" · "+it} ?: ""),color=p.muted,fontSize=11.5.sp,lineHeight=15.sp,modifier=Modifier.weight(1f,false),maxLines=2,overflow=TextOverflow.Ellipsis)
                                                if(favorite){Spacer(Modifier.width(4.dp));PhoneGlyph("star",p.accent,Modifier.size(12.dp))}
                                            }
                                        }
                                        Box(Modifier.size(34.dp).clip(CircleShape).background(p.badge).clickable(role=Role.Button){onCall(line.number)}.semantics{contentDescription="Review number for "+line.name},contentAlignment=Alignment.Center){
                                            PhoneGlyph("phone",p.badgeInk,Modifier.size(17.dp))
                                        }
                                    }
                                    if(i<entries.lastIndex) HorizontalDivider(color=p.border,thickness=0.55.dp)
                                }
                            }
                        }
                    }
                }
                if(sections.isNotEmpty()) {
                    Column(Modifier.width(18.dp).fillMaxHeight().padding(top=18.dp,bottom=70.dp).verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        indexLetters.forEach { letter ->
                            val index=singleIndex[letter]
                            Text(letter,color=if(index!=null)p.ink else p.muted.copy(alpha=0.55f),fontSize=9.sp,lineHeight=12.sp,
                                modifier=Modifier.fillMaxWidth().clickable(enabled=index!=null){index?.let{listScope.launch{listState.animateScrollToItem(it)}}}.padding(vertical=2.dp),
                                textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end=15.dp,bottom=14.dp).size(52.dp).shadow(3.dp,CircleShape)
                .clip(CircleShape).background(Color(0xFF255EE3)).clickable(role=Role.Button,onClick=onAdd)
                .semantics{contentDescription="Add saved contact"},contentAlignment=Alignment.Center){
                PhoneGlyph("plus",Color.White,Modifier.size(25.dp))
            }
        }
    }
    if(panel.isNotBlank()) PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,
        onDismissRequest={panel=""},
        title={Text(when(panel){"profile"->"Edit My Card";"groups"->"Groups / Labels";"voice"->"Voice search";"contact"->lines.find{it.number==selected}?.name ?: "Contact";"remove"->"Remove saved contact?";else->"Contact options"})},
        text={
            when(panel){
                "profile"->{
                    Text("Your profile is stored only on this device.")
                    OutlinedTextField(editName,{if(it.length<=80)editName=it},label={Text("Name")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(editEmail,{if(it.length<=254)editEmail=it},label={Text("Email (optional)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    if(validatedProfile==null) Text("Check the name (up to 40 characters) and email address.",color=p.danger)
                }
                "groups"->{
                    if(groups.isEmpty()) Text("No contact groups yet. Add labels in a contact's details.")
                    TextButton(onClick={group="";panel=""}){Text("All labeled contacts")}
                    groups.forEach{label->TextButton(onClick={group=label;panel=""}){Text(label)}}
                }
                "voice"->Text("Voice search is unavailable. Type a name or number to search your local contacts.")
                "contact"->{
                    TextButton(onClick={panel="";onOpen(selected)}){Text("Contact details")}
                    TextButton(onClick={panel="";onCall(selected)}){Text("Review call")}
                    TextButton(onClick={panel="";onUse(selected)}){Text("Use number")}
                    TextButton(onClick={panel="remove"}){Text("Remove saved contact",color=p.danger)}
                }
                "remove"->Text("This removes only the saved contact from Grapsee Phone.")
                else->{
                    TextButton(onClick={panel="";onAdd()}){Text("Add contact")}
                    TextButton(onClick={editProfile()}){Text("Edit My Card")}
                    TextButton(onClick={panel="";onSearch(search)}){Text("Search across Phone")}
                    TextButton(onClick={filter="Groups / Labels";panel="groups"}){Text("Groups / Labels")}
                    Text("Device address book and GrapMail synchronization are not connected.")
                }
            }
        },
        confirmButton={TextButton(enabled=panel!="profile" || validatedProfile!=null,onClick={
            if(panel=="profile")onProfile(validatedProfile?:return@TextButton)
            if(panel=="remove")onRemove(selected)
            panel=""
        }){Text(when(panel){"profile"->"Save";"remove"->"Remove";else->"Close"})}},
        dismissButton={if(panel=="profile"||panel=="remove")TextButton(onClick={panel=""}){Text("Cancel")}}
    )
}

@Composable private fun ContactsCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}

@Composable private fun ContactsIcon(icon:String,description:String,onClick:()->Unit,size:Int=40){
    Box(Modifier.size(size.dp).clip(CircleShape).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=description},contentAlignment=Alignment.Center){
        PhoneGlyph(icon,phonePalette().muted,Modifier.size(19.dp))
    }
}
