package com.grapsee.phone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Account navigation uses the Calendar shell geometry and Phone's active Home palette.
 * Local My Card is not an account, mailbox, carrier identity, or synchronized address book. */
@Composable internal fun PhoneAccountPage(
    profile:LocalPhoneProfile, profileReady:Boolean, readiness:DialerReadiness?,
    lines:List<AvailableLine>, linesUnavailable:Boolean, onBack:()->Unit,
    onOpen:(String)->Unit, modifier:Modifier=Modifier
) {
    val p=phonePalette()
    val dark=isSystemInDarkTheme()
    val phoneStatus=when{
        readiness==null->"Unavailable"
        readiness.isDefault&&readiness.canCall->"Default · Calling allowed"
        readiness.isDefault->"Calling access required"
        else->"Not default"
    }
    AccountFrame("Account & Settings",onBack,modifier,"phone-account-page",
        help={onOpen("account-info")}) {
        AccountCard {
            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
                Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(p.badge),
                        contentAlignment=Alignment.Center){AccountMailMark(p.accent)}
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        Text("GrapMail account",
                            fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold,color=p.ink)
                        Text(if(profileReady)"Guest · Local Phone" else "Local profile status unavailable",fontSize=12.sp,lineHeight=17.sp,color=p.muted)
                        if(profileReady&&(profile.name.isNotBlank()||profile.email.isNotBlank()))
                            Text(listOf(profile.name,profile.email).filter{it.isNotBlank()}.joinToString(" · "),fontSize=12.sp,lineHeight=17.sp,color=p.muted)
                        Text("Phone is not linked. Saved numbers and calling preferences stay on this device.",
                            fontSize=12.sp,lineHeight=17.sp,color=p.muted)
                    }
                }
                AccountPrimary("Edit My Card","Manage your on-device name and email",enabled=profileReady,
                    onClick={onOpen("my-card")},tag="account-my-card")
                Box(Modifier.fillMaxWidth().heightIn(min=40.dp).clickable(role=Role.Button){onOpen("account-info")}
                    .padding(horizontal=6.dp,vertical=7.dp),contentAlignment=Alignment.Center){
                    Text("Account connection unavailable",color=p.muted,fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
                }
            }
        }
        AccountSection("PHONE SETTINGS"){
            AccountRow("Phone General Settings","Preferences","gear","Manage calling, sound and interface preferences",{onOpen("settings")},tag="account-general")
            AccountRow("SIM & Calling Line",if(linesUnavailable||readiness?.canCall!=true)"Review accounts" else "${lines.size} available","sim",
                "Calling lines, app routing and carrier settings",{onOpen("lines")},tag="account-lines")
            AccountRow("Appearance & Views",if(dark)"Dark · System" else "Light · System","palette",
                "Home theme, keypad size and accessibility",{onOpen("appearance")},tag="account-appearance")
            AccountRow("Default Phone & Permissions",phoneStatus,"phone",
                "System dialer, call history and notification access",{onOpen("permissions")},tag="account-permissions")
            AccountRow("Quick Responses & Gestures","Manage replies","message","Local reply templates and incoming gestures",{onOpen("quick")},tag="account-replies")
            AccountRow("Caller ID & Spam Protection","Local flags","shield","Private warnings and supported Android blocking",{onOpen("spam-settings")},tag="account-safety")
            AccountRow("Voicemail & Calling Services","Carrier managed","voicemail","Mailbox availability and calling services",{onOpen("voicemail")},last=true,tag="account-voicemail")
        }
        AccountSection("CLOUD SYNC PREFERENCES"){
            AccountRow("GrapMail connection","Unavailable","mail","Phone has no connected account or synchronization service.",
                {onOpen("account-info")},last=true,tag="account-sync")
        }
        AccountSection("DATA & PRIVACY"){
            AccountRow("Local-First Policy","On this device","shield","Saved numbers and preferences remain local",{onOpen("privacy")},tag="account-privacy")
            AccountRow("Export & Local Settings","Manage data","note","Review optional export and local preference reset",{onOpen("advanced")},tag="account-data")
            AccountRow("About Grapsee Phone","Version & support","info","Installed version and available capabilities",{onOpen("about")},last=true,tag="account-about")
        }
        AccountFooter("Local-first privacy. An internet connection is not required to use local Phone tools; calls still require supported carrier service.")
        PhoneBuildFooter()
    }
}

/** The Home hamburger is a real destination, not a long navigation sheet. */
@Composable internal fun PhoneMenuPage(readiness:DialerReadiness?,onBack:()->Unit,
    onOpen:(String)->Unit,modifier:Modifier=Modifier){
    AccountFrame("Phone",onBack,modifier,"phone-menu-page"){
        AccountSection("PHONE"){
            AccountRow("Recent Calls","Call history","clock","Review supported Android call records",{onOpen("recents")},tag="menu-recents")
            AccountRow("Favorites & Speed Dial","Local numbers","star","Manage your favorite contacts and assignments",{onOpen("favorites")},tag="menu-favorites")
            AccountRow("Saved contacts","On this device","contacts","Open your local saved numbers",{onOpen("contacts")},tag="menu-contacts")
            AccountRow("Keypad","Dial a number","keypad","Enter and review a number before calling",{onOpen("keypad")},tag="menu-keypad")
            AccountRow("Phone Search","Find","search","Search saved contacts and available history",{onOpen("search")},last=true,tag="menu-search")
        }
        AccountSection("CALLING & SAFETY"){
            AccountRow("Voicemail","Carrier managed","voicemail","Review mailbox availability",{onOpen("voicemail")},tag="menu-voicemail")
            AccountRow("SIM & Calling Line","App preferences","sim","Choose supported Android accounts and routing",{onOpen("lines")},tag="menu-lines")
            AccountRow("Blocked Numbers","Android blocklist","block","Review supported number blocking",{onOpen("blocked")},tag="menu-blocked")
            AccountRow("Caller ID & Spam","Local flags","shield","Manage your private warnings",{onOpen("safety")},last=true,tag="menu-safety")
        }
        AccountSection("SETTINGS"){
            AccountRow("Account & Settings","Local guest","person","Profile, preferences and privacy",{onOpen("account")},tag="menu-account")
            AccountRow("Phone Settings","Preferences","gear","Calling, audio and accessibility settings",{onOpen("settings")},tag="menu-settings")
            AccountRow(if(readiness?.isDefault==true)"Default Phone & Permissions" else "Set as default phone",
                if(readiness?.isDefault==true)"Granted" else "Review access","phone","See the Android role and feature permission controls",{onOpen("permissions")},last=true,tag="menu-permissions")
        }
        AccountFooter("Grapsee Phone · Local-first communication")
        PhoneBuildFooter()
    }
}

@Composable private fun PhoneBuildFooter(){
    val p=phonePalette()
    val context=androidx.compose.ui.platform.LocalContext.current
    val version=remember(context){
        runCatching{context.packageManager.getPackageInfo(context.packageName,0).versionName}.getOrNull()
    }
    if(!version.isNullOrBlank())Text("Grapsee Phone · Version $version",Modifier.fillMaxWidth().testTag("phone-installed-version"),
        color=p.muted,fontSize=10.5.sp,lineHeight=15.sp,textAlign=TextAlign.Center)
}

@Composable internal fun PhoneMyCardPage(
    profile:LocalPhoneProfile, ready:Boolean, busy:Boolean, warning:String,
    onSave:(LocalPhoneProfile)->Unit,onBack:()->Unit,modifier:Modifier=Modifier
) {
    val p=phonePalette()
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var email by rememberSaveable { mutableStateOf(profile.email) }
    var editingStarted by rememberSaveable { mutableStateOf(false) }
    var pendingSave by rememberSaveable { mutableStateOf(false) }
    var savedNotice by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(profile,ready){
        if(ready&&!editingStarted&&!pendingSave){name=profile.name;email=profile.email}
    }
    val candidate=LocalPhoneProfile(name,email).validated()
    val changed=name!=profile.name||email!=profile.email
    LaunchedEffect(busy,profile,pendingSave){
        if(pendingSave&&!busy){
            if(candidate==profile){editingStarted=false;savedNotice=true;name=profile.name;email=profile.email}
            pendingSave=false
        }
    }
    fun back(){if(busy)return;if(changed)discard=true else onBack()}
    BackHandler { back() }
    AccountFrame("Edit My Card",::back,modifier,"phone-my-card-page",footer={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)){
            AccountPrimary(if(busy)"Saving…" else "Save","Save only to this device",
                ready&&!busy&&!pendingSave&&changed&&candidate!=null,{candidate?.let{pendingSave=true;onSave(it)}},"my-card-save")
            Box(Modifier.fillMaxWidth().heightIn(min=44.dp).clickable(enabled=!busy,role=Role.Button,onClick=::back),contentAlignment=Alignment.Center){
                Text("Cancel",fontSize=12.sp,lineHeight=16.sp,color=p.muted,fontWeight=FontWeight.Medium)
            }
        }
    }){
        AccountCard {
            Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(p.badge),contentAlignment=Alignment.Center){
                    PhoneSettingGlyph("person",p.accent,Modifier.size(23.dp))
                }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Text(profile.name.ifBlank{"Local My Card"},color=p.ink,fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold)
                    Text("On this device · Optional",fontSize=11.sp,lineHeight=15.sp,color=p.muted)
                }
            }
        }
        AccountSection("PROFILE DETAILS"){
            Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                PhoneTactileField(name,{name=it.take(80);editingStarted=true;savedNotice=false},"Name","Enter your name",
                    enabled=ready&&!busy,modifier=Modifier.fillMaxWidth().testTag("my-card-name"))
                PhoneTactileField(email,{email=it.take(254);editingStarted=true;savedNotice=false},"Email (optional)","Enter an optional email",
                    enabled=ready&&!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email),modifier=Modifier.fillMaxWidth().testTag("my-card-email"))
                if(!ready)Text("Local profile could not be loaded. Reopen Phone before editing.",color=p.danger,fontSize=12.sp,modifier=Modifier.padding(7.dp))
                if(ready&&candidate==null)Text("Use a name up to 40 characters and a valid optional email address.",color=p.danger,fontSize=12.sp,modifier=Modifier.padding(7.dp))
                if(warning.isNotBlank())Text(warning,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(7.dp).semantics{liveRegion=LiveRegionMode.Polite})
                if(savedNotice)Text("My Card saved on this device.",color=p.accent,fontSize=12.sp,modifier=Modifier.padding(7.dp).semantics{liveRegion=LiveRegionMode.Polite})
            }
        }
        AccountFooter("This local name and email do not create an account, change your SIM or connect to device contacts.")
    }
    if(discard)PhoneSheet(onDismissRequest={discard=false},title={Text("Discard unsaved changes?")},
        text={Text("Your previously saved local profile will stay unchanged.")},
        confirmButton={TextButton(onClick={discard=false;onBack()}){Text("Discard")}},
        dismissButton={TextButton(onClick={discard=false}){Text("Keep editing")}})
}

@Composable internal fun PhonePermissionPage(readiness:DialerReadiness?,roleStatus:String,
    requestRole:(()->Unit)?,requestCalling:(()->Unit)?,requestHistory:(()->Unit)?,stopHistory:(()->Unit)?,
    requestNotifications:(()->Unit)?,requestFullScreen:(()->Unit)?,requestRoleInfo:(()->Unit)?,requestRoleHelp:(()->Unit)?,
    onBack:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette()
    val held=readiness?.isDefault==true
    AccountFrame("Default Phone & Permissions",onBack,modifier,"phone-permissions-page"){
        AccountCard{
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(if(held)"Grapsee is your default Phone app" else "Choose Grapsee as your phone app",color=p.ink,fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold)
                Text("Android controls the default phone role and permission prompts. You can keep using local tools without enabling either.",color=p.muted,fontSize=12.sp,lineHeight=17.sp)
                if(roleStatus.isNotBlank())Text(roleStatus,color=p.danger,fontSize=12.sp,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
                if(!held&&requestRole!=null)AccountPrimary("Choose default Phone","Opens Android’s role picker",true,requestRole,"permissions-role")
                if(requestRoleInfo!=null)TextButton(onClick=requestRoleInfo,modifier=Modifier.fillMaxWidth()){Text("Review app info in Android")}
                if(roleStatus.isNotBlank()&&requestRoleHelp!=null){
                    Text("If Android restricts a downloaded installation, Grapsee cannot override that protection.",fontSize=12.sp,color=p.muted)
                    TextButton(onClick=requestRoleHelp){Text("Android restricted-settings help")}
                }
            }
        }
        AccountSection("PHONE FEATURES"){
            PermissionRow("Calling","Submit reviewed numbers using Telecom",readiness?.canCall==true,if(held&&readiness?.canCall!=true)requestCalling else null,"Enable calling")
            PermissionRow("Call history","Read supported device records only while you opt in",readiness?.canReadHistory==true,
                if(held&&readiness?.canReadHistory!=true)requestHistory else null,"Enable call history",
                if(readiness?.canReadHistory==true)stopHistory else null,"Turn off call history")
            PermissionRow("Call notifications","Android delivers supported incoming and ongoing call notices",held&&readiness?.canNotify==true,
                if(held&&readiness?.canNotify!=true)requestNotifications else null,"Enable call notifications")
            PermissionRow("Full-screen incoming calls","Android controls when incoming calls may open full-screen",held&&readiness?.fullScreen==true,
                if(held&&readiness?.fullScreen!=true)requestFullScreen else null,"Review full-screen access",last=true)
        }
        AccountFooter("Nothing is granted automatically. Removing the phone role or history permission disables our history access and requires a new opt-in.")
    }
}

@Composable private fun PermissionRow(title:String,subtitle:String,granted:Boolean,enable:(()->Unit)?,enableLabel:String,
    disable:(()->Unit)?=null,disableLabel:String="",last:Boolean=false){
    val p=phonePalette()
    Column(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            PhoneSettingGlyph("shield",p.muted,Modifier.size(16.dp))
            Column(Modifier.weight(1f)){
                Text(title,color=p.ink,fontWeight=FontWeight.SemiBold,fontSize=12.8.sp,lineHeight=17.sp)
                Text(subtitle,color=p.muted,fontSize=11.sp,lineHeight=15.sp)
            }
            Text(if(granted)"Allowed" else "Off / unavailable",color=if(granted)p.accent else p.muted,fontSize=11.sp,textAlign=TextAlign.End)
        }
        if(enable!=null)TextButton(onClick=enable){Text(enableLabel)}
        if(disable!=null)TextButton(onClick=disable){Text(disableLabel)}
    }
    if(!last)HorizontalDivider(Modifier.padding(start=10.dp),thickness=.55.dp,color=p.border)
}

@Composable internal fun PhonePrivacyPage(readiness:DialerReadiness?,onOpen:(String)->Unit,onBack:()->Unit,modifier:Modifier=Modifier){
    AccountFrame("Privacy & Local Data",onBack,modifier,"phone-privacy-page"){
        AccountSection("LOCAL-FIRST POLICY"){
            AccountRow("Saved numbers & My Card","Local only","person","No device address-book connection or GrapMail sync.",null)
            AccountRow("Private flags & notes","Local only","shield","Manual flags do not report or classify numbers remotely.",null)
            AccountRow("System call history",if(readiness?.canReadHistory==true)"Opted in" else "Off / unavailable","clock",
                "View permission and opt-out controls",{onOpen("permissions")},last=true,tag="privacy-history")
        }
        AccountSection("MANAGE LOCAL DATA"){
            AccountRow("Export & Local Settings","Review options","note","Export only the supported fields you choose or reset local preferences.",{onOpen("advanced")},last=true,tag="privacy-export")
        }
        AccountFooter("Phone does not send call history, saved numbers, notes or settings to Grapsee. Export destinations are selected and controlled by you.")
    }
}

@Composable internal fun PhoneAppearancePage(interaction:PhoneInteractionState,ready:Boolean,busy:Boolean,warning:String,
    onChange:(PhoneInteractionState)->Unit,onOpen:(String)->Unit,onBack:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette()
    AccountFrame("Appearance & Views",onBack,modifier,"phone-appearance-page"){
        AccountSection("APPEARANCE"){
            AccountRow("Theme",if(isSystemInDarkTheme())"Dark · System" else "Light · System","palette","Phone follows Android’s active appearance across pages and overlays.",null)
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=10.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                PhoneSettingGlyph("keypad",p.muted,Modifier.size(16.dp))
                Column(Modifier.weight(1f)){
                    Text("Large keypad",color=p.ink,fontWeight=FontWeight.SemiBold,fontSize=12.8.sp)
                    Text("Increase dialing keys for easier touch.",color=p.muted,fontSize=11.sp)
                }
                Switch(checked=interaction.largeDialpad,onCheckedChange={onChange(interaction.copy(largeDialpad=it))},enabled=ready&&!busy,
                    modifier=Modifier.semantics{contentDescription="Large keypad"})
            }
        }
        if(warning.isNotBlank())Text(warning,fontSize=12.sp,color=p.danger)
        AccountSection("SOUNDS & ACCESSIBILITY"){
            AccountRow("Accessibility","Review","accessibility","Dialpad and supported system accessibility controls",{onOpen("accessibility")})
            AccountRow("Sounds & Vibration","Preferences","bell","Keypad tones and local haptic preferences",{onOpen("sounds")},last=true)
        }
        AccountFooter("App appearance follows the system theme; local keypad and interaction preferences stay on this device.")
    }
}

@Composable internal fun PhoneAccountInfoPage(onBack:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette()
    AccountFrame("About your Phone account",onBack,modifier,"phone-account-info-page"){
        AccountCard{Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Use Phone without an account",color=p.ink,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            Text("Grapsee Phone currently works with a local guest profile. A name and email in My Card are optional labels, not a signed-in identity or confirmed mailbox.",color=p.muted,fontSize=13.sp,lineHeight=18.sp)
            Text("No account connection, cloud sync, or background transfer is configured. System calling needs Android’s role, permissions and supported carrier service.",color=p.muted,fontSize=13.sp,lineHeight=18.sp)
        }}
        AccountFooter("Local features remain available without sign-in.")
    }
}

@Composable internal fun PhoneSaveNumberPage(number:String,name:String,exists:Boolean,full:Boolean,busy:Boolean,warning:String,
    onName:(String)->Unit,onSave:()->Unit,canSave:Boolean,onBack:()->Unit,modifier:Modifier=Modifier){
    val p=phonePalette()
    BackHandler { if(!busy)onBack() }
    AccountFrame(if(exists)"Edit saved number" else "Save number",onBack,modifier,"phone-save-number-page",footer={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)){
            AccountPrimary(if(busy)"Saving…" else "Save","Save to Grapsee Phone only",canSave&&!busy,onSave,"saved-number-save")
            TextButton(onClick=onBack,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Cancel")}
        }
    }){
        AccountCard{
            Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(p.badge),contentAlignment=Alignment.Center){
                    PhoneSettingGlyph("phone",p.accent,Modifier.size(23.dp))
                }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Text(number,color=p.ink,fontSize=18.sp,lineHeight=23.sp,fontWeight=FontWeight.SemiBold)
                    Text("Saved in Phone · Local only",color=p.muted,fontSize=11.sp,lineHeight=15.sp)
                }
            }
        }
        AccountSection("CONTACT NAME"){
            Column(Modifier.fillMaxWidth().padding(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                PhoneTactileField(name,onName,"Name","Enter a contact name",enabled=!busy,modifier=Modifier.fillMaxWidth().testTag("saved-number-name"))
                Text(if(full)"Your list is full. Remove a number first." else "Up to 40 characters. Saving again updates the name.",fontSize=12.sp,color=p.muted,modifier=Modifier.padding(horizontal=7.dp))
                if(warning.isNotBlank())Text(warning,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(horizontal=7.dp).semantics{liveRegion=LiveRegionMode.Polite})
            }
        }
        AccountFooter("No device contact is created, shared or synchronized by saving a number here.")
    }
}

@Composable private fun AccountFrame(title:String,onBack:()->Unit,modifier:Modifier,tag:String,help:(()->Unit)?=null,
    footer:(@Composable ()->Unit)?=null,content:@Composable ColumnScope.()->Unit){
    val p=phonePalette()
    Column(modifier.fillMaxSize().background(p.page).testTag(tag)){
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack,modifier=Modifier.size(44.dp).semantics{contentDescription="Back"}){
                PhoneSettingGlyph("back",p.muted,Modifier.size(19.dp))
            }
            Text(title,Modifier.weight(1f).semantics{heading()},color=p.ink,fontSize=19.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold)
            if(help!=null)IconButton(onClick=help,modifier=Modifier.size(44.dp).semantics{contentDescription="About accounts and local Phone"}){
                PhoneSettingGlyph("help",p.muted,Modifier.size(19.dp))
            }
        }
        HorizontalDivider(thickness=.7.dp,color=p.border)
        Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.TopCenter){
            Column(Modifier.widthIn(max=560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=13.dp),
                verticalArrangement=Arrangement.spacedBy(15.dp),content=content)
        }
        if(footer!=null){
            HorizontalDivider(thickness=.7.dp,color=p.border)
            Box(Modifier.fillMaxWidth().background(p.page).padding(horizontal=12.dp,vertical=8.dp),contentAlignment=Alignment.Center){
                Column(Modifier.widthIn(max=560.dp).fillMaxWidth()){footer()}
            }
        }
    }
}

private val accountShape=RoundedCornerShape(12.dp)
@Composable private fun AccountCard(content:@Composable ColumnScope.()->Unit){
    val p=phonePalette()
    Column(Modifier.fillMaxWidth().shadow(1.dp,accountShape).clip(accountShape).background(p.card)
        .border(.7.dp,p.border,accountShape),content=content)
}
@Composable private fun AccountSection(title:String,content:@Composable ColumnScope.()->Unit){
    val p=phonePalette()
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text(title,Modifier.padding(start=1.dp).semantics{heading()},fontSize=10.5.sp,lineHeight=14.sp,color=p.muted)
        AccountCard(content)
    }
}
@Composable private fun AccountRow(title:String,value:String,icon:String,subtitle:String?,action:(()->Unit)?,last:Boolean=false,tag:String=""){
    val p=phonePalette()
    var row=Modifier.fillMaxWidth()
    if(action!=null)row=row.clickable(role=Role.Button,onClick=action)
    if(tag.isNotBlank())row=row.testTag(tag)
    BoxWithConstraints(row.heightIn(min=48.dp).padding(horizontal=10.dp,vertical=6.dp)){
        val wide=maxWidth>=305.dp&&LocalDensity.current.fontScale<=1.15f
        val trail=maxWidth*.37f
        Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(7.dp)){
            PhoneSettingGlyph(icon,p.ink.copy(alpha=.85f),Modifier.padding(top=1.dp).size(16.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                if(wide)Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(title,Modifier.weight(1f),color=p.ink,fontSize=12.8.sp,lineHeight=17.sp,fontWeight=FontWeight.SemiBold)
                    Text(value,Modifier.widthIn(max=trail),color=p.muted,fontSize=11.5.sp,lineHeight=15.sp,textAlign=TextAlign.End)
                }else Text(title,color=p.ink,fontSize=12.8.sp,lineHeight=17.sp,fontWeight=FontWeight.SemiBold)
                if(subtitle!=null)Text(subtitle,color=p.muted,fontSize=11.sp,lineHeight=15.sp)
                if(!wide)Text(value,color=if(action!=null)p.accent else p.muted,fontSize=11.sp,lineHeight=15.sp)
            }
            if(action!=null)PhoneSettingGlyph("chevron",p.muted,Modifier.padding(top=2.dp).size(12.dp))
        }
    }
    if(!last)HorizontalDivider(Modifier.padding(start=10.dp),thickness=.55.dp,color=p.border)
}
@Composable private fun AccountPrimary(label:String,subtitle:String,enabled:Boolean,onClick:()->Unit,tag:String){
    val p=phonePalette()
    val textColor=if(enabled)MaterialTheme.colorScheme.onPrimary else p.muted
    Box(Modifier.fillMaxWidth().heightIn(min=47.dp).clip(RoundedCornerShape(9.dp))
        .background(if(enabled)p.accent else p.chip).testTag(tag)
        .clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=10.dp,vertical=8.dp),contentAlignment=Alignment.Center){
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(label,color=textColor,fontSize=13.5.sp,lineHeight=18.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
            Text(subtitle,color=textColor,fontSize=11.sp,lineHeight=15.sp,textAlign=TextAlign.Center)
        }
    }
}
/** Same authored paper-plane contour as Calendar's account card. */
@Composable private fun AccountMailMark(color:Color){
    Canvas(Modifier.size(23.dp)){
        val u=size.minDimension/24f
        drawPath(Path().apply{
            moveTo(2f*u,10.4f*u);lineTo(21.2f*u,3.5f*u);lineTo(15.2f*u,21.2f*u)
            lineTo(11.3f*u,13.7f*u);close()
        },color,style=Stroke(1.6f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))
        drawLine(color,Offset(11.3f*u,13.7f*u),Offset(20.6f*u,4.2f*u),1.6f*u,StrokeCap.Round)
    }
}

@Composable private fun AccountFooter(text:String){
    val p=phonePalette()
    Row(Modifier.fillMaxWidth().clip(accountShape).border(.7.dp,p.border,accountShape).background(p.chip).padding(horizontal=10.dp,vertical=9.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.Top){
        PhoneSettingGlyph("shield",p.accent,Modifier.size(15.dp))
        Text(text,color=p.muted,fontSize=11.sp,lineHeight=15.sp)
    }
}
