# 069 — New `FACE` ("Ansikte") equipment slot + face accessories (`Bedragartunga`, glasses, masks, moustaches) + Astronaut avatar (`Astronaut`)

**Type**: feature  
**Depends on**: 066 (Siren Head avatar)

## Goal
1. **Add a 10th equipment slot `EquipmentSlot.FACE` (`"Ansikte"`)**:
   - Players can equip a **hat (`HAT`) and a face accessory (`FACE`) at the same time** (e.g. a crown or headphones together with an impostor tongue, glasses, mask, or moustache).
   - Appears in the Wardrobe slot bar right after `"Hatt"` as `"Ansikte"`.
2. **Add `FACE` items (8 core styles + special items including `Bedragartunga`)**:
   - Add `tools/content_pipeline/pack/templates/slots/face.py` with 8 template styles (`face:0`..`face:7`) on `bone: "HEAD"`:
     0. `sunglasses` (`Solglasögon` — cool shades with glint)
     1. `star_glasses` (`Stjärnbrillor` — star-shaped party glasses)
     2. `hero_mask` (`Hjältemask` — domino superhero eye mask)
     3. `monocle` (`Monokel` — golden rim monocle with chain)
     4. `moustache` (`Mustasch` — curly handlebar moustache below the nose)
     5. `dive_visor` (`Dykarmask` — wide glass visor across the eyes)
     6. `pirate_patch` (`Piratlapp` — eye patch with strap)
     7. `clown_nose` (`Pajasnäsa` — shiny round red nose + bushy eyebrows)
   - Add a new extra catalog file `tools/content_pipeline/pack/catalog/face_items.json` + `strings/face_items.sv.json` (appended to `EXTRA_CATALOG_FILES_ORDER` in `build_pack.py` so existing `generated.json` and `pack_v1..v4` item indices/slots never shift):
     - **8 template-based `FACE` items** across `COMMON`..`RARE` using `template: "face:0"`..`"face:7"`, giving every style 0..7 a representative in `FACE` for chests and `BundledCatalogRenderTest`.
     - **Custom `EPIC` / `LEGENDARY` face items** with bespoke vector layers on `bone: "HEAD"`:
       - `item_face_bedragartunga` (`"Bedragartunga"`, `EPIC`, `z: "FRONT"`): comic sci-fi impostor open grin with small cartoon teeth at mouth height (`y ≈ 33..45`) and a long curling pink-red alien tongue shooting forward in front of the mouth/helmet.
       - `item_face_pixelbrillor` (`"Pixelbrillor"`, `EPIC`, `z: "FACE"`): blocky 8-bit deal-with-it pixel sunglasses.
       - `item_face_ninjamask` (`"Ninjamask"`, `EPIC`, `z: "HEAD_OVER"`): lower-face ninja mask covering the mouth area with a side knot.
       - `item_face_rymdvisir` (`"Rymdvisir"`, `LEGENDARY`, `z: "HEAD_OVER"`): glowing cyber/space holographic visor across the face.
3. **Add a 15th unlockable avatar character: `Astronaut` (`avatar_astronaut`, `330⭐`)**:
   - Original kid-friendly space explorer (not a copy of the copyrighted Innersloth Among Us crewmate):
     - big round **glass bubble helmet** (`HEAD_OVER`) with the avatar's face visible inside + small antenna on top
     - puffy **white spacesuit** with orange trim and a chest **control panel** (3 coloured buttons + star patch)
     - chunky **jetpack** on the back (`BACK`) with two small cartoon flames
     - big round **moon boots**

## Context
- **Why a new catalog file `face_items.json` instead of mutating `generate_wardrobe_items.py` (`SLOTS`)**:
  - `tools/item_pipeline/generate_wardrobe_items.py` (`SLOTS` = 9 slots × 64 items = 576 generated items) is frozen against `published/pack_v1..v4.json` and asserted by `test_pack_ids_names_rarities_unchanged` (`tools/tests/test_pipelines.py:640`).
  - Keeping `SLOTS` in `generate_wardrobe_items.py` at the original 9 generated slots while registering `"face": face.STYLES` in `SLOT_TEMPLATES` (`templates/slots/__init__.py`) and authoring `catalog/face_items.json` (appended to `EXTRA_CATALOG_FILES_ORDER`) preserves 100% backward stability with `pack_v1..v4` while giving `FACE` both 8 template styles and custom items.
  - Note: existing `item_hat_stora_ogon_solglasogon` in `meme_trends.json` stays `slot: "HAT"` so `validate_pack.py`'s stability check against `pack_v4.json` (`item cannot change slot`) passes with 0 errors.
- **Preview framing for `FACE` items**:
  - In `build_pack.py:170`, `if slot_id in ("hat", "face"): item["preview"] = {"ghostBody": True}` so `FACE` items render with the ghost head in item cards/unlock dialogs, making it immediately obvious where on the face a tongue, mask, or pair of glasses sits.
- **Places in Kotlin / Firebase that enumerate `EquipmentSlot`**:
  1. `composeApp/src/commonMain/kotlin/se/lixo/app/domain/model/Models.kt`:
     - Add `FACE("face", "slot_face", "socket_face")` right after `HAT` in `enum class EquipmentSlot`.
     - Add `EquipmentSlot.FACE` to `Subject.ENGLISH.primaryRewardSlots` (alongside `EquipmentSlot.HAT`).
  2. `composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt`:
     - Add `EquipmentSlot.FACE -> "Ansikte"` in `LixoStrings.slotName(slot)`.
  3. `firebase/firestore.rules`:
     - In `validEquipped(m)` (`:38-54`), update `m.size() <= 10`, add `'face'` to `m.keys().hasOnly([...])`, and add `&& (!('face' in m) || validItemId(m.face))`.
  4. `composeApp/src/androidHostTest/kotlin/se/lixo/app/content/BundledPackValidTest.kt`:
     - Line 144 checks `julEvent` covers the 9 original slots (`assertEquals(9, julItems.map { it.slot }.distinct().size)` or `EquipmentSlot.entries.filter { it != EquipmentSlot.FACE }.toSet()`).
  5. `androidApp/src/androidTest/kotlin/se/lixo/app/verify/BundledCatalogRenderTest.kt`:
     - Add `EquipmentSlot.FACE` with its 8 style representatives (`face:0`..`face:7`) to `STYLE_REPRESENTATIVES`.
- **How `item_face_bedragartunga` renders in front of the mouth**:
  - In the `56 × 56` `HEAD` box, `drawFace` (`LayerRenderer.kt:132-160`) draws eyes at `y = 22.4` and the smile arc at `y = 32.5..50.5`.
  - Using `bone: "HEAD"` and `z: "FRONT"` (highest `ZBucket`, above `FACE`, `HEAD_OVER`, and `HAT`), `item_face_bedragartunga` always draws in front of the mouth, animal snouts/muzzles, and the astronaut's glass helmet bubble, while still letting the player wear any hat in `EquipmentSlot.HAT`.

## Steps

### 1. Add `EquipmentSlot.FACE` in Kotlin & Firestore rules
1. `composeApp/src/commonMain/kotlin/se/lixo/app/domain/model/Models.kt`:
   - Add `FACE("face", "slot_face", "socket_face")` to `EquipmentSlot` right after `HAT`.
   - In `Subject.ENGLISH`, update `primaryRewardSlots = listOf(EquipmentSlot.HAT, EquipmentSlot.FACE)`.
2. `composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt`:
   - Add `EquipmentSlot.FACE -> "Ansikte"` in `slotName`.
3. `firebase/firestore.rules`:
   - Update `validEquipped(m)` to allow `'face'` and `m.size() <= 10`.

### 2. Add `FACE` slot templates (`tools/content_pipeline/pack/templates/slots/face.py`)
1. Create `tools/content_pipeline/pack/templates/slots/face.py` with `BONE = "HEAD"`, `Z = "FACE"`, and 8 `StyleTemplate`s (`sunglasses`, `star_glasses`, `hero_mask`, `monocle`, `moustache`, `dive_visor`, `pirate_patch`, `clown_nose`), each with `<= 24` layers, exactly 1 `patternClip: True` layer, and all coordinates inside `expanded_box((56, 56))`.
2. Register `"face": face.STYLES` in `SLOT_TEMPLATES` in `tools/content_pipeline/pack/templates/slots/__init__.py`.
3. In `tools/content_pipeline/pack/build_pack.py:170`, set `item["preview"] = {"ghostBody": True}` when `slot_id in ("hat", "face")`.

### 3. Author `catalog/face_items.json` and `strings/face_items.sv.json`
1. Author 8 template-backed items (`template: "face:0"`..`"face:7"`, `pool: "standard"`, rarities `COMMON`..`RARE`):
   - `item_face_solglasogon_korpsvart` (`face:0`, `"Korpsvarta Solglasögon"`)
   - `item_face_stjarnbrillor_solgyllene` (`face:1`, `"Solgyllene Stjärnbrillor"`)
   - `item_face_hjaltemask_kungabla` (`face:2`, `"Kungablå Hjältemask"`)
   - `item_face_monokel_solgyllene` (`face:3`, `"Solgyllene Monokel"`)
   - `item_face_mustasch_rostbrun` (`face:4`, `"Rostbrun Mustasch"`)
   - `item_face_dykarmask_isbla` (`face:5`, `"Isblå Dykarmask"`)
   - `item_face_piratlapp_nattsvart` (`face:6`, `"Nattsvart Piratlapp"`)
   - `item_face_pajasnasa_rubinrod` (`face:7`, `"Rubinröd Pajasnäsa"`)
2. Author 4 custom vector face items in `catalog/face_items.json`:
   - `item_face_bedragartunga` (`"Bedragartunga"`, `EPIC`, `ornament: "GLOW"`, `z: "FRONT"`): open dark-purple mouth grin (`#311B92`) at `y = 33..45` with cartoon teeth (`#FFF8E1`) and a long curling pink-red alien impostor tongue (`#E91E63`, `patternClip: true`) shooting out in front of the mouth.
   - `item_face_pixelbrillor` (`"Pixelbrillor"`, `EPIC`, `ornament: "GLOW"`, `z: "FACE"`): blocky pixel-art shades with white pixel glint.
   - `item_face_ninjamask` (`"Ninjamask"`, `EPIC`, `ornament: "GLOW"`, `z: "HEAD_OVER"`): sleek dark cloth mask covering the lower face (`y = 28..54`) with an accent trim band.
   - `item_face_rymdvisir` (`"Rymdvisir"`, `LEGENDARY`, `ornament: "SPARKLE"`, `z: "HEAD_OVER"`): futuristic glowing holographic visor across the eyes with side HUD earpieces.
3. Append `"face_items.json"` to `EXTRA_CATALOG_FILES_ORDER` in `tools/content_pipeline/pack/build_pack.py`.

### 4. Avatar source `tools/content_pipeline/pack/templates/avatars/avatar_astronaut.json` + `extras.py`
```json
{
  "id": "avatar_astronaut",
  "nameKey": "avatar_astronaut.name",
  "order": 14,
  "humanoid": true,
  "skinHex": "#F2C29B",
  "defaultTintHex": "#ECEFF1",
  "unlock": {"type": "stars", "stars": 330},
  "bones": {"HEAD": [76, 66], "TORSO": [100, 62], "ARM": [38, 56], "LEG": [42, 46]},
  "palette": {"primary": "#FF8F00", "secondary": "#37474F", "accent": "#4FC3F7"},
  "pose": {"headBob": 0.5, "breath": 0.8, "armSwing": 0.6},
  "extras": ["astronaut_helmet", "astronaut_panel", "astronaut_jetpack", "astronaut_boots"]
}
```
- Silhouette: W = `max(100 + 76, 84)` = **176**, H = `46 + 62 + 1.5 + 66` = **175.5** (shortest avatar, unique on both axes).
- Register `astronaut_helmet` (`part: "helmet"`, `bone: "HEAD"`, `z: "HEAD_OVER"`), `astronaut_panel` (`part: "panel"`, `bone: "TORSO"`, `z: "TORSO_OVER"`), `astronaut_jetpack` (`part: "jetpack"`, `bone: "TORSO"`, `z: "BACK"`), and `astronaut_boots` (`part: "shoes"`, `bone: "LEG_L"`, `mirror: "x"`) in `extras.py`.
- Add `"avatar_astronaut.name": "Astronaut"` to `tools/content_pipeline/pack/strings/sv.json`.

### 5. Rebuild pack & update tests
1. Run `python3 tools/content_pipeline/pack/build_pack.py` and `python3 tools/content_pipeline/pack/validate_pack.py` (0 errors, add-only diff).
2. Update tests:
   - `BundledPackValidTest`:
     - Avatar count `15`, add `"avatar_astronaut" to 330` to `expectedUnlocks`.
     - Adjust `julItems` slot assertion to the 9 pre-069 slots (`EquipmentSlot.entries.filter { it != EquipmentSlot.FACE }.toSet()`).
     - Assert all 12 new `FACE` items exist in `active.itemsById`, have `slot == EquipmentSlot.FACE`, and are in `standardPoolByRarity`.
   - `ContentRepositoryBundledTest`: append `"avatar_astronaut"` to the ordered avatar id list.
   - `AvatarUnlockByIdTest`: 290⭐ Siren Head test expects 14 of 15; add `recordLevelCompletion_unlocksAstronautAt330Stars` (329 → none, 330 → `avatar_astronaut`, total 15).
   - `ZOrderTest` / `LayerTransformTest`: add a unit test verifying that equipping both `EquipmentSlot.HAT` and `EquipmentSlot.FACE` (`item_face_bedragartunga`) renders both items simultaneously and places `item_face_bedragartunga` (`ZBucket.FRONT`) after `ZBucket.FACE`, `ZBucket.HEAD_OVER`, and `ZBucket.HAT`.
   - `BundledCatalogRenderTest`:
     - Avatar count `15`.
     - Add `EquipmentSlot.FACE` and its 8 style representatives to `STYLE_REPRESENTATIVES`.

## Tests / verification
- `pytest tools/tests/test_pipelines.py` and `python3 tools/content_pipeline/pack/validate_pack.py`.
- `./gradlew :composeApp:testAndroidHostTest` (`BundledPackValidTest`, `ContentRepositoryBundledTest`, `AvatarUnlockByIdTest`, `AvatarSilhouetteTest`, `AvatarTurnGeometryTest`, `ZOrderTest`).
- Instrumented on `emulator-5554`:
  - `se.lixo.app.verify.BundledCatalogRenderTest`: renders all 15 avatars bare and wearing styles 0..7 in all 10 slots (including `FACE` + `HAT` together), plus all custom items in `ItemPreview`. Save captures to `temp/verify/069/`.
  - `se.lixo.app.verify.WardrobeScreenContentTest`: `"Ansikte"` slot chip and `"Astronaut"` avatar chip exist in the wardrobe UI.

## Open questions
None.
