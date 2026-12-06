# 088 — Reading introduction: fix voice listening and move to first time reading

## Type
bug

## Goal
Fix the reading introduction so it reliably listens to the user's real voice (matching `ReadingActivityScreen` and removing the legacy `"LÄS NÄSTA ORD"` simulate button), and move the reading introduction so it triggers the **first time a profile starts a reading level** instead of on first app launch / profile creation (since Lixo now covers Math, English, Geography, Wardrobe, and Friends in addition to reading).

## Context

### 1. Why the introduction read does not reliably listen for human voice
Compare [ProfileSelectAndTutorialScreen.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/onboarding/ProfileSelectAndTutorialScreen.kt) lines 298–640 against the working [ReadingActivityScreen.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/reading/ReadingActivityScreen.kt) lines 203–246 & 577–636:
- **Collector vs `startListening` race & double permission request** (`ProfileSelectAndTutorialScreen.kt:316-323, 383-402`): tapping `"Starta med röst"` runs `sttEngine.requestMicrophonePermission()` and `sttEngine.startListening(...)` inside the button's `onClick { scope.launch { ... } }` **before** `LaunchedEffect(selectedMode)` has even recomposed and subscribed to the zero-replay `sttEngine.recognizedTokens` `SharedFlow`. `requestMicrophonePermission()` is also called twice (in `onClick` at line 386 and again inside `startListening` at `PlatformAndroid.kt:350` / `IosSpeechRecognitionEngine.kt:123`), and double-tapping `"Starta med röst"` while the permission dialog or on-device probe suspends launches overlapping `startListening` calls.
- **No recognizer reset on Android `startListening`** (`PlatformAndroid.kt:340-357`): unlike `IosSpeechRecognitionEngine.startListening` (`IosSpeechRecognitionEngine.kt:115`), `AndroidSpeechRecognitionEngine.startListening` does not call `cancelListening()` first when an existing `speechRecognizer` or `shouldKeepListening` session is active.
- **STT never stopped on completion & no error fallback**: `ProfileSelectAndTutorialScreen.kt` never calls `sttEngine.stopListening()` when `sessionState.isCompleted` becomes `true`, never observes `sttEngine.state` (so `ERROR_ENGINE_UNAVAILABLE` / `ERROR_MIC_PERMISSION_DENIED` fails silently), and hardcodes `millisSinceLastWordAdvance = 0L` (line 337).
- **Legacy simulate-voice button still rendered** (`ProfileSelectAndTutorialScreen.kt:545-572`): during `ReadingMode.AI_LISTENING`, the tutorial still renders the old `[🎤 LÄS NÄSTA ORD]` (`LixoStrings.READING_SIMULATE_VOICE_BTN`) button that was removed from `ReadingActivityScreen` in plan 043 (`6a40917`) and commit `30b8a6b`, instead of the real AI listening countdown bubble → `"Jag har läst klart"` fallback (`ReadingActivityScreen.kt:580-635`).

### 2. Why the reading introduction currently runs on first app open
- [LixoApp.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/LixoApp.kt) lines 230, 316–325, 470–490: creating the first profile sets `autoStartTutorialForProfileId = created.id` and navigates to `PROFILE_SELECT_AND_TUTORIAL` with `startTutorialImmediately = true`. Tapping any profile with `!profile.tutorialCompleted` in `ProfileSelectAndTutorialScreen` (lines 155–159, 207–211) also forces `showTutorialStage = true` before the child can ever reach `MAP_HOME`.
- [Repositories.kt](composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt) lines 612–629: `completeTutorial(profileId)` unconditionally overwrites `EquipmentSlot.HAT` with `tutorialRewardItemId`. Once reading intro moves to first-time reading, a child may have already played Math/English/Geography and equipped another hat first — `completeTutorial` must unlock the starter hat without overwriting an already-equipped hat.
- All reading sessions enter through one place: `LixoApp.kt:331` (`if (playingTask.type == TaskType.READING)`).

## Steps

### 1. Reset stale recognizer in `AndroidSpeechRecognitionEngine.startListening`
In [composeApp/src/androidMain/kotlin/se/lixo/app/platform/PlatformAndroid.kt](composeApp/src/androidMain/kotlin/se/lixo/app/platform/PlatformAndroid.kt) around line 340:
- At the top of `startListening(...)`, if `speechRecognizer != null || shouldKeepListening`, call `cancelListening()` first (matching `IosSpeechRecognitionEngine.kt:115`) before checking availability/permission and starting recognition.

### 2. Extract `ReadingIntroductionScreen` with real voice listening (matching `ReadingActivityScreen`)
Create [composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/reading/ReadingIntroductionScreen.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/reading/ReadingIntroductionScreen.kt), moving the interactive tutorial stage out of `ProfileSelectAndTutorialScreen.kt` (lines 298–640):
- Signature:
  ```kotlin
  @Composable
  fun ReadingIntroductionScreen(
      profile: ChildProfile,
      alignmentEngine: ForcedAlignmentEngine,
      sttEngine: SpeechRecognitionEngine,
      ttsEngine: TextToSpeechEngine,
      showSwedishTtsButtons: Boolean,
      onTutorialCompleted: (ChildProfile) -> Unit,
      onCloseToMap: () -> Unit
  )
  ```
- **Top bar & back handling**: include a top bar Close (`X`) button (matching `ReadingActivityScreen.kt:269-288`) and `PlatformBackHandler(enabled = true)` that call `sttEngine.cancelListening()` and `onCloseToMap()` without marking `tutorialCompleted = true`.
- **Single-owner `LaunchedEffect` STT lifecycle** (matching `ReadingActivityScreen.kt:203-246`):
  - Tapping `TUTORIAL_ALLOW_MIC_BTN` (`"Starta med röst"`) immediately sets `sessionState = alignmentEngine.startSession(storyText = BalanceConfig.TUTORIAL_STORY_SV, mode = ReadingMode.AI_LISTENING, isTimedChallengeRequested = false)` and `selectedMode = ReadingMode.AI_LISTENING` (preventing double-taps because the prompt buttons leave composition immediately).
  - Inside `LaunchedEffect(selectedMode)`:
    - When `selectedMode == ReadingMode.AI_LISTENING`:
      1. Call `val granted = sttEngine.requestMicrophonePermission()`.
      2. If `!granted`: switch `selectedMode = ReadingMode.MANUAL` and `sessionState = alignmentEngine.startSession(storyText = BalanceConfig.TUTORIAL_STORY_SV, mode = ReadingMode.MANUAL, isTimedChallengeRequested = false)`, then `return@LaunchedEffect`.
      3. Launch the collector **first**:
         ```kotlin
         launch {
             sttEngine.recognizedTokens.collect { tokens ->
                 val prevIndex = sessionState.currentWordIndex
                 sessionState = alignmentEngine.processRecognizedTokens(sessionState, tokens)
                 if (sessionState.currentWordIndex > prevIndex) {
                     millisSinceLastWordAdvance = 0L
                 }
                 sttEngine.updateExpectedPosition(sessionState.upcomingWordsForStt)
             }
         }
         ```
      4. Then call `sttEngine.updateExpectedPosition(sessionState.upcomingWordsForStt)` and `sttEngine.startListening(languageIso = "sv-SE", expectedWords = sessionState.sttExpectedWords)`.
  - Observe `val sttState by sttEngine.state.collectAsState()`. If `selectedMode == ReadingMode.AI_LISTENING && !sessionState.isCompleted && (sttState == SttEngineState.ERROR_ENGINE_UNAVAILABLE || sttState == SttEngineState.ERROR_MIC_PERMISSION_DENIED)`, show a non-blocking button to switch to manual reading (`ReadingMode.MANUAL`) so the child is never stuck on a device without STT.
  - In `LaunchedEffect(selectedMode, sessionState.isCompleted)`:
    - Tick `millisSinceLastWordAdvance += 250L` and pass it to `alignmentEngine.onTick(...)` while `!sessionState.isCompleted`.
    - When `sessionState.isCompleted` becomes `true`, call `sttEngine.stopListening()`.
  - Keep `DisposableEffect(Unit) { onDispose { sttEngine.cancelListening() } }`.
- **Replace simulate button with real AI reading controls**:
  - Remove the `LixoStrings.READING_SIMULATE_VOICE_BTN` (`"LÄS NÄSTA ORD"`) button completely.
  - While `selectedMode == ReadingMode.AI_LISTENING && !sessionState.isCompleted && !sessionState.isAwaitingUnreadWords`, render the same countdown bubble (`reading_ai_countdown_bubble`) → `LixoStrings.READING_LAST_WORD_MISSED_BTN` (`"Jag har läst klart"`) fallback as `ReadingActivityScreen.kt:581-635` (calling `alignmentEngine.creditMissedLastWord(sessionState)`).
  - Keep the yellow unread-words banner and `READING_CONTINUE_WITH_YELLOW_BTN` flow (`sessionState.isAwaitingUnreadWords`), the manual reading countdown button, the parent-skippable `TUTORIAL_SKIP_BTN` (`profile.tutorialSkippableByParent`), and the completion celebration card (`TUTORIAL_REWARD_BANNER`).
  - Completion CTA button calls `onTutorialCompleted(profile)` with label `LixoStrings.TUTORIAL_CONTINUE_TO_READING_BTN.uppercase()`.

### 3. Update `LixoStrings.kt` copy for reading introduction
In [composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt) lines 35–44:
- Update `TUTORIAL_WELCOME_TITLE` to `"Prova att läsa högt"` (clear reading introduction title instead of first-app-open `"Välkommen till Lixo"`).
- Add `const val TUTORIAL_CONTINUE_TO_READING_BTN = "Fortsätt till sagan"` (keep `TUTORIAL_CONTINUE_TO_MAP_BTN` if still referenced anywhere, or replace its sole usage in `ReadingIntroductionScreen`).

### 4. Simplify `ProfileSelectAndTutorialScreen` to profile selection only
In [composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/onboarding/ProfileSelectAndTutorialScreen.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/onboarding/ProfileSelectAndTutorialScreen.kt):
- Remove the `showTutorialStage` state and entire `else` tutorial branch (lines 94–96, 297–640).
- Tapping a profile card or `"Starta bana"` always calls `onSelectProfile(profile); onEnterMap(profile)` regardless of `profile.tutorialCompleted`.
- Remove unused parameters (`sttEngine`, `startTutorialImmediately`, `onTutorialCompleted`) or give them default no-op values only if needed — updating the two call sites (`LixoApp.kt` and `SiblingDuplicateNameTest.kt`) cleanly is preferred.

### 5. Trigger `ReadingIntroductionScreen` on first-time reading in `LixoApp.kt`
In [composeApp/src/commonMain/kotlin/se/lixo/app/ui/LixoApp.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/LixoApp.kt):
- Remove `autoStartTutorialForProfileId` (line 230 and all references at lines 321, 478, 480, 482, 486).
- In `FirstProfileSetupScreen`'s `onCreateProfile` (lines 319–324):
  ```kotlin
  onCreateProfile = { name, age ->
      repository.createProfile(name, age)
      activeGameplayLevel = null
      activeBonusSession = null
      currentDestination = LixoMainDestination.MAP_HOME
  }
  ```
- In the `playingLevel != null && playingTask != null` branch (line 331):
  ```kotlin
  if (playingTask.type == TaskType.READING) {
      if (!activeProfile.tutorialCompleted) {
          ReadingIntroductionScreen(
              profile = activeProfile,
              alignmentEngine = alignmentEngine,
              sttEngine = sttEngine,
              ttsEngine = ttsEngine,
              showSwedishTtsButtons = showSwedishTts,
              onTutorialCompleted = { profile ->
                  repository.completeTutorial(profile.id)
              },
              onCloseToMap = {
                  activeGameplayLevel = null
                  activeBonusSession = null
              }
          )
      } else {
          ReadingActivityScreen(...)
      }
  }
  ```
  When `repository.completeTutorial(profile.id)` runs, `activeProfile.tutorialCompleted` flips to `true`, seamlessly transitioning into `ReadingActivityScreen` for the level the child selected.

### 6. Preserve an already-equipped hat in `completeTutorial`
In [composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt](composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt) lines 612–629:
- In `completeTutorial(profileId: String)`, still unlock `rewardId`, and only auto-equip `EquipmentSlot.HAT to rewardId` if `EquipmentSlot.HAT !in p.appearance.equipped`:
  ```kotlin
  val updatedEquipped = if (EquipmentSlot.HAT in p.appearance.equipped) {
      p.appearance.equipped
  } else {
      p.appearance.equipped + (EquipmentSlot.HAT to rewardId)
  }
  ```

### 7. Update existing tests & add new tests
- **Unit test** in [composeApp/src/commonTest/kotlin/se/lixo/app/ProfileStoreTest.kt](composeApp/src/commonTest/kotlin/se/lixo/app/ProfileStoreTest.kt):
  - Add `completeTutorial_keepsAlreadyEquippedHat_whenChildEarnedHatBeforeReading()` verifying that if a profile already equipped a hat (e.g. from Math/Geography) before completing the reading intro, `completeTutorial` unlocks the starter hat and sets `tutorialCompleted = true` without overwriting the equipped hat.
- **Instrumented tests** in `androidApp/src/androidTest/kotlin/se/lixo/app/verify/`:
  - Update [FirstProfileSetupTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/FirstProfileSetupTest.kt):
    - Creating the first profile lands on `MAP_HOME` (assert `LixoStrings.TUTORIAL_WELCOME_TITLE` does NOT exist, `LixoStrings.NAV_LEARN` / `LixoStrings.WORLD_SWEDISH_TITLE` exists, `created.tutorialCompleted == false`).
    - Pressing Back from `MAP_HOME` goes to `PROFILE_SELECT_TITLE` showing `"Ella"`.
    - Add a test verifying that starting a **Math** level on a fresh profile opens `MathActivityScreen` directly (no reading intro), while starting a **Reading** level (`level_1`) shows `ReadingIntroductionScreen` (`LixoStrings.TUTORIAL_WELCOME_TITLE`), and completing/skipping it transitions into `ReadingActivityScreen` for `level_1`.
  - Update [ProfilePersistenceTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/ProfilePersistenceTest.kt) line 111: after creating `"Testa"`, assert the map is shown (`LixoStrings.NAV_LEARN`) instead of `LixoStrings.TUTORIAL_WELCOME_TITLE`.
  - Update [TutorialUnreadWordsTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/TutorialUnreadWordsTest.kt), [SttToleranceReadingTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/SttToleranceReadingTest.kt) (`tutorial_aliasAndSwallowedWords_noYellow`), and [ReadingWordLayoutStableTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/ReadingWordLayoutStableTest.kt) (`tutorial_highlightMove_keepsWordBoundsIdentical`) to render `ReadingIntroductionScreen` directly.
  - In `TutorialUnreadWordsTest.kt` (or a new `ReadingIntroductionVoiceTest.kt`), assert:
    - Tapping `TUTORIAL_ALLOW_MIC_BTN` subscribes to `sttEngine.recognizedTokens` **before** calling `sttEngine.startListening("sv-SE", expectedWords)`.
    - `LixoStrings.READING_SIMULATE_VOICE_BTN` does NOT exist during AI reading.
    - Spoken tokens advance the words and complete the tutorial, calling `sttEngine.stopListening()`.
    - Denying mic permission falls back cleanly to `ReadingMode.MANUAL`.
  - Update [SiblingDuplicateNameTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/SiblingDuplicateNameTest.kt) for the simplified `ProfileSelectAndTutorialScreen` signature.
  - Update [ScreenshotTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/screenshots/ScreenshotTest.kt) (`tutorialFlow`) to tap the first reading level from the map after creating `"Ella"`.
- **iOS smoke test** in [composeApp/src/iosTest/kotlin/se/lixo/app/ios/IosSmokeUiTest.kt](composeApp/src/iosTest/kotlin/se/lixo/app/ios/IosSmokeUiTest.kt):
  - Update `createProfile_startsTutorial` to assert landing on the map (`LixoStrings.NAV_LEARN` / `LixoStrings.WORLD_SWEDISH_TITLE`) instead of `LixoStrings.TUTORIAL_WELCOME_TITLE`.

## Tests / verification
- Host unit tests: `./gradlew :composeApp:testAndroidHostTest` (includes `ProfileStoreTest`).
- iOS compilation: `./gradlew :composeApp:compileKotlinIosSimulatorArm64`.
- Instrumented tests on `emulator-5554` (Pixel_10):
  `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.FirstProfileSetupTest,se.lixo.app.verify.ProfilePersistenceTest,se.lixo.app.verify.TutorialUnreadWordsTest,se.lixo.app.verify.SttToleranceReadingTest,se.lixo.app.verify.ReadingWordLayoutStableTest,se.lixo.app.verify.SiblingDuplicateNameTest`
- Manual check on real device: create a new profile → verify landing straight on the map (can play Math/English/Geography immediately) → tap Reading level 1 → verify Reading Introduction appears → tap `"Starta med röst"` → speak the intro story aloud and verify real-time word highlighting advances with human voice (and no `"LÄS NÄSTA ORD"` button is shown) → tap `"Fortsätt till sagan"` → verify level 1 reading starts.

## Open questions
