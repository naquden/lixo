# 064 — 100 more-advanced everyday English words introduced across levels 11–20 and used in the "?" bonus challenge

**Type**: feature  
**Depends on**: none

## Goal
Introduce **100 more-advanced, high-frequency everyday English words** directly across the second half of the English campaign (`order = 55..100`, Levels 11–20, 10 words per level) and have the repeatable end-of-course `"?"` bonus challenge (`bonus_course_en_1`) draw exclusively from these 100 words with same-word-class distractors, so every word is practiced in the levels first, is genuinely useful in everyday English, and prevents farming Epic (`Rarity.EPIC`) items on beginner or cognate words.

## Context
- **Why the current English progression & bonus level are too easy**:
  1. Currently `EnglishCurriculum.kt` (`composeApp/src/commonMain/kotlin/se/lixo/app/domain/content/EnglishCurriculum.kt`) has 20 levels (`orders = 5..100`) with only 5 words per level (100 words total). Even the second half (`order = 55..100`) relies heavily on concrete beginner nouns and direct Swedish cognates (`house`/`hus`, `door`/`dörr`, `book`/`bok`, `pen`/`penna`, `paper`/`papper`, `stone`/`sten`, `rain`/`regn`, `snow`/`snö`, `wind`/`vind`, `sun`/`sol`, `swim`/`simma`, `sing`/`sjunga`, `sword`/`svärd`, `shield`/`sköld`, `tower`/`torn`, `king`/`kung`, `princess`/`prinsessa`, `dragon`/`drake`, `crown`/`krona`, `magic`/`magi`, `moon`/`måne`, `night`/`natt`, `light`/`ljus`).
  2. In `CourseBonusCurriculum.kt:96-108`, the repeatable `"?"` end-of-course bonus level (`bonus_course_en_1`, which awards `Rarity.EPIC` on 3 stars / 0 mistakes) samples from all 20 levels (`order = 5..100`), mixing in Level 1–10 beginner words (`cat`, `dog`, `red`, `blue`, `one`, `two`, `apple`, `milk`, `egg`).
  3. In `EnglishChoices.kt:32-48`, when building choices for a mixed 10-question bonus task, distractors are drawn from the other 9 randomly sampled items in the task, often pairing a verb, adjective, or adverb with concrete noun distractors so the correct answer can be guessed by word class alone.
- ** Existing test constraints**:
  - `EnglishChoiceOrderTest.kt` and `EnglishPromptEmphasisTest.kt` (`androidTest`) test `level_5` (`order = 5`). Keeping Levels 1–10 (`order = 5..50`, 10 × 5 = 50 foundational beginner words) intact preserves all existing instrumented tests.
  - `LixoEnginesTest.kt:1388` asserts `20` English levels at `orders = 5, 10, ..., 100`. Keeping 20 levels while expanding Levels 11–20 (`order = 55..100`) from 5 words to **10 words per level** introduces **100 more-advanced everyday words** right inside the campaign levels (for **150 unique words total**: 50 foundational in `order = 5..50` + 100 more-advanced everyday words in `order = 55..100`).

## Steps

### 1. Expand Levels 11–20 (`order = 55..100`) in `EnglishCurriculum.kt` to 10 everyday words per level (100 words total)
Keep Levels 1–10 (`order = 5..50`, 50 foundational words) unchanged. Replace the 5-word lists in Levels 11–20 (`order = 55..100`) with **10 words per level (100 words total)** where every word is a high-frequency everyday English word (no archaic/fantasy filler and no obvious Swedish cognates), grouped by word class so within-level distractors always match in part of speech. Adjust `timeRequirementSeconds` on 10-word levels (`order = 55..100`) to `95`–`105` seconds:

1. **Level 11 (`order = 55`, `titleSv = "Vardag i hemmet"`, `difficulty = 4`, `timeRequirementSeconds = 95`)** — 10 everyday household nouns:
   - `kitchen` → `kök` (`"We eat breakfast in the kitchen."` / `"Vi äter frukost i köket."`)
   - `window` → `fönster` (`"Please close the window before it rains."` / `"Stäng gärna fönstret innan det regnar."`)
   - `chair` → `stol` (`"Sit down on the wooden chair."` / `"Sätt dig ner på trästolen."`)
   - `blanket` → `filt` (`"Pull the warm blanket over your shoulders."` / `"Dra den varma filten över axlarna."`)
   - `pillow` → `kudde` (`"My head rests on a soft pillow."` / `"Mitt huvud vilar på en mjuk kudde."`)
   - `mirror` → `spegel` (`"She looks in the mirror and brushes her hair."` / `"Hon tittar i spegeln och borstar håret."`)
   - `towel` → `handduk` (`"Dry your hands with a clean towel."` / `"Torka händerna med en ren handduk."`)
   - `stairs` → `trappa` (`"Walk carefully down the steep stairs."` / `"Gå försiktigt nerför den branta trappan."`)
   - `carpet` → `matta` (`"The puppy sleeps on the soft carpet."` / `"Valpen sover på den mjuka mattan."`)
   - `curtain` → `gardin` (`"Open the curtain to let the daylight in."` / `"Dra ifrån gardinen för att släppa in dagsljuset."`)

2. **Level 12 (`order = 60`, `titleSv = "Saker vi använder"`, `difficulty = 4`, `timeRequirementSeconds = 95`)** — 10 everyday objects:
   - `bag` → `väska` (`"Pack your school bag for tomorrow."` / `"Packa din skolväska inför imorgon."`)
   - `pocket` → `ficka` (`"I keep my house key in my pocket."` / `"Jag har min husnyckel i fickan."`)
   - `umbrella` → `paraply` (`"Bring an umbrella when the sky is grey."` / `"Ta med ett paraply när himlen är grå."`)
   - `scissors` → `sax` (`"Cut the wrapping paper with scissors."` / `"Klipp omslagspappret med en sax."`)
   - `plate` → `tallrik` (`"Put the sandwiches on a big plate."` / `"Lägg smörgåsarna på en stor tallrik."`)
   - `spoon` → `sked` (`"Stir the warm soup with a spoon."` / `"Rör om i den varma soppan med en sked."`)
   - `bottle` → `flaska` (`"Fill your water bottle before practice."` / `"Fyll din vattenflaska före träningen."`)
   - `candle` → `stearinljus` (`"We lit a candle on the dinner table."` / `"Vi tände ett stearinljus på middagsbordet."`)
   - `envelope` → `kuvert` (`"Put the birthday card inside the envelope."` / `"Lägg födelsedagskortet i kuvertet."`)
   - `flashlight` → `ficklampa` (`"We needed a flashlight in the dark attic."` / `"Vi behövde en ficklampa på den mörka vinden."`)

3. **Level 13 (`order = 65`, `titleSv = "Platser och omgivning"`, `difficulty = 4`, `timeRequirementSeconds = 95`)** — 10 everyday places & nature nouns:
   - `mountain` → `berg` (`"The high mountain is covered with clouds."` / `"Det höga berget är täckt av moln."`)
   - `river` → `flod` (`"A wide river flows through the town."` / `"En bred flod rinner genom staden."`)
   - `bridge` → `bro` (`"We rode our bikes across the bridge."` / `"Vi cyklade över bron."`)
   - `forest` → `skog` (`"We followed a narrow path through the forest."` / `"Vi följde en smal stig genom skogen."`)
   - `island` → `ö` (`"The ferry takes us out to the island."` / `"Färjan tar oss ut till ön."`)
   - `beach` → `strand` (`"We looked for shells along the beach."` / `"Vi letade efter snäckor längs stranden."`)
   - `garden` → `trädgård` (`"Tomatoes and carrots grow in our garden."` / `"Tomater och morötter växer i vår trädgård."`)
   - `square` → `torg` (`"People buy fresh fruit at the town square."` / `"Folk köper färsk frukt på torget."`)
   - `library` → `bibliotek` (`"We borrowed three books from the library."` / `"Vi lånade tre böcker på biblioteket."`)
   - `neighbor` → `granne` (`"Our friendly neighbor watered the plants."` / `"Vår snälla granne vattnade växterna."`)

4. **Level 14 (`order = 70`, `titleSv = "Tid, måltider och vardag"`, `difficulty = 5`, `timeRequirementSeconds = 100`)** — 10 everyday time & routine nouns:
   - `cloud` → `moln` (`"A dark cloud hid the afternoon sun."` / `"Ett mörkt moln dolde eftermiddagssolen."`)
   - `weather` → `väder` (`"We stayed indoors because of the bad weather."` / `"Vi stannade inomhus på grund av det dåliga vädret."`)
   - `morning` → `morgon` (`"The birds are loud early in the morning."` / `"Fåglarna låter högt tidigt på morgonen."`)
   - `evening` → `kväll` (`"We play board games together in the evening."` / `"Vi spelar sällskapsspel tillsammans på kvällen."`)
   - `week` → `vecka` (`"Grandma is visiting us next week."` / `"Mormor hälsar på oss nästa vecka."`)
   - `month` → `månad` (`"My birthday is in the middle of the month."` / `"Min födelsedag är i mitten av månaden."`)
   - `breakfast` → `frukost` (`"Oatmeal and berries make a good breakfast."` / `"Gröt och bär blir en bra frukost."`)
   - `dinner` → `middag` (`"Everyone helped cook dinner tonight."` / `"Alla hjälpte till att laga middag ikväll."`)
   - `homework` → `läxa` (`"I finished my math homework before dinner."` / `"Jag gjorde klart min matteläxa före middagen."`)
   - `vacation` → `semester` (`"Our family went camping on our vacation."` / `"Vår familj åkte och campade på semestern."`)

5. **Level 15 (`order = 75`, `titleSv = "Vardagens aktiviteter"`, `difficulty = 5`, `timeRequirementSeconds = 100`)** — 10 everyday action verbs:
   - `run` → `springa` (`"We had to run to catch the bus."` / `"Vi var tvungna att springa för att hinna med bussen."`)
   - `jump` → `hoppa` (`"How far can you jump from the line?"` / `"Hur långt kan du hoppa från linjen?"`)
   - `sleep` → `sova` (`"You need to sleep well before a long day."` / `"Du behöver sova gott inför en lång dag."`)
   - `walk` → `promenera` (`"We usually walk to school together."` / `"Vi brukar promenera till skolan tillsammans."`)
   - `write` → `skriva` (`"Remember to write your name at the top."` / `"Kom ihåg att skriva ditt namn högst upp."`)
   - `listen` → `lyssna` (`"Listen carefully to the instructions."` / `"Lyssna noga på instruktionerna."`)
   - `watch` → `titta på` (`"Can we watch a movie after dinner?"` / `"Kan vi titta på en film efter middagen?"`)
   - `carry` → `bära` (`"Let me help you carry that heavy box."` / `"Låt mig hjälpa dig att bära den där tunga lådan."`)
   - `clean` → `städa` (`"We always clean our rooms on Saturdays."` / `"Vi städar alltid våra rum på lördagar."`)
   - `build` → `bygga` (`"They want to build a cabin in the woods."` / `"De vill bygga en koja i skogen."`)

6. **Level 16 (`order = 80`, `titleSv = "Känslor och tillstånd"`, `difficulty = 5`, `timeRequirementSeconds = 100`)** — 10 everyday feeling & state adjectives:
   - `big` → `stor` (`"They moved into a big apartment."` / `"De flyttade in i en stor lägenhet."`)
   - `small` → `liten` (`"This jacket is too small for me now."` / `"Den här jackan är för liten för mig nu."`)
   - `fast` → `snabb` (`"The express train is very fast."` / `"Snabbtåget är väldigt snabbt."`)
   - `slow` → `långsam` (`"Traffic was very slow this morning."` / `"Trafiken var väldigt långsam i morse."`)
   - `happy` → `glad` (`"She was happy to see her cousins again."` / `"Hon blev glad att träffa sina kusiner igen."`)
   - `tired` → `trött` (`"He felt tired after the football match."` / `"Han kände sig trött efter fotbollsmatchen."`)
   - `angry` → `arg` (`"Don't be angry about the spilled juice."` / `"Var inte arg över den utspillda juicen."`)
   - `afraid` → `rädd` (`"The little dog is afraid of thunder."` / `"Den lilla hunden är rädd för åska."`)
   - `thirsty` → `törstig` (`"Running in the heat makes you thirsty."` / `"Att springa i värmen gör dig törstig."`)
   - `excited` → `förväntansfull` (`"Everyone is excited about the school trip."` / `"Alla är förväntansfulla inför skolresan."`)

7. **Level 17 (`order = 85`, `titleSv = "Beskriva vardagen"`, `difficulty = 5`, `timeRequirementSeconds = 100`)** — 10 everyday descriptive adjectives:
   - `heavy` → `tung` (`"My backpack is full of heavy books."` / `"Min ryggsäck är full av tunga böcker."`)
   - `empty` → `tom` (`"The milk carton in the fridge is empty."` / `"Mjölkpaketet i kylskåpet är tomt."`)
   - `dirty` → `smutsig` (`"Take off your dirty boots in the hall."` / `"Ta av dina smutsiga stövlar i hallen."`)
   - `quiet` → `tyst` (`"Please be quiet while the baby sleeps."` / `"Var snäll och var tyst medan bebisen sover."`)
   - `loud` → `högljudd` (`"The music from the speaker was too loud."` / `"Musiken från högtalaren var för högljudd."`)
   - `early` → `tidig` (`"We caught an early train to the city."` / `"Vi tog ett tidigt tåg in till stan."`)
   - `late` → `sen` (`"Hurry up or we will be late for class."` / `"Skynda dig annars blir vi sena till lektionen."`)
   - `easy` → `enkel` (`"The first question on the test was easy."` / `"Den första frågan på provet var enkel."`)
   - `difficult` → `svår` (`"That puzzle was really difficult to solve."` / `"Det där pusslet var riktigt svårt att lösa."`)
   - `important` → `viktig` (`"It is important to wear a bike helmet."` / `"Det är viktigt att ha cykelhjälm."`)

8. **Level 18 (`order = 90`, `titleSv = "Samtal och tankar"`, `difficulty = 6`, `timeRequirementSeconds = 105`)** — 10 everyday conversation & mental verbs:
   - `borrow` → `låna` (`"May I borrow your eraser for a second?"` / `"Får jag låna ditt suddgummi en sekund?"`)
   - `forget` → `glömma` (`"Don't forget to lock the front door."` / `"Glöm inte att låsa ytterdörren."`)
   - `remember` → `minnas` (`"Do you remember where we parked the bikes?"` / `"Minns du var vi ställde cyklarna?"`)
   - `choose` → `välja` (`"You can choose which game we play first."` / `"Du får välja vilket spel vi spelar först."`)
   - `explain` → `förklara` (`"Can you explain how the rules work?"` / `"Kan du förklara hur reglerna fungerar?"`)
   - `promise` → `lova` (`"I promise to call when I get home."` / `"Jag lovar att ringa när jag kommer hem."`)
   - `decide` → `bestämma` (`"We couldn't decide what to eat for lunch."` / `"Vi kunde inte bestämma vad vi skulle äta till lunch."`)
   - `answer` → `svara` (`"Nobody was home to answer the phone."` / `"Ingen var hemma och kunde svara i telefonen."`)
   - `believe` → `tro` (`"I can't believe how fast the summer went."` / `"Jag kan inte tro hur fort sommaren gick."`)
   - `wait` → `vänta` (`"Wait for me by the bus stop after school."` / `"Vänta på mig vid busshållplatsen efter skolan."`)

9. **Level 19 (`order = 95`, `titleSv = "Fler vardagsverb"`, `difficulty = 6`, `timeRequirementSeconds = 105`)** — 10 everyday action & interaction verbs:
   - `arrive` → `anlända` (`"What time does the train arrive?"` / `"Vilken tid anländer tåget?"`)
   - `leave` → `lämna` (`"We have to leave in ten minutes."` / `"Vi måste lämna huset om tio minuter."`)
   - `hurry` → `skynda sig` (`"We need to hurry before the shop closes."` / `"Vi måste skynda oss innan affären stänger."`)
   - `change` → `ändra` (`"Did you change your mind about the movie?"` / `"Ändrade du dig angående filmen?"`)
   - `catch` → `fånga` (`"Try to catch the ball with both hands."` / `"Försök fånga bollen med båda händerna."`)
   - `throw` → `kasta` (`"Throw your apple core into the compost bin."` / `"Kasta ditt äppelskrutt i komposten."`)
   - `break` → `ha sönder` (`"Be careful so you don't break the glass."` / `"Var försiktig så att du inte har sönder glaset."`)
   - `spend` → `spendera` (`"How did you spend your weekend?"` / `"Hur spenderade du din helg?"`)
   - `share` → `dela` (`"Would you like to share this orange with me?"` / `"Vill du dela den här apelsinen med mig?"`)
   - `search` → `leta` (`"We had to search everywhere for the lost glove."` / `"Vi fick leta överallt efter den borttappade vanten."`)

10. **Level 20 (`order = 100`, `titleSv = "Tid, ordning och sammanhang"`, `difficulty = 6`, `timeRequirementSeconds = 105`)** — 10 everyday time/frequency adverbs & connectors:
    - `tomorrow` → `imorgon` (`"We have sports day at school tomorrow."` / `"Vi har friluftsdag i skolan imorgon."`)
    - `yesterday` → `igår` (`"It rained almost the whole day yesterday."` / `"Det regnade nästan hela dagen igår."`)
    - `always` → `alltid` (`"She always brushes her teeth before bed."` / `"Hon borstar alltid tänderna innan hon lägger sig."`)
    - `never` → `aldrig` (`"He has never tried skiing before."` / `"Han har aldrig provat att åka skidor förut."`)
    - `sometimes` → `ibland` (`"Sometimes we eat pancakes on Thursdays."` / `"Ibland äter vi pannkakor på torsdagar."`)
    - `already` → `redan` (`"Have you already finished your lunch?"` / `"Har du redan ätit upp din lunch?"`)
    - `together` → `tillsammans` (`"We walked home together after practice."` / `"Vi gick hem tillsammans efter träningen."`)
    - `enough` → `tillräckligt` (`"Is there enough milk for everyone?"` / `"Finns det tillräckligt med mjölk åt alla?"`)
    - `suddenly` → `plötsligt` (`"Suddenly the lights went out in the kitchen."` / `"Plötsligt slocknade lamporna i köket."`)
    - `immediately` → `genast` (`"Please come inside immediately."` / `"Kom in genast är du snäll."`)

### 2. Wire the 100 advanced everyday words (`order = 55..100`) into `CourseBonusCurriculum.kt`
1. In `EnglishCurriculum.kt`, expose:
   ```kotlin
   val ADVANCED_EVERYDAY_ITEMS: List<EnglishGlosaItem> =
       LEVELS.filter { it.order >= 55 }.flatMap { it.items }
   ```
   (which contains all **100** words introduced in Levels 11–20, `order = 55..100`).
2. In `composeApp/src/commonMain/kotlin/se/lixo/app/domain/content/CourseBonusCurriculum.kt` (`:96-108`):
   - For `Subject.ENGLISH`, build the 10-question `"?"` bonus task from the `order >= 55` tasks in `courseTasks` (the 100 more-advanced everyday words introduced in Levels 11–20), falling back to all `courseTasks` only if no `order >= 55` level is present in a synthetic test fixture:
     ```kotlin
     Subject.ENGLISH -> {
         val advancedLevels = courseLevels.filter { it.order >= 55 }
         val sourceTasks = if (advancedLevels.isNotEmpty()) {
             advancedLevels.mapNotNull { tasksById[it.taskId] }
         } else {
             courseTasks
         }
         val allGlosor = sourceTasks
             .flatMap { it.englishItems }
             .distinctBy { it.englishWord.lowercase() }
         val picked = sampleToCount(allGlosor, QUESTION_COUNT, random)
         ...
     ```

### 3. Keep distractors in the same word-class / level group in `EnglishChoices.kt`
In `composeApp/src/commonMain/kotlin/se/lixo/app/domain/content/EnglishChoices.kt`:
- When `build(item, taskItems, random)` selects 3 distractors for `item`:
  - Look up `item`'s level/group peers from `EnglishCurriculum.LEVELS` (matching the `en_<order>_` prefix of `item.id`) so that even in a mixed 10-question `"?"` bonus run, an adverb from `order = 100` (`tomorrow`, `always`, `suddenly`) gets other adverbs from `order = 100` as distractors, a verb from `order = 75/90/95` gets other verbs, and an adjective from `order = 80/85` gets other adjectives, before falling back to other `taskItems` and `FALLBACK_DISTRACTORS_SV`.

## Tests / verification
- **Unit tests (`commonTest` & `androidHostTest`)**:
  - `EnglishCurriculumTest.kt`:
    - Update `englishCurriculum_has20DistinctLevelsWith5WordsEach` (rename to `englishCurriculum_has20DistinctLevelsWith50FoundationalAnd100AdvancedEverydayWords`):
      - Asserts 20 levels at `orders = 5..100 step 5`.
      - Asserts Levels 1–10 (`order = 5..50`) have 5 items each (50 foundational words) and Levels 11–20 (`order = 55..100`) have **10 items each (100 advanced everyday words)**, totalling **150 unique English words** with 0 duplicate IDs or words.
      - Asserts `EnglishCurriculum.ADVANCED_EVERYDAY_ITEMS.size == 100`.
    - `englishChoices_everyItemInAll20LevelsHas4UniqueChoices`: verifies all 150 items across all 20 levels produce 4 unique choices containing the correct Swedish translation.
  - `CourseBonusTest.kt`:
    - Add `englishBonusTask_samplesFrom100AdvancedEverydayWords_neverEarlyLevels`: verifies across 20 random seeds that `bonus_course_en_1` always picks 10 unique words from `order = 55..100` (`ADVANCED_EVERYDAY_ITEMS`) and never includes any `order <= 50` word (`cat`, `dog`, `red`, `one`, etc.).
  - Run `./gradlew :composeApp:testAndroidHostTest`.
- **Instrumented tests (`emulator-5554`)**:
  - `se.lixo.app.verify.EnglishChoiceOrderTest` and `se.lixo.app.verify.EnglishPromptEmphasisTest`.

## Open questions
None.
