package se.lixo.app.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import se.lixo.app.BundledTestContent
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.ActiveContent
import se.lixo.app.domain.content.AfterEnd
import se.lixo.app.domain.content.ContentPackValidator
import se.lixo.app.domain.content.ItemPool
import se.lixo.app.domain.content.UnlockType
import se.lixo.app.domain.content.ValidationResult
import se.lixo.app.domain.content.parseContentHex
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.Subject

/**
 * `androidHostTest` (JVM, `withHostTest {}`): reads the bundled `content_pack.json` snapshot via
 * `java.io.File` (Compose resources/`Res` are not on this classpath) through
 * [BundledTestContent], validates it with [ContentPackValidator] exactly like the app would, and
 * asserts the pack-level invariants the app depends on (022): avatar unlock thresholds, the
 * level reward schedule, the achievement reward links, and the onboarding/rarity-weight config.
 */
class BundledPackValidTest {

    @Test
    fun bundledPackIsAcceptedWithZeroSkips() {
        val json = BundledTestContent.json
        val achievementIds = LixoRepository.fixedRewardAchievementIds()
        val result = ContentPackValidator.validate(json, achievementIds, previous = null, requireNewerVersion = false)

        val accepted = when (result) {
            is ValidationResult.Accepted -> result
            is ValidationResult.Rejected -> fail("bundled pack rejected: ${result.reason}")
        }

        if (accepted.skipped.isNotEmpty()) {
            accepted.skipped.forEach { println("LixoContent skip: ${it.kind} ${it.id}: ${it.reason}") }
            fail("bundled pack has ${accepted.skipped.size} skips, expected 0")
        }

        val pack = accepted.pack
        assertEquals(15, pack.avatars.size)
        assertTrue(pack.items.size >= 580, "expected >= 580 items, got ${pack.items.size}")

        assertEquals("item_hat_starter_explorer", pack.dropRules.tutorialRewardItemId)

        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 8, 10, 12, 14, 16, 18, 20, 23, 26, 29, 32, 35, 38),
            pack.dropRules.onboarding.levels
        )

        assertEquals(
            mapOf(
                Rarity.COMMON to 40,
                Rarity.UNCOMMON to 28,
                Rarity.RARE to 18,
                Rarity.EPIC to 10,
                Rarity.LEGENDARY to 4,
                // Plan 078: required by the validator (every Rarity > 0) but never rolled.
                Rarity.MYTHIC to 1
            ),
            pack.dropRules.rarityWeights
        )

        assertEquals(20, pack.dropRules.chestCostHalfPoints)
        assertEquals(2, pack.dropRules.progressRunHalfPoints)
        assertEquals(1, pack.dropRules.replayRunHalfPoints)
        assertEquals(
            mapOf(Rarity.RARE to 4, Rarity.EPIC to 10, Rarity.LEGENDARY to 20),
            pack.dropRules.pity
        )

        val itemIds = pack.items.map { it.id }.toSet()

        // Achievement reward ids match the app's seeded ladder ids exactly, and every reward
        // item actually exists in the pack.
        assertEquals(achievementIds, pack.dropRules.achievementRewards.keys)
        for ((achId, itemId) in pack.dropRules.achievementRewards) {
            assertTrue(itemId in itemIds, "achievement $achId rewards unknown item $itemId")
        }

        // Avatar unlock map matches the documented star curve exactly.
        val expectedUnlocks = mapOf(
            "avatar_cat" to null,
            "avatar_dog" to 12,
            "avatar_fox" to 22,
            "avatar_knight" to 30,
            "avatar_owl" to 42,
            "avatar_princess" to 55,
            "avatar_bear" to 72,
            "avatar_wizard" to 90,
            "avatar_robot" to 112,
            "avatar_witch" to 135,
            "avatar_unicorn" to 165,
            "avatar_alien" to 205,
            "avatar_dragon" to 245,
            "avatar_sirenhead" to 290,
            "avatar_astronaut" to 330
        )
        val avatarsById = pack.avatars.associateBy { it.id }
        assertEquals(expectedUnlocks.keys, avatarsById.keys)
        for ((avatarId, stars) in expectedUnlocks) {
            val avatar = avatarsById.getValue(avatarId)
            if (stars == null) {
                assertEquals(UnlockType.DEFAULT, avatar.unlock.type, "$avatarId should be the default avatar")
            } else {
                assertEquals(UnlockType.STARS, avatar.unlock.type, "$avatarId should unlock by stars")
                assertEquals(stars, avatar.unlock.stars, "$avatarId unlock stars mismatch")
            }
        }

        // Level rewards cover every campaign level 1..160 with an id present in the pack.
        val levelRewardsByLevel = pack.dropRules.levelRewards.associate { it.level to it.itemId }
        for (level in 1..160) {
            val itemId = levelRewardsByLevel[level]
            assertTrue(itemId != null, "no levelReward for level $level")
            assertTrue(itemId in itemIds, "levelReward for level $level points at unknown item $itemId")
        }

        // Sanity: every palette hex actually parses.
        for (item in pack.items) {
            assertTrue(parseContentHex(item.palette.primary) != null)
            assertTrue(parseContentHex(item.palette.secondary) != null)
            assertTrue(parseContentHex(item.palette.accent) != null)
        }

        // Jul 2026 holiday special (025 + expanded Epic/Legendary Christmas items): 21 items covering every slot.
        val julEvent = pack.events.single { it.id == "event_jul_2026" }
        assertEquals("2026-12-01", julEvent.start)
        assertEquals("2026-12-27", julEvent.endExclusive)
        assertEquals(AfterEnd.RETIRE, julEvent.afterEnd)
        assertEquals(0.5f, julEvent.dropBoost.eventItemChance)
        assertEquals(0.5f, julEvent.dropBoost.presentGiftChance)
        assertTrue(julEvent.chestTheme != null)
        val banner = julEvent.banner
        assertTrue(banner != null)
        assertEquals("God Jul!", pack.strings.getValue("sv").getValue(banner!!.titleKey))

        assertEquals(21, julEvent.itemIds.size)
        val julItems = julEvent.itemIds.map { pack.items.first { item -> item.id == it } }
        for (item in julItems) {
            assertEquals(ItemPool.EVENT, item.pool)
            assertEquals("event_jul_2026", item.eventId)
        }
        assertEquals(EquipmentSlot.entries.toSet(), julItems.map { it.slot }.toSet())
        assertEquals(7, julItems.count { it.rarity == Rarity.EPIC })
        assertEquals(7, julItems.count { it.rarity == Rarity.LEGENDARY })

        // 059: Legendary creature relics & wings with custom shapes, in standard chest pool at LEGENDARY odds.
        val expectedLegendaryRelics = listOf(
            "item_shoulders_back_djavulsvingar" to "Djävulsvingar",
            "item_shoulders_back_anglavingar" to "Änglavingar",
            "item_armor_shirt_drakfjallsrustning" to "Drakfjällsrustning",
            "item_hand_right_draktand_svard" to "Draktand-svärd",
            "item_shoulders_back_drakvingar" to "Drakvingar",
            "item_hand_left_fenixfjader" to "Fenixfjäder",
            "item_shoulders_back_fenixvingar" to "Fenixvingar",
            "item_hat_enhorningshorn" to "Enhörningshorn",
            "item_tail_enhorningssvans" to "Enhörningssvans",
            "item_hand_right_krakententakel_stav" to "Krakententakel-stav",
            "item_hand_left_krakenskold" to "Krakensköld",
            "item_arms_gloves_gripklor" to "Gripklor",
            "item_shoulders_back_gripvingar" to "Gripvingar",
            "item_hat_djavulshorn" to "Djävulshorn",
            "item_tail_djavulssvans" to "Djävulssvans",
            "item_hat_gloria" to "Gloria"
        )
        val active = ActiveContent.from(pack)
        val legendaryPoolIds = active.standardPoolByRarity.getValue(Rarity.LEGENDARY).map { it.id }.toSet()
        val svStrings = pack.strings.getValue("sv")
        for ((id, expectedName) in expectedLegendaryRelics) {
            val item = active.itemsById[id]
            assertTrue(item != null, "missing 059 legendary item $id")
            assertEquals(Rarity.LEGENDARY, item.rarity, "$id should be LEGENDARY")
            assertEquals(ItemPool.STANDARD, item.pool, "$id should be in STANDARD pool")
            assertTrue(id in legendaryPoolIds, "$id should be in standardPoolByRarity[LEGENDARY]")
            assertEquals(expectedName, svStrings[item.nameKey], "$id Swedish name mismatch")
            assertTrue(!svStrings[item.descKey].isNullOrBlank(), "$id Swedish description blank")
        }

        // 060: Nostalgic game-reference EPIC items with custom shapes, in standard chest pool at EPIC odds.
        val expectedNostalgicEpic = listOf(
            "item_hat_frageblock_hatt" to "Frågeblock-hatt",
            "item_hat_svampmossa" to "Svampmössa",
            "item_hat_hjaltemossa" to "Hjältemössa",
            "item_armor_shirt_hjaltetunika" to "Hjältetunika",
            "item_hand_right_legendsvardet" to "Legendsvärdet",
            "item_shoes_supersnabba_skor" to "Supersnabba skor",
            "item_arms_gloves_guldring" to "Guldring",
            "item_hand_right_pixelhacka" to "Pixelhacka",
            "item_shoulders_back_klossryggsack" to "Klossryggsäck",
            "item_hand_left_pellet_skold" to "Pellet-sköld",
            "item_armor_shirt_pixelinkraktar_troja" to "Pixelinkräktar-tröja",
            "item_hat_pixelsolglasogon" to "Pixelsolglasögon",
            "item_hand_left_superstjarna" to "Superstjärna",
            "item_pants_rormokarhangslen" to "Rörmokarhängslen",
            "item_hand_left_dinosaurieagg" to "Dinosaurieägg",
            "item_shoulders_back_spokdammsugare" to "Spökdammsugare",
            "item_hat_grona_diamanten" to "Gröna-diamanten",
            "item_hat_groddmossa" to "Groddmössa",
            "item_hat_lovhatt" to "Lövhatt",
            "item_hand_left_trekraftsskold" to "Trekraftssköld",
            "item_hand_left_arg_kyckling" to "Arg kyckling",
            "item_hand_right_gummikyckling_med_trissa" to "Gummikyckling med trissa",
            "item_shoulders_back_fruktlada" to "Fruktlåda",
            "item_armor_shirt_tunnan" to "Tunnan",
            "item_hat_kampandebindel" to "Kampandebindel",
            "item_arms_gloves_armkanon" to "Armkanon",
            "item_arms_gloves_svavande_handskar" to "Svävande handskar",
            "item_hand_left_rund_bomb" to "Rund bomb",
            "item_hand_right_pixelsvard_av_diamant" to "Pixelsvärd av diamant",
            "item_armor_shirt_gron_smygar_troja" to "Grön smygar-tröja",
            "item_hand_left_foljeslagarkub" to "Följeslagarkub",
            "item_shoulders_back_rymdbesattningsryggsack" to "Rymdbesättningsryggsäck",
            "item_hand_right_slangbella" to "Slangbella",
            "item_hand_right_ljuspistol" to "Ljuspistol",
            "item_pants_knaskydd_med_pil" to "Knäskydd med pil",
            "item_armor_shirt_solhalsnings_rustning" to "Solhälsnings-rustning",
            "item_hand_left_ormmobil" to "Ormmobil",
            "item_hand_left_fickdjur" to "Fickdjur",
            "item_hand_right_pong_racket" to "Pong-racket",
            "item_hat_rosa_puffboll_mossa" to "Rosa puffboll-mössa",
            "item_shoulders_back_lila_drakvingar" to "Lila drakvingar",
            "item_shoes_grodhoppar_skor" to "Grodhoppar-skor"
        )
        val epicPoolIds = active.standardPoolByRarity.getValue(Rarity.EPIC).map { it.id }.toSet()
        for ((id, expectedName) in expectedNostalgicEpic) {
            val item = active.itemsById[id]
            assertTrue(item != null, "missing 060 epic item $id")
            assertEquals(Rarity.EPIC, item.rarity, "$id should be EPIC")
            assertEquals(ItemPool.STANDARD, item.pool, "$id should be in STANDARD pool")
            assertTrue(id in epicPoolIds, "$id should be in standardPoolByRarity[EPIC]")
            assertEquals(expectedName, svStrings[item.nameKey], "$id Swedish name mismatch")
            assertTrue(!svStrings[item.descKey].isNullOrBlank(), "$id Swedish description blank")
        }

        // 061: TikTok / meme-trend LEGENDARY items with custom shapes, in standard chest pool at LEGENDARY odds.
        val expectedMemeLegendary = listOf(
            "item_arms_gloves_sex_sju_handskar" to "6-7-handskar",
            "item_hat_aura_gloria" to "Aura-gloria",
            "item_hat_lock_in_horlurar" to "Lock in-hörlurar",
            "item_hand_right_tratrumma_klubba" to "Trätrumma-klubba",
            "item_shoes_hajsneakers" to "Hajsneakers",
            "item_pants_kaffekopps_tutu" to "Kaffekopps-tutu",
            "item_hand_left_brainrot_samlarkort" to "Brainrot-samlarkort",
            "item_hat_kapybara_med_apelsin" to "Kapybara med apelsin",
            "item_armor_shirt_chill_hund_troja" to "Chill hund-tröja",
            "item_shoulders_back_dansande_tvattbjorn" to "Dansande tvättbjörn",
            "item_tail_studsande_dvargflodhast" to "Studsande dvärgflodhäst",
            "item_hand_left_monsterkompis_nyckelring" to "Monsterkompis-nyckelring",
            "item_hand_left_megatermos" to "Megatermos",
            "item_hand_left_pistagechoklad" to "Pistagechoklad",
            "item_hand_right_lila_milkshake" to "Lila milkshake",
            "item_shoes_gummitofflor_med_charms" to "Gummitofflor med charms",
            "item_hat_stora_ogon_solglasogon" to "Stora ögon-solglasögon",
            "item_hand_left_arg_fluga" to "Arg fluga",
            "item_shoulders_back_delad_skarm_ryggsack" to "Delad skärm-ryggsäck",
            "item_hand_right_ljusa_ogon_mikrofon" to "Ljusa ögon-mikrofon"
        )
        for ((id, expectedName) in expectedMemeLegendary) {
            val item = active.itemsById[id]
            assertTrue(item != null, "missing 061 meme legendary item $id")
            assertEquals(Rarity.LEGENDARY, item.rarity, "$id should be LEGENDARY")
            assertEquals(ItemPool.STANDARD, item.pool, "$id should be in STANDARD pool")
            assertTrue(id in legendaryPoolIds, "$id should be in standardPoolByRarity[LEGENDARY]")
            assertEquals(expectedName, svStrings[item.nameKey], "$id Swedish name mismatch")
            assertTrue(!svStrings[item.descKey].isNullOrBlank(), "$id Swedish description blank")
        }

        // 069 + 074: FACE ("Ansikte") slot items (60 total: 32 template items + 28 custom items across all 5 rarities).
        val expectedFaceItems = listOf(
            // 069 initial 12
            "item_face_solglasogon_korpsvart",
            "item_face_stjarnbrillor_solgyllene",
            "item_face_hjaltemask_kungabla",
            "item_face_monokel_solgyllene",
            "item_face_mustasch_rostbrun",
            "item_face_dykarmask_isbla",
            "item_face_piratlapp_nattsvart",
            "item_face_pajasnasa_rubinrod",
            "item_face_bedragartunga",
            "item_face_pixelbrillor",
            "item_face_ninjamask",
            "item_face_rymdvisir",
            // 074 template variants (24)
            "item_face_solglasogon_rosenrosa",
            "item_face_solglasogon_isbla",
            "item_face_solglasogon_regnbags",
            "item_face_stjarnbrillor_lavendellila",
            "item_face_stjarnbrillor_korallrod",
            "item_face_stjarnbrillor_kosmisk",
            "item_face_hjaltemask_glodande",
            "item_face_hjaltemask_nattsvart",
            "item_face_hjaltemask_galax",
            "item_face_monokel_silverglans",
            "item_face_monokel_barnstensgul",
            "item_face_monokel_djuphavsbla",
            "item_face_mustasch_nattsvart",
            "item_face_mustasch_vintervit",
            "item_face_mustasch_gyllene",
            "item_face_dykarmask_myllergron",
            "item_face_dykarmask_korallrod",
            "item_face_dykarmask_djuphavsbla",
            "item_face_piratlapp_rostbrun",
            "item_face_piratlapp_glodande",
            "item_face_piratlapp_gyllene",
            "item_face_pajasnasa_rosenrosa",
            "item_face_pajasnasa_isbla",
            "item_face_pajasnasa_regnbags",
            // 074 custom-shape items (24)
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
        assertEquals(60, expectedFaceItems.size)
        val faceRarities = mutableSetOf<Rarity>()
        for (id in expectedFaceItems) {
            val item = active.itemsById[id]
            assertTrue(item != null, "missing face item $id")
            assertEquals(EquipmentSlot.FACE, item.slot, "$id should have slot FACE")
            assertEquals(ItemPool.STANDARD, item.pool, "$id should be in STANDARD pool")
            val poolIds = active.standardPoolByRarity.getValue(item.rarity).map { it.id }.toSet()
            assertTrue(id in poolIds, "$id should be in standardPoolByRarity[${item.rarity}]")
            assertTrue(!svStrings[item.nameKey].isNullOrBlank(), "$id Swedish name blank")
            assertTrue(!svStrings[item.descKey].isNullOrBlank(), "$id Swedish description blank")
            faceRarities += item.rarity
        }
        // MYTHIC (plan 078) is never in the standard pool, so the 60 standard FACE items cover the 5 chest rarities.
        assertEquals(Rarity.entries.toSet() - Rarity.MYTHIC, faceRarities, "FACE slot must cover all 5 chest rarities")
        assertEquals(60, pack.items.count { it.slot == EquipmentSlot.FACE && it.pool != ItemPool.MASTERY_SET })
    }

    @Test
    fun bundledPackHasFourMasterySetsOfTenMythicItems() {
        val pack = BundledTestContent.content.pack
        val sets = pack.dropRules.masterySetItemIds
        assertEquals(Subject.entries.toSet(), sets.keys, "one mythic set per subject map")
        val itemsById = pack.items.associateBy { it.id }
        val svStrings = pack.strings.getValue("sv")
        for ((subject, ids) in sets) {
            assertEquals(EquipmentSlot.entries.size, ids.size, "$subject set must have one item per slot")
            val items = ids.map { itemsById.getValue(it) }
            assertEquals(EquipmentSlot.entries.toSet(), items.map { it.slot }.toSet(), "$subject set must cover every slot")
            for (item in items) {
                assertEquals(Rarity.MYTHIC, item.rarity, "${item.id} should be MYTHIC")
                assertEquals(ItemPool.MASTERY_SET, item.pool, "${item.id} should be in the mastery_set pool")
                assertEquals(subject, item.subjectTheme, "${item.id} subjectTheme")
                assertTrue(!item.retired)
                assertTrue(!svStrings[item.nameKey].isNullOrBlank(), "${item.id} Swedish name blank")
                assertTrue(!svStrings[item.descKey].isNullOrBlank(), "${item.id} Swedish description blank")
            }
        }
        // Mastery items never enter a standard roll pool.
        assertEquals(40, pack.items.count { it.rarity == Rarity.MYTHIC })
        assertTrue(ActiveContent.from(pack).standardPoolByRarity.getValue(Rarity.MYTHIC).isEmpty())
        assertTrue(pack.items.filter { it.pool == ItemPool.MASTERY_SET }.all { it.rarity == Rarity.MYTHIC })
    }
}
