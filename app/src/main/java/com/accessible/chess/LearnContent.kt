package com.accessible.chess

import kotlin.math.abs
import kotlin.random.Random

/** Kind of board practical used in Learn chapters. */
enum class LearnPracticalKind {
    /** Chapter 1: empty 8x8 board where tapping the requested file/rank/corner completes it. */
    EMPTY_BOARD_TAP,
    /** Chapters 2-6: full playable board (no Hint, no Show Moves) where moving/capturing/promoting a piece completes it. */
    FULL_BOARD_MOVE
}

/** Identifier for a Learn practical task inside a chapter's pool. */
enum class LearnPracticalTaskId {
    // Chapter 1 (empty board)
    FIND_E_FILE,
    FIND_A1_CORNER,
    FIND_H8_CORNER,
    FIND_RANK_4,
    // Chapter 2 (pawn move, two-square push, capture, promotion)
    PAWN_ANY_ONE_STEP,
    PAWN_TWO_SQUARE_FIRST_MOVE,
    PAWN_CAPTURE,
    PAWN_PROMOTION,
    // Chapter 3 (prepared knight positions: move and capture)
    KNIGHT_ANY_MOVE_B1,
    KNIGHT_CAPTURE_F3,
    KNIGHT_ANY_MOVE_G1,
    KNIGHT_CAPTURE_D4,
    // Chapter 4 (prepared rook positions: move and capture)
    ROOK_ANY_MOVE_A1,
    ROOK_CAPTURE_A1_A5,
    ROOK_ANY_MOVE_H1,
    ROOK_CAPTURE_H1_D1,
    // Chapter 5 (prepared bishop positions: move and capture)
    BISHOP_MOVE_C1,
    BISHOP_CAPTURE_C1_F4,
    BISHOP_MOVE_F1,
    BISHOP_CAPTURE_F1_C4,
    // Chapter 6 (prepared queen positions: move and capture)
    QUEEN_MOVE_D1,
    QUEEN_CAPTURE_D1_D6,
    QUEEN_MOVE_E4,
    QUEEN_CAPTURE_D1_H5
}

/** Definition of a single practical task in a chapter's pool. */
data class LearnPracticalTask(
    val id: LearnPracticalTaskId,
    val partId: String,
    val kind: LearnPracticalKind,
    val promptHindi: String,
    val promptEnglish: String,
    val requiredPieceType: PieceType? = null,
    val requiresCapture: Boolean = false,
    val requiresPromotion: Boolean = false
) {
    fun prompt(lang: AppLanguage): String = if (lang.isHindi) promptHindi else promptEnglish

    fun initialBoardState(): ChessState = when (id) {
        LearnPracticalTaskId.FIND_E_FILE,
        LearnPracticalTaskId.FIND_A1_CORNER,
        LearnPracticalTaskId.FIND_H8_CORNER,
        LearnPracticalTaskId.FIND_RANK_4 -> ChessEngine.createState(emptyMap()).copy(status = GameStatus.Active)

        LearnPracticalTaskId.PAWN_ANY_ONE_STEP,
        LearnPracticalTaskId.PAWN_TWO_SQUARE_FIRST_MOVE -> ChessEngine.initialState()

        LearnPracticalTaskId.PAWN_CAPTURE -> createActiveCustomState(
            mapOf(
                Square(3, 4) to Piece(PieceColor.WHITE, PieceType.PAWN), // e4
                Square(4, 3) to Piece(PieceColor.BLACK, PieceType.PAWN)  // d5
            )
        )

        LearnPracticalTaskId.PAWN_PROMOTION -> createActiveCustomState(
            mapOf(
                Square(6, 7) to Piece(PieceColor.WHITE, PieceType.PAWN)  // h7 -> h8 empty
            )
        )

        LearnPracticalTaskId.KNIGHT_ANY_MOVE_B1 -> createActiveCustomState(
            mapOf(
                Square(0, 1) to Piece(PieceColor.WHITE, PieceType.KNIGHT), // b1
                Square(1, 3) to Piece(PieceColor.WHITE, PieceType.PAWN),   // d2
                Square(4, 3) to Piece(PieceColor.BLACK, PieceType.PAWN)    // d5
            )
        )

        LearnPracticalTaskId.KNIGHT_CAPTURE_F3 -> createActiveCustomState(
            mapOf(
                Square(2, 5) to Piece(PieceColor.WHITE, PieceType.KNIGHT), // f3
                Square(4, 4) to Piece(PieceColor.BLACK, PieceType.PAWN)    // e5
            )
        )

        LearnPracticalTaskId.KNIGHT_ANY_MOVE_G1 -> createActiveCustomState(
            mapOf(
                Square(0, 6) to Piece(PieceColor.WHITE, PieceType.KNIGHT), // g1
                Square(1, 4) to Piece(PieceColor.WHITE, PieceType.PAWN),   // e2
                Square(4, 4) to Piece(PieceColor.BLACK, PieceType.PAWN)    // e5
            )
        )

        LearnPracticalTaskId.KNIGHT_CAPTURE_D4 -> createActiveCustomState(
            mapOf(
                Square(3, 3) to Piece(PieceColor.WHITE, PieceType.KNIGHT), // d4
                Square(5, 4) to Piece(PieceColor.BLACK, PieceType.PAWN)    // e6
            )
        )

        LearnPracticalTaskId.ROOK_ANY_MOVE_A1 -> createActiveCustomState(
            mapOf(
                Square(0, 0) to Piece(PieceColor.WHITE, PieceType.ROOK)    // a1
            )
        )

        LearnPracticalTaskId.ROOK_CAPTURE_A1_A5 -> createActiveCustomState(
            mapOf(
                Square(0, 0) to Piece(PieceColor.WHITE, PieceType.ROOK),   // a1
                Square(4, 0) to Piece(PieceColor.BLACK, PieceType.PAWN)    // a5
            )
        )

        LearnPracticalTaskId.ROOK_ANY_MOVE_H1 -> createActiveCustomState(
            mapOf(
                Square(0, 7) to Piece(PieceColor.WHITE, PieceType.ROOK),   // h1
                Square(3, 2) to Piece(PieceColor.WHITE, PieceType.PAWN)    // c4 (off h file & 1st rank)
            )
        )

        LearnPracticalTaskId.ROOK_CAPTURE_H1_D1 -> createActiveCustomState(
            mapOf(
                Square(0, 7) to Piece(PieceColor.WHITE, PieceType.ROOK),   // h1
                Square(0, 3) to Piece(PieceColor.BLACK, PieceType.PAWN)    // d1
            )
        )

        LearnPracticalTaskId.BISHOP_MOVE_C1 -> createActiveCustomState(
            mapOf(
                Square(0, 2) to Piece(PieceColor.WHITE, PieceType.BISHOP)  // c1
            )
        )

        LearnPracticalTaskId.BISHOP_CAPTURE_C1_F4 -> createActiveCustomState(
            mapOf(
                Square(0, 2) to Piece(PieceColor.WHITE, PieceType.BISHOP), // c1
                Square(3, 5) to Piece(PieceColor.BLACK, PieceType.PAWN)    // f4
            )
        )

        LearnPracticalTaskId.BISHOP_MOVE_F1 -> createActiveCustomState(
            mapOf(
                Square(0, 5) to Piece(PieceColor.WHITE, PieceType.BISHOP), // f1
                Square(1, 0) to Piece(PieceColor.WHITE, PieceType.PAWN)    // a2 (off diagonal)
            )
        )

        LearnPracticalTaskId.BISHOP_CAPTURE_F1_C4 -> createActiveCustomState(
            mapOf(
                Square(0, 5) to Piece(PieceColor.WHITE, PieceType.BISHOP), // f1
                Square(3, 2) to Piece(PieceColor.BLACK, PieceType.PAWN)    // c4
            )
        )

        LearnPracticalTaskId.QUEEN_MOVE_D1 -> createActiveCustomState(
            mapOf(
                Square(0, 3) to Piece(PieceColor.WHITE, PieceType.QUEEN)   // d1
            )
        )

        LearnPracticalTaskId.QUEEN_CAPTURE_D1_D6 -> createActiveCustomState(
            mapOf(
                Square(0, 3) to Piece(PieceColor.WHITE, PieceType.QUEEN),  // d1
                Square(5, 3) to Piece(PieceColor.BLACK, PieceType.PAWN)    // d6
            )
        )

        LearnPracticalTaskId.QUEEN_MOVE_E4 -> createActiveCustomState(
            mapOf(
                Square(3, 4) to Piece(PieceColor.WHITE, PieceType.QUEEN),  // e4
                Square(1, 0) to Piece(PieceColor.WHITE, PieceType.PAWN)    // a2 (off queen lines)
            )
        )

        LearnPracticalTaskId.QUEEN_CAPTURE_D1_H5 -> createActiveCustomState(
            mapOf(
                Square(0, 3) to Piece(PieceColor.WHITE, PieceType.QUEEN),  // d1
                Square(4, 7) to Piece(PieceColor.BLACK, PieceType.PAWN)    // h5
            )
        )
    }

    private fun createActiveCustomState(pieces: Map<Square, Piece>): ChessState {
        val board = MutableList<Piece?>(64) { null }
        for ((sq, piece) in pieces) {
            board[sq.index] = piece
        }
        return ChessState(
            board = board.toList(),
            turn = PieceColor.WHITE,
            castlingRights = CastlingRights(false, false, false, false),
            status = GameStatus.Active
        )
    }
}

/** One item inside a shuffled Learn practice attempt (either a quiz question or a practical task). */
sealed interface LearnPracticeItem {
    val signatureKey: String

    data class Quiz(val question: LearnShuffledQuestion) : LearnPracticeItem {
        override val signatureKey: String get() = "q:${question.promptEnglish}"
    }

    data class Practical(val task: LearnPracticalTask) : LearnPracticeItem {
        override val signatureKey: String get() = "p:${task.id.name}"
    }
}

/** Result of checking a legal move played during a full-board Learn practical. */
sealed interface LearnMoveValidationResult {
    data class Success(val message: String) : LearnMoveValidationResult
    data class RetryTakeBack(val message: String) : LearnMoveValidationResult
}

/** Metadata and lesson content for a Learn tab chapter/part. */
data class LearnPart(
    val id: String,
    val titleHindi: String,
    val titleEnglish: String,
    val paragraphsHindi: List<String>,
    val paragraphsEnglish: List<String>,
    val questionPool: List<LearnQuizQuestion>,
    val practicalPool: List<LearnPracticalTask>,
    val practiceQuestionCount: Int
) {
    fun title(lang: AppLanguage): String = if (lang.isHindi) titleHindi else titleEnglish

    fun paragraphs(lang: AppLanguage): List<String> =
        if (lang.isHindi) paragraphsHindi else paragraphsEnglish

    fun speechParts(lang: AppLanguage): List<String> =
        listOf(titleEnglish) + paragraphs(lang)
}

/** A section grouping multiple Learn chapters under a fixed English title. */
data class LearnSection(
    val id: String,
    val titleEnglish: String,
    val partIds: List<String>
) {
    fun parts(): List<LearnPart> = partIds.map { LearnContent.partById(it) }
}

/** One top-level row displayed on the Learn tab (either a standalone chapter or a section). */
sealed interface LearnTabEntry {
    data class Chapter(val part: LearnPart) : LearnTabEntry
    data class Section(val section: LearnSection) : LearnTabEntry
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
 * Exact Hindi and English copy and randomized practice builders for all Learn chapters:
 * Part 1: Chess and the Board
 * Part 2: The Pawn
 * Part 3: The Knight
 * Part 4: The Rook
 * Part 5: The Bishop
 * Part 6: The Queen
 */
object LearnContent {
    const val PART_1_ID = "part_1"
    const val PART_2_ID = "part_2"
    const val PART_3_ID = "part_3"
    const val PART_4_ID = "part_4"
    const val PART_5_ID = "part_5"
    const val PART_6_ID = "part_6"
    const val TARGET_FILE_INDEX = 4 // file 'e'
    val PART_2_PAWN_START = Square(rank = 1, file = 4) // e2
    val PART_2_PAWN_TARGET = Square(rank = 2, file = 4) // e3

    // ------------------------------------------------------------------------
    // Chapter 1: Chess and the Board
    // ------------------------------------------------------------------------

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

    val part1Practicals: List<LearnPracticalTask> = listOf(
        LearnPracticalTask(
            id = LearnPracticalTaskId.FIND_E_FILE,
            partId = PART_1_ID,
            kind = LearnPracticalKind.EMPTY_BOARD_TAP,
            promptHindi = "ई फाइल पर क्लिक करो।",
            promptEnglish = "Click on the e file."
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.FIND_A1_CORNER,
            partId = PART_1_ID,
            kind = LearnPracticalKind.EMPTY_BOARD_TAP,
            promptHindi = "ए एक कोने पर क्लिक करो।",
            promptEnglish = "Click on the a one corner."
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.FIND_H8_CORNER,
            partId = PART_1_ID,
            kind = LearnPracticalKind.EMPTY_BOARD_TAP,
            promptHindi = "एच आठ कोने पर क्लिक करो।",
            promptEnglish = "Click on the h eight corner."
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.FIND_RANK_4,
            partId = PART_1_ID,
            kind = LearnPracticalKind.EMPTY_BOARD_TAP,
            promptHindi = "चौथी रैंक के किसी खाने पर क्लिक करो।",
            promptEnglish = "Click on any square on rank four."
        )
    )

    // ------------------------------------------------------------------------
    // Chapter 2: The Pawn
    // ------------------------------------------------------------------------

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

    val part2Practicals: List<LearnPracticalTask> = listOf(
        LearnPracticalTask(
            id = LearnPracticalTaskId.PAWN_ANY_ONE_STEP,
            partId = PART_2_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "कोई भी प्यादा एक खाना आगे बढ़ाओ।",
            promptEnglish = "Move any pawn one square forward.",
            requiredPieceType = PieceType.PAWN
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.PAWN_TWO_SQUARE_FIRST_MOVE,
            partId = PART_2_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "कोई भी प्यादा दो खाने आगे बढ़ाओ।",
            promptEnglish = "Move any pawn two squares forward.",
            requiredPieceType = PieceType.PAWN
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.PAWN_CAPTURE,
            partId = PART_2_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "e4 वाले प्यादे से कैप्चर करो।",
            promptEnglish = "Capture with the pawn on e4.",
            requiredPieceType = PieceType.PAWN,
            requiresCapture = true
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.PAWN_PROMOTION,
            partId = PART_2_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "h7 वाले प्यादे को h8 पर ले आकर ऊँट, हाथी, रानी या घोड़ा में से किसी एक में बदलिए।",
            promptEnglish = "Take the pawn on h7 to h8 and change it into a bishop, rook, queen or knight.",
            requiredPieceType = PieceType.PAWN,
            requiresPromotion = true
        )
    )

    // ------------------------------------------------------------------------
    // Chapter 3: The Knight
    // ------------------------------------------------------------------------

    val part3ParagraphsHindi: List<String> = listOf(
        "घोड़ा अंग्रेज़ी के एल के आकार में चलता है।",
        "पहले दो खाने सीधे, फिर एक खाना बगल में। या पहले एक खाना सीधे, फिर दो खाने बगल में।",
        "घोड़ा हमेशा दूसरे रंग के खाने पर पहुँचता है।",
        "घोड़ा अकेला मोहरा है जो दूसरे मोहरों के ऊपर से कूद सकता है।",
        "शुरू में हर तरफ दो घोड़े होते हैं, बी और जी फाइल पर।"
    )

    val part3ParagraphsEnglish: List<String> = listOf(
        "A knight moves in the shape of the letter L.",
        "Two squares in one direction, then one square to the side. Or one square in one direction, then two to the side.",
        "A knight always lands on a square of the other colour.",
        "The knight is the only piece that can jump over other pieces.",
        "Each side starts with two knights, on the b and g files."
    )

    val part3Questions: List<LearnQuizQuestion> = listOf(
        LearnQuizQuestion(
            promptHindi = "घोड़ा किस आकार में चलता है?",
            promptEnglish = "In what shape does a knight move?",
            optionsHindi = listOf("अंग्रेज़ी के एल के आकार में", "सीधी लाइन में", "तिरछी लाइन में", "एक खाना चारों तरफ"),
            optionsEnglish = listOf("In the shape of the letter L", "In a straight line", "In a diagonal line", "One square any way"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "कौन सा अकेला मोहरा दूसरे मोहरों के ऊपर से कूद सकता है?",
            promptEnglish = "Which is the only piece that can jump over other pieces?",
            optionsHindi = listOf("घोड़ा", "हाथी", "ऊँट", "प्यादा"),
            optionsEnglish = listOf("Knight", "Rook", "Bishop", "Pawn"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "घोड़ा चलने के बाद किस रंग के खाने पर पहुँचता है?",
            promptEnglish = "What colour square does a knight land on after moving?",
            optionsHindi = listOf("हमेशा दूसरे रंग के खाने पर", "हमेशा उसी रंग के खाने पर", "हमेशा सफ़ेद खाने पर", "हमेशा काले खाने पर"),
            optionsEnglish = listOf("Always the other colour", "Always the same colour", "Always a light square", "Always a dark square"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "शुरू में हर तरफ कितने घोड़े होते हैं?",
            promptEnglish = "How many knights does each side start with?",
            optionsHindi = listOf("दो", "एक", "चार", "आठ"),
            optionsEnglish = listOf("Two", "One", "Four", "Eight"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "शुरू में घोड़े किन फाइलों पर रखे जाते हैं?",
            promptEnglish = "On which files do knights start?",
            optionsHindi = listOf("बी और जी फाइल पर", "ए और एच फाइल पर", "सी और एफ़ फाइल पर", "डी और ई फाइल पर"),
            optionsEnglish = listOf("b and g files", "a and h files", "c and f files", "d and e files"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "घोड़े की चाल क्या होती है?",
            promptEnglish = "Which step pattern describes a knight move?",
            optionsHindi = listOf(
                "दो खाने सीधे, फिर एक खाना बगल में",
                "दो खाने सीधे, फिर दो खाने बगल में",
                "एक खाना सीधा, फिर एक खाना बगल में",
                "तीन खाने सीधे"
            ),
            optionsEnglish = listOf(
                "Two squares one way, then one to the side",
                "Two squares one way, then two to the side",
                "One square one way, then one to the side",
                "Three squares straight"
            ),
            correctIndex = 0
        )
    )

    val part3Practicals: List<LearnPracticalTask> = listOf(
        LearnPracticalTask(
            id = LearnPracticalTaskId.KNIGHT_ANY_MOVE_B1,
            partId = PART_3_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "b1 वाले घोड़े को चलाओ।",
            promptEnglish = "Move the knight on b1.",
            requiredPieceType = PieceType.KNIGHT
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.KNIGHT_CAPTURE_F3,
            partId = PART_3_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "f3 वाले घोड़े से कैप्चर करो।",
            promptEnglish = "Capture with the knight on f3.",
            requiredPieceType = PieceType.KNIGHT,
            requiresCapture = true
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.KNIGHT_ANY_MOVE_G1,
            partId = PART_3_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "g1 वाले घोड़े को चलाओ।",
            promptEnglish = "Move the knight on g1.",
            requiredPieceType = PieceType.KNIGHT
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.KNIGHT_CAPTURE_D4,
            partId = PART_3_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "d4 वाले घोड़े से कैप्चर करो।",
            promptEnglish = "Capture with the knight on d4.",
            requiredPieceType = PieceType.KNIGHT,
            requiresCapture = true
        )
    )

    // ------------------------------------------------------------------------
    // Chapter 4: The Rook
    // ------------------------------------------------------------------------

    val part4ParagraphsHindi: List<String> = listOf(
        "हाथी सीधी लाइन में चलता है, फाइल पर या रैंक पर।",
        "वह जितने खाने चाहे चल सकता है, एक से सात तक।",
        "हाथी तिरछा नहीं चलता।",
        "हाथी दूसरे मोहरों के ऊपर से नहीं कूद सकता। रास्ते में मोहरा आए तो वहीं रुक जाता है।",
        "शुरू में हर तरफ दो हाथी होते हैं, बोर्ड के कोनों पर।"
    )

    val part4ParagraphsEnglish: List<String> = listOf(
        "A rook moves in a straight line, along a file or along a rank.",
        "It can move as many squares as it likes, from one to seven.",
        "A rook does not move diagonally.",
        "A rook cannot jump over other pieces. If a piece is in the way, the rook stops before it.",
        "Each side starts with two rooks, in the corners."
    )

    val part4Questions: List<LearnQuizQuestion> = listOf(
        LearnQuizQuestion(
            promptHindi = "हाथी किस लाइन में चलता है?",
            promptEnglish = "How does a rook move?",
            optionsHindi = listOf("सीधी लाइन में, फाइल या रैंक पर", "तिरछी लाइन में", "एल के आकार में", "केवल एक खाना आगे"),
            optionsEnglish = listOf("Straight along a file or rank", "Diagonally", "In an L shape", "Only one square forward"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "हाथी एक बार में कितने खाने चल सकता है?",
            promptEnglish = "How many squares can a rook move in one turn?",
            optionsHindi = listOf("एक से सात तक", "केवल एक", "केवल दो", "एक से तीन तक"),
            optionsEnglish = listOf("One to seven", "Only one", "Only two", "One to three"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "क्या हाथी तिरछा चलता है?",
            promptEnglish = "Does a rook move diagonally?",
            optionsHindi = listOf("नहीं", "हाँ", "केवल पहली चाल में", "केवल मारते समय"),
            optionsEnglish = listOf("No", "Yes", "Only on its first move", "Only when capturing"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "क्या हाथी दूसरे मोहरों के ऊपर से कूद सकता है?",
            promptEnglish = "Can a rook jump over other pieces?",
            optionsHindi = listOf("नहीं, पहले ही रुक जाता है", "हाँ, हमेशा", "केवल प्यादों के ऊपर से", "केवल घोड़े के ऊपर से"),
            optionsEnglish = listOf("No, it stops before them", "Yes, always", "Only over pawns", "Only over knights"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "शुरू में हाथी कहाँ रखे जाते हैं?",
            promptEnglish = "Where do the rooks start?",
            optionsHindi = listOf("बोर्ड के कोनों पर", "बी और जी फाइल पर", "बोर्ड के बीच में", "सी और एफ़ फाइल पर"),
            optionsEnglish = listOf("In the corners of the board", "On the b and g files", "In the center", "On the c and f files"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "शुरू में हर तरफ कितने हाथी होते हैं?",
            promptEnglish = "How many rooks does each side start with?",
            optionsHindi = listOf("दो", "एक", "चार", "आठ"),
            optionsEnglish = listOf("Two", "One", "Four", "Eight"),
            correctIndex = 0
        )
    )

    val part4Practicals: List<LearnPracticalTask> = listOf(
        LearnPracticalTask(
            id = LearnPracticalTaskId.ROOK_ANY_MOVE_A1,
            partId = PART_4_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "a1 वाले हाथी को चलाओ।",
            promptEnglish = "Move the rook on a1.",
            requiredPieceType = PieceType.ROOK
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.ROOK_CAPTURE_A1_A5,
            partId = PART_4_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "a1 वाले हाथी से कैप्चर करो।",
            promptEnglish = "Capture with the rook on a1.",
            requiredPieceType = PieceType.ROOK,
            requiresCapture = true
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.ROOK_ANY_MOVE_H1,
            partId = PART_4_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "h1 वाले हाथी को चलाओ।",
            promptEnglish = "Move the rook on h1.",
            requiredPieceType = PieceType.ROOK
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.ROOK_CAPTURE_H1_D1,
            partId = PART_4_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "h1 वाले हाथी से कैप्चर करो।",
            promptEnglish = "Capture with the rook on h1.",
            requiredPieceType = PieceType.ROOK,
            requiresCapture = true
        )
    )

    // ------------------------------------------------------------------------
    // Chapter 5: The Bishop
    // ------------------------------------------------------------------------

    val part5ParagraphsHindi: List<String> = listOf(
        "ऊँट तिरछे चलता है।",
        "वह जितने खाने चाहे चल सकता है, एक से सात तक।",
        "ऊँट सीधा नहीं चलता, न फाइल पर, न रैंक पर।",
        "ऊँट हमेशा अपने रंग के खाने पर ही रहता है।",
        "ऊँट दूसरे मोहरों के ऊपर से नहीं कूद सकता।",
        "शुरू में हर तरफ दो ऊँट होते हैं, राजा और रानी के बगल में।"
    )

    val part5ParagraphsEnglish: List<String> = listOf(
        "A bishop moves diagonally.",
        "It can move as many squares as it likes, from one to seven.",
        "A bishop does not move straight, along a file or a rank.",
        "A bishop always stays on squares of its own colour.",
        "A bishop cannot jump over other pieces.",
        "Each side starts with two bishops, next to the king and queen."
    )

    val part5Questions: List<LearnQuizQuestion> = listOf(
        LearnQuizQuestion(
            promptHindi = "ऊँट कैसे चलता है?",
            promptEnglish = "How does a bishop move?",
            optionsHindi = listOf("तिरछे", "सीधा फाइल या रैंक पर", "एल के आकार में", "केवल एक खाना आगे"),
            optionsEnglish = listOf("Diagonally", "Straight along a file or rank", "In an L shape", "Only one square forward"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "ऊँट एक बार में कितने खाने चल सकता है?",
            promptEnglish = "How many squares can a bishop move in one turn?",
            optionsHindi = listOf("एक से सात तक", "केवल एक", "केवल दो", "एक से तीन तक"),
            optionsEnglish = listOf("One to seven", "Only one", "Only two", "One to three"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "क्या ऊँट सीधा फाइल या रैंक पर चलता है?",
            promptEnglish = "Does a bishop move straight along a file or rank?",
            optionsHindi = listOf("नहीं", "हाँ", "केवल पहली चाल में", "केवल मारते समय"),
            optionsEnglish = listOf("No", "Yes", "Only on its first move", "Only when capturing"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "ऊँट किस रंग के खानों पर रहता है?",
            promptEnglish = "Which colour squares does a bishop stay on?",
            optionsHindi = listOf(
                "हमेशा अपने रंग के खाने पर",
                "हमेशा दूसरे रंग के खाने पर",
                "हर चाल में रंग बदलता है",
                "केवल सफ़ेद खानों पर"
            ),
            optionsEnglish = listOf(
                "Always squares of its own colour",
                "Always the other colour",
                "Changes colour every move",
                "Only light squares"
            ),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "क्या ऊँट दूसरे मोहरों के ऊपर से कूद सकता है?",
            promptEnglish = "Can a bishop jump over other pieces?",
            optionsHindi = listOf("नहीं", "हाँ, हमेशा", "केवल प्यादों के ऊपर से", "केवल घोड़े के ऊपर से"),
            optionsEnglish = listOf("No", "Yes, always", "Only over pawns", "Only over knights"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "शुरू में हर तरफ कितने ऊँट होते हैं?",
            promptEnglish = "How many bishops does each side start with?",
            optionsHindi = listOf("दो", "एक", "चार", "आठ"),
            optionsEnglish = listOf("Two", "One", "Four", "Eight"),
            correctIndex = 0
        )
    )

    val part5Practicals: List<LearnPracticalTask> = listOf(
        LearnPracticalTask(
            id = LearnPracticalTaskId.BISHOP_MOVE_C1,
            partId = PART_5_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "c1 वाले ऊँट को चलाओ।",
            promptEnglish = "Move the bishop on c1.",
            requiredPieceType = PieceType.BISHOP
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.BISHOP_CAPTURE_C1_F4,
            partId = PART_5_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "c1 वाले ऊँट से कैप्चर करो।",
            promptEnglish = "Capture with the bishop on c1.",
            requiredPieceType = PieceType.BISHOP,
            requiresCapture = true
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.BISHOP_MOVE_F1,
            partId = PART_5_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "f1 वाले ऊँट को चलाओ।",
            promptEnglish = "Move the bishop on f1.",
            requiredPieceType = PieceType.BISHOP
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.BISHOP_CAPTURE_F1_C4,
            partId = PART_5_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "f1 वाले ऊँट से कैप्चर करो।",
            promptEnglish = "Capture with the bishop on f1.",
            requiredPieceType = PieceType.BISHOP,
            requiresCapture = true
        )
    )

    // ------------------------------------------------------------------------
    // Chapter 6: The Queen
    // ------------------------------------------------------------------------

    val part6ParagraphsHindi: List<String> = listOf(
        "रानी बोर्ड की सबसे ताकतवर मोहरा है।",
        "वह हाथी और ऊँट दोनों की तरह चलती है। सीधी लाइन में भी, और तिरछे भी।",
        "वह जितने खाने चाहे चल सकती है, एक से सात तक।",
        "रानी दूसरे मोहरों के ऊपर से नहीं कूद सकती।",
        "शुरू में हर तरफ एक रानी होती है। सफ़ेद रानी सफ़ेद खाने पर, काली रानी काले खाने पर।"
    )

    val part6ParagraphsEnglish: List<String> = listOf(
        "The queen is the most powerful piece on the board.",
        "She moves like a rook and a bishop together, in a straight line and diagonally.",
        "She can move as many squares as she likes, from one to seven.",
        "The queen cannot jump over other pieces.",
        "Each side starts with one queen. The white queen starts on a white square and the black queen on a black square."
    )

    val part6Questions: List<LearnQuizQuestion> = listOf(
        LearnQuizQuestion(
            promptHindi = "बोर्ड की सबसे ताकतवर मोहरा कौन है?",
            promptEnglish = "Which is the most powerful piece on the board?",
            optionsHindi = listOf("रानी", "हाथी", "ऊँट", "घोड़ा"),
            optionsEnglish = listOf("Queen", "Rook", "Bishop", "Knight"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "रानी किन दो मोहरों की तरह चलती है?",
            promptEnglish = "Which two pieces does the queen move like?",
            optionsHindi = listOf(
                "हाथी और ऊँट",
                "घोड़ा और प्यादा",
                "हाथी और घोड़ा",
                "ऊँट और घोड़ा"
            ),
            optionsEnglish = listOf(
                "Rook and bishop",
                "Knight and pawn",
                "Rook and knight",
                "Bishop and knight"
            ),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "रानी एक बार में कितने खाने चल सकती है?",
            promptEnglish = "How many squares can the queen move in one turn?",
            optionsHindi = listOf("एक से सात तक", "केवल एक", "केवल दो", "एक से चार तक"),
            optionsEnglish = listOf("One to seven", "Only one", "Only two", "One to four"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "क्या रानी दूसरे मोहरों के ऊपर से कूद सकती है?",
            promptEnglish = "Can the queen jump over other pieces?",
            optionsHindi = listOf("नहीं", "हाँ, हमेशा", "केवल प्यादों के ऊपर से", "केवल घोड़े के ऊपर से"),
            optionsEnglish = listOf("No", "Yes, always", "Only over pawns", "Only over knights"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "शुरू में हर तरफ कितनी रानियाँ होती हैं?",
            promptEnglish = "How many queens does each side start with?",
            optionsHindi = listOf("एक", "दो", "तीन", "चार"),
            optionsEnglish = listOf("One", "Two", "Three", "Four"),
            correctIndex = 0
        ),
        LearnQuizQuestion(
            promptHindi = "शुरू में सफ़ेद रानी किस रंग के खाने पर होती है?",
            promptEnglish = "On which colour square does the white queen start?",
            optionsHindi = listOf("सफ़ेद खाने पर", "काले खाने पर", "किसी भी खाने पर", "बोर्ड के कोने पर"),
            optionsEnglish = listOf("A white square", "A black square", "Any square", "A corner square"),
            correctIndex = 0
        )
    )

    val part6Practicals: List<LearnPracticalTask> = listOf(
        LearnPracticalTask(
            id = LearnPracticalTaskId.QUEEN_MOVE_D1,
            partId = PART_6_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "d1 वाली रानी को चलाओ।",
            promptEnglish = "Move the queen on d1.",
            requiredPieceType = PieceType.QUEEN
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.QUEEN_CAPTURE_D1_D6,
            partId = PART_6_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "d1 वाली रानी से कैप्चर करो।",
            promptEnglish = "Capture with the queen on d1.",
            requiredPieceType = PieceType.QUEEN,
            requiresCapture = true
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.QUEEN_MOVE_E4,
            partId = PART_6_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "e4 वाली रानी को चलाओ।",
            promptEnglish = "Move the queen on e4.",
            requiredPieceType = PieceType.QUEEN
        ),
        LearnPracticalTask(
            id = LearnPracticalTaskId.QUEEN_CAPTURE_D1_H5,
            partId = PART_6_ID,
            kind = LearnPracticalKind.FULL_BOARD_MOVE,
            promptHindi = "d1 वाली रानी से कैप्चर करो।",
            promptEnglish = "Capture with the queen on d1.",
            requiredPieceType = PieceType.QUEEN,
            requiresCapture = true
        )
    )

    // ------------------------------------------------------------------------
    // Chapter Registry
    // ------------------------------------------------------------------------

    val part1 = LearnPart(
        id = PART_1_ID,
        titleHindi = "भाग 1: शतरंज और बोर्ड",
        titleEnglish = "Part 1: Chess and the Board",
        paragraphsHindi = part1ParagraphsHindi,
        paragraphsEnglish = part1ParagraphsEnglish,
        questionPool = part1Questions,
        practicalPool = part1Practicals,
        practiceQuestionCount = 4
    )

    val part2 = LearnPart(
        id = PART_2_ID,
        titleHindi = "भाग 2: प्यादा",
        titleEnglish = "Part 2: The Pawn",
        paragraphsHindi = part2ParagraphsHindi,
        paragraphsEnglish = part2ParagraphsEnglish,
        questionPool = part2Questions,
        practicalPool = part2Practicals,
        practiceQuestionCount = 4
    )

    val part3 = LearnPart(
        id = PART_3_ID,
        titleHindi = "भाग 3: घोड़ा",
        titleEnglish = "Part 3: The Knight",
        paragraphsHindi = part3ParagraphsHindi,
        paragraphsEnglish = part3ParagraphsEnglish,
        questionPool = part3Questions,
        practicalPool = part3Practicals,
        practiceQuestionCount = 4
    )

    val part4 = LearnPart(
        id = PART_4_ID,
        titleHindi = "भाग 4: हाथी",
        titleEnglish = "Part 4: The Rook",
        paragraphsHindi = part4ParagraphsHindi,
        paragraphsEnglish = part4ParagraphsEnglish,
        questionPool = part4Questions,
        practicalPool = part4Practicals,
        practiceQuestionCount = 4
    )

    val part5 = LearnPart(
        id = PART_5_ID,
        titleHindi = "भाग 5: ऊँट",
        titleEnglish = "Part 5: The Bishop",
        paragraphsHindi = part5ParagraphsHindi,
        paragraphsEnglish = part5ParagraphsEnglish,
        questionPool = part5Questions,
        practicalPool = part5Practicals,
        practiceQuestionCount = 4
    )

    val part6 = LearnPart(
        id = PART_6_ID,
        titleHindi = "भाग 6: रानी",
        titleEnglish = "Part 6: The Queen",
        paragraphsHindi = part6ParagraphsHindi,
        paragraphsEnglish = part6ParagraphsEnglish,
        questionPool = part6Questions,
        practicalPool = part6Practicals,
        practiceQuestionCount = 4
    )

    const val SECTION_THE_BASICS_ID = "the_basics"
    const val SECTION_THE_PIECES_ID = "the_pieces"

    val parts: List<LearnPart> = listOf(part1, part2, part3, part4, part5, part6)

    val sectionTheBasics = LearnSection(
        id = SECTION_THE_BASICS_ID,
        titleEnglish = "The Basics",
        partIds = listOf(PART_1_ID, PART_2_ID, PART_3_ID, PART_4_ID, PART_5_ID, PART_6_ID)
    )

    val sections: List<LearnSection> = listOf(sectionTheBasics)

    /** Ordered top-level entries driving the Learn tab list. */
    val tabEntries: List<LearnTabEntry> = listOf(
        LearnTabEntry.Section(sectionTheBasics)
    )

    fun partById(partId: String): LearnPart =
        parts.firstOrNull { it.id == partId } ?: part1

    fun sectionById(sectionId: String): LearnSection =
        sections.firstOrNull { it.id == sectionId } ?: sectionTheBasics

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

    /**
     * Builds a strictly two-block practice attempt:
     * 1. First ALL multiple-choice questions (random count 2..4, random order, 4 shuffled options each).
     * 2. Then ALL practical tasks (random count 2..4, random order).
     * Never interleaves a practical task into the questions block and never repeats within one attempt.
     */
    fun buildMixedPracticeItems(
        part: LearnPart,
        previousSignature: List<String> = emptyList(),
        random: Random = Random.Default
    ): List<LearnPracticeItem> {
        val maxQuestions = part.questionPool.size.coerceAtMost(4)
        val minQuestions = 2.coerceAtMost(maxQuestions)
        val maxPracticals = part.practicalPool.size.coerceAtMost(4)
        val minPracticals = 2.coerceAtMost(maxPracticals)

        fun drawBlocks(): Pair<List<LearnPracticeItem.Quiz>, List<LearnPracticeItem.Practical>> {
            val questionCount = if (minQuestions == maxQuestions) {
                minQuestions
            } else {
                random.nextInt(minQuestions, maxQuestions + 1)
            }
            val practicalCount = if (minPracticals == maxPracticals) {
                minPracticals
            } else {
                random.nextInt(minPracticals, maxPracticals + 1)
            }
            val drawnQuestions = part.questionPool
                .shuffled(random)
                .take(questionCount)
                .map { LearnPracticeItem.Quiz(it.shuffledOptions(random)) }
            val drawnPracticals = part.practicalPool
                .shuffled(random)
                .take(practicalCount)
                .map { LearnPracticeItem.Practical(it) }
            return drawnQuestions to drawnPracticals
        }

        var (questions, practicals) = drawBlocks()
        var items: List<LearnPracticeItem> = questions + practicals
        if (previousSignature.isNotEmpty() && items.size > 1) {
            var attempts = 0
            while (attempts < 8 && items.map { it.signatureKey } == previousSignature) {
                val redrawn = drawBlocks()
                questions = redrawn.first
                practicals = redrawn.second
                items = questions + practicals
                attempts++
            }
            if (items.map { it.signatureKey } == previousSignature) {
                // Rotate only within a single block so all quizzes remain strictly before all practicals.
                if (questions.size > 1) {
                    questions = questions.drop(1) + questions.first()
                } else if (practicals.size > 1) {
                    practicals = practicals.drop(1) + practicals.first()
                }
                items = questions + practicals
            }
        }
        return items
    }

    // ------------------------------------------------------------------------
    // Labels & Speech Helpers
    // ------------------------------------------------------------------------

    fun tabPlayLabel(): String = "Play"
    fun tabLearnLabel(): String = "Learn"
    fun tabSettingsLabel(): String = "Settings"

    fun learnHeading(lang: AppLanguage): String = "Learn"

    fun chapterWord(lang: AppLanguage): String = "chapter"

    fun sectionWord(lang: AppLanguage): String = "part"

    fun numberWord(count: Int, lang: AppLanguage): String {
        val english = arrayOf(
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty"
        )
        val hindi = arrayOf(
            "शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ", "दस",
            "ग्यारह", "बारह", "तेरह", "चौदह", "पंद्रह", "सोलह", "सत्रह", "अठारह", "उन्नीस", "बीस"
        )
        val table = if (lang.isHindi) hindi else english
        return if (count in table.indices) table[count] else count.toString()
    }

    fun chapterRowSpokenLabel(part: LearnPart, lang: AppLanguage): String =
        "${part.titleEnglish}, ${chapterWord(lang)}"

    fun sectionRowSpokenLabel(section: LearnSection, lang: AppLanguage): String {
        val count = section.partIds.size
        val noun = if (count == 1) "chapter" else "chapters"
        return "${section.titleEnglish}, ${sectionWord(lang)}, ${numberWord(count, AppLanguage.ENGLISH_US)} $noun"
    }

    fun backLabel(lang: AppLanguage): String = if (lang.isHindi) "वापस" else "Back"

    fun listenButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "सुनो" else "Listen"

    fun practiceButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "अभ्यास" else "Practice"

    fun nextButtonLabel(lang: AppLanguage): String = if (lang.isHindi) "अगला" else "Next"

    fun practiceStepLabel(index: Int, total: Int, lang: AppLanguage): String =
        if (lang.isHindi) "अभ्यास ${index + 1} / $total" else "Step ${index + 1} of $total"

    fun lessonParagraphs(lang: AppLanguage): List<String> = part1.paragraphs(lang)

    fun lessonSpeechParts(lang: AppLanguage): List<String> = part1.speechParts(lang)

    fun quizProgressLabel(index: Int, total: Int, lang: AppLanguage): String =
        if (lang.isHindi) "सवाल ${index + 1} / $total" else "Question ${index + 1} of $total"

    fun quizQuestionSpeechParts(
        question: LearnShuffledQuestion,
        lang: AppLanguage,
        includeQuestion: Boolean = true,
        includeOptions: Boolean = true
    ): List<String> = buildList {
        if (includeQuestion) {
            add(question.prompt(lang))
        }
        if (includeOptions) {
            val optionsLine = if (lang.isHindi) {
                "विकल्प: " + question.options(lang).joinToString(", ")
            } else {
                "Options: " + question.options(lang).joinToString(", ")
            }
            add(optionsLine)
        }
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
        PART_2_ID -> if (lang.isHindi) "कोई भी प्यादा एक खाना आगे बढ़ाओ।" else "Move any pawn one square forward."
        PART_3_ID -> if (lang.isHindi) "घोड़े को चलाओ।" else "Move the knight."
        PART_4_ID -> if (lang.isHindi) "हाथी को चलाओ।" else "Move the rook."
        PART_5_ID -> if (lang.isHindi) "ऊँट को चलाओ।" else "Move the bishop."
        PART_6_ID -> if (lang.isHindi) "रानी को चलाओ।" else "Move the queen."
        else -> if (lang.isHindi) "ई फाइल पर क्लिक करो।" else "Click on the e file."
    }

    fun isEmptyBoardTarget(task: LearnPracticalTask, square: Square): Boolean = when (task.id) {
        LearnPracticalTaskId.FIND_E_FILE -> square.file == TARGET_FILE_INDEX
        LearnPracticalTaskId.FIND_A1_CORNER -> square == Square(0, 0)
        LearnPracticalTaskId.FIND_H8_CORNER -> square == Square(7, 7)
        LearnPracticalTaskId.FIND_RANK_4 -> square.rank == 3
        else -> false
    }

    fun emptyBoardFeedback(
        task: LearnPracticalTask,
        square: Square,
        isCorrect: Boolean,
        lang: AppLanguage
    ): String {
        val sqName = squareSpokenName(square, lang)
        if (isCorrect) {
            return when (task.id) {
                LearnPracticalTaskId.FIND_E_FILE -> if (lang.isHindi) {
                    "शाबाश! $sqName ई फाइल पर है।"
                } else {
                    "Well done! $sqName is on the e file."
                }
                else -> if (lang.isHindi) {
                    "शाबाश! $sqName बिल्कुल सही है।"
                } else {
                    "Well done! $sqName is right."
                }
            }
        }
        return if (lang.isHindi) {
            "यह $sqName है। ${task.promptHindi}"
        } else {
            "That is $sqName. ${task.promptEnglish}"
        }
    }

    /** Validates a legal move made in a full-board Learn practical task (Chapters 2 to 6). */
    fun validatePracticalMove(
        task: LearnPracticalTask,
        move: ChessMove,
        lang: AppLanguage
    ): LearnMoveValidationResult {
        val movedPieceName = ChessStrings.pieceTypeName(move.piece.type, lang)
        val toSqName = squareSpokenName(move.to, lang)

        val requiredType = task.requiredPieceType
        if (requiredType != null && move.piece.type != requiredType) {
            val requiredName = ChessStrings.pieceTypeName(requiredType, lang)
            val msg = if (lang.isHindi) {
                "यह $movedPieceName है, $requiredName नहीं। चाल वापस ली गई।"
            } else {
                "That is a $movedPieceName, not a $requiredName. Move taken back."
            }
            return LearnMoveValidationResult.RetryTakeBack(msg)
        }

        if (task.requiresPromotion) {
            if (move.promotion != null && move.from == Square(6, 7) && move.to == Square(7, 7)) {
                val promotedName = ChessStrings.pieceTypeName(move.promotion, lang)
                val msg = if (lang.isHindi) {
                    "शाबाश! प्यादा $toSqName पर $promotedName में बदल गया।"
                } else {
                    "Well done! The pawn promoted to a $promotedName on $toSqName."
                }
                return LearnMoveValidationResult.Success(msg)
            }
            val msg = if (lang.isHindi) {
                "यह $toSqName है। ${task.promptHindi} चाल वापस ली गई।"
            } else {
                "That is $toSqName. ${task.promptEnglish} Move taken back."
            }
            return LearnMoveValidationResult.RetryTakeBack(msg)
        }

        if (task.requiresCapture) {
            if (move.isCapture) {
                val pieceName = ChessStrings.pieceTypeName(move.piece.type, lang)
                val msg = if (lang.isHindi) {
                    "शाबाश! $pieceName ने $toSqName पर कैप्चर कर लिया।"
                } else {
                    "Well done! The $pieceName captured on $toSqName."
                }
                return LearnMoveValidationResult.Success(msg)
            }
            val msg = if (lang.isHindi) {
                "यह $toSqName है। ${task.promptHindi} चाल वापस ली गई।"
            } else {
                "That is $toSqName. ${task.promptEnglish} Move taken back."
            }
            return LearnMoveValidationResult.RetryTakeBack(msg)
        }

        return when (task.partId) {
            PART_2_ID -> {
                val rankDelta = move.to.rank - move.from.rank
                when (task.id) {
                    LearnPracticalTaskId.PAWN_TWO_SQUARE_FIRST_MOVE -> {
                        if (rankDelta == 2 && move.to.file == move.from.file) {
                            val msg = if (lang.isHindi) {
                                "शाबाश! प्यादा दो खाने आगे बढ़कर $toSqName पर आ गया।"
                            } else {
                                "Well done! The pawn moved two squares forward to $toSqName."
                            }
                            LearnMoveValidationResult.Success(msg)
                        } else if (abs(rankDelta) == 1 && move.to.file == move.from.file) {
                            val msg = if (lang.isHindi) {
                                "वह एक खाना है। अभी दो खाने आगे बढ़ाओ। चाल वापस ली गई।"
                            } else {
                                "That is one square. Move two squares forward for now. Move taken back."
                            }
                            LearnMoveValidationResult.RetryTakeBack(msg)
                        } else {
                            val msg = if (lang.isHindi) {
                                "यह $toSqName है। ${task.promptHindi} चाल वापस ली गई।"
                            } else {
                                "That is $toSqName. ${task.promptEnglish} Move taken back."
                            }
                            LearnMoveValidationResult.RetryTakeBack(msg)
                        }
                    }

                    else -> {
                        if (abs(rankDelta) == 2) {
                            val msg = if (lang.isHindi) {
                                "वह दो खाने है। अभी एक खाना आगे बढ़ाओ। चाल वापस ली गई।"
                            } else {
                                "That is two squares. Move one square forward for now. Move taken back."
                            }
                            LearnMoveValidationResult.RetryTakeBack(msg)
                        } else if (rankDelta == 1 && move.to.file == move.from.file) {
                            val msg = if (lang.isHindi) {
                                "शाबाश! प्यादा $toSqName पर आगे बढ़ गया।"
                            } else {
                                "Well done! The pawn moved forward to $toSqName."
                            }
                            LearnMoveValidationResult.Success(msg)
                        } else {
                            val msg = if (lang.isHindi) {
                                "यह $toSqName है। ${task.promptHindi} चाल वापस ली गई।"
                            } else {
                                "That is $toSqName. ${task.promptEnglish} Move taken back."
                            }
                            LearnMoveValidationResult.RetryTakeBack(msg)
                        }
                    }
                }
            }

            PART_3_ID -> {
                val msg = if (lang.isHindi) {
                    "शाबाश! घोड़ा $toSqName पर चला गया।"
                } else {
                    "Well done! The knight moved to $toSqName."
                }
                LearnMoveValidationResult.Success(msg)
            }

            PART_4_ID -> {
                val msg = if (lang.isHindi) {
                    "शाबाश! हाथी $toSqName पर चला गया।"
                } else {
                    "Well done! The rook moved to $toSqName."
                }
                LearnMoveValidationResult.Success(msg)
            }

            PART_5_ID -> {
                val msg = if (lang.isHindi) {
                    "शाबाश! ऊँट $toSqName पर चला गया।"
                } else {
                    "Well done! The bishop moved to $toSqName."
                }
                LearnMoveValidationResult.Success(msg)
            }

            PART_6_ID -> {
                val msg = if (lang.isHindi) {
                    "शाबाश! रानी $toSqName पर चली गई।"
                } else {
                    "Well done! The queen moved to $toSqName."
                }
                LearnMoveValidationResult.Success(msg)
            }

            else -> LearnMoveValidationResult.Success(quizCorrectPraise(lang))
        }
    }

    private val ENGLISH_RANKS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight")

    private fun squareSpokenEnglishWords(square: Square): String =
        "${square.fileChar} ${ENGLISH_RANKS[square.rank]}"

    internal fun squareSpokenName(square: Square, lang: AppLanguage): String =
        if (lang.isHindi) ChessStrings.squareSpokenHindiWords(square) else squareSpokenEnglishWords(square)

    fun emptySquareLabel(square: Square, lang: AppLanguage): String =
        if (lang.isHindi) {
            "${squareSpokenName(square, lang)}, खाली"
        } else {
            "${squareSpokenName(square, lang)}, empty"
        }

    fun isBoardTarget(partId: String, square: Square): Boolean = when (partId) {
        PART_2_ID -> square == PART_2_PAWN_TARGET
        else -> square.file == TARGET_FILE_INDEX
    }

    fun squarePiece(partId: String, square: Square, isComplete: Boolean): Piece? {
        if (partId != PART_2_ID) return null
        val pawnSquare = if (isComplete) PART_2_PAWN_TARGET else PART_2_PAWN_START
        return if (square == pawnSquare) Piece(PieceColor.WHITE, PieceType.PAWN) else null
    }

    fun squareLabel(partId: String, square: Square, isComplete: Boolean, lang: AppLanguage): String {
        val piece = squarePiece(partId, square, isComplete)
        return if (piece != null) {
            "${squareSpokenName(square, lang)}, ${ChessStrings.pieceName(piece, lang)}"
        } else {
            emptySquareLabel(square, lang)
        }
    }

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
