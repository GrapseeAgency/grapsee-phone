package com.grapsee.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun PhoneBlockedNumbers(
    onBack:()->Unit,modifier:Modifier=Modifier,initialNumber:String="",saved:List<SavedLine> = emptyList()
){
    val p=phonePalette();val context=LocalContext.current
    val store=remember(context.applicationContext){PhoneBlockStore(context.applicationContext)}
    val scope=rememberCoroutineScope()
    var rows by remember{mutableStateOf<List<SystemBlockedNumber>>(emptyList())}
    var ready by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(true)}
    var query by remember{mutableStateOf("")}
    var draft by remember(initialNumber){mutableStateOf(initialNumber)}
    var panel by remember(initialNumber){mutableStateOf(if(initialNumber.isNotBlank())"add" else "")}
    var selected by remember{mutableStateOf<SystemBlockedNumber?>(null)}
    var notice by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    suspend fun reload(){
        loading=true
        val result=withContext(Dispatchers.IO){runCatching{store.read()}}
        result.onSuccess{rows=it;ready=true}.onFailure{rows=emptyList();ready=false;notice="System blocklist is unavailable. Select Grapsee as your default phone app and ensure this Android user supports number blocking."}
        loading=false
    }
    LaunchedEffect(store){reload();while(true){delay(2000);val available=withContext(Dispatchers.IO){store.available()};if(ready&&!available){ready=false;rows=emptyList();panel="";notice="System blocklist access was removed."}else if(!ready&&available&&!busy)reload()}}
    fun openAdd(){if(ready){draft="";panel="add"}else panel="help"}
    Column(modifier.fillMaxSize().background(p.page)){
        SafetyHeader("Blocked Numbers",onBack,"plus",{openAdd()},{panel="help"})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            SafetyCard {
                Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    OutlinedButton(onClick={openAdd()},modifier=Modifier.fillMaxWidth()){
                        PhoneGlyph("plus",p.accent,Modifier.size(18.dp));Spacer(Modifier.width(7.dp));Text("Add a Number",color=p.accent)
                    }
                    Text("Add number or saved contact to blocklist",Modifier.fillMaxWidth(),fontSize=12.sp,color=p.muted)
                    SafetyDivider()
                    OutlinedTextField(query,{query=it.take(100)},modifier=Modifier.fillMaxWidth(),singleLine=true,
                        placeholder={Text("Search blocked list…",fontSize=13.sp)},leadingIcon={PhoneGlyph("search",p.muted,Modifier.size(18.dp))},shape=RoundedCornerShape(10.dp))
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
                        Row(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            PhoneGlyph("block",p.muted,Modifier.size(23.dp))
                            Column(Modifier.weight(1f)){
                                val name=saved.firstOrNull{it.number==r.normalized}?.name
                                Text(name?:r.number,fontSize=14.sp,color=p.ink,fontWeight=FontWeight.Medium)
                                Text(if(name!=null)r.number else "Android system blocklist",fontSize=12.sp,color=p.muted)
                            }
                            SafetySmallButton("Unblock",{selected=r;panel="remove"})
                        }
                    }
                }
            }
            if(notice.isNotBlank())Text(notice,color=p.muted,fontSize=12.sp)
            SafetyCard{Text("Android manages blocking for the selected number; this can affect both calls and messages. Emergency protection remains under system control. No spam-message access is requested.",Modifier.padding(12.dp),fontSize=12.sp,color=p.muted)}
        }
    }
    if(panel.isNotBlank())PhoneSheet(
        onDismissRequest={if(!busy)panel=""},title={Text(when(panel){"add"->"Add a blocked number";"confirm"->"Block this number?";"remove"->"Unblock number?";else->"About blocking"})},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            when(panel){
                "add"->{OutlinedTextField(draft,{draft=it.take(80)},singleLine=true,label={Text("Phone number")},enabled=!busy)
                    saved.filter{it.name.contains(draft,true)||it.number.contains(draft,true)}.take(6).forEach{line->TextButton(onClick={draft=line.number}){Text(line.name+" · "+line.number)}}
                    Text("Only an explicitly confirmed number is added to Android's blocklist.")
                    if(BlockNumberRules.normalized(draft)==null&&draft.isNotBlank())Text("Enter a valid ordinary phone number.",color=p.danger)
                }
                "confirm"->Text("Block "+(BlockNumberRules.normalized(draft)?:"this number")+" in Android? Calls and messages may be affected. Emergency numbers are excluded.")
                "remove"->Text("Remove "+(selected?.number?:"this number")+" from Android's blocklist?")
                else->Text("Only the default Phone app can manage Android's supported blocklist for this user. Automatic spam, private and unknown-caller rules are not implemented. No emergency handling is changed.")
            }
        }},
        confirmButton={TextButton(enabled=!busy&&(panel!="add"||ready&&BlockNumberRules.normalized(draft)!=null),onClick={
            when(panel){
                "add"->panel="confirm"
                "confirm","remove"->{val adding=panel=="confirm";val n=draft;val row=selected;busy=true
                    scope.launch{
                        val result=withContext(Dispatchers.IO){runCatching{if(adding)store.add(n)else row?.let{store.remove(it)}==true}.getOrDefault(false)}
                        busy=false;panel="";notice=if(result)"Android blocklist updated." else "No change confirmed. Check role, number and system availability."
                        reload()
                    }
                }
                else->panel=""
            }
        }){Text(when(panel){"add"->"Review";"confirm"->"Block";"remove"->"Unblock";else->"Close"})}},
        dismissButton={if(panel!="help")TextButton(enabled=!busy,onClick={panel=""}){Text("Cancel")}}
    )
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
    Column(modifier.fillMaxSize().background(p.page)){
        SafetyHeader("Caller ID & Spam",onBack,"block",{onOpenBlocked("")},{panel="info"})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            SafetyCard{
                Row(Modifier.padding(15.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                    PhoneGlyph("block",p.muted,Modifier.size(30.dp))
                    Column(Modifier.weight(1f)){
                        Text("Spam Protection",fontSize=16.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        Text("Manual local flags only · No verified spam database",fontSize=12.sp,color=p.muted)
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
                SafetyUnavailable("Flag suspected spam calls","Manually mark a number below; no automatic warning service.")
                SafetyDivider();SafetyUnavailable("Silently decline suspected spam","Automatic screening unavailable.")
                SafetyDivider();SafetyUnavailable("Filter Spam Messages","No SMS access or message filtering.")
            }
            SafetySection("RECENTLY FLAGGED SPAM CALLS")
            SafetyCard{
                if(numbers.isEmpty())Text(if(loaded)"No locally flagged numbers or available provider flags" else "Loading local flags…",Modifier.padding(16.dp),color=p.muted)
                numbers.forEachIndexed{i,n->
                    if(i>0)SafetyDivider()
                    Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                        PhoneGlyph("spam",p.danger,Modifier.size(24.dp))
                        Column(Modifier.weight(1f)){
                            Text(n,fontSize=14.sp,color=p.ink,fontWeight=FontWeight.Medium)
                            Text(if(n in flags)"Marked by you · Local only" else "Flag supplied by available call history",fontSize=12.sp,color=p.muted)
                            if(n in flags)TextButton(onClick={chosen=n;panel="remove"},contentPadding=PaddingValues(0.dp)){Text("Remove flag",fontSize=11.sp)}
                        }
                        SafetySmallButton("Block",{onOpenBlocked(n)})
                    }
                }
            }
            OutlinedButton(onClick={draft="";panel="report"},enabled=loaded){PhoneGlyph("spam",p.muted,Modifier.size(16.dp));Spacer(Modifier.width(7.dp));Text("Mark a spam number locally")}
            if(notice.isNotBlank())Text(notice,fontSize=12.sp,color=p.muted)
            Text("Privacy: Your manual flags stay local on this device. No reports, numbers, contacts or messages are transmitted.",fontSize=12.sp,color=p.muted)
        }
    }
    if(panel.isNotBlank())PhoneSheet(onDismissRequest={if(!busy)panel=""},title={Text(when(panel){"report"->"Mark a number locally";"remove"->"Remove local flag?";else->"About Caller ID & Spam"})},
        text={Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
            when(panel){
                "report"->{OutlinedTextField(draft,{draft=it.take(80)},singleLine=true,label={Text("Number")},enabled=!busy);Text("This is your own unverified local label. No external report is sent and the number will not be blocked automatically.")}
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
    val p=phonePalette();Row(Modifier.fillMaxWidth().heightIn(min=57.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=back,modifier=Modifier.semantics{contentDescription="Back"}){PhoneGlyph("back",p.muted)}
        Text(title,Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.Medium,color=p.ink)
        IconButton(onClick=action,modifier=Modifier.semantics{contentDescription=if(actionIcon=="plus")"Add number" else "Blocked numbers"}){PhoneGlyph(actionIcon,p.muted)}
        IconButton(onClick=more,modifier=Modifier.semantics{contentDescription="More options"}){PhoneGlyph("overflow",p.muted)}
    }
}
@Composable private fun SafetyCard(content:@Composable ColumnScope.()->Unit){val p=phonePalette();val shape=RoundedCornerShape(13.dp);Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)}
@Composable private fun SafetySection(text:String){Text(text,Modifier.padding(start=14.dp),fontSize=11.5.sp,fontWeight=FontWeight.Medium,color=phonePalette().muted)}
@Composable private fun SafetyDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)}
@Composable private fun SafetyUnavailable(title:String,detail:String){
    val p=phonePalette();Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Column(Modifier.weight(1f)){Text(title,fontSize=14.sp,color=p.ink,fontWeight=FontWeight.Medium);Text(detail,fontSize=12.sp,color=p.muted)}
        Switch(checked=false,onCheckedChange=null,enabled=false,modifier=Modifier.semantics{contentDescription="$title unavailable"})
    }
}
@Composable private fun SafetySmallButton(text:String,action:()->Unit){val p=phonePalette();OutlinedButton(onClick=action,contentPadding=PaddingValues(horizontal=10.dp,vertical=2.dp),shape=RoundedCornerShape(8.dp),modifier=Modifier.heightIn(min=35.dp)){Text(text,fontSize=12.sp,color=p.ink)}}
