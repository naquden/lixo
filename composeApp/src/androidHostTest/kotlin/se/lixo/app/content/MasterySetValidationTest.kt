package se.lixo.app.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import se.lixo.app.BundledTestContent
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.ContentJson
import se.lixo.app.domain.content.ContentPackValidator
import se.lixo.app.domain.content.ValidationResult

/** Plan 078: `ContentPackValidator`'s `masterySetItemIds` shape checks, against the real bundled pack. */
class MasterySetValidationTest {

    private fun validate(json: String): ValidationResult = ContentPackValidator.validate(
        json,
        LixoRepository.fixedRewardAchievementIds(),
        previous = null,
        requireNewerVersion = false
    )

    private fun rejectionFor(edit: MutableMap<String, JsonElement>.() -> Unit): String {
        val root = ContentJson.parseToJsonElement(BundledTestContent.json).jsonObject
        val mutableRoot = LinkedHashMap<String, JsonElement>(root)
        val dropRules = LinkedHashMap<String, JsonElement>(mutableRoot.getValue("dropRules").jsonObject)
        dropRules.edit()
        mutableRoot["dropRules"] = JsonObject(dropRules)
        val result = validate(JsonObject(mutableRoot).toString())
        return assertIs<ValidationResult.Rejected>(result).reason
    }

    private fun MutableMap<String, JsonElement>.editSet(subject: String, block: (List<String>) -> List<String>) {
        val sets = LinkedHashMap<String, JsonElement>(getValue("masterySetItemIds").jsonObject)
        val ids = (sets.getValue(subject) as JsonArray).map { (it as JsonPrimitive).content }
        sets[subject] = JsonArray(block(ids).map { JsonPrimitive(it) })
        this["masterySetItemIds"] = JsonObject(sets)
    }

    @Test
    fun realPackShapeIsAccepted() {
        assertIs<ValidationResult.Accepted>(validate(BundledTestContent.json))
    }

    @Test
    fun rejectsSetWithWrongItemCount() {
        val reason = rejectionFor { editSet("MATH") { it.dropLast(1) } }
        assertTrue(reason.contains("masterySetItemIds") && reason.contains("exactly 10"), reason)
    }

    @Test
    fun rejectsSetWithUnknownItem() {
        val reason = rejectionFor { editSet("ENGLISH") { it.dropLast(1) + "item_mythic_does_not_exist" } }
        assertTrue(reason.contains("unknown item"), reason)
    }

    @Test
    fun rejectsSetWithNonMythicItem() {
        // A standard-pool COMMON hat in place of the English hat.
        val standardHat = "item_hat_starter_explorer"
        val reason = rejectionFor { editSet("ENGLISH") { listOf(standardHat) + it.drop(1) } }
        assertTrue(reason.contains("must be MYTHIC"), reason)
    }

    @Test
    fun rejectsSetWithItemOfAnotherSubject() {
        // The Swedish hat listed in the English set: still MYTHIC + mastery_set, wrong subjectTheme.
        val reason = rejectionFor { editSet("ENGLISH") { listOf("item_mythic_sv_hat") + it.drop(1) } }
        assertTrue(reason.contains("subjectTheme"), reason)
    }

    @Test
    fun rejectsSetWithTwoItemsForTheSameSlot() {
        val dup = rejectionFor { editSet("GEOGRAPHY") { listOf(it[0], it[0]) + it.drop(2) } }
        assertTrue(dup.contains("two items for slot"), dup)
    }

    @Test
    fun rejectsMissingMythicRarityWeight() {
        val reason = rejectionFor {
            val weights = LinkedHashMap<String, JsonElement>(getValue("rarityWeights").jsonObject)
            weights.remove("MYTHIC")
            this["rarityWeights"] = JsonObject(weights)
        }
        assertEquals("dropRules invalid: rarityWeights missing or <= 0 for MYTHIC", reason)
    }
}
