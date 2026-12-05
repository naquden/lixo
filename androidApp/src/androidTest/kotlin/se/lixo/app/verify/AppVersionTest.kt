package se.lixo.app.verify

import androidx.core.content.pm.PackageInfoCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies the installed app version: versionName is "1.0.1" and versionCode (build number) is 2.
 */
class AppVersionTest {

    @Test
    fun installedApp_hasVersionName101_andVersionCode2() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        assertEquals("1.0.1", info.versionName)
        assertEquals(2L, PackageInfoCompat.getLongVersionCode(info))
    }
}
