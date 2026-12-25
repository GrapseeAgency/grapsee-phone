package com.grapsee.phone

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** User-owned labels only: no reputation service, automatic blocking or network traffic. */
internal class LocalSpamWarnings(context:Context){
    private val prefs=context.getSharedPreferences("phone-local-spam-warning",Context.MODE_PRIVATE)
    private val flags=LocalSpamFlags(context.applicationContext)
    fun isEnabled():Boolean=prefs.getBoolean("enabled",true)
    fun setEnabled(enabled:Boolean):Boolean=prefs.edit().putBoolean("enabled",enabled).commit()
    fun shouldWarn(number:String):Boolean=runCatching{
        isEnabled()&&DialRules.normalize(number)?.let{it in flags.read()}==true
    }.getOrDefault(false)
}
internal data class LocalSpamScan(val reviewed:Int,val matched:Int,val numbers:List<String>)
internal fun scanLocalSpam(history:List<DisplayCall>,flags:Set<String>,now:Long):LocalSpamScan{
    val start=now-30L*24*60*60*1000
    val recent=history.mapNotNull{call->
        if(call.timestampMillis in start..now)DialRules.normalize(call.number) else null
    }
    val matches=recent.filter{it in flags}
    return LocalSpamScan(recent.size,matches.size,matches.distinct())
}
@Composable internal fun PhoneSpamSettings(
    onBack:()->Unit,onOpenBlocked:()->Unit,onOpenManualFlags:()->Unit,history:List<DisplayCall>?,modifier:Modifier=Modifier
){
    val p=phonePalette();val context=LocalContext.current;val scope=rememberCoroutineScope()
    val store=remember(context.applicationContext){LocalSpamWarnings(context.applicationContext)}
    val flagStore=remember(context.applicationContext){LocalSpamFlags(context.applicationContext)}
    var enabled by remember{mutableStateOf(false)}
    var ready by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var count by remember{mutableStateOf<Int?>(null)}
    var scan by remember(history){mutableStateOf<LocalSpamScan?>(null)}
    var info by remember{mutableStateOf("")}
    var notice by remember{mutableStateOf("")}
    LaunchedEffect(store){
        val value=withContext(Dispatchers.IO){runCatching{store.isEnabled() to flagStore.read().size}}
        value.onSuccess{enabled=it.first;count=it.second;ready=true}.onFailure{notice="Local spam preferences unavailable."}
    }
    fun toggle(value:Boolean){
        if(!ready||busy)return
        busy=true
        scope.launch {
            val saved=withContext(Dispatchers.IO){runCatching{store.setEnabled(value)}.getOrDefault(false)}
            if(saved){enabled=value;notice=""}else notice="Could not save local warning preference."
            busy=false
        }
    }
    fun runScan(){
        val snapshot=history?:return
        if(busy)return
        busy=true
        scope.launch{
            val result=withContext(Dispatchers.IO){runCatching{scanLocalSpam(snapshot,flagStore.read().keys,System.currentTimeMillis())}}
            // A changed or revoked history creates a fresh scan state; old results are not displayed.
            result.onSuccess{scan=it}.onFailure{notice="Could not scan local call history."}
            busy=false
        }
    }
    val parentScroll=rememberScrollState()
    if(info.isBlank())Column(modifier.fillMaxSize().background(p.page)){
        NetworkHeader("Caller ID & Spam",onBack,{info="About Caller ID & Spam"},actionIcon="shield")
        NetworkBody(Modifier.weight(1f),parentScroll){
            NetworkSection("PROTECTION & IDENTIFICATION",top=2)
            NetworkCard{
                NetworkManaged("Caller ID & Spam Protection","No verified caller reputation or identity database.",value="Unavailable",toggle=true,action={info="Caller ID & Spam Protection"})
                NetworkDivider()
                Row(Modifier.fillMaxWidth().heightIn(min=49.dp).padding(horizontal=15.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    Column(Modifier.weight(1f)){
                        Text("Warn About Suspected Spam",fontSize=12.5.sp,lineHeight=15.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        Text("Show an in-app warning for numbers you personally flagged.",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
                    }
                    if(ready)NetworkSwitch(enabled,!busy,{toggle(it)})else PhoneCapabilityStatus("Unavailable")
                }
                NetworkDivider();NetworkManaged("Verified Business Calls","No verified enterprise badges or directory service.",value="Unavailable",toggle=true,action={info="Verified Business Calls"})
            }
            NetworkSection("BLOCKING RULES")
            NetworkCard{
                NetworkManaged("Block Private & Hidden Numbers","Automatic hidden-caller blocking unavailable.",value="Unavailable",toggle=true,action={info="Block Private & Hidden Numbers"})
                NetworkDivider();NetworkManaged("Block International Robocalls","No automatic international reputation or robocall rules.",value="Unavailable",toggle=true,action={info="Block International Robocalls"})
                NetworkDivider();NetworkManaged("Auto-Send Spam to Voicemail","Automatic voicemail routing unavailable.",value="Unavailable",toggle=true,action={info="Auto-Send Spam to Voicemail"})
                NetworkDivider();NetworkManaged("Blocked Numbers","Review individual numbers in Android's blocklist.","block",value="Manage",action=onOpenBlocked)
            }
            NetworkSection("LOCAL DATABASE & PRIVACY")
            NetworkCard{
                Row(Modifier.fillMaxWidth().heightIn(min=49.dp).padding(horizontal=15.dp,vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(11.dp),verticalAlignment=Alignment.CenterVertically){
                    NetworkGlyph("database",p.muted,Modifier.size(19.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                        Text("Offline Spam List",fontSize=12.5.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium,color=p.ink)
                        Text(count?.let{"$it manually flagged numbers · No downloaded database"}?:"Local list unavailable",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
                    }
                    SpamAction("Manage",true,onOpenManualFlags)
                }
                NetworkDivider()
                Row(Modifier.fillMaxWidth().heightIn(min=61.dp).padding(horizontal=15.dp,vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                    NetworkGlyph("search",p.muted,Modifier.size(19.dp))
                    Column(Modifier.weight(1f)){
                        Text("Scan Recent Call Log",fontSize=12.5.sp,lineHeight=15.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        Text(if(history==null)"Call history unavailable. Enable it explicitly in Phone first." else "Check the past 30 days of already available calls against your local manual flags only.",fontSize=10.5.sp,lineHeight=13.sp,color=p.muted)
                    }
                    SpamAction(if(busy)"Working…" else "Scan Now",history!=null&&ready&&!busy,{runScan()})
                }
                scan?.takeIf{history!=null}?.let{result->
                    NetworkDivider();Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text("Reviewed ${result.reviewed} calls with available numbers · ${result.matched} local matches",fontSize=12.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        Text("Matches reflect your own unverified labels, not verified fraud findings.",fontSize=10.5.sp,color=p.muted)
                        result.numbers.forEach{Text(it,fontSize=11.5.sp,color=p.ink)}
                    }
                }
            }
            if(notice.isNotBlank())Text(notice,Modifier.padding(9.dp),fontSize=11.sp,color=p.danger)
            Spacer(Modifier.weight(1f))
            NetworkFooter("Local-only privacy · No contacts, call logs, personal labels or numbers are uploaded. No automatic call or message suppression is enabled here.")
        }
    }
    if(info.isNotBlank())PhoneWorkflowSurface(fullPage=true,modifier=modifier,onDismissRequest={info=""},title={Text(info)},text={Text("This feature is not connected to a caller reputation service, verified business directory or automatic filtering. The local warning option uses only your manual labels; review individual blocked numbers or your local flags.")},confirmButton={TextButton(onClick={info="";onOpenManualFlags()}){Text("Manual flags")}},dismissButton={TextButton(onClick={info=""}){Text("Close")}})
}


@Composable private fun SpamAction(label:String,enabled:Boolean,onClick:()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(6.dp)
    Box(Modifier.heightIn(min=40.dp).clickable(enabled=enabled,role=Role.Button,onClick=onClick),contentAlignment=Alignment.Center){
        Box(Modifier.clip(shape).border(0.75.dp,p.border,shape).padding(horizontal=9.dp,vertical=5.dp)){
            Text(label,fontSize=10.5.sp,lineHeight=13.sp,color=if(enabled)p.accent else p.muted,fontWeight=FontWeight.Medium)
        }
    }
}
