package com.skyzn.notihistory.modern

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.work.*
import java.util.concurrent.TimeUnit

private val Context.settings by preferencesDataStore("settings")
data class Preferences(val paused:Boolean=false,val blocked:Set<String> = emptySet(),val days:Int=0,val theme:String="system",val locked:Boolean=false,val ongoing:Boolean=false)
class SettingsStore(private val c:Context){
    private val store=c.applicationContext.settings
    companion object{
        val PAUSED=booleanPreferencesKey("paused")
        val BLOCKED=stringSetPreferencesKey("blocked")
        val DAYS=intPreferencesKey("days")
        val THEME=stringPreferencesKey("theme")
        val LOCKED=booleanPreferencesKey("locked")
        val ONGOING=booleanPreferencesKey("ongoing")
    }
    val flow=store.data.map{Preferences(it[PAUSED]?:false,it[BLOCKED]?:emptySet(),it[DAYS]?:0,it[THEME]?:"system",it[LOCKED]?:false,it[ONGOING]?:false)}
    suspend fun <T> set(key:androidx.datastore.preferences.core.Preferences.Key<T>,value:T){store.edit{it[key]=value}}
    suspend fun block(pkg:String,blocked:Boolean){store.edit{val old=it[BLOCKED]?:emptySet();it[BLOCKED]=if(blocked)old+pkg else old-pkg}}
    suspend fun current()=flow.first()
}
class RetentionWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
    override suspend fun doWork():Result{
        return try{
            val days=SettingsStore(applicationContext).current().days
            if(days>0)HistoryDatabase.get(applicationContext).history().prune(System.currentTimeMillis()-days*86400000L)
            Result.success()
        }catch(e:Exception){Result.retry()}
    }
    companion object{
        fun schedule(c:Context){
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("retention",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<RetentionWorker>(1,TimeUnit.DAYS).build())
        }
    }
}
