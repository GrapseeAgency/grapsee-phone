package com.grapsee.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal data class PhonePalette(
    val page: Color, val card: Color, val chip: Color, val border: Color,
    val ink: Color, val muted: Color, val accent: Color, val badge: Color,
    val badgeInk: Color, val danger: Color
)
private val LocalPhonePaletteOverride=staticCompositionLocalOf<PhonePalette?>{null}
@Composable internal fun phonePalette(): PhonePalette = LocalPhonePaletteOverride.current ?: if (isSystemInDarkTheme()) PhonePalette(
    Color(0xFF17191D), Color(0xFF1E2025), Color(0xFF25282E), Color(0xFF40434A),
    Color(0xFFF3F4F7), Color(0xFFB1B8C4), Color(0xFF8CB0FF), Color(0xFF303B50), Color(0xFFBCD0F9), Color(0xFFFF9A99)
) else PhonePalette(
    Color(0xFFF6F5F0), Color(0xFFFCFBF7), Color(0xFFECE9E1), Color(0xFFDDD8CE),
    Color(0xFF171C29), Color(0xFF615C52), Color(0xFF255EE3), Color(0xFFE0E5EE), Color(0xFF4D5D77), Color(0xFFAD4843)
)

/** Measured warm-paper variations apply only to the new settings routes.
 * Preserve the original Home/dark colors and derive all app-controlled sheets
 * from the active surface. */
internal fun measuredSettingsPalette(base:PhonePalette,route:String,dark:Boolean):PhonePalette =
    if(dark)base else base.copy(
        page=when(route){"settings","sim-network","advanced","blocked-settings","spam-settings"->Color(0xFFF8F7F3);"recordings"->Color(0xFFF7F6F2);else->Color(0xFFFAF8F4)},
        card=if(route in setOf("settings","recordings","quick"))Color(0xFFFDFBF7) else Color(0xFFFEFDF9),
        chip=Color(0xFFF1EEE7),border=Color(0xFFDDD7CA),ink=Color(0xFF161B27),
        muted=Color(0xFF62594E),accent=Color(0xFF265DDA)
    )

@Composable internal fun PhoneSettingsTheme(route:String,content:@Composable ()->Unit){
    val base=phonePalette()
    val measured=measuredSettingsPalette(base,route,isSystemInDarkTheme())
    CompositionLocalProvider(LocalPhonePaletteOverride provides measured){PhoneTheme(content)}
}

/** Calendar Account reference: sampled 672x1456 paper #FAF9F5, card
 * #FEFDF9 and CTA #2760ED. The dark variant inherits Home exactly. */
internal fun measuredAccountPalette(base:PhonePalette,dark:Boolean):PhonePalette =
    if(dark)base else base.copy(page=Color(0xFFFAF9F5),card=Color(0xFFFEFDF9),
        chip=Color(0xFFF3F1EB),border=Color(0xFFDDD8CE),accent=Color(0xFF2760ED))

@Composable internal fun PhoneAccountTheme(content:@Composable ()->Unit){
    val base=phonePalette()
    val measured=measuredAccountPalette(base,isSystemInDarkTheme())
    CompositionLocalProvider(LocalPhonePaletteOverride provides measured){PhoneTheme(content)}
}

@Composable internal fun PhoneTheme(content: @Composable () -> Unit) {
    val p = phonePalette()
    val dark = isSystemInDarkTheme()
    val colors = if (dark) darkColorScheme(
        primary = p.accent, onPrimary = Color(0xFF142342), primaryContainer = p.badge,
        onPrimaryContainer = p.badgeInk, background = p.page, onBackground = p.ink,
        surface = p.card, onSurface = p.ink, onSurfaceVariant = p.muted,
        surfaceVariant = p.chip, secondaryContainer = p.chip, onSecondaryContainer = p.ink, outline = p.border, error = p.danger
    ) else lightColorScheme(
        primary = p.accent, onPrimary = Color.White, primaryContainer = p.badge,
        onPrimaryContainer = p.badgeInk, background = p.page, onBackground = p.ink,
        surface = p.card, onSurface = p.ink, onSurfaceVariant = p.muted,
        surfaceVariant = p.chip, secondaryContainer = p.chip, onSecondaryContainer = p.ink, outline = p.border, error = p.danger
    )
    val base = Typography()
    val typography = base.copy(
        headlineLarge=base.headlineLarge.copy(letterSpacing=0.sp), headlineMedium=base.headlineMedium.copy(letterSpacing=0.sp),
        titleLarge=base.titleLarge.copy(letterSpacing=0.sp), titleMedium=base.titleMedium.copy(letterSpacing=0.sp),
        titleSmall=base.titleSmall.copy(letterSpacing=0.sp),
        bodyLarge=base.bodyLarge.copy(letterSpacing=0.sp),bodyMedium=base.bodyMedium.copy(letterSpacing=0.sp),
        bodySmall=base.bodySmall.copy(letterSpacing=0.sp),
        labelLarge=base.labelLarge.copy(letterSpacing=0.sp),labelMedium=base.labelMedium.copy(letterSpacing=0.sp),
        labelSmall=base.labelSmall.copy(letterSpacing=0.sp)
    )
    MaterialTheme(colorScheme = colors,typography=typography, content = content)
}

/** Compact authored glyphs with one shared coordinate grid, not platform emoji/text marks. */
@Composable internal fun PhoneGlyph(name: String, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            fun line(x: Float,y: Float,xx: Float,yy: Float,width: Float=1.9f) =
                drawLine(color,Offset(x,y),Offset(xx,yy),width,StrokeCap.Round)
            fun poly(block: Path.() -> Unit) = drawPath(Path().apply(block),color)
            fun ring(x: Float,y: Float,r: Float) = drawCircle(color,r,Offset(x,y))
            when(name) {
                "menu" -> for (y in listOf(6.5f,12f,17.5f)) line(3f,y,21f,y,2.2f)
                "home" -> poly { moveTo(1.7f,10.9f); lineTo(12f,2.2f); lineTo(22.3f,10.9f); lineTo(19.4f,10.9f); lineTo(19.4f,21f); lineTo(14.4f,21f); lineTo(14.4f,14f); lineTo(9.6f,14f); lineTo(9.6f,21f); lineTo(4.6f,21f); lineTo(4.6f,10.9f); close() }
                "contacts" -> {
                    ring(9f,7f,4f); ring(17.5f,7.5f,3f)
                    poly { moveTo(1.2f,21f); lineTo(1.2f,18f); cubicTo(1.2f,12.7f,16.8f,12.7f,16.8f,18f); lineTo(16.8f,21f); close() }
                    poly { moveTo(16f,13.8f); cubicTo(20f,13.8f,23f,15.2f,23f,18.5f); lineTo(23f,21f); lineTo(18.5f,21f); lineTo(18.5f,18.5f); cubicTo(18.5f,16f,17.6f,14.6f,16f,13.8f); close() }
                }
                "keypad" -> {
                    for(y in listOf(4f,9.2f,14.4f)) for(x in listOf(6.8f,12f,17.2f)) ring(x,y,1.95f)
                    ring(12f,19.6f,1.95f)
                }
                "mic" -> {
                    drawRoundRect(color,Offset(9f,2f),Size(6f,12f),CornerRadius(3f))
                    drawArc(color,0f,180f,false,Offset(5.4f,5.5f),Size(13.2f,12.5f),style=Stroke(1.8f,cap=StrokeCap.Round))
                    line(12f,18f,12f,22f); line(9f,22f,15f,22f)
                }
                "phone" -> poly { moveTo(4f,2.5f); lineTo(9f,2.5f); lineTo(10.6f,7.8f); lineTo(7.6f,10.5f); cubicTo(9f,13.1f,10.9f,15f,13.5f,16.4f); lineTo(16.2f,13.4f); lineTo(21.5f,15f); lineTo(21.5f,20f); cubicTo(21.5f,21.1f,20.6f,21.7f,19.5f,21.6f); cubicTo(10f,20.5f,3.5f,14f,2.4f,4.6f); cubicTo(2.3f,3.4f,2.9f,2.5f,4f,2.5f); close() }
                "back" -> {line(15.5f,3.5f,7.5f,12f,2.4f);line(7.5f,12f,15.5f,20.5f,2.4f)}
                "overflow" -> for(y in listOf(5f,12f,19f)) ring(12f,y,1.7f)
                "message" -> {
                    drawPath(Path().apply{moveTo(3f,4f);lineTo(21f,4f);lineTo(21f,17f);lineTo(8f,17f);lineTo(3f,21f);close()},color,style=Stroke(1.8f))
                    for(y in listOf(8f,12f)) line(7f,y,17f,y,1.5f)
                }
                "video" -> {
                    drawRoundRect(color,Offset(2.5f,5f),Size(13.5f,14f),CornerRadius(1.8f),style=Stroke(1.8f))
                    drawPath(Path().apply{moveTo(16f,10f);lineTo(22f,6.5f);lineTo(22f,17.5f);lineTo(16f,14f)},color,style=Stroke(1.8f))
                }
                "delete" -> {
                    drawPath(Path().apply{moveTo(2f,12f);lineTo(8f,5f);lineTo(21.5f,5f);lineTo(21.5f,19f);lineTo(8f,19f);close()},color,style=Stroke(1.8f))
                    line(11f,9f,17f,15f);line(11f,15f,17f,9f)
                }
                "voicemail" -> {drawCircle(color,4.4f,Offset(6f,12f),style=Stroke(1.8f));drawCircle(color,4.4f,Offset(18f,12f),style=Stroke(1.8f));line(6f,16.4f,18f,16.4f,1.8f)}
                "reorder" -> {line(7f,20f,7f,4f);line(3.5f,7.5f,7f,4f);line(10.5f,7.5f,7f,4f);line(17f,4f,17f,20f);line(13.5f,16.5f,17f,20f);line(20.5f,16.5f,17f,20f)}
                "note" -> {
                    drawPath(Path().apply{moveTo(5f,2.5f);lineTo(14f,2.5f);lineTo(20f,8.5f);lineTo(20f,21.5f);lineTo(5f,21.5f);close()},color,style=Stroke(1.8f))
                    line(14f,2.5f,14f,8.5f);line(14f,8.5f,20f,8.5f);line(9f,12f,16f,12f);line(9f,16f,16f,16f)
                }
                "clock" -> {drawCircle(color,9f,Offset(12f,12f),style=Stroke(1.8f));line(12f,6f,12f,12f);line(12f,12f,16f,14.5f)}
                "star" -> poly {moveTo(12f,1.5f);lineTo(15.2f,8f);lineTo(22.4f,9f);lineTo(17.2f,14f);lineTo(18.5f,21.2f);lineTo(12f,17.7f);lineTo(5.5f,21.2f);lineTo(6.8f,14f);lineTo(1.6f,9f);lineTo(8.8f,8f);close()}
                "check" -> {line(4.5f,12f,9.5f,17f,2.2f);line(9.5f,17f,20f,6.5f,2.2f)}
                "info" -> {drawCircle(color,9f,Offset(12f,12f),style=Stroke(1.8f));ring(12f,7.2f,1.15f);line(12f,10.5f,12f,16.8f,1.9f)}
                "edit" -> {drawPath(Path().apply{moveTo(3f,16.8f);lineTo(16.5f,3.3f);lineTo(20.7f,7.5f);lineTo(7.2f,21f);lineTo(3f,21f);close()},color,style=Stroke(1.8f));line(14.6f,5.2f,18.9f,9.5f)}
                "mail" -> {drawRoundRect(color,Offset(2.5f,4.8f),Size(19f,14.4f),CornerRadius(1.4f),style=Stroke(1.8f));line(3.5f,6f,12f,13f);line(12f,13f,20.5f,6f)}
                "calendar" -> {drawRoundRect(color,Offset(3f,5f),Size(18f,16f),CornerRadius(1.4f),style=Stroke(1.8f));line(7f,2.5f,7f,7f);line(17f,2.5f,17f,7f);line(3f,10f,21f,10f);drawRoundRect(color,Offset(10f,13.5f),Size(5f,4f),CornerRadius(.6f))}
                "chevron" -> {line(8f,5f,15f,12f);line(15f,12f,8f,19f)}
                "close" -> {line(6f,6f,18f,18f,2.2f);line(6f,18f,18f,6f,2.2f)}
                "share" -> {ring(6f,12f,2.5f);ring(18f,5f,2.5f);ring(18f,19f,2.5f);line(8f,10.7f,16f,6.3f);line(8f,13.3f,16f,17.7f)}
                "plus" -> {line(12f,5f,12f,19f); line(5f,12f,19f,12f)}
                "down" -> {line(6f,9f,12f,15f);line(12f,15f,18f,9f)}
                "in", "out" -> {
                    if (name=="in") {line(19f,5f,5f,19f);line(5f,19f,5f,9f);line(5f,19f,15f,19f)}
                    else {line(5f,19f,19f,5f);line(19f,5f,9f,5f);line(19f,5f,19f,15f)}
                }
                "block" -> {drawCircle(color,9f,Offset(12f,12f),style=Stroke(2f));line(6f,6f,18f,18f,2f)}
                "spam" -> {
                    poly { moveTo(8f,2f);lineTo(16f,2f);lineTo(22f,8f);lineTo(22f,16f);lineTo(16f,22f);lineTo(8f,22f);lineTo(2f,16f);lineTo(2f,8f);close() }
                    drawLine(Color.White,Offset(12f,6f),Offset(12f,13f),2f,StrokeCap.Round)
                    drawCircle(Color.White,1.15f,Offset(12f,17f))
                }
                "person" -> {ring(12f,7.2f,4.5f);poly {moveTo(3f,21f);lineTo(3f,18.7f);cubicTo(3f,12.9f,21f,12.9f,21f,18.7f);lineTo(21f,21f);close()}}
                "addperson" -> {ring(8f,6.7f,4f);poly {moveTo(0.5f,21f);lineTo(0.5f,18f);cubicTo(0.5f,12.5f,15.5f,12.5f,15.5f,18f);lineTo(15.5f,21f);close()};line(19f,8f,19f,16f);line(15f,12f,23f,12f)}
                else -> {drawCircle(color,8f,Offset(10f,10f),style=Stroke(2f));line(16f,16f,22f,22f)}
            }
        }
    }
}
@Composable private fun GlyphButton(icon: String, description: String, click: () -> Unit, tone: Color, sizeDp: Int = 44) {
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).clickable(role=Role.Button,onClick=click)
        .semantics { contentDescription=description }, contentAlignment=Alignment.Center) {
        PhoneGlyph(icon,tone,Modifier.size(23.dp))
    }
}

@Composable internal fun PhoneNavigation(tab: Int, onTab: (Int)->Unit) {
    val p=phonePalette()
    Column(Modifier.fillMaxWidth().background(p.page)) {
        HorizontalDivider(color=p.border, thickness=0.55.dp)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()) {
            listOf("Home" to "home", "Contacts" to "contacts", "Keypad" to "keypad").forEachIndexed { index, pair ->
                val tone=if(tab==index) p.accent else p.muted
                Column(Modifier.weight(1f).heightIn(min=62.dp).testTag("phoneTab_$index")
                    .selectable(tab==index, onClick={onTab(index)}, role=Role.Tab).padding(vertical=9.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    PhoneGlyph(pair.second,tone,Modifier.size(23.dp))
                    Text(pair.first,fontSize=11.5.sp,lineHeight=15.sp,letterSpacing=0.sp,color=tone,fontWeight=if(tab==index) FontWeight.Medium else FontWeight.Normal)
                }
            }
        }
    }
}

/** Transient rows mapped solely from the system call-log provider. */
data class DisplayCall(
    val number:String,val title:String,val detail:String,val carrier:String,val group:String,
    val initials:String,val outgoing:Boolean=false,val missed:Boolean=false,val spam:Boolean=false,
    val contact:Boolean=false,val actions:Boolean=false,
    val timestampMillis:Long=0L,val durationSeconds:Long=0L,val callType:Int=0
)

@Composable private fun CardFrame(modifier: Modifier=Modifier, radius:Int=12, vertical:Int=12, content:@Composable ColumnScope.()->Unit) {
    val p=phonePalette()
    val shape=RoundedCornerShape(radius.dp)
    Column(modifier.clip(shape).background(p.card).border(0.65.dp,p.border,shape).padding(horizontal=15.dp,vertical=vertical.dp),
        content=content)
}

@Composable private fun CircleBadge(initials:String, tone:Color, bg:Color, sizeDp:Int=34, icon:String?=null,outlined:Boolean=false) {
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).background(bg).then(if(outlined)Modifier.border(.65.dp,phonePalette().border,CircleShape)else Modifier),contentAlignment=Alignment.Center) {
        if(icon!=null) PhoneGlyph(icon,tone,Modifier.size((sizeDp*0.48f).dp))
        else Text(initials,color=tone,fontSize=(if(initials.length>2) 11 else (sizeDp*0.40f).toInt()).sp,lineHeight=16.sp,letterSpacing=0.sp,maxLines=1)
    }
}

@Composable internal fun HomeDashboard(
    modifier: Modifier, lines:List<SavedLine>, readable:Boolean, warning:String,
    onKeypad:()->Unit,onContacts:()->Unit,onUseNumber:(String)->Unit,onSaveNumber:(String)->Unit,
    onFavorites:()->Unit={},onHistory:(String)->Unit={},favoriteNumbers:List<String> = lines.map{it.number},
    onRecentCalls:()->Unit={},onSearch:(String)->Unit={},
    onVoicemail:()->Unit={},onCallingLines:()->Unit={},onBlocked:(String)->Unit={},onSafety:(String)->Unit={},onSettings:()->Unit={},returnToCall:(()->Unit)?=null,
    readiness:DialerReadiness?=null, requestDefault:(()->Unit)?=null,
    requestRoleInfo:(()->Unit)?=null,requestRoleHelp:(()->Unit)?=null,
    requestCalling:(()->Unit)?=null, requestHistory:(()->Unit)?=null,
    requestNotifications:(()->Unit)?=null, requestFullScreen:(()->Unit)?=null,
    nativeCalls:List<DisplayCall>?=null, historyLoading:Boolean=false,roleStatus:String="",
    flaggedNumbers:Set<String>?=null,onAccount:()->Unit=onContacts,onMenu:()->Unit=onAccount,
    onPermissions: (()->Unit)?=null
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    var panel by rememberSaveable { mutableStateOf("") }
    var blockNumber by remember { mutableStateOf("") }
    val p=phonePalette()
    val isDefault=readiness?.isDefault==true
    val focus=LocalFocusManager.current
    val saved=lines.filter { it.name.contains(query,true) || it.number.contains(query) }
    val localNames=lines.associateBy { it.number }
    val favoriteLines=favoriteNumbers.mapNotNull{localNames[it]}.filter { it.name.contains(query,true)||it.number.contains(query) }
    val source=nativeCalls?.map { entry ->
        localNames[entry.number]?.let { saved -> entry.copy(title=saved.name,initials=saved.name.take(1).uppercase(),contact=true,actions=false) } ?:entry
    }
    val missed=source?.count{it.missed} ?:0
    val filters=listOf("All",if(missed>0) "Missed [$missed]" else "Missed","Contacts","Non-spam","Spam","Voicemail")
    val calls=source.orEmpty().filter { c ->
        (c.title.contains(query,true)||c.number.contains(query)||c.detail.contains(query,true)) &&
            when(selected){1->c.missed;2->c.contact;3->false;4->flaggedNumbers?.contains(c.number)==true;5->false;else->true}
    }
    Column(modifier.background(p.page)) {
        Row(Modifier.padding(start=15.dp,end=15.dp,top=9.dp,bottom=15.dp).fillMaxWidth()
            .clip(CircleShape).background(p.card).border(0.65.dp,p.border,CircleShape)
            .heightIn(min=49.dp).padding(horizontal=3.dp),verticalAlignment=Alignment.CenterVertically) {
            GlyphButton("menu","Phone menu",{focus.clearFocus();onMenu()},p.muted)
            Box(Modifier.weight(1f).heightIn(min=44.dp).clickable(role=Role.Button){onSearch(query)}
                .semantics{contentDescription="Search contacts and call log"},contentAlignment=Alignment.CenterStart) {
                Text("Search contacts & call log…",color=p.muted,fontSize=13.sp,lineHeight=17.sp,letterSpacing=0.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            GlyphButton("mic","Voice search",{focus.clearFocus();panel="voice"},p.muted,38)
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(role=Role.Button){focus.clearFocus();onAccount()}
                .semantics {contentDescription="Phone profile"},contentAlignment=Alignment.Center) {
                CircleBadge("",p.badgeInk,p.badge,28,"person")
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=15.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            filters.forEachIndexed { index,title ->
                val active=index==selected
                val chip=RoundedCornerShape(8.dp)
                Row(Modifier.clip(chip).background(if(active) p.accent else p.chip)
                    .border(0.65.dp,if(active) p.accent else p.border,chip)
                    .selectable(active,onClick={if(index==5)onVoicemail() else {selected=index;focus.clearFocus()}},role=Role.Tab).heightIn(min=27.dp)
                    .padding(horizontal=9.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    if(index==4) PhoneGlyph("spam",if(active) Color.White else p.muted,Modifier.size(12.dp))
                    Text(title,color=if(active) Color.White else p.muted,fontSize=12.sp,lineHeight=15.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top=14.dp,start=15.dp,end=15.dp,bottom=76.dp)) {
                CardFrame(Modifier.fillMaxWidth(),vertical=9) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min=26.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            Text("Favorites",fontSize=12.5.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium,color=p.ink,
                                modifier=Modifier.testTag("phone-home-favorites").clickable(role=Role.Button,onClick=onFavorites))
                            Box(Modifier.size(28.dp).clickable(role=Role.Button){expanded=!expanded}
                                .semantics{contentDescription=if(expanded) "Collapse favorites" else "Expand favorites"},contentAlignment=Alignment.Center) {
                                PhoneGlyph("down",p.muted,Modifier.size(12.dp))
                            }
                        }
                        Row(Modifier.clickable(onClick=onFavorites,role=Role.Button).heightIn(min=26.dp).padding(start=8.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            PhoneGlyph("plus",p.muted,Modifier.size(13.dp));Text("Add",fontSize=12.sp,lineHeight=16.sp,color=p.muted)
                        }
                    }
                    if(expanded) {
                        if(favoriteLines.isEmpty()) Box(Modifier.fillMaxWidth().heightIn(min=34.dp),contentAlignment=Alignment.CenterStart) {
                            Text(if(readable) "No favorites yet" else if(warning.isBlank()) "Loading saved numbers…" else "Saved numbers unavailable",color=p.muted,fontSize=12.sp,lineHeight=16.sp)
                        }
                        else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(15.dp)) {
                            favoriteLines.forEach { line ->
                                Row(Modifier.clickable(role=Role.Button){onUseNumber(line.number)}.heightIn(min=34.dp),
                                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    CircleBadge(line.name.trim().take(1).uppercase(),p.badgeInk,p.badge,24)
                                    Text(line.name,color=p.ink,fontSize=12.sp,lineHeight=16.sp,maxLines=1)
                                }
                            }
                        }
                    }
                }
                if(returnToCall!=null) CardFrame(Modifier.fillMaxWidth().padding(top=9.dp)) {
                    TextButton(onClick=returnToCall,contentPadding=PaddingValues(0.dp)){PhoneGlyph("phone",p.accent,Modifier.size(17.dp));Spacer(Modifier.width(7.dp));Text("Return to call")}
                }
                if(readiness!=null) PhoneSetupCard(readiness,roleStatus, requestDefault,requestCalling,
                    requestHistory,requestNotifications,requestFullScreen,Modifier.padding(top=9.dp),requestRoleInfo=requestRoleInfo,requestRoleHelp=requestRoleHelp,compactReview=onPermissions)
                if(warning.isNotEmpty()) Text(warning,color=p.danger,fontSize=12.sp,modifier=Modifier.padding(vertical=8.dp))
                if(selected==2 && saved.isNotEmpty()) {
                    Text("Saved contacts",color=p.ink,fontWeight=FontWeight.Medium,fontSize=13.sp,modifier=Modifier.padding(top=17.dp,bottom=8.dp,start=14.dp))
                    saved.forEach { line ->
                        CardFrame(Modifier.fillMaxWidth().padding(bottom=4.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                CircleBadge(line.name.take(1).uppercase(),p.badgeInk,p.badge)
                                Column(Modifier.weight(1f).padding(start=14.dp)) {Text(line.name,color=p.ink,fontWeight=FontWeight.Medium);Text(line.number,color=p.muted,fontSize=12.sp)}
                                GlyphButton("phone","Review number",{onUseNumber(line.number)},p.badgeInk)
                            }
                        }
                    }
                }
                if(calls.isNotEmpty()) {
                    if(selected==4)Text("Your local flags only. These numbers are not verified spam.",color=p.muted,fontSize=12.sp,modifier=Modifier.padding(top=12.dp))
                    calls.groupBy{it.group}.entries.forEachIndexed { index,(group,entries)->
                        Row(Modifier.fillMaxWidth().padding(start=15.dp,top=17.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(group,color=p.ink,fontWeight=FontWeight.Medium,fontSize=13.sp,modifier=Modifier.weight(1f).semantics{heading()})
                            if(index==0) Text("See all",color=p.accent,fontSize=12.sp,
                                modifier=Modifier.clickable(role=Role.Button,onClick=onRecentCalls).padding(horizontal=4.dp,vertical=4.dp))
                        }
                        entries.forEach { entry ->
                            CallCard(entry,onUseNumber,onSaveNumber,{blockNumber=entry.number;panel="block"},{onHistory(entry.number)})
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                } else if(selected!=2 || saved.isEmpty()) {
                    Text(if(query.isNotBlank()) "Search results" else if(selected==0) "Recent calls" else filters[selected],color=p.ink,fontWeight=FontWeight.Medium,fontSize=13.sp,
                        modifier=Modifier.padding(start=15.dp,top=17.dp,bottom=8.dp).semantics{heading()})
                    CardFrame(Modifier.fillMaxWidth()) {
                        val title=when {
                            selected==3 -> "Spam classification unavailable"
                            source!=null && selected==0 -> "No recent calls"
                            source!=null && selected in 1..2 -> "No matching calls"
                            selected==5 -> "Carrier voicemail"
                            selected==4 && flaggedNumbers==null -> "Local flags unavailable"
                            selected==4 && source==null -> "Call history unavailable"
                            selected==4 -> "No matching locally flagged calls"
                            selected==2 -> "No saved contacts"
                            source!=null && query.isNotBlank() -> "No matching calls"
                            historyLoading -> "Loading call history…"
                            readiness?.canReadHistory==true -> "Call history unavailable"
                            else -> "Call history is off"
                        }
                        Text(title,color=p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
                        Spacer(Modifier.height(5.dp))
                        Text(when {
                            selected==5 -> "Check voicemail using your carrier’s supported service."
                            selected==3 -> "No verified non-spam classification service is available."
                            selected==4 -> "Only your manually flagged numbers can appear here. No automated classification is connected."
                            source!=null -> "Actual incoming, outgoing and missed calls recorded by Android appear here."
                            selected==2 -> "Save a name and number on the keypad to add it here."
                            historyLoading -> "Reading your device call log."
                            readiness?.canReadHistory==true -> "Android did not return the call log. Try again after checking phone permissions."
                            else -> "Enable call history in phone setup to show supported recent calls. Your saved numbers stay private in Grapsee."
                        },color=p.muted,fontSize=12.sp)
                        if(selected==5) TextButton(onClick=onVoicemail){Text("Open Voicemail")}
                        if(selected==4) TextButton(onClick={onSafety("")}){Text("Caller ID & Spam")}
                        if(selected==0) {
                            TextButton(onClick=onKeypad,contentPadding=PaddingValues(0.dp)) {Text("Open keypad")}
                            TextButton(onClick=onRecentCalls,contentPadding=PaddingValues(0.dp)) {Text("Recent Calls")}
                        }
                        if(query.isNotBlank() && saved.isNotEmpty()) TextButton(onClick={selected=2},contentPadding=PaddingValues(0.dp)) {Text("Show saved contacts")}
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end=15.dp,bottom=14.dp).size(52.dp).shadow(3.dp,CircleShape)
                .clip(CircleShape).background(Color(0xFF255EE3)).clickable(onClick=onKeypad,role=Role.Button)
                .semantics {contentDescription="Open keypad"},contentAlignment=Alignment.Center) {
                PhoneGlyph("keypad",Color.White,Modifier.size(30.dp))
            }
        }
    }
    if(panel.isNotEmpty()) {
        PhoneSheet(onDismissRequest={panel=""},title={Text(if(panel=="block")"Block or report" else "Voice search")},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    when(panel) {
                        "block" -> {
                            Text("Review a number block or a private local spam flag. Nothing is changed until you confirm.")
                            TextButton(onClick={panel="";onBlocked(blockNumber)}){Text("Review system block")}
                            TextButton(onClick={panel="";onSafety(blockNumber)}){Text("Flag locally as spam")}
                        }
                        else -> Text("Voice search is not enabled. Type a name or number to search.")
                    }
                }
            },confirmButton={TextButton(onClick={panel=""}){Text("Close")}})
    }
}

@Composable internal fun PhoneSetupCard(
    readiness:DialerReadiness,roleStatus:String,requestDefault:(()->Unit)?,requestCalling:(()->Unit)?,
    requestHistory:(()->Unit)?,requestNotifications:(()->Unit)?,requestFullScreen:(()->Unit)?,
    modifier:Modifier=Modifier,forKeypad:Boolean=false,requestRoleInfo:(()->Unit)?=null,requestRoleHelp:(()->Unit)?=null,
    compactReview:(()->Unit)?=null
) {
    val p=phonePalette()
    // Keep a small, persistent access status in the normal dashboard and keypad.
    // The dedicated permissions page retains every individual system consent action.
    val reviewAll=compactReview
    if(reviewAll!=null){
        val status: Triple<String,String,Pair<String,()->Unit>?>? = when {
            !readiness.isDefault -> Triple(
                if(roleStatus.isBlank())"Choose Grapsee as your phone app" else "Default phone access",
                if(roleStatus.isBlank())"Enable supported calling using Android’s role picker." else roleStatus,
                requestDefault?.let { (if(roleStatus.isBlank())"Set as default phone" else "Try again") to it })
            !readiness.canCall -> Triple("Calling access needed","Grapsee is your default phone. Enable calling when you’re ready.",requestCalling?.let{"Enable calling" to it})
            forKeypad -> null
            !readiness.canReadHistory -> Triple("Call history is off","Your device history is shown only after you enable access.",requestHistory?.let{"Enable call history" to it})
            !readiness.canNotify -> Triple("Call notifications are off","Enable supported incoming and ongoing call notices.",requestNotifications?.let{"Enable notifications" to it})
            !readiness.fullScreen -> Triple("Incoming call display","Android decides when full-screen incoming calls can open.",requestFullScreen?.let{"Review incoming calls" to it})
            else -> null
        }
        if(status!=null)CardFrame(modifier.fillMaxWidth(),vertical=8){
            Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                Box(Modifier.size(31.dp).clip(RoundedCornerShape(8.dp)).background(p.badge),contentAlignment=Alignment.Center){
                    PhoneGlyph("phone",p.badgeInk,Modifier.size(17.dp))
                }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text(status.first,fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.SemiBold,color=p.ink)
                    Text(status.second,fontSize=11.5.sp,lineHeight=15.sp,color=p.muted)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top=4.dp)){
                val stacked=maxWidth<285.dp||androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f
                @Composable fun primary(){
                    status.third?.let{(label,action)->
                        TextButton(onClick=action,contentPadding=PaddingValues(horizontal=5.dp)){Text(label,fontSize=12.sp)}
                    }
                }
                @Composable fun allPermissions(){
                    TextButton(onClick=reviewAll,contentPadding=PaddingValues(horizontal=5.dp)){
                        Text("Review all access",fontSize=12.sp,color=p.muted)
                        Spacer(Modifier.width(3.dp));PhoneGlyph("chevron",p.muted,Modifier.size(11.dp))
                    }
                }
                if(stacked)Column{primary();allPermissions()}
                else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){primary();allPermissions()}
            }
        }
        return
    }
    if(!readiness.isDefault) {
        CardFrame(modifier.fillMaxWidth(),vertical=9) {
            Text("Choose Grapsee as your phone app",fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium,color=p.ink)
            Text(if(roleStatus.isBlank()) "Use the system role picker to enable calling in Grapsee." else roleStatus,
                fontSize=12.sp,lineHeight=15.sp,color=p.muted)
            if(roleStatus.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("If Android displayed a restricted-settings warning, a downloaded APK may be subject to extra checks. Grapsee cannot override this protection. Your current phone app stays selected until Android grants the role.",
                    fontSize=12.sp,lineHeight=16.sp,color=p.muted)
                Text("Review only installations you trust.",fontSize=12.sp,lineHeight=15.sp,color=p.muted)
                requestRoleInfo?.let { TextButton(onClick=it,contentPadding=PaddingValues(0.dp)) { Text("Review app info") } }
                requestRoleHelp?.let { TextButton(onClick=it,contentPadding=PaddingValues(0.dp)) { Text("Android restricted-settings help") } }
            }
            requestDefault?.let { TextButton(onClick=it,contentPadding=PaddingValues(0.dp)) {Text(if(roleStatus.isBlank()) "Set as default phone" else "Try default-phone selection again")} }
        }
    } else if(forKeypad && !readiness.canCall) {
        CardFrame(modifier.fillMaxWidth(),vertical=9) {
            Text("Calling permission is required",fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium,color=p.ink)
            requestCalling?.let {TextButton(onClick=it,contentPadding=PaddingValues(0.dp)){Text("Enable calling")}}
        }
    } else if(!forKeypad && (!readiness.canCall || !readiness.canNotify || !readiness.fullScreen || !readiness.canReadHistory)) {
        CardFrame(modifier.fillMaxWidth(),vertical=9) {
            Text("Complete phone setup",fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium,color=p.ink)
            Text("Grapsee is your default phone. Enable the features you want.",fontSize=12.sp,lineHeight=15.sp,color=p.muted)
            if(!readiness.canCall) requestCalling?.let {TextButton(onClick=it,contentPadding=PaddingValues(0.dp)){Text("Enable calling")}}
            if(!readiness.canReadHistory) requestHistory?.let {TextButton(onClick=it,contentPadding=PaddingValues(0.dp)){Text("Enable call history")}}
            if(!readiness.canNotify) requestNotifications?.let {TextButton(onClick=it,contentPadding=PaddingValues(0.dp)){Text("Enable call notifications")}}
            if(!readiness.fullScreen) requestFullScreen?.let {TextButton(onClick=it,contentPadding=PaddingValues(0.dp)){Text("Enable full-screen incoming calls")}}
        }
    }
}

@Composable private fun CallCard(entry:DisplayCall,use:(String)->Unit,save:(String)->Unit,block:()->Unit,history:()->Unit) {
    val p=phonePalette()
    CardFrame(Modifier.fillMaxWidth()) {
        Row(verticalAlignment=Alignment.Top) {
            val solid=entry.contact
            Box(Modifier.clickable(enabled=DialRules.normalize(entry.number)!=null,role=Role.Button,onClick=history)) {
                CircleBadge(entry.initials,if(solid) Color.White else p.muted,if(solid) Color(0xFF147BBB) else p.chip,35,if(entry.spam) "spam" else null,outlined=!solid)
            }
            Column(Modifier.weight(1f).clickable(enabled=DialRules.normalize(entry.number)!=null,role=Role.Button,onClick=history)
                .semantics{contentDescription="Call history for ${entry.title}"}.padding(start=15.dp,end=5.dp)) {
                Text(entry.title,color=p.ink,fontSize=14.sp,lineHeight=17.sp,letterSpacing=0.sp,fontWeight=FontWeight.Medium)
                Row(Modifier.padding(top=3.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    PhoneGlyph(if(entry.outgoing) "out" else "in",if(entry.spam) p.danger else p.muted,Modifier.size(13.dp))
                    Text(entry.detail,color=p.muted,fontSize=12.sp,lineHeight=15.sp,letterSpacing=0.sp)
                }
                if(entry.carrier.isNotBlank()) Text(entry.carrier,color=p.muted,fontSize=11.sp,lineHeight=13.sp,letterSpacing=0.sp,modifier=Modifier.padding(top=5.dp)
                    .background(p.chip,RoundedCornerShape(5.dp)).padding(horizontal=6.dp,vertical=2.dp))
            }
            Box(Modifier.size(36.dp).clip(CircleShape).background(p.badge)
                .clickable(enabled=DialRules.normalize(entry.number)!=null,role=Role.Button){use(entry.number)}.semantics{contentDescription="Review number"},contentAlignment=Alignment.Center) {
                PhoneGlyph("phone",p.badgeInk,Modifier.size(22.dp))
            }
        }
        if(entry.actions && DialRules.normalize(entry.number)!=null) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top=12.dp)) {
                val narrow=maxWidth<280.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f
                @Composable fun actions() {
                    ActionPill("addperson","Add contact",{save(entry.number)})
                    ActionPill("block","Block or report",block)
                }
                if(narrow) Column(Modifier.padding(start=40.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){actions()}
                else Row(Modifier.padding(start=50.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)){actions()}
            }
        }
    }
}

@Composable private fun ActionPill(icon:String,label:String,onClick:()->Unit) {
    val p=phonePalette()
    Row(Modifier.clip(CircleShape).border(0.65.dp,p.border,CircleShape)
        .clickable(role=Role.Button,onClick=onClick).heightIn(min=30.dp).padding(horizontal=10.dp,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        PhoneGlyph(icon,p.muted,Modifier.size(15.dp));Text(label,fontSize=11.sp,lineHeight=14.sp,letterSpacing=0.sp,color=p.ink)
    }
}

@Composable internal fun PhoneSheet(
    onDismissRequest:()->Unit,title:@Composable ()->Unit,text:@Composable ()->Unit,
    confirmButton:@Composable ()->Unit,dismissButton:(@Composable ()->Unit)?=null
) {
    val p=phonePalette()
    Dialog(onDismissRequest=onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        val dialogView=LocalView.current
        SideEffect { (dialogView.parent as? DialogWindowProvider)?.window?.setDimAmount(0.40f) }
        Surface(modifier=Modifier.widthIn(max=480.dp).fillMaxWidth().padding(horizontal=24.dp),
            shape=RoundedCornerShape(22.dp),color=p.card,contentColor=p.ink,border=androidx.compose.foundation.BorderStroke(0.65.dp,p.border),shadowElevation=0.dp) {
            Column(Modifier.padding(20.dp).heightIn(max=480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(color=p.ink)){title()}
                ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(color=p.muted)){text()}
                HorizontalDivider(color=p.border,thickness=0.55.dp)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}
