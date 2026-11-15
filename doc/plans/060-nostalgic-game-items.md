# 060 — Funny nostalgic game-reference items as new EPIC items

**Type**: feature

## Goal
Add 44 playful nostalgic game-homage items as `EPIC` items in `content_pack.json`, each with its own retro/pixel/custom vector shape and Swedish name/description, droppable from chests at `EPIC` odds.

## Context
- `ActiveContent.standardPoolByRarity[Rarity.EPIC]` automatically includes all non-retired items with `pool == ItemPool.STANDARD` and `rarity == Rarity.EPIC`.
- Every item must satisfy `validate_pack.py` (`<= 24` layers, exactly 1 `patternClip: true` layer, all paths within `expanded_box(STANDARD_BONE_BOX[bone])`, valid hex palette `primary`/`secondary`/`accent`).
- Homage only: no trademarked names, logos, or exact copyrighted character designs.

## Steps
1. Author `tools/content_pipeline/pack/catalog/nostalgic_games.json` containing the 44 `EPIC` (`pool: "standard"`, `ornament: "GLOW"`, `pattern: "NONE"`, `scale: 1.0`) items with custom multi-layer geometry across `HAT`, `ARMOR_SHIRT`, `HAND_RIGHT`, `HAND_LEFT`, `SHOES`, `ARMS_GLOVES`, `SHOULDERS_BACK`, and `PANTS`.
2. Author `tools/content_pipeline/pack/strings/nostalgic_games.sv.json` with all 44 Swedish names and nostalgic descriptions (including the required phrases like `"extra liv"`, `"taget ur en sten"`, `"tappar du den studsar den iväg"`, `"du blir oövervinnerlig"`, `"flyttade precis till byn"`, `"den kommer säkert till nytta"`, `"misstänkt"`, `"hunden skrattar åt dig"`, `"jag var äventyrare en gång…"`, `"se upp för bilarna"`).
3. Append `"nostalgic_games.json"` to `EXTRA_CATALOG_FILES_ORDER` in `tools/content_pipeline/pack/build_pack.py`.
4. Rebuild `content_pack.json` and validate with `validate_pack.py`.
5. Update `BundledPackValidTest.kt` and `BundledCatalogRenderTest.kt` to verify preview and equipped rendering across all avatars and EPIC chest drop eligibility.

## Tests / verification
- `pytest tools/tests/test_pipelines.py`
- `python tools/content_pipeline/pack/validate_pack.py`
- `./gradlew :composeApp:testAndroidHostTest`
- Instrumented on `emulator-5554`: `se.lixo.app.verify.BundledCatalogRenderTest`

## Open questions
None.
