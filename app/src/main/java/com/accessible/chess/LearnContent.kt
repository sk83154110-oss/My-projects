package com.accessible.chess

/** Metadata for a Learn tab part. */
data class LearnPart(
    val id: String,
    val titleHindi: String,
    val titleEnglish: String
) {
    fun title(lang: AppLanguage): String = if (lang.isHindi) titleHindi else titleEnglish
}

/** A single multiple-choice practice question for a Learn lesson. */
data class LearnQuizQuestion(
    val promptHindi: String,
    val promptEnglish: String,
    val optionsHindi: List<String>,
    val optionsEnglish: List<String>,
    val correctIndex: Int
) {
    fun prompt(lang: AppLanguage): String = if (lang.isHindi) promptHindi else promptEnglish

    fun options(lang: AppLanguage): List<String> = if (lang.isHindi) optionsHindi else optionsEnglish

    fun correctAnswer(lang: AppLanguage): String = options(lang)[correctIndex]
}

/**
 * Exact Hindi and English copy for the Learn tab (Part 1: Chess and the Board).
 * Visible text and spoken text both read from [AppLanguage] so speech always matches
 * the app's selected announcement language.
 */
object LearnContent {
    const val PART_1_ID = "part_1"
    const val TARGET_FILE_INDEX = 4 // file 'e'

    val part1 = LearnPart(
        id = PART_1_ID,
        titleHindi = "भाग 1: शतरंज और बोर्ड",
        titleEnglish = "Part 1: Chess and the Board"
    )

    val parts: List<LearnPart> = listOf(part1)

    val part1ParagraphsHindi: List<String> = listOf(
        "शतरंज दो खिलाड़ियों का खेल है। यह चौंसठ खानों वाले बोर्ड पर खेला जाता है।",
        "बोर्ड आठ फाइल और आठ रैंक से मिलकर बनता है।",
        "फाइलें खड़ी लाइनें होती हैं। ये आठ हैं, और इनके नाम ए से एच तक हैं। गिनती बाईं तरफ से शुरू होती है।",
        "रैंकें आड़ी लाइनें होती हैं। ये भी आठ हैं, और इनके नाम एक से आठ तक हैं। गिनती उस तरफ से शुरू होती है जिधर हम बैठे हैं।",
        "हर खाने का अपना नाम होता है। नाम में पहले फाइल आती है, फिर रैंक। जैसे ई चार।",
        "बोर्ड के चार कोने याद रखो। बाईं तरफ नीचे ए एक। दाईं तरफ नीचे एच एक। बाईं तरफ ऊपर ए आठ। दाईं तरफ ऊपर एच आठ।",
        "खेल का मकसद है सामने वाले का राजा शह और मात में फँसाना।"
    )

    val part1ParagraphsEnglish: List<String> = listOf(
        "Chess is a game for two players. It is played on a board of sixty four squares.",
        "The board is made of eight files and eight ranks.",
        "Files are the vertical lines. There are eight of them, named a to h, counting from the left.",
        "Ranks are the horizontal lines. There are eight of them, named one to eight, counting from your side.",
        "Every square has a name. The file comes first, then the rank. For example, e four.",
        "Remember the four corners. Bottom left is a one. Bottom right is h one. Top left is a eight. Top right is h eight.",
        "The aim of the game is to trap the opponent's king in checkmate."
    )

    val part1Questions: List<LearnQuizQuestion> = listOf(
        LearnQuizQuestion(
            promptHindi = "बोर्ड पर कितनी फाइलें होती हैं?",
            promptEnglish = "How many files are on the board?",
            optionsHindi = listOf("आठ", "छह", "दस"),
            optionsEnglish = listOf("Eight", "Six", "Ten"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "ई चार में पहले क्या आता है?",
            promptEnglish = "In e four, what comes first?",
            optionsHindi = listOf("फाइल", "रैंक"),
            optionsEnglish = listOf("File", "Rank"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "बाईं तरफ नीचे वाला कोना कौन सा है?",
            promptEnglish = "Which corner is at the bottom left?",
            optionsHindi = listOf("ए एक", "एच एक", "ए आठ"),
            optionsEnglish = listOf("a one", "h one", "a eight"),
            correctIndex = 0
        )
    )

    fun tabPlayLabel(): String = "Play"
    fun tabLearnLabel(): String = "Learn"

    fun learnHeading(lang: AppLanguage): String = if (lang.isHindi) "सीखें" else "Learn"

    fun backLabel(lang: AppLanguage): String = if (lang.isHindi) "वापस" else "Back"

    fun listenButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "सुनो" else "Listen"

    fun practiceButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "अभ्यास" else "Practice"

    fun nextButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "अगला" else "Next"

    fun lessonParagraphs(lang: AppLanguage): List<String> =
        if (lang.isHindi) part1ParagraphsHindi else part1ParagraphsEnglish

    fun lessonSpeechParts(lang: AppLanguage): List<String> =
        listOf(part1.title(lang)) + lessonParagraphs(lang)

    fun quizProgressLabel(index: Int, total: Int, lang: AppLanguage): String =
        if (lang.isHindi) "सवाल ${index + 1} / $total" else "Question ${index + 1} of $total"

    fun quizQuestionSpeechParts(question: LearnQuizQuestion, lang: AppLanguage): List<String> {
        val optionsLine = if (lang.isHindi) {
            "विकल्प: " + question.options(lang).joinToString(", ")
        } else {
            "Options: " + question.options(lang).joinToString(", ")
        }
        return listOf(question.prompt(lang), optionsLine)
    }

    fun quizWrongFeedback(question: LearnQuizQuestion, lang: AppLanguage): String {
        val answer = question.correctAnswer(lang)
        return if (lang.isHindi) {
            "सही जवाब है $answer। फिर से कोशिश करो।"
        } else {
            "The right answer is $answer. Try again."
        }
    }

    fun quizCorrectPraise(lang: AppLanguage): String =
        if (lang.isHindi) "शाबाश! बिल्कुल सही।" else "Well done! That is right."

    fun boardPrompt(lang: AppLanguage): String =
        if (lang.isHindi) "ई फाइल पर क्लिक करो।" else "Click on the e file."

    private val ENGLISH_RANKS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight")

    private fun squareSpokenEnglishWords(square: Square): String =
        "${square.fileChar} ${ENGLISH_RANKS[square.rank]}"

    fun emptySquareLabel(square: Square, lang: AppLanguage): String =
        if (lang.isHindi) {
            "${ChessStrings.squareSpokenHindiWords(square)}, खाली"
        } else {
            "${squareSpokenEnglishWords(square)}, empty"
        }

    fun boardCorrectFeedback(square: Square, lang: AppLanguage): String {
        val sqName = if (lang.isHindi) {
            ChessStrings.squareSpokenHindiWords(square)
        } else {
            squareSpokenEnglishWords(square)
        }
        return if (lang.isHindi) {
            "शाबाश! $sqName ई फाइल पर है।"
        } else {
            "Well done! $sqName is on the e file."
        }
    }

    fun boardWrongFeedback(square: Square, lang: AppLanguage): String {
        val sqName = if (lang.isHindi) {
            ChessStrings.squareSpokenHindiWords(square)
        } else {
            squareSpokenEnglishWords(square)
        }
        return if (lang.isHindi) {
            "यह $sqName है। ई फाइल पर क्लिक करो।"
        } else {
            "That is $sqName. Click on the e file."
        }
    }
}
