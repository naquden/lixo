package se.lixo.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import se.lixo.app.data.geo.WorldMapData
import se.lixo.app.data.geo.gridBounds
import se.lixo.app.data.geo.isVisibleIn
import se.lixo.app.domain.content.FlagRegion
import se.lixo.app.domain.content.GeographyCountries
import se.lixo.app.domain.content.GeographyMapCurriculum
import se.lixo.app.domain.content.MapViewport
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType

/**
 * Verifies the static 30-level table of [GeographyMapCurriculum] (plan 079): orders 191..220, all
 * 194 countries introduced exactly once, 5 questions on level 1 and 8 on every other level, the
 * region order (Norden, Europe, Middle East, North America, Asia, South America, Africa, Oceania),
 * every question's country actually visible in its level's viewport according to the bundled map,
 * and a byte-identical rebuild.
 */
class GeographyMapCurriculumTest {

    private val map: WorldMapData by lazy {
        var dir: File? = File(".").absoluteFile
        var depth = 0
        val relative = "composeApp/src/commonMain/composeResources/${WorldMapData.RESOURCE_PATH}"
        while (dir != null && depth < 8) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return@lazy WorldMapData.parse(candidate.readText())
            dir = dir.parentFile
            depth++
        }
        fail("could not locate $relative walking up from ${File(".").absolutePath}")
    }

    private val levelsAndTasks = GeographyMapCurriculum.buildLevelsAndTasks()

    @Test
    fun course_has30LevelsAtOrders191To220() {
        assertEquals(30, levelsAndTasks.size)
        assertEquals((191..220).toList(), levelsAndTasks.map { it.first.order })
        assertEquals((191..220).map { "level_$it" }, levelsAndTasks.map { it.first.id })
        assertEquals((191..220).map { "task_$it" }, levelsAndTasks.map { it.second.id })
        levelsAndTasks.forEachIndexed { index, (level, task) ->
            val idx = index + 1
            assertEquals("course_geo_2", level.courseId)
            assertEquals(Subject.GEOGRAPHY, level.subject)
            assertEquals("Kartan", level.biomeNameSv)
            assertEquals("Bana $idx: Kartan – ${GeographyMapCurriculum.viewport(idx).nameSv}", level.title)
            assertEquals((idx - 1) / 5 + 1, level.difficulty)
            assertEquals(GeographyMapCurriculum.questionCount(idx) * (7 + level.difficulty), level.timeRequirementSeconds)
            assertEquals(level.taskId, task.id)
            assertEquals(level.id, task.levelId)
            assertEquals(TaskType.GEOGRAPHY_MAP, task.type)
            assertEquals(Subject.GEOGRAPHY, task.subject)
            assertNull(task.rewardItemId)
            assertTrue(task.flagQuestions.isEmpty())
        }
        assertEquals(listOf(1, 2, 3, 4, 5, 6), levelsAndTasks.map { it.first.difficulty }.distinct())
    }

    @Test
    fun everyCountry_isIntroducedExactlyOnce() {
        val introduced = GeographyMapCurriculum.LEVELS.flatMap { it.newCountries }
        assertEquals(194, introduced.size)
        assertEquals(introduced.size, introduced.distinct().size, "a country is introduced twice")
        assertEquals(GeographyCountries.RANKED.map { it.iso2 }.toSet(), introduced.toSet())
    }

    @Test
    fun everyLevel_hasItsQuestionCountWithUniqueIdsAndKnownCountries() {
        levelsAndTasks.forEachIndexed { index, (level, task) ->
            val questions = task.mapQuestions
            assertEquals(GeographyMapCurriculum.questionCount(index + 1), questions.size, "${level.id} has ${questions.size} questions")
            assertEquals(questions.size, questions.distinctBy { it.id }.size, "${level.id} duplicate ids")
            assertEquals(
                questions.size,
                questions.distinctBy { it.countryIso2 }.size,
                "${level.id} asks for the same country twice"
            )
            questions.forEachIndexed { position, question ->
                assertEquals("geomap_${level.order}_$position", question.id)
                assertEquals(
                    GeographyMapCurriculum.viewportFor(index + 1, question.countryIso2).id,
                    question.viewportId,
                    "${level.id} ${question.countryIso2}"
                )
                assertNotNull(GeographyCountries.find(question.countryIso2), question.countryIso2)
            }
            // Every newly introduced country of the level is actually asked for.
            assertTrue(
                questions.map { it.countryIso2 }.containsAll(GeographyMapCurriculum.newCountries(index + 1)),
                "${level.id} skips one of its new countries"
            )
        }
        assertEquals(listOf(5) + List(29) { 8 }, (1..30).map { GeographyMapCurriculum.questionCount(it) })
        assertEquals(237, levelsAndTasks.sumOf { it.second.mapQuestions.size })
    }

    @Test
    fun everyQuestionsCountry_isVisibleInItsViewport() {
        levelsAndTasks.forEach { (level, task) ->
            task.mapQuestions.forEach { question ->
                val viewport = assertNotNull(MapViewport.find(question.viewportId))
                val country = assertNotNull(
                    map.country(question.countryIso2),
                    "${question.countryIso2} is missing from world_map.json"
                )
                assertTrue(
                    country.isVisibleIn(viewport),
                    "${level.id}: ${question.countryIso2} is outside ${viewport.id}"
                )
            }
        }
    }

    @Test
    fun nordenLevel_icelandUsesWideCrop_restUseTightCrop() {
        val questions = levelsAndTasks.first().second.mapQuestions
        assertEquals(5, questions.size)
        assertEquals(MapViewport.NORDEN, GeographyMapCurriculum.viewport(1))
        assertEquals("norden_wide", questions.single { it.countryIso2 == "is" }.viewportId)
        val rest = questions.filter { it.countryIso2 != "is" }
        assertEquals(4, rest.size)
        assertTrue(rest.all { it.viewportId == "norden" }, rest.toString())
    }

    @Test
    fun nordenLevel_countriesFitWithMargin() {
        val bounds = MapViewport.NORDEN.gridBounds()
        listOf("dk", "no", "se", "fi", "ee", "lv", "lt").forEach { iso2 ->
            val core = assertNotNull(map.country(iso2), iso2).core
            assertTrue(
                bounds.contains(core.minX, core.minY) && bounds.contains(core.maxX, core.maxY),
                "$iso2 core $core is outside norden $bounds"
            )
        }
        val denmark = assertNotNull(map.country("dk")).core
        // y grows southwards, so maxY is Denmark's southern edge.
        assertTrue(bounds.maxY - denmark.maxY >= 0.10 * bounds.height, "Danmark sits on the bottom edge of norden")
        assertTrue(denmark.width >= 0.07 * bounds.width, "Danmark is tiny on norden: the crop is mostly sea")
        val iceland = assertNotNull(map.country("is"))
        assertTrue(!iceland.isVisibleIn(MapViewport.NORDEN), "Island belongs on norden_wide")
        assertTrue(iceland.isVisibleIn(MapViewport.NORDEN_WIDE))
    }

    @Test
    fun level1_isNordicOnly() {
        val questions = levelsAndTasks.first().second.mapQuestions
        assertEquals(5, GeographyMapCurriculum.questionCount(1))
        assertEquals(5, questions.size)
        assertEquals(GeographyMapCurriculum.NORDIC.toSet(), questions.map { it.countryIso2 }.toSet())
        assertTrue(questions.all { GeographyCountries.byIso(it.countryIso2).isNordic })
    }

    @Test
    fun earlyLevels_reviewNordicFirst() {
        fun nordicAsked(idx: Int) = levelsAndTasks[idx - 1].second.mapQuestions
            .map { it.countryIso2 }
            .filter { GeographyCountries.byIso(it).isNordic }
        assertEquals(GeographyMapCurriculum.NORDIC.toSet(), nordicAsked(2).toSet())
        assertEquals(4, nordicAsked(3).size)
        assertEquals(4, nordicAsked(4).size)
        assertTrue(nordicAsked(5).size >= 3, "level 5 asks ${nordicAsked(5)}")
    }

    @Test
    fun europeIsIntroducedSlowly() {
        (2..10).forEach { idx ->
            val news = GeographyMapCurriculum.newCountries(idx)
            assertTrue(news.size <= 6, "level $idx introduces ${news.size} countries: $news")
        }
    }

    @Test
    fun stagesFollowRegionOrder() {
        val middleEast = setOf("il", "lb", "sy", "jo", "iq", "ir", "sa", "ae", "qa", "bh", "kw", "om", "ye")
        // Norden, Europe, Middle East, North America, Asia, South America, Africa, Oceania.
        fun stage(iso2: String): Int {
            val country = GeographyCountries.byIso(iso2)
            return when {
                country.isNordic -> 0
                iso2 in middleEast -> 2
                iso2 == "ru" -> 4
                else -> when (country.region) {
                    FlagRegion.NORDEN -> 0
                    FlagRegion.EUROPA -> 1
                    FlagRegion.NORDAMERIKA -> 3
                    FlagRegion.ASIEN -> 4
                    FlagRegion.SYDAMERIKA -> 5
                    FlagRegion.AFRIKA -> 6
                    FlagRegion.OCEANIEN -> 7
                }
            }
        }
        val introduced = GeographyMapCurriculum.LEVELS.flatMapIndexed { index, level ->
            level.newCountries.map { Triple(index + 1, it, stage(it)) }
        }
        introduced.zipWithNext().forEach { (previous, next) ->
            assertTrue(
                next.third >= previous.third,
                "level ${next.first} introduces ${next.second} (stage ${next.third}) after " +
                    "${previous.second} (stage ${previous.third}) of level ${previous.first}"
            )
        }
        assertEquals((0..7).toList(), introduced.map { it.third }.distinct())
    }

    @Test
    fun reviewQuestions_comeFromEarlierLevelsOnly() {
        levelsAndTasks.forEachIndexed { index, (level, task) ->
            val idx = index + 1
            val allowed = (GeographyMapCurriculum.newCountries(idx) + GeographyMapCurriculum.knownPool(idx)).toSet()
            task.mapQuestions.forEach { question ->
                assertTrue(
                    question.countryIso2 in allowed,
                    "${level.id} asks for ${question.countryIso2} before it is introduced"
                )
            }
        }
    }

    @Test
    fun rebuild_isDeterministic() {
        assertEquals(levelsAndTasks, GeographyMapCurriculum.buildLevelsAndTasks())
        assertEquals(
            levelsAndTasks.map { it.second.mapQuestions.map { q -> q.countryIso2 } },
            (1..30).map { GeographyMapCurriculum.buildQuestions(it).map { q -> q.countryIso2 } }
        )
    }

    @Test
    fun labelDegrees_matchTheBundledMap() {
        assertEquals(194, GeographyMapCurriculum.LABEL_DEGREES.size)
        GeographyMapCurriculum.LABEL_DEGREES.forEach { (iso2, point) ->
            val country = assertNotNull(map.country(iso2), iso2)
            assertEquals(point.first, se.lixo.app.data.geo.MapProjection.lon(country.labelX.toDouble()), 0.01, iso2)
            assertEquals(point.second, se.lixo.app.data.geo.MapProjection.lat(country.labelY.toDouble()), 0.01, iso2)
        }
    }
}
