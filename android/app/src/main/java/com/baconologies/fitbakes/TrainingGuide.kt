package com.baconologies.fitbakes

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.Instant
import java.util.Locale

private val GuideCyan=Color(0xFF76E5FF)
private val GuideMuted=Color(0xFFA8B6D0)

fun elapsedSeconds(accumulatedMs:Long,startedAtMs:Long,nowMs:Long):Int =
    ((accumulatedMs.coerceAtLeast(0) + if(startedAtMs>0)(nowMs-startedAtMs).coerceAtLeast(0) else 0L)/1000L).coerceIn(0,86400).toInt()

fun formatTrainingTime(seconds:Int):String {
    val n=seconds.coerceAtLeast(0)
    return if(n>=3600) String.format(Locale.ROOT,"%d:%02d:%02d",n/3600,n%3600/60,n%60)
    else String.format(Locale.ROOT,"%02d:%02d",n/60,n%60)
}

fun exerciseAssetSlug(raw:String):String? = raw.trim().lowercase(Locale.ROOT).replace('_',' ').replace(Regex("\\s+"),"-").takeIf{it.matches(Regex("[a-z0-9]+(?:-[a-z0-9]+)*"))}

@Composable fun WorkoutElapsed(startedAt:String){
    val started=remember(startedAt){runCatching{Instant.parse(startedAt).toEpochMilli()}.getOrNull()}
    var elapsed by remember(started){mutableIntStateOf(0)}
    LaunchedEffect(started){
        if(started==null)return@LaunchedEffect
        while(true){elapsed=((System.currentTimeMillis()-started)/1000L).coerceIn(0,Int.MAX_VALUE.toLong()).toInt();delay(1000)}
    }
    if(started!=null) Column(horizontalAlignment=Alignment.End){
        Text("WORKOUT TIME",fontSize=10.sp,color=GuideMuted)
        Text(formatTrainingTime(elapsed),fontSize=23.sp,fontWeight=FontWeight.Bold,color=GuideCyan)
    }
}

@Composable fun ExerciseDemo(rawSlug:String,name:String,instructions:String,motion:Boolean,modifier:Modifier=Modifier,compact:Boolean=false){
    val context=LocalContext.current
    val slug=exerciseAssetSlug(rawSlug)
    val guide=remember(context,slug){runCatching{context.assets.open("exercise-guidance.json").bufferedReader().use{JSONObject(it.readText())}.optString(slug.orEmpty())}.getOrDefault("")}
    val hasPoster=remember(context,slug){slug!=null&&runCatching{context.assets.open("$slug.png").close();true}.getOrDefault(false)}
    val hasGif=remember(context,slug){slug!=null&&runCatching{context.assets.open("$slug.gif").close();true}.getOrDefault(false)}
    var playing by remember(slug,motion){mutableStateOf(motion&&hasGif)}
    var failed by remember(slug){mutableStateOf(false)}
    val imageLoader=remember(context){ImageLoader.Builder(context).components{
        if(android.os.Build.VERSION.SDK_INT>=28)add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
    }.build()}
    DisposableEffect(imageLoader){onDispose{imageLoader.shutdown()}}
    var showGuide by remember(slug){mutableStateOf(false)}
    val fullGuide=listOf(guide,instructions).filter{it.isNotBlank()&&it!="null"}.distinct().joinToString("\n\n").ifBlank{"No exercise-specific instructions available. Ask a qualified trainer before attempting unfamiliar movements."}
    Column(modifier,verticalArrangement=Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        if(compact)SystemTextAction(onClick={showGuide=true},modifier=Modifier.weight(1f)){Text("How to perform ›",color=GuideCyan,fontSize=13.sp)}
        else Text("MOVEMENT DEMONSTRATION",modifier=Modifier.weight(1f),fontSize=12.sp,color=GuideCyan,fontWeight=FontWeight.Bold)
        if(hasGif)SystemTextAction(onClick={playing=!playing;failed=false},a11yLabel=if(playing)"Pause exercise demonstration" else "Play exercise demonstration"){Text(if(playing)"Pause demo" else "Play demo",fontSize=13.sp)}
    }
    if((hasGif&&playing&&!failed)||hasPoster){
        val extension=if(hasGif&&playing&&!failed)"gif" else "png"
        Box((if(compact)Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(5f/3f)).clip(RoundedCornerShape(12.dp)).background(Color(0xFF080E1C)),contentAlignment=Alignment.Center){
            AsyncImage(model=ImageRequest.Builder(context).data("file:///android_asset/$slug.$extension").build(),imageLoader=imageLoader,contentDescription="$name movement demonstration",contentScale=ContentScale.Fit,modifier=Modifier.fillMaxSize(),onError={if(extension=="gif"){failed=true;playing=false}})
        }
    } else Text("Movement demonstration unavailable for this exercise.",color=GuideMuted,fontSize=13.sp)
    if(compact){
        Text(fullGuide,color=Color(0xFFF0F5FF),fontSize=13.sp,lineHeight=18.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
    }else{
        Text("HOW TO PERFORM",color=GuideCyan,fontSize=12.sp,fontWeight=FontWeight.Bold)
        Text(fullGuide,color=GuideMuted,fontSize=14.sp,lineHeight=20.sp)
    }
    }
    if(showGuide)SystemDialog(onDismissRequest={showGuide=false},caption="SYSTEM / MOVEMENT GUIDE",title={Text(name)},text={Text(fullGuide)},confirmButton={SystemTextAction(onClick={showGuide=false}){Text("Done")}})
}
