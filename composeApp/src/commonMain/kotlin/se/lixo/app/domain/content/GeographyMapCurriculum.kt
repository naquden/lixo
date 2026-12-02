package se.lixo.app.domain.content

import kotlin.random.Random
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.MapQuestion
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType

/**
 * Static, deterministic curriculum for the 30 levels of the geography map course
 * "Världsresan: Kartan" (plan 079), occupying orders 191..220 — right after the 30 flag levels of
 * [GeographyCurriculum]. The two courses are the two parallel tracks of the Geography world, so a
 * child can play this one without having finished the flag course.
 *
 * Every question is "Klicka på <land> på kartan!" on a map cropped to one [MapViewport]. The level
 * table below is hand-written, not derived: each level gets one main viewport (a new country that does
 * not fit it, like Island on level 1, gets its own crop through [MapLevel.viewportOverrides]) plus
 * a hand-picked list of newly introduced countries, so the course walks region by region (Norden, världens jättar,
 * Europa, Amerika, Asien, Afrika, Oceanien) and keeps the micro-states for the zoomed-in
 * viewports. All 194 countries of [GeographyCountries] are introduced exactly once, and every
 * country's map label point is inside its question's viewport (verified by `GeographyMapCurriculumTest`
 * against the bundled `world_map.json`).
 *
 * The remaining slots of a level are filled with review countries drawn from earlier levels that
 * are also visible in this level's viewport, shuffled with a [Random] seeded off the level `order`,
 * so rebuilding the curriculum always yields byte-identical results.
 */
object GeographyMapCurriculum {
    const val LEVEL_COUNT = 30
    const val QUESTIONS_PER_LEVEL = 8
    const val FIRST_ORDER = 191
    const val COURSE_ID = "course_geo_2"
    const val BIOME_SV = "Kartan"

    /**
     * One level of the static table: the map crop and the countries it teaches for the first time.
     * [viewportOverrides] is a per-country crop for a new country that does not fit the level's main
     * [viewport]; it only applies to new countries, review questions always use [viewport].
     */
    data class MapLevel(
        val viewport: MapViewport,
        val newCountries: List<String>,
        val viewportOverrides: Map<String, MapViewport> = emptyMap()
    )

    /**
     * The 30 levels. The `newCountries` lists partition all 194 countries: 8 Nordic/Baltic, the 7
     * giants, 40 European, 21 North American, 11 South American, 40 Asian, 54 African and 13
     * Oceanian, with a pure review finale on the world map.
     */
    val LEVELS: List<MapLevel> = listOf(
        // 1-2: home first, then the giants you can find on a world map.
        MapLevel(
            MapViewport.NORDEN,
            listOf("se", "no", "dk", "fi", "is", "ee", "lv", "lt"),
            viewportOverrides = mapOf("is" to MapViewport.NORDEN_WIDE)
        ),
        MapLevel(MapViewport.WORLD, listOf("ru", "cn", "us", "ca", "br", "au", "in")),
        // 3-8: Europe, big and famous first, the micro-states last on the zoomed-in Alps crop.
        MapLevel(MapViewport.EUROPE, listOf("de", "fr", "gb", "es", "it", "pl", "ua")),
        MapLevel(MapViewport.EUROPE_WEST, listOf("pt", "ie", "nl", "be", "lu", "ch", "ad")),
        MapLevel(MapViewport.EUROPE_CENTRAL, listOf("cz", "sk", "hu", "hr", "by", "md")),
        MapLevel(MapViewport.BALKANS, listOf("ba", "rs", "me", "al", "mk", "bg", "gr", "mt")),
        MapLevel(MapViewport.EUROPE_EAST, listOf("ro", "tr", "cy", "ge", "am", "az")),
        MapLevel(MapViewport.EUROPE_MICRO, listOf("at", "si", "li", "mc", "sm", "va")),
        // 9-11: North America, from Mexico down the isthmus and out into the Antilles.
        MapLevel(MapViewport.NORTH_AMERICA, listOf("mx", "gt", "bz", "sv", "hn", "ni", "cr")),
        MapLevel(MapViewport.CENTRAL_AMERICA, listOf("pa", "cu", "jm", "ht", "do", "bs", "tt")),
        MapLevel(MapViewport.CARIBBEAN, listOf("bb", "gd", "lc", "vc", "kn", "ag", "dm")),
        // 12-13: South America.
        MapLevel(MapViewport.SOUTH_AMERICA, listOf("ar", "cl", "co", "pe", "ve", "ec")),
        MapLevel(MapViewport.SOUTH_AMERICA, listOf("bo", "py", "uy", "gy", "sr")),
        // 14-19: Asia, west to east.
        MapLevel(MapViewport.MIDDLE_EAST, listOf("il", "lb", "sy", "jo", "iq", "ir", "sa")),
        MapLevel(MapViewport.MIDDLE_EAST, listOf("ae", "qa", "bh", "kw", "om", "ye")),
        MapLevel(MapViewport.SOUTH_CENTRAL_ASIA, listOf("pk", "af", "kz", "uz", "tm", "kg", "tj")),
        MapLevel(MapViewport.SOUTH_CENTRAL_ASIA, listOf("np", "bt", "bd", "lk", "mv", "mm")),
        MapLevel(MapViewport.SOUTHEAST_ASIA, listOf("th", "la", "kh", "vn", "my", "sg", "bn", "id")),
        MapLevel(MapViewport.EAST_ASIA, listOf("jp", "kr", "kp", "mn", "ph", "tl")),
        // 20-27: Africa, overview first, then north, west, centre, east and south.
        MapLevel(MapViewport.AFRICA, listOf("eg", "ma", "dz", "za", "ng", "et", "ke")),
        MapLevel(MapViewport.AFRICA_NORTH, listOf("tn", "ly", "sd", "td", "ne", "ml", "mr")),
        MapLevel(MapViewport.AFRICA_WEST, listOf("sn", "gm", "gw", "gn", "sl", "lr", "ci")),
        MapLevel(MapViewport.AFRICA_WEST, listOf("gh", "tg", "bj", "bf", "cv")),
        MapLevel(MapViewport.AFRICA_CENTRAL, listOf("cm", "cf", "gq", "ga", "cg", "cd", "st")),
        MapLevel(MapViewport.AFRICA_EAST, listOf("ss", "er", "dj", "so", "ug", "rw", "bi")),
        MapLevel(MapViewport.AFRICA_EAST, listOf("tz", "mw", "mg", "km", "mu", "sc", "mz")),
        MapLevel(MapViewport.AFRICA_SOUTH, listOf("ao", "zm", "zw", "na", "bw", "ls", "sz")),
        // 28-29: Oceania, the one crop that wraps across the antimeridian.
        MapLevel(MapViewport.OCEANIA, listOf("nz", "pg", "fj", "sb", "vu", "nr", "pw")),
        MapLevel(MapViewport.OCEANIA, listOf("ws", "to", "ki", "tv", "mh", "fm")),
        // 30: the finale is pure review on the world map.
        MapLevel(MapViewport.WORLD, emptyList())
    )

    init {
        val introduced = LEVELS.flatMap { it.newCountries }
        require(introduced.size == GeographyCountries.RANKED.size) {
            "the level table introduces ${introduced.size} countries, expected ${GeographyCountries.RANKED.size}"
        }
        require(introduced.toSet() == GeographyCountries.RANKED.map { it.iso2 }.toSet()) {
            "the level table must introduce every country in GeographyCountries exactly once"
        }
        require(LEVELS.size == LEVEL_COUNT) { "expected $LEVEL_COUNT levels, got ${LEVELS.size}" }
        LEVELS.forEach { level ->
            require(level.newCountries.size <= QUESTIONS_PER_LEVEL) {
                "level with viewport ${level.viewport.id} introduces more than $QUESTIONS_PER_LEVEL countries"
            }
            require(level.newCountries.containsAll(level.viewportOverrides.keys)) {
                "level with viewport ${level.viewport.id} overrides the viewport of a country it does not introduce"
            }
        }
    }

    fun orderForIndex(idx: Int): Int = FIRST_ORDER - 1 + idx

    fun difficulty(idx: Int): Int = (idx - 1) / 5 + 1

    /** The countries newly introduced at level [idx] (1-based). */
    fun newCountries(idx: Int): List<String> = LEVELS[idx - 1].newCountries

    /** The main map crop of level [idx] (1-based): its title, and the crop its review countries must be visible in. */
    fun viewport(idx: Int): MapViewport = LEVELS[idx - 1].viewport

    /** The crop the question about [iso2] in level [idx] (1-based) is played on: its override, else [viewport]. */
    fun viewportFor(idx: Int, iso2: String): MapViewport =
        LEVELS[idx - 1].let { it.viewportOverrides[iso2] ?: it.viewport }

    /** Every country introduced before level [idx] (1-based), in introduction order. */
    fun knownPool(idx: Int): List<String> = LEVELS.take(idx - 1).flatMap { it.newCountries }

    /**
     * The [QUESTIONS_PER_LEVEL] deterministic [MapQuestion]s for level [idx] (1-based): every new
     * country of the level, filled up with review countries from earlier levels that are visible in
     * the same viewport, then shuffled. Review candidates are taken from the most recent levels
     * first, so the finale still samples the whole world. Each question is played on [viewportFor]
     * its country; reviews are filtered on the level's main viewport.
     */
    fun buildQuestions(idx: Int): List<MapQuestion> {
        val order = orderForIndex(idx)
        val viewport = viewport(idx)
        val news = newCountries(idx)

        val reviewCount = QUESTIONS_PER_LEVEL - news.size
        val reviews = if (reviewCount <= 0) {
            emptyList()
        } else {
            knownPool(idx)
                .asReversed()
                .filter { it !in news && isVisible(it, viewport) }
                .distinct()
                .shuffled(Random(order))
                .take(reviewCount)
        }

        val shuffled = (news + reviews).shuffled(Random(order + 7_900_000))
        return shuffled.mapIndexed { position, iso2 ->
            MapQuestion(
                id = "geomap_${order}_$position",
                countryIso2 = iso2,
                viewportId = viewportFor(idx, iso2).id
            )
        }
    }

    fun buildLevel(idx: Int): CampaignLevel {
        val order = orderForIndex(idx)
        val d = difficulty(idx)
        return CampaignLevel(
            id = "level_$order",
            courseId = COURSE_ID,
            order = order,
            title = "Bana $idx: Kartan – ${viewport(idx).nameSv}",
            biomeNameSv = BIOME_SV,
            subject = Subject.GEOGRAPHY,
            difficulty = d,
            timeRequirementSeconds = QUESTIONS_PER_LEVEL * (7 + d),
            referenceWpm = BalanceConfig.referenceWpmForDifficulty(d),
            taskId = "task_$order"
        )
    }

    /**
     * All 30 map (level, task) pairs. Like the flag course, the map course has no curated level
     * rewards, so `rewardItemId` is always `null` and chest onboarding falls back to
     * `rollOnboardingItem`.
     */
    fun buildLevelsAndTasks(): List<Pair<CampaignLevel, HomeworkTask>> =
        (1..LEVEL_COUNT).map { idx ->
            val level = buildLevel(idx)
            val task = HomeworkTask(
                id = level.taskId,
                levelId = level.id,
                type = TaskType.GEOGRAPHY_MAP,
                subject = Subject.GEOGRAPHY,
                mapQuestions = buildQuestions(idx),
                rewardItemId = null
            )
            level to task
        }

    /**
     * Whether [iso2] can be seen inside [viewport], decided from the hand-checked
     * [MapViewport] bounds and the country's label longitude/latitude. Mirrors
     * `se.lixo.app.data.geo.MapCountry.isVisibleIn`, but without loading the map: the curriculum is
     * built synchronously at seed time, long before the 580 kB `world_map.json` is parsed.
     * `GeographyMapCurriculumTest` checks the two agree for all 240 questions.
     */
    private fun isVisible(iso2: String, viewport: MapViewport): Boolean {
        val point = LABEL_DEGREES[iso2] ?: return false
        var lon = point.first
        if (viewport.wrap && lon < viewport.west) lon += 360.0
        return lon >= viewport.west && lon <= viewport.east &&
            point.second >= viewport.south && point.second <= viewport.north
    }

    /**
     * `(longitude, latitude)` of every country's map label point, rounded to two decimals. Copied
     * from the `label` fields of `composeApp/src/commonMain/composeResources/files/geo/world_map.json`
     * (`tools/map_pipeline/build_map.py` computes them as the pole of inaccessibility of the
     * country's biggest landmass). `GeographyMapCurriculumTest` fails if the two ever drift apart.
     */
    internal val LABEL_DEGREES: Map<String, Pair<Double, Double>> = mapOf(
        "ad" to (1.54 to 42.54), "ae" to (54.48 to 23.49), "af" to (64.39 to 33.01),
        "ag" to (-61.8 to 17.08), "al" to (20.12 to 40.63), "am" to (44.5 to 40.59),
        "ao" to (17.75 to -13.27), "ar" to (-63.85 to -30.37), "at" to (14.55 to 47.59),
        "au" to (133.12 to -23.7), "az" to (47.18 to 40.38), "ba" to (17.9 to 44.22),
        "bb" to (-59.56 to 13.17), "bd" to (89.8 to 24.31), "be" to (4.68 to 50.78),
        "bf" to (-0.93 to 12.8), "bg" to (25.13 to 42.57), "bh" to (50.54 to 25.98),
        "bi" to (29.83 to -3.41), "bj" to (2.41 to 10.41), "bn" to (114.55 to 4.45),
        "bo" to (-64.67 to -16.69), "br" to (-49.05 to -12.63), "bs" to (-78.01 to 24.66),
        "bt" to (89.95 to 27.49), "bw" to (24.26 to -22.04), "by" to (28.45 to 53.49),
        "bz" to (-88.73 to 16.94), "ca" to (-113.55 to 58.95), "cd" to (23.29 to -1.64),
        "cf" to (21.73 to 7.0), "cg" to (16.0 to 0.09), "ch" to (7.56 to 46.79),
        "ci" to (-5.51 to 7.53), "cl" to (-69.04 to -23.44), "cm" to (12.45 to 4.58),
        "cn" to (108.0 to 32.94), "co" to (-73.32 to 3.41), "cr" to (-84.03 to 10.09),
        "cu" to (-77.85 to 21.29), "cv" to (-23.62 to 15.05), "cy" to (32.65 to 34.91),
        "cz" to (14.48 to 49.9), "de" to (10.04 to 51.72), "dj" to (42.16 to 11.43),
        "dk" to (9.09 to 56.05), "dm" to (-61.36 to 15.49), "do" to (-70.85 to 19.07),
        "dz" to (2.93 to 27.45), "ec" to (-78.28 to -1.16), "ee" to (25.89 to 58.78),
        "eg" to (29.41 to 26.1), "er" to (38.08 to 15.98), "es" to (-3.63 to 39.59),
        "et" to (38.51 to 8.43), "fi" to (26.26 to 62.63), "fj" to (178.0 to -17.83),
        "fm" to (158.24 to 6.89), "fr" to (2.5 to 47.32), "ga" to (11.42 to -0.62),
        "gb" to (-0.9 to 52.08), "gd" to (-61.68 to 12.1), "ge" to (43.74 to 41.86),
        "gh" to (-1.22 to 6.98), "gm" to (-14.64 to 13.49), "gn" to (-9.98 to 10.65),
        "gq" to (10.39 to 1.58), "gr" to (21.58 to 39.74), "gt" to (-90.48 to 14.98),
        "gw" to (-14.55 to 12.14), "gy" to (-58.72 to 2.89), "hn" to (-87.16 to 14.75),
        "hr" to (16.47 to 45.8), "ht" to (-72.24 to 19.22), "hu" to (20.1 to 47.16),
        "id" to (114.16 to -0.99), "ie" to (-7.49 to 53.06), "il" to (34.85 to 30.93),
        "in" to (79.44 to 22.52), "iq" to (43.05 to 33.14), "ir" to (55.05 to 32.29),
        "is" to (-18.89 to 64.71), "it" to (10.55 to 45.11), "jm" to (-77.59 to 18.17),
        "jo" to (36.39 to 30.69), "jp" to (138.52 to 36.16), "ke" to (37.87 to 0.43),
        "kg" to (74.76 to 41.71), "kh" to (104.46 to 12.62), "ki" to (-157.39 to 1.83),
        "km" to (43.33 to -11.72), "kn" to (-62.78 to 17.35), "kp" to (126.39 to 40.03),
        "kr" to (128.05 to 36.19), "kw" to (47.29 to 29.39), "kz" to (69.51 to 48.71),
        "la" to (102.61 to 19.71), "lb" to (36.08 to 34.22), "lc" to (-60.98 to 13.86),
        "li" to (9.55 to 47.11), "lk" to (80.84 to 7.13), "lr" to (-10.19 to 6.98),
        "ls" to (28.34 to -29.47), "lt" to (24.32 to 55.33), "lu" to (6.14 to 49.7),
        "lv" to (26.22 to 56.81), "ly" to (20.2 to 26.26), "ma" to (-6.64 to 31.81),
        "mc" to (7.41 to 43.75), "md" to (28.33 to 47.58), "me" to (19.16 to 42.86),
        "mg" to (46.72 to -18.3), "mh" to (171.1 to 7.12), "mk" to (21.36 to 41.51),
        "ml" to (-1.92 to 18.65), "mm" to (95.94 to 21.63), "mn" to (104.49 to 46.21),
        "mr" to (-9.78 to 19.3), "mt" to (14.42 to 35.9), "mu" to (57.55 to -20.31),
        "mv" to (73.5 to 4.18), "mw" to (33.75 to -13.38), "mx" to (-103.15 to 25.42),
        "my" to (113.8 to 2.53), "mz" to (38.21 to -14.35), "na" to (17.08 to -20.48),
        "ne" to (10.37 to 17.68), "ng" to (7.3 to 9.4), "ni" to (-85.17 to 12.57),
        "nl" to (5.66 to 52.45), "no" to (9.79 to 61.87), "np" to (81.99 to 29.03),
        "nr" to (166.93 to -0.52), "nz" to (169.35 to -45.11), "om" to (57.46 to 22.16),
        "pa" to (-80.91 to 8.36), "pe" to (-72.93 to -13.08), "pg" to (143.06 to -5.55),
        "ph" to (121.4 to 16.94), "pk" to (71.61 to 31.39), "pl" to (19.55 to 52.25),
        "pt" to (-7.82 to 40.55), "pw" to (134.57 to 7.51), "py" to (-60.18 to -21.73),
        "qa" to (51.2 to 25.1), "ro" to (25.08 to 45.81), "rs" to (20.75 to 44.12),
        "ru" to (108.27 to 64.03), "rw" to (30.31 to -1.83), "sa" to (44.69 to 23.94),
        "sb" to (160.13 to -9.62), "sc" to (55.44 to -4.62), "sd" to (29.56 to 16.83),
        "se" to (19.85 to 66.82), "sg" to (103.81 to 1.36), "si" to (14.23 to 46.01),
        "sk" to (18.98 to 48.74), "sl" to (-11.78 to 8.68), "sm" to (12.45 to 43.93),
        "sn" to (-14.96 to 15.23), "so" to (43.11 to 2.61), "sr" to (-55.94 to 4.1),
        "ss" to (30.4 to 7.13), "st" to (6.6 to 0.24), "sv" to (-89.26 to 13.91),
        "sy" to (38.38 to 35.11), "sz" to (31.45 to -26.55), "td" to (19.47 to 17.42),
        "tg" to (1.05 to 8.83), "th" to (101.34 to 15.43), "tj" to (72.69 to 38.26),
        "tl" to (125.46 to -8.9), "tm" to (58.94 to 39.66), "tn" to (9.64 to 35.25),
        "to" to (-175.24 to -21.16), "tr" to (33.77 to 39.35), "tt" to (-61.24 to 10.31),
        "tv" to (179.21 to -8.52), "tz" to (34.2 to -5.61), "ua" to (32.42 to 49.43),
        "ug" to (33.01 to 1.97), "us" to (-98.66 to 39.97), "uy" to (-55.89 to -33.01),
        "uz" to (64.04 to 41.4), "va" to (12.43 to 41.9), "vc" to (-61.2 to 13.24),
        "ve" to (-64.25 to 7.18), "vn" to (105.33 to 21.73), "vu" to (166.93 to -15.37),
        "ws" to (-172.4 to -13.63), "ye" to (45.05 to 15.31), "za" to (23.11 to -30.6),
        "zm" to (26.12 to -14.78), "zw" to (29.93 to -18.98)
    )
}
