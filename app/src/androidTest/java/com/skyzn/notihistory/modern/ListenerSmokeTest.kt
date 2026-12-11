package com.skyzn.notihistory.modern

import android.app.NotificationManager
import android.content.ComponentName
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Intended for a disposable emulator, not a phone with personal history. */
@RunWith(AndroidJUnit4::class)
class ListenerSmokeTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext
    private fun shell(command:String):String=
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use{it.readText()}
    @Test fun capturesNotificationPostedByAnotherPackage()=runBlocking{
        val component=ComponentName(context,com.skyzn.notihistory.HistoryListener::class.java)
        val manager=context.getSystemService(NotificationManager::class.java)!!
        val hadAccess=manager.isNotificationListenerAccessGranted(component)
        val token="audit_"+System.currentTimeMillis()
        val dao=HistoryDatabase.get(context).history()
        try{
            if(!hadAccess)shell("cmd notification allow_listener "+component.flattenToString())
            withTimeout(20000){while(!ListenerStatus.connected.value)delay(200)}
            shell("cmd notification post -t Audit "+token+" "+token)
            val records=withTimeout(15000){
                var found=emptyList<Record>()
                while(found.isEmpty()){
                    found=dao.records(null,false,0,Long.MAX_VALUE,token,10).first()
                    if(found.isEmpty())delay(250)
                }
                found
            }
            assertTrue(records.any{it.pkg!=context.packageName && it.body.contains(token)})
        }finally{
            dao.records(null,false,0,Long.MAX_VALUE,token,10).first().forEach{dao.delete(it.id);OriginalLinks.remove(it.id)}
            if(!hadAccess)shell("cmd notification disallow_listener "+component.flattenToString())
        }
    }
}
