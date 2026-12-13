package com.baconologies.fitbakes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.util.Locale

private val surface=Color(0xFF111A2F)
private val gold=Color(0xFFFFD48B)
private val muted=Color(0xFFA8B6D0)
private val cyan=Color(0xFF76E5FF)

fun JSONObject.clean(name:String):String=if(isNull(name))"" else optString(name).takeUnless{it=="null"}.orEmpty()
fun metricName(raw:String)=raw.replace("_","").lowercase(Locale.ROOT)
fun questProgress(current:Double,target:Double):Float=if(target<=0)0f else (current/target).coerceIn(0.0,1.0).toFloat()
private fun number(n:Double):String=String.format(Locale.ROOT,"%.3f",n).trimEnd('0').trimEnd('.')

@Composable fun QuestSummary(summary:JSONObject,motion:Boolean){
    Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF1A2C48),surface)),CutCornerShape(12.dp)).border(1.dp,Color(0xFF426387),CutCornerShape(12.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
        listOf("daily","weekly").forEach{type->
            val group=summary.obj(type);val total=group.optInt("total");val done=group.optInt("completed")
            val value by animateFloatAsState(questProgress(done.toDouble(),total.toDouble()),if(motion)tween(SystemMotion.ProgressMs,easing=SystemMotion.Out)else snap(),label=type)
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                Box(Modifier.size(66.dp),contentAlignment=Alignment.Center){CircularProgressIndicator(progress={value},modifier=Modifier.fillMaxSize(),color=if(type=="daily")cyan else Color(0xFFB5A0FF),trackColor=Color(0xFF334563),strokeWidth=5.dp);Text("$done/$total",fontWeight=FontWeight.Bold)}
                Text(type.replaceFirstChar{it.uppercase()},fontSize=12.sp,color=muted)
            }
        }
        Column(Modifier.weight(1f)){Text("CLAIMABLE",fontSize=10.sp,color=muted);Text(summary.optInt("claimableXp").toString()+" XP",fontSize=18.sp,color=gold,fontWeight=FontWeight.Bold)}
    }
}

@Composable fun QuestActionCard(q:JSONObject,enabled:Boolean,motion:Boolean,walk:()->Unit,train:()->Unit,health:()->Unit,water:(Int)->Unit,claim:()->Unit){
    val metric=metricName(q.clean("metric"));val action=q.obj("tracking").clean("action")
    val tone=when(metric){"waterlitres"->Color(0xFF6DABFF);"distancekm","steps"->cyan;else->Color(0xFFB5A0FF)}
    val current=q.optDouble("current",0.0);val target=q.optDouble("target",0.0)
    val factor=if(metric=="waterlitres")1000 else 1
    val unit=if(metric=="waterlitres")"mL" else q.clean("unit")
    val progress by animateFloatAsState(questProgress(current,target),if(motion)tween(SystemMotion.ProgressMs,easing=SystemMotion.Out)else snap(),label="quest")
    val active=q.clean("status")=="Active"
    var custom by remember{mutableStateOf(false)}
    var amount by remember{mutableStateOf("")}
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF182D49),surface)),CutCornerShape(topStart=12.dp,bottomEnd=12.dp)).border(1.dp,tone.copy(alpha=.45f),CutCornerShape(topStart=12.dp,bottomEnd=12.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(q.clean("category").uppercase().ifBlank{q.clean("type").uppercase()},color=tone,fontSize=11.sp,fontWeight=FontWeight.Bold);Text("+"+q.optInt("xp")+" XP",color=gold,fontSize=12.sp)}
        Text(q.clean("name"),fontSize=20.sp,fontWeight=FontWeight.Bold)
        val hint=q.clean("description").ifBlank{q.obj("tracking").clean("hint")}
        if(hint.isNotBlank())Text(hint,color=muted,fontSize=13.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(number(current*factor)+" / "+number(target*factor)+" "+unit,fontWeight=FontWeight.SemiBold);Text((questProgress(current,target)*100).toInt().toString()+"%",color=tone)}
        LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(7.dp),color=tone,trackColor=Color(0xFF334563))
        if(!active)Text(if(q.clean("status")=="Completed")"✓ Reward claimed" else q.clean("status"),color=if(q.clean("status")=="Completed")gold else muted,fontSize=12.sp)
        else if(q.optBoolean("claimable"))SystemAction("Claim reward",claim,Modifier.fillMaxWidth(),enabled,gold,motion)
        else when(action){
            "water"->{Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(250,500).forEach{ml->OutlinedButton(onClick={water(ml)},enabled=enabled,modifier=Modifier.weight(1f).heightIn(min=48.dp),contentPadding=PaddingValues(3.dp)){Text("+$ml mL",fontSize=12.sp)}};OutlinedButton(onClick={custom=true},modifier=Modifier.weight(1f).heightIn(min=48.dp),contentPadding=PaddingValues(3.dp)){Text("Custom",fontSize=12.sp)}}
                TextButton(onClick=health){Text("Review water logs")}}
            "walk","steps"->{Button(onClick=walk,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(if(action=="steps")"Track walk / sync steps" else "Start walking")};TextButton(onClick=walk){Text("Manual log & history")}}
            "train"->Button(onClick=train,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Start / resume workout")}
            "measurement"->Button(onClick=health,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Log measurement")}
            else->Text("Progress updates from eligible recorded activity. No direct action available.",color=muted,fontSize=12.sp)
        }
    }
    if(custom)SystemDialog(onDismissRequest={custom=false},caption="SYSTEM / HYDRATION",title={Text("Log water consumed")},text={OutlinedTextField(amount,{amount=it},label={Text("Amount (mL)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)},confirmButton={TextButton(onClick={amount.toIntOrNull()?.let(water);custom=false;amount=""},enabled=enabled&&amount.toIntOrNull()?.let{it in 1..5000}==true){Text("Save")}},dismissButton={TextButton(onClick={custom=false}){Text("Cancel")}})
}
