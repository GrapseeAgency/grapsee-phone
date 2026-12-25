package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun PhoneBlockedNumbers(
    onBack:()->Unit,modifier:Modifier=Modifier,initialNumber:String="",saved:List<SavedLine> = emptyList(),settingsStyle:Boolean=false
){
    val p=phonePalette();val context=LocalContext.current
    val store=remember(context.applicationContext){PhoneBlockStore(context.applicationContext)}
    val scope=rememberCoroutineScope()
    var rows by remember{mutableStateOf<List<SystemBlockedNumber>>(emptyList())}
    var ready by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(true)}
    var query by remember{mutableStateOf("")}
    var searching by remember{mutableStateOf(false)}
    var draft by remember(initialNumber){mutableStateOf(initialNumber)}
    var panel by remember(initialNumber){mutableStateOf(if(initialNumber.isNotBlank())"add" else "")}
    var selected by remember{mutableStateOf<SystemBlockedNumber?>(null)}
    var notice by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle){mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))}
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,_->foreground=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)}
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer)}
    }
    suspend fun reload(){
        if(!ready)loading=true
        val result=withContext(Dispatchers.IO){runCatching{store.read()}}
        result.onSuccess{
            rows=it
            if(!ready)notice=""
            ready=true
            // Do not allow a previously selected provider row to be removed if it
            // has since changed or disappeared outside Grapsee.
            if(panel=="remove"&&selected?.let { row -> row !in it } != false){selected=null;panel="";notice="The blocklist entry changed. Review the updated list."}
        }.onFailure{
            rows=emptyList();ready=false;selected=null
            if(panel in setOf("add","confirm","remove")){panel="";draft=""}
            notice="System blocklist is unavailable. Select Grapsee as your default phone app and ensure this Android user supports number blocking."
        }
        loading=false
    }
    // Reconcile external edits and access revocation only while this page is visible.
    LaunchedEffect(store,foreground,busy){
        if(!foreground){rows=emptyList();ready=false;selected=null;panel="";draft="";return@LaunchedEffect}
        if(busy)return@LaunchedEffect
        reload()
        while(true){delay(2000);reload()}
    }
    fun openAdd(){if(ready){draft="";panel="add"}else panel="help"}
    val workflowPage=panel in setOf("add","help")
    val reviewingAdd=panel=="confirm"
    val parentScroll=rememberScrollState()
    if(!workflowPage&&!reviewingAdd){
    if(settingsStyle)BlockedSettingsSurface(
        rows,ready,loading,saved,query,searching,notice,
        onBack,{openAdd()},{panel="options"},{query=it.take(100)},{searching=false;query=""},
        {row->selected=row;panel="remove"},modifier,parentScroll
    ) else Column(modifier.fillMaxSize().background(p.page)){
        SafetyHeader("Blocked Numbers",onBack,"plus",{openAdd()},{panel="help"})
        Column(Modifier.weight(1f).verticalScroll(parentScroll).padding(horizontal=15.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(0.dp)){
            SafetyCard {
                Column(Modifier.padding(horizontal=14.dp,vertical=14.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    val pill=RoundedCornerShape(18.dp)
                    Row(Modifier.fillMaxWidth().heightIn(min=32.dp).clip(pill).border(0.9.dp,p.accent,pill).clickable{openAdd()}.padding(vertical=6.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                        PhoneGlyph("plus",p.accent,Modifier.size(13.dp));Spacer(Modifier.width(6.dp));Text("Add a Number",fontSize=12.sp,color=p.accent,fontWeight=FontWeight.Medium)
                    }
                    Text("Add number or saved contact to blocklist",Modifier.fillMaxWidth().padding(top=5.dp,bottom=14.dp),fontSize=10.5.sp,color=p.muted,textAlign=TextAlign.Center)
                    SafetyDivider()
                    Spacer(Modifier.height(10.dp))
                    val searchShape=RoundedCornerShape(8.dp)
                    Row(Modifier.fillMaxWidth().heightIn(min=33.dp).clip(searchShape).background(p.page).border(0.65.dp,p.border,searchShape).padding(horizontal=12.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                        SafetyGlyph("search",p.muted,Modifier.size(14.dp));Spacer(Modifier.width(7.dp))
                        BasicTextField(query,{query=it.take(100)},modifier=Modifier.weight(1f),singleLine=true,
                            cursorBrush=SolidColor(p.accent),textStyle=TextStyle(fontSize=12.sp,color=p.ink),
                            decorationBox={inner->Box{if(query.isBlank())Text("Search blocked list…",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted);inner()}})
                    }
                }
            }
            SafetySection("GLOBAL BLOCKING RULES")
            SafetyCard{
                SafetyUnavailable("Block Unknown Callers","Automatic blocking is unavailable in this app.")
                SafetyDivider();SafetyUnavailable("Block Identified Spam & Fraud","No verified spam database or automatic blocking.")
                SafetyDivider();SafetyUnavailable("Block Private / Hidden Numbers","System-only rule; no automatic screening.")
            }
            SafetySection("INDIVIDUALLY BLOCKED"+if(ready)" (${rows.size} NUMBERS)" else "")
            SafetyCard{
                if(loading)Text("Checking Android blocklist…",Modifier.padding(16.dp),color=p.muted)
                else if(!ready)Text("System blocklist unavailable",Modifier.padding(16.dp),color=p.muted)
                else {
                    val filtered=rows.filter{r->r.number.contains(query,true)||saved.any{it.number==r.normalized&&it.name.contains(query,true)}}
                    if(filtered.isEmpty())Text(if(query.isBlank())"No individually blocked numbers" else "No matching blocked numbers",Modifier.padding(16.dp),color=p.muted)
                    filtered.forEachIndexed{i,r->
                        if(i>0)SafetyDivider()
                        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            SafetyGlyph("warningCircle",p.muted,Modifier.size(19.dp))
                            Column(Modifier.weight(1f)){
                                val name=saved.firstOrNull{it.number==r.normalized}?.name
                                Text(name?:r.number,fontSize=12.5.sp,lineHeight=16.sp,color=p.ink,fontWeight=FontWeight.Medium)
                                Text(if(name!=null)r.number else "Android system blocklist",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
                            }
                            SafetySmallButton("Unblock",{selected=r;panel="remove"})
                        }
                    }
                }
            }
            if(notice.isNotBlank())Text(notice,color=p.muted,fontSize=12.sp)
        }
        Box(Modifier.padding(horizontal=15.dp)){SafetyCard{Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            PhoneGlyph("check",p.muted,Modifier.size(13.dp))
            Text("Android manages number blocking for calls and messages. Emergency protection stays under system control.",Modifier.weight(1f),fontSize=10.sp,lineHeight=13.sp,color=p.ink)
        }}}
    }
    }
    if(reviewingAdd) PhoneWorkflowSurface(fullPage=true,modifier=modifier,onDismissRequest={if(!busy)panel="add"},
        title={Text("Add a blocked number")},text={Text("Review the exact number: "+(BlockNumberRules.normalized(draft)?:""))},
        confirmButton={TextButton(enabled=false,onClick={}){Text("Review")}})
    if(panel.isNotBlank())PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,
        onDismissRequest={if(!busy)panel=if(panel=="confirm")"add" else ""},title={Text(when(panel){"add"->"Add a blocked number";"confirm"->"Block this number?";"remove"->"Unblock number?";"options"->"Blocked numbers";else->"About blocking"})},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            when(panel){
                "add"->{PhoneTactileField(draft,{draft=it.take(80)},"Phone number","Enter exact number",enabled=!busy)
                    saved.filter{it.name.contains(draft,true)||it.number.contains(draft,true)}.take(6).forEach{line->TextButton(onClick={draft=line.number}){Text(line.name+" · "+line.number)}}
                    Text("Only an explicitly confirmed number is added to Android's blocklist.")
                    if(BlockNumberRules.normalized(draft)==null&&draft.isNotBlank())Text("Enter a valid ordinary phone number.",color=p.danger)
                }
                "confirm"->Text("Block "+(BlockNumberRules.normalized(draft)?:"this number")+" in Android? Calls and messages may be affected. Emergency numbers are excluded.")
                "remove"->Text("Remove "+(selected?.number?:"this number")+" from Android's blocklist?")
                "options"->{
                    TextButton(onClick={searching=true;panel=""}){Text("Search blocked list")}
                    TextButton(onClick={panel="help"}){Text("About blocking")}
                }
                else->Text("Only the default Phone app can manage Android's supported blocklist for this user. Automatic spam, private and unknown-caller rules are not implemented. No emergency handling is changed.")
            }
        }},
        confirmButton={TextButton(enabled=!busy&&when(panel){
            "add","confirm"->ready&&BlockNumberRules.normalized(draft)!=null
            "remove"->ready&&selected?.let { it in rows }==true
            else->true
        },onClick={
            when(panel){
                "add"->panel="confirm"
                "confirm","remove"->{val adding=panel=="confirm";val n=draft;val row=selected;busy=true
                    scope.launch{
                        val result=withContext(Dispatchers.IO){runCatching{if(adding)store.add(n)else row?.let{store.remove(it)}==true}.getOrDefault(false)}
                        busy=false;panel="";notice=if(result)"Android blocklist updated." else "No change confirmed. Check role, number and system availability."
                    }
                }
                else->panel=""
            }
        }){Text(when(panel){"add"->"Review";"confirm"->"Block";"remove"->"Unblock";else->"Close"})}},
        dismissButton={if(panel!="help")TextButton(enabled=!busy,onClick={panel=if(panel=="confirm")"add" else ""}){Text("Cancel")}}
    )
}

/** Settings entry point has its own reference layout; the Home list above retains its actions. */
@Composable private fun BlockedSettingsSurface(
    rows:List<SystemBlockedNumber>,ready:Boolean,loading:Boolean,saved:List<SavedLine>,
    query:String,searching:Boolean,notice:String,
    onBack:()->Unit,onAdd:()->Unit,onMore:()->Unit,onQuery:(String)->Unit,onCloseSearch:()->Unit,
    onRemove:(SystemBlockedNumber)->Unit,modifier:Modifier,scrollState:ScrollState
){
    val p=phonePalette()
    Column(modifier.fillMaxSize().background(p.page)){
        Row(Modifier.fillMaxWidth().heightIn(min=69.dp).padding(start=2.dp,end=2.dp,top=5.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack,modifier=Modifier.size(48.dp).semantics{contentDescription="Back"}){PhoneGlyph("back",p.muted,Modifier.size(22.dp))}
            Text("Blocked Numbers",Modifier.weight(1f),fontSize=17.5.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold,color=p.ink)
            IconButton(onClick=onAdd,modifier=Modifier.size(44.dp).semantics{contentDescription="Add number"}){SafetyGlyph("circlePlus",p.muted,Modifier.size(22.dp))}
            IconButton(onClick=onMore,modifier=Modifier.size(40.dp).semantics{contentDescription="More options"}){PhoneGlyph("overflow",p.muted,Modifier.size(20.dp))}
        }
        NetworkBody(Modifier.weight(1f),scrollState){
            NetworkSection("GLOBAL BLOCKING RULES",top=2)
            NetworkCard{
                BlockedSettingRule("Unknown Callers","Automatic blocking of unidentified callers is unavailable.")
                NetworkDivider()
                BlockedSettingRule("Block Messages Too","Android may also block messages from numbers on its system blocklist. No SMS filtering control here.")
            }
            NetworkSection("BLOCKED LIST"+if(ready&&!loading)" (${rows.size})" else "")
            if(searching){
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(p.card).border(0.7.dp,p.border,RoundedCornerShape(9.dp)).padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                    SafetyGlyph("search",p.muted,Modifier.size(16.dp));Spacer(Modifier.width(8.dp))
                    BasicTextField(query,onQuery,modifier=Modifier.weight(1f),singleLine=true,cursorBrush=SolidColor(p.accent),textStyle=TextStyle(fontSize=12.sp,color=p.ink),decorationBox={inner->Box{if(query.isBlank())Text("Search blocked list…",fontSize=11.sp,color=p.muted);inner()}})
                    TextButton(onClick=onCloseSearch){Text("Close",fontSize=11.sp)}
                }
                Spacer(Modifier.height(7.dp))
            }
            NetworkCard{
                if(loading)Text("Checking Android blocklist…",Modifier.padding(15.dp),fontSize=12.sp,color=p.muted)
                else if(!ready)Text("System blocklist unavailable",Modifier.padding(15.dp),fontSize=12.sp,color=p.muted)
                else{
                    val filtered=rows.filter{r->r.number.contains(query,true)||saved.any{it.number==r.normalized&&it.name.contains(query,true)}}
                    if(filtered.isEmpty())Text(if(query.isBlank())"No blocked numbers" else "No matching blocked numbers",Modifier.padding(15.dp),fontSize=12.sp,color=p.muted)
                    filtered.forEachIndexed{i,row->
                        if(i>0)NetworkDivider()
                        val name=saved.firstOrNull{it.number==row.normalized}?.name?.takeIf{it.isNotBlank()}
                        Row(Modifier.fillMaxWidth().heightIn(min=55.dp).padding(horizontal=15.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
                            Box(Modifier.size(30.dp),contentAlignment=Alignment.Center){
                                Box(Modifier.fillMaxSize().clip(CircleShape).background(p.chip),contentAlignment=Alignment.Center){
                                    if(name!=null)Text(name.trim().split(Regex("\\s+")).filter{it.isNotBlank()}.take(2).mapNotNull{it.firstOrNull()?.uppercase()}.joinToString(""),fontSize=12.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium,color=p.muted)
                                    else SafetyGlyph("blocked",p.muted,Modifier.size(19.dp))
                                }
                                Box(Modifier.align(Alignment.BottomEnd).offset(x=2.dp,y=1.dp).size(12.dp).clip(CircleShape).background(p.card),contentAlignment=Alignment.Center){SafetyGlyph("blocked",p.muted,Modifier.size(10.dp))}
                            }
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                                Text(name?:row.number,fontSize=12.5.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium,color=p.ink)
                                Text(if(name!=null)row.number+" · Android blocklist" else "Android system blocklist",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
                            }
                            Box(Modifier.heightIn(min=40.dp).clickable{onRemove(row)},contentAlignment=Alignment.Center){
                                Box(Modifier.border(0.75.dp,p.border,RoundedCornerShape(6.dp)).padding(horizontal=9.dp,vertical=5.dp)){
                                    Text("Unblock",fontSize=10.5.sp,lineHeight=13.sp,fontWeight=FontWeight.Medium,color=p.accent)
                                }
                            }
                        }
                    }
                }
            }
            if(notice.isNotBlank())Text(notice,Modifier.padding(8.dp),fontSize=11.sp,lineHeight=14.sp,color=p.muted)
            Spacer(Modifier.weight(1f))
            NetworkFooter("Local-only privacy · Android stores and manages this blocklist. Calls and messages may be affected. Grapsee does not sync this list or control emergency routing.")
        }
    }
}

@Composable private fun BlockedSettingRule(title:String,detail:String){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=55.dp).padding(horizontal=15.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,fontSize=12.5.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium,color=p.ink)
            Text(detail,fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
        }
        PhoneCapabilityStatus("Unavailable")
    }
}

@Composable internal fun PhoneCallerSafety(
    onBack:()->Unit,onOpenBlocked:(String)->Unit,modifier:Modifier=Modifier,history:List<DisplayCall>?=null,initialReport:String=""
){
    val p=phonePalette();val context=LocalContext.current;val scope=rememberCoroutineScope()
    val store=remember(context.applicationContext){LocalSpamFlags(context.applicationContext)}
    var flags by remember{mutableStateOf<Map<String,Long>>(emptyMap())}
    var loaded by remember{mutableStateOf(false)}
    var draft by remember(initialReport){mutableStateOf(initialReport)}
    var panel by remember(initialReport){mutableStateOf(if(initialReport.isNotBlank())"report" else "")}
    var notice by remember{mutableStateOf("")}
    var chosen by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    LaunchedEffect(store){withContext(Dispatchers.IO){runCatching{store.read()}}.onSuccess{flags=it;loaded=true}.onFailure{notice="Local flags unavailable."}}
    val realFlags=history.orEmpty().filter{it.spam&&DialRules.normalize(it.number)==it.number}.map{it.number}.distinct()
    val numbers=(flags.keys.sortedByDescending{flags[it]}+realFlags).distinct()
    val workflowPage=panel in setOf("report","info")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        SafetyHeader("Caller ID & Spam",onBack,"shield",{onOpenBlocked("")},{panel="info"})
        Column(Modifier.weight(1f).verticalScroll(parentScroll).padding(horizontal=15.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(0.dp)){
            SafetyCard{
                Row(Modifier.fillMaxWidth().heightIn(min=89.dp).padding(14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                    SafetyGlyph("shield",Color(0xFF548A95),Modifier.size(27.dp))
                    Column(Modifier.weight(1f)){
                        Text("Spam Protection",fontSize=14.sp,lineHeight=18.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        Text("Manual local flags only · No verified spam database",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
                    }
                    SafetySmallButton("Details",{panel="info"})
                }
            }
            SafetySection("CALLER IDENTIFICATION")
            SafetyCard{
                SafetyUnavailable("See Caller & Spam ID","Real-time reputation lookup unavailable.")
                SafetyDivider();SafetyUnavailable("Show Verified Business Badges","No business verification service.")
                SafetyDivider();SafetyUnavailable("Grapsee Directory Match","No directory or account connection.")
            }
            SafetySection("SPAM FILTERING ACTIONS")
            SafetyCard{
                SafetyUnavailable("Flag suspected spam calls","Use the manual flags below; local warning display is configured separately.",radio=true)
                SafetyDivider();SafetyUnavailable("Silently decline suspected spam","Automatic screening unavailable.",radio=true)
                SafetyDivider();SafetyUnavailable("Filter Spam Messages","No SMS access or message filtering.")
            }
            SafetySection("RECENTLY FLAGGED SPAM CALLS")
            SafetyCard{
                if(numbers.isEmpty())Text(if(loaded)"No locally flagged numbers or available provider flags" else "Loading local flags…",Modifier.padding(16.dp),color=p.muted)
                numbers.forEachIndexed{i,n->
                    if(i>0)SafetyDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min=49.dp).padding(horizontal=14.dp,vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                        SafetyGlyph("warningTriangle",p.danger,Modifier.size(19.dp))
                        Column(Modifier.weight(1f)){
                            Text(n,fontSize=12.5.sp,lineHeight=16.sp,color=p.ink,fontWeight=FontWeight.Medium)
                            Text(if(n in flags)"Marked by you · Local only" else "Flag supplied by available call history",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
                            if(n in flags)TextButton(onClick={chosen=n;panel="remove"},contentPadding=PaddingValues(0.dp)){Text("Remove flag",fontSize=11.sp)}
                        }
                        SafetySmallButton("Block",{onOpenBlocked(n)})
                    }
                }
            }
            OutlinedButton(onClick={draft="";panel="report"},enabled=loaded,modifier=Modifier.padding(top=11.dp),shape=RoundedCornerShape(8.dp),contentPadding=PaddingValues(horizontal=10.dp,vertical=3.dp)){PhoneGlyph("spam",p.muted,Modifier.size(16.dp));Spacer(Modifier.width(7.dp));Text("Mark a spam number locally")}
            if(notice.isNotBlank())Text(notice,fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
            Row(Modifier.padding(top=7.dp,bottom=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){PhoneGlyph("check",p.muted,Modifier.size(15.dp));Text("Privacy: Your manual flags stay local on this device. No reports, numbers, contacts or messages are transmitted.",Modifier.weight(1f),fontSize=10.sp,lineHeight=13.sp,color=p.muted)}
        }
    }
    if(panel.isNotBlank())PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={if(!busy)panel=""},title={Text(when(panel){"report"->"Mark a number locally";"remove"->"Remove local flag?";else->"About Caller ID & Spam"})},
        text={Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
            when(panel){
                "report"->{PhoneTactileField(draft,{draft=it.take(80)},"Number","Enter exact number",enabled=!busy);Text("This is your own unverified local label. No external report is sent and the number will not be blocked automatically.")}
                "remove"->Text("Remove your local flag for "+chosen+"?")
                else->Text("No automated spam lookup, caller identity database, directory, SMS filtering or automatic call decline is connected. You can manage your own local flags and explicitly review Android number blocking.")
            }
        }},confirmButton={TextButton(enabled=!busy&&(panel!="report"||loaded&&BlockNumberRules.normalized(draft)!=null),onClick={
            if(panel=="info"){panel="";return@TextButton}
            val adding=panel=="report";val number=if(adding)draft else chosen;busy=true
            scope.launch{
                val updated=withContext(Dispatchers.IO){runCatching{if(adding)check(store.mark(number))else check(store.remove(number));store.read()}}
                updated.onSuccess{flags=it;notice=if(adding)"Local flag saved. No report sent." else "Local flag removed."}.onFailure{notice="Unable to update local flags."}
                busy=false;panel=""
            }
        }){Text(if(panel=="report")"Save local flag" else if(panel=="remove")"Remove" else "Close")}},dismissButton={if(panel!="info")TextButton(enabled=!busy,onClick={panel=""}){Text("Cancel")}})
}

@Composable private fun SafetyHeader(title:String,back:()->Unit,actionIcon:String,action:()->Unit,more:()->Unit){
    val p=phonePalette();Row(Modifier.fillMaxWidth().heightIn(min=57.dp).padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=back,modifier=Modifier.semantics{contentDescription="Back"}){PhoneGlyph("back",p.muted)}
        Text(title,Modifier.weight(1f).padding(start=2.dp),fontSize=17.sp,fontWeight=FontWeight.Medium,color=p.ink)
        IconButton(onClick=action,modifier=Modifier.semantics{contentDescription=if(actionIcon=="plus")"Add number" else "Blocked numbers"}){SafetyGlyph(actionIcon,p.muted,Modifier.size(20.dp))}
        IconButton(onClick=more,modifier=Modifier.semantics{contentDescription="More options"}){PhoneGlyph("overflow",p.muted)}
    }
}
@Composable private fun SafetyCard(content:@Composable ColumnScope.()->Unit){val p=phonePalette();val shape=RoundedCornerShape(11.dp);Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)}
@Composable private fun SafetySection(text:String){Text(text,Modifier.padding(start=14.dp,top=16.dp,bottom=8.dp),fontSize=10.5.sp,fontWeight=FontWeight.Medium,color=phonePalette().muted)}
@Composable private fun SafetyDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)}
@Composable private fun SafetyUnavailable(title:String,detail:String,radio:Boolean=false){
    val p=phonePalette();Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Column(Modifier.weight(1f)){
            Text(title,fontSize=12.5.sp,lineHeight=16.sp,color=p.ink,fontWeight=FontWeight.Medium)
            Text(detail,fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
        }
        PhoneCapabilityStatus("Unavailable")
    }
}
@Composable private fun SafetySmallButton(text:String,action:()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(7.dp)
    Box(Modifier.heightIn(min=23.dp).clip(shape).border(0.65.dp,p.border,shape).clickable(onClick=action).padding(horizontal=9.dp,vertical=4.dp),contentAlignment=Alignment.Center){Text(text,fontSize=10.5.sp,lineHeight=13.sp,color=p.ink)}
}
@Composable private fun SafetyGlyph(name:String,color:Color,modifier:Modifier){
    if(name !in listOf("shield","warningCircle","warningTriangle","search","circlePlus","blocked")){PhoneGlyph(name,color,modifier);return}
    Canvas(modifier){scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
        fun line(x:Float,y:Float,xx:Float,yy:Float)=drawLine(color,Offset(x,y),Offset(xx,yy),1.8f)
        when(name){
            "circlePlus"->{drawCircle(color,10f,Offset(12f,12f),style=Stroke(1.8f));line(12f,6f,12f,18f);line(6f,12f,18f,12f)}
            "blocked"->{drawCircle(color,9.5f,Offset(12f,12f),style=Stroke(1.8f));line(5.3f,5.3f,18.7f,18.7f)}
            "search"->{drawCircle(color,6.2f,Offset(10f,10f),style=Stroke(1.8f));line(14f,14f,21f,21f)}
            "warningCircle"->{drawCircle(color,10f,Offset(12f,12f),style=Stroke(1.9f));line(12f,6f,12f,13f);drawCircle(color,1f,Offset(12f,17f))}
            "warningTriangle"->{drawPath(Path().apply{moveTo(12f,2f);lineTo(22f,21f);lineTo(2f,21f);close()},color,style=Stroke(1.8f));line(12f,8f,12f,14f);drawCircle(color,1f,Offset(12f,17.5f))}
            "shield"->{drawPath(Path().apply{moveTo(12f,2f);lineTo(21f,6f);lineTo(21f,12f);cubicTo(20f,18f,16f,21f,12f,23f);cubicTo(8f,21f,4f,18f,3f,12f);lineTo(3f,6f);close()},color,style=Stroke(1.8f));line(7f,12f,10f,15f);line(10f,15f,17f,8f)}
        }
    }}
}
