package com.grapsee.phone

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Entry-only polish for nonsensitive, static routes. Never retain or animate an outgoing
 * page; dial review, active calls, logs, contacts, profile and all editors remain immediate. */
internal fun softEntryRoute(key:String):Boolean =
    key in setOf("tool:menu","tool:appearance","tool:account-info","tool:about")

@Composable internal fun PhoneSoftEntry(
    key:String,allowMotion:Boolean,content:@Composable ()->Unit
){
    if(!softEntryRoute(key)){
        content()
        return
    }
    val enabled=allowMotion&&ValueAnimator.areAnimatorsEnabled()
    val progress=remember(key){Animatable(if(enabled)0f else 1f)}
    val offset=with(LocalDensity.current){3.dp.toPx()}
    LaunchedEffect(key,enabled){
        if(enabled)progress.animateTo(1f,tween(145,easing=FastOutSlowInEasing))
        else progress.snapTo(1f)
    }
    // Keep the same child composition if a real call arrives mid-entry.
    Box(Modifier.fillMaxSize().graphicsLayer{
        alpha=if(enabled)0.96f+0.04f*progress.value else 1f
        translationY=if(enabled)offset*(1f-progress.value) else 0f
    }) { content() }
}
