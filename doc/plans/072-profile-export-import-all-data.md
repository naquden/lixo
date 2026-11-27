# 072 — Include all user profile data in profile export and import

**Type**: feature

**Goal**: Include all per-profile user data during profile export and import — specifically friends (and `friendCardId` / removal tombstones), struggled words ("Ord att öva på"), math challenges/errors ("Matteutmaningar"), and daily activity logs shown on the Parent Dashboard — and persist the pedagogical/activity logs to Room so they survive app restarts as well as export/import.

## Context

- **Backup DTOs & serialization**: `composeApp/src/commonMain/kotlin/se/lixo/app/data/local/ProfileBackup.kt:20-270`.
  - `ProfileBackup` (`:95-104`) currently exports `format`, `schemaVersion = 1`, `exportedAtEpochMillis`, `appVersionCode`, `firebaseUid` (070), `profile` (`BackupProfile`, which omits `friendCardId`), `levelProgress`, and `unlockedItems`.
  - `backupJson` (`:116-120`) uses `ignoreUnknownKeys = true` and `encodeDefaults = true`, so adding nullable fields with default `null` keeps `PROFILE_BACKUP_SCHEMA_VERSION = 1` backward-compatible with legacy v1 backups.
- **Export & import logic**: `composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt:683-807`.
  - `buildProfileBackup` (`:683-707`) omits `dailyActivity`, `struggledWords`, `mathErrors`, `friends`, `friendRemovalTombstones`, and `friendCardId`.
  - `importProfileBackup` (`:725-807`) explicitly leaves `_friendsByProfile`, tombstones, `_dailyActivityByProfile`, `_struggledWordsByProfile`, and `_mathErrorsByProfile` untouched, and forces `friendCardId = null` on `ImportMode.AS_NEW`.
- **Parent Dashboard data** (`composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/parent/ParentGateAndDashboardScreen.kt:88-96`):
  - Renders `dailyActivity` (2x2 reading/math metric tiles, `:403-456`), `struggledWords` (`:620-678`), `mathErrors` (`:682-732`), and `friends` (`:736-790`), alongside `activeProfile` goals/name/streak/stars.
- **Room entities & gap in persistence**:
  - `Entities.kt:101-141` already defines `DailyActivityEntity` (`daily_activity_log`), `StruggledWordEntity` (`struggled_words_log`), and `MathErrorEntity` (`math_error_log`), and `Daos.kt:90-112` has `upsertDailyActivity`, `upsertStruggledWord`, and `insertMathError`.
  - However, `ProfileStore` (`ProfileStore.kt:30-67`) does **not** yet expose load/save/replace methods for these three tables, and `Repositories.kt:809-869` (`saveDailyActivity`, `logStruggledWord`, `logMathError`) currently only updates in-memory `StateFlow`s — meaning those logs are lost on app restart even without export/import.
  - Note: `DailyActivityRecord` (`Models.kt:385-395`) has `geographyTasksCompleted: Int = 0`, which is currently missing from `DailyActivityEntity` (`Entities.kt:101-111`). Adding it requires a Room schema bump `8 -> 9` with an explicit non-destructive `MIGRATION_8_9` in `LixoMigrations.kt`.
- **Friends & cloud identity**:
  - `FriendEntity` and `FriendRemovalTombstoneEntity` (`Entities.kt:167-197`) are already persisted via `ProfileStore` (`ProfileStore.kt:50-62`).
  - Note on `ensureCloudIdentity()` (`Repositories.kt:899-947`): when the imported `firebaseUid` matches the device's Firebase Auth uid, restored friends and `friendCardId` remain active. If imported onto a different device with a different live Firebase Auth uid, `ensureCloudIdentity()`'s mismatch check (`resetLostCloudIdentity()`) will clear cloud-bound friend state once it verifies against Firebase Auth.
- **UI strings & docs**:
  - `LixoStrings.kt:230-251` (`parentBackupNote`, `parentBackupRestoreBody`) currently state that friends are excluded / kept on device.
  - `doc/project.md:139,207` state that backups exclude friends/friend cards.
- **Existing tests**:
  - `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileBackupTest.kt` (note: `export_stripsFriendCardIdAndHasNoFriends` at `:161` asserts the old exclusion behavior and must be updated).
  - `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileImportTest.kt` (`FakeProfileStore` lives in `ProfileStoreTest.kt:36`).
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ProfileBackupTest.kt` (note: `:221` asserts `!saved.contains("friendCardId")`, and `BackupTestHost` at `:146-148` currently passes `emptyMap()`/`emptyList()` for `dailyActivity`, `struggledWords`, `mathErrors` instead of collecting from `repo`).
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/DatabaseMigrationTest.kt` (verifies Room migrations).

## Steps

1. **Room schema v9 for `DailyActivityEntity.geographyTasksCompleted`** (`Entities.kt`, `LixoDatabase.kt`, `LixoMigrations.kt`):
   - Add `@ColumnInfo(defaultValue = "0") val geographyTasksCompleted: Int = 0` to `DailyActivityEntity` (`Entities.kt:101-111`).
   - Bump `LixoDatabase` `version = 8` → `version = 9` (`LixoDatabase.kt:33`).
   - In `LixoMigrations.kt`, add `MIGRATION_8_9` (checks `tableColumns("daily_activity_log")` and executes `ALTER TABLE daily_activity_log ADD COLUMN geographyTasksCompleted INTEGER NOT NULL DEFAULT 0` if absent), and append `MIGRATION_8_9` to `LIXO_MIGRATIONS`.
   - Also update `migrateToV8` (or let Room chain `1..7 -> 8 -> 9` via `LIXO_MIGRATIONS`, which Room handles automatically when `MIGRATION_8_9` is registered).

2. **DAO, Mappers, and `ProfileStore` support for daily activity, struggled words, math errors, and atomic friend/tombstone replacement**:
   - `Daos.kt`:
     - Daily activity: add `getAllDailyActivity(): List<DailyActivityEntity>`, `deleteDailyActivityForProfile(profileId: String)`, `upsertDailyActivityList(rows: List<DailyActivityEntity>)`, and `@Transaction suspend fun replaceDailyActivity(profileId: String, rows: List<DailyActivityEntity>)`.
     - Struggled words: add `getAllStruggledWords(): List<StruggledWordEntity>`, `deleteStruggledWordsForProfile(profileId: String)`, `upsertStruggledWords(rows: List<StruggledWordEntity>)`, and `@Transaction suspend fun replaceStruggledWords(profileId: String, rows: List<StruggledWordEntity>)`.
     - Math errors: add `getAllMathErrors(): List<MathErrorEntity>`, `deleteMathErrorsForProfile(profileId: String)`, `insertMathErrors(rows: List<MathErrorEntity>)`, and `@Transaction suspend fun replaceMathErrors(profileId: String, rows: List<MathErrorEntity>)`.
     - Friends & tombstones: add `deleteFriendsForProfile(profileId: String)`, `insertFriends(friends: List<FriendEntity>)`, `@Transaction suspend fun replaceFriends(profileId: String, friends: List<FriendEntity>)`, `deleteFriendRemovalTombstonesForProfile(profileId: String)`, `insertFriendRemovalTombstones(rows: List<FriendRemovalTombstoneEntity>)`, and `@Transaction suspend fun replaceFriendRemovalTombstones(profileId: String, rows: List<FriendRemovalTombstoneEntity>)`.
   - `ProfileMappers.kt`:
     - Add `DailyActivityRecord.toEntity()` / `DailyActivityEntity.toDomain()`.
     - Add `StruggledWordLog.toEntity()` / `StruggledWordEntity.toDomain()`.
     - Add `MathErrorLog.toEntity()` / `MathErrorEntity.toDomain()` (resolve `problemTypeId` via `MathProblemType.entries.firstOrNull { it.id == problemTypeId || it.name == problemTypeId } ?: MathProblemType.ADDITION`).
   - `ProfileStore.kt` & `RoomProfileStore` (and `FakeProfileStore` in `ProfileStoreTest.kt`):
     - Add:
       - `loadDailyActivity(): List<DailyActivityRecord>`, `saveDailyActivity(record: DailyActivityRecord)`, `replaceDailyActivity(profileId: String, rows: List<DailyActivityRecord>)`
       - `loadStruggledWords(): List<StruggledWordLog>`, `saveStruggledWord(log: StruggledWordLog)`, `replaceStruggledWords(profileId: String, rows: List<StruggledWordLog>)`
       - `loadMathErrors(): List<MathErrorLog>`, `saveMathError(log: MathErrorLog)`, `replaceMathErrors(profileId: String, rows: List<MathErrorLog>)`
       - `replaceFriends(profileId: String, friends: List<FriendProfile>)`
       - `replaceFriendRemovalTombstones(profileId: String, tombstones: List<FriendRemovalTombstone>)`

3. **Persist daily activity, struggled words, and math errors in `LixoRepository`** (`Repositories.kt`):
   - In `loadPersistedProfiles(store)` (`:271-373`), load `store.loadDailyActivity()`, `store.loadStruggledWords()`, and `store.loadMathErrors()` (with the same `runCatching` fallback pattern as `loadLevelProgress`), and merge them into `_dailyActivityByProfile`, `_struggledWordsByProfile` (sorted by `encounterCount` desc, `lastEncounteredEpochMillis` desc), and `_mathErrorsByProfile` (sorted by `timestampEpochMillis` desc), keeping in-memory entries ahead of persisted rows on conflict.
   - In `saveDailyActivity` (`:809-815`), enqueue `saveDailyActivity(record)`.
   - In `logStruggledWord` (`:817-846`), capture the upserted `StruggledWordLog` and enqueue `saveStruggledWord(saved)`.
   - In `logMathError` (`:848-869`), enqueue `saveMathError(entry)`.

4. **Extend `ProfileBackup` DTOs** (`ProfileBackup.kt`):
   - Keep `PROFILE_BACKUP_SCHEMA_VERSION = 1`.
   - Add `val friendCardId: String? = null` to `BackupProfile` (`:45-71`), map it in `ChildProfile.toBackupProfile()` and `BackupProfile.toChildProfile()`.
   - Add `@Serializable` DTOs:
     - `BackupDailyActivity(calendarDateIso, readingSecondsCompleted = 0, readingTasksCompleted = 0, mathProblemsCompleted = 0, mathTasksCompleted = 0, englishTasksCompleted = 0, geographyTasksCompleted = 0, wordsReadCount = 0)`
     - `BackupStruggledWord(id, wordNormalized, syllables, levelId, encounterCount = 1, lastEncounteredEpochMillis = 0L)`
     - `BackupMathError(id, problemType: String, problemPrompt, wrongAttemptsCount = 0, hintsUsedCount = 0, timestampEpochMillis = 0L)` (store `problemType` as `String` so an unknown future `MathProblemType` doesn't break backup decoding)
     - `BackupFriend(userId, cardId, nick: Nickname, appearance: BackupAppearance = BackupAppearance(), label: String? = null, addedAtEpochMillis = 0L, revealedAtEpochMillis: Long? = null)`
     - `BackupFriendRemovalTombstone(friendUid, myCardId, friendCardId, createdAtEpochMillis = 0L)`
   - Add nullable fields (default `null` for legacy v1 backward compatibility) to `ProfileBackup` (`:95-104`):
     - `val dailyActivity: List<BackupDailyActivity>? = null`
     - `val struggledWords: List<BackupStruggledWord>? = null`
     - `val mathErrors: List<BackupMathError>? = null`
     - `val friends: List<BackupFriend>? = null`
     - `val friendRemovalTombstones: List<BackupFriendRemovalTombstone>? = null`
   - Add `.toBackup()` / `.toDomain(profileId)` mappers for each new DTO (re-keying `id`/`profileId` cleanly where applicable; for `BackupMathError`, resolve `problemType` by `name` or `id` with fallback to `MathProblemType.ADDITION`).

5. **Include all data in `buildProfileBackup` and restore in `importProfileBackup`** (`Repositories.kt:683-807`):
   - In `buildProfileBackup(profileId, appVersionCode)`:
     - Always populate non-null lists (even if empty):
       - `dailyActivity = _dailyActivityByProfile.value[profileId].orEmpty().values.sortedBy { it.calendarDateIso }.map { it.toBackup() }`
       - `struggledWords = _struggledWordsByProfile.value[profileId].orEmpty().map { it.toBackup() }`
       - `mathErrors = _mathErrorsByProfile.value[profileId].orEmpty().map { it.toBackup() }`
       - `friends = _friendsByProfile.value[profileId].orEmpty().map { it.toBackup() }`
       - `friendRemovalTombstones = loadTombstonesFor(profileId).map { it.toBackup() }`
   - In `importProfileBackup(backup, mode)`:
     - **`friendCardId` & `nickname`**:
       - On `AS_NEW`: restore `friendCardId = backup.profile.friendCardId?.takeIf { it.isNotBlank() }` and `nickname = backup.profile.nickname`.
       - On `REPLACE_EXISTING`: if `backup.friends != null` or `backup.profile.friendCardId != null`, use `backup.profile.friendCardId?.takeIf { it.isNotBlank() } ?: existing!!.friendCardId` and `backup.profile.nickname ?: existing!!.nickname`; for legacy v1 backups where both `backup.friends == null` and `backup.profile.friendCardId == null`, keep existing behavior (`existing!!.friendCardId` and `existing.nickname` when `existing.friendCardId != null`).
     - **`dailyActivity`** (when `backup.dailyActivity != null`):
       - Filter non-blank `calendarDateIso`, distinct by `calendarDateIso`, map to `DailyActivityRecord(profileId = restored.id, ...)`, update `_dailyActivityByProfile`, enqueue `replaceDailyActivity(restored.id, rows)`.
     - **`struggledWords`** (when `backup.struggledWords != null`):
       - Filter non-blank `wordNormalized`, distinct by `wordNormalized.lowercase()`, map to `StruggledWordLog(id = it.id.ifBlank { "sw_${restored.id}_${it.wordNormalized.lowercase()}" }, profileId = restored.id, ...)`, sort by `encounterCount` desc / `lastEncounteredEpochMillis` desc, update `_struggledWordsByProfile`, enqueue `replaceStruggledWords(restored.id, rows)`.
     - **`mathErrors`** (when `backup.mathErrors != null`):
       - Filter non-blank `problemPrompt`, distinct by `id`, map to `MathErrorLog(id = it.id.ifBlank { "me_${restored.id}_${it.timestampEpochMillis}" }, profileId = restored.id, ...)`, sort by `timestampEpochMillis` desc, update `_mathErrorsByProfile`, enqueue `replaceMathErrors(restored.id, rows)`.
     - **`friends`** (when `backup.friends != null`):
       - Filter non-blank `userId` and `cardId`, distinct by `userId`, sanitize each friend's `appearance` against `active` content pack (unknown `avatarId` → `active.defaultAvatar.id`, unknown slot names dropped; do **not** filter equipped items against local `_unlockedItemIds` since friends can wear items the local child hasn't unlocked).
       - Update `_friendsByProfile` for `restored.id` and enqueue `replaceFriends(restored.id, restoredFriends)`.
     - **`friendRemovalTombstones`** (when `backup.friendRemovalTombstones != null`):
       - Filter non-blank `friendUid`, distinct by `friendUid`, map to `FriendRemovalTombstone(profileId = restored.id, ...)`.
       - Update `pendingRemovalsByProfile[restored.id]` and `_tombstonedUidsByProfile`, enqueue `replaceFriendRemovalTombstones(restored.id, restoredTombstones)`.
     - Update the KDoc on `importProfileBackup` to reflect the full backup/restore semantics and legacy v1 fallback.

6. **Update Parent Dashboard copy & docs** (`LixoStrings.kt`, `doc/project.md`):
   - `LixoStrings.kt:230-231` (`parentBackupNote`): update copy to state that the backup includes the full profile (nivåer, stjärnor, avatar, föremål, kompisar och statistik/loggar), removing `"Kompisar följer inte med."`.
   - `LixoStrings.kt:244-251` (`parentBackupRestoreBody`): when `replaces == true`, remove `"Kompisar på den här enheten behålls."` and clarify that existing profile data is replaced.
   - `doc/project.md:139,207`: update backup documentation to reflect that all profile data (including friends, `friendCardId`, daily activity, struggled words, and math errors) is included in user-exported backup files.

## Tests / verification

**commonTest**
- `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileBackupTest.kt`:
  - Update `sampleBackup()` to populate `friendCardId`, `dailyActivity`, `struggledWords`, `mathErrors`, `friends`, and `friendRemovalTombstones`; assert all round-trip cleanly in `roundTrip_encodeDecode_preservesAllFields`.
  - Replace `export_stripsFriendCardIdAndHasNoFriends` with `export_includesFriendCardIdFriendsAndLogs`.
  - Add `decode_legacyV1BackupWithoutNewFields_defaultsToNull`: verify a legacy v1 JSON omitting `friendCardId`, `friends`, `dailyActivity`, `struggledWords`, `mathErrors`, and `friendRemovalTombstones` decodes cleanly with `null` for those fields.
  - Add `decode_unknownMathProblemType_fallsBackSafely`: verify an unrecognized `problemType` string does not fail decode.
- `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileImportTest.kt`:
  - Add `exportAndImportAsNew_restoresFriendsLogsActivityAndCardId`: seed a profile with `friendCardId`, friends (including private `label` and `revealedAtEpochMillis`), friend removal tombstones, `DailyActivityRecord` (including `geographyTasksCompleted`), `StruggledWordLog`, and `MathErrorLog`; export, import into a fresh repo/store, reopen a third repo over the same store, and assert every collection + `friendCardId` survived round-trip and persistence.
  - Add `importReplace_replacesFriendsAndLogsFromBackup`: verify `REPLACE_EXISTING` with a new backup replaces local friends, struggled words, math errors, and daily activity with the backup's contents.
  - Add `importReplace_legacyBackupWithNullFriends_keepsLocalFriendsAndCardId`: verify importing a legacy v1 backup (`friends = null`, `friendCardId = null`) still preserves existing local friends and `friendCardId`.
  - Add `import_friendWithUnknownAvatar_fallsBackToDefaultWithoutFilteringItems`: verify friend appearance sanitization keeps items not in local `_unlockedItemIds`.
- `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileStoreTest.kt`:
  - Add tests verifying `saveDailyActivity`, `logStruggledWord`, and `logMathError` persist to `ProfileStore` and reload into a fresh `LixoRepository`.
- Run `./gradlew :composeApp:testAndroidHostTest` and `./gradlew :composeApp:compileKotlinIosSimulatorArm64`.

**Instrumented** (`androidApp/src/androidTest/kotlin/se/lixo/app/verify/ProfileBackupTest.kt`, `se.lixo.app.verify.ProfileBackupTest`, and `se.lixo.app.verify.DatabaseMigrationTest`)
- Update `BackupTestHost` in `ProfileBackupTest.kt` to collect `dailyActivityByProfile`, `struggledWordsByProfile`, and `mathErrorsByProfile` from `repo` and pass them into `ParentGateAndDashboardScreen` (instead of `emptyMap()`/`emptyList()`).
- Update `seedElla` (or add a dedicated test `exportAndImport_restoresFriendsMathErrorsStruggledWordsAndActivity`) to seed a friend (with private label), a struggled word, a math error, and daily activity; export via UI, assert the JSON contains all of them (removing the old `assertFalse(picker.saved!!.contains("friendCardId"))`), import into `TEST_DB_FRESH`, assert the Parent Dashboard displays the restored friend, struggled word, math error, and reading/math metrics, and verify they still appear after reopening a fresh `LixoRepository` on `TEST_DB_FRESH`.
- Add a `v8 -> v9` migration test in `DatabaseMigrationTest` verifying `daily_activity_log` gains `geographyTasksCompleted = 0` without losing existing rows.
- Run: `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.ProfileBackupTest,se.lixo.app.verify.DatabaseMigrationTest`.

## Open questions

- **Cross-device friend sync after import**: Because Firestore security rules key `friend_cards/{cardId}` and reader subcollections to the live Firebase Auth UID, importing a backup onto a *different* device with a different anonymous Firebase Auth UID will restore the friends list and `friendCardId` locally immediately, but `ensureCloudIdentity()`'s existing mismatch guard (`resetLostCloudIdentity()`) will clear cloud-bound friend state if/when Firebase Auth signs in with a different UID on that device. On the same device (or if Firebase Auth retains the same UID), everything continues syncing seamlessly. If imported friends should instead remain visible read-only on a different device even when the Auth UID differs, clarify before implementation.
