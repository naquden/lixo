package se.lixo.app.domain.content

/**
 * The part of the world one map question is cropped to (plan 079). Each level of
 * [GeographyMapCurriculum] has one main viewport; a new country that does not fit it can get its
 * own through `MapLevel.viewportOverrides` (Island on [NORDEN_WIDE]), so a child is never asked to
 * find Vanuatu on a world map.
 *
 * Bounds are in degrees, west/east as longitudes and south/north as latitudes, chosen so that
 * every country introduced or reviewed in that viewport has its
 * [se.lixo.app.data.geo.WorldMapData] label point comfortably inside the box
 * (`GeographyMapCurriculumTest` asserts this for every question). They are deliberately a bit
 * wider than the country set needs, so there is sea and context around the edges.
 *
 * [wrap] marks the one viewport that crosses the antimeridian: [OCEANIA] runs from 110 degrees
 * east to 210 degrees east, i.e. 150 degrees west. Its [east] is therefore > 180 and the renderer
 * draws every shape a second time shifted one world width to the right, which is what puts Fiji,
 * Tonga, Samoa and Kiribati next to each other instead of on opposite edges.
 */
enum class MapViewport(
    val id: String,
    val nameSv: String,
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
    val wrap: Boolean = false
) {
    /**
     * Scandinavia and the Baltic states cropped to land: Norway's west coast to Finland's east border,
     * the North Cape at the top and a strip of northern Germany and Poland below Denmark. Island is
     * asked on [NORDEN_WIDE] instead.
     */
    NORDEN("norden", "Norden och Baltikum", 3.0, 51.5, 35.0, 71.5),
    /** Used for Island, so the island is shown in context instead of on a mostly empty sea crop. */
    NORDEN_WIDE("norden_wide", "Norden och Nordeuropa", -26.0, 47.0, 35.0, 72.0),
    WORLD("world", "Hela världen", -180.0, -58.0, 180.0, 84.0),
    EUROPE("europe", "Europa", -12.0, 34.0, 42.0, 71.0),
    EUROPE_WEST("europe_west", "Västeuropa", -12.0, 35.0, 12.0, 59.0),
    EUROPE_CENTRAL("europe_central", "Centraleuropa", 5.0, 42.0, 33.0, 57.0),
    EUROPE_EAST("europe_east", "Östeuropa och Kaukasien", 19.0, 33.0, 51.0, 50.0),
    BALKANS("balkans", "Balkan", 12.0, 33.0, 32.0, 48.0),
    /** Tight zoom on the Alps and Italy, where Monaco, Liechtenstein, San Marino and Vatikanstaten live. */
    EUROPE_MICRO("europe_micro", "Alperna och Italien", 4.0, 41.0, 17.0, 48.0),
    NORTH_AMERICA("north_america", "Nordamerika", -130.0, 6.0, -58.0, 62.0),
    CENTRAL_AMERICA("central_america", "Centralamerika och Karibien", -93.0, 6.0, -59.0, 27.0),
    /** The Lesser Antilles only, so the seven island micro-states are more than dots. */
    CARIBBEAN("caribbean", "Östra Karibien", -64.5, 10.0, -58.0, 18.5),
    SOUTH_AMERICA("south_america", "Sydamerika", -84.0, -57.0, -33.0, 14.0),
    MIDDLE_EAST("middle_east", "Mellanöstern", 24.0, 11.0, 64.0, 45.0),
    /** The Asia overview: tall enough for Russia's label point in Siberia, wide enough for Japan and Indonesia. */
    ASIA("asia", "Asien", 25.0, -12.0, 150.0, 76.0),
    SOUTH_CENTRAL_ASIA("south_central_asia", "Syd- och Centralasien", 55.0, 2.0, 98.0, 52.0),
    EAST_ASIA("east_asia", "Östasien och Filippinerna", 98.0, -12.0, 152.0, 54.0),
    SOUTHEAST_ASIA("southeast_asia", "Sydostasien", 92.0, -11.0, 142.0, 29.0),
    AFRICA("africa", "Afrika", -19.0, -36.0, 56.0, 38.0),
    AFRICA_NORTH("africa_north", "Nordafrika", -18.0, 10.0, 44.0, 38.0),
    AFRICA_WEST("africa_west", "Västafrika", -26.0, 2.0, 17.0, 28.0),
    AFRICA_CENTRAL("africa_central", "Centralafrika", 5.0, -17.0, 32.0, 17.0),
    AFRICA_EAST("africa_east", "Östafrika", 26.0, -26.0, 60.0, 23.0),
    AFRICA_SOUTH("africa_south", "Södra Afrika", 10.0, -36.0, 42.0, -5.0),
    OCEANIA("oceania", "Oceanien", 110.0, -50.0, 210.0, 25.0, wrap = true);

    companion object {
        private val BY_ID: Map<String, MapViewport> = entries.associateBy { it.id }

        /** The viewport with this [id], or `null` for an unknown one (remote content, plan 079 §4). */
        fun find(id: String): MapViewport? = BY_ID[id]

        fun byId(id: String): MapViewport = BY_ID.getValue(id)
    }
}
