package com.skyzn.notihistory.modern

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Build
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow

object ListenerStatus{val connected=MutableStateFlow(false)}
class ModernListener:NotificationListenerService(){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private data class Event(val key:String,val pkg:String,val title:String,val body:String,val time:Long,val ongoing:Boolean,val action:PendingIntent?,val fresh:Boolean)
    private val queue=Channel<Event>(Channel.UNLIMITED)
    override fun onCreate(){
        super.onCreate()
        scope.launch{
            for(e in queue){
                try{process(e)}catch(ex:CancellationException){throw ex}catch(_:Exception){/* No notification content in logs. */}
            }
        }
    }
    override fun onListenerConnected(){
        super.onListenerConnected();ListenerStatus.connected.value=true
        runCatching{activeNotifications?.forEach{capture(it,false)}}
    }
    override fun onListenerDisconnected(){
        ListenerStatus.connected.value=false;OriginalLinks.clear()
        runCatching{requestRebind(android.content.ComponentName(this,ModernListener::class.java))}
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
            Notification.MessagingStyle.Message.getMessagesFromBundleArray(e.getParcelableArray(Notification.EXTRA_MESSAGES)).joinToString("\n"){m->
                val sender=if(Build.VERSION.SDK_INT>=28)m.senderPerson?.name else m.sender
                listOfNotNull(sender?.toString(),m.text?.toString()).joinToString(": ")
            }
        }.getOrDefault("") else ""
        val body=messages.ifEmpty{plain}.ifEmpty{e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n").orEmpty()}.take(32768)
        queue.trySend(Event(s.key,s.packageName,title,body,s.postTime,n.flags and Notification.FLAG_ONGOING_EVENT != 0,n.contentIntent,fresh))
    }
    private suspend fun process(e:Event){
        val settings=SettingsStore(this).current()
        if(settings.paused||e.pkg in settings.blocked||(e.ongoing&&!settings.ongoing)){OriginalLinks.remember(-1,e.key,e.pkg,e.action);return}
        val dao=HistoryDatabase.get(this).history()
        val previous=dao.latest(e.key)
        val match=previous?.takeIf{it.title==e.title&&it.body==e.body&&it.posted==e.time}
        val id=match?.id?:if(e.fresh){
            val label=runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(e.pkg,0)).toString()}.getOrDefault(e.pkg)
            dao.insert(Record(pkg=e.pkg,label=label,nkey=e.key,title=e.title,body=e.body,posted=e.time))
        }else -1
        if(ListenerStatus.connected.value)OriginalLinks.remember(id,e.key,e.pkg,e.action)
    }
    override fun onDestroy(){ListenerStatus.connected.value=false;queue.close();scope.cancel();OriginalLinks.clear();super.onDestroy()}
}
