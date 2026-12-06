# 086 — Parent dashboard: delete a child profile

## Type
feature

## Goal
Let a parent permanently delete a child profile from the parent dashboard (already behind the math parental gate), after a destructive-action confirmation. Deleting removes **all local data for that child** (profile row, level progress, daily activity, struggled words, math errors, friends, friend-removal tombstones) and makes a best-effort delete of the child's cloud friend card. If siblings remain, the dashboard switches to a remaining sibling. If it was the last profile, the app goes back to first-profile setup ("Välkommen till Lixo!") and the shared unlocked-item pool is cleared too, so the app starts fresh.

## Context
- **Parent dashboard**: `composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/parent/ParentGateAndDashboardScreen.kt`
  - Parameters `:89-114`. Optional features are nullable or have defaults (`filePicker: ProfileFilePicker? = null` hides the backup card when null, `:796`). `onRenameProfile` has a default value (`:101`).
  - Screen-level state `:136-141` (`backupStatus` is intentionally **not** keyed on `activeProfile.id`, so a status survives an active-profile switch). Use the same approach for the delete status.
  - Sibling switcher chips `:271-294`. Rename card (plan 050) `:298-400` uses `remember(activeProfile.id)`, so it resets on a switch.
  - Säkerhetskopia (backup) card `:795-900`, GDPR card `:902-1080` (the last card; privacy-policy button `:1065-1078`).
  - Import confirmation `AlertDialog` `:1084-1137`: the dialog pattern to copy (title/text, `LixoButton` `DANGER` confirm with testTag, `GHOST` dismiss).
- **App wiring**: `composeApp/src/commonMain/kotlin/se/lixo/app/ui/LixoApp.kt`
  - `activeProfile = profiles.find { it.id == activeProfileId } ?: profiles.firstOrNull()` `:221`.
  - `profilesLoaded` gate, then `activeProfile == null` shows `FirstProfileSetupScreen` `:310-325`, whose `onCreateProfile` sets `currentDestination = PROFILE_SELECT_AND_TUTORIAL`. So once the last profile is deleted the app naturally shows first-profile setup.
  - `PARENT_SETTINGS` wiring of `ParentGateAndDashboardScreen` `:636-674` (rename at `:649`).
  - Back handler `:273-292`. It stays enabled while `currentDestination != PROFILE_SELECT_AND_TUTORIAL`, so reset the destination after a last-profile delete.
- **Repository**: `composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt` (`LixoRepository`)
  - In-memory per-profile state: `_profiles` `:138`, `_activeProfileId` `:141`, `_unlockedItemIds` (universal pool **shared by all siblings**) `:158`, `_levelProgressByProfile` `:161`, `_dailyActivityByProfile` `:164`, `_struggledWordsByProfile` `:167`, `_mathErrorsByProfile` `:170`, `_friendsByProfile` `:179`, `openInviteByProfile` `:190`, `cardUpsertJob` `:195`, `dirtyCardProfileIds` `:221`, `_tombstonedUidsByProfile` `:224`, `pendingRemovalsByProfile` `:1263`.
  - `loadPersistedProfiles` `:273-412`. Merge rule: in-memory wins. **Debug builds re-seed the "Saga" profile at every cold start if it's missing** (`:307-316`), so a deleted Saga comes back on the next launch in debug builds only.
  - `enqueueProfileWrite` `:414-417` (a single FIFO writer) and `awaitPendingProfileWrites` `:438-443` (for tests).
  - `updateProfiles` `:424-435` only **saves** changed or added profiles. It never deletes, so a delete needs its own store call.
  - `selectProfile` `:509-512`, `createProfile` `:515-531`, `renameProfile` `:543-567` (the doc-comment and return-value style to copy).
  - `scheduleCardUpsertDebounced` `:677-693` captures `activeId`, and after its delay it returns early if the profile is gone.
  - `resetLostCloudIdentity` `:1059-1079` is the existing example of wiping per-profile friend/tombstone state.
  - `insertFriendLocally` `:1334-1348` uses `current[profileId].orEmpty()`, so a late in-flight insert would bring back the map key for a deleted profile. It needs a guard.
  - `deleteCloudAccountAndSwitchToLocalOnly` `:1493-1513` deletes each profile's card with `friendCloud.deleteMyCard(cardId)`. Reuse that call.
- **Persistence**: `composeApp/src/commonMain/kotlin/se/lixo/app/data/local/ProfileStore.kt`. Interface `:33-85`, `RoomProfileStore` `:87-240`. There is no delete-profile API yet, and `saveActiveProfileId(String)` can't store null.
- **DAO**: `composeApp/src/commonMain/kotlin/se/lixo/app/data/local/Daos.kt`
  - Profiles `:13-24`: no delete query.
  - Per-profile delete queries already exist: `deleteLevelProgressForProfile` `:77-78`, `deleteDailyActivityForProfile` `:103-104`, `deleteStruggledWordsForProfile` `:125-126`, `deleteMathErrorsForProfile` `:146-147`, `deleteFriendsForProfile` `:197-198`, `deleteFriendRemovalTombstonesForProfile` `:235-236`.
  - `@Transaction` default-method pattern: `replaceLevelProgress` `:84-89`. App settings `:247-252`.
- **Tables** (`Entities.kt`): the per-profile tables are `profiles`, `level_progress`, `daily_activity_log`, `struggled_words_log`, `math_error_log`, `friends`, `friend_removal_tombstones`. `app_settings.activeProfileId` (`:225-241`) points at a profile. `unlocked_inventory` is global. No other per-profile storage exists (SharedPreferences and NSUserDefaults hold only the trusted clock and the pending email). **No schema change** is needed: the new queries use existing tables, so the DB stays at version 9 with no migration.
- **Cloud**: `FriendCloud.deleteMyCard(cardId)` ("Deletes my card, its readers and any invites pointing at it", `data/remote/FriendCloud.kt:102-103`). The fake is at `data/remote/fake/FakeFriendCloud.kt:201-210` and checks owner uid. Test accessors: `FakeFriendCloudStore.hasCardForTest/hasAnyInviteForTest`.
- **Strings**: `composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt`. Parent and GDPR strings are at `:211-285`, the private `genitive(name)` helper at `:236-241`, and the backup strings (045) at `:232-269`.
- **Test references**:
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ParentRenameProfileTest.kt`: dashboard host on a real Room test DB, gate unlock with `MathEngine().generateParentGateChallenge(7).second`, and screenshots.
  - `.../verify/ProfilePersistenceTest.kt`: full `LixoApp(repository = repo)` on a test DB, plus cold start.
  - `.../verify/FriendLabelTest.kt:170-178`: navigation to the parent tab in the full app (`MAP_PLAY_LEVEL_BTN` → `NAV_PARENT_SETTINGS` → gate).
  - `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileStoreTest.kt`: `FakeProfileStore` `:40-193`, `newRepo` `:197-204`.
  - `composeApp/src/commonTest/kotlin/se/lixo/app/social/FriendFlowTest.kt`: `buildRepo` with `FakeFriendCloud(uid, store, clock)`.

### UX decisions
- A new **"Radera profil"** card at the very bottom of the unlocked dashboard, after the GDPR card (the danger zone goes last). It holds a short note and a full-width `DANGER` button "Radera <namn>". The card is shown only when `onDeleteProfile != null`, the same way the backup card depends on `filePicker`.
- It always deletes the **active** profile, the one the dashboard is showing. The parent picks another child with the sibling chips first. This matches rename and export.
- Tapping the button opens a confirmation `AlertDialog` titled "Radera <namn>?". The body lists what is lost and says the delete can't be undone. If siblings remain, shared unlocked items stay. If this is the last profile, the body adds that Lixo starts over from the beginning and all unlocked items disappear. The buttons are "Radera" (`DANGER`) and "Avbryt" (`GHOST`). The parental gate plus this confirmation is enough; there is no type-the-name step (see Open questions).
- **Siblings remain**: the profile is deleted and the active profile switches to the first remaining profile (the oldest by creation). The dashboard stays open and unlocked, and the status line "<namn> raderades." appears in the delete card.
- **Last profile**: deleting is allowed. The profile and the shared unlocked pool are cleared, `activeProfileId` becomes null (in memory and in Room), and `LixoApp` shows `FirstProfileSetupScreen`. On a cold start the app also opens at first-profile setup (release build).

## Steps

### 1. DAO: delete queries + one transaction (`Daos.kt`)
In the `// --- Profiles ---` section, add:
```kotlin
@Query("DELETE FROM profiles WHERE id = :profileId")
suspend fun deleteProfileRow(profileId: String)
```
In `// --- Universal Inventory ---`, add:
```kotlin
@Query("DELETE FROM unlocked_inventory")
suspend fun deleteAllUnlockedItems()
```
In `// --- App Settings & GDPR Controls ---`, add:
```kotlin
@Query("UPDATE app_settings SET activeProfileId = NULL WHERE activeProfileId = :profileId")
suspend fun clearActiveProfileIdIfMatches(profileId: String)
```
Add a transaction next to the profile queries, using the same pattern as `replaceLevelProgress`:
```kotlin
/** doc/plans/086: removes every local row owned by [profileId] in one transaction. */
@Transaction
suspend fun deleteAllDataForProfile(profileId: String, clearUnlockedItems: Boolean) {
    deleteLevelProgressForProfile(profileId)
    deleteDailyActivityForProfile(profileId)
    deleteStruggledWordsForProfile(profileId)
    deleteMathErrorsForProfile(profileId)
    deleteFriendsForProfile(profileId)
    deleteFriendRemovalTombstonesForProfile(profileId)
    deleteProfileRow(profileId)
    clearActiveProfileIdIfMatches(profileId)
    if (clearUnlockedItems) deleteAllUnlockedItems()
}
```
These are queries only, with no entity or column change. Do **not** bump the `LixoDatabase` version.

### 2. ProfileStore API (`ProfileStore.kt`)
- Interface (after `saveActiveProfileId`):
  ```kotlin
  /**
   * doc/plans/086: deletes [profileId]'s profile row and every row it owns (progress, daily
   * activity, struggled words, math errors, friends, tombstones), clears the stored active id if
   * it pointed at it, and, when [clearUnlockedItems], also the universal unlocked pool.
   */
  suspend fun deleteProfileData(profileId: String, clearUnlockedItems: Boolean)
  ```
- `RoomProfileStore`: `override suspend fun deleteProfileData(profileId: String, clearUnlockedItems: Boolean) { dao.deleteAllDataForProfile(profileId, clearUnlockedItems) }`.
- `FakeProfileStore` (`composeApp/src/commonTest/kotlin/se/lixo/app/ProfileStoreTest.kt`), so commonTest compiles:
  - Add `val deletedProfileIds = mutableListOf<String>()`.
  - Remove from `profilesById`. Remove keys with `first == profileId` from `levelProgress`, `dailyActivity` and `tombstones`. Remove values with `profileId == profileId` from `struggledWords` and `mathErrors`. Call `friendsByProfile.remove(profileId)`.
  - `if (activeId == profileId) activeId = null`. If `clearUnlockedItems`, clear `unlocked` and `unlockedMeta`. Record the id in `deletedProfileIds`.
  - Grep for other `ProfileStore` implementations first. As of `b77a185` there are only `RoomProfileStore` and `FakeProfileStore`.

### 3. Repository: `deleteProfile` (`Repositories.kt`, right after `renameProfile`)
```kotlin
/**
 * Deletes [profileId] and all of its local data (doc/plans/086). If it was active, the first
 * remaining profile becomes active; deleting the last profile also clears the universal
 * unlocked pool and leaves no active profile (the app returns to first-profile setup). Its
 * friend card is deleted from the cloud best-effort. False if the id is unknown or profiles
 * haven't loaded yet.
 */
fun deleteProfile(profileId: String): Boolean
```
Implementation, in this order:
1. `if (!_profilesLoaded.value) return false`. Otherwise the "in-memory wins" merge in `loadPersistedProfiles` could bring the profile back.
2. `val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false`.
3. `var remaining = emptyList<ChildProfile>()`, then `_profiles.update { cur -> cur.filterNot { it.id == profileId }.also { remaining = it } }`. Do **not** use `updateProfiles`, which never deletes.
4. `val wasLast = remaining.isEmpty()`.
5. Snapshot the cloud cleanup inputs **before** clearing memory: `val cardId = target.friendCardId` and `val tombstones = loadTombstonesFor(profileId)`.
6. Clear the in-memory state for that id:
   - `_levelProgressByProfile.update { it - profileId }`, and the same for `_dailyActivityByProfile`, `_struggledWordsByProfile`, `_mathErrorsByProfile`, `_friendsByProfile` and `_tombstonedUidsByProfile`.
   - `pendingRemovalsByProfile.remove(profileId)`, `openInviteByProfile.remove(profileId)`, `dirtyCardProfileIds.remove(profileId)`.
   - `if (wasLast) _unlockedItemIds.value = emptySet()`.
7. `enqueueProfileWrite { deleteProfileData(profileId, clearUnlockedItems = wasLast) }`.
8. If `_activeProfileId.value == profileId`:
   - `cardUpsertJob?.cancel(); cardUpsertJob = null`.
   - `val next = remaining.firstOrNull()?.id; _activeProfileId.value = next`.
   - `if (next != null) enqueueProfileWrite { saveActiveProfileId(next) }`. This is enqueued **after** the delete, so FIFO order wins over the transaction's "clear if matches". When the list is empty, the transaction already set the stored active id to NULL.
9. Cloud cleanup is fire-and-forget on `persistScope`, never on the UI scope, because the dashboard can leave composition on a last-profile delete:
   ```kotlin
   if (cardId != null) {
       persistScope.launch {
           if (ensureCloudIdentity().isFailure) return@launch
           for (t in tombstones) runCatching { friendCloud.removeFriend(t.myCardId, t.friendUid, t.friendCardId) }
           runCatching { friendCloud.deleteMyCard(cardId) }
       }
   }
   ```
   Do not call `retryPendingFriendRemovals` or `clearTombstone`: they would add the deleted profile's key back to `_tombstonedUidsByProfile`.
10. `return true`.

Also guard `insertFriendLocally` (`:1334`): at the top, add `if (_profiles.value.none { it.id == profileId }) return`. Then an in-flight `refreshFriends` or `observeNewFriendsDuring` can't recreate friends, or a Room row, for a deleted profile.

Never log names or uids. Keep the existing `println("LixoProfiles: ...")` style if logging at all.

### 4. Strings (`LixoStrings.kt`, after the backup block, before `PARENT_GDPR_TITLE`)
```kotlin
// Delete a child profile (doc/plans/086)
const val PARENT_DELETE_PROFILE_TITLE = "Radera profil"
fun parentDeleteProfileNote(name: String): String =
    "Raderar ${genitive(name)} profil och all data på den här enheten. Exportera profilen först om du vill kunna återställa den."
fun parentDeleteProfileBtn(name: String): String = "Radera $name"
fun parentDeleteProfileConfirmTitle(name: String): String = "Radera $name?"
fun parentDeleteProfileConfirmBody(name: String, isLastProfile: Boolean): String {
    val base = "Alla nivåer, stjärnor, avatar, kompisar och all statistik för $name raderas från den här enheten. Det går inte att ångra."
    return if (isLastProfile) {
        "$base $name är den enda profilen, så Lixo börjar om från början och alla upplåsta föremål försvinner."
    } else {
        "$base Föremål som syskonen delar finns kvar."
    }
}
const val PARENT_DELETE_PROFILE_CONFIRM_BTN = "Radera"
const val PARENT_DELETE_PROFILE_CANCEL_BTN = "Avbryt"
fun parentProfileDeleted(name: String): String = "$name raderades."
```
`genitive` is `private` inside the same `object`, so it can be used here as is.

### 5. Dashboard UI (`ParentGateAndDashboardScreen.kt`)
- New last parameter: `onDeleteProfile: ((profileId: String) -> Boolean)? = null`. Existing callers and tests compile unchanged, and the card is hidden for them.
- New screen-level state next to `backupStatus`, not keyed on the profile:
  ```kotlin
  var pendingDeleteProfile by remember { mutableStateOf<ChildProfile?>(null) }
  var deleteStatus by remember { mutableStateOf<String?>(null) }
  ```
- After the GDPR `LixoCard` closes (`:1080`) and still inside the `else` (unlocked) branch, add:
  ```kotlin
  if (onDeleteProfile != null) {
      Spacer(Modifier.height(20.dp))
      LixoCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp,
               contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
          Column {
              Text(LixoStrings.PARENT_DELETE_PROFILE_TITLE, style = MaterialTheme.typography.titleMedium,
                   fontWeight = FontWeight.Bold, color = LixoColors.TextPrimary)
              Spacer(Modifier.height(8.dp))
              Text(LixoStrings.parentDeleteProfileNote(activeProfile.displayName),
                   style = MaterialTheme.typography.bodyMedium, color = LixoColors.TextSecondary)
              Spacer(Modifier.height(14.dp))
              LixoButton(
                  onClick = { deleteStatus = null; pendingDeleteProfile = activeProfile },
                  variant = LixoButtonVariant.DANGER,
                  height = 48.dp,
                  modifier = Modifier.fillMaxWidth().testTag("parent_delete_profile")
              ) {
                  Text(LixoStrings.parentDeleteProfileBtn(activeProfile.displayName),
                       style = MaterialTheme.typography.labelLarge, color = Color.White)
              }
              deleteStatus?.let { status ->
                  Spacer(Modifier.height(10.dp))
                  Text(status, style = MaterialTheme.typography.bodyMedium, color = LixoColors.TextPrimary,
                       modifier = Modifier.testTag("parent_delete_status"))
              }
          }
      }
  }
  ```
- Add the confirmation dialog after the `pendingImport` dialog, at the bottom of the composable:
  ```kotlin
  pendingDeleteProfile?.let { target ->
      val isLast = profiles.size <= 1
      AlertDialog(
          onDismissRequest = { pendingDeleteProfile = null },
          title = { Text(LixoStrings.parentDeleteProfileConfirmTitle(target.displayName)) },
          text = { Text(LixoStrings.parentDeleteProfileConfirmBody(target.displayName, isLast)) },
          confirmButton = {
              LixoButton(
                  onClick = {
                      pendingDeleteProfile = null
                      if (onDeleteProfile?.invoke(target.id) == true) {
                          deleteStatus = LixoStrings.parentProfileDeleted(target.displayName)
                      }
                  },
                  variant = LixoButtonVariant.DANGER,
                  modifier = Modifier.testTag("parent_delete_confirm")
              ) { Text(LixoStrings.PARENT_DELETE_PROFILE_CONFIRM_BTN, color = Color.White) }
          },
          dismissButton = {
              LixoButton(onClick = { pendingDeleteProfile = null }, variant = LixoButtonVariant.GHOST,
                         modifier = Modifier.testTag("parent_delete_cancel")) {
                  Text(LixoStrings.PARENT_DELETE_PROFILE_CANCEL_BTN)
              }
          }
      )
  }
  ```
  Capture `target` when the button is clicked, so the dialog always deletes the profile it names, even if the active profile changes while the dialog is open.
- Also clear `deleteStatus` when the parent taps a sibling chip (`onSelectProfile`). Optional but tidy: wrap the chip click as `{ deleteStatus = null; onSelectProfile(child) }`.

### 6. Wire it in `LixoApp.kt` (`PARENT_SETTINGS` branch, `:636-674`)
```kotlin
onDeleteProfile = { id ->
    val deleted = repository.deleteProfile(id)
    if (deleted && repository.profiles.value.isEmpty()) {
        activeGameplayLevel = null
        activeBonusSession = null
        autoStartTutorialForProfileId = null
        currentDestination = LixoMainDestination.PROFILE_SELECT_AND_TUTORIAL
    }
    deleted
}
```
`activeProfile` becomes null, so the existing `FirstProfileSetupScreen` branch takes over. Resetting `currentDestination` keeps the back handler disabled there and lands the new first profile in the normal flow.

### 7. Build
- `./gradlew :composeApp:testAndroidHostTest :androidApp:assembleDebug :composeApp:compileKotlinIosSimulatorArm64`. Room KSP must accept the new DAO methods on all targets.

## Tests / verification

### commonTest unit tests
New file `composeApp/src/commonTest/kotlin/se/lixo/app/ProfileDeleteTest.kt`. Reuse `FakeProfileStore`, and build `LixoRepository(FirebaseSyncService(), lexiconCache = null, isDebugBuild = ..., profileStore = store, content = ContentRepository(SampleContentPack.activeContent()))` like `ProfileStoreTest.newRepo`. Seed rows directly into `FakeProfileStore` for two profiles (Ella created at 1000, Olle at 2000; `store.activeId` is Olle): level progress, daily activity, a struggled word, a math error, a friend and a tombstone for **each**, plus an unlocked item.
- `deleteActiveSibling_removesAllRowsForThatProfileOnly`: `deleteProfile(olle)` returns true. After `awaitPendingProfileWrites()`, the store has no rows for Olle in any map. Every Ella row is untouched. The unlocked pool is unchanged. `store.activeId == ella`.
- `deleteActiveSibling_clearsInMemoryStateAndSwitchesActive`: `profiles` is `[Ella]`, `activeProfileId == ella`, and the progress, daily, struggled, math and friends maps have no `olle` key.
- `deleteNonActiveSibling_keepsActiveProfile`: Olle is active, delete Ella. Olle stays active and `store.activeId == olle`.
- `delete_persistsAcrossRepositoryInstances`: a new repo on the same store loads only Ella, with Ella active.
- `deleteLastProfile_clearsActiveAndUnlockedPool`: release build, single profile. Afterwards `profiles` is empty, `activeProfileId` is null, `unlockedItemIds` is empty, `store.activeId` is null and `store.unlocked` is empty. A new repo loads with no profiles and a null active id.
- `deleteLastProfile_debugBuild_sagaReseededOnNextLaunch`: documents the debug behaviour. Delete Saga in a debug repo, then a new debug repo contains Saga again.
- `deleteUnknownProfile_returnsFalseAndChangesNothing`.

Add to `composeApp/src/commonTest/kotlin/se/lixo/app/social/FriendFlowTest.kt`:
- `deleteProfile_deletesItsFriendCardAndFriendsDropIt`: `repoA` creates a code, `repoB` redeems it, and `repoA` gets the card id from its profile's `friendCardId`. Run `repoA.createProfile("Syskon", 7)` so this isn't the last profile, then `repoA.deleteProfile(<first profile id>)`.
  - Poll on `withContext(Dispatchers.Default)` with a 5 s timeout until `!store.hasCardForTest(cardId)`. Also assert `!store.hasAnyInviteForTest(cardId)`.
  - Then `repoB.refreshFriends()`; `repoB.friendsOfActiveProfile()` is empty.

### Instrumented Compose test
New file `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ParentDeleteProfileTest.kt` (FQCN `se.lixo.app.verify.ParentDeleteProfileTest`), modelled on `ParentRenameProfileTest` and `ProfilePersistenceTest`.
- Use DB file `lixo_test_086.db`, deleted in `@Before` and `@After`.
- Seed rows directly with `createAndroidProfileStore(ctx, TEST_DB)` **before** building the repo: `saveProfile`, `saveActiveProfileId`, `saveLevelProgress`, `saveDailyActivity`, `saveStruggledWord`, `saveMathError`, `saveFriend`, `saveFriendRemovalTombstone`, `saveUnlockedItem`. Use `ChildProfile(..., tutorialCompleted = true)` with explicit ids `profile_ella_086` and `profile_olle_086`.
- Build the repo as `LixoRepository(FakeCloudGateway(), friendCloud = FakeFriendCloud(uid), lexiconCache = null, isDebugBuild = false, profileStore = createAndroidProfileStore(ctx, TEST_DB), content = TestContent.repository)`.
- Screenshots go to `Downloads/lixo_screenshots/086_*.png`. Copy them to `temp/verify/086/` as evidence.

Tests:
1. `deleteSibling_removesAllLocalDataAndSwitchesToSibling`
   - Host composable: like `RenameTestHost`, it passes real `dailyActivity`, `struggledWords`, `mathErrors` and `friends` from the repo flows plus `onDeleteProfile = { repo.deleteProfile(it) }`.
   - Olle is active. Unlock the gate, then `onNodeWithTag("parent_delete_profile").performScrollTo()`. It shows `parentDeleteProfileBtn("Olle")`. Click it.
   - Assert the dialog title `parentDeleteProfileConfirmTitle("Olle")` and the body `parentDeleteProfileConfirmBody("Olle", false)`. Screenshot `086_confirm_sibling.png`.
   - Click `parent_delete_confirm`. Assert `onAllNodesWithText("Olle").assertCountEquals(0)`, `onAllNodesWithText("Ella").assertCountEquals(2)` (chip and name card), and that `parent_delete_status` has the text `parentProfileDeleted("Olle")`. Screenshot `086_after_delete_sibling.png`.
   - `waitUntil` (5 s) on a fresh `createAndroidProfileStore(ctx, TEST_DB)`: no profile, progress, daily, struggled, math, friend or tombstone rows for Olle; Ella's rows still there; `loadActiveProfileId() == ella`; unlocked items unchanged.
   - Cold start: a new repo on the same DB has `profiles` = `[Ella]` and Ella active.
2. `cancelDelete_keepsProfileAndData`: open the dialog, click `parent_delete_cancel`. The dialog is gone (`parent_delete_confirm` does not exist), both chips still exist, and the store still has Olle's rows.
3. `deleteLastProfile_returnsToFirstProfileSetup`
   - Seed only Ella (active, tutorial completed, one unlocked item). Render the **full** `LixoApp(repository = repo)`.
   - Navigate `MAP_PLAY_LEVEL_BTN` → `NAV_PARENT_SETTINGS`, then unlock the gate.
   - Scroll to and click `parent_delete_profile`. Assert the body `parentDeleteProfileConfirmBody("Ella", true)`. Screenshot `086_confirm_last.png`. Click confirm.
   - Assert `onNodeWithText(LixoStrings.FIRST_PROFILE_TITLE).assertExists()`. Screenshot `086_first_profile_setup.png`.
   - `waitUntil` the store has `loadProfiles()` empty, `loadActiveProfileId()` null and `loadUnlockedItemIds()` empty.
   - Swap in a fresh repo (the `key(repo)` pattern from `ProfilePersistenceTest`). It still shows `FIRST_PROFILE_TITLE`.

Run on the Pixel 10 emulator (unlock with PIN 111111 first if locked):
```
ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.ParentDeleteProfileTest,se.lixo.app.verify.ParentRenameProfileTest,se.lixo.app.verify.ParentPrivacyLinkTest,se.lixo.app.verify.ProfileBackupTest
```
`ParentRenameProfileTest`, `ParentPrivacyLinkTest` and `ProfileBackupTest` are regressions for the same screen and must stay green.

Host and iOS: `./gradlew :composeApp:testAndroidHostTest :composeApp:compileKotlinIosSimulatorArm64`.

### Manual check (optional)
Debug build with Saga plus one created sibling. Parent tab → gate → scroll to the bottom → "Radera <sibling>" → confirm. The chip disappears, the dashboard shows Saga, and "… raderades." is shown. Force-stop and relaunch: the sibling is still gone.

## Open questions
- Should the confirmation also require typing the child's name? The plan uses gate + one confirmation dialog, which matches the existing import-replace flow.
- Offline delete: the cloud friend-card delete is best-effort, with no retry queue. If it fails, the card (generated nickname and avatar only, no personal data) stays orphaned in Firestore, and friends keep seeing that friend until their next server-confirmed check. Is a persisted retry needed?
- Debug builds re-seed "Saga" on the next cold start after she is deleted (existing seed logic). The plan accepts this, since it's debug only.
