package com.baconologies.fitbakes

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlin.math.*

private val ice=Color(0xFF83E9FF)
private val violet=Color(0xFFB5A0FF)
private val gold=Color(0xFFFFD48B)

@Composable fun SystemBackdrop(scroll:LazyListState,motion:Boolean){
    val offset by remember(scroll,motion){derivedStateOf{if(motion)scroll.firstVisibleItemIndex*190f+scroll.firstVisibleItemScrollOffset*.45f else 0f}}
    Canvas(Modifier.fillMaxSize()){
        drawRect(Brush.verticalGradient(listOf(Color(0xFF08111F),Color(0xFF10263A),Color(0xFF08111F))))
        val cx=size.width*.5f;val cy=size.height*.27f-(offset%size.height)*.24f
        drawCircle(Brush.radialGradient(listOf(ice.copy(alpha=.12f),Color.Transparent),Offset(cx,cy),size.width*.8f),size.width*.8f,Offset(cx,cy))
        for(i in 0..9){val x=size.width*i/9f;drawLine(ice.copy(alpha=.035f),Offset(cx,cy),Offset(x,size.height),1f)}
        for(i in 0..15){val y=(i*size.height/13f-offset*.36f)%size.height;drawLine(ice.copy(alpha=.035f),Offset(0f,y),Offset(size.width,y),1f)}
        for(i in 0..35){val x=((i*137)%997)/997f*size.width;val y=(((i*193)%991)/991f*size.height-offset*(.15f+i%3*.1f))%size.height;drawCircle(ice.copy(alpha=.24f),if(i%5==0)2.5f else 1.2f,Offset(x,if(y<0)y+size.height else y))}
    }
}

@Composable fun HunterLanding(data:JSONObject,motion:Boolean){
    val hunter=data.obj("hunter")
    val rank=hunter.clean("rank").ifBlank{"—"}
    val tone=if(rank=="S")gold else if(rank in listOf("A","B"))violet else ice
    val phase=if(motion){val transition=rememberInfiniteTransition(label="hunter atmosphere");transition.animateFloat(0f,360f,infiniteRepeatable(tween(18000,easing=LinearEasing)),label="orbit")}else remember{mutableStateOf(0f)}
    val xp=hunter.optInt("currentXp");val required=hunter.optInt("requiredXp")
    val xpProgress=animateFloatAsState(progressFraction(xp,required),if(motion)tween(SystemMotion.ProgressMs,easing=SystemMotion.Out)else snap(),label="hunter xp")
    val shape=CutCornerShape(topStart=18.dp,bottomEnd=18.dp)
    Box(Modifier.fillMaxWidth().heightIn(min=370.dp).systemFrame(tone,true)){
        Canvas(Modifier.matchParentSize()){
            val center=Offset(size.width*.5f,size.height*.49f);val r=min(size.width*.35f,size.height*.30f)
            drawCircle(Brush.radialGradient(listOf(tone.copy(alpha=.31f),Color.Transparent),center,r*1.4f),r*1.4f,center)
            drawCircle(tone.copy(alpha=.25f),r,center,style=Stroke(1.5f))
            rotate(phase.value,center){for(i in 0..15){val a=i*PI/8;val pos=Offset(center.x+cos(a).toFloat()*r,center.y+sin(a).toFloat()*r);drawCircle(tone.copy(alpha=.8f),if(i%4==0)4f else 2f,pos)}
                val sigil=Path().apply{moveTo(center.x,center.y-r);lineTo(center.x+r,center.y);lineTo(center.x,center.y+r);lineTo(center.x-r,center.y);close()};drawPath(sigil,tone.copy(alpha=.32f),style=Stroke(1.5f))}
            val cx=center.x;val cy=center.y;val u=r*.86f
            val coat=Path().apply{moveTo(cx-u*.19f,cy-u*.37f);lineTo(cx-u*.49f,cy-u*.14f);lineTo(cx-u*.72f,cy+u*.60f);lineTo(cx-u*.33f,cy+u*.46f);lineTo(cx-u*.26f,cy+u*.9f);lineTo(cx-u*.04f,cy+u*.9f);lineTo(cx,cy+u*.22f);lineTo(cx+u*.04f,cy+u*.9f);lineTo(cx+u*.26f,cy+u*.9f);lineTo(cx+u*.33f,cy+u*.46f);lineTo(cx+u*.72f,cy+u*.60f);lineTo(cx+u*.49f,cy-u*.14f);lineTo(cx+u*.19f,cy-u*.37f);close()}
            drawPath(coat,Brush.verticalGradient(listOf(Color(0xFF304B78),Color(0xFF080C19)),cy-u*.5f,cy+u));drawPath(coat,tone.copy(alpha=.09f),style=Stroke(8f));drawPath(coat,tone.copy(alpha=.19f),style=Stroke(4f));drawPath(coat,tone.copy(alpha=.75f),style=Stroke(1.3f))
            val hood=Path().apply{moveTo(cx,cy-u*.8f);lineTo(cx+u*.23f,cy-u*.52f);lineTo(cx+u*.15f,cy-u*.23f);lineTo(cx-u*.15f,cy-u*.23f);lineTo(cx-u*.23f,cy-u*.52f);close()}
            drawPath(hood,Color(0xFF080C19));drawPath(hood,tone.copy(alpha=.12f),style=Stroke(6f));drawPath(hood,tone.copy(alpha=.85f),style=Stroke(1.3f))
            drawLine(tone,Offset(cx-u*.12f,cy-u*.45f),Offset(cx-u*.03f,cy-u*.42f),3f);drawLine(tone,Offset(cx+u*.03f,cy-u*.42f),Offset(cx+u*.12f,cy-u*.45f),3f)
            drawLine(tone.copy(alpha=.7f),Offset(cx,cy-u*.14f),Offset(cx,cy+u*.17f),3f)
        }
        Column(Modifier.fillMaxWidth().heightIn(min=370.dp).padding(GlassStyle.PanelPaddingDp.dp),verticalArrangement=Arrangement.SpaceBetween){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.Top){
                Column(Modifier.weight(1f)){Text("PLAYER STATUS",color=ice,letterSpacing=2.sp,fontSize=11.sp);Text(hunter.clean("name").ifBlank{"Hunter"},fontSize=25.sp,fontWeight=FontWeight.Black);if(hunter.clean("title").isNotBlank())Text(hunter.clean("title"),color=violet,fontSize=12.sp)}
                Column(horizontalAlignment=Alignment.End){Text("RANK",color=ice,fontSize=10.sp);Text(rank,fontSize=38.sp,fontWeight=FontWeight.Black,color=tone)}
            }
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom){Text("LV. "+hunter.optInt("level"),fontSize=35.sp,fontWeight=FontWeight.Black,color=Color.White,modifier=Modifier.weight(1f));Text("$xp / $required XP",color=ice,fontSize=13.sp)}
                GlassProgress({xpProgress.value},Modifier.fillMaxWidth().height(6.dp),tone)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){data.obj("stats").rows("attributes").take(5).forEach{stat->Column(horizontalAlignment=Alignment.CenterHorizontally){Text(stat.clean("label"),fontSize=10.sp,color=ice);Text(stat.optInt("value").toString(),fontWeight=FontWeight.Bold,fontSize=15.sp)}}}
            }
        }
    }
}
