# 070 — Include Firebase user ID in profile export and import

**Type**: feature

**Goal**: Include the device's Firebase user ID (`cloudUid`) in exported profile backup files (`ProfileBackup`) and restore it to local state/Room on profile import.

## Context

- Backup schema & serialization: `composeApp/src/commonMain/kotlin/se/lixo/app/data/local/ProfileBackup.kt:95-103` (`ProfileBackup`), `:115-152` (`backupJson`, `encodeProfileBackup`, `decodeProfileBackup`). Currently `ProfileBackup` has `format`, `schemaVersion = 1`, `exportedAtEpochMillis`, `appVersionCode`, `profile`, `levelProgress`, and `unlockedItems`. `backupJson` uses `ignoreUnknownKeys = true` and `encodeDefaults = true`, so adding a nullable top-level field with default `null` is backward-compatible with existing `schemaVersion = 1` files.
- Firebase user ID storage:
  - Room `AppSettingsEntity.cloudUid: String?` (`composeApp/src/commonMain/kotlin/se/lixo/app/data/local/Entities.kt:235`), loaded/saved via `ProfileStore.loadCloudUid()` / `ProfileStore.saveCloudUid(uid: String)` (`ProfileStore.kt:65-66`, `RoomProfileStore` `:160-169`).
  - Repository state: `LixoRepository._cloudUid` / `cloudUid: StateFlow<String?>` (`composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt:183-184`), `cloudUidVerified: Boolean` (`:212`), loaded in `loadPersistedProfiles()` (`:324`), verified/updated in `ensureCloudIdentity()` (`:882-901`). Also `_privacySettings.value.optionalCloudUserId` (`:94`).
  - Firebase Auth access: `CloudSyncGateway` (`composeApp/src/commonMain/kotlin/se/lixo/app/data/remote/FirebaseSyncService.kt:133-168`) and `FirebaseSyncService.ensureSignedIn()` (`:492-503`). There is currently no non-network getter for `authInstance.currentUser?.uid`.
- Export & import implementation:
  - `LixoRepository.buildProfileBackup(profileId, appVersionCode)` (`Repositories.kt:682-703`) currently omits `cloudUid`.
  - `LixoRepository.importProfileBackup(backup, mode)` (`Repositories.kt:719-790`) explicitly documents at `:710-711` that it never touches `_cloudUid`, `friends`, or `tombstones`.
- Existing tests:
  - `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileBackupTest.kt` (encode/decode round-trip and validation).
  - `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileImportTest.kt` (repository export/import with `FakeProfileStore`).
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ProfileBackupTest.kt` (instrumented UI + Room test against `ParentGateAndDashboardScreen`).
- Docs: `doc/project.md:139,207` briefly describe what a profile backup contains.

## Steps

1. **Expose non-network current Firebase UID on `CloudSyncGateway`** (`composeApp/src/commonMain/kotlin/se/lixo/app/data/remote/FirebaseSyncService.kt`):
   - Add a default method to `CloudSyncGateway` (around `:167`):
     ```kotlin
     /** Currently signed-in Firebase Auth uid without triggering a network sign-in, or null. */
     fun currentSignedInUid(): String? = null
     ```
   - Override in `FirebaseSyncService` (around `:503`):
     ```kotlin
     override fun currentSignedInUid(): String? = runCatching { authInstance.currentUser?.uid }.getOrNull()
     ```
     (`runCatching` prevents JVM host tests without Firebase initialized from throwing.)

2. **Add `firebaseUid` to `ProfileBackup`** (`composeApp/src/commonMain/kotlin/se/lixo/app/data/local/ProfileBackup.kt:95-103`):
   - Add `val firebaseUid: String? = null` to `ProfileBackup` (keep `PROFILE_BACKUP_SCHEMA_VERSION = 1`, since the new field is nullable with default `null` and `backupJson` has `ignoreUnknownKeys = true`).
   - Existing backups without `firebaseUid` will decode with `firebaseUid = null`; newly exported backups will serialize `"firebaseUid": "<uid>"` (or `null` if none is present).

3. **Include `firebaseUid` on export** (`composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt:682-703`):
   - In `buildProfileBackup`, resolve:
     ```kotlin
     val firebaseUid = (_cloudUid.value ?: cloudGateway.currentSignedInUid() ?: _privacySettings.value.optionalCloudUserId)
         ?.takeIf { it.isNotBlank() }
     ```
   - Pass `firebaseUid = firebaseUid` when constructing `ProfileBackup(...)`.

4. **Restore `firebaseUid` on import** (`composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt:709-790`):
   - Update the KDoc on `importProfileBackup` (`:710-715`) to note that a non-blank `backup.firebaseUid` is restored into `_cloudUid` and persisted via `ProfileStore.saveCloudUid`, while friends, tombstones, and `friendCardId` rules remain unchanged.
   - In `importProfileBackup`:
     ```kotlin
     val importedUid = backup.firebaseUid?.trim()?.takeIf { it.isNotEmpty() }
     if (importedUid != null) {
         cloudIdentityMutex.withLock {
             if (_cloudUid.value != importedUid) {
                 _cloudUid.value = importedUid
                 cloudUidVerified = false
                 enqueueProfileWrite { saveCloudUid(importedUid) }
             }
         }
     }
     ```
   - When `backup.firebaseUid` is `null` or blank (e.g. legacy v1 backups), leave `_cloudUid` and Room `app_settings.cloudUid` untouched.
   - Note: resetting `cloudUidVerified = false` when `_cloudUid` changes ensures that if `ensureCloudIdentity()` later runs against Firebase Auth, it still verifies the restored UID against the live Firebase Auth session (preserving the 041 review HIGH 1 safeguard).

5. **Docs** (`doc/project.md:207`):
   - Update the "Säkerhetskopia" bullet to mention that the backup also includes the anonymous Firebase user ID (`firebaseUid`), while still excluding friends and friend cards.

## Tests / verification

**commonTest**
- `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileBackupTest.kt`:
  - Update `sampleBackup()` to include `firebaseUid = "firebase_uid_abc123"` and assert `assertEquals(backup.firebaseUid, decoded.firebaseUid)` in `roundTrip_encodeDecode_preservesAllFields`.
  - Add `decode_legacyBackupWithoutFirebaseUid_defaultsToNull`: decode a v1 JSON payload omitting `firebaseUid` and assert `decoded.firebaseUid == null`.
- `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileImportTest.kt`:
  - Add `exportAndImport_preservesFirebaseUid`: seed `sourceStore.cloudUid = "uid_source_123"` (or call `ensureCloudIdentity()` with a fake gateway returning `"uid_source_123"`), export via `buildProfileBackup`, assert `backup.firebaseUid == "uid_source_123"`, import into a fresh `dest` repo/store (`ImportMode.AS_NEW`), `awaitPendingProfileWrites()`, and assert `dest.cloudUid.value == "uid_source_123"` and `destStore.cloudUid == "uid_source_123"`.
  - Add `import_legacyBackupWithoutFirebaseUid_keepsExistingCloudUid`: seed `destStore.cloudUid = "uid_existing"`, import a backup with `firebaseUid = null`, and assert `dest.cloudUid.value == "uid_existing"` and `destStore.cloudUid == "uid_existing"`.
  - Add `import_differentFirebaseUid_resetsVerificationFlag`: verify that after importing a backup with a different `firebaseUid`, a subsequent `ensureCloudIdentity()` still reconciles against `cloudGateway.ensureSignedIn()`.
- Run `./gradlew :composeApp:testAndroidHostTest` and `./gradlew :composeApp:compileKotlinIosSimulatorArm64`.

**Instrumented** (`androidApp/src/androidTest/kotlin/se/lixo/app/verify/ProfileBackupTest.kt`, `se.lixo.app.verify.ProfileBackupTest`)
- In `exportProfile_writesValidBackup`: seed a `cloudUid` (e.g. via `repo.ensureCloudIdentity()` or `profileStore.saveCloudUid("uid_045_export")` before export) and assert `decoded.firebaseUid == "uid_045_export"`.
- In `importBackup_asNewProfile_onFreshRepository` (or a new `importBackup_restoresFirebaseUidToRoom` test): export from a repo with a `firebaseUid`, import into a fresh Room DB (`TEST_DB_FRESH`), assert `freshRepo.cloudUid.value == "uid_045_export"` and that opening a second `LixoRepository` on `TEST_DB_FRESH` loads `cloudUid.value == "uid_045_export"`.
- Run: `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.ProfileBackupTest`.

## Open questions

- **Multi-profile / cross-device overwrite semantics**: Firebase Auth on a client device cannot sign in *as* an arbitrary imported UID without a backend-issued custom token. Storing `backup.firebaseUid` into `app_settings.cloudUid` preserves it in local state/Room (matching the request), and if `ensureCloudIdentity()` later runs on a different device whose live Firebase Auth UID differs, `resetLostCloudIdentity()` will detect the mismatch and clear local friend state for all profiles on that device. If importing a backup from another device onto a device that *already* has another profile with active friends should instead keep the device's existing `cloudUid` (only adopting `backup.firebaseUid` when local `_cloudUid` is null, or storing it per-profile as metadata), clarify before implementation.
