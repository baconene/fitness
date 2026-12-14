package com.baconologies.fitbakes

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal object SystemMotion {
    val Out=CubicBezierEasing(.23f,1f,.32f,1f)
    const val PressMs=140
    const val StateMs=220
    const val ProgressMs=250
    fun pressScale(pressed:Boolean,motion:Boolean)=if(pressed&&motion).97f else 1f
}
internal fun rarityToneName(rarity:String):String=when(rarity.trim().lowercase(Locale.ROOT)){
    "legendary","mythic"->"gold"
    "epic"->"violet"
    "rare"->"blue"
    "uncommon"->"green"
    else->"neutral"
}
internal fun rarityTone(rarity:String):Color=when(rarityToneName(rarity)){
    "gold"->Color(0xFFFFD48B)
    "violet"->Color(0xFFB5A0FF)
    "blue"->Color(0xFF83C8FF)
    "green"->Color(0xFF6BE0AE)
    else->Color(0xFFB6C4DB)
}

@Composable internal fun SystemAction(label:String,onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,tone:Color=Color(0xFF83E9FF),motion:Boolean=ValueAnimator.areAnimatorsEnabled(),secondary:Boolean=false,compact:Boolean=false,a11yLabel:String?=null){
    val source=remember{MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val scale=animateFloatAsState(SystemMotion.pressScale(pressed,motion),if(motion)tween(SystemMotion.PressMs,easing=SystemMotion.Out)else snap(),label="action press")
    Button(onClick=onClick,enabled=enabled,interactionSource=source,modifier=modifier.sizeIn(minWidth=GlassStyle.TouchTargetDp.dp,minHeight=GlassStyle.TouchTargetDp.dp).then(if(a11yLabel!=null)Modifier.semantics{contentDescription=a11yLabel}else Modifier).graphicsLayer{scaleX=scale.value;scaleY=scale.value}.glassAction(tone,enabled,secondary),shape=RoundedCornerShape(GlassStyle.ButtonRadiusDp.dp),contentPadding=PaddingValues(horizontal=if(compact)8.dp else 16.dp,vertical=10.dp),colors=ButtonDefaults.buttonColors(containerColor=Color.Transparent,contentColor=if(secondary)tone else Color(0xFF080C19),disabledContainerColor=Color.Transparent,disabledContentColor=Color(0xFFA8B6D0))){Text(label,fontWeight=FontWeight.SemiBold,fontSize=14.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center)}
}

@Composable internal fun SystemTextAction(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,contentPadding:PaddingValues=PaddingValues(horizontal=8.dp,vertical=8.dp),a11yLabel:String?=null,content:@Composable RowScope.()->Unit){
    // Never permit a caller to shrink the touch target or label inset.
    TextButton(onClick=onClick,enabled=enabled,modifier=modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).then(if(a11yLabel!=null)Modifier.semantics{contentDescription=a11yLabel}else Modifier),contentPadding=PaddingValues(horizontal=8.dp,vertical=8.dp),content=content)
}
@Composable internal fun SystemPanel(tone:Color=Color(0xFF83E9FF),ornate:Boolean=false,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().systemFrame(tone,ornate).padding(GlassStyle.PanelPaddingDp.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
}

@Composable internal fun SystemNotice(message:String,motion:Boolean,onDismiss:()->Unit,modifier:Modifier=Modifier){
    val shown=message.isNotBlank()
    val opacity=animateFloatAsState(if(shown)1f else 0f,if(motion)tween(SystemMotion.StateMs,easing=SystemMotion.Out)else snap(),label="notice")
    var last by remember{mutableStateOf("")}
    LaunchedEffect(message){if(shown)last=message}
    if(shown||opacity.value>.01f){
        val tone=Color(0xFFFFD48B)
        Row(modifier.fillMaxWidth().graphicsLayer{alpha=opacity.value;translationY=(1f-opacity.value)*-8.dp.toPx()}.systemFrame(tone,true).padding(GlassStyle.PanelPaddingDp.dp).semantics{liveRegion=LiveRegionMode.Polite},verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f).padding(vertical=7.dp)){Text("SYSTEM MESSAGE",fontSize=10.sp,letterSpacing=1.sp,color=tone);Text(if(shown)message else last,fontSize=13.sp,color=Color.White)}
            if(shown)SystemTextAction(onClick=onDismiss){Text("Dismiss",fontSize=12.sp,color=tone)}
        }
    }
}
