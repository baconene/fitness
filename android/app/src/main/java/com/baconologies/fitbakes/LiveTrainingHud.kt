package com.baconologies.fitbakes

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.UUID

private val ice=Color(0xFF83E9FF)
private val dim=Color(0xFFA8B6D0)
private val ink=Color(0xFF080C19)
private val gold=Color(0xFFFFD48B)
private val outline=Color(0xFF334563)
private val hudShape=CutCornerShape(topStart=12.dp,bottomEnd=12.dp)
private val quickOut=CubicBezierEasing(.23f,1f,.32f,1f)

@Composable private fun HudButton(label:String,onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,motion:Boolean=true,primary:Boolean=false){
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed&&motion).96f else 1f,if(motion)tween(140,easing=quickOut)else snap(),label="press")
    Button(onClick=onClick,enabled=enabled,interactionSource=interaction,modifier=modifier.heightIn(min=48.dp).graphicsLayer{scaleX=scale;scaleY=scale},shape=hudShape,contentPadding=PaddingValues(horizontal=8.dp,vertical=4.dp),colors=ButtonDefaults.buttonColors(containerColor=if(primary)ice else Color(0xFF253A58),contentColor=if(primary)ink else Color.White,disabledContainerColor=outline,disabledContentColor=dim)){Text(label,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)}
}

@Composable fun LiveTrainingHud(data:JSONObject,motion:Boolean,enabled:Boolean,rest:Int,feedback:String,notice:String,onLeave:()->Unit,onHome:()->Unit,onQuests:()->Unit,onDismissRest:()->Unit,onStart:(Int)->Unit,onFinish:(Int)->Unit,onSave:(Int,Int,JSONObject,Int)->Unit,onAdd:(Int,Int,Int)->Unit){
    val workout=data.obj("workout");val id=workout.optInt("id")
    val status=workout.clean("status");val exercises=workout.rows("workout_exercises")
    val sets=exercises.flatMap{it.rows("workout_sets")};val done=sets.count{it.setDone()}
    val next=exercises.firstOrNull{ex->ex.rows("workout_sets").any{!it.setDone()}}
    val set=next?.rows("workout_sets")?.firstOrNull{!it.setDone()}
    var overview by rememberSaveable{mutableStateOf(false)}
    var adding by rememberSaveable{mutableStateOf(false)}
    val progress by animateFloatAsState(progressFraction(done,sets.size),if(motion)tween(250,easing=quickOut)else snap(),label="workout progress")
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            TextButton(onClick=onLeave,enabled=enabled,contentPadding=PaddingValues(5.dp)){Text("‹ Train",color=ice)}
            Column(Modifier.weight(1f)){Text("LIVE WORKOUT",fontSize=10.sp,color=ice,letterSpacing=1.sp);Text(workout.clean("name"),fontSize=21.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)}
            TextButton(onClick={overview=true},contentPadding=PaddingValues(4.dp)){Text("Overview")}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text("$done / "+sets.size+" sets",fontSize=12.sp,color=dim)
            Text("Recorded "+formatTrainingTime(sets.filter{it.setDone()}.sumOf{it.optInt("duration_seconds")}),fontSize=12.sp,color=ice)
        }
        LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(5.dp),color=ice,trackColor=outline)
        if(status=="in_progress"&&next!=null&&set!=null){
            key(set.optInt("id")){
                val exercise=next.obj("exercise")
                val timed=exercise.clean("exercise_type") in listOf("cardio","mobility","stretching")
                val target=next.clean("target_reps")
                val previous=next.optJSONObject("previous_set")
                Column(Modifier.weight(1f).fillMaxWidth().clip(hudShape).background(Brush.verticalGradient(listOf(Color(0xFF172D48),Color(0xFF0B1426)))).border(1.dp,ice.copy(alpha=.5f),hudShape).padding(10.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text("EXERCISE "+(exercises.indexOf(next)+1)+"/"+exercises.size+"  ·  SET "+set.optInt("set_number")+"/"+next.rows("workout_sets").size,color=ice,fontSize=11.sp,fontWeight=FontWeight.Bold)
                    Text(exercise.clean("name"),fontSize=22.sp,fontWeight=FontWeight.Black,maxLines=2,overflow=TextOverflow.Ellipsis)
                    if(target.isNotBlank()&&!timed)Text("Target: $target reps",color=dim,fontSize=12.sp)
                    ExerciseDemo(exercise.clean("slug"),exercise.clean("name"),exercise.clean("instructions"),motion,Modifier.weight(1f).fillMaxWidth(),compact=true)
                }
                SetConsole(set,timed,target,previous,enabled,motion,rest,feedback,notice,onDismissRest){body->onSave(id,set.optInt("id"),body,if(done+1<sets.size)next.optInt("rest_seconds",60) else 0)}
            }
        }else{
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                when(status){
                    "completed"->{Text("MISSION CLEARED",color=gold,fontSize=28.sp,fontWeight=FontWeight.Black);Text("$done sets recorded");Text("+"+workout.optInt("total_xp_awarded")+" set XP",color=ice);HudButton("Return home",onHome,Modifier.fillMaxWidth(),motion=motion,primary=true);TextButton(onClick=onQuests){Text("Quest rewards")}}
                    "planned","paused"->HudButton("Start workout",{onStart(id)},Modifier.fillMaxWidth(),enabled,motion,true)
                    "in_progress"->if(sets.isNotEmpty()&&done==sets.size){Text("All sets recorded",color=gold,fontSize=23.sp);HudButton("Finish workout",{onFinish(id)},Modifier.fillMaxWidth(),enabled,motion,true)}else Text("Add an exercise to begin.")
                    else->Text("Workout unavailable.")
                }
                if(notice.isNotBlank())Text(notice,color=gold)
                if(status=="in_progress")TextButton(onClick={adding=true},enabled=enabled){Text("+ Add exercise")}
            }
        }
    }
    if(overview)SystemDialog(
        onDismissRequest={overview=false},
        caption="SYSTEM / MISSION LOG",
        title={Text("Workout overview")},
        text={Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text("$done / "+sets.size+" SETS COMPLETED",fontSize=11.sp,color=ice,letterSpacing=1.sp)
            LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(5.dp),color=ice,trackColor=outline)
            exercises.forEachIndexed{index,ex->
                val list=ex.rows("workout_sets");val cleared=list.count{it.setDone()}
                val isCurrent=next?.optInt("id")==ex.optInt("id")&&next!=null
                val tone=if(list.isNotEmpty()&&cleared==list.size)Color(0xFF6BE0AE)else if(isCurrent)ice else dim
                Row(Modifier.fillMaxWidth().background(tone.copy(alpha=.07f),hudShape).border(1.dp,tone.copy(alpha=.35f),hudShape).padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Text((index+1).toString().padStart(2,'0'),fontSize=19.sp,color=tone,fontWeight=FontWeight.Bold)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Text(ex.obj("exercise").clean("name"),fontWeight=FontWeight.Bold,fontSize=15.sp)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(if(list.isNotEmpty()&&cleared==list.size)"CLEARED" else if(isCurrent)"CURRENT" else "UPCOMING",fontSize=10.sp,color=tone);Text("$cleared / "+list.size+" sets",fontSize=11.sp,color=dim)}
                        if(list.isNotEmpty())LinearProgressIndicator(progress={progressFraction(cleared,list.size)},modifier=Modifier.fillMaxWidth().height(3.dp),color=tone,trackColor=outline)
                    }
                }
            }
            if(status=="in_progress")TextButton(onClick={overview=false;adding=true},enabled=enabled){Text("+ Add exercise",color=ice)}
        }},
        confirmButton={SystemAction("Return to workout",{overview=false},enabled=true,motion=motion)}
    )
    if(adding)SystemDialog(onDismissRequest={adding=false},caption="SYSTEM / EXERCISE SELECT",title={Text("Add exercise")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){ExercisePicker(data.rows("exerciseOptions").filter{option->exercises.none{it.optInt("exercise_id")==option.optInt("id")}},enabled){ex,n->onAdd(id,ex.optInt("id"),n);adding=false}}},confirmButton={TextButton(onClick={adding=false}){Text("Close")}})
}

@Composable private fun SetConsole(set:JSONObject,timed:Boolean,target:String,previous:JSONObject?,enabled:Boolean,motion:Boolean,rest:Int,feedback:String,notice:String,dismissRest:()->Unit,save:(JSONObject)->Unit){
    var reps by rememberSaveable{mutableIntStateOf(0)}
    var weight by rememberSaveable{mutableStateOf("")}
    var distance by rememberSaveable{mutableStateOf("")}
    var since by rememberSaveable{mutableLongStateOf(0L)}
    var accumulated by rememberSaveable{mutableLongStateOf(0L)}
    var elapsed by remember{mutableIntStateOf(0)}
    var edit by rememberSaveable{mutableStateOf("")}
    var input by rememberSaveable{mutableStateOf("")}
    val request=rememberSaveable{UUID.randomUUID().toString()}
    val haptic=LocalHapticFeedback.current
    LaunchedEffect(since,accumulated){do{elapsed=elapsedSeconds(accumulated,since,SystemClock.elapsedRealtime());if(since==0L||elapsed>=86400)break;delay(200)}while(true)}
    fun pause(){if(since>0){accumulated+=(SystemClock.elapsedRealtime()-since).coerceAtLeast(0);since=0}}
    fun change(n:Int){reps=n.coerceIn(0,999);haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)}
    fun dialog(which:String,value:String){edit=which;input=value}
    val valid=(if(timed)elapsed>0 else reps>0)&&enabled
    Column(Modifier.fillMaxWidth().clip(hudShape).background(Color(0xFF101D31)).border(1.dp,outline,hudShape).padding(9.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){Text(if(timed)"ACTIVE TIME" else "SET TIMER",color=dim,fontSize=10.sp);Text(formatTrainingTime(elapsed),fontSize=25.sp,fontWeight=FontWeight.Black,color=ice)}
            HudButton(if(since>0)"Pause" else if(elapsed>0)"Resume" else "Start",{if(since>0)pause()else{if(rest>0)dismissRest();since=SystemClock.elapsedRealtime()}},enabled=enabled,motion=motion)
            Spacer(Modifier.width(5.dp))
            TextButton(onClick={since=0;accumulated=0;elapsed=0},enabled=enabled,contentPadding=PaddingValues(5.dp)){Text("Reset")}
        }
        if(!timed){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                HudButton("−",{change(reps-1)},Modifier.width(52.dp),enabled&&reps>0,motion)
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){Text(reps.toString(),fontSize=36.sp,fontWeight=FontWeight.Black);Text("REPS",fontSize=10.sp,color=dim)}
                HudButton("+",{change(reps+1)},Modifier.width(56.dp),enabled&&reps<999,motion,true)
                HudButton(if(weight.isBlank())"Weight" else "$weight kg",{dialog("Weight (kg)",weight)},Modifier.weight(1.25f),enabled,motion)
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(onClick={dialog("Reps",reps.toString())},enabled=enabled,contentPadding=PaddingValues(4.dp)){Text("Enter reps",fontSize=12.sp)}
                val prior=previous?.clean("weight_kg").orEmpty()
                if(prior.toDoubleOrNull()?.let{it in 0.0..9999.99}==true)TextButton(onClick={weight=prior},enabled=enabled,contentPadding=PaddingValues(4.dp)){Text("Last: $prior kg",fontSize=12.sp)}
            }
        }else HudButton(if(distance.isBlank())"Distance (optional)" else "$distance km",{dialog("Distance (km)",distance)},Modifier.fillMaxWidth(),enabled,motion)
        if(rest>0)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Rest · "+formatTrainingTime(rest),color=gold,fontSize=13.sp,modifier=Modifier.weight(1f));TextButton(onClick=dismissRest,contentPadding=PaddingValues(4.dp)){Text("Dismiss")}}
        else if(notice.isNotBlank()||feedback.isNotBlank())Text(notice.ifBlank{feedback},color=gold,fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
        else Text(if(timed)"Record actual active time." else if(target.isNotBlank())"Target $target · record actual reps" else "Record actual reps",color=dim,fontSize=11.sp)
        HudButton("Save set & continue",{
            val actual=elapsedSeconds(accumulated,since,SystemClock.elapsedRealtime());pause()
            save(payload("reps" to if(timed)null else reps,"duration_seconds" to actual.takeIf{it>0},"weight" to weight.toDoubleOrNull(),"distance_km" to distance.toDoubleOrNull(),"idempotency_key" to request))
        },Modifier.fillMaxWidth(),valid,motion,true)
    }
    if(edit.isNotBlank()){
        val acceptable=when(edit){"Reps"->input.toIntOrNull()?.let{it in 0..999}==true;"Weight (kg)"->input.isBlank()||input.toDoubleOrNull()?.let{it in 0.0..9999.99}==true;else->input.isBlank()||input.toDoubleOrNull()?.let{it in 0.0..1000.0}==true}
        SystemDialog(onDismissRequest={edit=""},caption="SYSTEM / SET INPUT",title={Text(edit)},text={OutlinedTextField(input,{input=it},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(edit=="Reps")KeyboardType.Number else KeyboardType.Decimal),label={Text("Actual value")})},confirmButton={TextButton(onClick={when(edit){"Reps"->reps=input.toInt();"Weight (kg)"->weight=input;else->distance=input};edit=""},enabled=acceptable){Text("Done")}},dismissButton={TextButton(onClick={edit=""}){Text("Cancel")}})
    }
}
