package com.baconologies.fitbakes

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

// Only pending data is stored locally, partitioned by verified Laravel account ID.
class WalkingStore(context:Context,private val account:String){
    private val prefs=context.getSharedPreferences("walking_pending_v1",Context.MODE_PRIVATE)
    private val prefix="$account:"
    fun active():JSONObject?=runCatching{JSONObject(prefs.getString(prefix+"active",null)?:return null)}.getOrNull()
    fun saveActive(value:JSONObject){prefs.edit().putString(prefix+"active",value.toString()).commit()}
    fun clearActive(){prefs.edit().remove(prefix+"active").commit()}
    fun queue(value:JSONObject){prefs.edit().putString(prefix+"pending:"+value.getString("client_session_id"),value.toString()).commit()}
    fun pending():List<JSONObject> = prefs.all.filterKeys{it.startsWith(prefix+"pending:")}.values.mapNotNull{runCatching{JSONObject(it as String)}.getOrNull()}
    fun remove(id:String){prefs.edit().remove(prefix+"pending:"+id).commit()}
    fun markFailed(id:String){prefs.edit().putBoolean(prefix+"failed:"+id,true).apply()}
    fun failed(id:String)=prefs.getBoolean(prefix+"failed:"+id,false)
}

fun scheduleWalkSync(context:Context,account:String){
    if(account.isBlank())return
    val work=OneTimeWorkRequestBuilder<WalkSyncWorker>().setInputData(workDataOf("account" to account)).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
    WorkManager.getInstance(context).enqueueUniqueWork("walking-sync-$account",ExistingWorkPolicy.APPEND_OR_REPLACE,work)
}

class WalkSyncWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        val account=inputData.getString("account")?:return Result.failure()
        val vault=TokenVault(applicationContext)
        val token=vault.load()
        if(token.isBlank()||vault.account()!=account)return Result.success()
        val store=WalkingStore(applicationContext,account)
        for(item in store.pending()){
            val id=item.optString("client_session_id")
            if(store.failed(id))continue
            if(vault.account()!=account||vault.load()!=token)return Result.success()
            try{NativeApi().request("walking/sessions",token,item);store.remove(id)}
            catch(e:CancellationException){throw e}
            catch(e:ApiError){if(e.status==401)return Result.success();if(e.status==422||e.status==403){store.markFailed(id);continue};return Result.retry()}
            catch(_:Exception){return Result.retry()}
        }
        return Result.success()
    }
}

fun walkingPayload(id:String,start:Long,end:Long,active:Int,steps:Int?,metres:Int?,source:String):JSONObject=payload(
    "client_session_id" to id,"started_at" to Instant.ofEpochMilli(start).toString(),"ended_at" to Instant.ofEpochMilli(end).toString(),
    "active_duration_seconds" to active,"paused_duration_seconds" to (((end-start)/1000)-active).coerceAtLeast(0),
    "steps" to steps,"distance_metres" to metres,"source" to source
)
