package com.baconologies.fitbakes

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

private val signal=Color(0xFF8BEAFF)
private val pale=Color(0xFFE9F8FF)
private val faint=Color(0xFFABC4DC)
private val dark=Color(0xFF08152B)
private val frame=CutCornerShape(topStart=15.dp,bottomEnd=15.dp)

internal object SystemWindowMotion {
    const val EnterMs=240
    const val ExitMs=160
    fun scale(fraction:Float)=.96f+.04f*fraction.coerceIn(0f,1f)
}

/** Native modal window: focus, Back and outside dismissal stay platform-managed. */
@Composable internal fun SystemDialog(
    onDismissRequest:()->Unit,
    title:@Composable ()->Unit,
    text:@Composable ()->Unit,
    confirmButton:@Composable ()->Unit,
    dismissButton:(@Composable ()->Unit)?=null,
    caption:String="SYSTEM / NOTIFICATION",
    tone:Color=signal
){
    val motion=ValueAnimator.areAnimatorsEnabled()
    val progress=remember{Animatable(if(motion)0f else 1f)}
    val scope=rememberCoroutineScope()
    var closing by remember{mutableStateOf(false)}
    val dismiss by rememberUpdatedState(onDismissRequest)
    LaunchedEffect(motion){
        if(!closing){if(motion)progress.animateTo(1f,tween(SystemWindowMotion.EnterMs,easing=SystemMotion.Out))else progress.snapTo(1f)}
    }
    fun close(){
        if(closing)return
        closing=true
        scope.launch{
            if(motion)progress.animateTo(0f,tween(SystemWindowMotion.ExitMs,easing=SystemMotion.Out))else progress.snapTo(0f)
            dismiss()
        }
    }
    Dialog(onDismissRequest={close()},properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnBackPress=true,dismissOnClickOutside=true)){
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=16.dp),contentAlignment=Alignment.Center){
            val bodyLimit=(maxHeight-160.dp).coerceIn(80.dp,420.dp)
            Box(Modifier.widthIn(max=440.dp).fillMaxWidth().graphicsLayer{
                alpha=progress.value
                scaleX=SystemWindowMotion.scale(progress.value)
                scaleY=SystemWindowMotion.scale(progress.value)
                translationY=(1f-progress.value)*8.dp.toPx()
            }.semantics{paneTitle="System window"}){
                // The illumination is confined to the frame, not a continuous full-screen effect.
                Column(Modifier.fillMaxWidth().clip(frame)
                    .background(Brush.verticalGradient(listOf(Color(0xFF142F4C),dark,Color(0xFF0C1D34))))
                    .border(1.dp,Brush.linearGradient(listOf(tone,Color(0xFF426884),tone.copy(alpha=.7f))),frame)
                    .padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Canvas(Modifier.size(22.dp)){
                            val cx=size.width/2;val cy=size.height/2;val r=size.width*.42f
                            drawLine(tone,Offset(cx,cy-r),Offset(cx+r,cy),2.dp.toPx())
                            drawLine(tone,Offset(cx+r,cy),Offset(cx,cy+r),2.dp.toPx())
                            drawLine(tone,Offset(cx,cy+r),Offset(cx-r,cy),2.dp.toPx())
                            drawLine(tone,Offset(cx-r,cy),Offset(cx,cy-r),2.dp.toPx())
                            drawCircle(tone,2.dp.toPx(),Offset(cx,cy))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(caption,color=tone,fontSize=10.sp,letterSpacing=1.5.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                        TextButton(onClick={close()},enabled=!closing,contentPadding=PaddingValues(4.dp)){Text("Close",color=tone,fontSize=12.sp)}
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Brush.horizontalGradient(listOf(tone, tone.copy(alpha=.15f),Color.Transparent))))
                    CompositionLocalProvider(LocalContentColor provides pale){
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall.copy(fontWeight=FontWeight.Bold)){title()}
                    }
                    CompositionLocalProvider(LocalContentColor provides pale){
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium){
                            Box(Modifier.fillMaxWidth().heightIn(max=bodyLimit).verticalScroll(rememberScrollState())){text()}
                        }
                    }
                    HorizontalDivider(color=tone.copy(alpha=.28f))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
                        CompositionLocalProvider(LocalContentColor provides faint){dismissButton?.invoke()}
                        CompositionLocalProvider(LocalContentColor provides tone){confirmButton()}
                    }
                }
                Canvas(Modifier.matchParentSize()){
                    val corner=15.dp.toPx();val len=34.dp.toPx();val stroke=2.dp.toPx()
                    drawLine(tone,Offset(corner,1f),Offset(corner+len,1f),stroke)
                    drawLine(tone,Offset(1f,corner),Offset(corner,1f),stroke)
                    drawLine(tone,Offset(1f,corner),Offset(1f,corner+len),stroke)
                    drawLine(tone,Offset(size.width-corner-len,size.height-1),Offset(size.width-corner,size.height-1),stroke)
                    drawLine(tone,Offset(size.width-corner,size.height-1),Offset(size.width-1,size.height-corner),stroke)
                    drawLine(tone,Offset(size.width-1,size.height-corner),Offset(size.width-1,size.height-corner-len),stroke)
                    if(motion&&progress.value<.995f&&progress.value>0f&&!closing){
                        val y=size.height*progress.value
                        drawLine(Brush.horizontalGradient(listOf(Color.Transparent,tone.copy(alpha=.55f),Color.Transparent)),Offset(corner,y),Offset(size.width-corner,y),1.dp.toPx())
                    }
                }
            }
        }
    }
}
