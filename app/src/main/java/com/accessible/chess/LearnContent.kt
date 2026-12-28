package com.accessible.chess

import kotlin.random.Random

/** Metadata and lesson content for a Learn tab chapter/part. */
data class LearnPart(
    val id: String,
    val titleHindi: String,
    val titleEnglish: String,
    val paragraphsHindi: List<String>,
    val paragraphsEnglish: List<String>,
    val questionPool: List<LearnQuizQuestion>,
    val practiceQuestionCount: Int
) {
    fun title(lang: AppLanguage): String = if (lang.isHindi) titleHindi else titleEnglish

    fun paragraphs(lang: AppLanguage): List<String> =
        if (lang.isHindi) paragraphsHindi else paragraphsEnglish

    fun speechParts(lang: AppLanguage): List<String> =
        listOf(title(lang)) + paragraphs(lang)
}

/** A single multiple-choice question in a chapter's question pool (always 4 options). */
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

    fun shuffledOptions(random: Random = Random.Default): LearnShuffledQuestion {
        val indices = optionsHindi.indices.toList().shuffled(random)
        return LearnShuffledQuestion(
            promptHindi = promptHindi,
            promptEnglish = promptEnglish,
            optionsHindi = indices.map { optionsHindi[it] },
            optionsEnglish = indices.map { optionsEnglish[it] },
            correctIndex = indices.indexOf(correctIndex)
        )
    }
}

/** A drawn quiz question with its answer options already shuffled for the current attempt. */
data class LearnShuffledQuestion(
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
 * Exact Hindi and English copy for the Learn tab (Part 1: Chess and the Board, Part 2: The Pawn).
 * Visible text and spoken text both read from [AppLanguage] so speech always matches
 * the app's selected announcement language.
 */
object LearnContent {
    const val PART_1_ID = "part_1"
    const val PART_2_ID = "part_2"
    const val TARGET_FILE_INDEX = 4 // file 'e'
    val PART_2_PAWN_START = Square(rank = 1, file = 4) // e2
    val PART_2_PAWN_TARGET = Square(rank = 2, file = 4) // e3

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
            optionsHindi = listOf("आठ", "छह", "दस", "चार"),
            optionsEnglish = listOf("Eight", "Six", "Ten", "Four"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "ई चार में पहले क्या आता है?",
            promptEnglish = "In e four, what comes first?",
            optionsHindi = listOf("फाइल", "रैंक", "कोना", "मोहरा"),
            optionsEnglish = listOf("File", "Rank", "Corner", "Piece"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "बाईं तरफ नीचे वाला कोना कौन सा है?",
            promptEnglish = "Which corner is at the bottom left?",
            optionsHindi = listOf("ए एक", "एच एक", "ए आठ", "एच आठ"),
            optionsEnglish = listOf("a one", "h one", "a eight", "h eight"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "बोर्ड पर कुल कितने खाने होते हैं?",
            promptEnglish = "How many squares are on the board in total?",
            optionsHindi = listOf("चौंसठ", "बत्तीस", "अड़तालीस", "छत्तीस"),
            optionsEnglish = listOf("Sixty four", "Thirty two", "Forty eight", "Thirty six"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "रैंकें कैसी लाइनें होती हैं?",
            promptEnglish = "What kind of lines are ranks?",
            optionsHindi = listOf("आड़ी", "खड़ी", "तिरछी", "गोल"),
            optionsEnglish = listOf("Horizontal", "Vertical", "Diagonal", "Curved"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "दाईं तरफ ऊपर वाला कोना कौन सा है?",
            promptEnglish = "Which corner is at the top right?",
            optionsHindi = listOf("एच आठ", "ए आठ", "एच एक", "ए एक"),
            optionsEnglish = listOf("h eight", "a eight", "h one", "a one"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "खेल का मकसद क्या है?",
            promptEnglish = "What is the aim of the game?",
            optionsHindi = listOf(
                "सामने वाले का राजा शह और मात में फँसाना",
                "सभी प्यादे बचाना",
                "बोर्ड के चारों कोने पकड़ना",
                "अपने सारे मोहरे हटाना"
            ),
            optionsEnglish = listOf(
                "Trap the opponent's king in checkmate",
                "Save all your pawns",
                "Control all four corners",
                "Remove all your pieces"
            ),
            correctIndex = 0
        )
    )

    val part2ParagraphsHindi: List<String> = listOf(
        "हर खिलाड़ी के पास आठ प्यादे होते हैं।",
        "प्यादा सीधा आगे एक खाना चलता है। पीछे नहीं चलता।",
        "अपनी पहली चाल में प्यादा दो खाने भी आगे जा सकता है।",
        "प्यादा आड़ा या तिरछा नहीं चलता।",
        "प्यादा तिरछे आगे एक खाने पर बैठे मोहरे को मारता है।",
        "प्यादा कभी पीछे नहीं जाता, न चलकर, न मारकर।",
        "आखिरी रैंक तक पहुँचने पर प्यादा बदल जाता है। उसे रानी, हाथी, ऊँट या वज़ीर बना सकते हैं।"
    )

    val part2ParagraphsEnglish: List<String> = listOf(
        "Each player has eight pawns.",
        "A pawn moves straight forward one square. It never moves backwards.",
        "On its first move, a pawn may move two squares forward.",
        "A pawn does not move sideways or diagonally.",
        "A pawn captures a piece that is one square diagonally in front of it.",
        "A pawn never moves or captures backwards.",
        "When a pawn reaches the last rank, it changes into a queen, rook, bishop or knight."
    )

    val part2Questions: List<LearnQuizQuestion> = listOf(
        LearnQuizQuestion(
            promptHindi = "हर खिलाड़ी के पास कितने प्यादे होते हैं?",
            promptEnglish = "How many pawns does each player have?",
            optionsHindi = listOf("आठ", "छह", "चार", "दो"),
            optionsEnglish = listOf("Eight", "Six", "Four", "Two"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "प्यादा सामान्य चाल में कैसे चलता है?",
            promptEnglish = "How does a pawn normally move?",
            optionsHindi = listOf(
                "सीधा आगे एक खाना",
                "तिरछा आगे एक खाना",
                "आड़ा एक खाना",
                "सीधा पीछे एक खाना"
            ),
            optionsEnglish = listOf(
                "Straight forward one square",
                "Diagonally forward one square",
                "Sideways one square",
                "Straight backwards one square"
            ),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "अपनी पहली चाल में प्यादा आगे कितने खाने जा सकता है?",
            promptEnglish = "On its first move, how many squares forward may a pawn move?",
            optionsHindi = listOf("दो खाने", "तीन खाने", "चार खाने", "पाँच खाने"),
            optionsEnglish = listOf("Two squares", "Three squares", "Four squares", "Five squares"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "प्यादा सामने वाले मोहरे को कैसे मारता है?",
            promptEnglish = "How does a pawn capture an opponent's piece?",
            optionsHindi = listOf(
                "तिरछे आगे एक खाने पर",
                "सीधा आगे एक खाने पर",
                "आड़ा एक खाने पर",
                "पीछे तिरछे एक खाने पर"
            ),
            optionsEnglish = listOf(
                "One square diagonally in front",
                "One square straight ahead",
                "One square sideways",
                "One square diagonally backwards"
            ),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "क्या प्यादा पीछे चल या मार सकता है?",
            promptEnglish = "Can a pawn move or capture backwards?",
            optionsHindi = listOf("कभी नहीं", "हमेशा", "केवल पहली चाल में", "केवल मारते समय"),
            optionsEnglish = listOf("Never", "Always", "Only on its first move", "Only when capturing"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "क्या प्यादा आड़ा या तिरछा चलता है?",
            promptEnglish = "Does a pawn move sideways or diagonally?",
            optionsHindi = listOf("नहीं", "केवल आड़ा", "केवल तिरछा", "दोनों"),
            optionsEnglish = listOf("No", "Only sideways", "Only diagonally", "Both"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "आखिरी रैंक तक पहुँचने पर प्यादे का क्या होता है?",
            promptEnglish = "What happens when a pawn reaches the last rank?",
            optionsHindi = listOf(
                "वह बदल जाता है",
                "वह बोर्ड से हट जाता है",
                "वह पीछे लौटता है",
                "खेल रुक जाता है"
            ),
            optionsEnglish = listOf(
                "It changes into another piece",
                "It is removed from the board",
                "It moves backwards",
                "The game stops"
            ),
            correctIndex = 0
        )
    )

    val part1 = LearnPart(
        id = PART_1_ID,
        titleHindi = "भाग 1: शतरंज और बोर्ड",
        titleEnglish = "Part 1: Chess and the Board",
        paragraphsHindi = part1ParagraphsHindi,
        paragraphsEnglish = part1ParagraphsEnglish,
        questionPool = part1Questions,
        practiceQuestionCount = 3
    )

    val part2 = LearnPart(
        id = PART_2_ID,
        titleHindi = "भाग 2: प्यादा",
        titleEnglish = "Part 2: The Pawn",
        paragraphsHindi = part2ParagraphsHindi,
        paragraphsEnglish = part2ParagraphsEnglish,
        questionPool = part2Questions,
        practiceQuestionCount = 4
    )

    val parts: List<LearnPart> = listOf(part1, part2)

    fun partById(partId: String): LearnPart =
        parts.firstOrNull { it.id == partId } ?: part1

    /**
     * Draws unique questions at random from [part]'s pool and shuffles the four answer options
     * of each drawn question. Avoids repeating the exact [previousPrompts] sequence when possible.
     */
    fun buildShuffledPracticeQuiz(
        part: LearnPart,
        previousPrompts: List<String> = emptyList(),
        random: Random = Random.Default
    ): List<LearnShuffledQuestion> {
        val count = part.practiceQuestionCount.coerceAtMost(part.questionPool.size)
        var picked = part.questionPool.shuffled(random).take(count)
        if (previousPrompts.isNotEmpty() && part.questionPool.size > 1) {
            var attempts = 0
            while (attempts < 8 && picked.map { it.promptEnglish } == previousPrompts) {
                picked = part.questionPool.shuffled(random).take(count)
                attempts++
            }
            if (picked.map { it.promptEnglish } == previousPrompts && picked.size > 1) {
                picked = picked.drop(1) + picked.first()
            }
        }
        return picked.map { it.shuffledOptions(random) }
    }

    fun tabPlayLabel(): String = "Play"
    fun tabLearnLabel(): String = "Learn"

    fun learnHeading(lang: AppLanguage): String = if (lang.isHindi) "सीखें" else "Learn"

    fun backLabel(lang: AppLanguage): String = if (lang.isHindi) "वापस" else "Back"

    fun listenButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "सुनो" else "Listen"

    fun practiceButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "अभ्यास" else "Practice"

    fun nextButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "अगला" else "Next"

    fun lessonParagraphs(lang: AppLanguage): List<String> = part1.paragraphs(lang)

    fun lessonSpeechParts(lang: AppLanguage): List<String> = part1.speechParts(lang)

    fun quizProgressLabel(index: Int, total: Int, lang: AppLanguage): String =
        if (lang.isHindi) "सवाल ${index + 1} / $total" else "Question ${index + 1} of $total"

    fun quizQuestionSpeechParts(question: LearnShuffledQuestion, lang: AppLanguage): List<String> {
        val optionsLine = if (lang.isHindi) {
            "विकल्प: " + question.options(lang).joinToString(", ")
        } else {
            "Options: " + question.options(lang).joinToString(", ")
        }
        return listOf(question.prompt(lang), optionsLine)
    }

    fun quizWrongFeedback(question: LearnShuffledQuestion, lang: AppLanguage): String {
        val answer = question.correctAnswer(lang)
        return if (lang.isHindi) {
            "सही जवाब है $answer। फिर से कोशिश करो।"
        } else {
            "The right answer is $answer. Try again."
        }
    }

    fun quizCorrectPraise(lang: AppLanguage): String =
        if (lang.isHindi) "शाबाश! बिल्कुल सही।" else "Well done! That is right."

    fun boardPrompt(lang: AppLanguage): String = boardPrompt(PART_1_ID, lang)

    fun boardPrompt(partId: String, lang: AppLanguage): String = when (partId) {
        PART_2_ID -> if (lang.isHindi) {
            "प्यादे को एक खाना आगे बढ़ाओ।"
        } else {
            "Move the pawn one square forward."
        }
        else -> if (lang.isHindi) {
            "ई फाइल पर क्लिक करो।"
        } else {
            "Click on the e file."
        }
    }

    fun squarePiece(partId: String, square: Square, isComplete: Boolean): Piece? {
        if (partId != PART_2_ID) return null
        val pawnSquare = if (isComplete) PART_2_PAWN_TARGET else PART_2_PAWN_START
        return if (square == pawnSquare) Piece(PieceColor.WHITE, PieceType.PAWN) else null
    }

    fun isBoardTarget(partId: String, square: Square): Boolean = when (partId) {
        PART_2_ID -> square == PART_2_PAWN_TARGET
        else -> square.file == TARGET_FILE_INDEX
    }

    private val ENGLISH_RANKS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight")

    private fun squareSpokenEnglishWords(square: Square): String =
        "${square.fileChar} ${ENGLISH_RANKS[square.rank]}"

    private fun squareSpokenName(square: Square, lang: AppLanguage): String =
        if (lang.isHindi) ChessStrings.squareSpokenHindiWords(square) else squareSpokenEnglishWords(square)

    fun emptySquareLabel(square: Square, lang: AppLanguage): String =
        if (lang.isHindi) {
            "${squareSpokenName(square, lang)}, खाली"
        } else {
            "${squareSpokenName(square, lang)}, empty"
        }

    fun squareLabel(partId: String, square: Square, isComplete: Boolean, lang: AppLanguage): String {
        val piece = squarePiece(partId, square, isComplete)
        return if (piece != null) {
            if (lang.isHindi) {
                "${squareSpokenName(square, lang)}, सफ़ेद प्यादा"
            } else {
                "${squareSpokenName(square, lang)}, white pawn"
            }
        } else {
            emptySquareLabel(square, lang)
        }
    }

    fun boardCorrectFeedback(square: Square, lang: AppLanguage): String =
        boardCorrectFeedback(PART_1_ID, square, lang)

    fun boardCorrectFeedback(partId: String, square: Square, lang: AppLanguage): String {
        val sqName = squareSpokenName(square, lang)
        return when (partId) {
            PART_2_ID -> if (lang.isHindi) {
                "शाबाश! प्यादा $sqName पर आगे बढ़ गया।"
            } else {
                "Well done! The pawn moved forward to $sqName."
            }
            else -> if (lang.isHindi) {
                "शाबाश! $sqName ई फाइल पर है।"
            } else {
                "Well done! $sqName is on the e file."
            }
        }
    }

    fun boardWrongFeedback(square: Square, lang: AppLanguage): String =
        boardWrongFeedback(PART_1_ID, square, lang)

    fun boardWrongFeedback(partId: String, square: Square, lang: AppLanguage): String {
        val sqName = squareSpokenName(square, lang)
        return when (partId) {
            PART_2_ID -> if (lang.isHindi) {
                "यह $sqName है। प्यादा सीधा आगे एक खाना चलता है।"
            } else {
                "That is $sqName. The pawn moves straight forward one square."
            }
            else -> if (lang.isHindi) {
                "यह $sqName है। ई फाइल पर क्लिक करो।"
            } else {
                "That is $sqName. Click on the e file."
            }
        }
    }
}
