# 059 — More LEGENDARY items with their own shapes & creature relics

**Type**: feature

## Goal
Add 15 new `LEGENDARY` wardrobe items with unique hand-authored multi-layer vector shapes (Devil/Angel sets and mythical creature relics for Dragon, Phoenix, Unicorn, Kraken, and Griffin) into `content_pack.json` so legendary drops include bespoke silhouettes rather than only palette recolours.

## Context
- Currently all `LEGENDARY` items in `catalog/generated.json` are palette/ornament variants (`Gyllene`, `Kosmisk`, `Galax`, `Regnbågs`) of the 72 base style templates, plus 1 geography globe (`item_hand_right_geo_jordglob`) and 1 Jul 2026 event gift (`item_hand_left_jul2026_julklapp`).
- `tools/content_pipeline/pack/build_pack.py` loads extra catalog JSON files listed in `EXTRA_CATALOG_FILES_ORDER` (appended after `handmade.json` and `generated.json` so existing item indices and `mini_pack.json` never shift) and merges `strings/*.sv.json`.
- Items with `"pool": "standard"`, `"rarity": "LEGENDARY"`, and `"retired": false` are automatically indexed by `ActiveContent.standardPoolByRarity[Rarity.LEGENDARY]` and rolled by `ProgressionAndGiftEngine` at LEGENDARY chest odds.

## Steps
1. Author `tools/content_pipeline/pack/catalog/legendary_relics.json` (and generator helper if helpful) with 15 bespoke multi-layer `LEGENDARY` (`pool: "standard"`, `ornament: "SPARKLE"`, `pattern: "NONE"`, `scale: 1.05..1.15`) items:
   - `item_shoulders_back_djavulsvingar` (`SHOULDERS_BACK`, "Djävulsvingar")
   - `item_shoulders_back_anglavingar` (`SHOULDERS_BACK`, "Änglavingar")
   - `item_armor_shirt_drakfjallsrustning` (`ARMOR_SHIRT`, "Drakfjällsrustning")
   - `item_hand_right_draktand_svard` (`HAND_RIGHT`, "Draktand-svärd")
   - `item_shoulders_back_drakvingar` (`SHOULDERS_BACK`, "Drakvingar")
   - `item_hand_left_fenixfjader` (`HAND_LEFT`, "Fenixfjäder")
   - `item_shoulders_back_fenixvingar` (`SHOULDERS_BACK`, "Fenixvingar")
   - `item_hat_enhorningshorn` (`HAT`, "Enhörningshorn")
   - `item_tail_enhorningssvans` (`TAIL`, "Enhörningssvans")
   - `item_hand_right_krakententakel_stav` (`HAND_RIGHT`, "Krakententakel-stav")
   - `item_hand_left_krakenskold` (`HAND_LEFT`, "Krakensköld")
   - `item_arms_gloves_gripklor` (`ARMS_GLOVES`, "Gripklor")
   - `item_shoulders_back_gripvingar` (`SHOULDERS_BACK`, "Gripvingar")
   - `item_hat_djavulshorn` (`HAT`, "Djävulshorn")
   - `item_tail_djavulssvans` (`TAIL`, "Djävulssvans")
   - `item_hat_gloria` (`HAT`, "Gloria")
   *(16 items total covering all 6 sub-bullets!)*
2. Add Swedish names and descriptions in `tools/content_pipeline/pack/strings/legendary_relics.sv.json`.
3. Append `"legendary_relics.json"` to `EXTRA_CATALOG_FILES_ORDER` in `tools/content_pipeline/pack/build_pack.py`.
4. Run `build_pack.py` and `validate_pack.py`.
5. Add unit assertions in `BundledPackValidTest.kt` and equipped-avatar rendering coverage in `BundledCatalogRenderTest.kt`.

## Tests / verification
- `pytest tools/tests/test_pipelines.py`
- `python tools/content_pipeline/pack/validate_pack.py`
- `./gradlew :composeApp:testAndroidHostTest` (`BundledPackValidTest`, `ContentPackValidatorTest`)
- Instrumented on `emulator-5554`: `se.lixo.app.verify.BundledCatalogRenderTest`

## Open questions
None.
