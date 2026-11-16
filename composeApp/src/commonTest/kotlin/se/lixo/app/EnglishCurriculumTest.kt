package se.lixo.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import se.lixo.app.domain.content.EnglishChoices
import se.lixo.app.domain.content.EnglishCurriculum

class EnglishCurriculumTest {

    @Test
    fun englishCurriculum_has20DistinctLevelsWith50FoundationalAnd100AdvancedEverydayWords() {
        assertEquals(20, EnglishCurriculum.LEVELS.size)
        assertEquals((5..100 step 5).toList(), EnglishCurriculum.LEVELS.map { it.order })

        val allIds = mutableSetOf<String>()
        val allEnglishWords = mutableSetOf<String>()

        for (spec in EnglishCurriculum.LEVELS) {
            val expectedCount = if (spec.order <= 50) 5 else 10
            assertEquals(expectedCount, spec.items.size, "Level ${spec.order} should have $expectedCount items")
            for (item in spec.items) {
                assertTrue(item.englishWord.isNotBlank())
                assertTrue(item.swedishTranslation.isNotBlank())
                assertTrue(allIds.add(item.id), "Duplicate item id: ${item.id}")
                assertTrue(
                    allEnglishWords.add(item.englishWord.lowercase()),
                    "Duplicate English word across course: ${item.englishWord}"
                )
            }
        }
        assertEquals(150, allEnglishWords.size)
        assertEquals(100, EnglishCurriculum.ADVANCED_EVERYDAY_ITEMS.size)
    }

    @Test
    fun englishCurriculum_difficultyIncreasesAcrossCourse() {
        val difficulties = EnglishCurriculum.LEVELS.map { it.difficulty }
        assertEquals(1, difficulties.first())
        assertEquals(6, difficulties.last())
        for (i in 1 until difficulties.size) {
            assertTrue(
                difficulties[i] >= difficulties[i - 1],
                "Difficulty should never decrease: ${difficulties[i - 1]} -> ${difficulties[i]}"
            )
        }
    }

    @Test
    fun englishChoices_everyItemInAll20LevelsHas4UniqueChoices() {
        val rng = Random(42)
        for (spec in EnglishCurriculum.LEVELS) {
            val choicesPerItem = EnglishChoices.buildForTask(spec.items, rng)
            assertEquals(spec.items.size, choicesPerItem.size)
            spec.items.zip(choicesPerItem).forEach { (item, choices) ->
                assertEquals(4, choices.size, "Expected 4 choices for ${item.englishWord}")
                assertEquals(4, choices.distinct().size, "Expected 4 distinct choices for ${item.englishWord}")
                assertTrue(
                    item.swedishTranslation in choices,
                    "Missing correct translation '${item.swedishTranslation}' in $choices"
                )
            }
        }
    }
}
