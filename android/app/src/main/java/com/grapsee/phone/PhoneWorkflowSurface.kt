package com.grapsee.phone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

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
    BackHandler(onBack=onDismissRequest)
    Column(modifier.fillMaxSize().background(p.page).testTag("phoneWorkflowPage")){
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onDismissRequest,modifier=Modifier.semantics{contentDescription="Back"}){
                PhoneGlyph("back",p.muted,Modifier.size(22.dp))
            }
            Box(Modifier.weight(1f).padding(end=12.dp).semantics{heading()}){
                ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(color=p.ink)){title()}
            }
        }
        HorizontalDivider(color=p.border,thickness=.7.dp)
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.TopCenter){
            Column(Modifier.widthIn(max=560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=13.dp),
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
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=8.dp),
                horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}
