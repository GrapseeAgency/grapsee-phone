package com.grapsee.phone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Inline route replacing the invoking screen. Only short notices and confirmations use a sheet. */
@Composable internal fun PhoneWorkflowSurface(
    fullPage:Boolean, modifier:Modifier, onDismissRequest:()->Unit,
    title:@Composable ()->Unit, text:@Composable ()->Unit,
    confirmButton:@Composable ()->Unit,dismissButton:(@Composable ()->Unit)?=null
){
    if(!fullPage){
        PhoneSheet(onDismissRequest,title,text,confirmButton,dismissButton)
        return
    }
    val p=phonePalette()
    val focusManager=LocalFocusManager.current
    fun navigateBack(){focusManager.clearFocus(force=true);onDismissRequest()}
    BackHandler(onBack=::navigateBack)
    Column(modifier.fillMaxSize().background(p.page).testTag("phoneWorkflowPage")){
        Row(Modifier.fillMaxWidth().heightIn(min=69.dp).padding(start=5.dp,end=5.dp,top=5.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=::navigateBack,modifier=Modifier.semantics{contentDescription="Back"}){
                PhoneGlyph("back",p.muted,Modifier.size(22.dp))
            }
            Box(Modifier.weight(1f).padding(end=12.dp).semantics{heading()}){
                ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(color=p.ink,fontSize=17.5.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold)){title()}
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.TopCenter){
            Column(Modifier.widthIn(max=560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=14.5.dp,vertical=10.dp),
                verticalArrangement=Arrangement.spacedBy(11.dp)){
                val shape=RoundedCornerShape(12.dp)
                Surface(shape=shape,color=p.card,contentColor=p.ink,
                    modifier=Modifier.fillMaxWidth().shadow(1.dp,shape).border(.7.dp,p.border,shape)){
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(color=p.ink)){text()}
                    }
                }
            }
        }
        HorizontalDivider(color=p.border,thickness=.65.dp)
        Surface(color=p.card,modifier=Modifier.fillMaxWidth()){
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.CenterEnd){
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=8.dp),
                    horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

/** Compact editorial form row shared by local editors. The label stays visible,
 * the prompt is distinct and no example personal record is shown. */
@Composable internal fun PhoneTactileField(
    value:String,onValueChange:(String)->Unit,label:String,prompt:String,
    modifier:Modifier=Modifier,enabled:Boolean=true,keyboardOptions:KeyboardOptions=KeyboardOptions.Default,
    minLines:Int=1,maxLines:Int=1
){
    val p=phonePalette()
    var focused by remember {mutableStateOf(false)}
    Column(Modifier.fillMaxWidth().heightIn(min=44.dp).padding(horizontal=7.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Text(label,color=p.muted,fontSize=10.5.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium)
        BasicTextField(value,onValueChange,modifier=modifier.fillMaxWidth().onFocusChanged{focused=it.isFocused}
            .semantics{contentDescription=label},enabled=enabled,singleLine=maxLines==1,minLines=minLines,maxLines=maxLines,
            keyboardOptions=keyboardOptions,cursorBrush=SolidColor(p.accent),
            textStyle=TextStyle(color=if(enabled)p.ink else p.muted,fontSize=14.sp,lineHeight=19.sp),
            decorationBox={inner->
                Box(Modifier.fillMaxWidth().heightIn(min=24.dp)){
                    if(value.isEmpty())Text(prompt,color=p.muted,fontSize=14.sp,lineHeight=19.sp)
                    inner()
                }
            })
        HorizontalDivider(color=if(focused)p.accent else p.border,thickness=if(focused)1.dp else .55.dp)
    }
}

/** Filled action reserved for substantive editors, never an implicit confirmation. */
@Composable internal fun PhoneEditorAction(label:String,enabled:Boolean,onClick:()->Unit){
    Button(onClick=onClick,enabled=enabled,shape=RoundedCornerShape(9.dp),modifier=Modifier.heightIn(min=44.dp),
        contentPadding=PaddingValues(horizontal=20.dp,vertical=8.dp)){
        Text(label,fontSize=13.5.sp,lineHeight=18.sp,fontWeight=FontWeight.SemiBold)
    }
}
