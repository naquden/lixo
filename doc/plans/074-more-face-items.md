# 074 — Add more `FACE` ("Ansikte") items across all rarities

**Type**: feature

**Goal**: Expand the `FACE` (`"Ansikte"`) wardrobe slot from 12 items to 60 items by adding 24 colorway/rarity template variants (`face:0`..`face:7`) and 24 custom-shape vector face items across `COMMON`..`LEGENDARY`, all wearable alongside `HAT` and eligible in standard chest/gift/bonus pools.

## Context

- **Current `FACE` catalog gap**:
  - The 9 original slots (`HAT`, `SHOULDERS_BACK`, `ARMS_GLOVES`, `ARMOR_SHIRT`, `PANTS`, `SHOES`, `HAND_RIGHT`, `HAND_LEFT`, `TAIL`) each have **68–84 items** in `composeApp/src/commonMain/composeResources/files/content_pack.json`, whereas `EquipmentSlot.FACE` (added in 069) currently has only **12 items** (`3 COMMON, 3 UNCOMMON, 2 RARE, 3 EPIC, 1 LEGENDARY`) in `tools/content_pipeline/pack/catalog/face_items.json:1-347` and `tools/content_pipeline/pack/strings/face_items.sv.json:1-26`.
  - None of the 8 existing template styles (`face:0`..`face:7` in `tools/content_pipeline/pack/templates/slots/face.py:114-123`) have `EPIC` or `LEGENDARY` variants or non-`NONE` patterns/ornaments yet, and there is only 1 `LEGENDARY` `FACE` item (`item_face_rymdvisir`).
- **Pipeline & backward-stability constraints**:
  - `tools/item_pipeline/generate_wardrobe_items.py:98-135` (`SLOTS`) is frozen against `published/pack_v1..v5.json` and `tools/tests/test_pipelines.py:638-666` (`test_pack_ids_names_rarities_unchanged`) — do **not** modify `generate_wardrobe_items.py` or `generated.json`.
  - `face_items.json` is already the final entry in `EXTRA_CATALOG_FILES_ORDER` (`tools/content_pipeline/pack/build_pack.py:39-46`). Appending new items to the end of `face_items.json` preserves every existing item ID, slot, and array index, and `build_pack.py:171-172` automatically sets `preview = {"ghostBody": True}` on every `FACE` item.
  - `tools/content_pipeline/pack/published/pack_v5.json` is at `version = 5`, so running `build_pack.py` (with no `--version` flag) automatically writes `version = 6` to `out/content_pack.json`, `composeApp/src/commonMain/composeResources/files/content_pack.json`, and `tools/tests/fixtures/mini_pack.json`, passing `validate_pack.py`'s add-only stability diff against `pack_v5.json` (`tools/content_pipeline/pack/validate_pack.py:614-670`).
- **Geometry, Z-ordering, and validator rules**:
  - `HEAD` standard bone box is `(56.0, 56.0)` with `expanded_box` `(-84.0, -84.0, 140.0, 140.0)` (`validate_pack.py:48,72-74`).
  - `LayerRenderer.drawFace` (`composeApp/src/commonMain/kotlin/se/lixo/app/ui/components/avatar/LayerRenderer.kt:139-173`) draws eyes centered at `(14, 22.4)` and `(42, 22.4)` and the smile arc in `x = 15..41, y = 32.5..50.5`, right before the first `ZBucket.FACE` layer (`LayerRenderer.kt:207-210`).
  - `ZBucket` order on `HEAD` (`composeApp/src/commonMain/kotlin/se/lixo/app/domain/content/Skeleton.kt:52-68`): `HEAD` < `FACE` < `HEAD_OVER` < `HAT` < `FRONT`.
    - Eyewear, cheek blush/freckles/paint, nose plasters, and whiskers use `z: "FACE"`.
    - Full visors, VR headsets, and beards covering the jaw/lower face use `z: "HEAD_OVER"`.
    - Items protruding forward from the mouth/snout (bubblegum, fangs, whistle, bubble pipe, rose, dragon fire) use `z: "FRONT"` so they draw cleanly in front of animal muzzles (`z: "FACE"`), Astronaut's helmet bubble (`z: "HEAD_OVER"`), and hats (`z: "HAT"`).
  - Keep `scale` at `1.0` (or `1.05` on select `LEGENDARY` items, matching `item_face_rymdvisir` at `face_items.json:302`) so items stay aligned with the eyes and mouth across all 15 avatars.
  - Every hand-authored row (`"layers"` present) must satisfy `validate_pack.py:290-330`: ID matching `^[a-z][a-z0-9_]{2,63}$`, explicit `palette.primary`/`secondary`/`accent` (`#RRGGBB` or `#AARRGGBB`), `1..24` layers, **exactly 1** layer with `"patternClip": true`, `depth` in `(0, 40]` whenever `shading == "block"`, and `stroke.width` in `(0, 16]`.
- **Existing tests**:
  - `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/BundledPackValidTest.kt:271-295` asserts the `FACE` catalog items, their `EquipmentSlot.FACE` slot, `ItemPool.STANDARD` eligibility, and non-blank Swedish name/description strings.
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/BundledCatalogRenderTest.kt:435-516` (`CUSTOM_SHAPE_ITEM_IDS`) renders every custom-shape catalog item equipped across all 15 avatars (note: the 4 custom `FACE` items from 069 should also be included here alongside the 24 new custom `FACE` items).

## Steps

### 1. Append 24 template-backed `FACE` items to `tools/content_pipeline/pack/catalog/face_items.json`
Append 3 new distinct colorway/rarity rows for each of the 8 templates (`face:0`..`face:7`), all with `"slot": "FACE"`, `"pool": "standard"`, `"subjectTheme"` distributed across `"ENGLISH"` / `"SWEDISH"` / `"MATH"` / `"GEOGRAPHY"`, following the `generate_wardrobe_items.py` visual ladder (`COMMON` → `NONE`/`NONE`, `UNCOMMON` → pattern/`TRIM`, `RARE` → pattern/`GEM`, `EPIC` → pattern/`GLOW` + `#F4D03F` or `#D5DBDB` contrasting metal secondary, `LEGENDARY` → legendary colorway + pattern/`SPARKLE`, `scale: 1.05`):

1. `item_face_solglasogon_rosenrosa` (`face:0`, `COMMON`, `#F78FB3` / `#FC427B`, `NONE`, `NONE`, `1.0`) — `"Rosenrosa Solglasögon"`
2. `item_face_solglasogon_isbla` (`face:0`, `UNCOMMON`, `#5DADE2` / `#EAF2F8`, `STRIPES`, `TRIM`, `1.0`) — `"Isblå Solglasögon"`
3. `item_face_solglasogon_regnbags` (`face:0`, `LEGENDARY`, `#FF0080` / `#00FFD0`, `STARS`, `SPARKLE`, `1.05`) — `"Regnbågssolglasögon"`
4. `item_face_stjarnbrillor_lavendellila` (`face:1`, `COMMON`, `#9B59B6` / `#D2B4DE`, `NONE`, `NONE`, `1.0`) — `"Lavendellila Stjärnbrillor"`
5. `item_face_stjarnbrillor_korallrod` (`face:1`, `RARE`, `#FF6F61` / `#FFD1CC`, `DOTS`, `GEM`, `1.0`) — `"Korallröda Stjärnbrillor"`
6. `item_face_stjarnbrillor_kosmisk` (`face:1`, `LEGENDARY`, `#0B0033` / `#00E0FF`, `STARS`, `SPARKLE`, `1.05`) — `"Kosmiska Stjärnbrillor"`
7. `item_face_hjaltemask_glodande` (`face:2`, `UNCOMMON`, `#E74C3C` / `#FFC300`, `ZIGZAG`, `TRIM`, `1.0`) — `"Glödande Hjältemask"`
8. `item_face_hjaltemask_nattsvart` (`face:2`, `RARE`, `#212121` / `#616161`, `STRIPES`, `GEM`, `1.0`) — `"Nattsvart Hjältemask"`
9. `item_face_hjaltemask_galax` (`face:2`, `EPIC`, `#2C0A5E` / `#F4D03F`, `STARS`, `GLOW`, `1.0`) — `"Galax-hjältemask"`
10. `item_face_monokel_silverglans` (`face:3`, `COMMON`, `#BDC3C7` / `#7F8C8D`, `NONE`, `NONE`, `1.0`) — `"Silverglänsande Monokel"`
11. `item_face_monokel_barnstensgul` (`face:3`, `UNCOMMON`, `#E67E22` / `#F5CBA7`, `NONE`, `TRIM`, `1.0`) — `"Bärnstensgul Monokel"`
12. `item_face_monokel_djuphavsbla` (`face:3`, `EPIC`, `#154360` / `#F4D03F`, `DOTS`, `GLOW`, `1.0`) — `"Djuphavsblå Monokel"`
13. `item_face_mustasch_nattsvart` (`face:4`, `COMMON`, `#212121` / `#616161`, `NONE`, `NONE`, `1.0`) — `"Nattsvart Mustasch"`
14. `item_face_mustasch_vintervit` (`face:4`, `UNCOMMON`, `#FDFEFE` / `#AED6F1`, `NONE`, `TRIM`, `1.0`) — `"Vintervit Mustasch"`
15. `item_face_mustasch_gyllene` (`face:4`, `LEGENDARY`, `#FFD700` / `#FFF8DC`, `STRIPES`, `SPARKLE`, `1.05`) — `"Gyllene Mustasch"`
16. `item_face_dykarmask_myllergron` (`face:5`, `COMMON`, `#6AB04C` / `#BADC58`, `NONE`, `NONE`, `1.0`) — `"Myllergrön Dykarmask"`
17. `item_face_dykarmask_korallrod` (`face:5`, `RARE`, `#FF6F61` / `#FFD1CC`, `STRIPES`, `GEM`, `1.0`) — `"Korallröd Dykarmask"`
18. `item_face_dykarmask_djuphavsbla` (`face:5`, `EPIC`, `#154360` / `#F4D03F`, `ZIGZAG`, `GLOW`, `1.0`) — `"Djuphavsblå Dykarmask"`
19. `item_face_piratlapp_rostbrun` (`face:6`, `COMMON`, `#935116` / `#BA6E2A`, `NONE`, `NONE`, `1.0`) — `"Rostbrun Piratlapp"`
20. `item_face_piratlapp_glodande` (`face:6`, `RARE`, `#E74C3C` / `#FFC300`, `CHECKER`, `GEM`, `1.0`) — `"Glödande Piratlapp"`
21. `item_face_piratlapp_gyllene` (`face:6`, `EPIC`, `#F1C40F` / `#D5DBDB`, `STARS`, `GLOW`, `1.0`) — `"Gyllene Piratlapp"`
22. `item_face_pajasnasa_rosenrosa` (`face:7`, `COMMON`, `#F78FB3` / `#FC427B`, `NONE`, `NONE`, `1.0`) — `"Rosenrosa Pajasnäsa"`
23. `item_face_pajasnasa_isbla` (`face:7`, `UNCOMMON`, `#5DADE2` / `#EAF2F8`, `DOTS`, `TRIM`, `1.0`) — `"Isblå Pajasnäsa"`
24. `item_face_pajasnasa_regnbags` (`face:7`, `LEGENDARY`, `#FF0080` / `#00FFD0`, `DOTS`, `SPARKLE`, `1.05`) — `"Regnbågspajasnäsa"`

### 2. Append 24 custom-shape `FACE` items to `tools/content_pipeline/pack/catalog/face_items.json`
Author 24 bespoke multi-layer items on `bone: "HEAD"` (`"slot": "FACE"`, `"pool": "standard"`, `"pattern": "NONE"`, explicit `primary`/`secondary`/`accent` hex palette, exactly 1 `"patternClip": true` layer per item):

- **Eyewear & visors** (`y ≈ 12..30`):
  1. `item_face_lasglasogon` (`"Kloka Glasögon"`, `COMMON`, `ornament: "NONE"`, `z: "FACE"`): round scholar glasses around `(14, 22)` and `(42, 22)` with thin bridge, temple arms, and subtle lens glint.
  2. `item_face_hjartglasogon` (`"Hjärtglasögon"`, `UNCOMMON`, `ornament: "TRIM"`, `z: "FACE"`): bright pink heart-shaped frames over each eye with bridge and white corner shine.
  3. `item_face_tred_glasogon` (`"3D-glasögon"`, `RARE`, `ornament: "GEM"`, `z: "FACE"`): retro white cinema frame (`primary: "#ECEFF1"`, `patternClip: true`) with red left lens (`secondary: "#E53935"`) and cyan right lens (`accent: "#00ACC1"`).
  4. `item_face_skidglasogon` (`"Skidglasögon"`, `RARE`, `ornament: "GEM"`, `z: "FACE"`): wide curved alpine ski goggles (`y = 12..30`) with dark strap, bright orange-gold mirrored lens, and white snow-glint band.
  5. `item_face_kattmask` (`"Maskeradmask"`, `RARE`, `ornament: "GEM"`, `z: "FACE"`): ornate royal-purple & gold upturned cat-eye masquerade half-mask with eye cutouts and a small side feather flourish.
  6. `item_face_fjarilsglasogon` (`"Fjärilsglasögon"`, `EPIC`, `ornament: "GLOW"`, `z: "FACE"`): sweeping butterfly-wing glasses flaring upward at the outer edges with decorative wing-spot accents.
  7. `item_face_flamglasogon` (`"Flamglasögon"`, `EPIC`, `ornament: "GLOW"`, `z: "FACE"`): fiery flame-silhouette shades flicking outward past the temples (`x = -4..60`) in crimson, orange, and bright yellow.
  8. `item_face_vr_glasogon` (`"VR-headset"`, `EPIC`, `ornament: "GLOW"`, `z: "HEAD_OVER"`): chunky futuristic VR headset (`shading: "block"`, `depth: 4`) with side strap and glowing neon front status bar.
  9. `item_face_cyklopvisir` (`"Laservisir"`, `LEGENDARY`, `ornament: "SPARKLE"`, `scale: 1.05`, `z: "HEAD_OVER"`): sleek titanium visor across the eyes with a glowing ruby energy slit and centre core.
  10. `item_face_robotvisir` (`"LED-visir"`, `LEGENDARY`, `ornament: "SPARKLE"`, `scale: 1.05`, `z: "HEAD_OVER"`): dark digital screen visor displaying glowing cyan happy `^ ^` pixel-LED eyes.

- **Cheeks, face paint, plasters & whiskers** (`z: "FACE"`, leaving eyes & smile visible):
  11. `item_face_rosiga_kinder` (`"Rosiga Kinder"`, `COMMON`, `ornament: "NONE"`, `z: "FACE"`): soft pink oval blushes on both cheeks (`(9, 31)` and `(47, 31)`) with tiny diagonal highlight dashes.
  12. `item_face_nosplaster` (`"Äventyrsplåster"`, `COMMON`, `ornament: "NONE"`, `z: "FACE"`): rounded adventurer plaster strip across the nose bridge (`x = 19..37, y = 24..30`) with lighter gauze pad and tiny dots.
  13. `item_face_sportmalning` (`"Matchmålning"`, `COMMON`, `ornament: "NONE"`, `z: "FACE"`): twin bold horizontal team-paint stripes under each eye (`x = 5..21` and `35..51`, `y = 29..35`).
  14. `item_face_stjarnfracknar` (`"Stjärnfräknar"`, `UNCOMMON`, `ornament: "TRIM"`, `z: "FACE"`): cluster of golden 4-point mini stars and freckle dots across the cheeks and nose bridge (`y = 26..33`).
  15. `item_face_morrharsnos` (`"Kattnos & Morrhår"`, `UNCOMMON`, `ornament: "TRIM"`, `z: "FACE"`): cute pink triangle button nose at `(28, 29)` with three whiskers fanning out on each side.
  16. `item_face_regnbagsmalning` (`"Regnbågskinder"`, `RARE`, `ornament: "GEM"`, `z: "FACE"`): 3-band mini rainbow arcs painted on both cheeks (`primary` red-pink, `secondary` sunny yellow, `accent` sky blue).

- **Mouth props, beards & legendary breath** (`y ≈ 31..72`):
  17. `item_face_visselpipa` (`"Domarvisselpipa"`, `UNCOMMON`, `ornament: "TRIM"`, `z: "FRONT"`): shiny silver coach whistle held at the mouth (`x = 24..44, y = 36..46`) with red cord loop and little sound-puff lines.
  18. `item_face_tuggummibubbla` (`"Tuggummibubbla"`, `RARE`, `ornament: "GEM"`, `z: "FRONT"`): big round pink bubblegum bubble (`circle(31, 39, 10)`) puffed out in front of the mouth with glossy white crescent highlight.
  19. `item_face_vampyrtander` (`"Vampyrtänder"`, `RARE`, `ornament: "GEM"`, `z: "FRONT"`): playful cartoon smile rimmed in dark crimson at `y = 34..42` with two crisp white vampire fangs pointing down (`y = 35..46`).
  20. `item_face_piratskagg` (`"Flätat Piratskägg"`, `EPIC`, `ornament: "GLOW"`, `z: "HEAD_OVER"`): bushy sea-captain beard framing the chin (`y = 33..58`) with two hanging braids tied in gold bands (`y = 52..66`).
  21. `item_face_detektivpipa` (`"Såpbubbelpipa"`, `EPIC`, `ornament: "GLOW"`, `z: "FRONT"`): classic wooden detective bubble pipe at the corner of the mouth (`x = 30..54, y = 35..44`) with two shiny soap bubbles floating upward (`(52, 25)` and `(58, 15)`).
  22. `item_face_ros_i_mun` (`"Ros i Munnen"`, `EPIC`, `ornament: "GLOW"`, `z: "FRONT"`): green stem held horizontally across the mouth (`x = 12..56, y = 39`) with small leaves and a layered crimson rosebud on the side.
  23. `item_face_trollkarlsskagg` (`"Stjärnskägg"`, `LEGENDARY`, `ornament: "SPARKLE"`, `scale: 1.05`, `z: "HEAD_OVER"`): long flowing silver-white wizard moustache and beard (`y = 31..74`) decorated with twinkling golden stars.
  24. `item_face_drakeld` (`"Drakeld-nos"`, `LEGENDARY`, `ornament: "SPARKLE"`, `scale: 1.05`, `z: "FRONT"`): twin stylized curls of golden-orange dragon fire and sparks puffing outward from both sides of the mouth/snout (`x = -8..16` and `40..64`, `y = 31..47`).

### 3. Add Swedish names & descriptions to `tools/content_pipeline/pack/strings/face_items.sv.json`
- Add `<id>.name` and `<id>.desc` entries for all 48 new `FACE` items in playful, proofread, kid-friendly Swedish (with proper `å`/`ä`/`ö` spelling and no key collisions across `strings/*.sv.json`).

### 4. Rebuild & validate the content pack
1. Run `python3 tools/content_pipeline/pack/build_pack.py` to regenerate:
   - `tools/content_pipeline/pack/out/content_pack.json` (`version = 6`, `737` total items, `60` `FACE` items: `14 COMMON, 12 UNCOMMON, 12 RARE, 13 EPIC, 9 LEGENDARY`)
   - `composeApp/src/commonMain/composeResources/files/content_pack.json`
   - `tools/tests/fixtures/mini_pack.json`
2. Run `python3 tools/content_pipeline/pack/validate_pack.py` and verify 0 validation errors and 0 stability diff errors against `tools/content_pipeline/pack/published/pack_v5.json`.

### 5. Update host & instrumented tests
1. `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/BundledPackValidTest.kt`:
   - Expand the `FACE` catalog assertion (`:271-295`) to assert all 60 `FACE` items (the 12 from 069 + all 48 from 074), verifying each exists in `active.itemsById`, has `slot == EquipmentSlot.FACE`, `pool == ItemPool.STANDARD`, is present in `active.standardPoolByRarity[item.rarity]`, has non-blank Swedish name & description, and covers all 5 `Rarity` values (`COMMON`..`LEGENDARY`) for `EquipmentSlot.FACE`.
2. `androidApp/src/androidTest/kotlin/se/lixo/app/verify/BundledCatalogRenderTest.kt`:
   - Add the 4 custom `FACE` items from 069 (`item_face_bedragartunga`, `item_face_pixelbrillor`, `item_face_ninjamask`, `item_face_rymdvisir`) plus all 24 new custom-shape `FACE` items from 074 to `CUSTOM_SHAPE_ITEM_IDS` (`:435-516`) so `everyCustomCatalogItem_rendersEquippedOnEveryAvatar` renders every custom `FACE` item on all 15 avatars, while `everyItem_rendersInItemPreview` renders all 60 `FACE` items with `ghostBody = true`.
3. `androidApp/src/androidTest/kotlin/se/lixo/app/verify/WardrobeScreenContentTest.kt`:
   - Extend (or add alongside `faceSlotChip_existsAndEquipsAlongsideHat` at `:388-406`) an assertion unlocking a mix of new `FACE` items across rarities (e.g. `item_face_tuggummibubbla`, `item_face_trollkarlsskagg`, `item_face_solglasogon_regnbags`), selecting `"Ansikte"` in `WardrobeScreen`, equipping one alongside a `HAT`, and verifying both slots stay equipped simultaneously.

## Tests / verification

- **Python pipeline tests**:
  - `python3 -m unittest tools/tests/test_pipelines.py`
  - `python3 tools/content_pipeline/pack/validate_pack.py`
- **Host unit tests**:
  - `./gradlew :composeApp:testAndroidHostTest` (specifically `BundledPackValidTest`, `ContentPackValidatorTest`, `ContentRepositoryBundledTest`, `WardrobeRarityCountsTest`, `ZOrderTest`)
  - `./gradlew :composeApp:compileKotlinIosSimulatorArm64`
- **Instrumented tests on `emulator-5554`**:
  - `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.BundledCatalogRenderTest,se.lixo.app.verify.WardrobeScreenContentTest`

## Open questions

None.
