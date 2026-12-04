package se.lixo.app.verify

import androidx.core.content.pm.PackageInfoCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies the installed app version: versionName is "1.0.0" and versionCode (build number) is 1.
 */
class AppVersionTest {

    @Test
    fun installedApp_hasVersionName100_andVersionCode1() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        assertEquals("1.0.0", info.versionName)
        assertEquals(1L, PackageInfoCompat.getLongVersionCode(info))
    }
}
