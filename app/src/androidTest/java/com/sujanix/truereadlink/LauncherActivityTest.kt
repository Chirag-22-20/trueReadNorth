package com.sujanix.truereadlink

import android.content.Intent
import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sujanix.truereadlink.ui.activity.StartActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherActivityTest {
    @Test
    fun manifestLauncherResolvesToStartActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val launcherIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
        val resolved = context.packageManager.resolveActivity(launcherIntent, 0)

        assertEquals(StartActivity::class.java.name, resolved?.activityInfo?.name)
    }

    @Test
    @Suppress("DEPRECATION")
    fun launcherActivityIsEnabledAndExported() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, StartActivity::class.java),
            0
        )

        assertTrue(info.enabled)
        assertTrue(info.exported)
    }
}
