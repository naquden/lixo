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
import se.lixo.app.domain.content.GeographyCountries
import se.lixo.app.domain.content.GeographyMapCurriculum
import se.lixo.app.domain.content.MapViewport
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType

/**
 * Verifies the static 30-level table of [GeographyMapCurriculum] (plan 079): orders 191..220, all
 * 194 countries introduced exactly once, 8 questions per level, every question's country actually
 * visible in its level's viewport according to the bundled map, and a byte-identical rebuild.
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
            assertEquals(8 * (7 + level.difficulty), level.timeRequirementSeconds)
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
    fun everyLevel_has8QuestionsWithUniqueIdsAndKnownCountries() {
        levelsAndTasks.forEachIndexed { index, (level, task) ->
            val questions = task.mapQuestions
            assertEquals(8, questions.size, "${level.id} has ${questions.size} questions")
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
        assertEquals(240, levelsAndTasks.sumOf { it.second.mapQuestions.size })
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
        assertEquals(MapViewport.NORDEN, GeographyMapCurriculum.viewport(1))
        assertEquals("norden_wide", questions.single { it.countryIso2 == "is" }.viewportId)
        val rest = questions.filter { it.countryIso2 != "is" }
        assertEquals(7, rest.size)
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
        // The finale is pure review of countries from the whole course.
        assertTrue(GeographyMapCurriculum.newCountries(30).isEmpty())
        assertEquals(MapViewport.WORLD, GeographyMapCurriculum.viewport(30))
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
