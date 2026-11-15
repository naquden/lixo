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
            titleSv = "Hemma i huset",
            biomeSv = "Glosornas Hamn",
            difficulty = 4,
            timeRequirementSeconds = 65,
            textContent = "Lixo sits on a comfortable chair by the window. Outside the red house, the sun goes down.",
            items = listOf(
                item(55, 1, "house", "hus", "The red house has a green door.", "Det röda huset har en grön dörr."),
                item(55, 2, "door", "dörr", "Knock on the heavy wooden door.", "Knacka på den tunga trädörren."),
                item(55, 3, "window", "fönster", "The cat looks out the window.", "Katten tittar ut genom fönstret."),
                item(55, 4, "bed", "säng", "Go to bed and sleep well.", "Gå och lägg dig i sängen och sov gott."),
                item(55, 5, "chair", "stol", "Sit down on the wooden chair.", "Sätt dig ner på trästolen.")
            )
        ),
        EnglishLevelSpec(
            order = 60,
            titleSv = "I skolan",
            biomeSv = "Glosornas Hamn",
            difficulty = 4,
            timeRequirementSeconds = 65,
            textContent = "The wise owl opens an ancient book at her desk. She writes down a riddle on clean paper.",
            items = listOf(
                item(60, 1, "book", "bok", "Open your book and read aloud.", "Öppna din bok och läs högt."),
                item(60, 2, "pen", "penna", "Write your name with a pen.", "Skriv ditt namn med en penna."),
                item(60, 3, "desk", "bänk", "Keep your books inside the desk.", "Ha dina böcker i bänken."),
                item(60, 4, "paper", "papper", "Draw a friendly cat on paper.", "Rita en snäll katt på papper."),
                item(60, 5, "bag", "väska", "Pack your school bag for tomorrow.", "Packa din skolväska inför imorgon.")
            )
        ),

        // Biome 4: Kristallbergen (Difficulty 4-5)
        EnglishLevelSpec(
            order = 65,
            titleSv = "I bergen",
            biomeSv = "Kristallbergen",
            difficulty = 4,
            timeRequirementSeconds = 65,
            textContent = "The companions cross a wooden bridge over the river. Ahead, a mysterious cave awaits.",
            items = listOf(
                item(65, 1, "mountain", "berg", "The high mountain touches the sky.", "Det höga berget nuddar himlen."),
                item(65, 2, "stone", "sten", "Lixo sits on a warm flat stone.", "Lixo sitter på en varm platt sten."),
                item(65, 3, "cave", "grotta", "A dark cave hides inside the mountain.", "En mörk grotta gömmer sig i berget."),
                item(65, 4, "river", "flod", "A cold river rushes down the valley.", "En kall flod forsar nerför dalen."),
                item(65, 5, "bridge", "bro", "Walk carefully across the rope bridge.", "Gå försiktigt över repbron.")
            )
        ),
        EnglishLevelSpec(
            order = 70,
            titleSv = "Väder och vind",
            biomeSv = "Kristallbergen",
            difficulty = 5,
            timeRequirementSeconds = 75,
            textContent = "Strong wind blows dark clouds over the peaks. Soon, soft white snow covers the trails.",
            items = listOf(
                item(70, 1, "rain", "regn", "Cold rain falls on the green leaves.", "Kallt regn faller på de gröna bladen."),
                item(70, 2, "snow", "snö", "White snow covers the mountain peaks.", "Vit snö täcker bergstopparna."),
                item(70, 3, "wind", "vind", "A strong wind blows through the trees.", "En stark vind blåser genom träden."),
                item(70, 4, "cloud", "moln", "A fluffy white cloud drifts slowly.", "Ett fluffigt vitt moln driver sakta."),
                item(70, 5, "sun", "sol", "The warm sun shines after the storm.", "Den varma solen skiner efter stormen.")
            )
        ),
        EnglishLevelSpec(
            order = 75,
            titleSv = "Rörelser",
            biomeSv = "Kristallbergen",
            difficulty = 5,
            timeRequirementSeconds = 75,
            textContent = "Bo and Lixo run across the snowy field. When evening falls, they sleep by the warm fire.",
            items = listOf(
                item(75, 1, "run", "springa", "The children run across the field.", "Barnen springer över fältet."),
                item(75, 2, "jump", "hoppa", "The little dog can jump very high.", "Den lilla hunden kan hoppa mycket högt."),
                item(75, 3, "swim", "simma", "Fish swim happily in the cold lake.", "Fiskar simmar glatt i den kalla sjön."),
                item(75, 4, "sleep", "sova", "The tired kitten wants to sleep.", "Den trötta kattungen vill sova."),
                item(75, 5, "sing", "sjunga", "Birds sing in the morning light.", "Fåglar sjunger i morgonljuset.")
            )
        ),
        EnglishLevelSpec(
            order = 80,
            titleSv = "Motsatser",
            biomeSv = "Kristallbergen",
            difficulty = 5,
            timeRequirementSeconds = 75,
            textContent = "A fast hare dashes past a slow turtle. Lixo is happy to watch the friendly race.",
            items = listOf(
                item(80, 1, "big", "stor", "An elephant is very big.", "En elefant är mycket stor."),
                item(80, 2, "small", "liten", "A tiny mouse is very small.", "En liten mus är mycket liten."),
                item(80, 3, "fast", "snabb", "The brown hare is very fast.", "Den bruna haren är mycket snabb."),
                item(80, 4, "slow", "långsam", "The old turtle walks very slow.", "Den gamla sköldpaddan går mycket långsamt."),
                item(80, 5, "happy", "glad", "Lixo is happy to reach the top.", "Lixo är glad att nå toppen.")
            )
        ),

        // Biome 5: Stjärnborgen (Difficulty 5-6)
        EnglishLevelSpec(
            order = 85,
            titleSv = "Riddarborgen",
            biomeSv = "Stjärnborgen",
            difficulty = 5,
            timeRequirementSeconds = 75,
            textContent = "The knight carries a shiny sword and a shield. From the castle tower, the whole kingdom is visible.",
            items = listOf(
                item(85, 1, "castle", "slott", "The stone castle has tall grey walls.", "Stenslottet har höga grå murar."),
                item(85, 2, "knight", "riddare", "The brave knight rides a white horse.", "Den modige riddaren rider på en vit häst."),
                item(85, 3, "sword", "svärd", "The shiny sword rests on the table.", "Det blanka svärdet vilar på bordet."),
                item(85, 4, "shield", "sköld", "The sturdy shield protects the knight.", "Den robusta skölden skyddar riddaren."),
                item(85, 5, "tower", "torn", "Look at the stars from the high tower.", "Titta på stjärnorna från det höga tornet.")
            )
        ),
        EnglishLevelSpec(
            order = 90,
            titleSv = "Sagofigurer",
            biomeSv = "Stjärnborgen",
            difficulty = 6,
            timeRequirementSeconds = 75,
            textContent = "Princess Mira visits the kind queen in the hall. In the courtyard, a wizard talks to a green dragon.",
            items = listOf(
                item(90, 1, "king", "kung", "The wise king sits on his throne.", "Den kloke kungen sitter på sin tron."),
                item(90, 2, "queen", "drottning", "The kind queen wears a golden crown.", "Den snälla drottningen bär en guldkrona."),
                item(90, 3, "princess", "prinsessa", "Princess Mira solves the riddle.", "Prinsessan Mira löser gåtan."),
                item(90, 4, "wizard", "trollkarl", "The old wizard waves his wooden wand.", "Den gamle trollkarlen svänger sin trollstav."),
                item(90, 5, "dragon", "drake", "A friendly green dragon breathes fire.", "En vänlig grön drake sprutar eld.")
            )
        ),
        EnglishLevelSpec(
            order = 95,
            titleSv = "Skattkammaren",
            biomeSv = "Stjärnborgen",
            difficulty = 6,
            timeRequirementSeconds = 75,
            textContent = "Lixo turns the heavy golden key in the lock. Inside, a secret treasure of fairy tales glows with magic.",
            items = listOf(
                item(95, 1, "key", "nyckel", "Turn the golden key in the lock.", "Vrid om den gyllene nyckeln i låset."),
                item(95, 2, "treasure", "skatt", "They found a treasure of ancient books.", "De hittade en skatt av gamla böcker."),
                item(95, 3, "fire", "eld", "A warm fire crackles in the hearth.", "En varm eld sprakar i den öppna spisen."),
                item(95, 4, "crown", "krona", "The silver crown sparkles with jewels.", "Silverkronan glittrar av ädelstenar."),
                item(95, 5, "magic", "magi", "Sparks of magic dance in the air.", "Glimtar av magi dansar i luften.")
            )
        ),
        EnglishLevelSpec(
            order = 100,
            titleSv = "Natthimlen",
            biomeSv = "Stjärnborgen",
            difficulty = 6,
            timeRequirementSeconds = 75,
            textContent = "The bright moon illuminates the quiet night sky. Lixo has journeyed through the magical world of words!",
            items = listOf(
                item(100, 1, "moon", "måne", "The silver moon shines in the night.", "Silvermånen lyser i natten."),
                item(100, 2, "sky", "himmel", "Thousands of stars shine in the sky.", "Tusentals stjärnor lyser på himlen."),
                item(100, 3, "night", "natt", "The quiet night brings peaceful rest.", "Den tysta natten ger fridfull vila."),
                item(100, 4, "light", "ljus", "A soft golden light glows in the dark.", "Ett mjukt gyllene ljus glöder i mörkret."),
                item(100, 5, "world", "värld", "Books open the door to a magical world.", "Böcker öppnar dörren till en magisk värld.")
            )
        )
    )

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
