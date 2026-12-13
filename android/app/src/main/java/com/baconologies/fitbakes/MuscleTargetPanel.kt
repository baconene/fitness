package com.baconologies.fitbakes

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

private val cyan=Color(0xFF83E9FF)
private val violet=Color(0xFFB5A0FF)
private val muted=Color(0xFFA8B6D0)
private val labels=linkedMapOf("chest" to "Chest","shoulders" to "Shoulders","biceps" to "Biceps","triceps" to "Triceps","forearms" to "Forearms","abs" to "Core","obliques" to "Obliques","upper_back" to "Upper Back","lats" to "Lats","lower_back" to "Lower Back","glutes" to "Glutes","quads" to "Quads","hamstrings" to "Hamstrings","calves" to "Calves")

internal fun muscleTargetState(key:String,primary:Set<String>,secondary:Set<String>):Int =
    if(key in primary)1 else if(key in secondary)2 else 0

private data class AnatomyPath(val path:Path,val key:String,val kind:String,val stroke:Color,val opacity:Float,val width:Float)
private data class Anatomy(val base:List<AnatomyPath>,val half:List<AnatomyPath>,val center:List<AnatomyPath>)
private fun decodeAnatomy(obj:JSONObject):Anatomy {
    fun read(name:String):List<AnatomyPath> = obj.rows(name).map{p->
        AnatomyPath(PathParser().parsePathString(p.getString("d")).toPath(),p.optString("muscle"),p.getString("kind"),
            Color(android.graphics.Color.parseColor(p.getString("stroke"))),p.optDouble("opacity",.3).toFloat(),p.optDouble("width",.7).toFloat())
    }
    return Anatomy(read("base"),read("half"),read("center"))
}
private fun JSONObject.muscles(name:String):Set<String>{
    val array=optJSONArray(name)?:return emptySet()
    return (0 until array.length()).map{array.optString(it)}.filter{it in labels}.toSet()
}

@Composable internal fun MuscleTargetPanel(data:JSONObject?,motion:Boolean){
    val context=LocalContext.current
    val figures=remember(context){runCatching{val json=context.assets.open("muscle-map.json").bufferedReader().use{JSONObject(it.readText())};decodeAnatomy(json.getJSONObject("front")) to decodeAnatomy(json.getJSONObject("back"))}.getOrNull()}
    val primary=data?.muscles("primary").orEmpty()
    val secondary=data?.muscles("secondary").orEmpty()-primary
    val focus=data?.clean("focusArea").orEmpty()
    SystemPanel(cyan,true){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Text("◎",color=cyan,fontSize=23.sp)
            Text("TODAY'S TARGET",fontSize=17.sp,fontWeight=FontWeight.Bold,color=Color.White,letterSpacing=1.sp)
        }
        if(data==null||focus.isBlank()){
            Text("Today's muscle targets are not available yet.",color=muted,fontSize=13.sp)
        }else{
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                Text("FOCUS AREA",color=muted,fontSize=11.sp,letterSpacing=1.sp)
                Text(focus.uppercase(),color=cyan,fontSize=14.sp,fontWeight=FontWeight.Bold)
            }
            if(figures!=null){
                val hasTargets=primary.isNotEmpty()||secondary.isNotEmpty()
                val pulse=if(motion&&hasTargets){
                    val transition=rememberInfiniteTransition(label="muscle aura")
                    transition.animateFloat(.65f,1f,infiniteRepeatable(tween(2400,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="target glow")
                }else remember{mutableStateOf(1f)}
                Row(Modifier.fillMaxWidth().height(252.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Figure(figures.first,primary,secondary,pulse,"Front",Modifier.weight(1f))
                    Figure(figures.second,primary,secondary,pulse,"Back",Modifier.weight(1f))
                }
            }else Text("Muscle illustration unavailable.",color=muted,fontSize=12.sp)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                Legend("Primary",cyan);Legend("Secondary",violet);Legend("Inactive",Color(0xFF687C98))
            }
            HorizontalDivider(color=cyan.copy(alpha=.22f))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                MuscleList("PRIMARY MUSCLES",primary,cyan,Modifier.weight(1f))
                MuscleList("SECONDARY MUSCLES",secondary,violet,Modifier.weight(1f))
            }
            if(primary.isEmpty()&&secondary.isEmpty())Text(if(focus.equals("Recovery",true))"Recovery day · no targeted muscle groups." else "No specific muscle targets recorded.",color=muted,fontSize=12.sp)
            Text("SCULPT A STRONGER TOMORROW.",color=muted,fontSize=10.sp,letterSpacing=1.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable private fun Legend(label:String,tone:Color){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
        Canvas(Modifier.size(10.dp)){drawCircle(tone,radius=size.minDimension*.38f,style=Stroke(1.5.dp.toPx()))}
        Text(label,fontSize=10.sp,color=muted)
    }
}
@Composable private fun MuscleList(title:String,keys:Set<String>,tone:Color,modifier:Modifier){
    Column(modifier,verticalArrangement=Arrangement.spacedBy(4.dp)){
        Text(title,color=muted,fontSize=10.sp,letterSpacing=.5.sp,fontWeight=FontWeight.Bold)
        if(keys.isEmpty())Text("—",color=muted)
        keys.forEach{key->Text("• "+(labels[key]?:key),color=tone,fontSize=13.sp)}
    }
}
@Composable private fun Figure(anatomy:Anatomy,primary:Set<String>,secondary:Set<String>,pulse:State<Float>,label:String,modifier:Modifier){
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally){
        Canvas(Modifier.weight(1f).fillMaxWidth().semantics{contentDescription="$label anatomical muscle map"}){
            val factor=minOf(size.width/160f,size.height/360f)
            translate((size.width-160f*factor)/2,(size.height-360f*factor)/2){
                scale(factor,factor,Offset.Zero){
                    fun render(p:AnatomyPath){renderAnatomy(p,primary,secondary,pulse.value)}
                    anatomy.base.forEach{render(it)}
                    anatomy.half.forEach{render(it)}
                    translate(160f,0f){scale(-1f,1f,Offset.Zero){anatomy.half.forEach{render(it)}}}
                    anatomy.center.forEach{render(it)}
                }
            }
        }
        Text(label.uppercase(),fontSize=10.sp,color=muted,letterSpacing=1.sp)
    }
}
private fun DrawScope.renderAnatomy(p:AnatomyPath,primary:Set<String>,secondary:Set<String>,pulse:Float){
    val state=muscleTargetState(p.key,primary,secondary)
    if(p.kind!="line"){
        val colors=when(state){
            1->listOf(Color(0xFF79C6FF),Color(0xFF389DE9),Color(0xFF1A508B))
            2->listOf(Color(0xFFAA9AE8),Color(0xFF7060B5),Color(0xFF37305E))
            else->if(p.kind=="surface")listOf(Color(0xFF111B2B),Color(0xFF28374B),Color(0xFF101A2A))else listOf(Color(0xFF34445B),Color(0xFF253449),Color(0xFF172337))
        }
        val bounds=p.path.getBounds()
        drawPath(p.path,Brush.linearGradient(colors,Offset(bounds.left,bounds.top),Offset(bounds.right.coerceAtLeast(bounds.left+.1f),bounds.bottom.coerceAtLeast(bounds.top+.1f))))
    }
    when(state){
        1->{drawPath(p.path,cyan.copy(alpha=.22f*pulse),style=Stroke(3f));drawPath(p.path,cyan,style=Stroke(.9f))}
        2->drawPath(p.path,violet.copy(alpha=.85f),style=Stroke(.8f))
        else->drawPath(p.path,p.stroke.copy(alpha=p.opacity),style=Stroke(p.width))
    }
}
