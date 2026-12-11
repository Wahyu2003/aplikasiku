package com.skyzn.notihistory.modern

import android.app.PendingIntent
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OriginalLinksTest{
    @Test fun reuseInvalidatesOldAndQueuedLinks(){
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        val a=PendingIntent.getActivity(c,4401,Intent(c,ModernActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b=PendingIntent.getActivity(c,4402,Intent(c,ModernActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try{
            OriginalLinks.clear()
            val t1=OriginalLinks.prepare("a","pkg.a",a)
            OriginalLinks.remember(1,t1)
            assertEquals(a,OriginalLinks.get(1))
            val t2=OriginalLinks.prepare("b","pkg.a",a)
            assertNull(OriginalLinks.get(1))
            OriginalLinks.remember(1,t1)
            assertNull(OriginalLinks.get(1))
            OriginalLinks.remember(2,t2)
            assertEquals(a,OriginalLinks.get(2))
            val t3=OriginalLinks.prepare("c","pkg.b",b)
            OriginalLinks.remember(3,t3)
            OriginalLinks.clear("pkg.a")
            assertNull(OriginalLinks.get(2));assertEquals(b,OriginalLinks.get(3))
        }finally{OriginalLinks.clear();a.cancel();b.cancel()}
    }
}
