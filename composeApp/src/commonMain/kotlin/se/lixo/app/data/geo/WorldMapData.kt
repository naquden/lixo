package se.lixo.app.data.geo

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import lixo.composeapp.generated.resources.Res
import se.lixo.app.domain.content.MapViewport

/**
 * The bundled world map for the geography map course (plan 079), built by
 * `tools/map_pipeline/build_map.py` from Natural Earth 1:50m.
 *
 * All coordinates are integers on a square Web Mercator grid of [MapProjection.GRID] units
 * ("grid units" below), x growing eastwards from 180 degrees west and y growing *southwards* from
 * 85 degrees north. One unit is roughly 38 m at the equator. Rings are not closed; the renderer
 * closes them and fills with the even-odd rule, which is what makes the holes (Lesotho inside
 * Sydafrika, San Marino and Vatikanstaten inside Italien) work for both drawing and hit testing.
 */
class WorldMapData internal constructor(
    val version: Int,
    val source: String,
    val countries: List<MapCountry>,
    val context: List<MapShape>
) {
    private val byIso: Map<String, MapCountry> = countries.associateBy { it.iso2 }

    /** The country with this lowercase iso2, or `null` if the map does not know it. */
    fun country(iso2: String): MapCountry? = byIso[iso2.lowercase()]

    /**
     * The iso2 codes of [iso2]'s land neighbours, sorted, or an empty list for an island country
     * (Island, Japan, Madagaskar, ...) or an unknown code.
     */
    fun neighboursOf(iso2: String): List<String> = country(iso2)?.neighbours.orEmpty()

    /**
     * Every country with at least one outline overlapping [viewport], in map order. The filter is
     * a conservative box test, so the handful of countries Natural Earth splits at the antimeridian
     * (Ryssland, USA, Fiji, Nya Zeeland, Kiribati) have a world-wide [MapCountry.bbox] and can come
     * back for a viewport where none of their shapes is actually on screen. Drawing them is a
     * no-op after clipping.
     */
    fun shapesIn(viewport: MapViewport): List<MapCountry> {
        val bounds = viewport.gridBounds()
        return countries.filter { bounds.intersects(it.bbox, viewport.wrap) }
    }

    /** Every grey, non-clickable context shape overlapping [viewport] (Grönland, Västsahara, ...). */
    fun contextIn(viewport: MapViewport): List<MapShape> {
        val bounds = viewport.gridBounds()
        return context.filter { bounds.intersects(it.bbox, viewport.wrap) }
    }

    /**
     * The country at ([x], [y]), both in grid units, or `null` when the tap landed in the open sea.
     * [tolerance] is how far from a country the tap may be and still count — the caller converts
     * its dp hit slop to grid units for the current zoom.
     *
     * Three passes, in order:
     *  1. a country smaller than [tolerance] across is treated as a marker at its label point, so
     *     Vatikanstaten and Nauru win over whatever is drawn under or around them;
     *  2. a country whose outline contains the point, smallest first, so an enclave beats its host
     *     (Lesotho over Sydafrika);
     *  3. otherwise the country whose outline is nearest, if that is within [tolerance].
     *
     * Pure: no state, no resources, no coroutines. Pass [viewport] to restrict the candidates to
     * what is on screen and to handle the antimeridian for [MapViewport.wrap] viewports.
     */
    fun hitTest(x: Double, y: Double, tolerance: Double, viewport: MapViewport? = null): String? {
        val candidates = viewport?.let { shapesIn(it) } ?: countries
        val wrap = viewport?.wrap == true
        val xs = if (wrap) listOf(x, x - MapProjection.GRID, x + MapProjection.GRID) else listOf(x)

        var marker: MapCountry? = null
        var markerDistance = tolerance
        for (country in candidates) {
            if (!country.isMarkerSized(tolerance)) continue
            for (candidateX in xs) {
                val distance = country.distanceToLabel(candidateX, y)
                if (distance <= markerDistance) {
                    marker = country
                    markerDistance = distance
                }
            }
        }
        if (marker != null) return marker.iso2

        var hit: MapCountry? = null
        for (country in candidates) {
            for (candidateX in xs) {
                if (!country.contains(candidateX, y)) continue
                if (hit == null || country.bbox.area() < hit.bbox.area()) hit = country
            }
        }
        if (hit != null) return hit.iso2

        var nearest: MapCountry? = null
        var nearestDistance = tolerance
        for (country in candidates) {
            for (candidateX in xs) {
                if (!country.bbox.contains(candidateX, y, nearestDistance)) continue
                val distance = country.distanceToOutline(candidateX, y)
                if (distance <= nearestDistance) {
                    nearest = country
                    nearestDistance = distance
                }
            }
        }
        return nearest?.iso2
    }

    companion object {
        /** Path of the bundled map inside `composeResources` (see `Res.readBytes`). */
        const val RESOURCE_PATH = "files/geo/world_map.json"

        private val json = Json { ignoreUnknownKeys = true }
        private val loadMutex = Mutex()
        private var cached: WorldMapData? = null

        /**
         * Parses the raw `world_map.json` text. Exposed so host tests (which cannot touch the
         * module-internal `Res`) can read the committed file straight off disk.
         */
        fun parse(rawJson: String): WorldMapData {
            val file = json.decodeFromString(WorldMapFile.serializer(), rawJson)
            require(file.scale == MapProjection.GRID) {
                "world_map.json scale ${file.scale} != expected ${MapProjection.GRID}"
            }
            return WorldMapData(
                version = file.version,
                source = file.source,
                countries = file.countries.map { it.toCountry() },
                context = file.context.map { MapShape(it.polys.map(::decodeRing)) }
            )
        }

        /**
         * The bundled map, parsed once per process and then handed out from a cache. Loading takes
         * a few hundred milliseconds, so callers should show a spinner the first time.
         */
        suspend fun load(): WorldMapData {
            cached?.let { return it }
            return loadMutex.withLock {
                cached ?: withContext(Dispatchers.Default) {
                    parse(Res.readBytes(RESOURCE_PATH).decodeToString())
                }.also { cached = it }
            }
        }

        private fun decodeRing(delta: List<Int>): MapRing {
            val count = delta.size / 2
            val xs = IntArray(count)
            val ys = IntArray(count)
            var x = 0
            var y = 0
            for (i in 0 until count) {
                x += delta[i * 2]
                y += delta[i * 2 + 1]
                xs[i] = x
                ys[i] = y
            }
            return MapRing(xs, ys)
        }

        private fun MapCountryDto.toCountry(): MapCountry = MapCountry(
            iso2 = iso2,
            bbox = MapBounds(bbox[0].toDouble(), bbox[1].toDouble(), bbox[2].toDouble(), bbox[3].toDouble()),
            core = MapBounds(core[0].toDouble(), core[1].toDouble(), core[2].toDouble(), core[3].toDouble()),
            labelX = label[0],
            labelY = label[1],
            neighbours = neighbours,
            rings = polys.map(::decodeRing)
        )
    }
}

/** One closed outline, as parallel coordinate arrays in grid units (no duplicated closing point). */
class MapRing(val xs: IntArray, val ys: IntArray) {
    val size: Int get() = xs.size
}

/** An axis-aligned box in grid units. y grows southwards, so [minY] is the *northern* edge. */
data class MapBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
    fun area(): Double = (maxX - minX) * (maxY - minY)

    /** True when ([x], [y]) is inside the box, grown by [slop] on every side. */
    fun contains(x: Double, y: Double, slop: Double = 0.0): Boolean =
        x >= minX - slop && x <= maxX + slop && y >= minY - slop && y <= maxY + slop

    val width: Double get() = maxX - minX

    val height: Double get() = maxY - minY

    /** True when [other] overlaps this box, also one world width to the east when [wrap]. */
    fun intersects(other: MapBounds, wrap: Boolean = false): Boolean {
        if (overlaps(other, 0.0)) return true
        return wrap && (overlaps(other, MapProjection.GRID.toDouble()) ||
            overlaps(other, -MapProjection.GRID.toDouble()))
    }

    private fun overlaps(other: MapBounds, shiftX: Double): Boolean =
        other.minX + shiftX <= maxX && other.maxX + shiftX >= minX &&
            other.minY <= maxY && other.maxY >= minY
}

/** A grey, non-clickable shape: Grönland, Västsahara, Kosovo, Taiwan, Antarktis, ... */
class MapShape(val rings: List<MapRing>) {
    val bbox: MapBounds = boundsOf(rings)
}

/** One of the 194 clickable countries. */
class MapCountry(
    val iso2: String,
    /** Box around every drawn ring, remote islands included (Svalbard for Norge, Azorerna for Portugal). */
    val bbox: MapBounds,
    /** Box around the biggest landmass only — what to zoom to, and where the country "is". */
    val core: MapBounds,
    val labelX: Int,
    val labelY: Int,
    val neighbours: List<String>,
    val rings: List<MapRing>
) {
    /** Even-odd point-in-polygon across every ring, so enclaves punch through their host. */
    fun contains(x: Double, y: Double): Boolean {
        if (!bbox.contains(x, y)) return false
        var inside = false
        for (ring in rings) {
            val size = ring.size
            for (i in 0 until size) {
                val j = if (i == size - 1) 0 else i + 1
                val y1 = ring.ys[i].toDouble()
                val y2 = ring.ys[j].toDouble()
                if ((y1 > y) == (y2 > y)) continue
                val x1 = ring.xs[i].toDouble()
                val x2 = ring.xs[j].toDouble()
                if (x < x1 + (y - y1) * (x2 - x1) / (y2 - y1)) inside = !inside
            }
        }
        return inside
    }

    /**
     * True when the whole country is smaller than [size] across, i.e. it is a dot at this zoom and
     * should be tapped through its label marker rather than its outline.
     */
    fun isMarkerSized(size: Double): Boolean = core.width < size && core.height < size

    /** Grid-unit distance from ([x], [y]) to the label point. */
    fun distanceToLabel(x: Double, y: Double): Double = hypot(x - labelX, y - labelY)

    /** Grid-unit distance from ([x], [y]) to the nearest point of the country's outline. */
    fun distanceToOutline(x: Double, y: Double): Double {
        var best = Double.MAX_VALUE
        for (ring in rings) {
            val size = ring.size
            for (i in 0 until size) {
                val j = if (i == size - 1) 0 else i + 1
                val x1 = ring.xs[i].toDouble()
                val y1 = ring.ys[i].toDouble()
                val dx = ring.xs[j] - x1
                val dy = ring.ys[j] - y1
                val lengthSquared = dx * dx + dy * dy
                val t = if (lengthSquared == 0.0) {
                    0.0
                } else {
                    min(1.0, max(0.0, ((x - x1) * dx + (y - y1) * dy) / lengthSquared))
                }
                best = min(best, hypot(x - (x1 + t * dx), y - (y1 + t * dy)))
            }
        }
        return best
    }

    private fun hypot(dx: Double, dy: Double): Double = sqrt(dx * dx + dy * dy)
}

/**
 * Web Mercator on a square integer grid, the one projection shared by the Python pipeline
 * (`tools/map_pipeline/build_map.py`) and the app.
 */
object MapProjection {
    /** Side of the grid, 2^20. Also `world_map.json`'s `scale`. */
    const val GRID: Int = 1 shl 20

    /** Latitudes beyond this stretch to infinity in Mercator, so they are clamped like web maps do. */
    const val LAT_CLAMP_DEG: Double = 85.0

    /** Longitude (degrees) to grid x. Values beyond 180 degrees east map past [GRID], see [MapViewport.wrap]. */
    fun x(lonDeg: Double): Double = (lonDeg + 180.0) / 360.0 * GRID

    /** Latitude (degrees) to grid y, growing southwards. */
    fun y(latDeg: Double): Double {
        val clamped = min(max(latDeg, -LAT_CLAMP_DEG), LAT_CLAMP_DEG)
        val sinLat = sin(clamped * PI / 180.0)
        return (0.5 - ln((1.0 + sinLat) / (1.0 - sinLat)) / (4.0 * PI)) * GRID
    }

    /** Grid x back to a longitude in degrees. */
    fun lon(x: Double): Double = x / GRID * 360.0 - 180.0

    /** Grid y back to a latitude in degrees. */
    fun lat(y: Double): Double = atan(sinh(PI * (1.0 - 2.0 * (y / GRID)))) * 180.0 / PI
}

/** The viewport's bounds in grid units. For a [MapViewport.wrap] viewport `maxX` is past [MapProjection.GRID]. */
fun MapViewport.gridBounds(): MapBounds = MapBounds(
    minX = MapProjection.x(west),
    minY = MapProjection.y(north),
    maxX = MapProjection.x(east),
    maxY = MapProjection.y(south)
)

/** True when the country's label point is inside [viewport] — "the child can see this country here". */
fun MapCountry.isVisibleIn(viewport: MapViewport): Boolean {
    val bounds = viewport.gridBounds()
    val x = labelX.toDouble()
    val shifted = if (viewport.wrap && x < bounds.minX) x + MapProjection.GRID else x
    return bounds.contains(shifted, labelY.toDouble())
}

private fun boundsOf(rings: List<MapRing>): MapBounds {
    var minX = Int.MAX_VALUE
    var minY = Int.MAX_VALUE
    var maxX = Int.MIN_VALUE
    var maxY = Int.MIN_VALUE
    for (ring in rings) {
        for (i in 0 until ring.size) {
            minX = min(minX, ring.xs[i])
            maxX = max(maxX, ring.xs[i])
            minY = min(minY, ring.ys[i])
            maxY = max(maxY, ring.ys[i])
        }
    }
    return MapBounds(minX.toDouble(), minY.toDouble(), maxX.toDouble(), maxY.toDouble())
}

@Serializable
internal data class WorldMapFile(
    val version: Int,
    val source: String,
    val scale: Int,
    val countries: List<MapCountryDto>,
    val context: List<MapContextDto>
)

@Serializable
internal data class MapCountryDto(
    val iso2: String,
    val bbox: List<Int>,
    val core: List<Int>,
    val label: List<Int>,
    val neighbours: List<String>,
    val polys: List<List<Int>>
)

@Serializable
internal data class MapContextDto(val polys: List<List<Int>>)
