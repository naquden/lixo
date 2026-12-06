package se.lixo.app.ui.theme

import kotlinx.datetime.LocalDate
import se.lixo.app.domain.model.AchievementStrings
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.RewardSource
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.parent.MilestoneKind
import se.lixo.app.domain.parent.PracticeCategory
import se.lixo.app.domain.parent.SubjectSummary

/**
 * Strongly-typed Swedish localization catalog.
 * Clean, concise, child- and parent-friendly UX copy without emoji clutter.
 */
object LixoStrings {
    const val APP_NAME = "Lixo"

    // Bottom Navigation
    const val NAV_LEARN = "Lär dig"
    const val NAV_AVATAR = "Avatar"
    const val NAV_TROPHIES = "Troféer"
    const val NAV_PARENT_SETTINGS = "Förälder"

    // Onboarding & Profile Selection
    const val PROFILE_SELECT_TITLE = "Vem ska spela?"
    const val PROFILE_TAP_TO_START = "Välj profil för att fortsätta"
    const val PROFILE_ADD_SIBLING = "Ny profil"
    const val PROFILE_NEW_NAME_LABEL = "Barnets namn"
    const val PROFILE_CREATE_BTN = "Skapa profil"
    const val PROFILE_NAME_PLACEHOLDER = "T.ex. Alva"
    const val PROFILE_NAME_TAKEN = "Det namnet finns redan"
    const val FIRST_PROFILE_TITLE = "Välkommen till Lixo!"
    const val FIRST_PROFILE_SUBTITLE = "Vad heter du?"
    const val FIRST_PROFILE_AGE_LABEL = "Hur gammal är du?"

    // Tutorial
    const val TUTORIAL_WELCOME_TITLE = "Prova att läsa högt"
    const val TUTORIAL_MIC_PROMPT =
        "När du läser sagan högt lyssnar läsassistenten och följer med bland orden i realtid."
    const val TUTORIAL_ALLOW_MIC_BTN = "Starta med röst"
    const val TUTORIAL_MANUAL_FALLBACK_BTN = "Läs själv"
    const val TUTORIAL_SKIP_BTN = "Hoppa över"
    const val TUTORIAL_REWARD_BANNER = "Bra jobbat! Du låste upp din första hatt."
    const val TUTORIAL_CONTINUE_TO_READING_BTN = "Fortsätt till sagan"

    // Campaign Map
    const val MAP_STARS_LABEL = "stjärnor"
    const val MAP_STREAK_LABEL = "dagar"
    const val MAP_TIMED_BADGE = "Tidsutmaning"
    const val MAP_PLAY_LEVEL_BTN = "Starta bana"
    const val MAP_REPLAY_GIFT_HINT = "Chans på present"
    const val MAP_MAXED_STARS_HINT = "Klarad · Spela igen för gåva"
    const val MAP_LOCKED_HINT = "Klara banan innan först"
    const val MAP_LEVEL_NODE_CD_PREFIX = "Bana"
    const val MAP_LEVEL_NODE_LOCKED_SUFFIX = "låst"

    // Campaign Map - Subject Worlds (ämnesväljare)
    const val WORLD_SWEDISH_TITLE = "Sagoskogen"
    const val WORLD_SWEDISH_TAGLINE = "Läsning & berättelser"
    const val WORLD_MATH_TITLE = "Sifferdalen"
    const val WORLD_MATH_TAGLINE = "Tal, klockan & mattegåtor"
    const val WORLD_ENGLISH_TITLE = "Glosornas Hamn"
    const val WORLD_ENGLISH_TAGLINE = "Engelska ord & fraser"
    const val WORLD_GEOGRAPHY_TITLE = "Världsresan"
    const val WORLD_GEOGRAPHY_TAGLINE = "Länder & flaggor"
    const val WORLD_SELECTOR_HEADER_PREFIX = "VÄRLD"

    // Geography (flag) activity
    const val FLAG_CHOICE_A11Y = "Flaggalternativ"

    /** Chip label of a parallel-track course on the Geography world page (plan 079). */
    fun courseTrackLabel(courseId: String): String = when (courseId) {
        "course_geo_1" -> "Flaggor"
        "course_geo_2" -> "Kartan"
        else -> courseId
    }

    /** Per-chip star sub-label, e.g. "12/90 stjärnor". */
    fun courseTrackStars(earned: Int, total: Int): String = "$earned/$total stjärnor"

    // Reading Activity
    const val READING_MODE_SELECT_TITLE = "Hur vill du läsa?"
    const val READING_MODE_AI_LABEL = "AI-Läsassistent (1–3 stjärnor)"
    const val READING_MODE_MANUAL_LABEL = "Läsa själv (1 stjärna)"
    const val READING_MODE_LOCKED_BADGE = "Läsläge"
    const val READING_SIMULATE_VOICE_BTN = "Läs nästa ord"
    /** Fallback button shown when expected reading time reaches 0 or near-end words were missed. */
    const val READING_LAST_WORD_MISSED_BTN = "Jag har läst klart"
    fun readingAiFallbackCountdown(seconds: Int): String = "${seconds}s"
    const val READING_HEARD_WORD_LABEL = "Ordet:"
    const val READING_HEARD_AI_LABEL = "Jag hörde:"
    const val READING_HEARD_AI_FIRST_LABEL = "Först hörde jag:"
    const val READING_HEARD_NOTHING = "Jag hörde inget tydligt"
    const val READING_HEARD_TRY_AGAIN_HINT = "Säg ordet igen – jag lyssnar!"
    const val READING_MANUAL_DONE_BTN = "Klar med läsningen"
    const val READING_MANUAL_CHARGING_LABEL = "Läser..."
    const val READING_STUCK_TITLE = "Hjälp med ordet"
    const val READING_HELP_LISTEN = "Lyssna"
    const val READING_HELP_SYLLABLES = "Stavelser"
    const val READING_HELP_EXPLANATION = "Förklaring"
    const val READING_HELP_SKIP_NO_PENALTY = "Gå vidare"
    const val READING_TAP_WORD_HINT = "Gula ord kan behöva övas – tryck på ett ord för hjälp"
    const val READING_READ_YELLOW_WORDS = "Läs de gula orden för fler stjärnor"
    const val READING_CONTINUE_WITH_YELLOW_BTN = "Gå vidare"
    const val READING_PRACTICE_WORDS_TITLE = "Ord att öva"
    const val READING_TIME_ROW_PREFIX = "Din tid:"
    const val READING_TIME_ROW_BEST_PREFIX = "Bästa:"
    const val READING_TIMED_CHALLENGE_COMPLETED = "Tidsutmaning klarad!"
    const val READING_TIME_RECORD_AT_MAX_STARS_NOTE =
        "Snabbare tid sparas som personbästa, men ger inga fler stjärnor på en bana med 3 stjärnor."
    fun readingSpeedWordsPerMinute(wpm: Int): String = "$wpm ord per minut"

    // Math & English Activity
    const val MATH_HINT_BTN = "Visa ledtråd"
    const val MATH_GROWTH_MINDSET_BANNER = "Bra försök! Här är en ledtråd som hjälper dig."
    const val MATH_NEXT_PROBLEM_BTN = "Nästa uppgift"
    const val MATH_ACCURACY_TIP = "Tänk efter innan du svarar – fler rätt på första försöket ger fler stjärnor."
    fun mathFirstTrySummary(correct: Int, total: Int): String = "$correct av $total rätt på första försöket"
    const val ENGLISH_SECTION_TITLE = "Engelska glosor"
    const val ACTIVITY_FINISH_CELEBRATION_TITLE = "Bana klar!"
    const val ACTIVITY_BACK_TO_MAP_BTN = "Fortsätt"
    const val GIFT_DUPLICATE_NOTE = "Presenten innehöll en dubblett"
    const val CHEST_TAP_TO_OPEN = "Tryck för att öppna!"
    const val CHEST_OPENED = "Flitkista öppnad!"
    const val CHEST_DUPLICATE_NOTE = "Flitkistan innehöll en dubblett"
    const val CHEST_METER_EMPTY = "Flitkistan: tom"
    const val CHEST_METER_LOW = "Flitkistan: lite fylld"
    const val CHEST_METER_HALF = "Flitkistan: halvfull"
    const val CHEST_METER_ALMOST_FULL = "Flitkistan: nästan full"
    const val CHEST_METER_INFO_TITLE = "Flitkistan"
    const val CHEST_METER_INFO = "Spela banor för att fylla Flitkistan. När den är full får du en present!"
    const val ITEM_UNLOCKED_TITLE = "Nytt föremål!"
    const val EQUIP_NOW_BTN = "Ta på nu"
    const val EQUIPPED_CONFIRM = "Påtagen!"
    const val AVATAR_UNLOCKED_TITLE = "Ny avatar!"
    const val SWITCH_AVATAR_NOW_BTN = "Byt nu"

    // Wardrobe
    const val WARDROBE_TITLE = "Garderob"
    const val WARDROBE_SUBTITLE = "Klä din avatar med föremål du låst upp"
    const val WARDROBE_MYSTERY_FOOTER = "Fler föremål låses upp när du spelar äventyret"
    const val WARDROBE_NONE_ITEM = "Ingen"
    const val WARDROBE_TRAITS_COLOR_LABEL = "Färg & stil"
    const val WARDROBE_EQUIPPED_LABEL = "Utrustad"
    const val WARDROBE_CHOOSE_LABEL = "Välj"

    // Trophies
    const val TROPHIES_TITLE = "Troféer"
    const val TROPHIES_SUBTITLE = "Klara utmaningar. Få skatter!"

    // Challenge cards (doc/plans/014)
    const val CHALLENGE_READ_ALOUD_CD = "Läs upp"
    const val CHALLENGE_DONE = "Klart!"
    const val CHALLENGE_DONE_SPOKEN = "Klart! Du har tagit alla troféer här."
    const val NEXT_CHALLENGE_TITLE = "Ny utmaning!"
    const val NEXT_CHALLENGE_OK_BTN = "Okej!"

    // Kompisbyn (avatar map) & friends
    const val AVATAR_MAP_TITLE = "Kompisbyn"
    const val AVATAR_MAP_SUBTITLE = "Du och dina kompisar"
    const val AVATAR_MAP_ME_PREFIX = "Du"
    const val AVATAR_MAP_DRESS_UP_BTN = "Klä om"
    const val AVATAR_MAP_ADD_FRIEND = "Lägg till kompis"
    const val AVATAR_MAP_EMPTY = "Inga kompisar än – lägg till din första!"
    const val FRIEND_SHEET_REMOVE_BTN = "Ta bort kompis"
    const val FRIEND_SHEET_GEAR_TITLE = "Har på sig"
    const val FRIEND_SHEET_NO_GEAR = "Har inga föremål på sig än"
    const val SHEET_CLOSE_BTN = "Stäng"
    const val FRIENDS_ADD_BTN = "Lägg till"
    const val FRIENDS_REMOVE_BTN = "Ta bort"
    const val FRIENDS_ERROR_NOT_FOUND = "Hittade ingen kompis med den koden."
    const val FRIENDS_ERROR_ALREADY = "Ni är redan kompisar!"
    const val FRIENDS_ERROR_NETWORK = "Kunde inte nå internet. Försök igen."
    const val FRIENDS_ERROR_EXPIRED = "Koden har gått ut – be om en ny."
    const val FRIENDS_ERROR_SELF = "Du kan inte lägga till din egen kod."
    const val FRIENDS_ERROR_FULL = "Koden har redan använts max antal gånger."
    const val FRIENDS_ERROR_INVALID_QR = "Det där ser inte ut som en kompiskod."
    const val FRIENDS_OFFLINE_NOTICE = "Kompisar kräver internet"

    // doc/plans/030 §7: add-friend sheet tabs, QR code, countdown, "Nya kompisar" live list.
    const val FRIENDS_TAB_MY_CODE = "Min kompiskod"
    const val FRIENDS_TAB_ADD_FRIEND = "Lägg till kompis"
    const val FRIENDS_CODE_LOADING = "Skapar din kod…"
    const val FRIENDS_STOP_CODE_BTN = "Stoppa koden"
    const val FRIENDS_SHOW_NEW_CODE_BTN = "Visa ny kod"
    const val FRIENDS_NEW_FRIENDS_TITLE = "Nya kompisar"
    const val FRIENDS_SCAN_QR_BTN = "Skanna QR-kod"
    const val FRIENDS_CODE_FIELD_PLACEHOLDER = "XXXX-XXXX"
    const val FRIENDS_SCANNER_UNAVAILABLE = "Skriv koden i stället"
    const val FRIENDS_NAME_STEP_TITLE = "Vad heter din kompis?"
    const val FRIENDS_NAME_STEP_HINT = "Bara du ser det här namnet."
    const val FRIENDS_NAME_SAVE_BTN = "Spara"
    const val FRIENDS_NAME_SKIP_BTN = "Hoppa över"
    const val FRIEND_SHEET_CHANGE_NAME_BTN = "Byt namn"
    const val FRIEND_REVEAL_TITLE = "Ny kompis!"

    /** "Koden gäller i 9:42" (doc/plans/030 §7); [remainingSeconds] is clamped to >= 0. */
    fun friendCodeExpiresIn(remainingSeconds: Long): String {
        val clamped = remainingSeconds.coerceAtLeast(0)
        val minutes = clamped / 60
        val seconds = clamped % 60
        return "Koden gäller i $minutes:${seconds.toString().padStart(2, '0')}"
    }

    /** "+2 till" shown while more friends wait to be revealed on the inviter side (doc/plans/030 §7). */
    fun friendRevealQueuedMore(count: Int): String = "+$count till"

    /** "3 nya kompisar!" badge on the village's "+" plot (doc/plans/030 §7). */
    fun friendsUnrevealedBadge(count: Int): String =
        if (count == 1) "1 ny kompis!" else "$count nya kompisar!"

    // Parent View & GDPR
    const val PARENT_GATE_TITLE = "Föräldraläge"
    const val PARENT_GATE_SUBTITLE = "Lös mattetalet nedan för att öppna föräldravyn."
    const val PARENT_GATE_INPUT_LABEL = "Ditt svar"
    const val PARENT_GATE_OPEN_BTN = "Öppna"
    const val PARENT_GATE_WRONG_MSG = "Fel svar, försök igen"
    const val PARENT_DASHBOARD_TITLE = "Föräldraöversikt"
    const val PARENT_DAILY_GOALS_TITLE = "Dagliga mål"
    const val PARENT_PROFILE_NAME_TITLE = "Namn"
    const val PARENT_RENAME_BTN = "Byt namn"
    const val PARENT_RENAME_SAVE_BTN = "Spara"
    const val PARENT_RENAME_CANCEL_BTN = "Avbryt"
    const val PARENT_READING_GOAL_LABEL = "Läsmål per dag"
    const val PARENT_MATH_GOAL_LABEL = "Mattemål per dag"
    const val PARENT_SKIP_TUTORIAL_TOGGLE = "Tillåt att hoppa över introduktion"

    // Progress (doc/plans/087, doc/plans/091)
    const val PARENT_PROGRESS_ENTRY_TITLE = "Barnets utveckling"
    const val PARENT_PROGRESS_ENTRY_SUBTITLE = "Översikt, ämnen, övningslogg och milstolpar"
    const val PARENT_OPEN_PROGRESS_BTN = "Se utveckling"
    fun parentProgressScreenTitle(name: String): String = "${genitive(name)} utveckling"
    const val PARENT_TAB_OVERVIEW = "Översikt"
    const val PARENT_TAB_SUBJECTS = "Ämnen"
    const val PARENT_TAB_GROWTH = "Utveckling"
    const val PARENT_TILE_STARS = "Stjärnor totalt"
    const val PARENT_TILE_ACTIVE_DAYS = "Aktiva dagar"
    const val PARENT_TILE_LEVELS = "Klarade banor"
    fun parentStreakValue(days: Int): String = "$days dagar"
    fun parentBestStreak(days: Int): String = "Bästa: $days dagar"
    fun parentSubjectSummaryLine(s: SubjectSummary): String = when (s.subject) {
        Subject.SWEDISH -> "${s.readingMinutes} min läsning · ${s.tasksCompleted} läsuppgifter"
        Subject.MATH -> "${s.mathProblems} tal · ${s.tasksCompleted} övningar"
        Subject.ENGLISH -> "${s.tasksCompleted} glosövningar"
        Subject.GEOGRAPHY -> "${s.tasksCompleted} övningar med flaggor och kartan"
    }
    fun parentLevelsProgress(cleared: Int, total: Int): String = "Banor: $cleared/$total"
    fun parentOpenPracticeBadge(n: Int): String = "$n att öva"
    const val PARENT_STAT_STARS = "Stjärnor"
    const val PARENT_STAT_THREE_STAR_LEVELS = "Banor med 3 stjärnor"
    const val PARENT_STAT_READING_MINUTES = "Minuter läsning"
    const val PARENT_STAT_WORDS_READ = "Ord lästa"
    const val PARENT_STAT_BEST_WPM = "Bästa läshastighet"
    fun parentWpmValue(wpm: Int): String = "$wpm ord/min"
    const val PARENT_STAT_MATH_PROBLEMS = "Lösta tal"
    const val PARENT_STAT_TASKS = "Klarade övningar"
    const val PARENT_SEE_GROWTH_BTN = "Se utvecklingen"
    const val PARENT_PRACTICE_TITLE = "Att öva på"
    const val PARENT_PRACTICE_EMPTY = "Inget att öva på just nu – bra jobbat!"
    const val PARENT_PRACTICE_LOCAL_NOTE = "Övningsloggar sparas enbart lokalt på enheten."
    const val PARENT_FILTER_ALL = "Alla"
    fun parentShowMore(remaining: Int): String = "Visa fler ($remaining kvar)"
    fun parentShowMastered(n: Int): String = "Visa det som sitter nu ($n)"
    const val PARENT_HIDE_MASTERED = "Dölj det som sitter"
    fun parentWordStruggled(n: Int): String = "Svårt $n ggr"
    fun parentMistakeDetail(wrong: Int, hints: Int): String = "$wrong fel · $hints ledtrådar"
    fun parentMasteredSince(dateLabel: String): String = "Sitter sedan $dateLabel"
    fun practiceCategoryName(c: PracticeCategory, mathType: MathProblemType?): String = when (c) {
        PracticeCategory.READING_WORD -> "Läsning"
        PracticeCategory.SWEDISH_CLOZE -> "Saknade ord"
        PracticeCategory.MATH_TYPE -> mathTypeName(mathType ?: MathProblemType.ADDITION)
        PracticeCategory.ENGLISH_WORD -> "Glosor"
        PracticeCategory.FLAG -> "Flaggor"
        PracticeCategory.MAP -> "Kartan"
    }
    fun parentGrowthTitle(name: String): String = "Så har $name utvecklats med Lixo"
    const val PARENT_WEEKS_TITLE = "Aktivitet senaste 8 veckorna"
    fun parentWeekBarA11y(label: String, activeDays: Int): String = "Vecka $label: $activeDays aktiva dagar"
    fun parentThisWeek(activeDays: Int, tasks: Int): String = "Den här veckan: $activeDays aktiva dagar · $tasks uppgifter"
    fun parentWpmGrowth(first: Int, recent: Int): String = "Läshastighet: $first → $recent ord/min"
    fun parentWordsRead(n: Int): String = "$n ord lästa"
    fun parentMasteredGrowth(words: Int, problems: Int): String =
        "$words svåra ord och $problems svåra uppgifter sitter nu"
    fun parentLevelsClearedLine(n: Int): String = "Banor: $n klarade"
    fun parentActiveDaysLine(n: Int): String = "$n aktiva dagar"
    const val PARENT_MILESTONES_TITLE = "Milstolpar"
    const val PARENT_MILESTONES_EMPTY = "Milstolparna dyker upp här när barnet börjar spela."
    fun milestoneText(kind: MilestoneKind, value: Int): String = when (kind) {
        MilestoneKind.STARTED -> "Började med Lixo"
        MilestoneKind.STREAK -> "$value dagar i rad"
        MilestoneKind.ACTIVE_DAYS -> "$value dagar med Lixo"
        MilestoneKind.READING_TASKS -> if (value == 1) "Första läsuppgiften klar" else "$value läsuppgifter klara"
        MilestoneKind.READING_MINUTES -> "$value minuters läsning"
        MilestoneKind.WORDS_READ -> "$value ord lästa"
        MilestoneKind.MATH_PROBLEMS -> "$value mattetal lösta"
        MilestoneKind.ENGLISH_TASKS -> if (value == 1) "Första engelskaövningen" else "$value engelskaövningar"
        MilestoneKind.GEOGRAPHY_TASKS -> if (value == 1) "Första geografiövningen" else "$value geografiövningar"
        MilestoneKind.WORDS_MASTERED -> if (value == 1) "Första svåra ordet sitter" else "$value svåra ord sitter nu"
        MilestoneKind.PROBLEMS_MASTERED ->
            if (value == 1) "Första svåra uppgiften sitter" else "$value svåra uppgifter sitter nu"
    }

    private val shortMonthsSv = listOf("jan", "feb", "mar", "apr", "maj", "jun", "jul", "aug", "sep", "okt", "nov", "dec")

    /** "6 dec", or "6 dec 2025" when not in [currentYear]. */
    fun shortDateSv(date: LocalDate, currentYear: Int): String {
        val base = "${date.day} ${shortMonthsSv[date.month.ordinal]}"
        return if (date.year == currentYear) base else "$base ${date.year}"
    }
    const val PARENT_FRIENDS_OVERSIGHT_TITLE = "Kompislista"

    // Profile export/import ("Säkerhetskopia", doc/plans/045)
    const val PARENT_BACKUP_TITLE = "Säkerhetskopia"

    /** Swedish genitive ("-s", or nothing after s/x/z) of [name]. */
    private fun genitive(name: String): String =
        if (name.lowercase().endsWith("s") || name.lowercase().endsWith("x") || name.lowercase().endsWith("z")) {
            name
        } else {
            "${name}s"
        }

    fun parentBackupNote(name: String): String =
        "Spara ${genitive(name)} profil (nivåer, stjärnor, avatar, föremål, kompisar och statistik) som en fil där du vill, t.ex. i Google Drive eller Filer."

    const val PARENT_BACKUP_EXPORT_BTN = "Exportera profil"
    const val PARENT_BACKUP_IMPORT_BTN = "Importera profil"
    const val PARENT_BACKUP_EXPORT_DONE = "Profilen sparades."
    const val PARENT_BACKUP_EXPORT_FAILED = "Kunde inte spara filen."
    const val PARENT_BACKUP_READ_FAILED = "Kunde inte läsa filen."
    const val PARENT_BACKUP_NOT_A_BACKUP = "Filen är inte en Lixo-säkerhetskopia."
    const val PARENT_BACKUP_NEWER_VERSION = "Filen är från en nyare version av Lixo."
    const val PARENT_BACKUP_IMPORT_FAILED = "Kunde inte återställa profilen."

    fun parentBackupRestoreTitle(name: String): String = "Återställ $name?"

    fun parentBackupRestoreBody(stars: Int, clearedLevels: Int, replaces: Boolean): String {
        val base = "Säkerhetskopian har $stars stjärnor och $clearedLevels klarade banor."
        return if (replaces) {
            "$base Nuvarande data, kompisar och statistik för profilen ersätts."
        } else {
            base
        }
    }

    fun parentBackupReplaceBtn(name: String): String = "Ersätt $name"
    const val PARENT_BACKUP_ADD_BTN = "Lägg till"
    const val PARENT_BACKUP_CANCEL_BTN = "Avbryt"
    fun parentBackupRestored(name: String): String = "$name återställdes."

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

    const val PARENT_GDPR_TITLE = "Integritet & data (GDPR)"
    const val PARENT_GDPR_PRIVACY_NOTE =
        "Inga röstinspelningar sparas. All data lagras tryggt och lokalt på enheten."
    const val PRIVACY_POLICY_URL = "https://lixo-fd45d.web.app/privacy"
    const val PARENT_PRIVACY_POLICY_BTN = "Läs integritetspolicy"
    const val PARENT_LOCAL_ONLY_ACTIVE = "Lokal lagring (100 % offline på enheten)"
    const val PARENT_CLOUD_ACCOUNT_ACTIVE = "Molnkonto för kompisavatar:"
    const val PARENT_EMAIL_INPUT_LABEL = "E-postadress"
    const val PARENT_SEND_EMAIL_LINK_BTN = "Skicka inloggningslänk"
    const val PARENT_EMAIL_LINK_SENT_BANNER = "Inloggningslänk skickad via e-post."
    const val PARENT_EMAIL_LINK_INPUT_LABEL = "E-postlänk"
    const val PARENT_COMPLETE_EMAIL_LINK_BTN = "Slutför inloggning"
    const val PARENT_CONNECT_ACCOUNT_BTN = "Koppla konto"
    const val PARENT_SWITCH_LOCAL_ONLY_BTN = "Växla till lokalt läge"
    const val PARENT_DELETE_ACCOUNT_BTN = "Radera konto och data"
    const val CRASHLYTICS_DIALOG_TITLE = "Hjälp till att förbättra Lixo"
    const val CRASHLYTICS_DIALOG_BODY =
        "Vill du tillåta anonyma kraschrapporter? Ingen personlig data eller röstdata skickas någonsin."
    const val CRASHLYTICS_ACCEPT_BTN = "Tillåt"
    const val CRASHLYTICS_DECLINE_BTN = "Nej tack"

    fun slotName(slot: EquipmentSlot): String = when (slot) {
        EquipmentSlot.HAT -> "Hatt"
        EquipmentSlot.FACE -> "Ansikte"
        EquipmentSlot.SHOULDERS_BACK -> "Axlar"
        EquipmentSlot.ARMS_GLOVES -> "Armar"
        EquipmentSlot.ARMOR_SHIRT -> "Tröja"
        EquipmentSlot.PANTS -> "Byxor"
        EquipmentSlot.SHOES -> "Skor"
        EquipmentSlot.HAND_RIGHT -> "Höger hand"
        EquipmentSlot.HAND_LEFT -> "Vänster hand"
        EquipmentSlot.TAIL -> "Svans"
    }

    fun rarityName(rarity: Rarity): String = AchievementStrings.rarityNameSv(rarity)

    fun rarityNamePlural(rarity: Rarity): String = when (rarity) {
        Rarity.COMMON -> "Vanliga"
        Rarity.UNCOMMON -> "Ovanliga"
        Rarity.RARE -> "Sällsynta"
        Rarity.EPIC -> "Episka"
        Rarity.LEGENDARY -> "Legendariska"
        Rarity.MYTHIC -> "Mytiska"
    }

    /** Collection-count chip label for the wardrobe's rarity row, e.g. "Legendariska 2/38". */
    fun wardrobeRarityCount(rarity: Rarity, owned: Int, total: Int): String =
        "${rarityNamePlural(rarity)} $owned/$total"

    /**
     * Base label for [source] (e.g. "Prestation"), plus [detail] appended as "$base: $detail"
     * when present and non-blank (e.g. "Prestation: Blixtläsaren" for an achievement chest).
     */
    fun rewardSourceLabel(source: RewardSource, detail: String? = null): String {
        // MAP_MASTERY's detail already reads "Läsvärlden-mästerskapet (3/10)", so it stands alone.
        if (source == RewardSource.MAP_MASTERY && !detail.isNullOrBlank()) return detail
        val base = when (source) {
            RewardSource.LEVEL -> "Banbelöning"
            RewardSource.STARS -> "Stjärnbelöning"
            RewardSource.FLITKISTA -> "Flitkistan"
            RewardSource.GIFT -> "Present"
            RewardSource.WEEKLY_STREAK -> "Veckans streak"
            RewardSource.ACHIEVEMENT -> "Prestation"
            RewardSource.COURSE_BONUS -> "Kursbelöning"
            RewardSource.MAP_MASTERY -> "Kartmästerskap"
        }
        return if (detail.isNullOrBlank()) base else "$base: $detail"
    }

    fun subjectName(subject: Subject): String = when (subject) {
        Subject.SWEDISH -> "Svenska"
        Subject.MATH -> "Matematik"
        Subject.ENGLISH -> "Engelska"
        Subject.GEOGRAPHY -> "Geografi"
    }

    fun mathTypeName(type: MathProblemType): String = when (type) {
        MathProblemType.ADDITION -> "Addition"
        MathProblemType.SUBTRACTION -> "Subtraktion"
        MathProblemType.TEN_CROSSING -> "Tiotalsövergång"
        MathProblemType.MULTIPLICATION -> "Multiplikation"
        MathProblemType.DIVISION -> "Division"
        MathProblemType.CLOCK -> "Klockan"
        MathProblemType.MONEY -> "Pengar"
        MathProblemType.WORD_PROBLEM -> "Problemlösning"
        MathProblemType.FLAG -> "Flaggor"
        MathProblemType.MAP -> "Kartan"
    }

    /** Accessibility label for a challenge progress indicator, e.g. "12 av 30". */
    fun challengeProgressA11y(current: Int, target: Int): String = "$current av $target"

    // Events (025)
    const val EVENT_CHEST_DESCRIPTION = "Högtidskista"
    const val EVENT_ITEM_OWNED = "Du har den!"
    const val EVENT_SHEET_SUBTITLE = "Specialföremål som bara finns just nu. Öppna kistor för att hitta dem!"

    // Debug: content preview (020)
    const val CONTENT_PREVIEW_OPEN_BTN = "Debug: innehållspaket"
    const val CONTENT_PREVIEW_TITLE = "Innehållspaket"
    const val CONTENT_PREVIEW_BACK_BTN = "Tillbaka"
    const val CONTENT_PREVIEW_LOADING = "Laddar innehållspaket…"
}
