package com.grapsee.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.telecom.PhoneAccountHandle
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.isSystemInDarkTheme

internal fun localKeypadTone(key:String):Int?=when(key){
            "0"->ToneGenerator.TONE_DTMF_0;"1"->ToneGenerator.TONE_DTMF_1;"2"->ToneGenerator.TONE_DTMF_2
            "3"->ToneGenerator.TONE_DTMF_3;"4"->ToneGenerator.TONE_DTMF_4;"5"->ToneGenerator.TONE_DTMF_5
            "6"->ToneGenerator.TONE_DTMF_6;"7"->ToneGenerator.TONE_DTMF_7;"8"->ToneGenerator.TONE_DTMF_8
            "9"->ToneGenerator.TONE_DTMF_9;"*"->ToneGenerator.TONE_DTMF_S;"#"->ToneGenerator.TONE_DTMF_P
            else->null
}

private data class Suggestion(val number:String,val title:String,val detail:String,val known:Boolean)

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun PhoneKeypad(
    modifier:Modifier, number:String, onNumber:(String)->Unit, feedback:String?, warning:String,
    editorFocus:FocusRequester,onEditorFocus:(Boolean)->Unit,
    saved:List<SavedLine>, history:List<DisplayCall>?,
    lines:List<AvailableLine>, selectedLine:PhoneAccountHandle?, onLine:(PhoneAccountHandle?)->Unit,
    canReview:Boolean, direct:Boolean, canSave:Boolean,
    onDigit:(String)->Unit,onLongDigit:(String)->Unit,onDelete:()->Unit,onClear:()->Unit,
    onReview:()->Unit,onSave:()->Unit,onSuggestion:(String)->Unit,
    onCallingLines:()->Unit={},
    interaction:PhoneInteractionState=PhoneInteractionState(),
    onSubpageChanged:(Boolean)->Unit={},
    setup:@Composable ()->Unit
) {
    val p=phonePalette()
    val context=LocalContext.current
    val view=LocalView.current
    val tone=remember(interaction.keypadTones){if(interaction.keypadTones)runCatching{ToneGenerator(AudioManager.STREAM_DTMF,35)}.getOrNull() else null}
    DisposableEffect(tone){onDispose{runCatching{tone?.stopTone();tone?.release()}}}
    fun tactile(){
        val effect=when(interaction.haptic){
            PhoneHaptic.OFF->null
            PhoneHaptic.SOFT->HapticFeedbackConstants.KEYBOARD_TAP
            PhoneHaptic.CRISP->if(Build.VERSION.SDK_INT>=30)HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        }
        effect?.let{view.performHapticFeedback(it)}
    }
    fun feedbackForDigit(key:String){
        tactile()
        // Android's local standardized DTMF stream only: never send tone to a live call.
        if(!interaction.keypadTones)return
        val allowed=runCatching {
            Settings.System.getInt(context.contentResolver,Settings.System.DTMF_TONE_WHEN_DIALING,0)==1 &&
                context.getSystemService(AudioManager::class.java)?.ringerMode==AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)
        if(!allowed)return
        val id=localKeypadTone(key)?:return
        runCatching{tone?.startTone(id,90)}
    }
    val keypadInk=if(interaction.largeDialpad)if(isSystemInDarkTheme())Color.White else Color(0xFF10141D) else p.ink
    val keyBorder=if(interaction.largeDialpad) p.muted else p.border
    val inspected=DialRules.inspect(number)
    val normalized=inspected.number
    val focusManager=LocalFocusManager.current
    val keypadScroll=rememberScrollState()
    var choosingLine by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(choosingLine){onSubpageChanged(choosingLine);onDispose{onSubpageChanged(false)}}
    val selected=lines.firstOrNull { it.handle==selectedLine }
    val suggestions=remember(number,saved,history) {
        val q=DialRules.normalize(number)
        if(q.isNullOrBlank() || q=="+" || q.length<2) emptyList()
        else {
            fun matches(n:String) = n.startsWith(q) || (!q.startsWith("+") && n.removePrefix("+").startsWith(q))
            val known=saved.associateBy{it.number}
            val results=linkedMapOf<String,Suggestion>()
            saved.filter{matches(it.number)}.forEach { line ->
                val latest=history?.firstOrNull{it.number==line.number}
                results[line.number]=Suggestion(line.number,line.name,latest?.detail.orEmpty(),true)
            }
            history.orEmpty().filter{it.number.isNotBlank() && matches(it.number) && DialRules.normalize(it.number)==it.number}
                .forEach { entry ->
                    if(entry.number !in results) results[entry.number]=Suggestion(entry.number,
                        known[entry.number]?.name?:entry.title,entry.detail,entry.contact || entry.number in known)
                }
            results.values.take(3)
        }
    }
    if(!choosingLine)BoxWithConstraints(modifier.background(p.page)) {
        val compact=maxWidth<340.dp
        val scale=LocalDensity.current.fontScale
        val keySize=minOf((if(interaction.largeDialpad)76.dp else 62.dp) * scale.coerceIn(1f,1.55f),(maxWidth-48.dp)/3)
        // Reference circle centers are x90,195,300 at width 390, not the
        // previous x81,195,309. Keep the cluster centered and bounded on tablets.
        val clusterWidth=minOf(maxWidth-24.dp,390.dp,maxOf(maxWidth*0.81f,keySize*3+18.dp))
        val upperHeight=maxOf(132.dp,minOf(310.dp,maxHeight-382.dp))
        Column(Modifier.fillMaxSize().verticalScroll(keypadScroll)) {
            Column(Modifier.fillMaxWidth().heightIn(min=upperHeight).padding(horizontal=15.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Spacer(Modifier.height(if(compact) 21.dp else 35.dp))
                BasicTextField(number,onNumber,
                    modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).focusRequester(editorFocus).onFocusChanged{onEditorFocus(it.isFocused)}
                        .semantics{contentDescription="Phone number"},
                    textStyle=TextStyle(color=p.ink,fontSize=if(compact) 27.sp else 31.sp,lineHeight=39.sp,letterSpacing=0.sp,textAlign=TextAlign.Center),
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true,cursorBrush=SolidColor(p.muted),
                    decorationBox={inner->Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                        if(number.isEmpty()) Text("Enter number",fontSize=25.sp,lineHeight=35.sp,color=p.muted,textAlign=TextAlign.Center)
                        inner()
                    }})
                Row(Modifier.padding(top=5.dp,bottom=9.dp).clip(RoundedCornerShape(8.dp)).background(p.chip)
                    .clickable(role=Role.Button){focusManager.clearFocus(force=true);choosingLine=true}.heightIn(min=28.dp).padding(horizontal=10.dp,vertical=5.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(selected?.label ?: "Choose calling line at review",fontSize=12.sp,lineHeight=15.sp,color=p.ink,fontWeight=FontWeight.Medium,maxLines=2)
                    PhoneGlyph("down",p.muted,Modifier.size(12.dp))
                }
                val hint=feedback?:when {
                    inspected.requiresInternationalFormat -> "Check the (0). Enter the international number exactly as it should be dialed."
                    number.contains('*') || number.contains('#') -> "Service codes are not supported. Enter a phone number to continue."
                    number.isNotEmpty() && normalized==null && number!="+" -> "Use 1–15 digits. Put + before the country code."
                    else -> null
                }
                if(hint!=null) Text(hint,modifier=Modifier.fillMaxWidth().padding(vertical=3.dp).semantics {
                    if(feedback!=null) liveRegion=LiveRegionMode.Polite
                },color=if(normalized==null && feedback==null) p.danger else p.muted,fontSize=12.sp,lineHeight=15.sp)
                if(warning.isNotBlank()) Text(warning,Modifier.fillMaxWidth().padding(vertical=3.dp).semantics{liveRegion=LiveRegionMode.Polite},
                    color=p.danger,fontSize=12.sp,lineHeight=15.sp)
                if(suggestions.isNotEmpty()) {
                    val shape=RoundedCornerShape(12.dp)
                    Column(Modifier.fillMaxWidth().padding(top=12.dp,bottom=10.dp).clip(shape).background(p.card).border(0.65.dp,p.border,shape)) {
                        suggestions.forEachIndexed { i,suggestion->
                            Row(Modifier.fillMaxWidth().clickable(role=Role.Button){onSuggestion(suggestion.number)}
                                .heightIn(min=62.dp).padding(horizontal=14.dp,vertical=10.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.size(36.dp).clip(CircleShape)
                                    .background(if(suggestion.known) Color(0xFF147BBB) else p.chip),contentAlignment=Alignment.Center) {
                                    if(suggestion.known) Text(suggestion.title.take(1).uppercase(),color=Color.White,fontSize=20.sp)
                                    else PhoneGlyph("phone",p.muted,Modifier.size(19.dp))
                                }
                                Column(Modifier.weight(1f).padding(start=14.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text(suggestion.title,color=p.ink,fontWeight=FontWeight.Medium,fontSize=14.sp,lineHeight=17.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                    if(suggestion.title!=suggestion.number) Text(suggestion.number,color=p.muted,fontSize=12.sp,lineHeight=15.sp)
                                    if(suggestion.detail.isNotBlank()) Text(suggestion.detail,color=p.muted,fontSize=11.5.sp,lineHeight=15.sp,maxLines=2)
                                }
                            }
                            if(i<suggestions.lastIndex) HorizontalDivider(Modifier.padding(start=64.dp),color=p.border,thickness=0.6.dp)
                        }
                    }
                }
                setup()
            }
            HorizontalDivider(color=p.border,thickness=0.55.dp)
            Column(Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).width(clusterWidth).padding(vertical=15.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                val legends=mapOf("2" to "A B C","3" to "D E F","4" to "G H I","5" to "J K L","6" to "M N O","7" to "P Q R S","8" to "T U V","9" to "W X Y Z","0" to "+")
                for(row in listOf(listOf("1","2","3"),listOf("4","5","6"),listOf("7","8","9"),listOf("*","0","#"))) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround) {
                        row.forEach { key ->
                            val description=key
                            val longAction:(()->Unit)?=if(key.all{it.isDigit()}) ({tactile();onLongDigit(key)}) else null
                            val presses=remember{MutableInteractionSource()}
                            val pressed by presses.collectIsPressedAsState()
                            val scale by animateFloatAsState(if(pressed&&android.animation.ValueAnimator.areAnimatorsEnabled())0.97f else 1f,
                                animationSpec=tween(if(pressed)75 else 125),label="keypad-press")
                            Column(Modifier.size(keySize).shadow(if(isSystemInDarkTheme())0.dp else 1.dp,CircleShape).clip(CircleShape).background(p.card).border(if(interaction.largeDialpad)1.4.dp else 0.65.dp,keyBorder,CircleShape)
                                .combinedClickable(enabled=number.length<80,role=Role.Button,onClick={feedbackForDigit(key);onDigit(key)},
                                    onLongClickLabel=when(key) {"0"->"International prefix plus";"1"->"Voicemail";in "2".."9"->"Speed dial $key";else->null},
                                    onLongClick=longAction,interactionSource=presses,indication=LocalIndication.current,hapticFeedbackEnabled=false)
                                .graphicsLayer{scaleX=scale;scaleY=scale}
                                .semantics {
                                    contentDescription=description
                                    if(key=="0") customActions=listOf(CustomAccessibilityAction("International prefix plus"){tactile();onLongDigit("0");true})
                                },
                                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                Text(key,color=keypadInk,fontSize=if(interaction.largeDialpad)30.sp else 25.sp,lineHeight=if(interaction.largeDialpad)34.sp else 29.sp,fontWeight=FontWeight.Medium,modifier=Modifier.clearAndSetSemantics{})
                                if(key=="1") PhoneGlyph("voicemail",p.muted,Modifier.size(15.dp).clearAndSetSemantics{})
                                else legends[key]?.let { Text(it,color=if(interaction.largeDialpad)keypadInk else p.muted,fontSize=if(interaction.largeDialpad)11.sp else 9.sp,lineHeight=if(interaction.largeDialpad)14.sp else 12.sp,letterSpacing=0.sp,modifier=Modifier.clearAndSetSemantics{}) }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top=2.dp),horizontalArrangement=Arrangement.SpaceAround,verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).border(0.65.dp,p.border,CircleShape)
                        .clickable(enabled=canSave,role=Role.Button,onClick={tactile();onSave()}).semantics{contentDescription="Save number"},
                        contentAlignment=Alignment.Center){
                        PhoneGlyph("addperson",if(canSave) p.muted else p.border,Modifier.size(22.dp))
                    }
                    val green=Color(0xFF1BB884)
                    Box(Modifier.size(51.dp).shadow(if(canReview) 2.dp else 0.dp,CircleShape).clip(CircleShape)
                        .background(if(canReview) green else p.chip)
                        .clickable(enabled=canReview,role=Role.Button,onClick={tactile();onReview()})
                        .semantics{contentDescription=if(direct) "Review call" else "Continue to phone"},contentAlignment=Alignment.Center) {
                        PhoneGlyph("phone",if(canReview) Color.White else p.muted,Modifier.size(28.dp))
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).border(0.65.dp,p.border,CircleShape)
                        .combinedClickable(enabled=number.isNotEmpty(),role=Role.Button,onClick={tactile();onDelete()},onLongClickLabel="Clear number",onLongClick={tactile();onClear()},interactionSource=null,indication=LocalIndication.current,hapticFeedbackEnabled=false)
                        .semantics{contentDescription="Delete last character";customActions=listOf(CustomAccessibilityAction("Clear number"){tactile();onClear();true})},
                        contentAlignment=Alignment.Center){
                        PhoneGlyph("delete",if(number.isNotEmpty()) p.muted else p.border,Modifier.size(21.dp))
                    }
                }
                if(number.isNotEmpty()) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                    TextButton(onClick=onClear,contentPadding=PaddingValues(horizontal=4.dp)) { Text("Clear number",fontSize=11.sp,color=p.muted) }
                }
            }
        }
    }
    if(choosingLine) PhoneWorkflowSurface(fullPage=true,modifier=modifier,onDismissRequest={choosingLine=false},title={Text("Calling line")},
        text={Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text("Choose an available system line. Android and your carrier control calling.")
            TextButton(onClick={onLine(null);choosingLine=false}) { Text("Ask at review"+if(selectedLine==null) " · Selected" else "") }
            lines.forEach { line ->
                TextButton(onClick={onLine(line.handle);choosingLine=false}) {Text(line.label+if(selectedLine==line.handle) " · Selected" else "")}
            }
            if(lines.isEmpty()) Text("No calling line labels are accessible on this device. The system will select the line where supported.")
            TextButton(onClick={choosingLine=false;onCallingLines()}){Text("SIM & Calling Line")}
        }},confirmButton={TextButton(onClick={choosingLine=false}){Text("Close")}})
}
