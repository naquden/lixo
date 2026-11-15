# 061 — TikTok / meme-trend items as new LEGENDARY items

**Type**: feature

## Goal
Add 20 kid-friendly meme/trend homage items as `LEGENDARY` items into the content pack pipeline (`catalog/meme_trends.json` + `strings/meme_trends.sv.json`), ready to drop at `LEGENDARY` chest odds and publishable via `upload_pack.py`.

## Context
- Homage only: no real names, logos, creator likenesses, or copyrighted characters, and no crude/toilet humour.
- Swedish names and descriptions incorporating the requested trend phrases (`"+1000 aura"`, `"dags att låsa in"`, `"tung tung tung"`, `"ok, jag kommer"`, `"helt chill"`, `"biter lite"`, `"krispig!"`, `"…mums?"`, `"varför skulle jag lura dig?"`, `"jag blev så arg att jag kastade en fluga…"`, `"turn around…"`).

## Steps
1. Author `tools/content_pipeline/pack/catalog/meme_trends.json` with the 20 `LEGENDARY` (`pool: "standard"`, `ornament: "SPARKLE"`, `pattern: "NONE"`, `scale: 1.0`) items and custom vector layers.
2. Author `tools/content_pipeline/pack/strings/meme_trends.sv.json` with Swedish names and descriptions.
3. Append `"meme_trends.json"` to `EXTRA_CATALOG_FILES_ORDER` in `tools/content_pipeline/pack/build_pack.py`.
4. Rebuild `content_pack.json` and verify with `validate_pack.py` and `upload_pack.py --validate-only`.
5. Update `BundledPackValidTest.kt` and `BundledCatalogRenderTest.kt` to verify preview and equipped rendering on every avatar.

## Tests / verification
- `pytest tools/tests/test_pipelines.py`
- `python tools/content_pipeline/pack/validate_pack.py`
- `python tools/content_pipeline/pack/upload_pack.py --validate-only`
- `./gradlew :composeApp:testAndroidHostTest`
- Instrumented on `emulator-5554`: `se.lixo.app.verify.BundledCatalogRenderTest`

## Open questions
None.
