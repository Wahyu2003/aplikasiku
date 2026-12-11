package com.skyzn.notihistory.modern

import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivacyManifestTest {
    @Test fun manifestHasNoInternetAndNoAutoBackup(){
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        val info=c.packageManager.getPackageInfo(c.packageName,PackageManager.GET_PERMISSIONS)
        assertFalse(info.requestedPermissions.orEmpty().contains("android.permission.INTERNET"))
        assertEquals(0,c.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }
}
