package com.skyzn.notihistory.modern

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Build
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow

object ListenerStatus{val connected=MutableStateFlow(false);val missed=MutableStateFlow(0)}
open class ModernListener:NotificationListenerService(){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private data class Event(val key:String,val pkg:String,val title:String,val body:String,val time:Long,val captured:Long,val ongoing:Boolean,val action:PendingIntent?,val fresh:Boolean,val picture:android.graphics.Bitmap?)
    private val queue=Channel<Event>(256)
    override fun onCreate(){
        super.onCreate()
        scope.launch{
            for(e in queue){
                try{process(e)}catch(ex:CancellationException){throw ex}catch(_:Exception){ListenerStatus.missed.value+=1 /* No notification content in logs. */}
            }
        }
    }
    override fun onListenerConnected(){
        super.onListenerConnected();ListenerStatus.connected.value=true
        runCatching{activeNotifications?.forEach{capture(it,false)}}
    }
    override fun onListenerDisconnected(){
        ListenerStatus.connected.value=false;OriginalLinks.clear()
        runCatching{requestRebind(android.content.ComponentName(this,javaClass))}
        super.onListenerDisconnected()
    }
    override fun onNotificationPosted(sbn:StatusBarNotification){capture(sbn,true)}
    private fun capture(s:StatusBarNotification,fresh:Boolean){
        if(s.packageName==packageName)return
        val n=s.notification?:return
        if(n.flags and Notification.FLAG_GROUP_SUMMARY != 0)return
        val e=n.extras?:return
        val title=e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().take(4096)
        val plain=e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().ifEmpty{e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()}
        val messages=if(Build.VERSION.SDK_INT>=24)runCatching{
            androidx.core.app.NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages.orEmpty().joinToString("\n"){m->
                val sender=m.person?.name
                listOfNotNull(sender?.toString(),m.text?.toString()).joinToString(": ")
            }
        }.getOrDefault("") else ""
        val body=messages.ifEmpty{plain}.ifEmpty{e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n").orEmpty()}.take(32768)
        val picture=runCatching{e.getParcelable<android.graphics.Bitmap>(Notification.EXTRA_PICTURE)}.getOrNull()
        if(queue.trySend(Event(s.key,s.packageName,title,body,s.postTime,System.currentTimeMillis(),n.flags and Notification.FLAG_ONGOING_EVENT != 0,n.contentIntent,fresh,picture)).isFailure)ListenerStatus.missed.value+=1
    }
    private suspend fun process(e:Event){
        val settings=SettingsStore(this).current()
        if(settings.paused||e.pkg in settings.blocked||(e.ongoing&&!settings.ongoing)){OriginalLinks.remember(-1,e.key,e.pkg,e.action);return}
        val dao=HistoryDatabase.get(this).history()
        val previous=dao.latest(e.key)
        val match=previous?.takeIf{it.title==e.title&&it.body==e.body&&it.posted==e.time}
        val id=match?.id?:if(e.fresh){
            val label=runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(e.pkg,0)).toString()}.getOrDefault(e.pkg)
            val id=dao.insert(Record(pkg=e.pkg,label=label,nkey=e.key,title=e.title,body=e.body,posted=e.time,captured=e.captured))
            e.picture?.let{bitmap->
                runCatching{
                    val ratio=minOf(1f,384f/maxOf(bitmap.width,bitmap.height))
                    val small=android.graphics.Bitmap.createScaledBitmap(bitmap,maxOf(1,(bitmap.width*ratio).toInt()),maxOf(1,(bitmap.height*ratio).toInt()),true)
                    val out=java.io.ByteArrayOutputStream()
                    if(small.compress(android.graphics.Bitmap.CompressFormat.JPEG,70,out)&&out.size()<=65536)out.toByteArray() else null
                }.getOrNull()?.let{dao.picture(Picture(id,it))}
            }
            id
        }else -1
        if(ListenerStatus.connected.value)OriginalLinks.remember(id,e.key,e.pkg,e.action)
    }
    override fun onDestroy(){ListenerStatus.connected.value=false;queue.close();scope.cancel();OriginalLinks.clear();super.onDestroy()}
}
