# 068 — Centrera innehållet i ItemUnlockedDialog vid bekräftelse (Påtagen!)

**Type**: bug  
**Depends on**: none

## Goal
När spelaren låser upp ett föremål från en kista och trycker på "TA PÅ NU" ersätts knapparna med bekräftelsen "✓ Påtagen!". I detta bekräftelseläge ska hela innehållet i dialogkortet förbli horisontellt centrerat istället för att kollapsa och vänsterställas.

## Context

### Relevant files
- `composeApp/src/commonMain/kotlin/se/lixo/app/ui/components/celebration/UnlockDialogs.kt:60-176` (`ItemUnlockedDialog`)
- `composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoComponents.kt:203-232` (`LixoCard`)

### Current behaviour
1. När `ItemUnlockedDialog` visas med `equipped == false` visas knapparna "TA PÅ NU" och "Stäng". Båda har `modifier = Modifier.fillMaxWidth()`. Det gör att `Column` expanderas till att fylla kortets hela tillgängliga bredd, och `horizontalAlignment = Alignment.CenterHorizontally` centrerar rubrik, föremålsruta, namn och tagg snyggt i mitten av kortet.
2. När användaren trycker på "TA PÅ NU" sätts `equipped = true`.
3. Knapparna tas bort från kompositionen och ersätts av `Row` ("✓ Påtagen!").
4. Nu finns det inget element kvar inuti `Column` som har `Modifier.fillMaxWidth()` (det bredaste elementet är föremålets ljus- och bildruta på 200dp).
5. Eftersom `Column` i `ItemUnlockedDialog` saknar `modifier = Modifier.fillMaxWidth()` krymper kolumnens bredd från kortets fulla bredd till att omsluta sitt innehåll (~200dp).
6. Inuti `LixoCard` renderas innehållet i en `Box` som har default `contentAlignment = Alignment.TopStart`.
7. Den nu 200dp breda kolumnen placeras därför mot kortets vänstra kant (med kortets `contentPadding` på 24dp). Kortet behåller sin fulla bredd på skärmen (`Modifier.fillMaxWidth().padding(24.dp)`), men allt innehåll – rubriken "Nytt föremål!", föremålsbilden, titeln, sällsynthetstaggen och "✓ Påtagen!" – hamnar tydligt förskjutet åt vänster med ett stort tomt vitt utrymme på höger sida.

## Steps

1. **Lägg till `Modifier.fillMaxWidth()` på `Column` i `ItemUnlockedDialog`**
   I `composeApp/src/commonMain/kotlin/se/lixo/app/ui/components/celebration/UnlockDialogs.kt`:
   Ändra `Column(horizontalAlignment = Alignment.CenterHorizontally)` till:
   ```kotlin
   Column(
       modifier = Modifier.fillMaxWidth(),
       horizontalAlignment = Alignment.CenterHorizontally
   )
   ```
2. **Säkerställ konsekvens i `AvatarUnlockedDialog` och `NextChallengeDialog`**
   I samma fil (`UnlockDialogs.kt`):
   Kontrollera `AvatarUnlockedDialog` (rad ~207) och `NextChallengeDialog` (rad ~293) och säkerställ att deras inre `Column` också har `modifier = Modifier.fillMaxWidth()` så att de aldrig drabbas av samma problem om deras knappar ändras eller döljs.

## Tests / verification

1. **Instrumenterat Compose-test på enhet (Pixel 10 emulator, serial `emulator-5554`)**
   - Lägg till ett instrumenterat test i `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ItemUnlockedEquippedCenteringTest.kt`:
     - Rendera `ItemUnlockedDialog` i `LixoTheme` med ett föremål.
     - Klicka på "TA PÅ NU" (`LixoStrings.EQUIP_NOW_BTN`).
     - Vänta tills bekräftelseläget med "Påtagen!" / "✓" visas.
     - Kontrollera med semantik/bounds att `Nytt föremål!` och `LixoStrings.EQUIPPED_CONFIRM` ("Påtagen!") har sitt horisontella centrum (`boundsInRoot.center.x`) matchande kortets horisontella centrum (inom 2dp tolerans).
     - Fånga skärmdump med `shot("verify_068_equipped_centered")`.
   - Kör med:
     ```bash
     ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest \
       -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
       -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.ItemUnlockedEquippedCenteringTest
     ```
   - Verifiera att testet passerar och att skärmdumpen visar att innehållet är perfekt centrerat i kortet.

## Open questions
Inga.
