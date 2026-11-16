package se.lixo.app.domain.content

import se.lixo.app.domain.model.EnglishGlosaItem
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType

/**
 * Curriculum specification for the 20 English vocabulary levels ("Engelska Glosresan"),
 * occupying orders 5, 10, 15, ..., 100.
 *
 * Each level introduces 5 themed, age-appropriate English words (100 unique words total)
 * progressing across 6 difficulty tiers from everyday pets/colors/animals to fantasy,
 * actions, opposites, and storytelling vocabulary. Having 5 items per level also ensures
 * [EnglishChoices.build] always has 4 distinct same-lesson choices per question without
 * repeating words across levels.
 */
object EnglishCurriculum {

    data class EnglishLevelSpec(
        val order: Int,
        val titleSv: String,
        val biomeSv: String,
        val difficulty: Int,
        val timeRequirementSeconds: Int,
        val textContent: String,
        val items: List<EnglishGlosaItem>
    )

    private fun item(
        order: Int,
        index: Int,
        en: String,
        sv: String,
        sentenceEn: String,
        sentenceSv: String
    ) = EnglishGlosaItem(
        id = "en_${order}_$index",
        englishWord = en,
        swedishTranslation = sv,
        simpleSentenceEn = sentenceEn,
        simpleSentenceSv = sentenceSv
    )

    val LEVELS: List<EnglishLevelSpec> = listOf(
        // Biome 1: Viskande Skogen (Difficulty 1-2)
        EnglishLevelSpec(
            order = 5,
            titleSv = "Mina husdjur",
            biomeSv = "Viskande Skogen",
            difficulty = 1,
            timeRequirementSeconds = 55,
            textContent = "The cat and the dog play in the woods. They see a bright star in the sky.",
            items = listOf(
                item(5, 1, "hat", "hatt", "The cat has a blue hat.", "Katten har en blå hatt."),
                item(5, 2, "star", "stjärna", "I see a bright star.", "Jag ser en klar stjärna."),
                item(5, 3, "cat", "katt", "The cat likes warm milk.", "Katten gillar varm mjölk."),
                item(5, 4, "dog", "hund", "The dog runs in the park.", "Hunden springer i parken."),
                item(5, 5, "rabbit", "kanin", "The rabbit has soft ears.", "Kaninen har mjuka öron.")
            )
        ),
        EnglishLevelSpec(
            order = 10,
            titleSv = "Färger",
            biomeSv = "Viskande Skogen",
            difficulty = 1,
            timeRequirementSeconds = 55,
            textContent = "The yellow sun shines on the green grass. Lixo looks at the clear blue sky.",
            items = listOf(
                item(10, 1, "red", "röd", "I have a red apple.", "Jag har ett rött äpple."),
                item(10, 2, "blue", "blå", "The sky is blue today.", "Himlen är blå idag."),
                item(10, 3, "green", "grön", "The grass is soft and green.", "Gräset är mjukt och grönt."),
                item(10, 4, "yellow", "gul", "The sun is yellow and warm.", "Solen är gul och varm."),
                item(10, 5, "white", "vit", "A white rabbit sits in the snow.", "En vit kanin sitter i snön.")
            )
        ),
        EnglishLevelSpec(
            order = 15,
            titleSv = "I skogen",
            biomeSv = "Viskande Skogen",
            difficulty = 1,
            timeRequirementSeconds = 55,
            textContent = "A little bird sings in the tall tree. Below, a clever red fox walks quietly.",
            items = listOf(
                item(15, 1, "tree", "träd", "The bird sits in a tall tree.", "Fågeln sitter i ett högt träd."),
                item(15, 2, "bird", "fågel", "A small bird sings a song.", "En liten fågel sjunger en sång."),
                item(15, 3, "fox", "räv", "A red fox hides in the woods.", "En röd räv gömmer sig i skogen."),
                item(15, 4, "bear", "björn", "The big bear sleeps in winter.", "Den stora björnen sover på vintern."),
                item(15, 5, "frog", "groda", "A green frog jumps into the water.", "En grön groda hoppar i vattnet.")
            )
        ),
        EnglishLevelSpec(
            order = 20,
            titleSv = "Kläder för äventyr",
            biomeSv = "Viskande Skogen",
            difficulty = 2,
            timeRequirementSeconds = 55,
            textContent = "Lixo puts on a warm jacket and one shoe. Bo finds the lost sock under the bed.",
            items = listOf(
                item(20, 1, "shoe", "sko", "Bo lost his red shoe.", "Bo tappade sin röda sko."),
                item(20, 2, "jacket", "jacka", "Put on your warm jacket.", "Ta på dig din varma jacka."),
                item(20, 3, "sock", "strumpa", "The owl found a lost sock.", "Ugglan hittade en borttappad strumpa."),
                item(20, 4, "shirt", "tröja", "I have a green shirt.", "Jag har en grön tröja."),
                item(20, 5, "boot", "stövel", "Jump in the mud with your boot.", "Hoppa i leran med din stövel.")
            )
        ),

        // Biome 2: Sifferdalen (Difficulty 2-3)
        EnglishLevelSpec(
            order = 25,
            titleSv = "Räkna till fem",
            biomeSv = "Sifferdalen",
            difficulty = 2,
            timeRequirementSeconds = 55,
            textContent = "Lixo finds three shiny coins on the path. Bo counts to five and jumps for joy.",
            items = listOf(
                item(25, 1, "one", "ett", "I see one little mouse.", "Jag ser en liten mus."),
                item(25, 2, "two", "två", "Lixo has two white paws.", "Lixo har två vita tassar."),
                item(25, 3, "three", "tre", "There are three apples on the table.", "Det ligger tre äpplen på bordet."),
                item(25, 4, "four", "fyra", "A dog has four legs.", "En hund har fyra ben."),
                item(25, 5, "five", "fem", "I can count five shiny coins.", "Jag kan räkna fem blanka mynt.")
            )
        ),
        EnglishLevelSpec(
            order = 30,
            titleSv = "Frukt och bär",
            biomeSv = "Sifferdalen",
            difficulty = 2,
            timeRequirementSeconds = 55,
            textContent = "Lixo picks a red apple and a green pear. Bo looks for sweet blue berries.",
            items = listOf(
                item(30, 1, "apple", "äpple", "A sweet red apple fell down.", "Ett sött rött äpple föll ner."),
                item(30, 2, "banana", "banan", "The monkey eats a yellow banana.", "Apan äter en gul banan."),
                item(30, 3, "orange", "apelsin", "An orange is round and sweet.", "En apelsin är rund och söt."),
                item(30, 4, "berry", "bär", "We pick blue berries in the forest.", "Vi plockar blå bär i skogen."),
                item(30, 5, "pear", "päron", "The green pear tastes good.", "Det gröna päronet smakar gott.")
            )
        ),
        EnglishLevelSpec(
            order = 35,
            titleSv = "Matbordet",
            biomeSv = "Sifferdalen",
            difficulty = 3,
            timeRequirementSeconds = 65,
            textContent = "The baker gives Lixo fresh bread and cold milk. A tiny mouse nibbles on yellow cheese.",
            items = listOf(
                item(35, 1, "bread", "bröd", "The baker bakes fresh bread.", "Bagaren bakar färskt bröd."),
                item(35, 2, "milk", "mjölk", "Cats like to drink cold milk.", "Katter gillar att dricka kall mjölk."),
                item(35, 3, "water", "vatten", "Drink a glass of cold water.", "Drick ett glas kallt vatten."),
                item(35, 4, "cheese", "ost", "The little mouse likes yellow cheese.", "Den lilla musen gillar gul ost."),
                item(35, 5, "egg", "ägg", "We boil an egg for breakfast.", "Vi kokar ett ägg till frukost.")
            )
        ),
        EnglishLevelSpec(
            order = 40,
            titleSv = "Kroppen",
            biomeSv = "Sifferdalen",
            difficulty = 3,
            timeRequirementSeconds = 65,
            textContent = "Bo sneezes and touches his cold nose. Lixo waves a friendly hand to everyone.",
            items = listOf(
                item(40, 1, "head", "huvud", "Nod your head up and down.", "Nicka med huvudet upp och ner."),
                item(40, 2, "hand", "hand", "Wave hello with your hand.", "Vinka hej med din hand."),
                item(40, 3, "eye", "öga", "Close your eye and make a wish.", "Blunda med ögat och önska dig något."),
                item(40, 4, "nose", "näsa", "Bo has a cold black nose.", "Bo har en kall svart näsa."),
                item(40, 5, "mouth", "mun", "Open your mouth and smile.", "Öppna munnen och le.")
            )
        ),

        // Biome 3: Glosornas Hamn (Difficulty 3-4)
        EnglishLevelSpec(
            order = 45,
            titleSv = "I hamnen",
            biomeSv = "Glosornas Hamn",
            difficulty = 3,
            timeRequirementSeconds = 65,
            textContent = "A tall ship sails across the calm sea. Down on the shore, a little crab walks in the sand.",
            items = listOf(
                item(45, 1, "boat", "båt", "A small boat rocks on the water.", "En liten båt gungar på vattnet."),
                item(45, 2, "ship", "skepp", "The tall ship sails to distant lands.", "Det stora skeppet seglar till fjärran länder."),
                item(45, 3, "fish", "fisk", "A silver fish jumps in the sea.", "En silverfisk hoppar i havet."),
                item(45, 4, "sea", "hav", "The blue sea is calm and deep.", "Det blå havet är lugnt och djupt."),
                item(45, 5, "crab", "krabba", "A small crab hides in the sand.", "En liten krabba gömmer sig i sanden.")
            )
        ),
        EnglishLevelSpec(
            order = 50,
            titleSv = "Min familj",
            biomeSv = "Glosornas Hamn",
            difficulty = 3,
            timeRequirementSeconds = 65,
            textContent = "Lixo's mother bakes buns in the kitchen. Lixo and his best friend Bo listen to a story.",
            items = listOf(
                item(50, 1, "mother", "mamma", "My mother reads a fairy tale.", "Min mamma läser en saga."),
                item(50, 2, "father", "pappa", "My father builds a tree house.", "Min pappa bygger en trädkoja."),
                item(50, 3, "sister", "syster", "My sister plays with a red ball.", "Min syster leker med en röd boll."),
                item(50, 4, "brother", "bror", "My little brother can run fast.", "Min lillebror kan springa snabbt."),
                item(50, 5, "friend", "vän", "Bo is Lixo's best friend.", "Bo är Lixos bästa vän.")
            )
        ),
        EnglishLevelSpec(
            order = 55,
            titleSv = "Vardag i hemmet",
            biomeSv = "Glosornas Hamn",
            difficulty = 4,
            timeRequirementSeconds = 95,
            textContent = "Lixo sits on a wooden chair by the window. Outside, the puppy sleeps on the soft carpet under a warm blanket.",
            items = listOf(
                item(55, 1, "kitchen", "kök", "We eat breakfast in the kitchen.", "Vi äter frukost i köket."),
                item(55, 2, "window", "fönster", "Please close the window before it rains.", "Stäng gärna fönstret innan det regnar."),
                item(55, 3, "chair", "stol", "Sit down on the wooden chair.", "Sätt dig ner på trästolen."),
                item(55, 4, "blanket", "filt", "Pull the warm blanket over your shoulders.", "Dra den varma filten över axlarna."),
                item(55, 5, "pillow", "kudde", "My head rests on a soft pillow.", "Mitt huvud vilar på en mjuk kudde."),
                item(55, 6, "mirror", "spegel", "She looks in the mirror and brushes her hair.", "Hon tittar i spegeln och borstar håret."),
                item(55, 7, "towel", "handduk", "Dry your hands with a clean towel.", "Torka händerna med en ren handduk."),
                item(55, 8, "stairs", "trappa", "Walk carefully down the steep stairs.", "Gå försiktigt nerför den branta trappan."),
                item(55, 9, "carpet", "matta", "The puppy sleeps on the soft carpet.", "Valpen sover på den mjuka mattan."),
                item(55, 10, "curtain", "gardin", "Open the curtain to let the daylight in.", "Dra ifrån gardinen för att släppa in dagsljuset.")
            )
        ),
        EnglishLevelSpec(
            order = 60,
            titleSv = "Saker vi använder",
            biomeSv = "Glosornas Hamn",
            difficulty = 4,
            timeRequirementSeconds = 95,
            textContent = "Lixo packs his school bag and puts the house key in his pocket. On the table, a candle glows beside a plate.",
            items = listOf(
                item(60, 1, "bag", "väska", "Pack your school bag for tomorrow.", "Packa din skolväska inför imorgon."),
                item(60, 2, "pocket", "ficka", "I keep my house key in my pocket.", "Jag har min husnyckel i fickan."),
                item(60, 3, "umbrella", "paraply", "Bring an umbrella when the sky is grey.", "Ta med ett paraply när himlen är grå."),
                item(60, 4, "scissors", "sax", "Cut the wrapping paper with scissors.", "Klipp omslagspappret med en sax."),
                item(60, 5, "plate", "tallrik", "Put the sandwiches on a big plate.", "Lägg smörgåsarna på en stor tallrik."),
                item(60, 6, "spoon", "sked", "Stir the warm soup with a spoon.", "Rör om i den varma soppan med en sked."),
                item(60, 7, "bottle", "flaska", "Fill your water bottle before practice.", "Fyll din vattenflaska före träningen."),
                item(60, 8, "candle", "stearinljus", "We lit a candle on the dinner table.", "Vi tände ett stearinljus på middagsbordet."),
                item(60, 9, "envelope", "kuvert", "Put the birthday card inside the envelope.", "Lägg födelsedagskortet i kuvertet."),
                item(60, 10, "flashlight", "ficklampa", "We needed a flashlight in the dark attic.", "Vi behövde en ficklampa på den mörka vinden.")
            )
        ),

        // Biome 4: Kristallbergen (Difficulty 4-5)
        EnglishLevelSpec(
            order = 65,
            titleSv = "Platser och omgivning",
            biomeSv = "Kristallbergen",
            difficulty = 4,
            timeRequirementSeconds = 95,
            textContent = "The companions cross the bridge over the wide river and follow a path through the forest toward the high mountain.",
            items = listOf(
                item(65, 1, "mountain", "berg", "The high mountain is covered with clouds.", "Det höga berget är täckt av moln."),
                item(65, 2, "river", "flod", "A wide river flows through the town.", "En bred flod rinner genom staden."),
                item(65, 3, "bridge", "bro", "We rode our bikes across the bridge.", "Vi cyklade över bron."),
                item(65, 4, "forest", "skog", "We followed a narrow path through the forest.", "Vi följde en smal stig genom skogen."),
                item(65, 5, "island", "ö", "The ferry takes us out to the island.", "Färjan tar oss ut till ön."),
                item(65, 6, "beach", "strand", "We looked for shells along the beach.", "Vi letade efter snäckor längs stranden."),
                item(65, 7, "garden", "trädgård", "Tomatoes and carrots grow in our garden.", "Tomater och morötter växer i vår trädgård."),
                item(65, 8, "square", "torg", "People buy fresh fruit at the town square.", "Folk köper färsk frukt på torget."),
                item(65, 9, "library", "bibliotek", "We borrowed three books from the library.", "Vi lånade tre böcker på biblioteket."),
                item(65, 10, "neighbor", "granne", "Our friendly neighbor watered the plants.", "Vår snälla granne vattnade växterna.")
            )
        ),
        EnglishLevelSpec(
            order = 70,
            titleSv = "Tid, måltider och vardag",
            biomeSv = "Kristallbergen",
            difficulty = 5,
            timeRequirementSeconds = 100,
            textContent = "Early in the morning, Lixo eats a warm breakfast. By evening, everyone helps cook dinner after finishing homework.",
            items = listOf(
                item(70, 1, "cloud", "moln", "A dark cloud hid the afternoon sun.", "Ett mörkt moln dolde eftermiddagssolen."),
                item(70, 2, "weather", "väder", "We stayed indoors because of the bad weather.", "Vi stannade inomhus på grund av det dåliga vädret."),
                item(70, 3, "morning", "morgon", "The birds are loud early in the morning.", "Fåglarna låter högt tidigt på morgonen."),
                item(70, 4, "evening", "kväll", "We play board games together in the evening.", "Vi spelar sällskapsspel tillsammans på kvällen."),
                item(70, 5, "week", "vecka", "Grandma is visiting us next week.", "Mormor hälsar på oss nästa vecka."),
                item(70, 6, "month", "månad", "My birthday is in the middle of the month.", "Min födelsedag är i mitten av månaden."),
                item(70, 7, "breakfast", "frukost", "Oatmeal and berries make a good breakfast.", "Gröt och bär blir en bra frukost."),
                item(70, 8, "dinner", "middag", "Everyone helped cook dinner tonight.", "Alla hjälpte till att laga middag ikväll."),
                item(70, 9, "homework", "läxa", "I finished my math homework before dinner.", "Jag gjorde klart min matteläxa före middagen."),
                item(70, 10, "vacation", "semester", "Our family went camping on our vacation.", "Vår familj åkte och campade på semestern.")
            )
        ),
        EnglishLevelSpec(
            order = 75,
            titleSv = "Vardagens aktiviteter",
            biomeSv = "Kristallbergen",
            difficulty = 5,
            timeRequirementSeconds = 100,
            textContent = "Bo and Lixo walk to school together, listen carefully in class, and help carry heavy boxes before they clean their rooms.",
            items = listOf(
                item(75, 1, "run", "springa", "We had to run to catch the bus.", "Vi var tvungna att springa för att hinna med bussen."),
                item(75, 2, "jump", "hoppa", "How far can you jump from the line?", "Hur långt kan du hoppa från linjen?"),
                item(75, 3, "sleep", "sova", "You need to sleep well before a long day.", "Du behöver sova gott inför en lång dag."),
                item(75, 4, "walk", "promenera", "We usually walk to school together.", "Vi brukar promenera till skolan tillsammans."),
                item(75, 5, "write", "skriva", "Remember to write your name at the top.", "Kom ihåg att skriva ditt namn högst upp."),
                item(75, 6, "listen", "lyssna", "Listen carefully to the instructions.", "Lyssna noga på instruktionerna."),
                item(75, 7, "watch", "titta på", "Can we watch a movie after dinner?", "Kan vi titta på en film efter middagen?"),
                item(75, 8, "carry", "bära", "Let me help you carry that heavy box.", "Låt mig hjälpa dig att bära den där tunga lådan."),
                item(75, 9, "clean", "städa", "We always clean our rooms on Saturdays.", "Vi städar alltid våra rum på lördagar."),
                item(75, 10, "build", "bygga", "They want to build a cabin in the woods.", "De vill bygga en koja i skogen.")
            )
        ),
        EnglishLevelSpec(
            order = 80,
            titleSv = "Känslor och tillstånd",
            biomeSv = "Kristallbergen",
            difficulty = 5,
            timeRequirementSeconds = 100,
            textContent = "Running in the warm sun makes Bo tired and thirsty, but everyone is happy and excited about the school trip.",
            items = listOf(
                item(80, 1, "big", "stor", "They moved into a big apartment.", "De flyttade in i en stor lägenhet."),
                item(80, 2, "small", "liten", "This jacket is too small for me now.", "Den här jackan är för liten för mig nu."),
                item(80, 3, "fast", "snabb", "The express train is very fast.", "Snabbtåget är väldigt snabbt."),
                item(80, 4, "slow", "långsam", "Traffic was very slow this morning.", "Trafiken var väldigt långsam i morse."),
                item(80, 5, "happy", "glad", "She was happy to see her cousins again.", "Hon blev glad att träffa sina kusiner igen."),
                item(80, 6, "tired", "trött", "He felt tired after the football match.", "Han kände sig trött efter fotbollsmatchen."),
                item(80, 7, "angry", "arg", "Don't be angry about the spilled juice.", "Var inte arg över den utspillda juicen."),
                item(80, 8, "afraid", "rädd", "The little dog is afraid of thunder.", "Den lilla hunden är rädd för åska."),
                item(80, 9, "thirsty", "törstig", "Running in the heat makes you thirsty.", "Att springa i värmen gör dig törstig."),
                item(80, 10, "excited", "förväntansfull", "Everyone is excited about the school trip.", "Alla är förväntansfulla inför skolresan.")
            )
        ),

        // Biome 5: Stjärnborgen (Difficulty 5-6)
        EnglishLevelSpec(
            order = 85,
            titleSv = "Beskriva vardagen",
            biomeSv = "Stjärnborgen",
            difficulty = 5,
            timeRequirementSeconds = 100,
            textContent = "Lixo carries a backpack of heavy books on an early train. The library is quiet while they solve a difficult puzzle.",
            items = listOf(
                item(85, 1, "heavy", "tung", "My backpack is full of heavy books.", "Min ryggsäck är full av tunga böcker."),
                item(85, 2, "empty", "tom", "The milk carton in the fridge is empty.", "Mjölkpaketet i kylskåpet är tomt."),
                item(85, 3, "dirty", "smutsig", "Take off your dirty boots in the hall.", "Ta av dina smutsiga stövlar i hallen."),
                item(85, 4, "quiet", "tyst", "Please be quiet while the baby sleeps.", "Var snäll och var tyst medan bebisen sover."),
                item(85, 5, "loud", "högljudd", "The music from the speaker was too loud.", "Musiken från högtalaren var för högljudd."),
                item(85, 6, "early", "tidig", "We caught an early train to the city.", "Vi tog ett tidigt tåg in till stan."),
                item(85, 7, "late", "sen", "Hurry up or we will be late for class.", "Skynda dig annars blir vi sena till lektionen."),
                item(85, 8, "easy", "enkel", "The first question on the test was easy.", "Den första frågan på provet var enkel."),
                item(85, 9, "difficult", "svår", "That puzzle was really difficult to solve.", "Det där pusslet var riktigt svårt att lösa."),
                item(85, 10, "important", "viktig", "It is important to wear a bike helmet.", "Det är viktigt att ha cykelhjälm.")
            )
        ),
        EnglishLevelSpec(
            order = 90,
            titleSv = "Samtal och tankar",
            biomeSv = "Stjärnborgen",
            difficulty = 6,
            timeRequirementSeconds = 105,
            textContent = "Mira helps explain the rules so the friends can choose a game, remember the plan, and wait by the bus stop.",
            items = listOf(
                item(90, 1, "borrow", "låna", "May I borrow your eraser for a second?", "Får jag låna ditt suddgummi en sekund?"),
                item(90, 2, "forget", "glömma", "Don't forget to lock the front door.", "Glöm inte att låsa ytterdörren."),
                item(90, 3, "remember", "minnas", "Do you remember where we parked the bikes?", "Minns du var vi ställde cyklarna?"),
                item(90, 4, "choose", "välja", "You can choose which game we play first.", "Du får välja vilket spel vi spelar först."),
                item(90, 5, "explain", "förklara", "Can you explain how the rules work?", "Kan du förklara hur reglerna fungerar?"),
                item(90, 6, "promise", "lova", "I promise to call when I get home.", "Jag lovar att ringa när jag kommer hem."),
                item(90, 7, "decide", "bestämma", "We couldn't decide what to eat for lunch.", "Vi kunde inte bestämma vad vi skulle äta till lunch."),
                item(90, 8, "answer", "svara", "Nobody was home to answer the phone.", "Ingen var hemma och kunde svara i telefonen."),
                item(90, 9, "believe", "tro", "I can't believe how fast the summer went.", "Jag kan inte tro hur fort sommaren gick."),
                item(90, 10, "wait", "vänta", "Wait for me by the bus stop after school.", "Vänta på mig vid busshållplatsen efter skolan.")
            )
        ),
        EnglishLevelSpec(
            order = 95,
            titleSv = "Fler vardagsverb",
            biomeSv = "Stjärnborgen",
            difficulty = 6,
            timeRequirementSeconds = 105,
            textContent = "They hurry before the shop closes, search for the lost glove, and share an orange when the train arrives.",
            items = listOf(
                item(95, 1, "arrive", "anlända", "What time does the train arrive?", "Vilken tid anländer tåget?"),
                item(95, 2, "leave", "lämna", "We have to leave in ten minutes.", "Vi måste lämna huset om tio minuter."),
                item(95, 3, "hurry", "skynda sig", "We need to hurry before the shop closes.", "Vi måste skynda oss innan affären stänger."),
                item(95, 4, "change", "ändra", "Did you change your mind about the movie?", "Ändrade du dig angående filmen?"),
                item(95, 5, "catch", "fånga", "Try to catch the ball with both hands.", "Försök fånga bollen med båda händerna."),
                item(95, 6, "throw", "kasta", "Throw your apple core into the compost bin.", "Kasta ditt äppelskrutt i komposten."),
                item(95, 7, "break", "ha sönder", "Be careful so you don't break the glass.", "Var försiktig så att du inte har sönder glaset."),
                item(95, 8, "spend", "spendera", "How did you spend your weekend?", "Hur spenderade du din helg?"),
                item(95, 9, "share", "dela", "Would you like to share this orange with me?", "Vill du dela den här apelsinen med mig?"),
                item(95, 10, "search", "leta", "We had to search everywhere for the lost glove.", "Vi fick leta överallt efter den borttappade vanten.")
            )
        ),
        EnglishLevelSpec(
            order = 100,
            titleSv = "Tid, ordning och sammanhang",
            biomeSv = "Stjärnborgen",
            difficulty = 6,
            timeRequirementSeconds = 105,
            textContent = "Yesterday it rained all day, but tomorrow the friends will walk home together after school.",
            items = listOf(
                item(100, 1, "tomorrow", "imorgon", "We have sports day at school tomorrow.", "Vi har friluftsdag i skolan imorgon."),
                item(100, 2, "yesterday", "igår", "It rained almost the whole day yesterday.", "Det regnade nästan hela dagen igår."),
                item(100, 3, "always", "alltid", "She always brushes her teeth before bed.", "Hon borstar alltid tänderna innan hon lägger sig."),
                item(100, 4, "never", "aldrig", "He has never tried skiing before.", "Han har aldrig provat att åka skidor förut."),
                item(100, 5, "sometimes", "ibland", "Sometimes we eat pancakes on Thursdays.", "Ibland äter vi pannkakor på torsdagar."),
                item(100, 6, "already", "redan", "Have you already finished your lunch?", "Har du redan ätit upp din lunch?"),
                item(100, 7, "together", "tillsammans", "We walked home together after practice.", "Vi gick hem tillsammans efter träningen."),
                item(100, 8, "enough", "tillräckligt", "Is there enough milk for everyone?", "Finns det tillräckligt med mjölk åt alla?"),
                item(100, 9, "suddenly", "plötsligt", "Suddenly the lights went out in the kitchen.", "Plötsligt slocknade lamporna i köket."),
                item(100, 10, "immediately", "genast", "Please come inside immediately.", "Kom in genast är du snäll.")
            )
        )
    )

    /**
     * The 100 more-advanced everyday English vocabulary items introduced across Levels 11–20
     * (`order = 55..100`, 10 words per level), used as the pool for the repeatable `"?"` bonus
     * challenge (`bonus_course_en_1`) so Epic rewards cannot be farmed on beginner words.
     */
    val ADVANCED_EVERYDAY_ITEMS: List<EnglishGlosaItem> =
        LEVELS.filter { it.order >= 55 }.flatMap { it.items }

    private val byOrder: Map<Int, EnglishLevelSpec> = LEVELS.associateBy { it.order }

    fun specForOrder(order: Int): EnglishLevelSpec =
        byOrder[order] ?: error("No English level spec for order $order")

    fun buildTask(order: Int, levelId: String, taskId: String, rewardItemId: String?): HomeworkTask {
        val spec = specForOrder(order)
        return HomeworkTask(
            id = taskId,
            levelId = levelId,
            type = TaskType.ENGLISH_VOCAB,
            subject = Subject.ENGLISH,
            textContent = spec.textContent,
            englishItems = spec.items,
            rewardItemId = rewardItemId
        )
    }
}
