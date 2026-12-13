package com.baconologies.fitbakes

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.*
import android.location.*
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt

class WalkingService:Service(),SensorEventListener,LocationListener{
    private var account=""
    private var id=""
    private var started=0L
    private var active=0L
    private var since=0L
    private var steps=0
    private var metres=0.0
    private var lastStep:Float?=null
    private var lastLocation:Location?=null
    private var gps=false
    private var sensor=false
    private var gpsReady=false
    private var paused=true
    private lateinit var locations:LocationManager
    private lateinit var sensors:SensorManager
    private val handler=Handler(Looper.getMainLooper())
    private val ticker=object:Runnable{override fun run(){persist();handler.postDelayed(this,1000)}}
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onCreate(){super.onCreate();locations=getSystemService(LOCATION_SERVICE) as LocationManager;sensors=getSystemService(SENSOR_SERVICE) as SensorManager}
    private fun permitted(p:String)=ContextCompat.checkSelfPermission(this,p)==PackageManager.PERMISSION_GRANTED
    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        val action=intent?.action?:return START_NOT_STICKY
        if(action=="start"){
            if(id.isNotBlank())return START_NOT_STICKY
            account=intent.getStringExtra("account").orEmpty()
            if(account.isBlank()||TokenVault(this).account()!=account){stopSelf();return START_NOT_STICKY}
            gps=permitted(Manifest.permission.ACCESS_FINE_LOCATION)&&locations.isProviderEnabled(LocationManager.GPS_PROVIDER)
            sensor=(Build.VERSION.SDK_INT<29||permitted(Manifest.permission.ACTIVITY_RECOGNITION))&&sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)!=null
            if(!gps&&!sensor){stopSelf();return START_NOT_STICKY}
            val prior=WalkingStore(this,account).active()
            id=prior?.optString("id")?.takeIf{it.isNotBlank()}?:UUID.randomUUID().toString()
            started=prior?.optLong("started")?.takeIf{it>0}?:System.currentTimeMillis()
            active=prior?.optLong("activeMs")?:0L;steps=prior?.optInt("steps")?:0;metres=prior?.optDouble("metres",0.0)?:0.0
            gpsReady=prior?.optBoolean("gpsReady")?:false
            val manager=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel("walk","Walking session",NotificationManager.IMPORTANCE_LOW))
            val stop=PendingIntent.getService(this,1,Intent(this,WalkingService::class.java).setAction("finish"),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val open=PendingIntent.getActivity(this,2,Intent(this,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification=NotificationCompat.Builder(this,"walk").setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("Fitbakes walk").setContentText("Walking session active · tap to open").setContentIntent(open).setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,"Finish walk",stop).build()
            if(Build.VERSION.SDK_INT>=29){val type=(if(gps)ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0) or (if(sensor&&Build.VERSION.SDK_INT>=34)ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0);startForeground(41,notification,type)}else startForeground(41,notification)
            resume();handler.post(ticker)
        }else if(id.isNotBlank())when(action){"pause"->pause();"resume"->resume();"finish"->finish();"cancel"->{WalkingStore(this,account).clearActive();id="";stopSelf()}}
        return START_NOT_STICKY
    }
    @SuppressLint("MissingPermission")
    private fun resume(){
        if(!paused)return
        paused=false;since=SystemClock.elapsedRealtime();lastLocation=null;lastStep=null
        if(gps&&permitted(Manifest.permission.ACCESS_FINE_LOCATION))runCatching{locations.requestLocationUpdates(LocationManager.GPS_PROVIDER,1500L,3f,this)}
        if(sensor&&(Build.VERSION.SDK_INT<29||permitted(Manifest.permission.ACTIVITY_RECOGNITION)))sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let{sensors.registerListener(this,it,SensorManager.SENSOR_DELAY_NORMAL)}
        persist()
    }
    private fun pause(){if(!paused){active+= (SystemClock.elapsedRealtime()-since).coerceAtLeast(0);paused=true;since=0;locations.removeUpdates(this);sensors.unregisterListener(this);persist()}}
    private fun persist(){if(id.isBlank())return;val ms=active+if(paused)0L else (SystemClock.elapsedRealtime()-since).coerceAtLeast(0);WalkingStore(this,account).saveActive(payload("id" to id,"started" to started,"activeMs" to ms,"paused" to paused,"steps" to steps,"metres" to metres,"gpsReady" to gpsReady,"gps" to gps,"sensor" to sensor,"checkpoint" to System.currentTimeMillis()))}
    private fun finish(){
        pause()
        val seconds=(active/1000).toInt()
        val store=WalkingStore(this,account)
        if(seconds>0){store.queue(walkingPayload(id,started,System.currentTimeMillis(),seconds,if(sensor)steps else null,if(gpsReady)metres.roundToInt() else null,if(gpsReady)"gps" else "sensor"));scheduleWalkSync(this,account)}
        store.clearActive();id="";stopSelf()
    }
    override fun onSensorChanged(event:SensorEvent){if(paused)return;val value=event.values[0];lastStep?.let{previous->if(value>=previous)steps+=(value-previous).toInt()};lastStep=value}
    override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int){}
    override fun onLocationChanged(location:Location){
        if(paused||!location.hasAccuracy()||location.accuracy>30f)return
        gpsReady=true
        val previous=lastLocation
        if(previous!=null){val seconds=(location.elapsedRealtimeNanos-previous.elapsedRealtimeNanos)/1e9;val d=previous.distanceTo(location);if(seconds>0&&seconds<=30&&d>=3&&d/seconds<=4.5)metres+=d}
        lastLocation=location
    }
    override fun onProviderEnabled(provider:String){}
    override fun onProviderDisabled(provider:String){lastLocation=null}
    @Deprecated("Legacy callback") override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?){}
    override fun onDestroy(){handler.removeCallbacks(ticker);if(id.isNotBlank())pause();locations.removeUpdates(this);sensors.unregisterListener(this);super.onDestroy()}
}
