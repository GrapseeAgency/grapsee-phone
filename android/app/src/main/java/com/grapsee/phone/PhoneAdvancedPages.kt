package com.grapsee.phone

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** References are 756×1344; at 390dp, x28 is 14.4dp, radius 22 is 11.4dp,
 * 90px rows are 46.4dp, 82px rows are 42.3dp. Use genuine safe-area bars. */
@Composable internal fun PhoneAdvancedSettings(
    historyAvailable:Boolean,historyCount:Int,onBack:()->Unit,onSip:()->Unit,
    onSimNetwork:()->Unit,onDiagnostics:()->Unit,onExportHistory:()->Unit,onExportSettings:()->Unit,
    onReset:()->Unit,resetBusy:Boolean,feedback:String,modifier:Modifier=Modifier
){
    val p=phonePalette();val context=LocalContext.current
    var panel by rememberSaveable{mutableStateOf("")}
    var notice by rememberSaveable{mutableStateOf("")}
    val descriptions=mapOf(
        "caller-id" to "Caller ID presentation is managed by your carrier and Android. Grapsee does not modify network caller-ID settings.",
        "assisted" to "Grapsee requires an exact reviewed number. It never guesses a country code or strips an international trunk prefix automatically.",
        "redial" to "Automatic redial is not implemented. Every outgoing call requires a deliberate number review.",
        "stk" to "SIM Toolkit menus are provided by the system and carrier. Grapsee does not send carrier commands.",
        "broadcasts" to "Cell broadcasts and public safety alerts are controlled by Android and your carrier. Grapsee does not modify or silence emergency alerts.",
        "fdn" to "Fixed dialing restrictions are provided by the SIM/carrier. Grapsee does not read or change the FDN list or its PIN.",
        "quality" to "No VoIP or SIP service is connected, so no latency, jitter, packet loss or active diagnostic logging is available. See actual app and role capabilities in local diagnostics.",
        "menu" to "Only supported local tools are available. System and carrier preferences are changed through their own authorized settings."
    )
    val workflowPage=panel.isNotBlank()&&panel !in setOf("history-confirm","settings-confirm","reset","menu")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        AdvancedHeader("Advanced Settings",onBack,"gear","About advanced settings",{panel="menu"},"overflow","Advanced options",{panel="menu"})
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(parentScroll).padding(horizontal=14.5.dp),
            verticalArrangement=Arrangement.spacedBy(16.dp)){
            AdvancedGroup("CALLING & DIALER ADVANCED"){
                AdvancedRow("keypad","SIP / Internet Calling Accounts","VoIP and SIP account availability",onClick=onSip)
                AdvancedDivider()
                AdvancedRow("callerid","Show My Caller ID","Network controlled · Status not exposed",onClick={panel="caller-id"})
                AdvancedDivider()
                AdvancedRow("assist","Assisted Dialing","Review the exact international number",toggle=true,onClick={panel="assisted"})
                AdvancedDivider()
                AdvancedRow("redial","Auto-Redial","Unavailable · Calls require review",toggle=true,onClick={panel="redial"})
            }
            AdvancedGroup("CARRIER SERVICES"){
                AdvancedRow("sim","SIM Toolkit (STK)","Managed by Android and the carrier",onClick={panel="stk"})
                AdvancedDivider()
                AdvancedRow("tower","Cell Broadcasts","System emergency and public safety alerts",onClick={panel="broadcasts"})
                AdvancedDivider()
                AdvancedRow("fdn","Fixed Dialing Numbers (FDN)","SIM-controlled dialing restrictions",onClick={panel="fdn"})
            }
            AdvancedGroup("DIAGNOSTICS & SYSTEM"){
                AdvancedRow("meter","Call Quality Diagnostics","Local app and phone-role capability status",onClick={panel="quality"})
                AdvancedDivider()
                AdvancedRow("file","Export Call Logs & Settings","Save reviewed history or a local settings summary",onClick={panel="export"})
                AdvancedDivider()
                AdvancedRow("reset","Reset Phone Settings","Reset local call interaction and routing preferences",onClick={panel="reset"})
            }
            if(feedback.isNotBlank()||notice.isNotBlank()) Text(listOf(feedback,notice).filter{it.isNotBlank()}.joinToString("\n"),
                fontSize=11.sp,lineHeight=15.sp,color=p.muted)
            AdvancedFooter("Local-only privacy · SIP and carrier services are not configured in Grapsee. Exports and settings resets are deliberate local actions. Android controls the system blocklist, carrier and emergency behavior.")
            Spacer(Modifier.height(3.dp))
        }
    }
    if(panel=="export"||panel=="history-confirm"||panel=="settings-confirm"||panel=="reset")PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,
        onDismissRequest={if(!resetBusy)panel=""},title={Text(when(panel){
            "export"->"Export Call Logs & Settings";"history-confirm"->"Export call history?";"settings-confirm"->"Export local settings summary?";else->"Reset Phone Settings?"
        })},text={
            Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
                when(panel){
                    "export"->{
                        Text("Choose what to save. Android opens a document picker; you choose its storage location.")
                        TextButton(onClick={panel="history-confirm"},enabled=historyAvailable){Text("Call history CSV (${if(historyAvailable)historyCount.toString() else "unavailable"})")}
                        if(!historyAvailable)Text("Enable optional call history first. No new access is requested here.")
                        TextButton(onClick={panel="settings-confirm"}){Text("Local settings summary (JSON)")}
                    }
                    "history-confirm"->Text("The file will contain the currently authorized call-log snapshot (up to 200 returned rows): displayed phone numbers, time, call type and duration. Private or unknown numbers stay blank. It may contain sensitive information. Choose a trusted location; Grapsee does not send it automatically.")
                    "settings-confirm"->Text("Only non-personal local preference choices are exported: keypad, haptics, hold-to-answer, quick reply enabled/gesture, warning display and routing mode. No phone numbers, account handles, contact names, templates, flags or notes are included.")
                    else->Text("Reset app-local default/work/remembered calling-line choices, quick reply templates and gesture, keypad/haptics/large buttons/hold-to-answer, and local warning display? Saved contacts, contact-specific line exceptions, call notes, manual flags, call history, OS blocklist, carrier settings and permissions stay unchanged.")
                }
            }
        },confirmButton={
            if(panel=="history-confirm")TextButton(enabled=historyAvailable,onClick={panel="";onExportHistory()}){Text("Choose file location")}
            else if(panel=="settings-confirm")TextButton(onClick={panel="";onExportSettings()}){Text("Choose file location")}
            else if(panel=="reset")TextButton(enabled=!resetBusy,onClick={panel="";onReset()}){Text("Reset local preferences")}
            else TextButton(onClick={panel=""}){Text("Close")}
        },dismissButton={if(panel!="export")TextButton(enabled=!resetBusy,onClick={panel=""}){Text("Cancel")}})
    else if(panel.isNotBlank())PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={panel=""},title={Text(when(panel){
        "caller-id"->"Show My Caller ID";"assisted"->"Assisted Dialing";"redial"->"Auto-Redial";"stk"->"SIM Toolkit";"broadcasts"->"Cell Broadcasts";"fdn"->"Fixed Dialing Numbers";"quality"->"Call Quality Diagnostics";else->"Advanced Settings"
    })},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(descriptions[panel].orEmpty())
            if(panel in setOf("caller-id","stk","broadcasts","fdn"))TextButton(onClick={
                panel="";notice=if(openPublicPhoneSettings(context))"" else "System network settings are unavailable."
            }){Text("Open Android network settings")}
            if(panel=="menu"){TextButton(onClick={panel="";onSimNetwork()}){Text("SIM & Network")}}
            if(panel=="quality"||panel=="menu")TextButton(onClick={panel="";onDiagnostics()}){Text("Local phone diagnostics")}
        }
    },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
}

@Composable internal fun PhoneAbout(onBack:()->Unit,onDiagnostics:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette();val context=LocalContext.current
    val version=remember(context){runCatching{
        @Suppress("DEPRECATION") val info=context.packageManager.getPackageInfo(context.packageName,0)
        @Suppress("DEPRECATION") val code=if(Build.VERSION.SDK_INT>=28)info.longVersionCode else info.versionCode.toLong()
        Pair(info.versionName.orEmpty().ifBlank{"Unavailable"},code)
    }.getOrDefault(Pair("Unavailable",0L))}
    val debug=remember(context){context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0}
    val abi=Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank{"Unavailable"}
    var panel by rememberSaveable{mutableStateOf("")}
    var feedback by rememberSaveable{mutableStateOf("")}
    fun openPublic(url:String){
        // Explicit user action opens only the known public project documentation or
        // release/issue page. No app networking, report upload, or version assertion.
        feedback=runCatching{
            context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))); ""
        }.getOrDefault("No compatible browser is available.")
        panel=""
    }
    val repo="https://github.com/GrapseeAgency/grapsee-phone"
    val workflowPage=panel in setOf("privacy","terms","licenses","compliance","updates","feedback")
    val parentScroll=rememberScrollState()
    if(!workflowPage) Column(modifier.fillMaxSize().background(p.page)){
        AdvancedHeader("About Grapsee Phone",onBack,"help","About help",{panel="help"},"overflow","About options",{panel="help"})
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(parentScroll).padding(horizontal=14.5.dp),
            verticalArrangement=Arrangement.spacedBy(15.dp)){
            AdvancedCard {
                Row(Modifier.fillMaxWidth().heightIn(min=94.dp).padding(horizontal=14.5.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    Image(painterResource(R.drawable.ic_phone),"Grapsee Phone app icon",Modifier.size(57.dp).clip(RoundedCornerShape(13.dp)))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text("Grapsee Phone",fontSize=17.5.sp,lineHeight=22.sp,color=p.ink,fontWeight=FontWeight.SemiBold)
                        Text("Version ${version.first} · build ${version.second}",fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
                        // The source-preview status is real, not an unverifiable store/update badge.
                        Text(if(debug)"Debug build" else "Source preview",fontSize=10.sp,color=p.badgeInk,
                            modifier=Modifier.clip(CircleShape).background(p.badge).padding(horizontal=7.dp,vertical=4.dp))
                        Box(Modifier.clip(CircleShape).border(0.65.dp,p.border,CircleShape)
                            .clickable(role=Role.Button){panel="updates"}.padding(horizontal=8.dp,vertical=5.dp)){
                            Text("Check for updates",fontSize=10.5.sp,lineHeight=14.sp,color=p.ink,fontWeight=FontWeight.Medium)
                        }
                    }
                }
            }
            AdvancedGroup("SOFTWARE & SYSTEM INFO"){
                AboutInfo("App Version",if(debug)"Debug application"else "Development source preview","${version.first} (${version.second})")
                AdvancedDivider()
                AboutInfo("Build Date","No release date embedded in app","Not embedded")
                AdvancedDivider()
                AboutInfo("Device Architecture","Android API ${Build.VERSION.SDK_INT} · $abi","Android ${Build.VERSION.RELEASE}")
            }
            AdvancedGroup("LEGAL & LICENSES"){
                AdvancedRow("shield","Privacy Policy","How local communications and data are processed",onClick={panel="privacy"})
                AdvancedDivider()
                AdvancedRow("file","Terms of Service","App-specific terms availability",onClick={panel="terms"})
                AdvancedDivider()
                AdvancedRow("code","Open Source Licenses","Declared build dependencies and notices",onClick={panel="licenses"})
                AdvancedDivider()
                AdvancedRow("badge","Regulatory & Compliance","Carrier and operating system boundaries",onClick={panel="compliance"})
            }
            AdvancedGroup("SUPPORT & FEEDBACK"){
                AdvancedRow("help","Report an Issue / Send Feedback","Open a draft issue in the public repository",onClick={panel="feedback"})
                AdvancedDivider()
                AdvancedRow("star","Rate Grapsee Phone","Store availability",onClick={panel="rate"})
            }
            if(feedback.isNotBlank())Text(feedback,color=p.danger,fontSize=11.sp)
            Text("Grapsee Phone\nLocal-first communication · Development source preview",Modifier.fillMaxWidth().padding(bottom=8.dp),
                fontSize=10.5.sp,lineHeight=14.sp,textAlign=TextAlign.Center,color=p.muted)
        }
    }
    if(panel.isNotBlank())PhoneWorkflowSurface(fullPage=workflowPage,modifier=modifier,onDismissRequest={panel=""},title={Text(when(panel){
        "privacy"->"Privacy Policy";"terms"->"Terms of Service";"licenses"->"Open Source Licenses";"compliance"->"Regulatory & Compliance"
        "feedback"->"Report an issue";"rate"->"Rate Grapsee Phone";"updates"->"Check for updates";else->"About Grapsee Phone"
    })},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(when(panel){
                "privacy"->"Phone is local-first. It does not require an account, access the device address book or upload your call history. Optional history is read-only. Explicit user-selected document exports and approved system handoffs leave the app only by your choice."
                "terms"->"No application-specific end-user terms have been supplied for this development source preview. The app does not imply a production service agreement."
                "licenses"->"The Android build declares Kotlin and AndroidX Compose dependencies; the repository includes Gradle wrapper license and notice files. Consult the actual notices and dependency licenses rather than treating the entire app as covered by a single license."
                "compliance"->"No carrier, store-release or regulatory certification is claimed. Android and your carrier control cellular calling, emergency routing, provisioning and system rules."
                "feedback"->"You can open the public project issue composer. No diagnostics, contacts or call records are attached or sent. Review what you choose to post."
                "rate"->"No store listing is verified for this development build."
                "updates"->"Grapsee Phone has no automatic update client. You can open the public repository releases page and review available versions yourself."
                else->"Your installed app version and Android architecture are shown here. The development preview does not claim commercial release, update verification or carrier certification."
            })
            when(panel){
                "privacy"->TextButton(onClick={openPublic("$repo/blob/main/docs/privacy.md")}){Text("Open project privacy documentation")}
                "licenses"->TextButton(onClick={openPublic("$repo/tree/main/third-party/gradle-wrapper")}){Text("Open included license notices")}
                "feedback"->TextButton(onClick={openPublic("$repo/issues/new")}){Text("Open issue composer")}
                "updates"->TextButton(onClick={openPublic("$repo/releases")}){Text("Open project releases")}
                "help"->TextButton(onClick={panel="";onDiagnostics()}){Text("Local diagnostics")}
            }
        }
    },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
}
@Composable private fun AdvancedHeader(title:String,onBack:()->Unit,icon1:String,label1:String,action1:()->Unit,icon2:String,label2:String,action2:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=74.dp).padding(start=3.dp,end=4.dp,top=5.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=onBack,modifier=Modifier.size(44.dp).semantics{contentDescription="Back"}){AdvancedGlyph("back",p.muted,Modifier.size(22.dp))}
        Text(title,Modifier.weight(1f).padding(start=3.5.dp).semantics{heading()},fontSize=17.sp,lineHeight=21.sp,color=p.ink,fontWeight=FontWeight.Medium)
        IconButton(onClick=action1,modifier=Modifier.size(42.dp).semantics{contentDescription=label1}){AdvancedGlyph(icon1,p.muted,Modifier.size(21.dp))}
        IconButton(onClick=action2,modifier=Modifier.size(42.dp).semantics{contentDescription=label2}){AdvancedGlyph(icon2,p.muted,Modifier.size(21.dp))}
    }
}
@Composable private fun AdvancedGroup(title:String,content:@Composable ColumnScope.()->Unit){
    val p=phonePalette()
    Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
        Text(title,Modifier.padding(start=14.5.dp).semantics{heading()},fontSize=10.7.sp,lineHeight=14.sp,color=p.muted,fontWeight=FontWeight.Medium)
        AdvancedCard(content)
    }
}
@Composable private fun AdvancedCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(11.5.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun AdvancedDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.55.dp)}
@Composable private fun AdvancedRow(icon:String,title:String,detail:String,toggle:Boolean=false,onClick:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick).heightIn(min=45.5.dp).padding(horizontal=14.5.dp,vertical=6.5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.5.dp)){
        AdvancedGlyph(icon,p.muted,Modifier.size(20.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,color=p.ink,fontSize=12.6.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
            Text(detail,color=p.muted,fontSize=10.5.sp,lineHeight=14.sp)
        }
        if(toggle) PhoneCapabilityStatus("Unavailable")
        else AdvancedGlyph("chevron",p.muted.copy(alpha=0.55f),Modifier.size(14.dp))
    }
}
@Composable private fun AboutInfo(title:String,detail:String,value:String){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=42.dp).padding(horizontal=14.5.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,fontSize=12.5.sp,lineHeight=16.sp,color=p.ink,fontWeight=FontWeight.Medium)
            Text(detail,fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
        }
        Text(value,Modifier.weight(0.85f),fontSize=11.5.sp,lineHeight=15.sp,color=p.muted,textAlign=TextAlign.End)
    }
}
@Composable private fun AdvancedFooter(text:String){
    val p=phonePalette()
    AdvancedCard{
        Row(Modifier.padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(9.dp)){
            AdvancedGlyph("check",p.muted,Modifier.size(16.dp))
            Text(text,color=p.muted,fontSize=10.5.sp,lineHeight=14.sp)
        }
    }
}
/** Authored single-weight contour glyphs on a 24-point reference grid. */
@Composable private fun AdvancedGlyph(name:String,color:Color,modifier:Modifier=Modifier.size(20.dp)){
    if(name !in setOf("callerid","assist","redial","sim","tower","fdn","meter","file","reset","code","badge","shield","help","gear")){
        PhoneGlyph(name,color,modifier);return
    }
    Canvas(modifier){
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
            val stroke=Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun line(x:Float,y:Float,xx:Float,yy:Float,w:Float=1.7f)=drawLine(color,Offset(x,y),Offset(xx,yy),w,StrokeCap.Round)
            fun path(block:Path.()->Unit)=drawPath(Path().apply(block),color,style=stroke)
            fun circle(x:Float,y:Float,r:Float)=drawCircle(color,r,Offset(x,y),style=stroke)
            when(name){
                "callerid"->{path{moveTo(9f,5f);lineTo(5f,5f);quadraticBezierTo(3.5f,5f,3.5f,7f);lineTo(3.5f,21f);quadraticBezierTo(3.5f,23f,5.5f,23f);lineTo(18.5f,23f);quadraticBezierTo(20.5f,23f,20.5f,21f);lineTo(20.5f,7f);quadraticBezierTo(20.5f,5f,18.5f,5f);lineTo(15f,5f)};path{moveTo(9f,2f);lineTo(15f,2f);lineTo(15f,7f);lineTo(9f,7f);close()};circle(12f,12f,3f);path{moveTo(7f,21f);quadraticBezierTo(12f,14f,17f,21f)}}
                "assist"->{path{moveTo(3f,3f);lineTo(8f,7f);lineTo(6f,11f);quadraticBezierTo(9f,16f,14f,18f);lineTo(18f,15f);lineTo(22f,19f);quadraticBezierTo(20f,22f,17f,22f);quadraticBezierTo(6f,20f,2f,8f);close()};line(13f,3f,13f,10f);line(13f,10f,20f,10f);line(13f,10f,21f,2f)}
                "redial"->{path{moveTo(3f,10f);lineTo(3f,6f);lineTo(20f,6f)};line(16f,2f,20f,6f);line(20f,6f,16f,10f);path{moveTo(21f,14f);lineTo(21f,19f);lineTo(4f,19f)};line(8f,15f,4f,19f);line(4f,19f,8f,23f)}
                "sim"->{path{moveTo(5f,2f);lineTo(14f,2f);lineTo(20f,8f);lineTo(20f,22f);lineTo(5f,22f);close()};for(x in listOf(9f,13f,17f))for(y in listOf(13f,17f))drawRect(color,Offset(x-1f,y-1f),Size(2.3f,2.5f))}
                "tower"->{line(12f,7f,6f,22f);line(12f,7f,18f,22f);line(8f,16f,16f,16f);line(10f,11f,14f,11f);drawArc(color,125f,100f,false,Offset(4f,0f),Size(11f,13f),style=stroke);drawArc(color,-45f,100f,false,Offset(9f,0f),Size(11f,13f),style=stroke);circle(12f,5f,1.2f)}
                "fdn"->{path{moveTo(2f,5f);lineTo(22f,5f);lineTo(22f,19f);lineTo(2f,19f);close()};line(5f,9f,5f,15f);line(5f,9f,8f,9f);line(5f,12f,7.5f,12f);path{moveTo(10f,9f);lineTo(10f,15f);quadraticBezierTo(16f,15f,16f,12f);quadraticBezierTo(16f,9f,10f,9f)};line(18f,9f,18f,15f);line(18f,9f,21f,15f);line(21f,9f,21f,15f)}
                "meter"->{drawArc(color,180f,180f,false,Offset(2f,3f),Size(20f,20f),style=stroke);line(2f,13f,2f,20f);line(22f,13f,22f,20f);line(2f,20f,22f,20f);line(12f,17f,17f,10f,2f);circle(12f,17f,1.3f);line(6f,9f,7.5f,11f);line(12f,6f,12f,8f)}
                "file"->{path{moveTo(5f,2f);lineTo(15f,2f);lineTo(20f,7f);lineTo(20f,22f);lineTo(5f,22f);close();moveTo(15f,2f);lineTo(15f,8f);lineTo(20f,8f)};line(8f,12f,17f,12f);line(8f,16f,17f,16f)}
                "reset"->{drawArc(color,-90f,290f,false,Offset(3f,3f),Size(18f,18f),style=stroke);line(3f,2f,3f,8f);line(3f,8f,9f,8f)}
                "code"->{line(9f,6f,3f,12f);line(3f,12f,9f,18f);line(15f,6f,21f,12f);line(21f,12f,15f,18f)}
                "badge"->{path{moveTo(12f,2f);lineTo(15f,4f);lineTo(19f,4f);lineTo(20f,8f);lineTo(22f,11f);lineTo(20f,15f);lineTo(17f,17f);lineTo(12f,19f);lineTo(8f,17f);lineTo(4f,15f);lineTo(2f,11f);lineTo(4f,7f);lineTo(6f,4f);lineTo(10f,4f);close()};line(8f,11f,11f,14f);line(11f,14f,17f,8f)}
                "shield"->path{moveTo(12f,2.5f);lineTo(21f,6f);lineTo(20f,13f);quadraticBezierTo(19f,19f,12f,22f);quadraticBezierTo(5f,19f,4f,13f);lineTo(3f,6f);close()}
                "help"->{circle(12f,12f,10f);path{moveTo(9f,8f);quadraticBezierTo(10f,5f,13f,6f);quadraticBezierTo(17f,8f,13f,11f);lineTo(12f,14f)};drawCircle(color,1.1f,Offset(12f,18f))}
                "gear"->{circle(12f,12f,4f);path{for(i in 0..31){val angle=i*2.0*Math.PI/32;val rad=if(i%4<2)11f else 8f;val x=12f+(kotlin.math.cos(angle)*rad).toFloat();val y=12f+(kotlin.math.sin(angle)*rad).toFloat();if(i==0)moveTo(x,y)else lineTo(x,y)};close()}}
            }
        }
    }
}
