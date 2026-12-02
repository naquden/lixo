package se.lixo.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import se.lixo.app.data.geo.MapProjection
import se.lixo.app.data.geo.WorldMapData
import se.lixo.app.data.geo.gridBounds
import se.lixo.app.domain.content.GeographyCountries
import se.lixo.app.domain.content.MapViewport

/**
 * Verifies the bundled `files/geo/world_map.json` (plan 079) built by
 * `tools/map_pipeline/build_map.py`: the 194 countries of [GeographyCountries] are all there, the
 * land-border graph is symmetric and matches a Swedish school atlas on a set of spot checks, and
 * [WorldMapData.hitTest] resolves taps the way the map picker needs it to.
 */
class WorldMapDataTest {

    private fun repoFile(relative: String): File {
        var dir: File? = File(".").absoluteFile
        var depth = 0
        while (dir != null && depth < 8) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
            depth++
        }
        fail("could not locate $relative walking up from ${File(".").absolutePath}")
    }

    private fun mapFile(): File =
        repoFile("composeApp/src/commonMain/composeResources/${WorldMapData.RESOURCE_PATH}")

    private val map: WorldMapData by lazy { WorldMapData.parse(mapFile().readText()) }

    @Test
    fun bundledMap_isUnderTheSizeBudget() {
        assertTrue(mapFile().length() <= 1_500_000, "world_map.json is ${mapFile().length()} bytes")
    }

    @Test
    fun everyRankedCountry_hasAShapeAndNothingExtraIsClickable() {
        assertEquals(1, map.version)
        assertEquals(
            GeographyCountries.RANKED.map { it.iso2 }.toSet(),
            map.countries.map { it.iso2 }.toSet()
        )
        assertEquals(194, map.countries.size)
        map.countries.forEach { country ->
            assertTrue(country.rings.isNotEmpty(), "${country.iso2} has no outline")
            country.rings.forEach { ring ->
                assertTrue(ring.size >= 3, "${country.iso2} has a degenerate ring of ${ring.size}")
            }
            assertTrue(country.bbox.contains(country.core.minX, country.core.minY), "${country.iso2} core")
            assertTrue(country.bbox.contains(country.core.maxX, country.core.maxY), "${country.iso2} core")
            assertTrue(country.bbox.contains(country.labelX.toDouble(), country.labelY.toDouble()))
        }
        assertTrue(map.context.isNotEmpty(), "the grey context shapes (Grönland, Antarktis, ...) are missing")
    }

    @Test
    fun noRing_everStepsMoreThanHalfAWorldSideways() {
        // `tools/map_pipeline/build_map.py` cuts every outline at +-180 degrees. A ring that still
        // jumped straight from +179 to -179 would be filled as a band right across the map it is
        // drawn on -- which is exactly what Ryssland and Fiji used to do on, say, the Norden crop.
        val halfWorld = MapProjection.GRID / 2
        val rings = map.countries.flatMap { country -> country.rings.map { country.iso2 to it } } +
            map.context.flatMapIndexed { index, shape -> shape.rings.map { "context[$index]" to it } }
        rings.forEach { (name, ring) ->
            for (i in 0 until ring.size) {
                val next = if (i == ring.size - 1) 0 else i + 1
                val step = kotlin.math.abs(ring.xs[i] - ring.xs[next])
                assertTrue(step < halfWorld, "$name jumps $step grid units between two points")
            }
        }
    }

    @Test
    fun antimeridianCountries_areClickableOnBothSidesOfTheDateLine() {
        // Ryssland is cut into a Eurasian piece ending at +180 and a Chukotka piece starting at -180.
        assertEquals("ru", hit(100.00, 60.00))
        assertEquals("ru", hit(-177.65, 67.23))
        // Fiji straddles the date line: Viti Levu lies east of it, the Lau islands west of it. On
        // the wrapping Oceania crop a tap west of 180 degrees arrives one world width to the east.
        assertEquals("fj", map.hitTest(MapProjection.x(178.00), MapProjection.y(-17.83), 0.0, MapViewport.WORLD))
        assertEquals("fj", map.hitTest(MapProjection.x(-178.95), MapProjection.y(-17.24), 0.0, MapViewport.WORLD))
        assertEquals(
            "fj",
            map.hitTest(
                MapProjection.x(-178.95) + MapProjection.GRID,
                MapProjection.y(-17.24),
                0.0,
                MapViewport.OCEANIA
            )
        )
    }

    @Test
    fun landBorders_areSymmetricAndOnlyBetweenKnownCountries() {
        val known = map.countries.map { it.iso2 }.toSet()
        map.countries.forEach { country ->
            assertEquals(country.neighbours.sorted(), country.neighbours, "${country.iso2} unsorted")
            assertEquals(country.neighbours.distinct(), country.neighbours, "${country.iso2} duplicates")
            country.neighbours.forEach { other ->
                assertTrue(other in known, "${country.iso2} borders unknown $other")
                assertTrue(
                    country.iso2 in map.neighboursOf(other),
                    "${country.iso2}-$other is not symmetric"
                )
            }
        }
    }

    @Test
    fun landBorders_matchTheAtlasOnSpotChecks() {
        assertEquals(listOf("fi", "no"), map.neighboursOf("se"))
        assertEquals(emptyList<String>(), map.neighboursOf("is"))
        assertEquals(emptyList<String>(), map.neighboursOf("jp"))
        assertEquals(emptyList<String>(), map.neighboursOf("cy"))
        assertEquals(listOf("de"), map.neighboursOf("dk"))
        assertEquals(listOf("gb"), map.neighboursOf("ie"))
        assertEquals(listOf("es", "fr"), map.neighboursOf("ad"))
        assertEquals(listOf("it"), map.neighboursOf("va"))
        assertEquals(listOf("it"), map.neighboursOf("sm"))
        assertEquals(listOf("at", "ch"), map.neighboursOf("li"))
        assertEquals(14, map.neighboursOf("ru").size)
        assertEquals(14, map.neighboursOf("cn").size)

        // Italien omger både San Marino och Vatikanstaten.
        assertTrue(map.neighboursOf("it").containsAll(listOf("sm", "va")))

        // Somaliland is a separate Natural Earth shape, so dj-so comes from neighbour_overrides.txt.
        assertTrue("dj" in map.neighboursOf("so"))
        assertTrue("so" in map.neighboursOf("dj"))

        // Franska Guyana is overridden away, which restores "alla i Sydamerika utom Chile och Ecuador".
        assertEquals(
            listOf("ar", "bo", "co", "gy", "pe", "py", "sr", "uy", "ve"),
            map.neighboursOf("br")
        )
        assertTrue("br" !in map.neighboursOf("fr"))
        assertTrue("sr" !in map.neighboursOf("fr"))
    }

    @Test
    fun hitTest_findsTheCountryUnderAnInlandPoint() {
        assertEquals("se", hit(15.20, 59.27))
        assertEquals("no", hit(10.75, 59.91))
        assertEquals("fi", hit(24.94, 60.17))
        assertEquals("fr", hit(2.35, 48.86))
        assertEquals("us", hit(-98.50, 39.00))
    }

    @Test
    fun hitTest_prefersAnEnclaveOverTheCountryAroundIt() {
        assertEquals("ls", hit(28.22, -29.60))
        assertEquals("za", hit(25.00, -27.00))
        assertEquals("sm", hit(12.46, 43.94))
    }

    @Test
    fun hitTest_resolvesVatikanstatenThroughItsMarkerZone() {
        val vatican = assertNotNull(map.country("va"))
        val x = vatican.labelX.toDouble()
        val y = vatican.labelY.toDouble()
        // Vatikanstaten is ~30 grid units across, so a tap 60 units away misses the outline but is
        // well inside a marker zone of 400 units (the ~24dp the picker uses when zoomed out).
        assertEquals("va", map.hitTest(x + 60.0, y, tolerance = 400.0, viewport = MapViewport.EUROPE_MICRO))
        assertEquals("it", map.hitTest(x + 60.0, y, tolerance = 1.0, viewport = MapViewport.EUROPE_MICRO))
    }

    @Test
    fun hitTest_returnsNullOutAtSea() {
        // Mid-Atlantic, ~1500 km from the nearest coast; the tolerance is ~19 km.
        assertNull(map.hitTest(MapProjection.x(-35.0), MapProjection.y(35.0), tolerance = 500.0))
    }

    @Test
    fun shapesIn_coversTheViewportAndNothingFarOutsideIt() {
        val nordic = map.shapesIn(MapViewport.NORDEN).map { it.iso2 }
        assertTrue(nordic.containsAll(listOf("se", "no", "dk", "fi", "ee", "lv", "lt")))
        assertTrue("is" !in nordic)
        assertTrue("au" !in nordic)
        assertTrue("br" !in nordic)

        val nordicWide = map.shapesIn(MapViewport.NORDEN_WIDE).map { it.iso2 }
        assertTrue(nordicWide.containsAll(listOf("is", "gb", "de", "se", "fi")))

        // The Asia overview reaches Russia's Siberian label point as well as Japan and Indonesia.
        val asia = map.shapesIn(MapViewport.ASIA).map { it.iso2 }
        assertTrue(asia.containsAll(listOf("ru", "cn", "jp", "mn", "id")))

        // The wrapping Oceania crop has to reach Fiji, Tonga, Samoa and Kiribati across 180 degrees.
        val oceania = map.shapesIn(MapViewport.OCEANIA).map { it.iso2 }
        assertTrue(oceania.containsAll(listOf("fj", "to", "ws", "ki", "nz", "pg", "au")))

        assertEquals(194, map.shapesIn(MapViewport.WORLD).size)
    }

    @Test
    fun gridBounds_wrapPastTheAntimeridianForOceania() {
        val bounds = MapViewport.OCEANIA.gridBounds()
        assertTrue(bounds.maxX > MapProjection.GRID, "Oceania must extend past 180 degrees east")
        assertTrue(MapViewport.WORLD.gridBounds().maxX <= MapProjection.GRID.toDouble())
    }

    @Test
    fun projection_roundTripsDegrees() {
        listOf(-179.0, -35.0, 0.0, 18.07, 179.0).forEach { lon ->
            assertEquals(lon, MapProjection.lon(MapProjection.x(lon)), 0.001)
        }
        listOf(-84.0, -33.9, 0.0, 59.33, 84.0).forEach { lat ->
            assertEquals(lat, MapProjection.lat(MapProjection.y(lat)), 0.001)
        }
    }

    private fun hit(lon: Double, lat: Double): String? =
        map.hitTest(MapProjection.x(lon), MapProjection.y(lat), tolerance = 0.0)
}
