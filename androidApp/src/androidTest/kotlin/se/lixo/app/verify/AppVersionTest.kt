package se.lixo.app.verify

import androidx.core.content.pm.PackageInfoCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies the installed app version: versionName is "1.0.2" and versionCode (build number) is 4.
 */
class AppVersionTest {

    @Test
    fun installedApp_hasVersionName102_andVersionCode4() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        assertEquals("1.0.2", info.versionName)
        assertEquals(4L, PackageInfoCompat.getLongVersionCode(info))
    }
}
