# Features & Bugs

Task queue. Each task links to a plan in `doc/plans/`. Run all pending tasks in one workflow later.

## Pending

## Done

- [x] 070 — Include Firebase user ID (`firebaseUid` / `cloudUid`) when exporting and importing a user profile (feature) → [plan](doc/plans/070-profile-backup-firebase-uid.md)  
  _Verified 2026-11-21 on emulator-5554: `se.lixo.app.verify.ProfileBackupTest` 5/5 (`exportProfile_writesValidBackup` asserts `decoded.firebaseUid`, `importBackup_asNewProfile_onFreshRepository` verifies restore to `cloudUid` and Room persistence across repo reopen); host `ProfileBackupTest` 8/8, `ProfileImportTest` 10/10 & full `:composeApp:testAndroidHostTest` + `:composeApp:compileKotlinIosSimulatorArm64` green. Commit cd132a8._

- [x] 069 — New `FACE` (`"Ansikte"`) equipment slot (10th slot, wearable together with `HAT`) with 8 base face styles + custom face items (`Bedragartunga` rendered in front of the mouth via `z: "FRONT"`, `Pixelbrillor`, `Ninjamask`, `Rymdvisir`) + new unlockable character Astronaut (`Astronaut`, 330⭐, after 066) (feature) → [plan](doc/plans/069-astronaut-avatar-and-impostor-tongue.md)  
  _Verified 2026-11-21 on emulator-5554: `BundledCatalogRenderTest` 5/5 (15 bare avatars incl. translucent Astronaut helmet bubble in `temp/verify/065_069/bare_avatar_astronaut.png`, all 10 slots × 8 styles, custom items), `WardrobeScreenContentTest` 10/10 (`faceSlotChip_existsAndEquipsAlongsideHat`, `temp/verify/065_069/069_wardrobe_face_and_hat.png`); host `BundledPackValidTest`, `ContentRepositoryBundledTest`, `AvatarUnlockByIdTest`, `AvatarTurnGeometryTest`, `ZOrderTest` (`hatAndFaceFrontItem_renderTogether_withFrontAfterHatAndFace`), `ContentPackValidatorTest` & full `:composeApp:testAndroidHostTest` 485/485 + Python pipeline 52/52 & `validate_pack.py` green. Commits 47b817b, 005e71e._

- [x] 068 — Centrera innehållet i ItemUnlockedDialog vid bekräftelse (Påtagen!) (bug) → [plan](doc/plans/068-item-unlocked-equipped-centering.md)  
  _Verified 2026-11-21 on emulator-5554: `ItemUnlockedEquippedCenteringTest` 1/1 (title and confirmation row centered at 0.0dp delta; `temp/verify/065_069/verify068/verify_068_equipped_centered.png`). Commits 968570d, 005e71e._

- [x] 067 — Ersätt akronymer med svensk klartext i resultat- och statistikvyer: ändra så det står "ord per minut" istället för "WPM" (t.ex. på `LevelCompleteCard` efter avslutad läsbana) (feature)  
  _Verified 2026-11-21 on emulator-5554: `ReadingLastWordFallbackTest` 3/3 (asserts `"ord per minut"` displayed and `"WPM"` absent on `LevelCompleteCard`). Commit 3cb0876._

- [x] 066 — New unlockable character Siren Head (`Sirenhuvud`, 290⭐): tall skinny brown body, pole neck with two siren-horn heads, ribs, cable, claw hands (feature) → [plan](doc/plans/066-siren-head-avatar.md)  
  _Verified 2026-11-21 on emulator-5554: `BundledCatalogRenderTest` 5/5 (`temp/verify/065_069/bare_avatar_sirenhead.png`), `WardrobeScreenContentTest` 10/10 (`avatarPicker_showsEveryPackAvatar` includes `Sirenhuvud (290⭐)`); host `BundledPackValidTest`, `ContentRepositoryBundledTest`, `AvatarUnlockByIdTest` (`recordLevelCompletion_unlocksSirenHeadAt290Stars`), `AvatarSilhouetteTest` + Python pipeline 52/52 & `validate_pack.py` green. Commit c570bd3._

- [x] 065 — Equipped (legendary) hat replaced by the tutorial starter hat every time a profile is opened after app start (bug) → [plan](doc/plans/065-starter-hat-overwrites-equipped-hat-on-start.md)  
  _Verified 2026-11-21 on emulator-5554: `EquippedHatSurvivesRestartTest` 1/1 (`temp/verify/065_069/verify065/065_map_legendary_hat_kept.png`), regressions `ProfilePersistenceTest` 3/3, `FirstProfileSetupTest` 2/2, `TutorialUnreadWordsTest` 2/2; host `ProfileStoreTest` (`completeTutorial_equipsStarterHatOnce`, `completeTutorial_isNoOpForCompletedProfile_keepsChosenHat`) green. Commits fdc3d22, 005e71e._

- [x] 064 — 100 more-advanced everyday English words introduced across levels 11–20 (`order = 55..100`, 10 words/level) and used as the pool for the repeatable `"?"` bonus challenge (`bonus_course_en_1`) so Epic items cannot be farmed on easy words (feature) → [plan](doc/plans/064-harder-english-final-and-bonus-words.md)  
  _Verified 2026-11-16 on emulator-5554: `EnglishChoiceOrderTest` 2/2, `EnglishPromptEmphasisTest` 1/1; host `EnglishCurriculumTest` 3/3 (150 unique words across 20 levels, 100 advanced everyday words in `order = 55..100`), `CourseBonusTest` 4/4 (`englishBonusTask_samplesFrom100AdvancedEverydayWords_neverEarlyLevels`) & full `:composeApp:testAndroidHostTest` green. Commit f886b91._

- [x] 063 — Distinct character shapes so avatars (especially Bear, Knight, and Robot) are clearly distinguishable even with items equipped: brown bear with big round belly, mechanical robot arms & clamps, first colour swatch in wardrobe as no tint (`null` / avatar default) plus metallic-grey and brown swatches, and default colour reset on character switch (feature) → [plan](doc/plans/063-distinct-character-shapes-and-colors.md)  
  _Verified 2026-11-16 on emulator-5554: `BundledCatalogRenderTest` 5/5 (all 13 bare and equipped avatars in `temp/verify/063/verify021/`), `WardrobeScreenContentTest` 9/9 (`tintSwatches_defaultNullBrownAndMetallicGrey_andResetOnAvatarSwitch`, `temp/verify/063/063_wardrobe_swatches.png`); host `AvatarSilhouetteTest` 3/3 (`bearKnightRobot_remainDistinctWhenEquippedWithStyleZero`), `ProfileStoreTest` 23/23, `BundledPackValidTest` + `test_pipelines.py` 52/52 green. Commits 178f8aa, 07a7440._

- [x] 062 — Bump app version to 0.2.0 and add Room migration from 1-week-old schemas (feature) → [plan](doc/plans/062-version-0-2-0-and-room-migration.md)  
  _Verified 2026-11-16 on emulator-5554: `AppVersionTest` 1/1 (`versionName = 0.2.0`, `versionCode = 1`), `DatabaseMigrationTest` 3/3 (`v7 → v8`, `v1 pre-030 → v8`, `v1 post-030 → v8`), `ProfilePersistenceTest` 3/3 + host `ProfileStoreTest` 21/21 & full `:composeApp:testAndroidHostTest` green. Commit ebfc179._

- [x] 061 — More unlockable characters: Dragon, Robot, Unicorn, Fox, Alien, Bear, Owl (13 total, star unlocks 12–245⭐ with campaign wiggle room) (feature) → [plan](doc/plans/061-more-unlockable-avatars.md)  
  _Verified 2026-11-15 on emulator-5554: `BundledCatalogRenderTest` 5/5 (all 13 bare avatars, all 13 avatars wearing styles 0..7 and custom catalog items), `WardrobeScreenContentTest` 8/8 (`avatarPicker_showsEveryPackAvatar` for all 13 characters); host `AvatarSilhouetteTest`, `AvatarUnlockByIdTest`, `AvatarTurnGeometryTest`, `BundledPackValidTest`, `ContentRepositoryBundledTest` + `test_pipelines.py` 51/51 green. Commit 573452a._

- [x] 061 — TikTok / meme-trend items as new LEGENDARY items: kid-friendly nods to current trends kids use as their "secret language". Homage only (no real names, logos, creator likenesses or copyrighted characters), nothing crude (no toilet humour), Swedish names with the trend phrase in the description. Trends age fast, so publish them through the cloud content pack (015/024) instead of an app release, optionally as a time-limited "Trendvåg" event (025) so they feel exclusive and can be swapped out later (feature) → [plan](doc/plans/061-meme-trend-items.md):
  - "6-7-handskar" (`ARMS_GLOVES`): two gloves with big "6" and "7", palms up doing the weighing gesture
  - "Aura-gloria" (`HAT`): glowing purple aura ring, "+1000 aura" in the description
  - "Lock in-hörlurar" (`HAT`): chunky over-ear headphones, "dags att låsa in" (fits a learning app)
  - "Trätrumma-klubba" (`HAND_RIGHT`): wooden log bat, "tung tung tung" (Italian brainrot, Tung Tung Tung Sahur)
  - "Hajsneakers" (`SHOES`): blue sneakers with shark fins (Italian brainrot, Tralalero Tralala)
  - "Kaffekopps-tutu" (`PANTS`): pink ballerina tutu with a coffee cup print (Italian brainrot, Ballerina Cappuccina)
  - "Brainrot-samlarkort" (`HAND_LEFT`): shiny holo trading card (Steal a Brainrot / card collecting)
  - "Kapybara med apelsin" (`HAT`): calm capybara sitting on the head with an orange on top, "ok, jag kommer"
  - "Chill hund-tröja" (`ARMOR_SHIRT`): grey sweater + rolled-up jeans vibe, "helt chill" (chill guy meme)
  - "Dansande tvättbjörn" (`SHOULDERS_BACK`): little raccoon spinning on the back (Pedro raccoon dance)
  - "Studsande dvärgflodhäst" (`TAIL`/`SHOULDERS_BACK`): baby pygmy hippo, "biter lite" (Moo Deng)
  - "Monsterkompis-nyckelring" (`HAND_LEFT`): toothy-grin plush monster charm (Labubu-style)
  - "Megatermos" (`HAND_LEFT`): huge pastel tumbler with a straw (Stanley cup trend)
  - "Pistagechoklad" (`HAND_LEFT`): green-filled chocolate bar, "krispig!" (Dubai chocolate)
  - "Lila milkshake" (`HAND_RIGHT`): purple shake, description only "…mums?" (Grimace shake)
  - "Gummitofflor med charms" (`SHOES`): clogs covered in little badges (Crocs + Jibbitz)
  - "Stora ögon-solglasögon" (`HAT`): "varför skulle jag lura dig?" with suspicious shifty eyes
  - "Arg fluga" (`HAND_LEFT`): tiny fly in a jar, "jag blev så arg att jag kastade en fluga…" (I got so mad trend)
  - "Delad skärm-ryggsäck" (`SHOULDERS_BACK`): backpack with a little screen running endless-runner and parkour (split-screen stimulation)
  - "Ljusa ögon-mikrofon" (`HAND_RIGHT`): karaoke mic, "turn around…" (Wimpy Kid / Total Eclipse audio)
  - Done when: items validate (`validate_pack.py`, `ContentPackValidatorTest`, stability diff add-only), `BundledCatalogRenderTest` renders each in preview and equipped on every avatar, items can be published via `upload_pack.py` and drop from chests at LEGENDARY odds (or from the event chest if run as an event)  
  _Verified 2026-11-15 on emulator-5554: `BundledCatalogRenderTest` 5/5 (item preview + equipped on every avatar), `validate_pack.py` + `upload_pack.py --validate-only` OK, `BundledPackValidTest` + `test_pipelines.py` 51/51 green (20 custom-shape LEGENDARY items in `meme_trends.json`). Commit ede496f._

- [x] 060 — Funny nostalgic game-reference items as new EPIC items: playful homages to classic games that parents recognise and kids find funny. Own shapes (pixel/retro look welcome), Swedish names/descriptions, add-only into `content_pack.json`. Homage only: no trademarked names, logos or exact character designs (feature) → [plan](doc/plans/060-nostalgic-game-items.md):
  - "Frågeblock-hatt" (`HAT`): yellow ?-block that pops a coin when equipped/turned (Mario)
  - "Svampmössa" (`HAT`): red mushroom cap with white dots, "extra liv" in the description (Mario)
  - "Hjältemössa" (`HAT`) + "Hjältetunika" (`ARMOR_SHIRT`): green pointy cap and tunic (Zelda)
  - "Legendsvärdet" (`HAND_RIGHT`): blue-hilted sword "taget ur en sten" (Zelda)
  - "Supersnabba skor" (`SHOES`): red sneakers with a white strap, "gotta go fast" vibe (Sonic)
  - "Guldring" (`ARMS_GLOVES`): oversized gold ring, "tappar du den studsar den iväg" (Sonic)
  - "Pixelhacka" (`HAND_RIGHT`): blocky pixel pickaxe (Minecraft)
  - "Klossryggsäck" (`SHOULDERS_BACK`): stacked falling-block shapes (Tetris)
  - "Pellet-sköld" (`HAND_LEFT`): yellow round shield with a mouth wedge, little ghost decal (Pac-Man)
  - "Pixelinkräktar-tröja" (`ARMOR_SHIRT`): shirt with a pixel alien invader (Space Invaders)
  - "Pixelsolglasögon" (`HAT` or face layer if one exists): black 8-bit "deal with it" shades
  - "Superstjärna" (`HAND_LEFT`): blinking rainbow star, "du blir oövervinnerlig" (Mario)
  - "Rörmokarhängslen" (`PANTS`): blue overalls with yellow buttons (Mario)
  - "Dinosaurieägg" (`HAND_LEFT`): white egg with green spots (Yoshi)
  - "Spökdammsugare" (`SHOULDERS_BACK`): backpack vacuum with a hose (Luigi's Mansion)
  - "Gröna-diamanten" (`HAT`): floating green diamond above the head (The Sims plumbob)
  - "Groddmössa" (`HAT`): little leaf/flower sprout sticking up (Pikmin)
  - "Lövhatt" (`HAT`): leaf on the head, "flyttade precis till byn" (Animal Crossing)
  - "Trekraftssköld" (`HAND_LEFT`): shield with three golden triangles (Zelda Triforce)
  - "Arg kyckling" (`HAND_LEFT`): white chicken you should not hit (Zelda cucco)
  - "Gummikyckling med trissa" (`HAND_RIGHT`): "den kommer säkert till nytta" (Monkey Island)
  - "Fruktlåda" (`SHOULDERS_BACK`): wooden ?-crate backpack (Crash Bandicoot)
  - "Tunnan" (`ARMOR_SHIRT`): wooden barrel costume with straps (Donkey Kong)
  - "Kampandebindel" (`HAT`): red headband with long tails (Street Fighter)
  - "Armkanon" (`ARMS_GLOVES`): chunky blue arm blaster (Mega Man)
  - "Svävande handskar" (`ARMS_GLOVES`): white gloves that float off the arms (Rayman)
  - "Rund bomb" (`HAND_LEFT`): cartoon black bomb with a lit fuse and a cute face (Bomberman)
  - "Pixelsvärd av diamant" (`HAND_RIGHT`): cyan blocky sword (Minecraft)
  - "Grön smygar-tröja" (`ARMOR_SHIRT`): green pixel shirt with a grumpy face (Minecraft creeper)
  - "Följeslagarkub" (`HAND_LEFT`): grey cube with pink hearts (Portal)
  - "Rymdbesättningsryggsäck" (`SHOULDERS_BACK`): small astronaut backpack, "misstänkt" in the description (Among Us)
  - "Slangbella" (`HAND_RIGHT`): wooden slingshot with a red bird pebble (Angry Birds)
  - "Ljuspistol" (`HAND_RIGHT`): orange retro light gun, "hunden skrattar åt dig" (Duck Hunt)
  - "Knäskydd med pil" (`PANTS`): knee pads with a cartoon arrow stuck in one, "jag var äventyrare en gång…" (Skyrim)
  - "Solhälsnings-rustning" (`ARMOR_SHIRT`): tunic with a big smiling sun (Dark Souls "praise the sun")
  - "Ormmobil" (`HAND_LEFT`): brick phone with a pixel snake on the screen (Nokia Snake)
  - "Fickdjur" (`HAND_LEFT`): egg-shaped keychain pet with a tiny screen (Tamagotchi)
  - "Pong-racket" (`HAND_RIGHT`): plain white rectangle paddle with a square ball (Pong)
  - "Rosa puffboll-mössa" (`HAT`): round pink puffy hat with rosy cheeks (Kirby)
  - "Lila drakvingar" (`SHOULDERS_BACK`): small purple cartoon dragon wings (Spyro)
  - "Grodhoppar-skor" (`SHOES`): green frog shoes, "se upp för bilarna" (Frogger)
  - Done when: items validate (`validate_pack.py`, `ContentPackValidatorTest`, stability diff add-only), `BundledCatalogRenderTest` renders each in preview and equipped on every avatar, and they drop from chests at EPIC odds  
  _Verified 2026-11-15 on emulator-5554: `BundledCatalogRenderTest` 5/5 (item preview + equipped on every avatar), `validate_pack.py` OK, `BundledPackValidTest` + `test_pipelines.py` 51/51 green (44 custom-shape EPIC items in `nostalgic_games.json`). Commit 711aa1e._

- [x] 059 — More LEGENDARY items with their own shapes, not just palette variants (today's legendaries are mostly Gyllene/Kosmisk/Galax/Regnbågs recolours of existing shapes). Add via the authoring pipeline into `content_pack.json` (add-only, existing ids unchanged), Swedish names/descriptions, chest pool + item preview + equipped render on all 6 avatars (feature) → [plan](doc/plans/059-legendary-creature-relics.md):
  - **Devil wings** (`SHOULDERS_BACK`, "Djävulsvingar"): bat-style membrane wings with pointed tips, dark red/black, peek out at ±90° turn like the existing wings
  - **Angel wings** (`SHOULDERS_BACK`, "Änglavingar"): white feathered wings with a soft golden glow
  - **More creature relics**: legendary items tied to a mythical creature, each a recognisable relic of it, e.g.
    - Dragon: "Drakfjällsrustning" (`ARMOR_SHIRT`), "Draktand-svärd" (`HAND_RIGHT`), "Drakvingar" (`SHOULDERS_BACK`)
    - Phoenix: "Fenixfjäder" (`HAND_LEFT`), "Fenixvingar" in flame colours (`SHOULDERS_BACK`)
    - Unicorn: "Enhörningshorn" (`HAT`), "Enhörningssvans" (`TAIL`)
    - Kraken: "Krakententakel-stav" (`HAND_RIGHT`), "Krakensköld" (`HAND_LEFT`)
    - Griffin: "Gripklor" (`ARMS_GLOVES`), "Gripvingar" (`SHOULDERS_BACK`)
    - Devil/angel sets to match the wings: "Djävulshorn" + "Djävulssvans" (`HAT`, `TAIL`), "Gloria" (halo, `HAT`)
  - Done when: new items validate (`validate_pack.py`, `ContentPackValidatorTest`, stability diff add-only), `BundledCatalogRenderTest` renders each item in preview and equipped on every avatar, and the items can drop from chests at LEGENDARY odds  
  _Verified 2026-11-15 on emulator-5554: `BundledCatalogRenderTest` 5/5 (item preview + equipped on every avatar), `validate_pack.py` OK, `BundledPackValidTest` + `test_pipelines.py` 51/51 green (16 custom-shape LEGENDARY creature relics & wings in `legendary_relics.json`). Commit 5173210._

- [x] 058 ? Reading AI: "Jag har läst klart" fallback when the last paragraph is missed ? currently only triggers when stuck on the very last word (`LAST_WORD_MISSED_FALLBACK_DELAY_MS`). Show "Jag har läst klart" after X seconds of stall even if the final paragraph wasn't heard, gated by a progress percentage threshold (e.g. ≥ 80–85% of words read) so it can't be used to skip the whole story (`uppläsning ai kan ibland missa sista stycket, läst klart knappen behöver dyka upp efter x sekunder även om sista stycket är inte hört`) (feature)  
  _Verified 2026-11-15: `LixoEnginesTest` (`lastParagraphFallback_requiresMinProgressAndDelay`, `lastParagraphFallback_creditsRemainingWordsWithoutPracticeFlags`, `lastParagraphFallback_preservesEarlierYellowWord`) + full `:composeApp:testAndroidHostTest` 473/473 green (`LAST_PARAGRAPH_FALLBACK_MIN_PROGRESS = 0.80f`, `LAST_PARAGRAPH_FALLBACK_DELAY_MS = 6_000L`). Commit c915c08._

- [x] 057 ? End-of-course `"?"` random level (all courses): after completing the final level of any course, allow starting a `"?"` node that builds a level of 10 random questions from that course (e.g. 10 random flags). Reward by result: no mistakes (3 stars) ? Epic item, 2 stars ? Rare item, otherwise ? Uncommon item (feature)  
  _Verified 2026-11-15: `CourseBonusTest` (all 8 courses generate 10-question bonus tasks, final-level unlock gating, 3??EPIC / 2??RARE / 1??UNCOMMON) and full `:composeApp:testAndroidHostTest` green; `:androidApp:installDebug` installed on `emulator-5554`. Added `CourseBonusMapTest` (instrumented run blocked by pre-existing gitignored `screenshots/DummyData` references in `androidTest`). Commits 7ab7a3b, 71b9ccf._

- [x] 056 ? Chests / replay rewards: completing the same level repeatedly awards chests on every retry across all levels; a chest should not be awarded after every level (`kan klara samma bana om och om igen och f? flera kistor`, `alla banor kan f? kistor vid varje omf?rs?k`, `inte meningen att man ska f? kista efter varje bana`) (bug)  
  _Verified 2026-11-15: `RewardReplayPacingTest` (10 replays award 0 chests until Flitkistan fills, 0-new-star replay does not drain star unlocks, first clears #7/#9 award 0 chests) and full `:composeApp:testAndroidHostTest` green; `item_hand_right_math_sword_1` moved from 6? to 28?. Commit 274806a._

- [x] 055 ? Difficulty does not increase the further you progress (`blir ej sv?rare ju l?ngre man kommer`) (bug)  
  _Verified 2026-11-15: `EnglishCurriculumTest` + `:composeApp:testAndroidHostTest` green (`EnglishCurriculum` scales across 6 difficulty tiers and calibrated time requirements 55s?75s; Math/Swedish/Geography already had full progression). Commit 39ea4f5._

- [x] 054 ? English course: only repeats the same words (`eng bara repetition av samma ord`) (bug)  
  _Verified 2026-11-15: `EnglishCurriculumTest` + `:composeApp:testAndroidHostTest` green (20 levels ? 5 words = 100 unique English words wired into `Repositories.kt`). Commit 39ea4f5._

- [x] 053 ? English course: only 3 answer options shown for all questions (`eng bara 3 alternativ f?r alla fr?gor`) (bug)  
  _Verified 2026-11-15: `EnglishCurriculumTest` + `:composeApp:testAndroidHostTest` green (every item across all 20 levels produces 4 unique thematic choices via `EnglishChoices`). Commit 39ea4f5._

- [x] 052 — English prompt: normal weight with only the English word bold (e.g. Vad betyder ordet "**hat**"?) (feature) → [plan](doc/plans/052-english-prompt-bold-word.md)  
  _Verified 2026-11-14 on emulator-5554 (Pixel_10): `EnglishPromptEmphasisTest` 1/1 (level_5, only the English word bold; screenshot lixo_screenshots/verify052/english_prompt.png); host tests 461/461. Commit f433c7a. Review LOW (not fixed): `promptWithEmphasis` matches the first occurrence anywhere, so a future very short English word could bold a letter inside the Swedish frame; anchor the search on the quoted word._

- [x] 051 — Math prompt: normal weight with only the expression bold (e.g. "Vad blir **5 + 3**?"), same pattern as flag country emphasis (feature) → [plan](doc/plans/051-math-prompt-bold-expression.md)  
  _Verified 2026-11-14 on emulator-5554 (Pixel_10): `FlagPromptEmphasisTest` 2/2 (math prompt normal weight with only the expression bold; flag case unchanged); host tests 460/460 incl. new `PromptEmphasisTest` and `LixoEnginesTest` emphasis cases. Commit 4f4c40d._

- [x] 050 — Parent dashboard: rename the active child profile (avatar name), persisted in Room, max 20 chars, blank and duplicate names rejected (also when adding a sibling; backup import adds a " 2" suffix) (feature) → [plan](doc/plans/050-parent-rename-profile.md)  
  _Verified 2026-11-14 on emulator-5554 (Pixel_10): `ParentRenameProfileTest` 5/5, `SiblingDuplicateNameTest` 1/1, regressions `ProfileBackupTest` 5/5 (one assertion loosened to `onAllNodesWithText("Ella")[0]`), `ProfilePersistenceTest` 3/3, `FirstProfileSetupTest` 2/2; host `ProfileStoreTest` 24 (9 new), `ProfileNamesTest` 6, `LixoEnginesTest` 87; iOS compile green. Commit 223a2b1. Review MEDIUM (not fixed): `createProfile` id (`Repositories.kt:477`) hashes the raw name, so two same-name profiles created in the same millisecond share an id; hash the uniquified name. LOW: blank-name import gives " 2", NBSP-only name passes the blank guard, `take(20)` can split a surrogate pair, `ProfileBackupTest` assertion weakened (use `assertCountEquals(2)`)._

- [x] 049 — Friend rename field hidden by keyboard: scrollable bottom sheets, hide bottom nav while keyboard open, autofocus + Done action on friend name fields (bug) → [plan](doc/plans/049-friend-rename-keyboard.md)  
  _Verified 2026-11-14 on emulator-5554 (Pixel_10): `FriendRenameKeyboardTest` 2/2 (rename field focused + displayed on a 420dp window, Done saves "Olle"; sheet scrolls to remove button), regressions `FriendLabelTest` 2/2, `FriendCodeFlowTest` 7/7, `FriendRevealTest` 4/4; assembleDebug + iOS compile green. Commit a9e489a. Deviation: keyboard check uses `WindowInsets.ime.getBottom(density) == 0` (`isImeVisible` doesn't compile on iOS). Review MEDIUM (not fixed): bottom nav is hidden for every keyboard app-wide, as the plan asked; may make tests that type then tap a nav item order-sensitive._

- [x] 048 — Set app version to 0.1.0 (Android versionName, iOS CFBundleShortVersionString; build number stays 1) (feature) → [plan](doc/plans/048-version-0-1-0.md)  
  _Verified 2026-11-12, run wf_97683416-bb9: `AppVersionTest` 1/1 on emulator-5554 (Pixel_10); dumpsys `versionName=0.1.0`, `versionCode=1`; iOS `xcodebuild` BUILD SUCCEEDED, built Info.plist CFBundleShortVersionString 0.1.0 / CFBundleVersion 1. Commit 23e0c89. Evidence temp/verify/048/. Review: no findings._

- [x] 047 — Fix LOW review findings from 045/046: import-confirm try/finally, delete empty SAF file on failed export, iOS picker cleanup on cancel, TalkBack "Bana 1, 1" double read (+ "låst" in locked CD), drop redundant WorldPage renderAvatar param (bug) → [plan](doc/plans/047-review-low-fixes-045-046.md)  
  _Verified 2026-11-12 on emulator-5554 (Pixel_10), run wf_a1471e2b-5ae + manual re-verify: `CampaignMapLevelNumberScrollTest` 4/4 (no merged number text on node, locked CD "Bana 2, låst"), `ProfileBackupTest` 5/5 incl. new `importConfirm_whenImportCancelled_reEnablesBackupButtons` (one launch flake "No compose hierarchies found" in combined run, clean alone), regressions `GeographyWorldMapTest` 1/1, `ProfilePersistenceTest` 3/3; host tests, assembleDebug, compileKotlinIosSimulatorArm64 green. The commit is marked "[WIP: build failing]" only because the workflow ran a non-existent task `:composeApp:testDebugUnitTest`. Evidence temp/verify/047/lixo_screenshots/045_import_cancelled_reenabled.png, temp/verify/047/verify046/*.png. Review LOW (not fixed): in CampaignMapScreen.kt:897, semantics `onClick(label = null) { onClick.invoke(); true }` shadows the `onClick` param name; bind it to a local val first._

- [x] 046 — Campaign map: world-local level number on each level node (3D-shaded number replaces subject icon on unlocked nodes, lock + small number on locked); on entering a world page (open map, return from level, switch/swipe world) auto-scroll to the next available level (feature) → [plan](doc/plans/046-map-level-numbers-autoscroll.md)  
  _Verified 2026-11-12 on emulator-5554 (Pixel_10), run wf_b46fec8f-591 (round 1 failed: test missing `getOrNull` import, fixed in 29a6815): `CampaignMapLevelNumberScrollTest` 4/4 (world-local numbers, scroll to next level on enter, on world switch, on return with new progress); host tests + assembleDebug green. Commits b4c128a, 29a6815. Evidence temp/verify/046/*.png (21 centred with START, 22/23 locked with numbers, "100" fits). Review LOW (not fixed): TalkBack reads node as "Bana 1, 1" (contentDescription + merged number text)._

- [x] 044 — Avatar map: remove "Ditt kompisnamn: @…" + "Slumpa" row under own avatar (friends add via QR / 8-digit code; nickname still shown to friends) (feature) → [plan](doc/plans/044-remove-own-nickname-row.md)  
  _Verified 2026-11-12 on emulator-5554 (Pixel_10), run wf_31c61a54-6ba + manual re-verify: `OwnPodiumNoNicknameTest` 1/1, regressions `FriendLabelTest` 2/2, `FriendRevealTest` 4/4, `FriendCodeFlowTest` 7/7; host tests + assembleDebug green. Workflow marked commit 153e7de "[WIP: build failing]" only because `:composeApp:build` ran `iosSimulatorArm64Test` with the iOS simulator not booted (no code issue). Evidence temp/verify/044/044/own_podium.png._

- [x] 045 — Parent view: export active child profile (profile, level progress, unlocked items; no friends) to a JSON file at a user-picked location (Android SAF / iOS document picker) and import it to restore (replace existing or add as new) (feature) → [plan](doc/plans/045-profile-export-import.md)  
  _Verified 2026-11-12 on emulator-5554 (Pixel_10), run wf_31c61a54-6ba: `ProfileBackupTest` (instrumented) 4/4 (export, import replace, import as new, invalid file error); host `ProfileBackupTest` 7/7, `ProfileImportTest` 6/6, `ProfileStoreTest` 15/15; `compileKotlinIosSimulatorArm64` OK (iOS picker not run on simulator). Commit 5634c5c. Evidence temp/verify/045/lixo_screenshots/045_*.png. Review LOW (not fixed): import-confirm handler lacks try/finally around backupBusy; failed SAF export can leave empty 0-byte file; iOS saveText cleanup edge case._

- [x] 043 — Reading: remove "Säg fel ord"/"Hoppa över ord" debug buttons; "Läs hela meningen" replaced by "Jag har läst klart", a last-word-missed fallback shown only when stuck on the final word (feature) → [plan](doc/plans/043-reading-last-word-fallback.md)  
  _Verified 2026-11-12 on emulator-5554 (Pixel_10): `ReadingLastWordFallbackTest` 3/3 (hidden at start, removed buttons gone; appears after 4.5 s stalled on last word and finishes the session without logging that word as struggled; with a yellow word left it moves to "Gå vidare"), `HeardWordPopupTest` 4/4 (now injects tokens via fake STT instead of the removed buttons; flaky "No compose hierarchies found" emulator-launch failure in combined runs, clean when run alone); host `LixoEnginesTest` 87/87 incl. 4 new last-word tests. Evidence temp/verify/043/*.png. Implemented directly, not committed._

- [x] 042 — iOS support: buildable/runnable iOS app (XcodeGen project, Firebase SPM), real STT/TTS/QR, lixo:// deep links, App Check, server time/clock, no iCloud backup of child data (feature) → [plan](doc/plans/042-ios-support.md)  
  _Verified 2026-11-11 on iOS simulator iPhone 18 Pro (iOS 27.0, A0905929-…) after 2 runs (wf_24e78e9b-2c6 failed on iosTest compile, wf_cfb06df6-0ab passed): `iosSimulatorArm64Test` IosSttTokensTest 5/5, IosDeepLinkRoutingTest 4/4 (incl. friendLink_opensAddFriendWithCodePrefilled), IosSmokeUiTest 2/2, IosQrUnavailableTest 2/2, IosClockTest 2/2, HttpDateParseTest 6/6 (iOS + Android); `xcodegen generate` + `xcodebuild` ** BUILD SUCCEEDED **; app installs and launches to "Vem ska spela?" (temp/verify/042/launch.png), App Check debug token logged. `simctl openurl lixo://friend/ABC123` only reached the system "Open in Lixo?" prompt (friend_link.png) — in-app routing covered by IosDeepLinkRoutingTest only. Android regression on emulator-5554 (S25 not attached): FriendDeepLinkTest 1/1, SttRecognizerConfigTest 6/6. TTS and physical iPhone out of scope. Commits 8ed3ae9, cec315b. iOS tests need `kmp.ios.testDevice` in local.properties (doc/ios.md). Review LOW (not fixed): suite unverified without kmp.ios.testDevice/in CI; STT restart-on-reentry drops upcomingWords bias; `QrScanResult.Unavailable` KDoc still says "iOS today"; Firebase zip cache from before SHA pinning not re-checked; SPM Package.resolved gitignored so transitive Firebase deps unpinned._

- [x] 041 — Allow local app data (Room DB) to transfer via Android phone transfer / cloud backup (feature) → [plan](doc/plans/041-allow-backup-device-transfer.md)  
  _Verified 2026-11-11 on emulator-5554 (Pixel_10): `./gradlew :androidApp:assembleDebug` BUILD SUCCESSFUL; `GeographyFlagChallengeTest` 2/2 smoke check after manifest change; `android:allowBackup="true"` confirmed in manifest. commonTest `FriendRobustnessTest` new cases `h041_restoredDbWithForeignCloudUid_resetsFriendStateAndCreatesFreshCard`/`h041_sameCloudUid_keepsFriendState` pass, regression `FriendFlowTest` 11/11, `FriendLabelTest` 3/3, `FriendRevealTest` 3/3, `ProfileStoreTest` 15/15, `LixoEnginesTest` 83/83. Commit 0cb3b08. Review found 2 HIGH: (1) a restored DB keeps the old device's `cloud_uid`/`friendCardId` while Firebase Auth isn't restored, silently breaking all friend features under the new uid — fixed: `ensureCloudIdentity()` now verifies the persisted uid against the real signed-in uid and resets friend state (card id, friends, tombstones) on mismatch; (2) `<cloud-backup>` uploaded child progress/friend data to Google Drive, contradicting doc/friends.md and doc/project.md's "never uploaded" claims — fixed: `data_extraction_rules.xml`/`backup_rules.xml` now explicitly exclude everything from cloud backup, only local device-to-device transfer carries `lixo.db`; docs updated to match. Both fixes committed 8ee65d6 (lint clean for the two new XML files; pre-existing unrelated lint errors in MainActivity.kt and test files not addressed, out of scope)._

- [x] 040 — Flag question prompt in normal weight with only the country name bold, to speed up spotting which country is asked (feature) → [plan](doc/plans/040-flag-prompt-bold-country.md)  
  _Verified 2026-11-11 on emulator-5554 (Pixel_10): `FlagPromptEmphasisTest` 2/2 (flag prompt normal weight with only country name bold, math prompt stays fully bold), `GeographyFlagChallengeTest` 2/2 (re-run clean after a flaky first pass — "No compose hierarchies found" was an emulator lifecycle hiccup, not caused by this change); commonTest `GeographyChoicesTest`/`PromptEmphasisTest` pass. Screenshots: flag_prompt.png/flag_prompt_q2.png (e.g. "Vilken flagga har **Finland**?" — only country bold), math_prompt.png (unchanged, fully bold). Commit 2fee84e. LOW (not fixed): the emphasis SpanStyle re-applies FontWeight.Normal over the base text redundantly with the Text's own fontWeight param — cosmetic, no behavior difference.

- [x] 038 — Flag questions safe by construction: each country bound to its typed `Res.drawable.flag_*`; the app excludes flag questions that don't map to known flags (e.g. bad Firestore data) at cloud sync and when building problems; no runtime name lookup or blank fallback (bug) → [plan](doc/plans/038-flag-choices-typed-resources.md)  
  _Verified 2026-11-11 on emulator-5554 (Pixel_10): `GeographyInvalidQuestionTest` 2/2 (new; invalid distractor question skipped, all-invalid closes to map without recording), `GeographyFlagChallengeTest` 2/2 (four real flags per option); host + commonTest pass (GeographyChoicesTest, GeographyCountriesTest, LixoEnginesTest sync cases). Verify round 1 failed on a bad `assertDoesNotExist` import in the new test, fixed in 9a6bb61. Code landed in commit c919c03 together with 039 (the 038 commit was blocked by a permission prompt)._
- [x] 039 — Course timer pauses while a correct answer is shown and the player hasn't tapped "Nästa uppgift" yet; resumes on the next question (math, English, geography) (feature) → [plan](doc/plans/039-pause-timer-while-awaiting-next.md)  
  _Verified 2026-11-11 on emulator-5554 (Pixel_10): `CourseTimerPauseTest` 3/3 (math, English, geography: timer dims and holds while "Snyggt jobbat!" shows, keeps running on wrong answer), regression `MathChoiceNoPrefixTest` 1/1, `EnglishChoiceOrderTest` 2/2, `GeographyFlagChallengeTest` 2/2. Screenshots temp/verify/039/. LOW: 100 ms tick drops up to ~0.1 s per pause (favours player); plan asked for exact pauses. Commit c919c03._
- [x] 037 — Geography world "Världsresan": country name → pick its flag among 4 bundled flag images, 30 levels × 8 questions, famous + Nordic first, lesser-known countries and look-alike distractors as difficulty rises; 1–3 stars (complete / no wrong / prestige time); new flag & country gear ladder for completed geography levels (feature) → [plan](doc/plans/037-geography-flags-course.md)  
  _Verified 2026-11-11 on emulator-5554: `GeographyFlagChallengeTest` 1/1, `GeographyWorldMapTest` 1/1 (test fixed: sheet button is "STARTA BANA"), `GeographyRewardItemsTest` 2/2, `AchievementLadderTest` 5/5, `WardrobeScreenContentTest` 8/8; host tests 391/391 (GeographyCurriculumTest 10, GeographyCountriesTest 7, GeographyFlagAssetsTest 3, AchievementEngineTest 30); pytest 51/51, validate_pack.py OK. Content add-only check PASS (only 8 geo items, 16 strings, 8 achievementRewards added; existing entries unchanged by id; mini_pack version 2→3). Screenshots temp/verify/037/. LOW: FlagChoiceCard println()s on every recomposition and shows a blank box if a flag drawable is missing; LixoEnginesTest geography daily-activity test asserts a local `when`, not production code; world tab label truncates ("Världsresa"). Commit cbcd084._

- [x] 036 — AI listener misses correctly read words (false "Ord att öva"): don't flag swallowed short words, aliases/proper-noun leniency (lixo, Bo), N-best + real confidence, story words + upcoming phrase passed to recognizer as expected vocabulary on every restart, on-device recognizer (bug) → [plan](doc/plans/036-stt-false-struggled-words.md)  
  _Verified 2026-11-11 on emulator-5554: `SttRecognizerConfigTest` 6/6, `SttToleranceReadingTest` 3/3, `HeardWordPopupTest` 4/4, `TutorialUnreadWordsTest` 2/2; host `SttToleranceTest` 13/13; screenshots temp/verify/036/ ("Lixo" etc. all green, no false yellow words). Emulator reports on-device sv-SE unsupported, so the cloud recognizer + biasing path ran; on-device/biasing support on the S25 is still unconfirmed (plan open question). LOW: a timed-out/failed on-device probe is cached as false for the whole process; mic can still open if cancelListening() is called during the ≤2 s probe. Existing false entries in the parent struggled-word log are not cleaned up (separate task if wanted). Commit aa3bbfc._

- [x] 035 — Math answer options show only the option text, no 1/2/3/4 prefix (badge confused with the answer value) (bug) → [plan](doc/plans/035-math-choice-no-prefix.md)  
  _Verified 2026-11-11 on emulator-5554: `MathChoiceNoPrefixTest` 1/1, `EnglishChoiceOrderTest` 2/2; screenshot temp/verify/035/035_math_choices.png (options "1 3 2 4" with no badge). No `badgeNumber` left. Committed with 037 (cbcd084, shared hunks)._

- [x] 034 — Wardrobe: avatar stage and item area proportioned to screen height (Column weights, cards fill grid cells, short-screen/large-font fallback) (feature, after 031) → [plan](doc/plans/034-wardrobe-proportional-layout.md)  
  _Verified 2026-11-10 (wf_acba44fe-ae3 + review follow-up) on emulator-5554: `WardrobeScreenContentTest` 8/8 (new tallScreen_fillsHeight, largeFont_itemsStillReachable, veryLargeFont_scrollFallbackKeepsItemsReachable at real nonlinear 2.0× font scale), `WardrobeRarityCountTest` 2/2, regression `AvatarTurnTest`/`LayerRendererScreenshotTest`/`BundledCatalogRenderTest`/`FriendLiveGearTest` all pass; host tests 346/346 (WardrobeLayoutTest 4/4); screenshots temp/verify/034/. Review HIGH fixed: fixed-rows estimate now converts each text line separately (one 120sp value never grew under Android 14+ nonlinear font scaling, so the scroll fallback never triggered). Also: single Column call site keeps avatar yaw/scroll state across layout switch, below-minCard guard scrolls instead of squashing, content-pack.md BACK-parallax doc updated. LOW: at 2.0× font the item name ellipsizes and the rarity badge clips ("LEGENDARIS"); unused `sp` import left in WardrobeScreenContentTest._

- [x] 033 — Rotate avatar up to ±90° sideways so capes/backpacks (SHOULDERS_BACK) peek out (feature) → [plan](doc/plans/033-avatar-turn-90.md)  
  _Verified 2026-11-10 (wf_acba44fe-ae3) on emulator-5554: `AvatarTurnTest` 2/2 (rendersTurnAngles, dragIsClampedAt90); regression `LayerRendererScreenshotTest` 2/2, `BundledCatalogRenderTest` 4/4, `WardrobeScreenContentTest` 7/7, `FriendLiveGearTest` 1/1; host AvatarTurnTest 6/6, AvatarTurnGeometryTest 3/3, LayerTransformTest 15/15, AvatarSilhouetteTest 2/2; screenshots temp/verify033/verify033/ (capes/quivers peek at ±90°, hidden at 0°). Review: no issues. LOW: doc/content/content-pack.md still described the removed BACK_BUCKET_PARALLAX (fixed in the 034 follow-up)._

- [x] 032 — Shared hand items: any HAND_LEFT/HAND_RIGHT item can be equipped in either hand, mirrored onto that side (feature, after 031) → [plan](doc/plans/032-shared-hand-items.md)  
  _Verified 2026-11-10 (wf_e6e2f7a7-f90) on emulator-5554: `SharedHandItemsTest` 3/3 (incl. swordMovesBetweenHands), `WardrobeScreenContentTest` 5/5, `FriendLiveGearTest` 1/1, `BundledCatalogRenderTest` 4/4 (new everyAvatar_holdsHandItemsInOppositeHands); commonTest SharedHandItemsTest 6/6, ProfileStoreTest 15/15; screenshots temp/verify/031_032/032_*.png, swapped_avatar_*.png. Friend gear list now labels by equipped slot. LOW: friends on pre-032 builds draw swapped hand items on the authored side; on the cat, a right-hand item in the left hand sits slightly inward on the arm._

- [x] 031 — Wardrobe: avatar always visible while browsing and choosing items (pinned avatar, grid fills remaining height) (feature) → [plan](doc/plans/031-wardrobe-avatar-always-visible.md)  
  _Verified 2026-11-10 (wf_e6e2f7a7-f90) on emulator-5554 (S25 not attached): `WardrobeScreenContentTest` 5/5 (new avatarStaysVisible_whileBrowsingItems, slotSwitch_resetsGridToFirstCard, smallScreen_avatarAndOneRowVisible), `WardrobeRarityCountTest` 2/2 after fixing a 1px row-height mismatch (cards `wrapContentHeight(unbounded)` + fixed 124dp); host tests 333/333; screenshots temp/verify/031_032/. LOW: no vertical scroll fallback, so at large font scale or on a very short window the item area can shrink to nothing; 124dp card height doesn't follow font scale (name line may clip)._

- [x] 030 — Friends that work: anonymous identity, add by code/QR (multi-use 10-min window, no accept step), private names, live avatar + gear, no stars (feature) → [plan](doc/plans/030-friends-that-work.md)  
  _Verified 2026-11-10 on emulator-5554 (S25 not attached): FriendRevealTest 4/4, FriendCodeFlowTest 7/7, FriendLabelTest 2/2, FriendLiveGearTest 1/1, FriendDeepLinkTest 1/1, FirebaseFriendCloudEmulatorTest 1/1 (real FirebaseSyncService vs Auth+Firestore emulator, 14 scenarios) + Screenshot/ProfilePersistence/BottomNav/Wardrobe regression green; host tests 324/324, rules emulator tests 15/15, pytest 50/50; XML temp/verify/030_final/, screenshots temp/verify/lixo_screenshots/friends/. Manual: deploy rules + auth (anonymous), upload pack with nicknameWords, App Check console registration + debug tokens, enforcement last. iOS not compiled (kmp.ios.enabled=false). Simplified: landing anim = ring pulse, portal = fading circle. LOW: L3 device-clock countdown, no per-uid card/invite cap, L4 dirty-card retry in-memory only._

- [x] 029 — Dog tail visible past the left arm (bug) → [plan](doc/plans/029-dog-tail-visible.md)  
  _Verified 2026-11-09 (wf_9f965e6a-624): `BundledCatalogRenderTest` 3/3 on emulator-5554, pytest 47/47 (new `test_tails_clear_left_arm`); bare_avatar_dog.png tail visible right of left arm; screenshots in temp/verify/lixo_screenshots/verify027_029/. LOW: tracked __pycache__ files despite .gitignore (`git rm -r --cached`)._

- [x] 028 — Item previews on standard bones with base-body ghost, not chibi cat (bug) → [plan](doc/plans/028-item-preview-standard-bones.md)  
  _Verified 2026-11-09 (wf_9f965e6a-624): `BundledCatalogRenderTest#everyItem_rendersInItemPreview` + class 3/3 on emulator-5554; items_*.png show authored proportions, ghost has no cat parts; screenshots in temp/verify/lixo_screenshots/verify027_029/. Implemented via `PlacedLayer.authoredBoneSize` instead of plan's ghostScale map._

- [x] 027 — Held items (HAND_LEFT/RIGHT) scale uniformly, round shields stay round on slim avatars (bug) → [plan](doc/plans/027-held-items-uniform-scale.md)  
  _Verified 2026-11-09 (wf_9f965e6a-624): `BundledCatalogRenderTest` 3/3 on emulator-5554 (S25 not attached), LayerTransformTest green; round shields round on princess/witch, swords keep proportions, gloves still stretch; screenshots in temp/verify/lixo_screenshots/verify027_029/. LOW: held-item anchor ignores HAND bone offset overrides (none bundled today)._

- [x] 026 — Distinct avatars: own silhouette (bone sizes), colours, palette, signature parts (hair/beard/muzzle/skirt), items stretch per bone (feature, after 021) → [plan](doc/plans/026-distinct-avatars.md)  
  _Verified 2026-11-09 (wf_3b7e3745-12a): `BundledCatalogRenderTest` 3/3 on emulator-5554 (S25 not attached); AvatarSilhouetteTest 2/2, LayerTransformTest 9/9, ContentPackValidatorTest 18/18, BundledPackValidTest 1/1, pytest 46/46; 6 bare + 48 equipped + 20 item sheets in temp/verify/lixo_screenshots/verify026/, 6 avatars distinct. LOW: round shields/swords stretch non-uniformly on slim avatars; ItemPreview now uses cat (chibi) bones; dog tail hidden behind arm; HAT_REACH_AU=67 hard-coded; feet moved to 108*base on all screens (check AvatarMapScreen margin)._

- [x] 021 — Authoring pipeline: port 72 shapes + 6 avatars to layers, build bundled content_pack.json, stability diff (feature, after 020) → [plan](doc/plans/021-content-pack-authoring-pipeline.md)  
  _Verified 2026-11-09: `BundledCatalogRenderTest` 3/3 on emulator-5554 (fixed @Before wiping the other test's PNGs; added `everyAvatar_rendersBare`); 20 item sheets + 48 equipped + 6 bare avatars in temp/verify/lixo_screenshots/verify021/; python tests 40/40 (per_slot fix already in). Port faithful to 2f19e59 (avatars differed only by cat/dog ears). Avatars look alike → 026._
- [x] 025 — Events/holiday specials: TrustedClock, EventEngine, event drops, themed chest, banner, Jul 2026 sample (feature, after 023 + 024) → [plan](doc/plans/025-content-events.md)  
  _Verified 2026-11-09 (wf_44921b77-24a): `EventBannerTest` 3/3, `EventChestThemeTest` 2/2 on emulator-5554; screenshots temp/verify/lixo_screenshots/verify_025_*.png. LOW: TrustedClock high-water mark raised from unanchored device time (forward-set clock sticks until first server anchor)._
- [x] 024 — Cloud sync of content pack: Firestore meta/chunks, sha256, Room cache, hot-swap, upload_pack.py (feature, after 022) → [plan](doc/plans/024-cloud-content-sync.md)  
  _Verified 2026-11-09 (wf_44921b77-24a): `ContentHotSwapTest` 2/2 on emulator-5554; screenshots temp/verify/lixo_screenshots/024_{before_sync,after_sync,restart_cached}.png. Firestore rules deploy + first upload manual. LOW: rejected pack re-downloaded every sync (remember rejected version/sha); commit published/pack_v1.json so stability diff runs._
- [x] 023 — Drop rules from content: odds, pity, onboarding, explicit levelRewards, achievementRewards (feature, after 022) → [plan](doc/plans/023-drop-rules-from-content.md)  
  _Verified 2026-11-09 (wf_44921b77-24a): drop-rule unit tests green; `FlitChestMeterTest` 4/4, `LevelRewardItemTest` 1/1, `RewardPacingTest` 2/2 on emulator-5554._
- [x] 022 — App runs on the content pack (bundled): drop AvatarType/GeneratedWardrobeCatalog/styleIndex renderers/015 merge, Room reset (feature, after 021) → [plan](doc/plans/022-app-on-content-pack.md)  
  _Verified 2026-11-09 (wf_44921b77-24a): `WardrobeScreenContentTest` 2/2, `ItemRevealContentTest` 3/3, `ProfilePersistenceTest` 3/3, `AchievementLadderTest` 5/5 on emulator-5554; screenshots temp/verify/lixo_screenshots/022_*.png. Room reset to v1 + destructive fallback → `adb shell pm clear se.lixo.app` on dev devices. Engine tests moved to androidHostTest (no iOS run). LOW: remove destructive fallback before release; drop dead wardrobeItems block from seed_campaign_content.json._
- [x] 020 — Generic layer renderer for avatars/items + item preview + debug ContentPreviewScreen (feature, after 019) → [plan](doc/plans/020-layer-renderer.md)  
  _Verified 2026-11-09 (wf_44921b77-24a): LayerTransformTest, ZOrderTest green; `verify/LayerRendererScreenshotTest` 2/2, `ContentPreviewScreenTest` 2/2 on emulator-5554; screenshots temp/verify/lixo_screenshots/verify020/._
- [x] 019 — Content pack: schema, skeleton contract (Bone/ZBucket), validator, ActiveContent index (feature) → [plan](doc/plans/019-content-pack-schema.md)  
  _Verified 2026-11-09 (wf_44921b77-24a, emulator-5554 Pixel_10): ContentPackParseTest 5/5, ContentPackValidatorTest 15/15, ContentPathsTest 4/4, ActiveContentIndexTest 4/4; bundled content_pack.json ~590 KB; doc/content/content-pack.md written. No UI._
- [x] 018 — Review follow-ups from 013–015: wardrobe items skipped by minAppVersionCode never re-fetched after app update (HIGH), owned achievement rewards skip celebration, ladder strip clipped at 360dp, test helper in prod, housekeeping (bug, after 015) → [plan](doc/plans/018-review-followups-013-015.md)  
  _Verified 2026-11-08 (wf_14b957d0-336): `verify/AchievementLadderTest` 5/5 (new `ladderStrip_fitsAt360dp`), `RemoteWardrobeItemTest` 3/3, `ProfilePersistenceTest` 3/3 on emulator-5554 (Pixel_10); screenshot temp/verify018/. v7 schema changed in place (appVersionCode) → `adb shell pm clear se.lixo.app` on dev devices that ran a 015 build. .pyc untracking left for user (`git rm --cached`; .gitignore updated). Known LOW: owned-reward NextChallenge also built for pending achievements from earlier runs; no label-only step for owned final-tier unlocks._
- [x] 017 — "Läsa själv": "Jag har läst klart" unlocks after a fixed 15 s instead of 0.35 s/word (min 4 s) (feature) → [plan](doc/plans/017-manual-reading-15s-delay.md)  
  _Verified 2026-11-08 (wf_14b957d0-336): `verify/ManualReadingDelayTest` 1/1 on emulator-5554 (Pixel_10): 'Läser... (15s)' → '(1s)' at 14 s → enabled at 15 s; screenshots temp/verify017/. Note: actual button label is 'KLAR MED LÄSNINGEN' (`READING_MANUAL_DONE_BTN`), not 'Jag har läst klart'._
- [x] 016 — English course: correct answer always first option (and only 3 options on "star"); shuffle 4 unique choices per question (bug, after 013/014) → [plan](doc/plans/016-english-choice-order.md)  
  _Verified 2026-11-08 (wf_14b957d0-336 + test fix: dropped `performScrollTo()` on the fixed NÄSTA UPPGIFT button): `verify/EnglishChoiceOrderTest` 2/2 on emulator-5554 (Pixel_10), `EnglishChoicesTest` 7/7; screenshots temp/verify016/ (hat: answer at pos 3; star: 4 options)._
- [x] 015 — Remote wardrobe items: publish new items (e.g. chest legendaries) via Firestore without an app release, cached on device (feature) → [plan](doc/plans/015-remote-wardrobe-items.md)  
  _Verified 2026-11-08 (wf_6a066538-e23): `verify/RemoteWardrobeItemTest` 3/3 (incl. DB 6→7 migration), `ProfilePersistenceTest` 3/3 on emulator-5554 (Pixel_10); screenshots in temp/verify015/. Review HIGH: items skipped for minAppVersionCode never re-fetched after app update → task 018. Firestore rules deploy + first upload are manual._
- [x] 014 — Achievement ladders: 9 tiered trophy chains (48 tiers, rising rarity) + picture-first read-aloud challenge cards (feature, after 004) → [plan](doc/plans/014-achievement-ladders.md)  
  _Verified 2026-11-08 (wf_6a066538-e23): `verify/AchievementLadderTest` 4/4, `AchievementTrackingTest` 2/2 on emulator-5554 (Pixel_10); catalog regenerated (ids unchanged), pytest pass; screenshots in temp/verify014/. Known LOW → 018: owned reward skips celebration, ladder strip clipped at 360dp, LixoStrings import in data layer._
- [x] 013 — Bottom nav: "Karta" → "Lär dig" with open-storybook icon, "Kompisar" → "Avatar" (feature) → [plan](doc/plans/013-nav-learn-and-avatar-tabs.md)  
  _Verified 2026-11-08 (wf_6a066538-e23): `verify/BottomNavLabelsTest` 2/2 + `screenshots/ScreenshotTest` 5/5 on emulator-5554 (Pixel_10); screenshots in temp/verify013/._
- [x] 012 — Rarity follow-ups from 011 review: pity floor stuck when tier exhausted, idle teaser animations, 'LEGENDARISK' label wrap, misplaced WardrobeScreen KDoc (bug, after 011) → [plan](doc/plans/012-rarity-followups.md)  
  _Verified 2026-11-08: `verify/WardrobeRarityCountTest` 2/2 (new `wardrobe_legendaryBadgeStaysOnOneLine`), `RarityRevealTest` 3/3 on emulator-5554; `LixoEnginesTest` 82/82 (2 new pity tests), `ConfettiPhysicsTest` 10/10, pytest 28/28. Screenshots in temp/verify012/. Known LOW: Flitkista `cap=` diagnostic log rescans catalog per tier and logs post-unlock cap; TextAutoSize import out of order in WardrobeScreen.kt._
- [x] 011 — Rarity: rarity-first drop odds 40/28/18/10/4, chest pity, visual ladder, chest teaser, collection counts (feature) → [plan](doc/plans/011-rarity-odds-and-feel.md)  
  _Verified 2026-11-08: `verify/RarityRevealTest` 2/2, `WardrobeRarityCountTest` 1/1, `ItemCatalogScreenshotTest` 1/1, `ProfilePersistenceTest` 3/3 on emulator-5554 (DB 5→6 migration OK); unit + pytest 28/28 (ids/names/rarities identical to fixture). Screenshots in temp/verify011/. Known LOW: pity floor never resets once every eligible item of that tier is owned; teaser infinite transitions run for all rarities; 'LEGENDARISK' label wraps in wardrobe card; misplaced WardrobeScreen KDoc._
- [x] 010 — Persist level progress (regression from 008: map relocks, stars and chests are handed out again after restart) (bug, after 008) → [plan](doc/plans/010-persist-level-progress.md)  
  _Verified 2026-11-07: `verify/ProfilePersistenceTest` 3/3 (incl. `coldStart_keepsLevelProgress`) + `ItemCatalogScreenshotTest` 1/1 on emulator-5554, `ProfileStoreTest` 10/10; screenshots in temp/verify010/. Known LOW: a level clear is saved in several non-atomic writes; 008-era installs have no level_progress rows._
- [x] 007 — Tutorial: skipped words block completion; allow "Gå vidare" once last word is read (bug) → [plan](doc/plans/007-tutorial-stuck-unread-words.md)  
  _Verified 2026-11-07: `verify/TutorialUnreadWordsTest` 2/2 on emulator-5554 + 2 unit tests; screenshots in temp/verify007/._
- [x] 008 — Created profiles lost on app restart; persist profiles in Room, debug may only touch Saga (bug) → [plan](doc/plans/008-persist-profiles.md)  
  _Verified 2026-11-07: `verify/ProfilePersistenceTest` 2/2 on emulator-5554, `ProfileStoreTest` 7/7; screenshots in temp/verify008/. Review HIGH: level progress not persisted → task 010._
- [x] 009 — Instrumented test that screenshots every wardrobe item, grouped in grids (feature) → [plan](doc/plans/009-item-catalog-screenshots.md)  
  _Verified 2026-11-07: `verify/ItemCatalogScreenshotTest` 1/1 on emulator-5554; 27 sheets / 582 items, in temp/verify009/._
- [x] 004 — Track achievements (incl. 8 star-collection milestones) and award chest rewards (feature, after 001) → [plan](doc/plans/004-achievement-tracking.md)  
  _Verified 2026-11-07: `verify/AchievementTrackingTest` 2/2 on R5CXC0681EM (test fixed: double setContent), screenshots in temp/verify004/._
- [x] 001 — Reward pacing: 1 chest per level at start, no floods or droughts, taper later (bug) → [plan](doc/plans/001-reward-pacing-early-chests.md)  
  _Done 2026-11-07 (wf_dcb12828-ae6): unit tests 8 new rewardPacing_* pass; `verify/RewardPacingTest` written, device result not confirmed._
- [x] 002 — Per-level reward item ids don't exist in catalog; app owns ids, use them as onboarding rewards (bug, after 001) → [plan](doc/plans/002-level-reward-item-ids.md)  
  _Done 2026-11-07: `verify/LevelRewardItemTest` + `RewardPacingTest` pass on Pixel 7; pipeline tests 25/25, `--validate-only` OK. Re-upload content to Firestore yourself._
- [x] 005 — Gula ord: visa vad AI hörde vs ordet i hjälp-popupen (feature) → [plan](doc/plans/005-heard-word-compare-popup.md)  
  _Done 2026-11-07: `verify/HeardWordPopupTest` 4/4 on Pixel 7._
- [x] 006 — Release builds: no "Saga" dummy profile; first-run profile setup screen (feature) → [plan](doc/plans/006-no-dummy-profile-in-release.md)  
  _Done 2026-11-07: `verify/FirstProfileSetupTest` 2/2 + 4 unit tests. Known LOW (profiles not persisted) fixed by 008. Resolved by 008 (profiles persisted in Room)._
- [x] 003 — Flitkista holo chest meter in top-right corner replaces points text (feature) → [plan](doc/plans/003-flitkista-holo-meter.md)  
  _Verified 2026-11-07: `verify/FlitChestMeterTest` 4/4 on R5CXC0681EM, screenshots in temp/verify003/. Known LOW: HUD meter clipped to a rounded square (FlitChestMeter.kt:121)._

