package com.baconologies.fitbakes

import android.Manifest
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.TextView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

class HealthPrivacyActivity:Activity(){
    override fun onCreate(state:Bundle?){super.onCreate(state);setContentView(TextView(this).apply{setPadding(32,32,32,32);text="Fitbakes reads steps and distance only when you choose Sync Health Connect. Aggregated totals are saved in your Fitbakes account. No raw routes or unrelated health records are uploaded. Revoke access in Health Connect settings."})}
}

@Composable fun WalkingScreen(account:String,token:String,back:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val store=remember(account){WalkingStore(context,account)}
    var active by remember(account){mutableStateOf(store.active())}
    var pending by remember(account){mutableStateOf(store.pending())}
    var history by remember{mutableStateOf<List<JSONObject>>(emptyList())}
    var daily by remember{mutableStateOf(JSONObject())}
    var objectives by remember{mutableStateOf<List<JSONObject>>(emptyList())}
    var message by remember{mutableStateOf("")}
    var manual by remember{mutableStateOf(false)}
    var stepEntry by remember{mutableStateOf(false)}
    var km by remember{mutableStateOf("")}
    var minutes by remember{mutableStateOf("")}
    var stepText by remember{mutableStateOf("")}
    var syncing by remember{mutableStateOf(false)}
    var discard by remember{mutableStateOf(false)}
    var loadVersion by remember{mutableIntStateOf(0)}
    var activityError by remember{mutableStateOf(false)}
    val permissions=setOf(HealthPermission.getReadPermission(StepsRecord::class),HealthPermission.getReadPermission(DistanceRecord::class))
    fun command(action:String){val i=Intent(context,WalkingService::class.java).setAction(action).putExtra("account",account);if(action=="start")ContextCompat.startForegroundService(context,i) else context.startService(i)}
    fun syncHealth(){
        if(syncing)return
        scope.launch{
            syncing=true
            try{
                val server=NativeApi().request("activity/today",token)
                val zone=ZoneId.of(server.getString("timezone"))
                val day=LocalDate.parse(server.getString("date"))
                val from=day.atStartOfDay(zone).toInstant()
                val to=Instant.now()
                val client=HealthConnectClient.getOrCreate(context)
                val aggregate=client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL,DistanceRecord.DISTANCE_TOTAL),TimeRangeFilter.between(from,to)))
                val steps=aggregate[StepsRecord.COUNT_TOTAL]?.toInt()
                val distance=aggregate[DistanceRecord.DISTANCE_TOTAL]?.inMeters?.roundToInt()
                if(steps==null&&distance==null){message="No Health Connect records available today.";return@launch}
                val result=NativeApi().request("activity/import",token,payload("counted_on" to day.toString(),"steps" to steps,"distance_metres" to distance))
                daily=result.obj("today");loadVersion++;message="Activity updated."
            }catch(e:CancellationException){throw e}catch(_:Exception){message="Health Connect sync unavailable. Try again or log manually."}finally{syncing=false}
        }
    }
    val healthPermission=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()){granted->if(granted.containsAll(permissions))syncHealth() else message="Health Connect permission not granted. Manual logging is available."}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){granted->
        if(granted[Manifest.permission.ACCESS_FINE_LOCATION]==true||granted[Manifest.permission.ACTIVITY_RECOGNITION]==true)command("start") else message="Tracking permissions not granted. Log a walk manually."
    }
    fun begin(){
        if(account.isBlank()){message="Reconnect to verify your account before recording.";return}
        val request=mutableListOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION)
        if(Build.VERSION.SDK_INT>=29)request.add(Manifest.permission.ACTIVITY_RECOGNITION)
        if(Build.VERSION.SDK_INT>=33)request.add(Manifest.permission.POST_NOTIFICATIONS)
        if(request.any{ContextCompat.checkSelfPermission(context,it)!=PackageManager.PERMISSION_GRANTED})permission.launch(request.toTypedArray()) else command("start")
    }
    LaunchedEffect(account){if(account.isNotBlank()){scheduleWalkSync(context,account);while(true){active=store.active();pending=store.pending();delay(700)}}}
    LaunchedEffect(token,pending.size,loadVersion){activityError=false;try{val response=NativeApi().request("walking/sessions",token);history=response.rows("sessions");daily=response.obj("today");objectives=NativeApi().request("quests?type=all",token).obj("quests").rows("data").filter{metricName(it.clean("metric")) in listOf("distancekm","steps")}}catch(e:CancellationException){throw e}catch(_:Exception){activityError=true}}
    val now=System.currentTimeMillis()
    val snapshot=active
    val interrupted=snapshot!=null&&now-snapshot.optLong("checkpoint")>3500
    val elapsed=(snapshot?.optLong("activeMs")?:0)/1000
    val distance=snapshot?.optDouble("metres",0.0)?:0.0
    val cyan=Color(0xFF83E9FF);val muted=Color(0xFFABC4DC);val gold=Color(0xFFFFD48B)
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=GlassStyle.ScreenPaddingDp.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
        item { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){SystemTextAction(onClick=back){Text("‹ Quests")};Text("SYSTEM / MOVEMENT",color=cyan,fontSize=11.sp,fontWeight=FontWeight.Bold)} }
        item { SystemPanel(cyan,true){
            Text("MOVEMENT MISSION",color=cyan,fontSize=11.sp,letterSpacing=2.sp,fontWeight=FontWeight.Bold)
            Text(if(snapshot==null)"Ready to walk" else if(interrupted)"Session interrupted" else if(snapshot.optBoolean("paused"))"Paused" else "Walking",fontSize=22.sp,fontWeight=FontWeight.Bold,color=if(snapshot?.optBoolean("paused")==true)gold else cyan)
            Box(Modifier.fillMaxWidth().height(172.dp),contentAlignment=Alignment.Center){
                Canvas(Modifier.size(170.dp)){
                    val radius=size.width*.43f
                    drawCircle(cyan.copy(alpha=.10f),radius)
                    drawCircle(cyan.copy(alpha=.25f),radius,style=Stroke(2.dp.toPx()))
                    drawCircle(cyan.copy(alpha=.65f),radius*.9f,style=Stroke(1.dp.toPx()))
                    for(i in 0..11){val angle=i*Math.PI/6;val x=kotlin.math.cos(angle).toFloat();val y=kotlin.math.sin(angle).toFloat();drawLine(cyan.copy(alpha=.5f),androidx.compose.ui.geometry.Offset(center.x+x*radius*.94f,center.y+y*radius*.94f),androidx.compose.ui.geometry.Offset(center.x+x*radius*1.03f,center.y+y*radius*1.03f),1.dp.toPx())}
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally){Text("ACTIVE TIME",fontSize=10.sp,color=muted,letterSpacing=1.sp);Text(formatTrainingTime(elapsed.toInt()),fontSize=38.sp,fontWeight=FontWeight.Black,color=Color.White);Text(if(snapshot?.optBoolean("paused")==true)"PAUSED" else if(snapshot==null)"STANDBY" else "SESSION",fontSize=10.sp,color=cyan)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Column(Modifier.weight(1f).systemFrame(cyan).padding(horizontal=18.dp,vertical=16.dp)){Text("DISTANCE",color=muted,fontSize=10.sp);Text(if(snapshot?.optBoolean("gpsReady")==true)String.format(Locale.ROOT,"%.2f km",distance/1000)else "— km",fontSize=21.sp,fontWeight=FontWeight.Bold)}
                Column(Modifier.weight(1f).systemFrame(cyan).padding(horizontal=18.dp,vertical=16.dp)){Text("STEPS",color=muted,fontSize=10.sp);Text(if(snapshot?.optBoolean("sensor")==true)snapshot.optInt("steps").toString()else "—",fontSize=21.sp,fontWeight=FontWeight.Bold)}
            }
            Text(if(snapshot?.optBoolean("gpsReady")==true)"GPS distance · filtered fixes" else if(snapshot==null)"GPS or step sensor · manual option available" else "GPS distance unavailable / acquiring signal",fontSize=12.sp,color=muted)
            if(distance>0&&elapsed>0)Text("Pace "+formatTrainingTime((elapsed/(distance/1000)).toInt())+" / km",fontSize=13.sp,color=cyan)
            if(snapshot==null||interrupted)SystemAction(if(interrupted)"Resume tracking" else "Start walk",{begin()},Modifier.fillMaxWidth(),account.isNotBlank())
            else{
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    SystemAction(if(snapshot.optBoolean("paused"))"Resume" else "Pause",{command(if(snapshot.optBoolean("paused"))"resume" else "pause")},Modifier.weight(1f),secondary=true)
                    SystemAction("Finish walk",{command("finish")},Modifier.weight(1f))
                }
                SystemTextAction(onClick={discard=true}){Text("Discard session",color=muted)}
            }
            if(interrupted&&snapshot!=null)SystemTextAction(onClick={val end=snapshot.optLong("checkpoint");if(elapsed>0&&end>snapshot.optLong("started")){store.queue(walkingPayload(snapshot.optString("id"),snapshot.optLong("started"),end,elapsed.toInt(),if(snapshot.optBoolean("sensor"))snapshot.optInt("steps")else null,if(snapshot.optBoolean("gpsReady"))distance.roundToInt()else null,if(snapshot.optBoolean("gpsReady"))"gps"else "sensor"));store.clearActive();scheduleWalkSync(context,account)}}){Text("Save recovered session")}
            if(interrupted)SystemTextAction(onClick={discard=true}){Text("Discard recovered session",color=muted)}
            if(snapshot==null)SystemTextAction(onClick={manual=true},enabled=account.isNotBlank()){Text("Log walk manually")}
        }}
        item { SystemPanel(cyan,true){
            Text("TODAY'S ACTIVITY",fontSize=11.sp,color=cyan,letterSpacing=2.sp,fontWeight=FontWeight.Bold)
            Text(if(daily.has("distanceMetres"))String.format(Locale.ROOT,"%.2f km",daily.optDouble("distanceMetres")/1000) else "— km",fontSize=28.sp,fontWeight=FontWeight.Bold)
            Text(if(daily.has("steps"))daily.optInt("steps").toString()+" steps" else "Steps unavailable",color=muted)
            HorizontalDivider(color=cyan.copy(alpha=.25f))
            Text("QUEST OBJECTIVES",fontSize=11.sp,color=cyan,letterSpacing=1.sp)
            objectives.forEach{quest->val value=quest.optDouble("current",0.0);val target=quest.optDouble("target",0.0);Text(quest.clean("name"),fontWeight=FontWeight.Bold,fontSize=14.sp);Text(String.format(Locale.ROOT,"%.2f / %.0f",value,target)+" "+quest.clean("unit"),fontSize=12.sp,color=muted);LinearProgressIndicator(progress={questProgress(value,target)},modifier=Modifier.fillMaxWidth().height(5.dp),color=cyan,trackColor=Color(0xFF294761))}
            if(activityError){Text("Some activity records could not be loaded.",color=gold,fontSize=12.sp);SystemTextAction(onClick={loadVersion++}){Text("Try again")}}
            else Text("Quest progress updates after a walk is saved.",fontSize=12.sp,color=muted)
        }}
        item{SystemPanel{
            Text("ACTIVITY SOURCES",fontSize=11.sp,color=cyan,letterSpacing=1.sp)
            SystemAction(if(syncing)"Updating…" else "Sync Health Connect",{if(HealthConnectClient.getSdkStatus(context)==HealthConnectClient.SDK_AVAILABLE)scope.launch{try{val client=HealthConnectClient.getOrCreate(context);if(client.permissionController.getGrantedPermissions().containsAll(permissions))syncHealth()else healthPermission.launch(permissions)}catch(e:CancellationException){throw e}catch(_:Exception){message="Health Connect unavailable."}}else message="Health Connect is unavailable or needs an update."},Modifier.fillMaxWidth(),!syncing,secondary=true)
            SystemTextAction(onClick={stepEntry=true},enabled=!syncing){Text("Enter today's step total")}
            if(message.isNotBlank())Text(message,fontSize=13.sp,color=cyan)
        }}
        if(pending.isNotEmpty()){item{Text("Pending sessions",fontWeight=FontWeight.Bold);SystemTextAction(onClick={scheduleWalkSync(context,account)}){Text("Retry sync")}}
            items(pending){walk->SystemPanel(gold){val failed=store.failed(walk.optString("client_session_id"));Text((if(failed)"Needs correction" else "Pending save")+" · "+formatTrainingTime(walk.optInt("active_duration_seconds")),color=gold);if(failed)SystemTextAction(onClick={store.remove(walk.optString("client_session_id"))}){Text("Discard failed upload")}}}}
        item{Text("Walking history",fontSize=20.sp,fontWeight=FontWeight.Bold);if(history.isEmpty()&&!activityError)Text("No saved walks yet.",color=muted)}
        items(history){walk->SystemPanel{Text(walk.optString("started_at").take(10),color=muted,fontSize=12.sp);Text((if(walk.isNull("distance_metres"))"— km" else String.format(Locale.ROOT,"%.2f km",walk.optDouble("distance_metres")/1000))+" · "+formatTrainingTime(walk.optInt("active_duration_seconds")),fontWeight=FontWeight.Bold);Text("Saved · "+walk.optString("source"),fontSize=12.sp,color=cyan)}}
    }
    if(discard)SystemDialog(onDismissRequest={discard=false},caption="SYSTEM / CONFIRMATION",tone=gold,title={Text("Discard this walk?")},text={Text("Unsaved activity in this session will be lost.")},confirmButton={SystemTextAction(onClick={if(interrupted){store.clearActive();active=null}else command("cancel");discard=false}){Text("Discard")}},dismissButton={SystemTextAction(onClick={discard=false}){Text("Keep session")}})
    if(manual)SystemDialog(onDismissRequest={manual=false},caption="SYSTEM / MOVEMENT",title={Text("Log completed walk")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(km,{km=it},label={Text("Actual distance (km)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));OutlinedTextField(minutes,{minutes=it},label={Text("Active minutes")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));Text("Saved as a manual session ending now.",fontSize=12.sp)}},confirmButton={SystemTextAction(onClick={val seconds=minutes.toInt()*60;val end=System.currentTimeMillis();store.queue(walkingPayload(UUID.randomUUID().toString(),end-seconds*1000L,end,seconds,null,(km.toDouble()*1000).roundToInt(),"manual"));scheduleWalkSync(context,account);manual=false;km="";minutes=""},enabled=km.toDoubleOrNull()?.let{it in .001..200.0}==true&&minutes.toIntOrNull()?.let{it in 1..1440}==true){Text("Save walk")}},dismissButton={SystemTextAction(onClick={manual=false}){Text("Cancel")}})
    if(stepEntry)SystemDialog(onDismissRequest={stepEntry=false},title={Text("Today's total steps")},text={OutlinedTextField(stepText,{stepText=it},label={Text("Daily total, not additional steps")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))},confirmButton={SystemTextAction(onClick={scope.launch{try{NativeApi().request("health/steps",token,payload("steps" to stepText.toInt()));daily=NativeApi().request("activity/today",token).obj("today");loadVersion++;message="Daily steps saved.";stepEntry=false}catch(_:Exception){message="Could not save steps."}}},enabled=stepText.toIntOrNull()?.let{it in 0..200000}==true){Text("Save total")}},dismissButton={SystemTextAction(onClick={stepEntry=false}){Text("Cancel")}})
}
