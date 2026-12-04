# 085 — In-app privacy policy link in Parent Dashboard

## Type
feature

## Goal
Add an in-app link to `https://lixo-fd45d.web.app/privacy` inside the Parent Dashboard's GDPR card so Lixo meets Google Play's requirement for an in-app privacy policy link while keeping external web navigation behind the parental gate.

## Context
- [composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/parent/ParentGateAndDashboardScreen.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/parent/ParentGateAndDashboardScreen.kt) lines 900–1061: renders the **"Integritet & data (GDPR)"** `LixoCard` inside the unlocked Parent Dashboard (already protected by the math parental gate, which keeps external links out of reach of children per Google Play Families Policy). Currently it shows `PARENT_GDPR_PRIVACY_NOTE` and the `Crashlytics samtycke` toggle, with no link to the hosted privacy policy.
- [composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt) lines 271–288: holds the Swedish GDPR & privacy strings (`PARENT_GDPR_TITLE`, `PARENT_GDPR_PRIVACY_NOTE`, etc.).
- Compose Multiplatform provides `androidx.compose.ui.platform.LocalUriHandler` on both Android (fires `ACTION_VIEW`) and iOS (`UIApplication.sharedApplication.openURL`), and it can be overridden via `CompositionLocalProvider(LocalUriHandler provides ...)` in Compose instrumented tests without leaving the app.
- Reference instrumented tests for `ParentGateAndDashboardScreen`: [androidApp/src/androidTest/kotlin/se/lixo/app/verify/ParentRenameProfileTest.kt](androidApp/src/androidTest/kotlin/se/lixo/app/verify/ParentRenameProfileTest.kt) (unlocks gate with `MathEngine().generateParentGateChallenge(7).second`).

## Steps

### 1. Add privacy policy URL and button label strings
In [composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt) (next to `PARENT_GDPR_PRIVACY_NOTE` around line 273):
- Add `const val PRIVACY_POLICY_URL = "https://lixo-fd45d.web.app/privacy"`
- Add `const val PARENT_PRIVACY_POLICY_BTN = "Läs integritetspolicy"`

### 2. Add the link button in `ParentGateAndDashboardScreen`
In [composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/parent/ParentGateAndDashboardScreen.kt](composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/parent/ParentGateAndDashboardScreen.kt):
- Import `androidx.compose.ui.platform.LocalUriHandler`.
- Grab `val uriHandler = LocalUriHandler.current` inside `ParentGateAndDashboardScreen`.
- Inside the **GDPR & Data Security** `LixoCard` (after the `Crashlytics samtycke` `Row`, around line 1059):
  - Add `Spacer(Modifier.height(14.dp))`.
  - Add a full-width outline `LixoButton` matching the existing dashboard button style:
    ```kotlin
    LixoButton(
        onClick = { runCatching { uriHandler.openUri(LixoStrings.PRIVACY_POLICY_URL) } },
        variant = LixoButtonVariant.OUTLINE,
        height = 48.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_privacy_policy_button")
    ) {
        Text(
            text = LixoStrings.PARENT_PRIVACY_POLICY_BTN,
            style = MaterialTheme.typography.labelMedium,
            color = LixoColors.TextPrimary
        )
    }
    ```
  - Wrapping `openUri` in `runCatching` prevents an `ActivityNotFoundException` crash on devices with no browser installed.

### 3. Add unit & instrumented verification
- **Unit test** (in `composeApp/src/commonTest/` or `composeApp/src/androidHostTest/kotlin/se/lixo/app/`): assert `LixoStrings.PRIVACY_POLICY_URL == "https://lixo-fd45d.web.app/privacy"` and `LixoStrings.PARENT_PRIVACY_POLICY_BTN.isNotBlank()` so the URL cannot be accidentally broken or emptied.
- **Instrumented test**: create `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ParentPrivacyLinkTest.kt` (FQCN `se.lixo.app.verify.ParentPrivacyLinkTest`), modeled on `ParentRenameProfileTest`:
  - Render `LixoTheme { CompositionLocalProvider(LocalUriHandler provides recordingUriHandler) { ParentGateAndDashboardScreen(...) } }` against a real `LixoRepository` on a test Room DB.
  - Unlock the parent gate with `MathEngine().generateParentGateChallenge(7).second`.
  - Scroll to `onNodeWithTag("parent_privacy_policy_button")` (`performScrollTo()`), assert it displays `LixoStrings.PARENT_PRIVACY_POLICY_BTN`, capture a screenshot (`085_parent_privacy_link.png`), click it, and assert `recordingUriHandler` received `"https://lixo-fd45d.web.app/privacy"`.
- Verify `:composeApp:compileKotlinIosSimulatorArm64` compiles cleanly (confirming `LocalUriHandler` works on iOS too).

## Tests / verification
- Host unit test: `:composeApp:testAndroidHostTest` (includes URL/label constant check).
- iOS compilation: `:composeApp:compileKotlinIosSimulatorArm64`.
- Instrumented test on `emulator-5554` (Pixel_10):
  `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.ParentPrivacyLinkTest`
- Visual check: `085_parent_privacy_link.png` shows the `"Läs integritetspolicy"` button cleanly inside the `"Integritet & data (GDPR)"` card.

## Open questions
