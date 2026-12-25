package com.grapsee.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun phoneSearchMatches(query:String,vararg values:String):Boolean {
    val q=query.trim()
    if(q.isEmpty())return false
    val normalized=DialRules.normalize(q)
    return values.any { value ->
        value.contains(q,ignoreCase=true) ||
            (normalized!=null && DialRules.normalize(value)?.contains(normalized)==true)
    }
}

private enum class SearchFilter { All, Contacts, History, Messages, Notes }
private data class PhoneNoteResult(val number:String,val title:String,val text:String,val line:SavedLine?,val call:DisplayCall?)

@Composable internal fun PhoneSearch(
    lines:List<SavedLine>,favorites:FavoriteState,calls:List<DisplayCall>?,
    onBack:()->Unit,onCall:(String)->Unit,onMessage:(String)->Unit,
    onContact:(SavedLine)->Unit,onInfo:(DisplayCall)->Unit,modifier:Modifier=Modifier,initialQuery:String="",
    initialFilter:Int=0,warning:String="",metadata:Map<String,ContactMeta> = emptyMap()
) {
    val p=phonePalette()
    val context=LocalContext.current
    val focusManager=LocalFocusManager.current
    val requester=remember{FocusRequester()}
    var query by rememberSaveable{mutableStateOf(initialQuery)}
    var filter by rememberSaveable{mutableStateOf(SearchFilter.entries.getOrElse(initialFilter){SearchFilter.All})}
    var sheet by remember{mutableStateOf("")}
    var noteByNumber by remember{mutableStateOf<Map<String,String>>(emptyMap())}

    val resultsScroll=rememberLazyListState()
    val scrollScope=rememberCoroutineScope()
    var initialFocusRequested by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(Unit){
        if(!initialFocusRequested){requester.requestFocus();initialFocusRequested=true}
    }
    fun updateQuery(value:String){
        query=value.take(256)
        scrollScope.launch{resultsScroll.scrollToItem(0)}
    }
    fun updateFilter(value:SearchFilter){
        if(filter!=value){filter=value;scrollScope.launch{resultsScroll.scrollToItem(0)}}
        focusManager.clearFocus()
    }
    val localByNumber=remember(lines){lines.associateBy{it.number}}
    val callByNumber=remember(calls){calls.orEmpty().sortedByDescending{it.timestampMillis}.filter{DialRules.normalize(it.number)==it.number}.distinctBy{it.number}.associateBy{it.number}}
    val knownNumbers=remember(localByNumber,callByNumber){(localByNumber.keys+callByNumber.keys).filter{DialRules.normalize(it)==it}}
    LaunchedEffect(knownNumbers,calls!=null) {
        noteByNumber=emptyMap()
        val notes=withContext(Dispatchers.IO) {
            val store=CallNoteStore(context.applicationContext)
            knownNumbers.mapNotNull { number ->
                if(number !in localByNumber && !PhoneHistory.canRead(context)) null
                else runCatching{store.read(number)}.getOrNull()?.takeIf{it.isNotBlank()}?.let{number to it}
            }.toMap()
        }
        noteByNumber=notes.filterKeys{it in localByNumber || (calls!=null && PhoneHistory.canRead(context))}
    }

    val favoriteNumbers=favorites.order.toSet()
    val contacts=remember(lines,query,favorites,metadata){lines.filter{phoneSearchMatches(query,it.name,it.number,metadata[it.number]?.group.orEmpty(),metadata[it.number]?.label.orEmpty(),metadata[it.number]?.secondaryNumber.orEmpty(),metadata[it.number]?.email.orEmpty(),metadata[it.number]?.secondaryLabel.orEmpty())}
        .sortedWith(compareBy<SavedLine>{it.number !in favoriteNumbers}.thenBy{it.name.lowercase()})}
    val history=remember(calls,query,localByNumber){calls.orEmpty().filter{
        phoneSearchMatches(query,it.title,it.number,it.detail,it.carrier,localByNumber[it.number]?.name.orEmpty())
    }.sortedByDescending{it.timestampMillis}}
    val notes=remember(noteByNumber,query,localByNumber,callByNumber){
        noteByNumber.mapNotNull { (number,text)->
            val line=localByNumber[number];val call=callByNumber[number]
            if(line==null && call==null)null else {
                val title=line?.name ?: call?.title ?: number
                if(phoneSearchMatches(query,title,number,text))PhoneNoteResult(number,title,text,line,call) else null
            }
        }.sortedBy{it.title.lowercase()}
    }
    val total=contacts.size+history.size+notes.size
    Column(modifier.fillMaxSize().background(p.page)) {
        Row(Modifier.padding(horizontal=14.dp,vertical=10.dp).fillMaxWidth().clip(CircleShape)
            .background(p.card,CircleShape).border(0.65.dp,p.border,CircleShape).heightIn(min=48.dp).padding(horizontal=5.dp),
            verticalAlignment=Alignment.CenterVertically) {
            PhoneListButton("back","Back",{focusManager.clearFocus();onBack()})
            BasicTextField(query,::updateQuery,modifier=Modifier.weight(1f).focusRequester(requester)
                .semantics{contentDescription="Search contacts and call log"},
                textStyle=TextStyle(color=p.ink,fontSize=14.sp),cursorBrush=SolidColor(p.accent),singleLine=true,
                keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                keyboardActions=KeyboardActions(onSearch={focusManager.clearFocus()}),
                decorationBox={inner->Box(contentAlignment=Alignment.CenterStart) {
                    if(query.isBlank())Text("Search contacts & call log…",fontSize=13.sp,color=p.muted,maxLines=1,overflow=TextOverflow.Ellipsis)
                    inner()
                }})
            if(query.isNotEmpty())IconButton(onClick={updateQuery("");requester.requestFocus()},
                modifier=Modifier.size(38.dp).semantics{contentDescription="Clear search"}) { PhoneGlyph("close",p.muted,Modifier.size(19.dp)) }
            PhoneListButton("mic","Voice search",{focusManager.clearFocus();sheet="voice"})
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=5.dp).selectableGroup(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            listOf(SearchFilter.All to "All Results ($total)",SearchFilter.Contacts to "Contacts (${contacts.size})",
                SearchFilter.History to "Call History (${history.size})",SearchFilter.Messages to "Messages",SearchFilter.Notes to "Notes (${notes.size})")
                .forEach{(item,label)->PhoneListChip(label,item==filter,{updateFilter(item)})}
        }
        if(warning.isNotBlank())Text(warning,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(horizontal=14.dp,vertical=4.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f),state=resultsScroll,contentPadding=PaddingValues(horizontal=14.dp,vertical=13.dp),verticalArrangement=Arrangement.spacedBy(15.dp)) {
            if(query.isBlank()) item { SearchNotice("Search Phone","Search saved contacts, authorized recent calls and your local call notes.") }
            else {
                if((filter==SearchFilter.All || filter==SearchFilter.Contacts) && contacts.isNotEmpty()) item(key="contacts") {
                    SearchSection("CONTACTS MATCHING “${query.uppercase()}”") {
                        contacts.forEachIndexed{index,line->
                            if(index>0)HorizontalDivider(color=p.border,thickness=0.6.dp)
                            Row(Modifier.fillMaxWidth().clickable(role=Role.Button){focusManager.clearFocus();onContact(line)}
                                .padding(horizontal=13.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                PhoneListAvatar(line.name.take(1).uppercase(),known=true,favorite=line.number in favoriteNumbers,modifier=Modifier.size(29.dp))
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                    Text(line.name,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                                    Text(listOfNotNull(line.number,metadata[line.number]?.label?.takeIf{it.isNotBlank()},metadata[line.number]?.group?.takeIf{it.isNotBlank()}).joinToString(" · "),color=p.muted,fontSize=12.sp)
                                }
                                PhoneListButton("phone","Review number",{focusManager.clearFocus();onCall(line.number)},circle=true)
                                PhoneListButton("message","Open message composer",{focusManager.clearFocus();onMessage(line.number)},circle=true)
                            }
                        }
                    }
                }
                if((filter==SearchFilter.All||filter==SearchFilter.History) && history.isNotEmpty()) item(key="history") {
                    SearchSection("RECENT CALLS MATCHING “${query.uppercase()}”") {
                        history.forEachIndexed{index,row->
                            if(index>0)HorizontalDivider(color=p.border,thickness=0.6.dp)
                            val safe=DialRules.normalize(row.number)==row.number
                            Row(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                PhoneListAvatar(row.initials,known=row.contact,missed=row.missed,modifier=Modifier.size(29.dp))
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(1.dp)) {
                                    Text(localByNumber[row.number]?.name ?: row.title,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                                    PhoneListCallDetail(row,showGroup=true)
                                    if(row.carrier.isNotBlank())Text(row.carrier,color=p.muted,fontSize=11.5.sp)
                                }
                                PhoneListButton("info","Call history detail",{focusManager.clearFocus();onInfo(row)},enabled=safe)
                            }
                        }
                    }
                }
                if((filter==SearchFilter.All || filter==SearchFilter.Notes) && notes.isNotEmpty()) item(key="notes") {
                    SearchSection("ECOSYSTEM & CALL NOTES") {
                        notes.forEachIndexed{index,note->
                            if(index>0)HorizontalDivider(color=p.border,thickness=0.6.dp)
                            Row(Modifier.fillMaxWidth().clickable(role=Role.Button){
                                focusManager.clearFocus()
                                note.call?.let(onInfo) ?: note.line?.let(onContact)
                            }.padding(horizontal=13.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                                PhoneGlyph("note",p.muted,Modifier.size(20.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Note for ${note.title}",color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                                    Text(note.text,color=p.muted,fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                }
                                PhoneGlyph("chevron",p.muted,Modifier.size(16.dp))
                            }
                        }
                    }
                }
                if(filter==SearchFilter.Messages) item {SearchNotice("Message search unavailable","Grapsee Phone does not read message contents. Open the system message composer from a saved contact.")}
                else if(filter==SearchFilter.History && calls==null) item {SearchNotice("Call history unavailable","Enable authorized call history in Phone setup.")}
                else if(when(filter){SearchFilter.All->total==0;SearchFilter.Contacts->contacts.isEmpty();SearchFilter.History->history.isEmpty();SearchFilter.Notes->notes.isEmpty();SearchFilter.Messages->false}) item {
                    SearchNotice("No matching results","Try another name, number or note.")
                }
                if(filter==SearchFilter.All) item(key="directory") {
                    SearchSection("DIRECTORY") {
                        Row(Modifier.fillMaxWidth().clickable(role=Role.Button){focusManager.clearFocus();sheet="directory"}
                            .padding(13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                            PhoneGlyph("search",p.muted,Modifier.size(20.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Search directory",color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                                Text("Network directory unavailable",color=p.muted,fontSize=12.sp)
                            }
                            PhoneGlyph("chevron",p.muted,Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
    if(sheet.isNotEmpty()) PhoneSheet(onDismissRequest={sheet=""},title={Text(if(sheet=="voice")"Voice search" else "Directory search")},
        text={Text(if(sheet=="voice")"Voice search is unavailable. Type a name or number instead." else "No enterprise or network directory is connected. Nothing was sent outside this app.")},
        confirmButton={TextButton(onClick={sheet=""}){Text("Close")}})
}

@Composable private fun SearchSection(title:String,content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette()
    Column(verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text(title,color=p.muted,fontSize=11.5.sp,fontWeight=FontWeight.Medium,modifier=Modifier.semantics{heading()})
        PhoneListCard(content)
    }
}

@Composable private fun SearchNotice(title:String,description:String) {
    val p=phonePalette()
    PhoneListCard {
        Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(title,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
            Text(description,color=p.muted,fontSize=12.sp)
        }
    }
}
