# 062 — Bump app version to 0.2.0 and add Room migration from 1-week-old schemas

- **Type**: feature
- **Goal**: Bump the user-visible app version to `0.2.0` on Android and iOS, and migrate `LixoDatabase` to version `8` with non-destructive migrations (`1..7 -> 8`) so installs from ~1 week ago (and `0.1.0`) upgrade cleanly without losing user data.

## Context

### 1. App version (`0.1.0` → `0.2.0`)
- Android: `androidApp/build.gradle.kts:21-22` sets `versionCode = 1` and `versionName = "0.1.0"`.
- iOS: `iosApp/iosApp/Info.plist:23-26` sets `CFBundleShortVersionString = 0.1.0` and `CFBundleVersion = 1`.
- Instrumented test: `androidApp/src/androidTest/kotlin/se/lixo/app/verify/AppVersionTest.kt` asserts `versionName == "0.1.0"` and `versionCode == 1L`.

### 2. Room database history from ~1 week ago (`2026-11-06` – `2026-11-10`)
- Between `2026-11-01` and `2026-11-09 07:04` (commit `2f19e59`), `LixoDatabase` evolved through schema versions `1` → `7`:
  - `v1` (`2889293`, Nov 1): initial 13 tables (`profiles`, `courses`, `levels`, `tasks`, `wardrobe_items`, `unlocked_inventory`, `level_progress`, `daily_activity_log`, `struggled_words_log`, `math_error_log`, `dictionary_entries`, `friends`, `app_settings`).
  - `v2` (`cfd4edd`, Nov 6): added `lexicon_meta`.
  - `v3` (`2a96ccb`, Nov 6): added `chestProgressHalfPoints` to `profiles`.
  - `v4` (`b003db2`, Nov 6): added `styleIndex`, `secondaryColorHex`, `pattern`, `ornament` to `wardrobe_items`.
  - `v5` (`e2c00bc`, Nov 7): added `achievementProgressJson`, `achievementCountedLevelIdsJson`, `unlockedAchievementIdsJson`, `pendingAchievementRewardIdsJson` to `profiles`.
  - `v6` (`f6eb3c4`, Nov 8): added `chestsSinceRarePlus`, `chestsSinceEpicPlus`, `chestsSinceLegendary` to `profiles`.
  - `v7` (`2f19e59`, Nov 9 morning): added `retired`, `minAppVersionCode` to `wardrobe_items`; created `wardrobe_catalog_meta`.
- On `2026-11-09 19:44` (commit `c817096`, plans 022 + 024), `LixoDatabase` was **reset to `version = 1`** with `.fallbackToDestructiveMigration(dropAllTables = true)` and `.fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)`:
  - Dropped `wardrobe_items` and `wardrobe_catalog_meta`.
  - Added `content_pack_meta` and `content_pack_chunks`.
  - Renamed `profiles.unlockedAvatarsCsv` (e.g. `"CAT,DOG"`) to `profiles.unlockedAvatarIdsCsv` (e.g. `"avatar_cat,avatar_dog"`).
  - Replaced `se.lixo.app.domain.model.AvatarAppearance(avatarType, primaryTintHex, eyeExpressionIndex, smileExpressionIndex, equippedItems)` with `se.lixo.app.domain.content.AvatarAppearance(avatarId, tintHex, eyeIndex, smileIndex, equipped)` inside `profiles.appearanceJson`.
- On `2026-11-10 14:07` (commit `8ba4be1`, plan 030 Friends), `version = 1` was **modified in place** (identity hash `6c1f1593ecd6f89cf625bad0b92fcc28` → `89a4c1d6b0ac96587255bbcf618da3a2`):
  - `profiles`: dropped `publicUsername`, added `nicknameJson TEXT DEFAULT NULL` and `friendCardId TEXT DEFAULT NULL`.
  - `friends`: replaced `(userId, username, appearanceJson, totalStars, addedAtEpochMillis)` with `(profileId, friendUid, friendCardId, nickJson, appearanceJson, label, addedAtEpochMillis, revealedAtEpochMillis)`.
  - Added `friend_removal_tombstones`.
  - `app_settings`: renamed `optionalCloudUserId` to `cloudUid`.

### 3. Why this causes data loss or crashes today
1. **Pre-022 installs (`v2..v7` from Nov 6–9 morning)**: Opening the current `version = 1` database triggers a **downgrade** (`7 → 1`) and `fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)` wipes all child profiles, stars, level progress, streaks, and unlocked items.
2. **Nov 9 evening installs (`c817096`, `v1` pre-030)**: Opening the current `version = 1` database sees the same version number (`1 == 1`) with a different `identityHash` and throws `IllegalStateException: Room cannot verify the data integrity` on first query.
3. **Legacy `appearanceJson` / `unlockedAvatarsCsv`**: Even if `profiles` rows are preserved across SQL migration from `v1..v7`, `ProfileMappers.kt` uses `ignoreUnknownKeys = true` and would silently ignore legacy JSON keys (`avatarType`, `equippedItems`, `eyeExpressionIndex`, `smileExpressionIndex`), resetting the child's chosen avatar and equipped items to defaults unless mapped.

## Steps

1. **Bump app version to `0.2.0`**:
   - `androidApp/build.gradle.kts`: change `versionName = "0.1.0"` to `versionName = "0.2.0"`. Keep `versionCode = 1` (see Open questions).
   - `iosApp/iosApp/Info.plist`: change `CFBundleShortVersionString` from `0.1.0` to `0.2.0`. Keep `CFBundleVersion` at `1`.
   - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/AppVersionTest.kt`: update the expected `versionName` to `"0.2.0"`.

2. **Bump `LixoDatabase` to `version = 8` and export `8.json`**:
   - `composeApp/src/commonMain/kotlin/se/lixo/app/data/local/LixoDatabase.kt`: change `version = 1` to `version = 8` and update the KDoc.
   - Copy `composeApp/schemas/se.lixo.app.data.local.LixoDatabase/1.json` to `composeApp/schemas/se.lixo.app.data.local.LixoDatabase/8.json` with `"version": 8` (and keep `1.json` for reference/Room schema history).

3. **Implement `LIXO_MIGRATIONS` (`1..7 → 8`) in `LixoMigrations.kt`**:
   - In `composeApp/src/commonMain/kotlin/se/lixo/app/data/local/LixoMigrations.kt`, define `MIGRATION_1_8`, `MIGRATION_2_8`, `MIGRATION_3_8`, `MIGRATION_4_8`, `MIGRATION_5_8`, `MIGRATION_6_8`, and `MIGRATION_7_8` (all delegating to a shared `migrateToV8(connection: SQLiteConnection)` function) and export them in `LIXO_MIGRATIONS`.
   - `migrateToV8(connection)` inspects existing table schemas via `PRAGMA table_info(...)` so it safely handles all historical schemas (`v1..v7` pre-022, `v1` from `022/024` commit `c817096`, and `v1` from `030+/0.1.0` commit `8ba4be1`):
     - **Drop removed pre-022 tables**:
       - `DROP TABLE IF EXISTS \`wardrobe_items\``
       - `DROP TABLE IF EXISTS \`wardrobe_catalog_meta\``
     - **Ensure added tables exist**:
       - `CREATE TABLE IF NOT EXISTS \`lexicon_meta\` (\`singletonId\` INTEGER NOT NULL, \`version\` INTEGER NOT NULL, \`entryCount\` INTEGER NOT NULL, PRIMARY KEY(\`singletonId\`))`
       - `CREATE TABLE IF NOT EXISTS \`content_pack_meta\` (\`id\` INTEGER NOT NULL, \`schema\` INTEGER NOT NULL, \`version\` INTEGER NOT NULL, \`sha256\` TEXT NOT NULL, \`chunkCount\` INTEGER NOT NULL, PRIMARY KEY(\`id\`))`
       - `CREATE TABLE IF NOT EXISTS \`content_pack_chunks\` (\`version\` INTEGER NOT NULL, \`idx\` INTEGER NOT NULL, \`data\` TEXT NOT NULL, PRIMARY KEY(\`version\`, \`idx\`))`
       - `CREATE TABLE IF NOT EXISTS \`friend_removal_tombstones\` (\`profileId\` TEXT NOT NULL, \`friendUid\` TEXT NOT NULL, \`myCardId\` TEXT NOT NULL, \`friendCardId\` TEXT NOT NULL, \`createdAtEpochMillis\` INTEGER NOT NULL, PRIMARY KEY(\`profileId\`, \`friendUid\`))`
     - **`friends` table**:
       - Query `PRAGMA table_info(\`friends\`)`. If `friendUid` is NOT in the column list (pre-030 schema with `userId`), `DROP TABLE IF EXISTS \`friends\`` and create the 030 `friends` table:
         `CREATE TABLE IF NOT EXISTS \`friends\` (\`profileId\` TEXT NOT NULL, \`friendUid\` TEXT NOT NULL, \`friendCardId\` TEXT NOT NULL, \`nickJson\` TEXT NOT NULL, \`appearanceJson\` TEXT NOT NULL, \`label\` TEXT, \`addedAtEpochMillis\` INTEGER NOT NULL, \`revealedAtEpochMillis\` INTEGER DEFAULT NULL, PRIMARY KEY(\`profileId\`, \`friendUid\`))`
       - If `friendUid` is already present (`030+` / `0.1.0`), leave `friends` as-is so all real friends and private labels survive.
     - **`app_settings` table**:
       - Query `PRAGMA table_info(\`app_settings\`)`. If `cloudUid` is NOT in the column list (pre-030 schema with `optionalCloudUserId`), rebuild via `app_settings_new`, copying `optionalCloudUserId` into `cloudUid`, drop `app_settings`, and rename `app_settings_new` to `app_settings`.
     - **`profiles` table**:
       - Query `PRAGMA table_info(\`profiles\`)`.
       - If `nicknameJson`, `friendCardId`, and `unlockedAvatarIdsCsv` are already present and `publicUsername` is absent (`030+` / `0.1.0`), `profiles` already has the exact v8 schema.
       - Otherwise, create `profiles_new` with the exact v8 DDL:
         `CREATE TABLE \`profiles_new\` (\`id\` TEXT NOT NULL, \`displayName\` TEXT NOT NULL, \`nicknameJson\` TEXT DEFAULT NULL, \`friendCardId\` TEXT DEFAULT NULL, \`ageYears\` INTEGER NOT NULL, \`tutorialCompleted\` INTEGER NOT NULL, \`tutorialSkippableByParent\` INTEGER NOT NULL, \`appearanceJson\` TEXT NOT NULL, \`unlockedAvatarIdsCsv\` TEXT NOT NULL, \`currentLevelOrder\` INTEGER NOT NULL, \`totalStars\` INTEGER NOT NULL, \`currentStreakDays\` INTEGER NOT NULL, \`bestStreakDays\` INTEGER NOT NULL, \`lastStreakDateIso\` TEXT, \`dailyReadingGoalMinutes\` INTEGER NOT NULL, \`dailyMathGoalProblems\` INTEGER NOT NULL, \`createdAtEpochMillis\` INTEGER NOT NULL, \`updatedAtEpochMillis\` INTEGER NOT NULL, \`chestProgressHalfPoints\` INTEGER NOT NULL, \`achievementProgressJson\` TEXT NOT NULL DEFAULT '{}', \`achievementCountedLevelIdsJson\` TEXT NOT NULL DEFAULT '{}', \`unlockedAchievementIdsJson\` TEXT NOT NULL DEFAULT '[]', \`pendingAchievementRewardIdsJson\` TEXT NOT NULL DEFAULT '[]', \`chestsSinceRarePlus\` INTEGER NOT NULL DEFAULT 0, \`chestsSinceEpicPlus\` INTEGER NOT NULL DEFAULT 0, \`chestsSinceLegendary\` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(\`id\`))`
       - Copy all rows from `profiles` into `profiles_new` (using existing columns when present in `PRAGMA table_info(\`profiles\`)` or their defaults `NULL`, `0`, `'{}'`, `'[]'`), then transform each migrated row's `unlockedAvatarIdsCsv` and `appearanceJson` to the 022+ format, drop `profiles`, and rename `profiles_new` to `profiles`.

4. **Legacy `appearanceJson` and `unlockedAvatarsCsv` conversion (`ProfileMappers.kt` & migration)**:
   - Add a pure helper in `ProfileMappers.kt` (also called during `migrateToV8` or when decoding `ProfileEntity.toDomain()`):
     - `normalizeUnlockedAvatarIdsCsv(csv: String)` / `decodeUnlockedAvatarIds(csv: String)`: maps legacy `AvatarType` tokens (`CAT` → `avatar_cat`, `DOG` → `avatar_dog`, `KNIGHT` → `avatar_knight`, `PRINCESS` → `avatar_princess`, `WIZARD` → `avatar_wizard`, `WITCH` → `avatar_witch`), while passing through already-prefixed IDs (`avatar_*`).
     - `decodeAppearanceJson(json: String)`: if the JSON contains legacy pre-022 keys (`"avatarType"`, `"equippedItems"`, `"eyeExpressionIndex"`, `"smileExpressionIndex"`, or `"primaryTintHex"`) and not `"avatarId"`, decode into a `@Serializable internal data class LegacyAvatarAppearance` and convert to `AvatarAppearance(avatarId = mapLegacyAvatarType(avatarType), tintHex = primaryTintHex?.takeIf { it != 0xFFF5A623L }, eyeIndex = eyeExpressionIndex, smileIndex = smileExpressionIndex, equipped = equippedItems)`.

5. **Remove destructive migration fallbacks on Android and iOS**:
   - `composeApp/src/androidMain/kotlin/se/lixo/app/platform/PlatformAndroid.kt`: remove `.fallbackToDestructiveMigration(dropAllTables = true)` and `.fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)` from `buildLixoDatabase`.
   - `composeApp/src/iosMain/kotlin/se/lixo/app/platform/PlatformIos.kt`: remove `.fallbackToDestructiveMigration(dropAllTables = true)` and `.fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)` from `createPlatformLixoDatabase`.

## Tests / verification

- **commonTest (`ProfileStoreTest.kt`)**:
  - `legacyV7ProfileEntity_decodesAvatarTypeEquippedItemsAndUnlockedAvatars`: verifies that a `ProfileEntity` carrying pre-022 `appearanceJson` (`{"avatarType":"DOG","primaryTintHex":4294288931,"eyeExpressionIndex":2,"smileExpressionIndex":1,"equippedItems":{"HAT":"item_hat_1"}}`) and `unlockedAvatarIdsCsv = "CAT,DOG,KNIGHT"` decodes to `AvatarAppearance(avatarId = "avatar_dog", tintHex = null, eyeIndex = 2, smileIndex = 1, equipped = mapOf(EquipmentSlot.HAT to "item_hat_1"))` and `unlockedAvatarIds = setOf("avatar_cat", "avatar_dog", "avatar_knight")`.
  - `legacyV7ProfileEntity_customTintHex_isPreserved`: verifies a non-default `primaryTintHex` is preserved as `tintHex`.
- **Instrumented (`emulator-5554`)**:
  - `se.lixo.app.verify.AppVersionTest`: asserts `versionName == "0.2.0"` and `versionCode == 1L`.
  - `se.lixo.app.verify.DatabaseMigrationTest` (new):
    1. `migrateFromV7_preservesProfileInventoryLevelProgressAndSettings`: creates a real SQLite DB with the exact `v7` schema (`2f19e59`, `PRAGMA user_version = 7`), inserts a profile with legacy `unlockedAvatarsCsv = "CAT,DOG"` and legacy `appearanceJson`, `unlocked_inventory` rows, `level_progress` rows, `wardrobe_items` rows, and `app_settings` with `optionalCloudUserId`; opens it via `createAndroidProfileStore(ctx, dbName)` (Room v8) and asserts profile fields, converted `AvatarAppearance`, unlocked avatar IDs, unlocked items, level progress, and `cloudUid` all survive intact.
    2. `migrateFromV1Pre030_preservesProfileAndContentPackCache`: creates a real SQLite DB with the Nov 9 `c817096` `v1` schema (`PRAGMA user_version = 1`, `publicUsername` on `profiles`, old `friends` table, `optionalCloudUserId` on `app_settings`), opens it via Room v8 without throwing an identity-hash error, and asserts profile and `cloudUid` survive.
    3. `migrateFromV1Post030_preservesProfileFriendsAndTombstones`: creates a real SQLite DB with the `0.1.0` (`8ba4be1`) `v1` schema (`PRAGMA user_version = 1`), inserts a profile, a friend with a private `label`, and a `friend_removal_tombstones` row, opens it via Room v8, and asserts everything is preserved.
  - Regression: `se.lixo.app.verify.ProfilePersistenceTest`.
- **Build & iOS**:
  - `./gradlew :composeApp:testAndroidHostTest :androidApp:assembleDebug` and `./gradlew :composeApp:compileKotlinIosSimulatorArm64`.

## Open questions

- Keep `versionCode = 1` / `CFBundleVersion = 1` (same as plan 048) or bump to `2`? This plan keeps `1` unless `0.1.0` with build number `1` was already uploaded to Play Console / App Store Connect.
