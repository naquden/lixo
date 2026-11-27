# 075 — Rewrite all 40 Swedish stories as one continuous Earth-science expedition with Lixo, Billy, and Koko

**Type**: feature  
**Depends on**: none (compatible with pending `073` — `level_1` retains exact `33`-word count so expected reading duration at `40` WPM stays `50s`)

## Goal

Replace all 40 Swedish reading stories (`course_sv_1`, `course_sv_2`, `course_sv_3`) with a brand-new, tightly serialized 40-chapter adventure starring **Lixo** the cat and **Billy** the dog (joined on the island by **Koko** the monkey): exploring deeper and deeper into an uncharted jungle, discovering a hidden submarine to explore the ocean down to the seabed, making an emergency landing on a mysterious volcanic island when the submarine springs a leak, descending through the volcano to the center of the Earth where the core is dying and threatening Earth's rotation and magnetic shield, reigniting the core together, and returning home — teaching reading-aloud fluency alongside real facts about nature, the ocean, and planet Earth in every single level.

## Context

- **Dual source of truth for bundled Swedish stories & courses**:
  1. `composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt`:
     - `seedInitialData()` (`:427-429`) seeds `course_sv_1`, `course_sv_2`, and `course_sv_3` (`version = 1` locally so remote `version >= 2` triggers delta sync).
     - `buildSeedCampaignLevelsAndTasks` (`:1566-1685`) defines `val swedishStories: List<Pair<String, String>>` (40 `(title, storyText)` pairs) mapped across the 40 Swedish `order` slots in `1..100` (`order % 5 != 0 && order % 2 == 1`):
       - `course_sv_1` (`order <= 33`, 14 levels: `1, 3, 7, 9, 11, 13, 17, 19, 21, 23, 27, 29, 31, 33`; `minGrade = 1`, `difficulty = 1..2`, `referenceWpm = 40..55`).
       - `course_sv_2` (`order 37..67`, 13 levels: `37, 39, 41, 43, 47, 49, 51, 53, 57, 59, 61, 63, 67`; `minGrade = 2`, `difficulty = 3..4`, `referenceWpm = 70..85`).
       - `course_sv_3` (`order 69..99`, 13 levels: `69, 71, 73, 77, 79, 81, 83, 87, 89, 91, 93, 97, 99`; `minGrade = 3`, `difficulty = 5..6`, `referenceWpm = 100..115`).
  2. `composeApp/src/commonMain/composeResources/files/seed_campaign_content.json`:
     - Uploaded to Firestore by `tools/content_pipeline/upload_content.py` and tested directly by `tools/tests/test_pipelines.py:54-100`.
     - Currently has `course_sv_1..3` at `version = 5` (`:6-26`), 40 `SWEDISH` level entries (`title = "Bana <order>: <storyTitle>"`), and 40 `READING` task entries (`textContent = <storyText>`, with **no** `rewardItemId` field).
     - Also carries 27 legacy `dictionary` entries (`:63-64` of `test_pipelines.py` asserts `"riddarvagn"` -> `"rid-dar-vagn"` in `bundle["dictionary"]`; keep `bundle["dictionary"]` intact).
- **Lexicon (`tools/content_pipeline/lexicon/lexicon.json`)**:
  - Currently `version = 4` (`1,578` entries).
  - `tools/content_pipeline/upload_content.py:97-143` (`validate_lexicon`) enforces that **every** whitespace-split token across all `tasks[].textContent` in `seed_campaign_content.json` (normalized via `normalize_word`, mirroring `ForcedAlignmentEngine.normalizeForAlignment`) exists in `lexicon.json` with non-blank `wordNormalized`, `displayWord`, `syllables`, `explanationSv` (must **not** start with `"I sagan dyker ordet"`), `exampleSentenceSv`, and `languageIso` (`"sv-SE"` or `"en-US"`), with no duplicate keys.
- **STT & existing test invariants that MUST be preserved**:
  - `BalanceConfig.TUTORIAL_STORY_SV` (`composeApp/src/commonMain/kotlin/se/lixo/app/domain/model/BalanceConfig.kt:11-14`) is asserted word-for-word by `SttToleranceTest.kt:124-126, 206-208, 270-285`, `SttToleranceReadingTest.kt:264`, and `TutorialUnreadWordsTest.kt:129` (and unlocks the starter explorer hat right before Bana 1) — do **not** modify `TUTORIAL_STORY_SV`.
  - `LixoStrings.WORLD_SWEDISH_TITLE = "Sagoskogen"` (`LixoStrings.kt:57`) is asserted by `GeographyWorldMapTest.kt:92` — keep `"Sagoskogen"` unchanged.
  - `BalanceConfig.STT_WORD_ALIASES` (`BalanceConfig.kt:91-93`) currently only lists `"lixo"` aliases (asserted in `SttToleranceTest.kt:279-281`). Adding entries for `"billy"` and `"koko"` alongside `"lixo"` prevents Swedish STT (`sv-SE`) from flagging the new main characters' names as yellow words while keeping `STT_BIAS_MAX_STRINGS = 100` satisfied.
  - **`level_1` (`task_1`, Story 1) invariants required by instrumented tests**:
    1. `HeardWordPopupTest.kt:100-112, 152, 196, 237, 291`: word `0` must be `"Lixo"` (`normalizedText == "lixo"`) and word `1` must be `"är"` (`normalizedText == "är"`).
    2. `SttToleranceReadingTest.kt:169-200` (`swallowedShortWords_noPracticeList`): emits only tokens with `normalizedText.length > 2`. Because `STT_LOOKAHEAD_WINDOW_WORDS = 3`, `level_1` (and all 40 stories below) has **at most 2 consecutive `<= 2`-letter words** anywhere and ends with a `>= 3`-letter word, so swallowed short words are always silently credited with `0` false yellow flags.
    3. `ReadingLastWordFallbackTest.kt:234-237` + pending `073`: `level_1` has unique middle words of `> 3` letters and **exact word count = `33`** (`ceil(33 * 60 / 40) == 50s`).
  - **Pipeline difficulty test (`tools/tests/test_pipelines.py:79-100`)**:
    - Asserts `40` unique Swedish stories and strictly increasing average words per sentence: `avg_words_per_sentence("course_sv_1") < avg_words_per_sentence("course_sv_2") < avg_words_per_sentence("course_sv_3")` (the 40 stories below measure `7.55 < 13.78 < 18.89`).
  - **Token hygiene**: Every story uses spelled-out Swedish numbers (no digits), standard `”...”` quotes, no standalone dash punctuation tokens, and SAOL-compliant compound spelling (e.g. `grottunneln` with two `t`s).

## Steps

### 1. Add STT name aliases for `"billy"` and `"koko"` in `BalanceConfig.kt`
In `composeApp/src/commonMain/kotlin/se/lixo/app/domain/model/BalanceConfig.kt` (`:91-93`), keep the existing `"lixo"` list intact and add `"billy"` and `"koko"`:
```kotlin
    val STT_WORD_ALIASES: Map<String, List<String>> = mapOf(
        "lixo" to listOf("lixå", "lisso", "liksso", "lixxo", "licko", "lix", "lissa", "lixa", "liso", "leckso"),
        "billy" to listOf("billi", "billie", "bily", "bille", "villig", "billig"),
        "koko" to listOf("coco", "kåko", "kocko", "kåkå", "coko")
    )
```

### 2. Update Swedish course titles and all 40 stories in `Repositories.kt`
1. In `composeApp/src/commonMain/kotlin/se/lixo/app/data/repository/Repositories.kt` (`seedInitialData`, `:427-429`), update the three Swedish `Course` titles (keeping `id`s and `version = 1` unchanged):
   - `"course_sv_1"` -> `"Svenska Sagor: Den Gömda Djungeln"`
   - `"course_sv_2"` -> `"Svenska Sagor: Djuphavet & Vulkanön"`
   - `"course_sv_3"` -> `"Svenska Sagor: Resan till Jordens Kärna"`
2. In `buildSeedCampaignLevelsAndTasks` (`Repositories.kt:1567-1608`), replace `swedishStories` with the **40 exact `(title, text)` pairs** below:

#### Del 1 — `course_sv_1`: Den Gömda Djungeln (Stories 1–14, `order = 1..33`, Grade 1)

1. **`level_1` (`order = 1`, `diff = 1`, 33 ord)** — `"Vid Djungelns Kant"` *(Fakta: Regnskogsklimat — varmt, fuktigt och regn nästan varje dag)*  
   `"Lixo är en nyfiken katt. Billy är hans glada hund. Framför dem står en grön djungel. Här är luften varm och blöt. Det regnar nästan varje dag. Nu går vännerna in bland träden!"`

2. **`level_3` (`order = 3`, `diff = 1`, 38 ord)** — `"Jordens Gröna Lungor"` *(Fakta: Fotosyntes — gröna blad skapar syre av solljus och vatten)*  
   `"Träden i djungeln är jättehöga. Deras gröna blad fångar solens ljus. Av ljus och vatten gör bladen nytt syre. Alla djur på jorden behöver syre för att andas. Billy drar ett djupt andetag. ”Vilken frisk luft!” säger Lixo."`

3. **`level_7` (`order = 7`, `diff = 1`, 38 ord)** — `"Taket av Löv"` *(Fakta: Regnskogens krontak fångar solljuset högt ovanför marken)*  
   `"Lixo och Billy går längre in på stigen. Högst upp bildar grenarna ett tätt tak av löv. Nästan allt solljus stannar där uppe i toppen. Nere på marken är det svalt och skuggigt. Plötsligt slutar den smala stigen!"`

4. **`level_9` (`order = 9`, `diff = 1`, 37 ord)** — `"Ut på Okänd Mark"` *(Fakta: Ekvatorn — jordens varma mittlinje utan vinter och snö)*  
   `"Framför vännerna finns inga fotspår alls. Ingen människa har gått här förut! Djungeln ligger nära jordens mittlinje, ekvatorn. Därför blir det aldrig vinter eller snö här. Lixo viker undan ett stort ormbunksblad. Bakom bladet lyser något blått."`

5. **`level_11` (`order = 11`, `diff = 1`, 40 ord)** — `"Den Lysande Blomman"` *(Fakta: Pollinering — nattfjärilar sprider blommornas frömjöl)*  
   `"På en mossig stam växer en okänd blå blomma. Den lyser svagt i skuggan och doftar sött som honung. En stor nattfjäril landar mjukt på kronbladen. Fjärilen bär vidare blommans frömjöl till nästa växt. Billy tittar storögt utan att skälla."`

6. **`level_13` (`order = 13`, `diff = 1`, 41 ord)** — `"Bladet som Går"` *(Fakta: Kamouflage i djurriket)*  
   `"Billy nosar på ett grönt löv på en gren. Plötsligt reser sig lövet på sex smala ben och går iväg! ”Det är en vandrande insekt!” viskar Lixo glatt. Att likna ett blad kallas kamouflage. Då syns insekten inte för hungriga fåglar."`

7. **`level_17` (`order = 17`, `diff = 1`, 41 ord)** — `"Grodans Starka Färger"` *(Fakta: Varningsfärger hos pilgiftsgrodor)*  
   `"Vid en våt rot sitter en pytteliten gul och svart groda. Den gömmer sig inte alls. ”Nosar vi på den?” frågar Billy. ”Nej, stopp!” säger Lixo snabbt. I naturen betyder starka färger ofta varning. Grodans hud har gift som skyddar den."`

8. **`level_19` (`order = 19`, `diff = 2`, 46 ord)** — `"Jätteträdets Rötter"` *(Fakta: Stödrötter i regnskogens tunna jordlager)*  
   `"De vandrar ännu djupare in i den vilda regnskogen. Här står ett uråldrigt träd med rötter höga som väggar ovanpå marken. I djungeln ligger näringen ytligt i jorden. Därför breder jätteträden ut breda stödrötter för att inte välta i stormen. Mellan två rötter hörs brusande vatten."`

9. **`level_21` (`order = 21`, `diff = 2`, 46 ord)** — `"Vattnets Kretslopp"` *(Fakta: Vattnets kretslopp och jordens dragningskraft)*  
   `"Varm ånga stiger från bladen upp mot himlen och bildar nya regnmoln. Det kallas vattnets kretslopp. En klar bäck porlar fram mellan rötterna. Jordens dragningskraft drar alltid vattnet nedåt mot lägre mark och ut mot havet. ”Vi följer bäcken!” föreslår Billy och viftar på svansen."`

10. **`level_23` (`order = 23`, `diff = 2`, 46 ord)** — `"Ravinens Eko"` *(Fakta: Ljudvågor och eko mot hårda bergväggar)*  
    `"Bäcken leder dem in mot en djup ravin med branta klippor. Billy skäller glatt, och genast svarar klippan: ”Voff, voff!” Billy backar förvånat. Lixo skrattar mjukt och förklarar att ljud färdas som osynliga vågor i luften. När ljudvågorna studsar tillbaka mot berget hör vi ett eko."`

11. **`level_27` (`order = 27`, `diff = 2`, 46 ord)** — `"Snäckor i Berget"` *(Fakta: Fossil visar att gammal havsbotten har lyfts upp till berg)*  
    `"Lixo lyser med sin ficklampa mot den våta klippväggen i ravinen. Mitt i den hårda stenen sitter vita avtryck av urgamla snäckor! Det är fossil som är miljontals år gamla. ”Hur kom havssnäckor hit?” undrar Billy. ”Marken här var en gång havets botten”, viskar Lixo häpet."`

12. **`level_29` (`order = 29`, `diff = 2`, 46 ord)** — `"Bakom Vattenfallet"` *(Fakta: Erosion — hur rinnande vatten gröper ur kalkstensgrottor)*  
    `"Längst in i ravinen kastar sig bäcken utför ett glittrande vattenfall. Lixo ser en mörk öppning bakom den fallande vattenridån. I tusentals år har vattnet nött bort den mjuka kalkstenen och skapat en hemlig grotta. Med blöta pälsar smyger Lixo och Billy modigt in bakom vattenfallet."`

13. **`level_31` (`order = 31`, `diff = 2`, 46 ord)** — `"Den Gömda Lagunen"` *(Fakta: Saltvatten och underjordiska förbindelser med världshavet — de hittar ubåten!)*  
    `"Inne i grottan öppnar sig en enorm, turkosblå lagun som ingen annan har upptäckt. Billy smakar på en vattendroppe och grimaserar. ”Det smakar salt!” utbrister han. En bred undervattensport leder härifrån rakt ut till världshavet. Mitt i lagunen guppar en rund, knallgul ubåt av blank metall!"`

14. **`level_33` (`order = 33`, `diff = 2`, 47 ord)** — `"Ubåten Startar"` *(Fakta: Hur vattenkraft laddar batterier och hur speglar i ett periskop vinklar ljuset)*  
    `"Lixo och Billy klättrar in genom luckan på den gamla forskningsubåten. På väggen hänger kartor över djuphavet, och batterierna laddas av vattenfallets ström! Lixo kikar i periskopet, där två speglar vinklar ljuset så man ser över ytan. De stänger luckan, startar propellern och dyker ut mot havet!"`

#### Del 2 — `course_sv_2`: Djuphavet & Vulkanön (Stories 15–27, `order = 37..67`, Grade 2)

15. **`level_37` (`order = 37`, `diff = 3`, 62 ord)** — `"Ut i den Blå Världen"` *(Fakta: Över sjuttio procent av jordens yta täcks av världshaven)*  
    `"Den gula ubåten gled ut ur grottunneln och in i ett solbelyst, kristallklart hav. Genom det runda fönstret såg vännerna stim av silverglänsande fiskar. Vid ratten satt en liten jordglob. Lixo läste högt att över sjuttio procent av jordens yta täcks av vatten. ”Från rymden ser jorden ut som en blå glaskula”, sa Lixo medan Billy viftade glatt på svansen."`

16. **`level_39` (`order = 39`, `diff = 3`, 60 ord)** — `"Korallrevets Städer"` *(Fakta: Koraller är kolonier av tusentals små djur som bygger kalkskelett)*  
    `"Strax under ytan bredde ett färgsprakande korallrev ut sig i rött, gult och lila. En havssköldpadda paddlade lugnt förbi fönstret, och små clownfiskar gömde sig bland mjuka anemoner. ”Vilka vackra stenblommor!” utbrast Billy förtjust. Lixo läste på ubåtens skärm att koraller varken är stenar eller växter. De består av tusentals små djur som bygger sina kalkskelett tillsammans som en storstad."`

17. **`level_41` (`order = 41`, `diff = 3`, 59 ord)** — `"In i Skymningszonen"` *(Fakta: Solljus absorberas i djupet och vattnets tyngd skapar högt vattentryck)*  
    `"Lixo styrde ubåten längre nedåt, förbi tvåhundra meters djup. Vattnet utanför fönstret skiftade från turkost till mörkblått, eftersom vattnet suger upp solens ljusstrålar. Här nere i skymningszonen kunde inga växter eller alger leva längre. Samtidigt knäppte det svagt i ubåtens tjocka stålväggar. Ju djupare de dök, desto mer vatten vilade ovanför dem och skapade ett väldigt tryck från alla håll."`

18. **`level_43` (`order = 43`, `diff = 3`, 60 ord)** — `"Sången i Djupet"` *(Fakta: Ljud färdas mer än fyra gånger snabbare i vatten än i luft; ekolod hos valar och ubåtar)*  
    `"Plötsligt fylldes kabinen av djupa, sjungande toner som fick nosen att kittla på Billy. Utanför gled en enorm kaskelot förbi i halvmörkret! I vatten färdas ljud mer än fyra gånger snabbare än i luften på land. Både valar och ubåtens ekolod skickar ut snabba ljudklick genom mörkret. När ljudet studsar mot klippor kan man höra var alla hinder finns."`

19. **`level_47` (`order = 47`, `diff = 3`, 60 ord)** — `"Levande Ljus i Mörkret"` *(Fakta: Bioluminiscens hos maneter och djuphavsfiskar)*  
    `"Vid tusen meters djup var havet kolsvart som natten. När Lixo släckte ubåtens strålkastare hände något alldeles magiskt utanför rutan. Runt omkring dem tändes svävande maneter och små lyktfiskar i grönt och blått! Många djur på stora djup tillverkar sitt eget kalla ljus genom bioluminiscens. Vissa lockar till sig mat med en lysande antenn, medan andra skrämmer bort rovfiskar."`

20. **`level_49` (`order = 49`, `diff = 3`, 59 ord)** — `"Skorstenar på Havets Botten"` *(Fakta: Hydrotermiska källor på havsbottnen värms av jordens inre)*  
    `"Äntligen nådde de havets botten, där svarta klippformationer reste sig som höga skorstenar. Ur dem bolmade mörka moln av glödhett vatten som värmts upp djupt inuti jorden! Trots det iskalla mörkret levde vita krabbor och långa rörmaskar runt de varma källorna. Plötsligt tystnade en av källorna helt. Ett dovt skalv skakade havsbottnen så att en vass sten träffade ubåten!"`

21. **`level_51` (`order = 51`, `diff = 3`, 60 ord)** — `"Ubåten Läcker!"` *(Fakta: Flytkraft och hur ballasttankar med tryckluft får en ubåt att stiga)*  
    `"En smal spricka slog upp vid ubåtens golvlucka, och kallt havsvatten började spruta in! Varningslampan blinkade rött medan Billy försökte hålla tassen för läckan. ”Vi måste upp till ytan genast!” ropade Lixo och drog i nödspaken. Stark tryckluft pressade ut det tunga vattnet ur ubåtens ballasttankar. Då blev ubåten lättare än vattnet runt omkring och sköt uppåt som en kork."`

22. **`level_53` (`order = 53`, `diff = 4`, 70 ord)** — `"Strandade på den Mystiska Ön"` *(Fakta: Vulkanöar bildas av undervattensvulkaner och får svart sand av basalt)*  
    `"Med ett väldigt plask bröt den läckande ubåten genom vågorna och gled upp på en strand av kolsvart sand! Vännerna rullade ut i solskenet, blöta men oskadda, och såg sig förundrat omkring. Mitt ur det öde havet reste sig en dimhöljd ö som inte fanns med på kartan. Lixo kände på den svarta sanden av stelnad basalt. Hela ön hade fötts ur en gammal vulkan på havets botten."`

23. **`level_57` (`order = 57`, `diff = 4`, 69 ord)** — `"Den Nyfikna Apan Koko"` *(Fakta: Kompassen styrs av jordens magnetfält — mötet med apan Koko)*  
    `"Lixo tog fram sin kompass för att se var de hade landat, men nålen snurrade bara runt som en visp! Normalt pekar en kompass alltid mot norr tack vare jordens osynliga magnetfält. Då prasslade det uppe i en kokospalm, och en pigg liten apa svingade sig ner i sin svans. ”Hej, jag heter Koko!” kvittrade hon glatt. ”Min kompass snurrar också, för något märkligt händer djupt nere i berget!”"`

24. **`level_59` (`order = 59`, `diff = 4`, 71 ord)** — `"Solurets Långa Skugga"` *(Fakta: Jordens rotation runt sin axel på tjugofyra timmar skapar dag och natt)*  
    `"Koko vinkade ivrigt med dem uppför en stenig stig till tolv urgamla stenpelare i en cirkel. ”Titta på skuggan från mittstenen”, sa Koko allvarligt. ”Den brukade följa markeringarna exakt under dagen, men nu släpar skuggan efter!” Lixo flämtade när han förstod vad det betydde. Solen står stilla, och vi får dag och natt därför att jorden snurrar ett varv på tjugofyra timmar. Höll jordens rotation på att sakta in?"`

25. **`level_61` (`order = 61`, `diff = 4`, 70 ord)** — `"Gejsern som Tappade Kraften"` *(Fakta: Gejsrar drivs av grundvatten som hettas upp av jordens inre värme)*  
    `"Längre upp på sluttningen visade Koko en rund klippbassäng där varma gejsrar brukade spruta högt mot himlen. Gejsrar uppstår när vatten under marken hettas upp av jordens inre värme tills ångan trycker upp vattnet som en fontän. Men nu bubblade vattnet bara svagt och ljummet i bassängen. ”Först den kalla källan på havsbottnen, sedan kompassen och nu gejsern”, sa Billy fundersamt. ”Värmen inuti jorden håller på att försvinna!”"`

26. **`level_63` (`order = 63`, `diff = 4`, 73 ord)** — `"Vulkanens Kalla Andetag"` *(Fakta: Skillnaden mellan magma under jordskorpan och lava ovanpå marken)*  
    `"De tre vännerna klättrade hela vägen upp till kanten av öns mäktiga vulkan, högt ovanför molnen. En vulkan är en öppning i jordskorpan där smält sten brukar tränga upp. Under marken kallas den heta stenen magma, och ovanpå marken kallas den lava. Men ur den här kratern steg ingen rök alls, utan sval vind sögs nedåt i djupet. I kraterväggen pekade Koko mot en slät tunnel av stelnad lava."`

27. **`level_67` (`order = 67`, `diff = 4`, 70 ord)** — `"Hemligheten i Lavaröret"` *(Fakta: Hur lavarör bildas när ytan på en lavaström stelnar medan lavan inuti rinner bort)*  
    `"Med ficklamporna tända smög Lixo, Billy och Koko in i det breda lavaröret under kratern. Tunneln hade bildats för tusentals år sedan när ytan på en lavaström stelnade medan den flytande lavan inuti rann bort. Längst in glittrade en rund sal där en klotformad kristallkapsel vilade på magnetiska skenor. På en koppartavla stod det att kapseln byggts av forntida väktare för att färdas ända ner till jordens mitt!"`

#### Del 3 — `course_sv_3`: Resan till Jordens Kärna (Stories 28–40, `order = 69..99`, Grade 3)

28. **`level_69` (`order = 69`, `diff = 5`, 75 ord)** — `"Genom den Tunna Jordskorpan"` *(Fakta: Jordens fyra lager och hur tunn jordskorpan är i jämförelse med hela klotet)*  
    `"Så snart Koko drog i startspaken slöt sig kristallkapselns kupol ljudlöst, och de sjönk mjukt nedåt genom schaktet under vulkanen. På en lysande väggkarta syntes hela jordklotet i genomskärning, så att vännerna kunde följa sin färd genom jordens fyra lager. Först reste de genom jordskorpan, det hårda men tunna yttersta skalet där alla berg, skogar och världshav vilar. ”Jämfört med hela jorden är jordskorpan inte tjockare än skalet på ett äpple!” läste Lixo förbluffat."`

29. **`level_71` (`order = 71`, `diff = 5`, 73 ord)** — `"Jordens Vandrande Plattor"` *(Fakta: Tektoniska plattor som rör sig långsamt och skapar bergskedjor och jordbävningar)*  
    `"Nere vid slutet av jordskorpan darrade kristallkapseln till när skenorna passerade en väldig spricka mellan två enorma bergsblock. Väggkartan visade att jordskorpan inte är ett enda helt skal, utan ligger sprucken som ett stort pussel av tektoniska plattor. Plattorna glider sakta runt ovanpå jordens heta inre i samma lugna takt som våra fingernaglar växer. När två plattor krockar eller skaver mot varandra darrar marken i jordbävningar, och höga bergskedjor veckas sakta uppåt."`

30. **`level_73` (`order = 73`, `diff = 5`, 72 ord)** — `"Mantelns Glödande Hav"` *(Fakta: Manteln — jordens tjockaste lager där glödhet sten rör sig långsamt i varma strömmar)*  
    `"Plötsligt fylldes kupolen av ett varmt, orangefärgat sken när kristallkapseln lämnade jordskorpan och dök in i manteln, jordens allra tjockaste lager. Här nere var det över tusen grader varmt, men tack vare kapselns diamantsköld höll sig kabinen behagligt sval. Utanför fönstret rörde sig den heta stenen långsamt som seg kola i väldiga strömmar som bar värme underifrån. Billy tryckte nosen mot glaset och märkte genast att strömmarna rörde sig oroväckande trögt."`

31. **`level_77` (`order = 77`, `diff = 5`, 75 ord)** — `"Diamanternas Kammare"` *(Fakta: Diamanter bildas i manteln när kol pressas ihop under enormt tryck och hetta)*  
    `"Halvvägs genom den nästan tretusen kilometer djupa manteln passerade kristallkapseln en gnistrande bergvägg full av klara stenar som bröt ljuset i regnbågens färger. Koko hoppade jämfota av förtjusning när skärmen visade att kristallerna var äkta diamanter som bildats under miljontals år. Så djupt under marken blir både trycket och hettan ofattbart starka. Då pressas vanligt kol, samma ämne som sitter i en vanlig blyertspenna, samman tills det förvandlas till jordens hårdaste ädelsten."`

32. **`level_79` (`order = 79`, `diff = 5`, 73 ord)** — `"Det Flytande Järnhavet"` *(Fakta: Yttre kärnan av flytande järn och nickel skapar jordens magnetfält som skyddar atmosfären)*  
    `"Efter en hisnande färd nådde vännerna gränsen till jordens yttre kärna, där stenen tog slut och ett gigantiskt hav av flytande järn och nickel tog vid. När detta glödande metallhav virvlar runt fungerar det som en enorm generator som skapar jordens osynliga magnetfält. Utan den magnetiska skölden skulle farlig strålning från solen slita bort atmosfären och luften vi andas! Men nu låg stora delar av järnhavet nästan stilla under mörka, kallnande skuggor."`

33. **`level_81` (`order = 81`, `diff = 5`, 75 ord)** — `"Jordens Slocknande Hjärta"` *(Fakta: Den fasta inre kärnan av järn är över femtusen grader varm — upptäckten att kärnan håller på att slockna)*  
    `"Skenorna ledde fram till en uråldrig brygga precis framför jordens innersta mitt, där den inre kärnan svävade som ett väldigt klot av fast järn. Trots att hettan där inne normalt överstiger femtusen grader, lika varmt som på solens yta, pressar tyngden från hela planeten ihop järnet så att det inte kan smälta. Nu flämtade kärnan svagt som en falnande lägereld, och vännerna insåg att om den slocknade helt skulle jorden sluta rotera!"`

34. **`level_83` (`order = 83`, `diff = 5`, 71 ord)** — `"Om Jorden Stannar"` *(Fakta: Vad jordens rotation betyder för klimatet — evig stekhet dag på ena sidan och evig frysande natt på andra)*  
    `"Framme vid bryggans kontrollbord läste Lixo högt ur väktarnas loggbok medan Billy och Koko lyssnade med spetsade öron och bultande hjärtan. Om kärnan slocknade och jorden slutade snurra skulle den ena halvan av klotet bada i evig, brännande dag medan den andra halvan frös till is i evig natt. Samtidigt visade kartskärmen orsaken till krisen: tre enorma proppar av avsvalnad slaggsten hade täppt igen strömportarna runt kärnan och kvävt dess livsviktiga glöd."`

35. **`level_87` (`order = 87`, `diff = 6`, 77 ord)** — `"Tre Vänner, Tre Kunskaper"` *(Fakta: Hävstång/tryck, ljudresonans och magnetiska poler — vännerna använder allt de lärt sig)*  
    `"Ingen ensam äventyrare kunde öppna alla tre strömportarna samtidigt, men tillsammans hade vännerna precis de kunskaper från resan som krävdes! Första porten styrdes av tryck och hävstänger som de hade använt i ubåten, och andra porten krävde rätt ljudton för att skaka loss stenen med resonans, precis som ekot i ravinen. Tredje porten låstes upp med magneter där nordpol och sydpol dras mot varandra. ”Billy tar spaken, Koko sköter magnetringarna och jag styr ekotonen!” ropade Lixo."`

36. **`level_89` (`order = 89`, `diff = 6`, 73 ord)** — `"Kampen vid Strömportarna"` *(Fakta: Magnetisk attraktion mellan nordpol och sydpol samt resonansvibrationer i praktiken)*  
    `"Medan kärnans sista glöd krympte till en svag röd strimma pressade sig Billy med alla krafter mot den tunga hävstången tills första porten gled upp med ett dån. Högt uppe i ställningen svingade sig Koko blixtsnabbt i svansen mellan kopparringarna och vände magnetblocken så att nordpol mötte sydpol och drog undan nästa hinder. Samtidigt sjöng Lixo in en klar, stadig ton i ljudtratten tills den tredje stenproppen vibrerade i takt och sprack!"`

37. **`level_91` (`order = 91`, `diff = 6`, 78 ord)** — `"Gnistan som Väckte Planeten"` *(Fakta: Elektrisk urladdning/blixt omvandlas till värme och ljus — jordens kärna tänds igen!)*  
    `"Genom de tre öppna portarna strömmade det flytande järnet åter fram mot jordens mitt, men kärnan behövde en sista kraftfull gnista för att tändas på nytt. Mitt på kontrollbordet lyste en inskription som bara öppnade gnistkammaren när orden lästes högt och tydligt: ”Skog, hav och glödande kärna hör samman.” Lixo läste meningen med klar röst medan Koko och Billy tryckte ner startknappen tillsammans, och en bländande blixt av ren energi fick kärnan att flamma upp som en sol!"`

38. **`level_93` (`order = 93`, `diff = 6`, 77 ord)** — `"Färden Upp genom Vulkanen"` *(Fakta: Konvektion — varm luft och varmt vatten utvidgar sig och stiger uppåt)*  
    `"Ett mäktigt, tryggt mullrande spred sig genom hela planeten när det flytande järnhavet åter började virvla och jordens rotation fick tillbaka sin jämna takt! Eftersom varm luft och varmt vatten utvidgar sig och stiger uppåt genom konvektion fylldes sidokanalen genast av en väldig uppström. Vännerna rusade in i kristallkapseln i sista stund, och på en mjuk kudde av ånga sköts de upp genom manteln och jordskorpan tills kapseln bröt havsytan i glittrande solsken vid vulkanön!"`

39. **`level_97` (`order = 97`, `diff = 6`, 80 ord)** — `"Norrsken över det Stora Havet"` *(Fakta: Norrsken uppstår när jordens magnetfält fångar laddade partiklar från solen)*  
    `"Inne på vulkanöns strand snurrade inte Lixos kompass längre, utan pekade stadigt mot norr igen, och skuggan vid stenpelarna vandrade åter i rätt takt. Med seg kåda från träden och tät vulkanlera hjälpte Koko till att laga sprickan i den gula ubåten, innan hon glatt packade en korg bananer för att följa med sina nya vänner hem. När de styrde ut över kvällshavet dansade ett grönt sken på stjärnhimlen, ett vackert bevis på att jordens magnetfält var räddat."`

40. **`level_99` (`order = 99`, `diff = 6`, 80 ord)** — `"Jordens Tre Väktare"` *(Fakta: Jordens kretslopp — hur biosfär, världshav, atmosfär och jordens inre hänger ihop)*  
    `"Genom den gömda lagunen och ut bakom vattenfallet återvände Lixo, Billy och Koko till djungelns bryn lagom till en gyllene soluppgång. Uppe i sin trädkoja bredde de ut en stor handritad karta över hela äventyret, från regnskogens syrerika lövtak och djuphavets lysande djur till vulkanöns lavarör och jordens glödheta kärna. De hade förstått hur allt på vår planet hänger ihop i ett enda levande kretslopp, och medan jorden snurrade vidare mot en ny klar dag planerade de redan nästa resa."`

### 3. Synchronize `composeApp/src/commonMain/composeResources/files/seed_campaign_content.json`
Update `seed_campaign_content.json` cleanly via a Python script (preserving JSON formatting and leaving all math/English levels, tasks, `wardrobeItems`, `dictionary`, and `achievements` untouched):
1. In `courses`:
   - `course_sv_1`: `"title": "Svenska Sagor: Den Gömda Djungeln"`, `"version": 6`, `"updatedAt": 1795680000000`
   - `course_sv_2`: `"title": "Svenska Sagor: Djuphavet & Vulkanön"`, `"version": 6`, `"updatedAt": 1795680000000`
   - `course_sv_3`: `"title": "Svenska Sagor: Resan till Jordens Kärna"`, `"version": 6`, `"updatedAt": 1795680000000`
2. In `levels`: for each of the 40 `subject == "SWEDISH"` levels (sorted by `order`), set `"title"` to `"Bana <order>: <storyTitle>"`, matching `LixoRepository.buildSeedCampaignLevelsAndTasks` byte-for-byte.
3. In `tasks`: for each corresponding `task_<order>`, set `"textContent"` to the exact `<storyText>` above, and verify `"rewardItemId"` is absent on every task.

### 4. Expand `tools/content_pipeline/lexicon/lexicon.json` (`version` 4 → 5)
1. Bump `"version"` in `tools/content_pipeline/lexicon/lexicon.json` from `4` to `5`.
2. Keep **all** existing `1,578` entries intact (never remove existing words).
3. Collect every normalized word (`upload_content.normalize_word`) across all tasks in `seed_campaign_content.json` that is not yet in `lexicon.json` (~`675` new Swedish words, including `"billy"`, `"koko"`, and the new Earth/ocean/jungle vocabulary such as `ekvatorn`, `kamouflage`, `kretslopp`, `fossil`, `periskop`, `korallrev`, `skymningszonen`, `kaskelot`, `ekolod`, `bioluminiscens`, `ballasttankar`, `basalt`, `magnetfält`, `rotation`, `gejsrar`, `magma`, `lavaröret`, `jordskorpan`, `tektoniska`, `manteln`, `diamanter`, `konvektion`, etc.).
4. Author accurate, child-friendly Swedish `DictionaryEntry` objects for each missing word:
   - `"wordNormalized"`: exact `normalize_word(w)`
   - `"displayWord"`: lowercase common word, or capitalized proper noun (`"Billy"`, `"Koko"`)
   - `"syllables"`: natural Swedish hyphenated syllables (e.g. `"ek-va-torn"`, `"ka-mou-fla-ge"`, `"krets-lopp"`, `"pe-ri-skop"`, `"ko-rall-rev"`, `"bi-o-lu-mi-ni-scens"`, `"bal-last-tan-kar"`, `"mag-net-fält"`, `"jord-skor-pan"`, `"tek-to-nis-ka"`, `"kon-vek-tion"`, `"Bil-ly"`, `"Ko-ko"`, and single-syllable words without hyphens)
   - `"explanationSv"`: clear, concrete, kid-friendly Swedish definition (including accurate science facts for Earth/nature terms; never starting with `"I sagan dyker ordet"`)
   - `"exampleSentenceSv"`: natural Swedish example sentence demonstrating the word in context
   - `"languageIso"`: `"sv-SE"`
5. Sort `entries` alphabetically by `wordNormalized` and run `python3 tools/content_pipeline/upload_content.py --validate-only` until it prints `0` errors and `0 missing`.

## Tests / verification

- **Python pipeline & lexicon validation**:
  - `python3 tools/content_pipeline/upload_content.py --validate-only` -> `[OK] Lexicon v5: ... entries cover all ... story words (0 missing)`.
  - `python3 -m unittest tools/tests/test_pipelines.py` -> verifies 160 bundled levels/tasks, 40 unique Swedish stories, `avg_words_per_sentence` (`course_sv_1 < course_sv_2 < course_sv_3`), and no `rewardItemId` in `seed_campaign_content.json`.
- **Host unit tests (`composeApp/src/androidHostTest`)**:
  - In `LixoEnginesTest.kt`, add `seededSwedishStories_matchBundledJsonAndFollowLixoBillyKokoExpedition`:
    1. Loads `seed_campaign_content.json` and compares all 40 seeded `Subject.SWEDISH` levels (`title`) and tasks (`textContent`) from `LixoRepository.buildSeedCampaignLevelsAndTasks` against `seed_campaign_content.json` to ensure Kotlin and JSON cannot drift.
    2. Asserts all 40 Swedish stories are unique, non-blank, contain no digit tokens or empty normalized tokens, end on a `>= 3`-letter word, and have at most 2 consecutive `<= 2`-letter words.
    3. Asserts the narrative arc milestones across `course_sv_1` (`Lixo`, `Billy`, `djungel`, `ubåt`), `course_sv_2` (`korallrev`, `bioluminiscens`, `läckan`/`ballasttankar`, `Koko`, `vulkan`), and `course_sv_3` (`jordskorpan`, `manteln`, `kärnan`, `rotera`/`rotation`, `kretslopp`).
    4. Asserts `level_1` has `33` words starting with `"Lixo"` and `"är"`.
  - In `SttToleranceTest.kt`, add `alias_matchesBillyAndKoko` verifying `BalanceConfig.STT_WORD_ALIASES` matches common STT transcriptions (`"billi"`, `"billie"`, `"coco"`, `"kåko"`) without flagging `"Billy"` or `"Koko"` yellow.
  - Run `./gradlew :composeApp:testAndroidHostTest` (incl. `CourseBonusTest` for `bonus_course_sv_1..3`) and `./gradlew :composeApp:compileKotlinIosSimulatorArm64`.
- **Instrumented UI tests on `emulator-5554` (Pixel 10)**:
  - Add or extend a verification test in `androidApp/src/androidTest/kotlin/se/lixo/app/verify/` (plus run existing reading tests `HeardWordPopupTest`, `SttToleranceReadingTest`, `ReadingLastWordFallbackTest`, `ManualReadingDelayTest`) rendering `ReadingActivityScreen` on `level_1` (`"Bana 1: Vid Djungelns Kant"`), asserting `"Billy"` and `"djungel"` appear on screen, and capturing a screenshot.
  - Run:
    `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.HeardWordPopupTest,se.lixo.app.verify.SttToleranceReadingTest,se.lixo.app.verify.ReadingLastWordFallbackTest,se.lixo.app.verify.ManualReadingDelayTest`

## Open questions

None.
