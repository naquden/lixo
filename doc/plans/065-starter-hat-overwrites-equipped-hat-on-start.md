# 065 — Equipped hat is replaced by the starter hat every time the player opens a profile after app start

**Type**: bug  
**Depends on**: none

## Goal
The player equips a legendary hat, but after an app restart a different hat is equipped. The hat the player chose must stay equipped across restarts. Opening an existing profile must never change what it has equipped.

## Context

### Root cause
`onTutorialCompleted` has two jobs. It is the real "tutorial finished" handler, and it is also the plain "go to the map" action for profiles that finished the tutorial long ago. The handler always puts the tutorial reward hat back in the HAT slot.

- `composeApp/src/commonMain/kotlin/se/lixo/app/ui/LixoApp.kt:467-480`:
  ```kotlin
  onTutorialCompleted = { profile ->
      val tutorialRewardItemId = content.dropRules.tutorialRewardItemId
      repository.unlockWardrobeItem(tutorialRewardItemId)
      val updated = profile.copy(
          tutorialCompleted = true,
          appearance = profile.appearance.copy(
              equipped = profile.appearance.equipped + (EquipmentSlot.HAT to tutorialRewardItemId)   // <-- overwrites HAT
          )
      )
      repository.updateProfile(updated)
      currentDestination = LixoMainDestination.MAP_HOME
  }
  ```
- `composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/onboarding/ProfileSelectAndTutorialScreen.kt:147-154` (profile card `onClick`) and `:199-206` (the card's "Spela" button):
  ```kotlin
  onSelectProfile(profile)
  if (profile.tutorialCompleted) {
      onTutorialCompleted(profile)      // <-- used as "enter map" for already-onboarded profiles
  } else {
      showTutorialStage = true
  }
  ```
- `LixoApp` always starts on `LixoMainDestination.PROFILE_SELECT_AND_TUTORIAL` (`LixoApp.kt:220-222`). So after every cold start the player taps their profile card or "Spela". That calls `onTutorialCompleted(profile)`, which sets HAT back to `dropRules.tutorialRewardItemId` = `item_hat_starter_explorer` ("Skogsgläntans Upptäckarhatt"). In the bundled pack this hat is COMMON (`composeApp/src/commonMain/composeResources/files/content_pack.json`). `repository.updateProfile` persists this right away, so the legendary hat is lost for good, not just hidden.
- The same thing happens without a restart when the player goes back to profile select (system back from the map, `LixoApp.kt:276-277`) and taps the profile again.

### Ruled out (no change needed)
- Persistence: `equipItemOnActiveProfile` (`Repositories.kt:534-563`) → `updateProfiles` → FIFO `saveProfile` → `@Insert(REPLACE)`. `appearanceJson` round-trips `equipped` (`ProfileMappers.kt`). The legendary hat is saved correctly. It is overwritten later.
- Content packs: every legendary hat id exists in the bundled pack and in published `pack_v4`. There are no id remaps or aliases.
- Backup import / friend-card sync: neither writes to the local profile's `equipped` at startup.

### Other calls to `onTutorialCompleted` (genuine completion, keep the reward)
- `ProfileSelectAndTutorialScreen.kt:435`: "Hoppa över" (parent-skippable tutorial). Only shown while the tutorial stage is open, i.e. `!tutorialCompleted`.
- `ProfileSelectAndTutorialScreen.kt:619`: "Fortsätt till kartan" after the tutorial reward banner.

## Steps

1. **Move tutorial completion into the repository and make it idempotent.** In `composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt`, next to `equipItemOnActiveProfile`, add:
   ```kotlin
   /**
    * doc/plans/065: marks [profileId]'s tutorial as completed and grants + equips the tutorial
    * reward hat, exactly once. No-op for a profile whose tutorial is already completed, so the
    * player's chosen hat is never overwritten. Reads the current profile from [_profiles]
    * (never a stale UI snapshot).
    */
   fun completeTutorial(profileId: String) {
       val current = _profiles.value.firstOrNull { it.id == profileId } ?: return
       if (current.tutorialCompleted) return
       val rewardId = tutorialRewardItemId
       unlockWardrobeItem(rewardId)
       val now = Clock.System.now().toEpochMilliseconds()
       updateProfiles { list ->
           list.map { p ->
               if (p.id != profileId || p.tutorialCompleted) p
               else p.copy(
                   tutorialCompleted = true,
                   appearance = p.appearance.copy(equipped = p.appearance.equipped + (EquipmentSlot.HAT to rewardId)),
                   updatedAtEpochMillis = now
               )
           }
       }
       scheduleCardUpsertDebounced()
   }
   ```
   (`tutorialRewardItemId` is the existing private getter at `Repositories.kt:133`.)

2. **Split the callback in `ProfileSelectAndTutorialScreen`** (`composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/onboarding/ProfileSelectAndTutorialScreen.kt`):
   - Add a parameter `onEnterMap: (ChildProfile) -> Unit` next to `onTutorialCompleted`. Update the KDoc above the function to describe both.
   - In the profile card `onClick` (`:147-154`) and the "Spela" button `onClick` (`:199-206`), replace `onTutorialCompleted(profile)` inside `if (profile.tutorialCompleted)` with `onEnterMap(profile)`.
   - Leave `:435` (skip) and `:619` (continue after reward) calling `onTutorialCompleted(activeProfile)`.
   - Find other callers or previews of `ProfileSelectAndTutorialScreen(` (`grep -rn "ProfileSelectAndTutorialScreen(" composeApp androidApp`) and pass `onEnterMap` there too, so everything compiles, including androidTest and screenshot tests.

3. **Wire it up in `LixoApp.kt`** (`:457-481`):
   ```kotlin
   onEnterMap = {
       autoStartTutorialForProfileId = null
       currentDestination = LixoMainDestination.MAP_HOME
   },
   onTutorialCompleted = { profile ->
       autoStartTutorialForProfileId = null
       repository.completeTutorial(profile.id)
       currentDestination = LixoMainDestination.MAP_HOME
   }
   ```
   Remove the inline `unlockWardrobeItem` + `profile.copy(...)` + `updateProfile` block. If `EquipmentSlot` is no longer used in `LixoApp.kt`, remove its import (it is still used if other code references it, so check first).

4. **Keep the debug Saga seed consistent.** `buildDebugSagaProfile` (`Repositories.kt:244-261`) still seeds Saga with the starter hat equipped and `tutorialCompleted = true`. That is a one-time seed, so no change is needed. Just confirm nothing else re-applies it.

5. **No data migration.** Hats that were already overwritten can't be recovered: the old `equipped` value is gone. The player re-equips once in the wardrobe, and after this fix the choice sticks.

## Tests / verification

### Unit tests (`composeApp/src/commonTest/kotlin/se/lixo/app/ProfileStoreTest.kt`, uses `FakeProfileStore` + `SampleContentPack`)
- `completeTutorial_equipsStarterHatOnce`: create a profile → `completeTutorial(id)` → assert `tutorialCompleted == true`, HAT = `dropRules.tutorialRewardItemId`, and the reward is in `unlockedItemIds`.
- `completeTutorial_isNoOpForCompletedProfile_keepsChosenHat`: create a profile, `completeTutorial(id)`. Unlock another HAT item from the sample pack (any `slot == HAT` id other than the tutorial reward), `equipItemOnActiveProfile(HAT, otherId)`. Call `completeTutorial(id)` again → HAT is still `otherId`. `awaitPendingProfileWrites()`, build a new repo on the same store → after `profilesLoaded`, HAT is still `otherId`.

### Instrumented test (new `androidApp/src/androidTest/kotlin/se/lixo/app/verify/EquippedHatSurvivesRestartTest.kt`)
Follow the `ProfilePersistenceTest` pattern: `createComposeRule()`, a real `LixoRepository` with `profileStore = store` and `content = TestContent.repository`, and `compose.setContent { key(repo) { LixoApp(repository = repo) } }`.
- `legendaryHat_staysEquipped_afterColdStartAndEnteringProfile`:
  1. Seed a profile with `tutorialCompleted = true` in the store (e.g. `store.saveProfile(...)`), with a LEGENDARY HAT from `TestContent` (pick the first `rarity == LEGENDARY && slot == HAT` item) unlocked (`store.saveUnlockedItem`) and equipped.
  2. Start `LixoApp`, wait for `profilesLoaded`, assert `PROFILE_SELECT_TITLE` exists, then click the profile's name (card) → the map opens.
  3. Assert `repo.profiles.value.single().appearance.equipped[EquipmentSlot.HAT] == legendaryId`.
  4. Wait for the store to settle, swap to a fresh repo (cold start), click the "Spela" button (`LixoStrings.MAP_PLAY_LEVEL_BTN`) on the profile card, and assert the same thing again, also against `store.loadProfiles()`.
  5. Take a screenshot with `onRoot().captureToImage()` into `temp/verify/065/`.
- Also re-run `ProfilePersistenceTest`, `FirstProfileSetupTest` and `TutorialUnreadWordsTest`. The first-run tutorial must still grant and equip the starter hat.

Run:
`ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.EquippedHatSurvivesRestartTest,se.lixo.app.verify.ProfilePersistenceTest,se.lixo.app.verify.FirstProfileSetupTest,se.lixo.app.verify.TutorialUnreadWordsTest`

### Manual sanity check
Equip a legendary hat → kill the app → reopen → tap the profile → the avatar on the map and in the wardrobe still wears the legendary hat.

## Open questions
_None._ The user confirmed (2026-11-21) that the hat that gets forced on after every restart + "go to map" is `item_hat_starter_explorer` (Skogsgläntans Upptäckarhatt), which matches the root cause above.
