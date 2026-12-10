package se.lixo.app.verify

import androidx.core.content.pm.PackageInfoCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies the installed app version: versionName is "1.1.1" and versionCode (build number) is 6.
 */
class AppVersionTest {

    @Test
    fun installedApp_hasVersionName111_andVersionCode6() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        assertEquals("1.1.1", info.versionName)
        assertEquals(6L, PackageInfoCompat.getLongVersionCode(info))
    }
}
