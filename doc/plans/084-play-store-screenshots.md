# 084 — Play Store screenshots on the Saga mock profile

## Type
feature

## Goal
Produce a curated set of phone screenshots for the Google Play listing, captured on the Pixel 10 emulator, driven by an enriched mock "Saga" profile that shows the app in active, mid-game use (not the sparse debug seed, not the outdated Nov 2026 captures that stop at the reading mode-picker).

## Context
- [androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/DummyData.kt](androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/DummyData.kt) builds `populatedRepository()`: mid-game Saga with levels 1–12 done, 14 wardrobe items unlocked (`items.take(14)`), two friends, parent logs. No geography progress.
- [androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/ScreenshotTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/ScreenshotTest.kt) + [tools/screenshots/capture_screenshots.sh](tools/screenshots/capture_screenshots.sh): existing broad capture flow. `readingLevel`/`mathLevel`/`englishLevel` render the level **start** screen ("Hur vill du läsa?") via `renderLevel()`, never the live gameplay.
- `.gitignore` line 52 (`screenshots/`) matches any directory named `screenshots` at any depth, so `androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/*` (including `DummyData.kt`, `ScreenshotTest.kt`) is untracked. `FEATURES.md` line 167 already records an instrumented run blocked by this.
- Reference for driving gameplay past the start screen: [androidApp/src/androidTest/kotlin/se/lixo/app/verify/ReadingLastWordFallbackTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/ReadingLastWordFallbackTest.kt) clicks `"STARTA LÄSNING"` then advances `compose.mainClock`.
- Reference for geography: `GeographyFlagChallengeTest` and `GeographyMapChallengeTest` render `MathActivityScreen` directly with `level_161` (flags, fixed `choiceSeed = 37L`) and `level_191`/`level_192`/`level_206` (map, waits via `awaitMapLoaded` on `MATH_MAP_LOADING_TAG`). `CountryMapPicker` tags: `MAP_COUNTRY_TAG_PREFIX`, `MAP_PICKER_TAG` (`ui/components/geo/CountryMapPicker.kt`).
- `LixoStrings.kt`: `NAV_AVATAR`, `NAV_TROPHIES`, `NAV_PARENT_SETTINGS`, `MAP_PLAY_LEVEL_BTN = "Starta bana"`, `AVATAR_MAP_DRESS_UP_BTN`, course chip labels `course_geo_1 -> "Flaggor"`, `course_geo_2 -> "Kartan"`.
- Device: Pixel 10 emulator, serial `emulator-5554`, per `CLAUDE.md` always-applied rules. Screen size `1080×2424` (a valid Play Store phone screenshot size).

## Steps

### 1. Track the screenshot test helpers
- Edit `.gitignore` line 52 from `screenshots/` to `/screenshots/` so only the repo-root output directory is ignored, not the nested `androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/` source package.
- `git add -f` the two existing files if they were already excluded from a prior commit (`DummyData.kt`, `ScreenshotTest.kt`) so they land in the commit for this task.

### 2. Enrich `DummyData.populatedRepository()` for store-quality frames
In `androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/DummyData.kt`:
- Replace `repo.content.active.value.items.take(14)` with a curated selection: take the first 2 items per `EquipmentSlot` from each of `Rarity.EPIC` and `Rarity.LEGENDARY` (fall back to `COMMON`/`RARE` if a slot has none at that rarity), so the equipped look is visually distinctive instead of all-common. Equip one item per slot as today.
- After the existing `level_1..12` Swedish/math progress loop, add geography progress: look up `repo.levels.value` entries whose `courseId` is `course_geo_1` (Flaggor) and `course_geo_2` (Kartan) via `BalanceConfig.PARALLEL_TRACK_COURSE_IDS`, and mark the first 8 levels of each with `saveLevelProgress` (2–3 stars), so both the world card progress counter and the Flaggor/Kartan switcher show real completed nodes with stars.
- Leave friends, daily activity, struggled words, math errors unchanged.

### 3. Add `PlayStoreScreenshotTest`
Create `androidApp/src/androidTest/kotlin/se/lixo/app/verify/PlayStoreScreenshotTest.kt` (FQCN `se.lixo.app.verify.PlayStoreScreenshotTest`), following the `setUp`/appops/`shot()` pattern from `ScreenshotTest.kt` (import `DummyData` from `se.lixo.app.screenshots`), writing PNGs to `Downloads/lixo_screenshots/play_store/` (clear old files first).

Shots, in order:
1. `01_campaign_map` — `compose.setContent { LixoApp(repository = DummyData.populatedRepository()) }`, click `MAP_PLAY_LEVEL_BTN` to leave profile select, shot.
2. `02_reading_story` — render `ReadingActivityScreen` directly for `level_1` the same way `ScreenshotTest.renderLevel`/`Gameplay` does, click `"STARTA LÄSNING"`, `compose.mainClock.autoAdvance = false`, advance ~2000 ms so a few words are highlighted, shot (mid-story, not the mode picker).
3. `03_math_question` — render `MathActivityScreen` for `level_2`, click `"STARTA"`-equivalent start action if present (check `MathActivityScreen`'s own start gate; if math has no separate start screen, shot directly after `setContent` once `waitForIdle()`), shot showing a live question with choices.
4. `04_english_question` — same as above for `level_5` (English).
5. `05_flags` — render `MathActivityScreen` for `level_161` with `choiceSeed = 37L` (mirrors `GeographyFlagChallengeTest`), shot showing the flag question and choice cards.
6. `06_world_map` — render `MathActivityScreen` for `level_191` (or `level_192`), await map load via the same `awaitMapLoaded` helper pattern as `GeographyMapChallengeTest`, shot showing `CountryMapPicker`.
7. `07_wardrobe` — full `LixoApp` flow: `NAV_AVATAR` → `AVATAR_MAP_DRESS_UP_BTN`, shot showing the curated equipped gear from step 2.
8. `08_friends` — from the Avatar tab (Kompisbyn village view, before "Dress up"), shot showing the two seeded friends.

Use `compose.mainClock.autoAdvance = false` plus manual `advanceTimeBy` wherever SPARKLE/GLOW infinite animations would otherwise hang `waitForIdle()` (same caveat as plan 009).

Add one lightweight assertion per shot (e.g. `onNodeWithText` or tag exists) so a broken screen fails the test instead of silently capturing a blank/error frame.

### 4. Capture script
Add `tools/screenshots/capture_play_store.sh`, modeled on `capture_screenshots.sh` but:
- Hardcode `ANDROID_SERIAL=emulator-5554` (export it) instead of relying on whatever `adb get-state` finds, since multiple devices are listed in this environment.
- Remote dir `/sdcard/Download/lixo_screenshots/play_store`.
- Gradle invocation includes `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.PlayStoreScreenshotTest`.
- Pulls to `$ROOT/screenshots/play-store/` (default arg, overridable), still covered by the now-root-only `/screenshots/` gitignore rule.

### 5. Run and verify
- Ensure `emulator-5554` is up and unlocked (PIN `111111` per `CLAUDE.md`).
- Run `tools/screenshots/capture_play_store.sh`.
- Open each of the 8 PNGs and visually confirm: Saga's name visible where relevant, live story text with highlighting (not the mode picker), a live math/English question, a flag question, a loaded country map, the curated equipped wardrobe look, and the two friends on Kompisbyn.

## Tests / verification
- New instrumented test: `se.lixo.app.verify.PlayStoreScreenshotTest` (8 shots, each with an existence assertion).
- Run: `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.PlayStoreScreenshotTest`
- Regression: `se.lixo.app.screenshots.ScreenshotTest` (still works against the enriched `DummyData`), `GeographyCourseSwitcherTest`, `GeographyFlagChallengeTest`, `GeographyMapChallengeTest` (enriched Saga must not break their own seeded progress expectations — they build their own repos/progress maps, not `DummyData.populatedRepository()`, so no conflict expected).
- Host: no production `commonMain` behavior changes (only test helpers + `.gitignore`); still run `:composeApp:testAndroidHostTest` as a safety net since `DummyData.kt` references `BalanceConfig` constants.
- Manual: open the 8 pulled PNGs at `screenshots/play-store/` and eyeball them against the shot list above.

## Open questions
None.
