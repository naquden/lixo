package se.lixo.app

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import se.lixo.app.ui.theme.LixoWidthClass
import se.lixo.app.ui.theme.boundedAspectBoxMaxWidth
import se.lixo.app.ui.theme.classifyLixoWindow
import se.lixo.app.ui.theme.wardrobeTabletColumns

class TabletAdaptiveLayoutTest {

    @Test
    fun classifyLixoWindow_phonesAreCompactAndNotTablet() {
        val sizes = listOf(360.dp to 640.dp, 411.dp to 915.dp, 599.dp to 900.dp)
        sizes.forEach { (w, h) ->
            val layout = classifyLixoWindow(w, h)
            assertEquals(LixoWidthClass.COMPACT, layout.widthClass, "Expected COMPACT for ${w}x${h}")
            assertFalse(layout.isTablet, "Expected isTablet=false for ${w}x${h}")
            assertFalse(layout.isTabletLandscape, "Expected isTabletLandscape=false for ${w}x${h}")
            assertEquals(20.dp, layout.screenHorizontalPadding)
        }
    }

    @Test
    fun classifyLixoWindow_portraitTabletsAreMediumOrExpandedAndNotLandscape() {
        listOf(600.dp to 960.dp, 768.dp to 1024.dp, 839.dp to 1194.dp).forEach { (w, h) ->
            val layout = classifyLixoWindow(w, h)
            assertEquals(LixoWidthClass.MEDIUM, layout.widthClass, "Expected MEDIUM for ${w}x${h}")
            assertTrue(layout.isTablet)
            assertFalse(layout.isExpanded)
            assertFalse(layout.isTabletLandscape)
            assertEquals(28.dp, layout.screenHorizontalPadding)
        }

        val ipad13Portrait = classifyLixoWindow(1032.dp, 1376.dp)
        assertEquals(LixoWidthClass.EXPANDED, ipad13Portrait.widthClass)
        assertTrue(ipad13Portrait.isTablet)
        assertTrue(ipad13Portrait.isExpanded)
        assertFalse(ipad13Portrait.isTabletLandscape)
    }

    @Test
    fun classifyLixoWindow_landscapeTabletsAreExpandedAndTabletLandscape() {
        listOf(1024.dp to 768.dp, 1280.dp to 800.dp, 1376.dp to 1032.dp).forEach { (w, h) ->
            val layout = classifyLixoWindow(w, h)
            assertEquals(LixoWidthClass.EXPANDED, layout.widthClass, "Expected EXPANDED for ${w}x${h}")
            assertTrue(layout.isTablet)
            assertTrue(layout.isExpanded)
            assertTrue(layout.isLandscape)
            assertTrue(layout.isTabletLandscape)
        }
    }

    @Test
    fun wardrobeTabletColumns_scalesAcrossTabletWidths() {
        assertTrue(wardrobeTabletColumns(600f) in 3..7)
        assertTrue(wardrobeTabletColumns(700f) >= 4, "Expected >=4 columns for 700dp landscape pane")
        assertTrue(wardrobeTabletColumns(900f) >= 5, "Expected >=5 columns for 900dp portrait container")
        assertTrue(wardrobeTabletColumns(1200f) in 3..7)
    }

    @Test
    fun boundedAspectBoxMaxWidth_keepsNordenMapInsideLandscapeViewport() {
        val nordenAspect = 0.85f
        val chromeReserve = 210.dp

        listOf(800.dp, 768.dp).forEach { viewportHeight ->
            val maxWidth = boundedAspectBoxMaxWidth(
                viewportHeight = viewportHeight,
                chromeReserve = chromeReserve,
                aspect = nordenAspect
            )
            val resultingHeight = maxWidth / nordenAspect
            assertTrue(
                resultingHeight <= viewportHeight - chromeReserve + 0.5.dp,
                "Expected map height $resultingHeight <= ${viewportHeight - chromeReserve} for viewportHeight=$viewportHeight"
            )
        }
    }
}
