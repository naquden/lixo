package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.content.BundledContentPack
import se.lixo.app.domain.content.ActiveContent
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.ValidationResult
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.ui.components.avatar.AvatarViewport
import se.lixo.app.ui.components.avatar.ItemPreview
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies 021's bundled content pack (the real `files/content_pack.json`, loaded through
 * [BundledContentPack.readJson]/[BundledContentPack.validate]) renders through the real
 * [AvatarViewport]/[ItemPreview] composables, the same way the app does.
 *
 * The plan's old-vs-new renderer side-by-side comparison (`temp/verify021/old/`) is not
 * possible: `Avatar3DViewport`/`Avatar3DController` were deleted in feature 022
 * (`AvatarViewport.kt` only mentions the old name in a KDoc comment), so there is no old
 * renderer left to render into that directory.
 */
class BundledCatalogRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var outDir: File
    private lateinit var content: ActiveContent

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        AndroidPlatformContext.init(ctx)
        try {
            instrumentation.uiAutomation.executeShellCommand("appops set ${ctx.packageName} MANAGE_EXTERNAL_STORAGE allow")
            instrumentation.uiAutomation.executeShellCommand("appops set ${instrumentation.context.packageName} MANAGE_EXTERNAL_STORAGE allow")
        } catch (_: Throwable) {}
        val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        outDir = File(baseDir, "lixo_screenshots/verify021").apply { mkdirs() }

        val json = runBlocking { BundledContentPack.readJson() }
        val result = BundledContentPack.validate(json)
        assertTrue("rejected: $result", result is ValidationResult.Accepted)
        val accepted = result as ValidationResult.Accepted
        assertTrue("skipped entries: ${accepted.skipped}", accepted.skipped.isEmpty())
        content = ActiveContent.from(accepted.pack)
        assertEquals(15, content.avatarsOrdered.size)
        assertTrue("expected >= 580 items, got ${content.items.size}", content.items.size >= 580)
    }

    /** Each test clears only its own screenshots; @Before runs per test, so a dir-wide wipe here deleted the other test's output. */
    private fun clearShots(prefix: String) {
        outDir.listFiles()?.filter { it.extension == "png" && it.name.startsWith(prefix) }?.forEach { it.delete() }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun everyItem_rendersInItemPreview() {
        clearShots("items_")
        val batches = content.items.chunked(30)
        val batch = mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            LixoTheme {
                key(batch.intValue) {
                    Column(Modifier.background(Color.White)) {
                        batches[batch.intValue].chunked(5).forEach { row ->
                            Row {
                                row.forEach { item -> ItemPreview(content, item, Modifier.size(64.dp)) }
                            }
                        }
                    }
                }
            }
        }

        val rendered = mutableListOf<String>()
        batches.forEachIndexed { i, items ->
            compose.runOnUiThread { batch.intValue = i }
            compose.mainClock.advanceTimeBy(500)

            items.forEach { item ->
                compose.onAllNodesWithContentDescription(content.itemName(item)).onFirst().assertExists()
            }

            shot("items_%02d".format(i + 1))
            rendered += items.map { it.id }
        }

        assertEquals(content.items.map { it.id }.toSet(), rendered.toSet())
    }

    @Test
    fun everyAvatar_wearsStyles0to7_inEverySlot() {
        clearShots("avatar_")
        assertEquals(EquipmentSlot.entries.toSet(), STYLE_REPRESENTATIVES.keys)
        for ((slot, ids) in STYLE_REPRESENTATIVES) {
            assertEquals(8, ids.size)
            for (id in ids) {
                val item = content.itemsById[id]
                assertTrue("missing item $id for slot $slot", item != null)
                assertEquals("item $id has wrong slot", slot, item!!.slot)
            }
        }

        val cases = content.avatarsOrdered.flatMap { avatar -> (0..7).map { style -> avatar to style } }
        val idx = mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            LixoTheme {
                key(idx.intValue) {
                    val (avatar, style) = cases[idx.intValue]
                    Box(Modifier.background(Color.White)) {
                        AvatarViewport(
                            content,
                            appearanceFor(avatar.id, style),
                            Modifier.size(340.dp),
                            interactiveRotation = false
                        )
                    }
                }
            }
        }

        cases.forEachIndexed { i, (avatar, style) ->
            compose.runOnUiThread { idx.intValue = i }
            compose.mainClock.advanceTimeBy(500)

            val expected = content.avatarName(avatar.id) + ": " + EquipmentSlot.entries.joinToString(", ") { slot ->
                content.itemName(content.itemsById.getValue(STYLE_REPRESENTATIVES.getValue(slot)[style]))
            }
            compose.onNodeWithContentDescription(expected).assertExists()

            shot("avatar_${avatar.id}_style$style")
        }
    }

    /**
     * Verifies 032: every HAND_LEFT/HAND_RIGHT style representative, equipped in the opposite
     * hand, is drawn mirrored onto that hand, at the same size as in the regular
     * `avatar_*_style*` sheets, on all 6 avatars (doc/plans/032).
     */
    @Test
    fun everyAvatar_holdsHandItemsInOppositeHands() {
        clearShots("swapped_")
        val cases = content.avatarsOrdered.flatMap { avatar -> (0..7).map { style -> avatar to style } }
        val idx = mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            LixoTheme {
                key(idx.intValue) {
                    val (avatar, style) = cases[idx.intValue]
                    Box(Modifier.background(Color.White)) {
                        AvatarViewport(
                            content,
                            AvatarAppearance(
                                avatar.id,
                                equipped = mapOf(
                                    EquipmentSlot.HAND_RIGHT to STYLE_REPRESENTATIVES.getValue(EquipmentSlot.HAND_LEFT)[style],
                                    EquipmentSlot.HAND_LEFT to STYLE_REPRESENTATIVES.getValue(EquipmentSlot.HAND_RIGHT)[style]
                                )
                            ),
                            Modifier.size(340.dp),
                            interactiveRotation = false
                        )
                    }
                }
            }
        }

        cases.forEachIndexed { i, (avatar, style) ->
            compose.runOnUiThread { idx.intValue = i }
            compose.mainClock.advanceTimeBy(500)

            val leftRepInRightHand = content.itemsById.getValue(STYLE_REPRESENTATIVES.getValue(EquipmentSlot.HAND_LEFT)[style])
            val rightRepInLeftHand = content.itemsById.getValue(STYLE_REPRESENTATIVES.getValue(EquipmentSlot.HAND_RIGHT)[style])
            val expected = content.avatarName(avatar.id) + ": " +
                content.itemName(leftRepInRightHand) + ", " + content.itemName(rightRepInLeftHand)
            compose.onNodeWithContentDescription(expected).assertExists()

            shot("swapped_${avatar.id}_style$style")
        }
    }

    /**
     * Fully equipped avatars look alike (the hat covers the ears, an equipped tail replaces the
     * default one), so render every avatar bare to check its own parts: ears, default tail, skin.
     */
    @Test
    fun everyAvatar_rendersBare() {
        clearShots("bare_")
        val avatars = content.avatarsOrdered
        val idx = mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            LixoTheme {
                key(idx.intValue) {
                    Box(Modifier.background(Color.White)) {
                        AvatarViewport(
                            content,
                            AvatarAppearance(avatars[idx.intValue].id),
                            Modifier.size(340.dp),
                            interactiveRotation = false
                        )
                    }
                }
            }
        }

        avatars.forEachIndexed { i, avatar ->
            compose.runOnUiThread { idx.intValue = i }
            compose.mainClock.advanceTimeBy(500)
            shot("bare_${avatar.id}")
        }
    }

    /**
     * Verifies 059/060/061: every custom-shape item added beyond the 72 generated templates and
     * handmade starter/quest items renders equipped on every avatar in [content.avatarsOrdered].
     */
    @Test
    fun everyCustomCatalogItem_rendersEquippedOnEveryAvatar() {
        clearShots("custom_equipped_")
        val customItems = content.items.filter { item ->
            item.id in CUSTOM_SHAPE_ITEM_IDS
        }
        assertTrue("expected custom shape items in pack", customItems.isNotEmpty())

        // Group items by slot and build loadouts so every custom item is equipped in at least one loadout.
        val bySlot = customItems.groupBy { it.slot }
        val loadoutCount = bySlot.values.maxOf { it.size }
        val loadouts: List<Map<EquipmentSlot, String>> = (0 until loadoutCount).map { idx ->
            bySlot.mapNotNull { (slot, list) ->
                list.getOrNull(idx)?.id?.let { slot to it }
            }.toMap()
        }

        val avatars = content.avatarsOrdered
        val cases = loadouts.mapIndexed { loadoutIdx, equipped -> loadoutIdx to equipped }
        val idx = mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            LixoTheme {
                key(idx.intValue) {
                    val (_, equipped) = cases[idx.intValue]
                    Column(Modifier.background(Color.White)) {
                        avatars.chunked(4).forEach { rowAvatars ->
                            Row {
                                rowAvatars.forEach { avatar ->
                                    AvatarViewport(
                                        content,
                                        AvatarAppearance(avatar.id, equipped = equipped),
                                        Modifier.size(88.dp),
                                        interactiveRotation = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        cases.forEachIndexed { i, (loadoutIdx, equipped) ->
            compose.runOnUiThread { idx.intValue = i }
            compose.mainClock.advanceTimeBy(500)

            for (avatar in avatars) {
                val expected = content.avatarName(avatar.id) + ": " +
                    EquipmentSlot.entries.mapNotNull { slot ->
                        equipped[slot]?.let { id -> content.itemName(content.itemsById.getValue(id)) }
                    }.joinToString(", ")
                compose.onNodeWithContentDescription(expected).assertExists()
            }

            shot("custom_equipped_%02d".format(loadoutIdx + 1))
        }
    }

    /**
     * Plan 078: the 4 mythic map-mastery sets (one item per slot each, 40 placeholders) render
     * fully equipped, as a whole set, on every avatar.
     */
    @Test
    fun everyMythicMasterySet_rendersFullyEquippedOnEveryAvatar() {
        clearShots("mythic_equipped_")
        val sets = content.dropRules.masterySetItemIds.entries.toList()
        assertEquals("one mythic set per subject map", 4, sets.size)
        for ((subject, ids) in sets) {
            assertEquals("$subject set size", EquipmentSlot.entries.size, ids.size)
            ids.forEach { id ->
                val item = content.itemsById[id]
                assertTrue("missing mythic item $id", item != null)
                assertEquals(se.lixo.app.domain.model.Rarity.MYTHIC, item!!.rarity)
            }
        }
        val loadouts: List<Map<EquipmentSlot, String>> = sets.map { (_, ids) ->
            ids.associateBy { content.itemsById.getValue(it).slot }
        }

        val avatars = content.avatarsOrdered
        val idx = mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            LixoTheme {
                key(idx.intValue) {
                    val equipped = loadouts[idx.intValue]
                    Column(Modifier.background(Color.White)) {
                        avatars.chunked(4).forEach { rowAvatars ->
                            Row {
                                rowAvatars.forEach { avatar ->
                                    AvatarViewport(
                                        content,
                                        AvatarAppearance(avatar.id, equipped = equipped),
                                        Modifier.size(88.dp),
                                        interactiveRotation = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        loadouts.forEachIndexed { i, equipped ->
            compose.runOnUiThread { idx.intValue = i }
            compose.mainClock.advanceTimeBy(500)

            for (avatar in avatars) {
                val expected = content.avatarName(avatar.id) + ": " +
                    EquipmentSlot.entries.mapNotNull { slot ->
                        equipped[slot]?.let { id -> content.itemName(content.itemsById.getValue(id)) }
                    }.joinToString(", ")
                compose.onNodeWithContentDescription(expected).assertExists()
            }

            shot("mythic_equipped_%02d".format(i + 1))
        }
    }

    private fun appearanceFor(avatarId: String, style: Int) = AvatarAppearance(
        avatarId,
        equipped = EquipmentSlot.entries.associateWith { slot -> STYLE_REPRESENTATIVES.getValue(slot)[style] }
    )

    companion object {
        /**
         * One id per (slot, style) pair, index = style index 0..7. The first `pool == "standard"`
         * row per style template in `tools/content_pipeline/pack/catalog/generated.json`. These
         * ids are frozen by the pipeline's stability diff, so hard-coding them here is safe.
         */
        private val STYLE_REPRESENTATIVES: Map<EquipmentSlot, List<String>> = mapOf(
            EquipmentSlot.HAT to listOf(
                "item_hat_trollhatt_nattsvart",
                "item_hat_krona_djuphavsbla",
                "item_hat_riddarhjalm_korpsvart",
                "item_hat_pompomsmossa_korallrod",
                "item_hat_hoghatt_korallrod",
                "item_hat_keps_djuphavsbla",
                "item_hat_huva_nattsvart",
                "item_hat_hornhjalm_lavendellila"
            ),
            EquipmentSlot.FACE to listOf(
                "item_face_solglasogon_korpsvart",
                "item_face_stjarnbrillor_solgyllene",
                "item_face_hjaltemask_kungabla",
                "item_face_monokel_solgyllene",
                "item_face_mustasch_rostbrun",
                "item_face_dykarmask_isbla",
                "item_face_piratlapp_nattsvart",
                "item_face_pajasnasa_rubinrod"
            ),
            EquipmentSlot.SHOULDERS_BACK to listOf(
                "item_shoulders_back_cape_kungabla",
                "item_shoulders_back_vingar_nattsvart",
                "item_shoulders_back_ryggsack_solgyllene",
                "item_shoulders_back_halsduk_nattsvart",
                "item_shoulders_back_fjadermantel_korpsvart",
                "item_shoulders_back_snackskal_silverglans",
                "item_shoulders_back_pilkoger_isbla",
                "item_shoulders_back_ballong_nattsvart"
            ),
            EquipmentSlot.ARMS_GLOVES to listOf(
                "item_arms_gloves_handskar_skogsgron",
                "item_arms_gloves_pansarhandskar_myllergron",
                "item_arms_gloves_armband_nattsvart",
                "item_arms_gloves_vantar_barnstensgul",
                "item_arms_gloves_klor_rosenrosa",
                "item_arms_gloves_handledslindor_myllergron",
                "item_arms_gloves_ringar_rostbrun",
                "item_arms_gloves_taggarmskydd_djuphavsbla"
            ),
            EquipmentSlot.ARMOR_SHIRT to listOf(
                "item_armor_shirt_troja_vintervit",
                "item_armor_shirt_plattrustning_glodande",
                "item_armor_shirt_kapa_isbla",
                "item_armor_shirt_tunikamedbalte_solgyllene",
                "item_armor_shirt_vast_silverglans",
                "item_armor_shirt_luvtroja_barnstensgul",
                "item_armor_shirt_klanningsoverdel_glodande",
                "item_armor_shirt_ringbrynja_kungabla"
            ),
            EquipmentSlot.PANTS to listOf(
                "item_pants_byxor_barnstensgul",
                "item_pants_shorts_silverglans",
                "item_pants_benskenor_rostbrun",
                "item_pants_kjol_glodande",
                "item_pants_randigaleggings_isbla",
                "item_pants_cargobyxor_lavendellila",
                "item_pants_kilt_silverglans",
                "item_pants_posigabyxor_barnstensgul"
            ),
            EquipmentSlot.SHOES to listOf(
                "item_shoes_stovlar_solgyllene",
                "item_shoes_sneakers_korpsvart",
                "item_shoes_tofflor_skogsgron",
                "item_shoes_hogastovlar_glodande",
                "item_shoes_sandaler_silverglans",
                "item_shoes_raketskor_nattsvart",
                "item_shoes_traskor_galax",
                "item_shoes_taspetsskor_vintervit"
            ),
            EquipmentSlot.HAND_RIGHT to listOf(
                "item_hand_right_svard_vintervit",
                "item_hand_right_trollstav_rostbrun",
                "item_hand_right_stav_korpsvart",
                "item_hand_right_yxa_korallrod",
                "item_hand_right_hammare_silverglans",
                "item_hand_right_spjut_djuphavsbla",
                "item_hand_right_pilbage_silverglans",
                "item_hand_right_magisksfar_nattsvart"
            ),
            EquipmentSlot.HAND_LEFT to listOf(
                "item_hand_left_rundskold_isbla",
                "item_hand_left_kiteskold_myllergron",
                "item_hand_left_bok_glodande",
                "item_hand_left_lykta_vintervit",
                "item_hand_left_kompass_barnstensgul",
                "item_hand_left_timglas_skogsgron",
                "item_hand_left_fackla_vintervit",
                "item_hand_left_trolldryck_djuphavsbla"
            ),
            EquipmentSlot.TAIL to listOf(
                "item_tail_kattsvans_vintervit",
                "item_tail_hundsvans_korpsvart",
                "item_tail_ravsvans_skogsgron",
                "item_tail_drakssvans_nattsvart",
                "item_tail_odlesvans_barnstensgul",
                "item_tail_regnbagssvans_skogsgron",
                "item_tail_kometsvans_skogsgron",
                "item_tail_sjojungfrufena_glodande"
            )
        )

        private val CUSTOM_SHAPE_ITEM_IDS: Set<String> = setOf(
            "item_shoulders_back_djavulsvingar",
            "item_shoulders_back_anglavingar",
            "item_armor_shirt_drakfjallsrustning",
            "item_hand_right_draktand_svard",
            "item_shoulders_back_drakvingar",
            "item_hand_left_fenixfjader",
            "item_shoulders_back_fenixvingar",
            "item_hat_enhorningshorn",
            "item_tail_enhorningssvans",
            "item_hand_right_krakententakel_stav",
            "item_hand_left_krakenskold",
            "item_arms_gloves_gripklor",
            "item_shoulders_back_gripvingar",
            "item_hat_djavulshorn",
            "item_tail_djavulssvans",
            "item_hat_gloria",
            // 060 nostalgic game items
            "item_hat_frageblock_hatt",
            "item_hat_svampmossa",
            "item_hat_hjaltemossa",
            "item_armor_shirt_hjaltetunika",
            "item_hand_right_legendsvardet",
            "item_shoes_supersnabba_skor",
            "item_arms_gloves_guldring",
            "item_hand_right_pixelhacka",
            "item_shoulders_back_klossryggsack",
            "item_hand_left_pellet_skold",
            "item_armor_shirt_pixelinkraktar_troja",
            "item_hat_pixelsolglasogon",
            "item_hand_left_superstjarna",
            "item_pants_rormokarhangslen",
            "item_hand_left_dinosaurieagg",
            "item_shoulders_back_spokdammsugare",
            "item_hat_grona_diamanten",
            "item_hat_groddmossa",
            "item_hat_lovhatt",
            "item_hand_left_trekraftsskold",
            "item_hand_left_arg_kyckling",
            "item_hand_right_gummikyckling_med_trissa",
            "item_shoulders_back_fruktlada",
            "item_armor_shirt_tunnan",
            "item_hat_kampandebindel",
            "item_arms_gloves_armkanon",
            "item_arms_gloves_svavande_handskar",
            "item_hand_left_rund_bomb",
            "item_hand_right_pixelsvard_av_diamant",
            "item_armor_shirt_gron_smygar_troja",
            "item_hand_left_foljeslagarkub",
            "item_shoulders_back_rymdbesattningsryggsack",
            "item_hand_right_slangbella",
            "item_hand_right_ljuspistol",
            "item_pants_knaskydd_med_pil",
            "item_armor_shirt_solhalsnings_rustning",
            "item_hand_left_ormmobil",
            "item_hand_left_fickdjur",
            "item_hand_right_pong_racket",
            "item_hat_rosa_puffboll_mossa",
            "item_shoulders_back_lila_drakvingar",
            "item_shoes_grodhoppar_skor",
            // 061 meme trend items
            "item_arms_gloves_sex_sju_handskar",
            "item_hat_aura_gloria",
            "item_hat_lock_in_horlurar",
            "item_hand_right_tratrumma_klubba",
            "item_shoes_hajsneakers",
            "item_pants_kaffekopps_tutu",
            "item_hand_left_brainrot_samlarkort",
            "item_hat_kapybara_med_apelsin",
            "item_armor_shirt_chill_hund_troja",
            "item_shoulders_back_dansande_tvattbjorn",
            "item_tail_studsande_dvargflodhast",
            "item_hand_left_monsterkompis_nyckelring",
            "item_hand_left_megatermos",
            "item_hand_left_pistagechoklad",
            "item_hand_right_lila_milkshake",
            "item_shoes_gummitofflor_med_charms",
            "item_hat_stora_ogon_solglasogon",
            "item_hand_left_arg_fluga",
            "item_shoulders_back_delad_skarm_ryggsack",
            "item_hand_right_ljusa_ogon_mikrofon",
            // 069 + 074 custom-shape FACE items
            "item_face_bedragartunga",
            "item_face_pixelbrillor",
            "item_face_ninjamask",
            "item_face_rymdvisir",
            "item_face_lasglasogon",
            "item_face_hjartglasogon",
            "item_face_tred_glasogon",
            "item_face_skidglasogon",
            "item_face_kattmask",
            "item_face_fjarilsglasogon",
            "item_face_flamglasogon",
            "item_face_vr_glasogon",
            "item_face_cyklopvisir",
            "item_face_robotvisir",
            "item_face_rosiga_kinder",
            "item_face_nosplaster",
            "item_face_sportmalning",
            "item_face_stjarnfracknar",
            "item_face_morrharsnos",
            "item_face_regnbagsmalning",
            "item_face_visselpipa",
            "item_face_tuggummibubbla",
            "item_face_vampyrtander",
            "item_face_piratskagg",
            "item_face_detektivpipa",
            "item_face_ros_i_mun",
            "item_face_trollkarlsskagg",
            "item_face_drakeld"
        )
    }
}
