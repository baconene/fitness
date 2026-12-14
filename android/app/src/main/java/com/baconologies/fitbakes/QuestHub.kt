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
    Row(Modifier.fillMaxWidth().systemFrame(cyan,true).padding(GlassStyle.PanelPaddingDp.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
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
    SystemPanel(tone,ornate=true){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(q.clean("category").uppercase().ifBlank{q.clean("type").uppercase()},color=tone,fontSize=11.sp,fontWeight=FontWeight.Bold);Text("+"+q.optInt("xp")+" XP",color=gold,fontSize=12.sp)}
        Text(q.clean("name"),fontSize=20.sp,fontWeight=FontWeight.Bold)
        val hint=q.clean("description").ifBlank{q.obj("tracking").clean("hint")}
        if(hint.isNotBlank())Text(hint,color=muted,fontSize=13.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(number(current*factor)+" / "+number(target*factor)+" "+unit,fontWeight=FontWeight.SemiBold);Text((questProgress(current,target)*100).toInt().toString()+"%",color=tone)}
        GlassProgress({progress},Modifier.fillMaxWidth().height(6.dp),tone)
        if(!active)Text(if(q.clean("status")=="Completed")"✓ Reward claimed" else q.clean("status"),color=if(q.clean("status")=="Completed")gold else muted,fontSize=12.sp)
        else if(q.optBoolean("claimable"))SystemAction("Claim reward",claim,Modifier.fillMaxWidth(),enabled,gold,motion)
        else when(action){
            "water"->{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf(250,500).forEach{ml->SystemAction("+$ml mL",{water(ml)},Modifier.weight(1f),enabled,tone,motion,secondary=true)}};SystemAction("Custom amount",{custom=true},Modifier.fillMaxWidth(),enabled,tone,motion,secondary=true)}
                SystemTextAction(onClick=health){Text("Review water logs")}}
            "walk","steps"->{SystemAction(if(action=="steps")"Track walk / sync steps" else "Start walking",walk,Modifier.fillMaxWidth(),enabled,tone,motion);SystemTextAction(onClick=walk){Text("Manual log & history")}}
            "train"->SystemAction("Start / resume workout",train,Modifier.fillMaxWidth(),enabled,tone,motion)
            "measurement"->SystemAction("Log measurement",health,Modifier.fillMaxWidth(),enabled,tone,motion)
            else->Text("Progress updates from eligible recorded activity. No direct action available.",color=muted,fontSize=12.sp)
        }
    }
    if(custom)SystemDialog(onDismissRequest={custom=false},caption="SYSTEM / HYDRATION",title={Text("Log water consumed")},text={OutlinedTextField(amount,{amount=it},label={Text("Amount (mL)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)},confirmButton={SystemTextAction(onClick={amount.toIntOrNull()?.let(water);custom=false;amount=""},enabled=enabled&&amount.toIntOrNull()?.let{it in 1..5000}==true){Text("Save")}},dismissButton={SystemTextAction(onClick={custom=false}){Text("Cancel")}})
}
