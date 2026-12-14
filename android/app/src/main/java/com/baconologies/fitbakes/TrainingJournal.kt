package com.baconologies.fitbakes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val blue=Color(0xFF83E9FF)
private val violet=Color(0xFFB5A0FF)
private val muted=Color(0xFFA8B6D0)
private val gold=Color(0xFFFFD48B)

fun calendarDates(month:YearMonth):List<LocalDate>{
    val first=month.atDay(1)
    val start=first.minusDays((first.dayOfWeek.value-1).toLong())
    val cells=((first.dayOfWeek.value-1+month.lengthOfMonth()+6)/7)*7
    return (0 until cells).map{start.plusDays(it.toLong())}
}

@Composable private fun JournalCard(content:@Composable ColumnScope.()->Unit){SystemPanel(content=content)}

@Composable fun TrainingJournal(token:String,refresh:Int,resumeTick:Int,motion:Boolean,enabled:Boolean,openWorkout:(Int,String)->Unit,viewWorkout:(Int)->Unit){
    val api=remember{NativeApi()}
    var dateList by rememberSaveable{mutableStateOf(false)}
    var selected by rememberSaveable { mutableStateOf("") }
    var monthKey by rememberSaveable { mutableStateOf("") }
    var today by remember{mutableStateOf("")}
    var monthData by remember{mutableStateOf<JSONObject?>(null)}
    var dayData by remember{mutableStateOf<JSONObject?>(null)}
    var monthError by remember{mutableStateOf(false)}
    var dayError by remember{mutableStateOf(false)}
    var retry by remember{mutableIntStateOf(0)}
    LaunchedEffect(token,monthKey,refresh,resumeTick,retry){
        monthError=false
        try{
            val month=monthKey.takeIf{it.isNotBlank()}?.let{YearMonth.parse(it)}
            val query=if(month==null)"training/calendar" else "training/calendar?year="+month.year+"&month="+month.monthValue
            val response=api.request(query,token)
            monthData=response;today=response.clean("today")
            if(monthKey.isBlank())monthKey=YearMonth.of(response.optInt("year"),response.optInt("month")).toString()
            if(selected.isBlank())selected=today
        }catch(e:CancellationException){throw e}catch(_:Exception){monthError=true}
    }
    LaunchedEffect(token,selected,refresh,resumeTick,retry){
        dayData=null;dayError=false
        if(selected.isNotBlank())try{dayData=api.request("training/day?date=$selected",token)}catch(e:CancellationException){throw e}catch(_:Exception){dayError=true}
    }
    Column(verticalArrangement=Arrangement.spacedBy(13.dp)){
        Text("TRAINING SYSTEM",color=blue,letterSpacing=2.sp,fontSize=11.sp,fontWeight=FontWeight.Bold)
        Text("Your training journal",fontSize=26.sp,fontWeight=FontWeight.Black)
        val active=monthData?.optJSONObject("active")
        if(active!=null)WorkoutJournalCard(active,"CURRENT MISSION",enabled,openWorkout,viewWorkout)
        Text("Upcoming workouts",fontSize=20.sp,fontWeight=FontWeight.Bold)
        val upcoming=monthData?.rows("upcoming").orEmpty()
        if(monthData==null&&!monthError)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(monthError)JournalCard{Text("Unable to load the training schedule.",color=muted);SystemTextAction(onClick={retry++}){Text("Try again")}}
        if(monthData!=null&&upcoming.isEmpty())JournalCard{Text("No upcoming workouts planned.",color=muted);Text("Choose a date or create a workout below.",fontSize=12.sp,color=muted)}
        if(upcoming.isNotEmpty()){
            val next=upcoming.first()
            WorkoutJournalCard(next,"NEXT WORKOUT",enabled&&active==null&&next.clean("date")<=today,openWorkout,viewWorkout)
            if(upcoming.size>1)JournalCard{
                Text("Later sessions",color=blue,fontSize=12.sp,fontWeight=FontWeight.Bold)
                upcoming.drop(1).forEach{workout->
                    SystemTextAction(onClick={val date=workout.clean("date");if(date.isNotBlank()){selected=date;monthKey=YearMonth.from(LocalDate.parse(date)).toString()}},modifier=Modifier.fillMaxWidth()){
                        Row(Modifier.fillMaxWidth()){Text(workout.clean("name"),Modifier.weight(1f));Text(workout.clean("date"),color=muted,fontSize=12.sp)}
                    }
                }
            }
        }
        val month=monthKey.takeIf{it.isNotBlank()}?.let{YearMonth.parse(it)}
        if(month!=null)JournalCard{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                SystemTextAction(onClick={monthKey=month.minusMonths(1).toString()},a11yLabel="Previous month"){Text("‹",fontSize=25.sp)}
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy",Locale.getDefault())),fontWeight=FontWeight.Bold,fontSize=18.sp,modifier=Modifier.weight(1f),textAlign=TextAlign.Center)
                SystemTextAction(onClick={monthKey=month.plusMonths(1).toString()},a11yLabel="Next month"){Text("›",fontSize=25.sp)}
            }
            SystemTextAction(onClick={dateList=true},modifier=Modifier.fillMaxWidth()){Text("Choose a date from list")}
            if(dateList)SystemDialog(onDismissRequest={dateList=false},caption="SYSTEM / CALENDAR",title={Text("Select a day")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){calendarDates(month).filter{YearMonth.from(it)==month}.forEach{date->SystemTextAction(onClick={selected=date.toString();dateList=false},modifier=Modifier.fillMaxWidth()){Text(date.format(DateTimeFormatter.ofPattern("EEE, MMM d",Locale.getDefault())))}}}},confirmButton={SystemTextAction(onClick={dateList=false}){Text("Close")}})
            BoxWithConstraints(Modifier.fillMaxWidth()){
                val availableWidth=maxWidth
                val gridWidth=availableWidth.coerceAtLeast(384.dp)
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    if(availableWidth<384.dp)Text("Swipe sideways to view all days",color=muted,fontSize=12.sp)
                    Column(Modifier.horizontalScroll(rememberScrollState()).width(gridWidth),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("M","T","W","T","F","S","S").forEach{label->Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(label,color=muted,fontSize=11.sp)}}}
            val days=monthData?.takeIf{it.optInt("year")==month.year&&it.optInt("month")==month.monthValue}?.obj("days")?:JSONObject()
            calendarDates(month).chunked(7).forEach{week->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    week.forEach{date->
                        val key=date.toString()
                        val records=days.rows(key)
                        val isSelected=key==selected
                        val selectionColor by animateColorAsState(if(isSelected)Color(0xFF253E60)else Color.Transparent,if(motion)tween(SystemMotion.StateMs,easing=SystemMotion.Out)else snap(),label="selected date")
                        val tone=when{records.any{it.clean("status")=="in_progress"}->gold;records.any{it.clean("status")=="completed"}->Color(0xFF6BE0AE);records.isNotEmpty()->blue;else->Color.Transparent}
                        val shape=androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                        Column(Modifier.weight(1f).sizeIn(minWidth=48.dp,minHeight=48.dp).clip(shape).background(selectionColor).border(if(isSelected||key==today)1.dp else 0.dp,if(isSelected||key==today)blue.copy(alpha=.45f) else Color.Transparent,shape)
                            .clickable(role=Role.Button){selected=key;if(YearMonth.from(date)!=month)monthKey=YearMonth.from(date).toString()}
                            .semantics{this.selected=isSelected;contentDescription=date.toString()+if(records.isNotEmpty())", "+records.joinToString{it.clean("status").replace("_"," ")} else ", no scheduled workout"},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                            Text(date.dayOfMonth.toString(),fontSize=14.sp,fontWeight=if(isSelected)FontWeight.Bold else FontWeight.Normal,color=if(YearMonth.from(date)==month)Color.White else muted)
                            Box(Modifier.padding(top=4.dp).size(5.dp).background(tone,CutCornerShape(2.dp)))
                        }
                    }
                }
            }
                    }
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Text("● Planned",fontSize=10.sp,color=blue);Text("● Active",fontSize=10.sp,color=gold);Text("● Completed",fontSize=10.sp,color=Color(0xFF6BE0AE))}
            SystemTextAction(onClick={if(today.isNotBlank()){selected=today;monthKey=YearMonth.from(LocalDate.parse(today)).toString()}}){Text("Today")}
        }
        if(selected.isNotBlank()){
            Text(LocalDate.parse(selected).format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy",Locale.getDefault())),fontSize=20.sp,fontWeight=FontWeight.Bold)
            if(dayData?.clean("date")!=selected&&!dayError)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(dayError)JournalCard{Text("Unable to load this day's records.",color=muted);SystemTextAction(onClick={retry++}){Text("Try again")}}
            dayData?.takeIf{it.clean("date")==selected}?.let{day->
                val future=day.optBoolean("future")
                val health=day.obj("health")
                JournalCard{
                    Text("01 / HEALTH STATUS",color=blue,fontSize=12.sp,fontWeight=FontWeight.Bold)
                    if(future)Text("Health records will appear on this date.",color=muted)
                    else{
                        val measurement=health.optJSONObject("measurement")
                        if(measurement!=null){
                            Text("Last recorded · "+measurement.clean("measured_at").take(10),color=muted,fontSize=12.sp)
                            listOf("weight_kg" to "Weight (kg)","height_cm" to "Height (cm)","body_fat_pct" to "Body fat (%)","resting_heart_rate" to "Resting HR (bpm)").forEach{(key,label)->if(!measurement.isNull(key))MetricLine(label,measurement.clean(key))}
                        }else Text("No body measurements recorded by this date.",color=muted,fontSize=13.sp)
                        MetricLine("Water logged",health.optInt("waterMl").toString()+" mL")
                        val activity=health.obj("activity")
                        MetricLine("Recorded steps",activity.optInt("steps").toString())
                        MetricLine("Recorded distance",String.format(Locale.ROOT,"%.2f km",activity.optDouble("distanceMetres",0.0)/1000))
                        MetricLine("Active training",formatTrainingTime(activity.optInt("activeSeconds")))
                    }
                }
                JournalCard{
                    Text("02 / WORKOUTS",color=violet,fontSize=12.sp,fontWeight=FontWeight.Bold)
                    val workouts=day.rows("workouts")
                    if(workouts.isEmpty())Text("No workouts on this date.",color=muted)
                    workouts.forEach{workout->
                        WorkoutJournalCard(workout,"WORKOUT",enabled&&!future&&(active==null||active.optInt("id")==workout.optInt("id")),openWorkout,viewWorkout)
                    }
                }
                JournalCard{
                    Text("03 / FOOD TRACKING",color=blue,fontSize=12.sp,fontWeight=FontWeight.Bold)
                    val food=day.obj("food")
                    Text(food.optInt("calories").toString()+" kcal logged",fontSize=22.sp,fontWeight=FontWeight.Bold)
                    Text("Protein "+food.optInt("protein")+" g  ·  Carbs "+food.optInt("carbs")+" g  ·  Fat "+food.optInt("fat")+" g",fontSize=12.sp,color=muted)
                    val entries=food.rows("entries")
                    if(entries.isEmpty())Text("No food recorded.",color=muted)
                    entries.forEach{entry->MetricLine(entry.clean("name"),entry.optInt("calories").toString()+" kcal")}
                    val planned=food.rows("planned")
                    if(planned.isNotEmpty()){HorizontalDivider(color=Color(0xFF334563));Text("Planned meals · not logged intake",color=violet,fontSize=12.sp);planned.forEach{entry->MetricLine(entry.clean("meal").replaceFirstChar{it.uppercase()}+" · "+entry.clean("name"),entry.optInt("calories").toString()+" kcal")}}
                }
                JournalCard{
                    Text("04 / ACQUIRED REWARDS",color=gold,fontSize=12.sp,fontWeight=FontWeight.Bold)
                    val rewards=day.rows("rewards")
                    if(rewards.isEmpty())Text("No quest rewards recorded on this date.",color=muted)
                    rewards.forEach{reward->
                        val payload=reward.obj("payload")
                        val type=reward.clean("type")
                        Text(reward.clean("quest").ifBlank{"Quest reward"},fontWeight=FontWeight.Bold)
                        Text(if(type.equals("Xp",true))"+"+payload.optInt("amount")+" XP" else if(type.equals("Item",true))payload.clean("name").ifBlank{"Item reward"}+" ×"+payload.optInt("quantity",1) else type,color=gold)
                    }
                    if(rewards.none{it.clean("type").equals("Item",true)})Text("No item acquisitions recorded.",color=muted,fontSize=12.sp)
                }
            }
        }
    }
}

@Composable private fun MetricLine(label:String,value:String){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=13.sp,color=muted);Text(value,fontWeight=FontWeight.SemiBold,fontSize=13.sp)}
}

@Composable private fun WorkoutJournalCard(workout:JSONObject,kicker:String,enabled:Boolean,openWorkout:(Int,String)->Unit,viewWorkout:(Int)->Unit){
    val status=workout.clean("status")
    val id=workout.optInt("id")
    var expanded by rememberSaveable(id){mutableStateOf(false)}
    JournalCard{
        Text(kicker+"  /  "+status.replace('_',' ').uppercase(),color=if(status=="in_progress")gold else blue,fontSize=10.sp,letterSpacing=1.sp)
        Text(workout.clean("name"),fontSize=19.sp,fontWeight=FontWeight.Bold)
        val date=workout.clean("date")
        if(date.isNotBlank())Text(date,color=muted,fontSize=12.sp)
        val exercises=workout.rows("exercises")
        val done=exercises.sumOf{it.optInt("completedSets")};val total=exercises.sumOf{it.optInt("sets")}
        Text(exercises.size.toString()+" exercises · $done / $total sets",color=muted,fontSize=12.sp)
        if(total>0)GlassProgress({progressFraction(done,total)},Modifier.fillMaxWidth().height(5.dp),blue)
        exercises.take(if(expanded)exercises.size else 4).forEach{exercise->
            MetricLine(exercise.clean("name"),exercise.optInt("sets").toString()+" sets")
            if(expanded)exercise.rows("results").forEach{set->val metrics=listOfNotNull(set.clean("reps_completed").takeIf{it.isNotBlank()}?.let{"$it reps"},set.clean("weight_kg").takeIf{it.isNotBlank()}?.let{"$it kg"},set.clean("duration_seconds").takeIf{it.isNotBlank()}?.let{"$it sec"},set.clean("distance_km").takeIf{it.isNotBlank()}?.let{"$it km"});Text("Set "+set.optInt("set_number")+" · "+metrics.joinToString(" · "),fontSize=12.sp,color=muted)}
        }
        if(exercises.isNotEmpty())SystemTextAction(onClick={expanded=!expanded}){Text(if(expanded)"Show less" else "View exercise details")}
        if(status=="completed")Text("+"+workout.optInt("xp")+" XP earned",color=gold)
        if(status in listOf("planned","paused","in_progress")&&enabled&&total>0)SystemAction(if(status=="in_progress")"Continue workout" else "Start workout",{openWorkout(id,status)},Modifier.fillMaxWidth())
        else if(status in listOf("planned","paused","completed","in_progress"))SystemTextAction(onClick={viewWorkout(id)}){Text("View workout")}
    }
}
