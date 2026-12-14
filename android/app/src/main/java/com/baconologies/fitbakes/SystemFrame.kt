package com.baconologies.fitbakes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal object GlassStyle {
    const val PanelRadiusDp=16f
    const val EdgeAlpha=.46f
    const val EdgeWidthDp=.65f
    const val ButtonRadiusDp=12f
    const val FrameInsetDp=6f
    const val ContentInsetDp=16f
    const val PanelPaddingDp=FrameInsetDp+ContentInsetDp
    const val ScreenPaddingDp=12f // 18dp to visible frame
    const val TouchTargetDp=48f
    const val ControlGapDp=8f
    fun useScrollableTraining(width:Float,height:Float,fontScale:Float)=width<360f||height<700f||fontScale>1.15f
    fun contrast(foreground:Int,background:Int):Double {
        fun luminance(rgb:Int):Double {
            fun linear(v:Int):Double {val x=v/255.0;return if(x<=.04045)x/12.92 else Math.pow((x+.055)/1.055,2.4)}
            return .2126*linear((rgb shr 16) and 255)+.7152*linear((rgb shr 8) and 255)+.0722*linear(rgb and 255)
        }
        val a=luminance(foreground);val b=luminance(background)
        return (maxOf(a,b)+.05)/(minOf(a,b)+.05)
    }
    fun progress(value:Float)=if(value.isFinite())value.coerceIn(0f,1f)else 0f
}

// Cached brushes and low-opacity stroke layers approximate bloom without
// full-screen blur or a constantly running animation.
internal fun Modifier.systemFrame(tone:Color=Color(0xFF83E9FF),ornate:Boolean=false)=drawWithCache {
    val inset=GlassStyle.FrameInsetDp.dp.toPx()
    val w=size.width;val h=size.height
    val origin=Offset(inset,inset)
    val inner=Size((w-2*inset).coerceAtLeast(0f),(h-2*inset).coerceAtLeast(0f))
    val r=GlassStyle.PanelRadiusDp.dp.toPx().coerceAtMost(inner.minDimension/2)
    val corner=CornerRadius(r)
    val glass=Brush.verticalGradient(listOf(Color(0xD91B3854),Color(0xE009182A),Color(0xD917344B)),inset,(h-inset).coerceAtLeast(inset+1f))
    val edge=Brush.linearGradient(listOf(tone.copy(alpha=GlassStyle.EdgeAlpha),tone.copy(alpha=.18f),tone.copy(alpha=.36f)),Offset(0f,0f),Offset(w,h))
    val mist=Brush.radialGradient(listOf(tone.copy(alpha=.075f),Color.Transparent),Offset(w*.18f,h*.13f),(maxOf(w,h)*.76f).coerceAtLeast(1f))
    val warm=Brush.radialGradient(listOf(tone.copy(alpha=.09f),Color.Transparent),Offset(w*.85f,h*.95f),(maxOf(w,h)*.55f).coerceAtLeast(1f))
    val innerInset=10.dp.toPx()
    val filigree=if(ornate) listOf(Offset(inset+r*.75f,inset+r*.35f),Offset(w-inset-r*.75f,inset+r*.35f),Offset(inset+r*.75f,h-inset-r*.35f),Offset(w-inset-r*.75f,h-inset-r*.35f),Offset(w/2,inset),Offset(w/2,h-inset)) else emptyList()
    onDrawBehind {
        if(inner.minDimension<=0f)return@onDrawBehind
        drawRoundRect(glass,origin,inner,corner)
        drawRoundRect(mist,origin,inner,corner)
        drawRoundRect(warm,origin,inner,corner)
        listOf(10f to .012f,7f to .020f,4f to .035f,2f to .045f).forEach{(width,alpha)->
            drawRoundRect(tone.copy(alpha=alpha),origin,inner,corner,style=Stroke(width.dp.toPx()))
        }
        drawRoundRect(edge,origin,inner,corner,style=Stroke(GlassStyle.EdgeWidthDp.dp.toPx()))
        if(w>2*innerInset&&h>2*innerInset){
            drawRoundRect(tone.copy(alpha=.065f),Offset(innerInset,innerInset),Size(w-2*innerInset,h-2*innerInset),CornerRadius((r-4.dp.toPx()).coerceAtLeast(0f)),style=Stroke(.5.dp.toPx()))
        }
        filigree.forEach{p->
            val d=2.dp.toPx()
            drawCircle(tone.copy(alpha=.09f),d*2.5f,p)
            val diamond=Path().apply{moveTo(p.x,p.y-d);lineTo(p.x+d,p.y);lineTo(p.x,p.y+d);lineTo(p.x-d,p.y);close()}
            drawPath(diamond,tone.copy(alpha=.72f))
        }
    }
}

internal fun Modifier.glassAction(tone:Color,enabled:Boolean,secondary:Boolean)=drawWithCache{
    val inset=2.dp.toPx()
    val inner=Size((size.width-2*inset).coerceAtLeast(0f),(size.height-2*inset).coerceAtLeast(0f))
    val top=Offset(inset,inset);val corner=CornerRadius(GlassStyle.ButtonRadiusDp.dp.toPx().coerceAtMost(inner.minDimension/2))
    val colors=when{
        !enabled->listOf(Color(0xFF233449),Color(0xFF1A293B))
        secondary->listOf(Color(0xFF18364B),Color(0xFF102438),Color(0xFF18364B))
        else->listOf(lerp(tone,Color.White,.10f),lerp(tone,Color(0xFF244E62),.18f))
    }
    val fill=Brush.verticalGradient(colors)
    val sheen=Brush.verticalGradient(listOf(Color.White.copy(alpha=if(enabled&&!secondary).06f else .02f),Color.Transparent,Color.Transparent))
    onDrawBehind{
        if(inner.minDimension<=0f)return@onDrawBehind
        if(enabled&&!secondary) listOf(4f to .025f,2f to .04f).forEach{(width,alpha)->drawRoundRect(tone.copy(alpha=alpha),top,inner,corner,style=Stroke(width.dp.toPx()))}
        drawRoundRect(fill,top,inner,corner)
        drawRoundRect(sheen,top,inner,corner)
        if(enabled&&secondary)drawRoundRect(lerp(tone,Color(0xFF18364B),.35f),top,inner,corner,style=Stroke(.75.dp.toPx()))
    }
}

internal fun Modifier.navHalo(tone:Color,selected:Boolean)=drawWithCache{
    val radius=size.width*.55f
    val brush=Brush.radialGradient(listOf(tone.copy(alpha=.22f),tone.copy(alpha=.075f),Color.Transparent),Offset(size.width/2,size.height/2),radius.coerceAtLeast(1f))
    onDrawBehind{
        if(selected){
            drawRoundRect(brush,cornerRadius=CornerRadius(size.height/2))
            drawRoundRect(tone.copy(alpha=.10f),cornerRadius=CornerRadius(size.height/2),style=Stroke(.6.dp.toPx()))
        }
    }
}

@Composable internal fun GlassProgress(progress:()->Float,modifier:Modifier=Modifier,tone:Color=Color(0xFF83E9FF)){
    val value=GlassStyle.progress(progress())
    androidx.compose.foundation.Canvas(modifier.semantics{progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f)}){
        val radius=CornerRadius(size.height/2)
        drawRoundRect(Color(0xFF2A4055),cornerRadius=radius)
        drawRoundRect(tone.copy(alpha=.13f),cornerRadius=radius,style=Stroke(.65.dp.toPx()))
        if(value>0f){
            val width=size.width*value
            val fill=Size(width,size.height)
            val end=Offset(width.coerceAtLeast(1f),size.height)
            drawRoundRect(tone.copy(alpha=.10f),size=fill,cornerRadius=radius,style=Stroke(3.dp.toPx()))
            drawRoundRect(Brush.linearGradient(listOf(tone.copy(alpha=.65f),lerp(tone,Color.White,.25f)),Offset.Zero,end),size=fill,cornerRadius=radius)
        }
    }
}

@Composable internal fun FitbakesTheme(content:@Composable ()->Unit){
    val ink=Color(0xFF080C19);val panel=Color(0xFF111F34);val cyan=Color(0xFF83E9FF);val white=Color(0xFFF0F5FF);val muted=Color(0xFFABC4DC)
    MaterialTheme(colorScheme=darkColorScheme(
        primary=cyan,onPrimary=ink,primaryContainer=Color(0xFF15374D),onPrimaryContainer=white,
        secondary=Color(0xFFB5A0FF),onSecondary=ink,secondaryContainer=Color(0xFF252B4D),onSecondaryContainer=white,
        tertiary=Color(0xFFFFD48B),onTertiary=ink,tertiaryContainer=Color(0xFF392F2A),onTertiaryContainer=white,
        background=ink,onBackground=white,surface=panel,onSurface=white,surfaceVariant=Color(0xFF172B44),onSurfaceVariant=muted,
        surfaceTint=Color.Transparent,surfaceDim=ink,surfaceBright=Color(0xFF213954),
        surfaceContainerLowest=ink,surfaceContainerLow=Color(0xFF0E1A2D),surfaceContainer=panel,
        surfaceContainerHigh=Color(0xFF172A42),surfaceContainerHighest=Color(0xFF213954),
        outline=Color(0xFF527A96),outlineVariant=Color(0xFF304963),inverseSurface=white,inverseOnSurface=ink,
        error=Color(0xFFFF9C9C),onError=ink
    ),shapes=Shapes(extraSmall=RoundedCornerShape(4.dp),small=RoundedCornerShape(8.dp),medium=RoundedCornerShape(12.dp),large=RoundedCornerShape(16.dp),extraLarge=RoundedCornerShape(20.dp)),content=content)
}
