package com.baconologies.fitbakes

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// Original ornamental linework: luminous, rectangular glass window rather than a Material card.
internal fun Modifier.systemFrame(tone:Color=Color(0xFF83E9FF),ornate:Boolean=false)=drawBehind {
    val w=size.width;val h=size.height
    if(w<=12.dp.toPx()||h<=12.dp.toPx())return@drawBehind
    val inset=3.dp.toPx()
    val origin=Offset(inset,inset);val inner=Size(w-2*inset,h-2*inset)
    drawRect(Brush.verticalGradient(listOf(Color(0xF01B3854),Color(0xF0081729),Color(0xF0132D47))),origin,inner)
    // Layered strokes are inexpensive and avoid a full-screen blur.
    listOf(7f to .06f,4f to .15f,2f to .48f,1f to .98f).forEach{(width,alpha)->
        drawRect(tone.copy(alpha=alpha),origin,inner,style=Stroke(width.dp.toPx()))
    }
    val d=8.dp.toPx()
    drawRect(tone.copy(alpha=.20f),Offset(d,d),Size((w-2*d).coerceAtLeast(0f),(h-2*d).coerceAtLeast(0f)),style=Stroke(.7.dp.toPx()))
    val length=(if(ornate)29.dp else 18.dp).toPx().coerceAtMost(minOf(w,h)*.25f)
    for(sx in listOf(1f,-1f))for(sy in listOf(1f,-1f)){
        val x=if(sx>0)inset else w-inset;val y=if(sy>0)inset else h-inset
        fun point(a:Float,b:Float)=Offset(x+sx*a,y+sy*b)
        drawLine(tone,point(0f,0f),point(length,0f),2.dp.toPx())
        drawLine(tone,point(0f,0f),point(0f,length),2.dp.toPx())
        if(ornate){
            val p=Path().apply{
                moveTo(point(2f,2f).x,point(2f,2f).y)
                val c1=point(length*.85f,length*.10f);val c2=point(length*.18f,length*.85f);val e=point(length*.47f,length*.47f)
                cubicTo(c1.x,c1.y,c2.x,c2.y,e.x,e.y)
                val a=point(length*.8f,length*.18f);val b=point(length*.35f,length*.04f);val c=point(length*.18f,length*.20f)
                cubicTo(a.x,a.y,b.x,b.y,c.x,c.y)
                val q=point(length*.04f,length*.35f);val r=point(length*.18f,length*.8f)
                cubicTo(q.x,q.y,r.x,r.y,e.x,e.y)
            }
            drawPath(p,tone.copy(alpha=.9f),style=Stroke(1.dp.toPx()))
            drawCircle(tone.copy(alpha=.8f),1.4.dp.toPx(),point(length*.6f,length*.6f))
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
    ),shapes=Shapes(extraSmall=androidx.compose.foundation.shape.CutCornerShape(2.dp),small=androidx.compose.foundation.shape.CutCornerShape(4.dp),medium=androidx.compose.foundation.shape.CutCornerShape(6.dp),large=androidx.compose.foundation.shape.CutCornerShape(8.dp),extraLarge=androidx.compose.foundation.shape.CutCornerShape(10.dp)),content=content)
}
