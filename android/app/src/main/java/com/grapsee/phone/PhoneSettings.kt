package com.grapsee.phone

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class PhoneSettingEntry(val section:String,val key:String,val title:String,val summary:String,val icon:String)
internal val phoneSettingEntries=listOf(
    PhoneSettingEntry("CALLING & NETWORK","lines","SIM & Calling Line","Preferences, default line, smart routing","sim"),
    PhoneSettingEntry("CALLING & NETWORK","forwarding","Call Forwarding & Waiting","Carrier-managed busy and unanswered routing","forward"),
    PhoneSettingEntry("CALLING & NETWORK","voicemail","Voicemail & Transcripts","Carrier mailbox, greeting, transcript availability","voicemail"),
    PhoneSettingEntry("CALLING & NETWORK","wifi","Wi-Fi Calling","Carrier and device calling availability","wifi"),
    PhoneSettingEntry("SECURITY & SPAM","spam-settings","Caller ID & Spam Protection","Local flags and supported system blocking","shield"),
    PhoneSettingEntry("SECURITY & SPAM","blocked","Blocked Numbers","Manage the supported Android blocklist","block"),
    PhoneSettingEntry("SECURITY & SPAM","recordings","Call Recording","Recording and storage availability","mic"),
    PhoneSettingEntry("SOUNDS & INTERFACE","sounds","Sounds & Vibration","Ringtone, keypad tones, haptic feedback","bell"),
    PhoneSettingEntry("SOUNDS & INTERFACE","accessibility","Accessibility","Dialpad accessibility and system hearing options","accessibility"),
    PhoneSettingEntry("SOUNDS & INTERFACE","quick","Quick Responses & Gestures","Edit quick text replies and incoming gestures","palette"),
    PhoneSettingEntry("ABOUT","about","About Grapsee Phone","Version and capabilities","info"),
    PhoneSettingEntry("ABOUT","advanced","Advanced / Diagnostics","Phone role, permissions and local app status","gear"),
    PhoneSettingEntry("ACCOUNT & LOCAL DATA","permissions","Default Phone & Permissions","System role, history access and notifications","phone"),
    PhoneSettingEntry("ACCOUNT & LOCAL DATA","privacy","Privacy & Local Data","On-device preferences and optional exports","shield"),
    PhoneSettingEntry("ACCOUNT & LOCAL DATA","appearance","Appearance & Views","Active theme and keypad size","palette")
)
internal fun phoneSettingsMatches(query:String):List<PhoneSettingEntry> =
    phoneSettingEntries.filter { query.trim().let{q->q.isEmpty()||it.title.contains(q,true)||it.summary.contains(q,true)||it.section.contains(q,true)} }

/** Settings reference: 672px artwork, normalized at 390dp. 25px side gutters
 * (14.5dp), 19px card corners (~11dp), 73px rows (~43dp), 16px section spacing.
 * OS status and navigation bars remain genuine, not reconstructed. */
@Composable internal fun PhoneSettings(
    readiness:DialerReadiness?,lines:List<AvailableLine>,profile:LocalPhoneProfile,
    onOpen:(String)->Unit,onBack:()->Unit,modifier:Modifier=Modifier,linesUnavailable:Boolean=false
){
    val p=phonePalette()
    var search by rememberSaveable{mutableStateOf(false)}
    var query by rememberSaveable{mutableStateOf("")}
    var sheet by rememberSaveable{mutableStateOf("")}
    val matches=phoneSettingsMatches(query)
    Column(modifier.fillMaxSize().background(p.page)){
        FeatureHeader("Phone Settings",onBack,firstIcon="search",firstLabel="Search settings",onFirst={search=!search;if(!search)query=""},
            secondIcon="help",secondLabel="Phone settings help",onSecond={sheet="help"})
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=14.5.dp),
            verticalArrangement=Arrangement.spacedBy(15.dp)){
            if(search)OutlinedTextField(query,{query=it.take(120)},Modifier.fillMaxWidth(),singleLine=true,
                label={Text("Search settings")},leadingIcon={PhoneSettingGlyph("search",p.muted,Modifier.size(19.dp))},shape=RoundedCornerShape(9.dp))
            if(query.isBlank()){
                FeatureCard {
                    Row(Modifier.fillMaxWidth().clickable(role=Role.Button){onOpen("account")}.heightIn(min=52.dp).padding(horizontal=12.dp,vertical=8.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        Box(Modifier.size(28.dp).clip(CircleShape).background(p.chip).border(0.6.dp,p.border,CircleShape),contentAlignment=Alignment.Center){
                            if(profile.name.isNotBlank())Text(profile.name.take(1).uppercase(),fontSize=16.sp,color=p.ink)
                            else PhoneSettingGlyph("person",p.muted,Modifier.size(19.dp))
                        }
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                            Text(when {
                                readiness?.isDefault==true && readiness.canCall && linesUnavailable -> "Phone Account · Calling lines unavailable"
                                readiness?.isDefault==true && readiness.canCall -> "Phone Account · ${lines.size} calling ${if(lines.size==1)"line" else "lines"}"
                                readiness?.isDefault==true -> "Phone Account · Calling unavailable"
                                else -> "Phone Account · Local"
                            },color=p.ink,fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
                            Text(if(profile.name.isNotBlank())"${profile.name} · Local My Card" else "Local profile · Not synchronized",fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
                        }
                        PhoneSettingGlyph("chevron",p.muted,Modifier.size(12.dp))
                    }
                }
            }
            if(matches.isEmpty())FeatureCard{Text("No matching settings",Modifier.padding(14.dp),fontSize=13.sp,color=p.muted)}
            matches.groupBy{it.section}.forEach{(section,entries)->
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                    FeatureSection(section)
                    FeatureCard {
                        entries.forEachIndexed{i,entry->
                            if(i>0)FeatureDivider()
                            FeatureRow(entry.icon,entry.title,entry.summary,onClick={onOpen(entry.key)})
                        }
                    }
                }
            }
            Text("Grapsee Phone · Local-first communication",color=p.muted,fontSize=10.5.sp,lineHeight=14.sp,
                modifier=Modifier.fillMaxWidth().padding(bottom=5.dp),textAlign=TextAlign.Center)
        }
    }
    if(sheet=="help")PhoneSheet(onDismissRequest={sheet=""},title={Text("Phone Settings")},
        text={Text("Calling, network and accessibility options are supplied by Grapsee or Android where supported. System and carrier controlled features are clearly marked. No setting changes simply by opening this page.")},
        confirmButton={TextButton(onClick={sheet=""}){Text("Close")}})
}

@Composable internal fun PhoneRecordings(onBack:()->Unit,onHistory:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette()
    var filter by rememberSaveable{mutableIntStateOf(0)}
    var search by rememberSaveable{mutableStateOf(false)}
    var query by rememberSaveable{mutableStateOf("")}
    var sheet by rememberSaveable{mutableStateOf("")}
    val filters=listOf("All","Favorites","Unsaved","Transcribed","Star / Flagged")
    val parentScroll=rememberScrollState()
    if(sheet.isBlank())Column(modifier.fillMaxSize().background(p.page)){
        FeatureHeader("Call Recordings",onBack,subtitle="No recordings created in Grapsee",firstIcon="search",firstLabel="Search recordings",
            onFirst={search=!search;if(!search)query=""},secondIcon="overflow",secondLabel="Recording options",onSecond={sheet="info"})
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(parentScroll),verticalArrangement=Arrangement.spacedBy(14.dp)){
            if(search)OutlinedTextField(query,{query=it.take(120)},Modifier.fillMaxWidth().padding(horizontal=14.5.dp),singleLine=true,
                label={Text("Search recordings")},leadingIcon={PhoneSettingGlyph("search",p.muted,Modifier.size(18.dp))})
            Column(Modifier.padding(horizontal=14.5.dp)){
                FeatureCard {
                    RecordingRow("Auto-Record Calls","Cellular call recording unavailable",switch=true,onInfo={sheet="record"})
                    HorizontalDivider(Modifier.padding(horizontal=14.5.dp),color=p.border,thickness=0.6.dp)
                    RecordingRow("Record All Contacts","No supported recording rules",value="Unavailable",onInfo={sheet="record"})
                    HorizontalDivider(Modifier.padding(horizontal=14.5.dp),color=p.border,thickness=0.6.dp)
                    RecordingRow("Audio Storage","No recording files stored by Grapsee",switch=true,onInfo={sheet="storage"})
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.5.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                filters.forEachIndexed{i,txt->
                    val active=i==filter;val shape=RoundedCornerShape(8.dp)
                    Box(Modifier.heightIn(min=32.dp).selectable(active,onClick={filter=i},role=Role.Tab),contentAlignment=Alignment.Center){
                        Text(txt+(if(i==0)" (0)" else ""),Modifier.clip(shape).background(if(active)Color(0xFF255EE3) else p.chip)
                            .border(0.65.dp,if(active)Color(0xFF255EE3) else p.border,shape).padding(horizontal=9.dp,vertical=5.dp),
                            color=if(active)Color.White else p.ink,fontSize=11.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal=14.5.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                FeatureSection("RECENT RECORDINGS")
                FeatureCard {
                    Column(Modifier.padding(14.5.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                            Box(Modifier.size(35.dp).clip(CircleShape).background(p.chip).border(0.6.dp,p.border,CircleShape),contentAlignment=Alignment.Center){
                                PhoneSettingGlyph("mic",p.muted,Modifier.size(19.dp))
                            }
                            Column(Modifier.weight(1f)){
                                Text(if(query.isBlank())"No ${if(filter==0)"call recordings" else filters[filter].lowercase()+" recordings"}" else "No matching recordings",
                                    color=p.ink,fontSize=13.5.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium)
                                Text("No audio has been captured or imported.",color=p.muted,fontSize=11.sp,lineHeight=14.sp)
                            }
                        }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(p.chip.copy(alpha=0.35f))
                            .border(0.6.dp,p.border,RoundedCornerShape(9.dp)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                Box(Modifier.size(23.dp).clip(CircleShape).background(p.badge)
                                    .semantics{contentDescription="Playback unavailable"},contentAlignment=Alignment.Center){
                                    PhoneSettingGlyph("play",p.muted,Modifier.size(14.dp))
                                }
                                // A neutral unfilled track marks unavailable media; no synthetic waveform or time.
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                                    Text("Playback unavailable",fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
                                    HorizontalDivider(Modifier.fillMaxWidth(),color=p.border,thickness=1.dp)
                                }
                                PhoneSettingGlyph("speaker",p.muted,Modifier.size(17.dp))
                                Text("Speed",fontSize=10.sp,color=p.muted)
                            }
                            Text("No call audio or transcript is available.",color=p.ink,fontSize=11.sp,lineHeight=15.sp)
                            BoxWithConstraints(Modifier.fillMaxWidth()){
                                val narrow=maxWidth<305.dp||androidx.compose.ui.platform.LocalDensity.current.fontScale>1.18f
                                if(narrow)Column(verticalArrangement=Arrangement.spacedBy(3.dp)){
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                        RecordingAction("Call","phone",Modifier.weight(1f));RecordingAction("Message","message",Modifier.weight(1f))
                                    }
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                        RecordingAction("Share Audio","share",Modifier.weight(1f));RecordingAction("Delete","delete",Modifier.weight(1f))
                                    }
                                }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                    RecordingAction("Call","phone",Modifier.weight(0.8f));RecordingAction("Message","message",Modifier.weight(1f))
                                    RecordingAction("Share Audio","share",Modifier.weight(1.2f));RecordingAction("Delete","delete",Modifier.weight(0.8f))
                                }
                            }
                        }
                        TextButton(onClick=onHistory,contentPadding=PaddingValues(0.dp)){Text("Open call history & private notes",fontSize=11.5.sp)}
                    }
                }
                Spacer(Modifier.height(4.dp));FeatureSection("LAST WEEK")
                FeatureCard {Text("No recordings created by Grapsee",Modifier.fillMaxWidth().padding(14.5.dp),fontSize=12.sp,color=p.muted)}
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal=14.5.dp,vertical=9.dp)){
            FeatureCard {
                Row(Modifier.padding(10.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    PhoneSettingGlyph("shield",p.muted,Modifier.size(16.dp))
                    Text("No call audio is collected. Android reserves cellular call recording for supported system components. No recording service is active here.",color=p.muted,fontSize=10.5.sp,lineHeight=14.sp)
                }
            }
        }
    }
    if(sheet.isNotBlank())PhoneWorkflowSurface(fullPage=true,modifier=modifier,onDismissRequest={sheet=""},title={Text(if(sheet=="storage")"Audio Storage" else "Call Recording")},
        text={Text(if(sheet=="storage")"There are no Grapsee recording files to manage or auto-delete." else "This app cannot capture ordinary cellular call audio with its current Android access. The default Phone role does not grant privileged call recording. No microphone or recording permission is requested. Private text call notes remain available in Call History.")},
        confirmButton={TextButton(onClick={sheet=""}){Text("Close")}})
}

@Composable internal fun PhoneAboutDiagnostics(diagnostics:Boolean,readiness:DialerReadiness?,lineCount:Int?,onBack:()->Unit,
    onSettings:()->Unit,modifier:Modifier=Modifier,setup:@Composable ()->Unit={}){
    val p=phonePalette();val context=LocalContext.current
    val version=remember(context){runCatching{
        @Suppress("DEPRECATION")
        val info=context.packageManager.getPackageInfo(context.packageName,0)
        "${info.versionName?: "Unknown"} (build ${if(Build.VERSION.SDK_INT>=28)info.longVersionCode else info.versionCode.toLong()})"
    }.getOrDefault("Version unavailable")}
    var copied by remember{mutableStateOf(false)}
    val summary="Grapsee Phone $version · Android API ${Build.VERSION.SDK_INT} · Default phone: ${readiness?.isDefault==true} · Calling: ${readiness?.canCall==true} · History enabled: ${readiness?.canReadHistory==true} · Notifications: ${readiness?.canNotify==true} · Calling accounts: ${lineCount?:"unavailable"}"
    Column(modifier.fillMaxSize().background(p.page)){
        FeatureHeader(if(diagnostics)"Advanced / Diagnostics" else "About Grapsee Phone",onBack,firstIcon="info",firstLabel="Phone information",onFirst=onSettings)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=14.5.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)){
            FeatureCard{
                Row(Modifier.padding(14.5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    PhoneSettingGlyph(if(diagnostics)"gear" else "phone",p.accent,Modifier.size(30.dp))
                    Column(Modifier.weight(1f)){Text("Grapsee Phone",fontSize=18.sp,fontWeight=FontWeight.Medium,color=p.ink);Text(version,fontSize=12.sp,color=p.muted)}
                }
            }
            if(diagnostics){
                FeatureSection("PHONE ROLE & AVAILABILITY")
                FeatureCard{
                    FeatureStatusRow("Default Phone",if(readiness?.isDefault==true)"Granted" else "Not granted")
                    FeatureDivider();FeatureStatusRow("Calling",if(readiness?.canCall==true)"Available" else "Unavailable")
                    FeatureDivider();FeatureStatusRow("Call history",if(readiness?.canReadHistory==true)"Opted in" else "Off or unavailable")
                    FeatureDivider();FeatureStatusRow("Call notifications",if(readiness?.canNotify==true)"Available" else "Unavailable")
                    FeatureDivider();FeatureStatusRow("Full-screen delivery",if(readiness?.fullScreen==true)"System allows" else "Unavailable")
                    FeatureDivider();FeatureStatusRow("Calling accounts returned",lineCount?.toString()?:"Unavailable")
                }
                setup()
                FeatureSection("LOCAL DIAGNOSTICS")
                FeatureCard{
                    Column(Modifier.padding(14.dp)){
                        Text("Android API ${Build.VERSION.SDK_INT}",fontSize=13.sp,color=p.ink)
                        Text("No SIP accounts, remote network service or log upload. Copy includes only app version and capability status, not numbers, messages, names or call records.",fontSize=11.sp,color=p.muted)
                        TextButton(onClick={
                            val clipboard=context.getSystemService(android.content.ClipboardManager::class.java)
                            copied=runCatching{clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Phone diagnostics",summary));clipboard!=null}.getOrDefault(false)
                        }){Text(if(copied)"Copied" else "Copy local diagnostic summary")}
                    }
                }
            }else{
                FeatureSection("PRODUCT")
                FeatureCard{
                    FeatureStatusRow("Build",version);FeatureDivider()
                    FeatureStatusRow("Platform","Android ${Build.VERSION.RELEASE}");FeatureDivider()
                    FeatureStatusRow("Distribution","Development source preview")
                }
                FeatureCard{Column(Modifier.padding(14.5.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text("Local-first communication",fontSize=14.sp,fontWeight=FontWeight.Medium,color=p.ink)
                    Text("Grapsee Phone uses Android Telecom and carrier service for supported cellular calls. It does not require account sign-in and has no network calling server. Cellular call recording, visual voicemail content and verified caller reputation services are not connected.",fontSize=12.sp,lineHeight=17.sp,color=p.muted)
                }}
            }
        }
    }
}

@Composable private fun FeatureHeader(title:String,onBack:()->Unit,subtitle:String?=null,firstIcon:String?=null,firstLabel:String="",onFirst:()->Unit={},secondIcon:String?=null,secondLabel:String="",onSecond:()->Unit={}){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().heightIn(min=if(subtitle!=null)82.dp else 78.dp).padding(start=3.dp,end=4.dp,top=6.dp),
        verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=onBack,modifier=Modifier.size(44.dp).semantics{contentDescription="Back"}){PhoneSettingGlyph("back",p.muted,Modifier.size(22.dp))}
        Column(Modifier.weight(1f).padding(start=3.5.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,color=p.ink,fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.semantics{heading()})
            if(subtitle!=null)Text(subtitle,fontSize=11.sp,color=p.muted,lineHeight=14.sp)
        }
        if(firstIcon!=null)IconButton(onClick=onFirst,modifier=Modifier.size(44.dp).semantics{contentDescription=firstLabel}){PhoneSettingGlyph(firstIcon,p.muted,Modifier.size(20.dp))}
        if(secondIcon!=null)IconButton(onClick=onSecond,modifier=Modifier.size(44.dp).semantics{contentDescription=secondLabel}){PhoneSettingGlyph(secondIcon,p.muted,Modifier.size(20.dp))}
    }
}
@Composable private fun FeatureCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette();val shape=RoundedCornerShape(11.dp)
    Column(Modifier.fillMaxWidth().shadow(1.dp,shape).clip(shape).background(p.card).border(0.65.dp,p.border,shape),content=content)
}
@Composable private fun FeatureSection(title:String){Text(title,fontSize=10.5.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium,color=phonePalette().muted,modifier=Modifier.fillMaxWidth().padding(start=14.5.dp).semantics{heading()})}
@Composable private fun FeatureDivider(){HorizontalDivider(color=phonePalette().border,thickness=0.6.dp)}
@Composable private fun FeatureRow(icon:String,title:String,summary:String,onClick:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick).heightIn(min=42.4.dp).padding(horizontal=14.5.dp,vertical=5.5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        PhoneSettingGlyph(icon,p.muted,Modifier.size(20.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(1.dp)){
            Text(title,color=p.ink,fontSize=12.8.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
            Text(summary,color=p.muted,fontSize=10.5.sp,lineHeight=13.5.sp)
        }
        PhoneSettingGlyph("chevron",p.muted.copy(alpha=0.55f),Modifier.size(12.dp))
    }
}
@Composable private fun RecordingRow(title:String,detail:String,switch:Boolean=false,value:String="",onInfo:()->Unit){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onInfo).heightIn(min=49.dp).padding(horizontal=14.5.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,color=p.ink,fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium)
            Text(detail,color=p.muted,fontSize=10.5.sp,lineHeight=14.sp)
        }
        PhoneCapabilityStatus(if(switch)"Unavailable" else value)
        PhoneSettingGlyph("info",p.muted,Modifier.size(14.dp))
    }
}
@Composable private fun RecordingAction(label:String,icon:String,modifier:Modifier=Modifier){
    val p=phonePalette()
    Row(modifier.heightIn(min=25.dp).border(0.6.dp,p.border,CircleShape).padding(horizontal=5.dp,vertical=4.dp)
        .semantics{contentDescription="$label unavailable"},verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.Center){
        PhoneSettingGlyph(icon,p.muted.copy(alpha=0.7f),Modifier.size(13.dp));Spacer(Modifier.width(3.dp))
        Text(label,color=p.muted,fontSize=10.5.sp,lineHeight=13.sp,textAlign=TextAlign.Center)
    }
}
@Composable private fun FeatureStatusRow(title:String,value:String){
    val p=phonePalette();Row(Modifier.fillMaxWidth().heightIn(min=44.dp).padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text(title,Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.Medium,color=p.ink);Text(value,Modifier.weight(1f),fontSize=11.sp,textAlign=TextAlign.End,color=p.muted)
    }
}
@Composable internal fun PhoneSettingGlyph(name:String,color:Color,modifier:Modifier=Modifier.size(20.dp)){
    if(name !in setOf("sim","forward","wifi","shield","bell","accessibility","palette","gear","play","help","speaker","block","mic","voicemail","search","info")){
        PhoneGlyph(name,color,modifier);return
    }
    Canvas(modifier){
        scale(size.width/24f,size.height/24f,pivot=Offset.Zero){
            val stroke=Stroke(1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun line(x:Float,y:Float,xx:Float,yy:Float,w:Float=1.8f)=drawLine(color,Offset(x,y),Offset(xx,yy),w,StrokeCap.Round)
            fun path(block:Path.()->Unit)=drawPath(Path().apply(block),color,style=stroke)
            when(name){
                "search"->{drawCircle(color,8f,Offset(10f,10f),style=stroke);line(16f,16f,22f,22f)}
                "info"->{drawCircle(color,10f,Offset(12f,12f),style=stroke);drawCircle(color,1.15f,Offset(12f,7f));line(12f,11f,12f,17f);line(10f,17f,14f,17f)}
                "mic"->{drawRoundRect(color,Offset(8.2f,2f),Size(7.6f,12.7f),CornerRadius(3.8f),style=stroke);path{moveTo(4.7f,12f);lineTo(4.7f,13.4f);cubicTo(4.7f,22f,19.3f,22f,19.3f,13.4f);lineTo(19.3f,12f)};line(12f,20f,12f,23f);line(8.5f,23f,15.5f,23f)}
                "voicemail"->{drawCircle(color,4.7f,Offset(6f,12f),style=stroke);drawCircle(color,4.7f,Offset(18f,12f),style=stroke);line(6f,16.7f,18f,16.7f)}
                "sim"->{path{moveTo(6f,2f);lineTo(14f,2f);lineTo(20f,8f);lineTo(20f,22f);lineTo(5f,22f);lineTo(5f,3f);close()};for(x in listOf(9f,13f,17f))for(y in listOf(13f,17f))drawRect(color,Offset(x-1f,y-1f),Size(2.5f,2.8f))}
                "forward"->{
                    path{moveTo(3.5f,4f);quadraticBezierTo(5f,2f,7f,4f);lineTo(10f,7f);lineTo(7f,10f)
                        quadraticBezierTo(9f,15f,14f,17f);lineTo(17f,14f);lineTo(21f,17f);quadraticBezierTo(23f,19f,20f,21f)
                        quadraticBezierTo(17f,23f,12f,20f);quadraticBezierTo(4f,16f,2f,8f);quadraticBezierTo(1f,5f,3.5f,4f);close()}
                    path{moveTo(13f,10f);quadraticBezierTo(13f,5f,18f,5f);lineTo(22f,5f)}
                    line(18f,1.5f,22f,5f);line(22f,5f,18f,8.5f)
                }
                "wifi"->{path{moveTo(1.5f,7.5f);cubicTo(7.5f,1.5f,16.5f,1.5f,22.5f,7.5f);moveTo(5.5f,11.5f);cubicTo(9.5f,7.5f,14.5f,7.5f,18.5f,11.5f);moveTo(9f,15.5f);cubicTo(11f,13.6f,13f,13.6f,15f,15.5f)};drawCircle(color,1.7f,Offset(12f,19.5f))}
                "shield"->path{moveTo(12f,2.5f);lineTo(21f,6f);lineTo(20f,13f);quadraticBezierTo(19f,19f,12f,22f);quadraticBezierTo(5f,19f,4f,13f);lineTo(3f,6f);close()}
                "bell"->{path{moveTo(4f,18f);lineTo(20f,18f);lineTo(18f,15f);lineTo(18f,9f);quadraticBezierTo(18f,5f,14f,4f);lineTo(14f,2f);lineTo(10f,2f);lineTo(10f,4f);quadraticBezierTo(6f,5f,6f,9f);lineTo(6f,15f);close()};drawArc(color,0f,180f,false,Offset(9f,18f),Size(6f,5f),style=stroke)}
                "accessibility"->{drawCircle(color,2.4f,Offset(12f,3.7f));line(3f,8f,12f,10f);line(12f,10f,21f,8f);line(12f,10f,12f,15f,2.7f);line(12f,15f,8f,22f,2.3f);line(12f,15f,16f,22f,2.3f)}
                "palette"->{path{moveTo(12f,2f);cubicTo(1f,2f,1f,18f,9f,21f);cubicTo(13f,23f,15f,18f,12f,16f);cubicTo(10f,13f,14f,12f,17f,13f);cubicTo(24f,15f,24f,2f,12f,2f);close()};for((x,y) in listOf(7f to 8f,12f to 5f,17f to 7f,5f to 13f))drawCircle(color,1.3f,Offset(x,y))}
                "gear"->{drawCircle(color,4.4f,Offset(12f,12f),style=stroke);path{
                    for(i in 0..31){val angle=(i*2.0*Math.PI/32.0);val radius=if(i%4==0||i%4==1)11f else 8.2f;val x=12f+(kotlin.math.cos(angle)*radius).toFloat();val y=12f+(kotlin.math.sin(angle)*radius).toFloat();if(i==0)moveTo(x,y)else lineTo(x,y)};close()}}
                "play"->drawPath(Path().apply{moveTo(8f,4f);lineTo(20f,12f);lineTo(8f,20f);close()},color)
                "block"->{drawCircle(color,9.5f,Offset(12f,12f),style=stroke);line(5f,5f,19f,19f)}
                "speaker"->{path{moveTo(2f,9f);lineTo(7f,9f);lineTo(12f,4f);lineTo(12f,20f);lineTo(7f,15f);lineTo(2f,15f);close()};drawArc(color,-65f,130f,false,Offset(7f,5f),Size(12f,14f),style=stroke);drawArc(color,-65f,130f,false,Offset(4f,1f),Size(18f,22f),style=stroke)}
                "help"->{drawCircle(color,10f,Offset(12f,12f),style=stroke);path{moveTo(9f,8f);quadraticBezierTo(10f,5f,13f,6f);quadraticBezierTo(17f,8f,13f,11f);lineTo(12f,14f)};drawCircle(color,1.2f,Offset(12f,18f))}
            }
        }
    }
}
