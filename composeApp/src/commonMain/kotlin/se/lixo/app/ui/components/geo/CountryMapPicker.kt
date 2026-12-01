package se.lixo.app.ui.components.geo

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import se.lixo.app.data.geo.MapBounds
import se.lixo.app.data.geo.MapCountry
import se.lixo.app.data.geo.MapProjection
import se.lixo.app.data.geo.MapRing
import se.lixo.app.data.geo.WorldMapData
import se.lixo.app.data.geo.gridBounds
import se.lixo.app.data.geo.isVisibleIn
import se.lixo.app.domain.content.GeographyCountries
import se.lixo.app.domain.content.GeographyMapChoices
import se.lixo.app.domain.content.MapViewport
import se.lixo.app.ui.theme.LixoCard
import se.lixo.app.ui.theme.LixoColors

/** Test-tag prefix of the (invisible) per-country semantics nodes: `map_country_<iso2>`. */
const val MAP_COUNTRY_TAG_PREFIX = "map_country_"

/** Test tag of the map canvas itself. */
const val MAP_PICKER_TAG = "map_picker"

/** Test tag of the "Grannländer: ..." feedback card. */
const val MAP_NEIGHBOURS_CARD_TAG = "map_neighbours_card"

/** Test tag of the "Det där är X." caption under a wrong tap. */
const val MAP_WRONG_CAPTION_TAG = "map_wrong_caption"

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 8f
private val HIT_ZONE = 24.dp

/** Radius of the dot a country too small to draw is replaced by. */
private val MARKER_RADIUS = 5.dp

private val SeaColor = Color(0xFFDDF4FF)
private val LandColor = Color(0xFFEFE6CC)
private val ContextColor = Color(0xFFD9D9D9)
private val BorderColor = Color(0xFFFFFFFF)
private val MarkerColor = Color(0xFFB59B5B)
private val NeighbourColor = Color(0xFFFFB300)

/** What the camera looks at: [cx]/[cy] in grid units, [zoom] relative to "the whole viewport fits". */
private data class MapCamera(val cx: Double, val cy: Double, val zoom: Float)

/** How a country is painted. */
private enum class CountryState { DEFAULT, WRONG, TARGET, NEIGHBOUR }

/**
 * The tap-a-country map of the geography map course (plan 079): [mapData]'s shapes cropped to
 * [viewport], pinch-zoomable from 1x to 8x and pannable (a one-finger drag only pans once zoomed in,
 * so it still scrolls the page at 1x).
 *
 * - [onCountryTapped] gets the lowercase iso2 under the finger; taps in the open sea are ignored.
 *   Countries too small to hit at the current zoom (bbox under 12dp) are drawn as marker circles and
 *   tapped through a 24dp zone around their label point.
 * - [wrongIso2] are painted red and stay red. [hintRing] draws a dashed ring around the target.
 * - [solved] paints the target green, its on-screen land neighbours amber with name labels, and
 *   animates the camera to fit them.
 * - Every country with its label inside the viewport gets an invisible 24dp semantics node at its
 *   label point: `contentDescription = nameSv`, test tag [MAP_COUNTRY_TAG_PREFIX] + iso2, and a
 *   click action for accessibility services.
 */
@Composable
fun CountryMapPicker(
    mapData: WorldMapData,
    viewport: MapViewport,
    targetIso2: String,
    wrongIso2: Set<String>,
    solved: Boolean,
    hintRing: Boolean,
    onCountryTapped: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val bounds = remember(viewport) { viewport.gridBounds() }
    val aspect = remember(bounds) { (bounds.width / bounds.height).toFloat().coerceIn(0.85f, 1.6f) }
    val shapes = remember(mapData, viewport) { mapData.shapesIn(viewport) }
    val contextShapes = remember(mapData, viewport) { mapData.contextIn(viewport) }
    val originX = bounds.minX
    val originY = bounds.minY
    val countryPaths = remember(mapData, viewport) {
        shapes.associate { it.iso2 to buildPath(it.rings, originX, originY) }
    }
    val contextPaths = remember(mapData, viewport) {
        contextShapes.map { buildPath(it.rings, originX, originY) to it.bbox }
    }
    val target = remember(mapData, targetIso2) { mapData.country(targetIso2) }
    val neighbours = remember(mapData, viewport, targetIso2) {
        mapData.neighboursOf(targetIso2).mapNotNull { mapData.country(it) }.filter { it.isVisibleIn(viewport) }
    }
    val labelNodes = remember(shapes, viewport) { shapes.filter { it.isVisibleIn(viewport) } }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var camera by remember(viewport, targetIso2) {
        mutableStateOf(MapCamera((bounds.minX + bounds.maxX) / 2, (bounds.minY + bounds.maxY) / 2, MIN_ZOOM))
    }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // The tap detector outlives recompositions (keyed on the question), so it must read the latest callback.
    val currentOnCountryTapped by rememberUpdatedState(onCountryTapped)

    fun baseScale(size: IntSize): Double =
        min(size.width / bounds.width, size.height / bounds.height)

    // Correct tap: fit the camera to the target plus its visible neighbours.
    LaunchedEffect(solved, targetIso2, canvasSize) {
        if (!solved || target == null || canvasSize.width == 0) return@LaunchedEffect
        val start = camera
        val end = fitCamera(viewport, bounds, canvasSize, listOf(target) + neighbours, baseScale(canvasSize))
        animate(0f, 1f, animationSpec = tween(durationMillis = 600)) { f, _ ->
            camera = MapCamera(
                cx = start.cx + (end.cx - start.cx) * f,
                cy = start.cy + (end.cy - start.cy) * f,
                zoom = start.zoom + (end.zoom - start.zoom) * f
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, LixoColors.BlueBorder, RoundedCornerShape(16.dp))
            .testTag(MAP_PICKER_TAG)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(viewport, targetIso2, mapData) {
                    detectTapGestures { tap ->
                        val base = baseScale(canvasSize)
                        if (base <= 0.0) return@detectTapGestures
                        val cam = camera
                        val scale = base * cam.zoom
                        val gx = cam.cx + (tap.x - canvasSize.width / 2f) / scale
                        val gy = cam.cy + (tap.y - canvasSize.height / 2f) / scale
                        val tolerance = HIT_ZONE.toPx() / 2.0 / scale
                        mapData.hitTest(gx, gy, tolerance, viewport)?.let { currentOnCountryTapped(it) }
                    }
                }
                .pointerInput(viewport, targetIso2) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var pastSlop = false
                        var totalZoom = 1f
                        var totalPan = Offset.Zero
                        val slop = viewConfiguration.touchSlop
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val cancelled = event.changes.any { it.isConsumed }
                            if (!cancelled) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (!pastSlop) {
                                    totalZoom *= zoomChange
                                    totalPan += panChange
                                    val zoomMotion = abs(1f - totalZoom) * event.calculateCentroidSize(useCurrent = false)
                                    if (zoomMotion > slop || totalPan.getDistance() > slop) pastSlop = true
                                }
                                val cam = camera
                                val gesturesActive = event.changes.size > 1 || cam.zoom > MIN_ZOOM + 0.001f
                                if (pastSlop && gesturesActive) {
                                    val base = baseScale(canvasSize)
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    if (base > 0.0 && centroid.isSpecified) {
                                        val half = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                                        val oldScale = base * cam.zoom
                                        val newZoom = (cam.zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                                        val newScale = base * newZoom
                                        val before = centroid - panChange
                                        val gx = cam.cx + (before.x - half.x) / oldScale
                                        val gy = cam.cy + (before.y - half.y) / oldScale
                                        camera = MapCamera(
                                            cx = (gx - (centroid.x - half.x) / newScale).coerceIn(bounds.minX, bounds.maxX),
                                            cy = (gy - (centroid.y - half.y) / newScale).coerceIn(bounds.minY, bounds.maxY),
                                            zoom = newZoom
                                        )
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            }
                        } while (!cancelled && event.changes.any { it.pressed })
                    }
                }
        ) {
            drawRect(SeaColor)
            val cam = camera
            val base = baseScale(canvasSize)
            if (base <= 0.0) return@Canvas
            val scale = (base * cam.zoom).toFloat()
            val w = size.width
            val h = size.height
            val visMinX = cam.cx - w / 2.0 / scale
            val visMaxX = cam.cx + w / 2.0 / scale
            val visMinY = cam.cy - h / 2.0 / scale
            val visMaxY = cam.cy + h / 2.0 / scale
            val shifts = if (viewport.wrap) listOf(0f, MapProjection.GRID.toFloat()) else listOf(0f)
            val hairline = 0.8.dp.toPx() / scale
            val thick = 2.dp.toPx() / scale

            fun stateOf(iso2: String): CountryState = when {
                iso2 in wrongIso2 -> CountryState.WRONG
                solved && iso2 == targetIso2 -> CountryState.TARGET
                solved && neighbours.any { it.iso2 == iso2 } -> CountryState.NEIGHBOUR
                else -> CountryState.DEFAULT
            }

            fun visible(box: MapBounds, shift: Float): Boolean =
                box.maxX + shift >= visMinX && box.minX + shift <= visMaxX &&
                    box.maxY >= visMinY && box.minY <= visMaxY

            withTransform({
                translate(w / 2f, h / 2f)
                scale(scale, scale, Offset.Zero)
                translate((originX - cam.cx).toFloat(), (originY - cam.cy).toFloat())
            }) {
                for (shift in shifts) {
                    contextPaths.forEach { (path, box) ->
                        if (visible(box, shift)) {
                            withShift(shift) { drawPath(path, ContextColor) }
                        }
                    }
                }
                // Painted in two layers so highlighted countries' borders are never covered.
                for (layer in 0..1) {
                    for (country in shapes) {
                        val path = countryPaths[country.iso2] ?: continue
                        val state = stateOf(country.iso2)
                        if ((state == CountryState.DEFAULT) != (layer == 0)) continue
                        for (shift in shifts) {
                            if (!visible(country.bbox, shift)) continue
                            withShift(shift) {
                                drawPath(path, fillFor(state))
                                drawPath(
                                    path,
                                    if (state == CountryState.DEFAULT) BorderColor else borderFor(state),
                                    style = Stroke(width = if (state == CountryState.DEFAULT) hairline else thick)
                                )
                            }
                        }
                    }
                }
            }

            fun screenOf(x: Double, y: Double): Offset = Offset(
                ((x - cam.cx) * scale + w / 2f).toFloat(),
                ((y - cam.cy) * scale + h / 2f).toFloat()
            )

            // Marker circles for countries too small to see or tap at this zoom.
            val markerSize = 12.dp.toPx()
            fun drawnAsMarker(country: MapCountry): Boolean =
                country.isVisibleIn(viewport) &&
                    country.core.width * scale < markerSize && country.core.height * scale < markerSize
            for (country in shapes) {
                if (!drawnAsMarker(country)) continue
                val state = stateOf(country.iso2)
                val centre = screenOf(viewport.unwrapX(country.labelX.toDouble(), bounds), country.labelY.toDouble())
                drawCircle(
                    color = if (state == CountryState.DEFAULT) MarkerColor else fillFor(state),
                    radius = MARKER_RADIUS.toPx(),
                    center = centre
                )
                drawCircle(
                    Color.White,
                    radius = MARKER_RADIUS.toPx(),
                    center = centre,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Hint 2: a dashed ring around the target area.
            if (hintRing && !solved && target != null) {
                val core = target.core
                val centre = screenOf(
                    viewport.unwrapX((core.minX + core.maxX) / 2, bounds),
                    (core.minY + core.maxY) / 2
                )
                val radius = max(hypot(core.width, core.height) / 2 * 1.3 * scale, 28.dp.toPx().toDouble()).toFloat()
                drawCircle(
                    color = LixoColors.OrangeLip,
                    radius = radius,
                    center = centre,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
                    )
                )
            }

            // Name labels for the target and its neighbours once the answer is right.
            if (solved) {
                val style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LixoColors.TextPrimary)
                (listOfNotNull(target) + neighbours).forEach { country ->
                    val name = GeographyCountries.find(country.iso2)?.nameSv ?: return@forEach
                    val layout = textMeasurer.measure(name, style)
                    val centre = screenOf(viewport.unwrapX(country.labelX.toDouble(), bounds), country.labelY.toDouble())
                    // A marker-sized country is a dot at its label point, so the name sits above
                    // the dot instead of on top of it -- otherwise it hides the green "correct" marker.
                    val lift = if (drawnAsMarker(country)) {
                        MARKER_RADIUS.toPx() + layout.size.height / 2f + 3.dp.toPx()
                    } else {
                        0f
                    }
                    val topLeft =
                        Offset(centre.x - layout.size.width / 2f, centre.y - lift - layout.size.height / 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.8f),
                        topLeft = Offset(topLeft.x - 3.dp.toPx(), topLeft.y - 1.dp.toPx()),
                        size = Size(layout.size.width + 6.dp.toPx(), layout.size.height + 2.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                    drawText(textMeasurer, name, topLeft, style)
                }
            }
        }

        // Invisible per-country semantics nodes at each label point: accessible names, test tags
        // and a11y click actions. They carry no pointer input, so touches fall through to the canvas.
        for (country in labelNodes) {
            val nameSv = GeographyCountries.find(country.iso2)?.nameSv ?: continue
            Box(
                modifier = Modifier
                    .offset {
                        val base = baseScale(canvasSize)
                        val cam = camera
                        val scale = base * cam.zoom
                        val x = (viewport.unwrapX(country.labelX.toDouble(), bounds) - cam.cx) * scale + canvasSize.width / 2.0
                        val y = (country.labelY - cam.cy) * scale + canvasSize.height / 2.0
                        val half = with(density) { HIT_ZONE.roundToPx() / 2 }
                        IntOffset(x.roundToInt() - half, y.roundToInt() - half)
                    }
                    .size(HIT_ZONE)
                    .testTag(MAP_COUNTRY_TAG_PREFIX + country.iso2)
                    .semantics {
                        contentDescription = nameSv
                        role = Role.Button
                        onClick {
                            currentOnCountryTapped(country.iso2)
                            true
                        }
                    }
            )
        }
    }
}

/**
 * The text under the map: "Det där är X." after a wrong tap ([wrongIso2] is the last wrong country),
 * and, once [solved], the card "Grannländer: A, B och C." (or the island variant).
 */
@Composable
fun CountryMapFeedback(
    mapData: WorldMapData,
    targetIso2: String,
    lastWrongIso2: String?,
    solved: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!solved && lastWrongIso2 != null) {
            val wrongName = GeographyCountries.find(lastWrongIso2)?.nameSv
            if (wrongName != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Det där är $wrongName.",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = LixoColors.RedLip,
                    modifier = Modifier.testTag(MAP_WRONG_CAPTION_TAG)
                )
            }
        }
        if (solved) {
            val targetName = GeographyCountries.find(targetIso2)?.nameSv
            if (targetName != null) {
                Spacer(Modifier.height(12.dp))
                LixoCard(
                    modifier = Modifier.fillMaxWidth().testTag(MAP_NEIGHBOURS_CARD_TAG),
                    backgroundColor = LixoColors.GoldTint,
                    borderColor = LixoColors.GoldLip,
                    cornerRadius = 14.dp,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = GeographyMapChoices.neighboursFeedbackSv(targetName, mapData.neighboursOf(targetIso2)),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = LixoColors.TextPrimary
                    )
                }
            }
        }
    }
}

private fun fillFor(state: CountryState): Color = when (state) {
    CountryState.DEFAULT -> LandColor
    CountryState.WRONG -> LixoColors.Red.copy(alpha = 0.85f)
    CountryState.TARGET -> LixoColors.Green
    CountryState.NEIGHBOUR -> NeighbourColor.copy(alpha = 0.9f)
}

private fun borderFor(state: CountryState): Color = when (state) {
    CountryState.DEFAULT -> BorderColor
    CountryState.WRONG -> LixoColors.RedLip
    CountryState.TARGET -> LixoColors.GreenLip
    CountryState.NEIGHBOUR -> LixoColors.OrangeLip
}

/** [x] on the same side of the antimeridian as a [MapViewport.wrap] viewport's west edge. */
private fun MapViewport.unwrapX(x: Double, bounds: MapBounds): Double =
    if (wrap && x < bounds.minX) x + MapProjection.GRID else x

private inline fun DrawScope.withShift(shift: Float, block: DrawScope.() -> Unit) {
    if (shift == 0f) {
        block()
    } else {
        withTransform({ translate(shift, 0f) }) { block() }
    }
}

/** One closed, even-odd path, relative to ([originX], [originY]) so Float precision is plentiful. */
private fun buildPath(rings: List<MapRing>, originX: Double, originY: Double): Path {
    val path = Path()
    path.fillType = PathFillType.EvenOdd
    for (ring in rings) {
        if (ring.size < 3) continue
        path.moveTo((ring.xs[0] - originX).toFloat(), (ring.ys[0] - originY).toFloat())
        for (i in 1 until ring.size) {
            path.lineTo((ring.xs[i] - originX).toFloat(), (ring.ys[i] - originY).toFloat())
        }
        path.close()
    }
    return path
}

/**
 * The camera that frames the core boxes of [countries] with 20% padding. Zoom is clamped to
 * 1x..8x, and the framed box is at least 15% of the viewport wide so a lone micro-state is not
 * zoomed to a blur.
 */
private fun fitCamera(
    viewport: MapViewport,
    bounds: MapBounds,
    canvas: IntSize,
    countries: List<MapCountry>,
    base: Double
): MapCamera {
    var minX = Double.MAX_VALUE
    var minY = Double.MAX_VALUE
    var maxX = -Double.MAX_VALUE
    var maxY = -Double.MAX_VALUE
    for (country in countries) {
        val x0 = viewport.unwrapX(country.core.minX, bounds)
        val x1 = x0 + country.core.width
        minX = min(minX, x0)
        maxX = max(maxX, x1)
        minY = min(minY, country.core.minY)
        maxY = max(maxY, country.core.maxY)
    }
    val width = max((maxX - minX) * 1.4, bounds.width * 0.15)
    val height = max((maxY - minY) * 1.4, bounds.height * 0.15)
    val fitScale = min(canvas.width / width, canvas.height / height)
    val zoom = (fitScale / base).toFloat().coerceIn(MIN_ZOOM, MAX_ZOOM)
    return MapCamera(
        cx = ((minX + maxX) / 2).coerceIn(bounds.minX, bounds.maxX),
        cy = ((minY + maxY) / 2).coerceIn(bounds.minY, bounds.maxY),
        zoom = zoom
    )
}
