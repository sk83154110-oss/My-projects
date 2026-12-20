package com.accessible.chess

/**
 * Generates concise, position-based move explanations for Computer vs Computer mode.
 * Each explanation is strictly three short sentences in everyday English or Hindi (Devanagari):
 * 1. Which piece moved and where it went.
 * 2. Why the computer chose that move based on the real board position.
 * 3. What is expected to happen next.
 */
object ChessMoveExplainer {

    private val CENTRE_SQUARES = setOf(
        Square(3, 3), // d4
        Square(3, 4), // e4
        Square(4, 3), // d5
        Square(4, 4)  // e5
    )

    private val EXTENDED_CENTRE_SQUARES = setOf(
        Square(2, 2), Square(2, 3), Square(2, 4), Square(2, 5),
        Square(3, 2), Square(3, 3), Square(3, 4), Square(3, 5),
        Square(4, 2), Square(4, 3), Square(4, 4), Square(4, 5),
        Square(5, 2), Square(5, 3), Square(5, 4), Square(5, 5)
    )

    private enum class ReasonKind {
        CHECKMATE,
        ESCAPE_CHECK,
        GIVE_CHECK,
        PROMOTION,
        CASTLING,
        CAPTURE,
        PIN,
        ESCAPE_ATTACK,
        ATTACK_PIECE,
        DEFEND_PIECE,
        OPEN_PATH,
        CONTROL_CENTRE,
        DEVELOP_PIECE,
        IMPROVE_POSITION
    }

    private data class MoveInsight(
        val reason: ReasonKind,
        val targetPiece: Piece? = null,
        val allyPiece: Piece? = null,
        val openedPiece: Piece? = null,
        val pinnedPiece: Piece? = null
    )

    /** Builds a 3-sentence plain-language explanation from the real board change. */
    fun explainMove(
        previousState: ChessState,
        move: ChessMove,
        nextState: ChessState,
        lang: AppLanguage
    ): String {
        val moverColor = move.piece.color
        val enemyColor = moverColor.opposite()
        val movedPieceAfter = nextState.pieceAt(move.to) ?: move.piece

        val insight = analyzeMove(previousState, move, nextState, moverColor, enemyColor, movedPieceAfter)
        val sentence1 = buildMoveSentence(move, lang)
        val sentence2 = buildReasonSentence(move, movedPieceAfter, moverColor, enemyColor, insight, lang)
        val sentence3 = buildNextSentence(move, movedPieceAfter, nextState, moverColor, enemyColor, insight, lang)

        return "$sentence1 $sentence2 $sentence3"
    }

    /**
     * Builds only the move explanation detail (why the move was played and what it changed).
     * Never repeats the move announcement (piece/squares) and never says whose turn is next.
     */
    fun explainMoveDetail(
        previousState: ChessState,
        move: ChessMove,
        nextState: ChessState,
        lang: AppLanguage
    ): String {
        val moverColor = move.piece.color
        val enemyColor = moverColor.opposite()
        val movedPieceAfter = nextState.pieceAt(move.to) ?: move.piece

        val insight = analyzeMove(previousState, move, nextState, moverColor, enemyColor, movedPieceAfter)
        val sentence2 = buildReasonSentence(move, movedPieceAfter, moverColor, enemyColor, insight, lang)
        val sentence3 = buildNextSentence(move, movedPieceAfter, nextState, moverColor, enemyColor, insight, lang)

        return "$sentence2 $sentence3"
    }

    /** Returns only the position-based reason sentence (sentence 2 of [explainMove]). */
    fun explainMoveReason(
        previousState: ChessState,
        move: ChessMove,
        nextState: ChessState,
        lang: AppLanguage
    ): String {
        val moverColor = move.piece.color
        val enemyColor = moverColor.opposite()
        val movedPieceAfter = nextState.pieceAt(move.to) ?: move.piece
        val insight = analyzeMove(previousState, move, nextState, moverColor, enemyColor, movedPieceAfter)
        return buildReasonSentence(move, movedPieceAfter, moverColor, enemyColor, insight, lang)
    }

    /**
     * Returns the reason for a suggested move that has not been played yet.
     * Uses future tense in both English and Hindi so suggestions describe the expected outcome.
     */
    fun explainHintReason(
        previousState: ChessState,
        move: ChessMove,
        nextState: ChessState,
        lang: AppLanguage
    ): String {
        val moverColor = move.piece.color
        val enemyColor = moverColor.opposite()
        val movedPieceAfter = nextState.pieceAt(move.to) ?: move.piece
        val insight = analyzeMove(previousState, move, nextState, moverColor, enemyColor, movedPieceAfter)
        return if (lang == AppLanguage.HINDI) {
            buildHindiHintReasonSentence(move, movedPieceAfter, enemyColor, insight, lang)
        } else {
            buildEnglishHintReasonSentence(move, movedPieceAfter, enemyColor, insight, lang)
        }
    }

    private fun analyzeMove(
        previousState: ChessState,
        move: ChessMove,
        nextState: ChessState,
        moverColor: PieceColor,
        enemyColor: PieceColor,
        movedPieceAfter: Piece
    ): MoveInsight {
        val attackedEnemy = findPrimaryAttackedEnemy(previousState, nextState, moverColor, move, movedPieceAfter)
        val pinnedEnemy = findNewlyPinnedEnemyPiece(previousState, nextState, enemyColor)
        val openedAlly = findOpenedFriendlySlider(previousState, nextState, moverColor, move)

        // 1. Delivers checkmate
        if (nextState.status is GameStatus.Checkmate) {
            return MoveInsight(ReasonKind.CHECKMATE)
        }
        // 2. Escapes check
        if (previousState.status is GameStatus.Check) {
            return MoveInsight(ReasonKind.ESCAPE_CHECK, targetPiece = attackedEnemy)
        }
        // 3. Gives check
        if (nextState.status is GameStatus.Check) {
            return MoveInsight(ReasonKind.GIVE_CHECK, targetPiece = attackedEnemy)
        }
        // 4. Promotes a pawn
        if (move.promotion != null) {
            return MoveInsight(ReasonKind.PROMOTION, targetPiece = attackedEnemy)
        }
        // 5. Castles to protect king
        if (move.isCastling) {
            return MoveInsight(ReasonKind.CASTLING, targetPiece = attackedEnemy)
        }
        // 6. Captures an enemy piece
        if (move.isCapture && move.capturedPiece != null) {
            return MoveInsight(ReasonKind.CAPTURE, targetPiece = attackedEnemy)
        }
        // 7. Pins an enemy piece against its king
        if (pinnedEnemy != null) {
            return MoveInsight(ReasonKind.PIN, targetPiece = attackedEnemy, pinnedPiece = pinnedEnemy)
        }
        // 8. Escapes an enemy attack
        if (didEscapeAttack(previousState, nextState, moverColor, enemyColor, move)) {
            return MoveInsight(ReasonKind.ESCAPE_ATTACK, targetPiece = attackedEnemy)
        }
        // 9. Attacks a valuable enemy piece (prefer non-pawn or undefended targets first)
        if (attackedEnemy != null &&
            (attackedEnemy.type != PieceType.PAWN || isSquareUndefended(nextState, enemyColor, attackedEnemy))
        ) {
            return MoveInsight(ReasonKind.ATTACK_PIECE, targetPiece = attackedEnemy)
        }
        // 10. Defends a threatened friendly piece
        val defendedAlly = findNewlyDefendedThreatenedAlly(previousState, nextState, moverColor, enemyColor, move, movedPieceAfter)
        if (defendedAlly != null) {
            return MoveInsight(ReasonKind.DEFEND_PIECE, targetPiece = attackedEnemy, allyPiece = defendedAlly)
        }
        // 11. Opens a path for a friendly bishop, queen, or rook
        if (openedAlly != null) {
            return MoveInsight(ReasonKind.OPEN_PATH, targetPiece = attackedEnemy, openedPiece = openedAlly)
        }
        // 12. Attacks a defended pawn if no higher tactical goal
        if (attackedEnemy != null) {
            return MoveInsight(ReasonKind.ATTACK_PIECE, targetPiece = attackedEnemy)
        }
        // 13. Controls or claims space in the centre
        if (controlsCentre(nextState, move, movedPieceAfter)) {
            return MoveInsight(ReasonKind.CONTROL_CENTRE)
        }
        // 14. Brings a minor piece off its starting rank
        val backRank = if (moverColor == PieceColor.WHITE) 0 else 7
        if ((move.piece.type == PieceType.KNIGHT || move.piece.type == PieceType.BISHOP) && move.from.rank == backRank) {
            return MoveInsight(ReasonKind.DEVELOP_PIECE)
        }
        // 15. General positional improvement
        return MoveInsight(ReasonKind.IMPROVE_POSITION)
    }

    private fun buildMoveSentence(move: ChessMove, lang: AppLanguage): String {
        val color = ChessStrings.colorCapitalized(move.piece.color, lang)
        val piece = ChessStrings.pieceTypeName(move.piece.type, lang)
        val from = if (lang == AppLanguage.HINDI) {
            ChessStrings.squareSpoken(move.from, AppLanguage.HINDI)
        } else {
            move.from.toAlgebraic()
        }
        val to = if (lang == AppLanguage.HINDI) {
            ChessStrings.squareSpoken(move.to, AppLanguage.HINDI)
        } else {
            move.to.toAlgebraic()
        }

        return when (lang) {
            AppLanguage.HINDI -> when {
                move.isCastleKingSide ->
                    "${ChessStrings.colorOblique(move.piece.color, lang)} ने राजा की तरफ़ कैसलिंग की, राजा $from से $to पर गया।"
                move.isCastleQueenSide ->
                    "${ChessStrings.colorOblique(move.piece.color, lang)} ने रानी की तरफ़ कैसलिंग की, राजा $from से $to पर गया।"
                else -> {
                    val actor = ChessStrings.pieceName(move.piece, lang)
                    val wentVerb = if (ChessStrings.isFeminineHindi(move.piece.type)) "गई" else "गया"
                    "$actor $from से $to पर $wentVerb।"
                }
            }
            else -> when {
                move.isCastleKingSide -> "$color castled kingside, king from $from to $to."
                move.isCastleQueenSide -> "$color castled queenside, king from $from to $to."
                else -> "$color $piece moved from $from to $to."
            }
        }
    }

    private fun buildReasonSentence(
        move: ChessMove,
        movedPieceAfter: Piece,
        moverColor: PieceColor,
        enemyColor: PieceColor,
        insight: MoveInsight,
        lang: AppLanguage
    ): String {
        val enemyName = ChessStrings.colorName(enemyColor, lang)
        val movedType = ChessStrings.pieceTypeName(movedPieceAfter.type, lang)

        return when (lang) {
            AppLanguage.HINDI -> {
                val isFem = ChessStrings.isFeminineHindi(move.piece.type)
                val continuousVerb = if (isFem) "रही" else "रहा"
                val enemyOblique = ChessStrings.colorOblique(enemyColor, lang)
                when (insight.reason) {
                    ReasonKind.CHECKMATE ->
                        "क्योंकि इससे शह और मात हो गई और खेल जीत लिया गया।"
                    ReasonKind.ESCAPE_CHECK ->
                        if (move.piece.type == PieceType.KING) {
                            "क्योंकि राजा शह से बाहर निकल गया।"
                        } else {
                            "क्योंकि इसने राजा को शह से बचा लिया है।"
                        }
                    ReasonKind.GIVE_CHECK ->
                        "क्योंकि इसने $enemyOblique राजा को शह दे दिया है।"
                    ReasonKind.PROMOTION -> {
                        val promo = ChessStrings.pieceTypeName(move.promotion ?: PieceType.QUEEN, lang)
                        "क्योंकि इस चाल से प्यादा मज़बूत $promo बन गया।"
                    }
                    ReasonKind.CASTLING ->
                        "क्योंकि इससे राजा सुरक्षित हो गया और हाथी खेल में आ गया।"
                    ReasonKind.CAPTURE -> {
                        val capturedPiece = move.capturedPiece ?: Piece(enemyColor, PieceType.PAWN)
                        if (move.isEnPassant) {
                            "क्योंकि इसने $enemyOblique प्यादे को एन पासां से मार दिया है।"
                        } else {
                            "क्योंकि इसने ${ChessStrings.pieceNameObliqueHindi(capturedPiece)} को मार दिया है।"
                        }
                    }
                    ReasonKind.PIN -> {
                        val pinnedPiece = insight.pinnedPiece ?: Piece(enemyColor, PieceType.KNIGHT)
                        "क्योंकि इसने ${ChessStrings.pieceNameObliqueHindi(pinnedPiece)} को राजा के सामने पिन कर दिया है।"
                    }
                    ReasonKind.ESCAPE_ATTACK ->
                        if (ChessStrings.isFeminineHindi(movedPieceAfter.type)) {
                            "क्योंकि रानी ख़तरे से बाहर निकल गई।"
                        } else {
                            "क्योंकि ${ChessStrings.pieceTypeName(movedPieceAfter.type, lang)} ख़तरे से बाहर निकल गया।"
                        }
                    ReasonKind.ATTACK_PIECE -> {
                        val targetPiece = insight.targetPiece ?: Piece(enemyColor, PieceType.PAWN)
                        "क्योंकि इसने ${ChessStrings.pieceNameObliqueHindi(targetPiece)} पर हमला कर दिया है।"
                    }
                    ReasonKind.DEFEND_PIECE -> {
                        val allyType = insight.allyPiece?.type ?: PieceType.PAWN
                        val allyPhrase = if (ChessStrings.isFeminineHindi(allyType)) {
                            "ख़तरे में पड़ी रानी"
                        } else {
                            "ख़तरे में पड़े ${ChessStrings.pieceTypeObliqueHindi(allyType)}"
                        }
                        "क्योंकि यह $allyPhrase की रक्षा कर $continuousVerb है।"
                    }
                    ReasonKind.OPEN_PATH -> {
                        val openedType = insight.openedPiece?.type ?: PieceType.BISHOP
                        "क्योंकि इसने ${ChessStrings.pieceTypeObliqueHindi(openedType)} के लिए रास्ता खोल दिया है।"
                    }
                    ReasonKind.CONTROL_CENTRE ->
                        if (move.piece.type == PieceType.PAWN) {
                            "क्योंकि इसने बीच में ज़्यादा जगह बना ली है।"
                        } else {
                            "क्योंकि इसने बोर्ड के बीच पर नियंत्रण बना लिया है।"
                        }
                    ReasonKind.DEVELOP_PIECE -> {
                        val cameVerb = if (ChessStrings.isFeminineHindi(movedPieceAfter.type)) "आ गई" else "आ गया"
                        "क्योंकि यह ${ChessStrings.pieceTypeName(movedPieceAfter.type, lang)} खेल में आगे $cameVerb।"
                    }
                    ReasonKind.IMPROVE_POSITION ->
                        "क्योंकि इससे ${ChessStrings.pieceTypeObliqueHindi(movedPieceAfter.type)} की स्थिति बेहतर हो रही है।"
                }
            }

            else -> when (insight.reason) {
                ReasonKind.CHECKMATE ->
                    "Because it delivered checkmate and won the game."
                ReasonKind.ESCAPE_CHECK ->
                    "Because it got the king out of check."
                ReasonKind.GIVE_CHECK ->
                    "Because it put the $enemyName king in check."
                ReasonKind.PROMOTION -> {
                    val promo = ChessStrings.pieceTypeName(move.promotion ?: PieceType.QUEEN, lang)
                    "Because it turned the pawn into a strong $promo."
                }
                ReasonKind.CASTLING ->
                    "Because it moved the king to safety and brought out the rook."
                ReasonKind.CAPTURE -> {
                    val captured = ChessStrings.pieceTypeName(move.capturedPiece?.type ?: PieceType.PAWN, lang)
                    if (move.isEnPassant) {
                        "Because it captured the $enemyName pawn en passant."
                    } else {
                        "Because it captured the $enemyName $captured."
                    }
                }
                ReasonKind.PIN -> {
                    val pinned = ChessStrings.pieceTypeName(insight.pinnedPiece?.type ?: PieceType.KNIGHT, lang)
                    "Because it pinned the $enemyName $pinned to the king."
                }
                ReasonKind.ESCAPE_ATTACK ->
                    "Because it moved the $movedType out of danger."
                ReasonKind.ATTACK_PIECE -> {
                    val target = ChessStrings.pieceTypeName(insight.targetPiece?.type ?: PieceType.PAWN, lang)
                    "Because it attacked the $enemyName $target."
                }
                ReasonKind.DEFEND_PIECE -> {
                    val ally = ChessStrings.pieceTypeName(insight.allyPiece?.type ?: PieceType.PAWN, lang)
                    "Because it defended the threatened $ally."
                }
                ReasonKind.OPEN_PATH -> {
                    val opened = ChessStrings.pieceTypeName(insight.openedPiece?.type ?: PieceType.BISHOP, lang)
                    "Because it opened the path for the $opened."
                }
                ReasonKind.CONTROL_CENTRE ->
                    if (move.piece.type == PieceType.PAWN) {
                        "Because it took more space in the centre."
                    } else {
                        "Because it took control of the centre of the board."
                    }
                ReasonKind.DEVELOP_PIECE ->
                    "Because it brought the $movedType into the game."
                ReasonKind.IMPROVE_POSITION ->
                    "Because it is improving the position of this $movedType."
            }
        }
    }

    private fun buildEnglishHintReasonSentence(
        move: ChessMove,
        movedPieceAfter: Piece,
        enemyColor: PieceColor,
        insight: MoveInsight,
        lang: AppLanguage
    ): String {
        val enemyName = ChessStrings.colorName(enemyColor, lang)
        val movedType = ChessStrings.pieceTypeName(movedPieceAfter.type, lang)
        return when (insight.reason) {
            ReasonKind.CHECKMATE ->
                "This will deliver checkmate and win the game."
            ReasonKind.ESCAPE_CHECK ->
                "This will get your king out of check."
            ReasonKind.GIVE_CHECK ->
                "This will put the $enemyName king in check."
            ReasonKind.PROMOTION -> {
                val promo = ChessStrings.pieceTypeName(move.promotion ?: PieceType.QUEEN, lang)
                "This will turn the pawn into a strong $promo."
            }
            ReasonKind.CASTLING ->
                "This will move your king to safety and bring out the rook."
            ReasonKind.CAPTURE -> {
                val captured = ChessStrings.pieceTypeName(move.capturedPiece?.type ?: PieceType.PAWN, lang)
                if (move.isEnPassant) {
                    "This will capture the $enemyName pawn en passant."
                } else {
                    "This will capture the $enemyName $captured."
                }
            }
            ReasonKind.PIN -> {
                val pinned = ChessStrings.pieceTypeName(insight.pinnedPiece?.type ?: PieceType.KNIGHT, lang)
                "This will pin the $enemyName $pinned to the king."
            }
            ReasonKind.ESCAPE_ATTACK ->
                "This will move the $movedType out of danger."
            ReasonKind.ATTACK_PIECE -> {
                val target = ChessStrings.pieceTypeName(insight.targetPiece?.type ?: PieceType.PAWN, lang)
                "This will attack the $enemyName $target."
            }
            ReasonKind.DEFEND_PIECE -> {
                val ally = ChessStrings.pieceTypeName(insight.allyPiece?.type ?: PieceType.PAWN, lang)
                "This will defend the threatened $ally."
            }
            ReasonKind.OPEN_PATH -> {
                val opened = ChessStrings.pieceTypeName(insight.openedPiece?.type ?: PieceType.BISHOP, lang)
                "This will open the path for the $opened."
            }
            ReasonKind.CONTROL_CENTRE ->
                if (move.piece.type == PieceType.PAWN) {
                    "This will take more space in the centre."
                } else {
                    "This will control the centre of the board."
                }
            ReasonKind.DEVELOP_PIECE ->
                "This will bring the $movedType into the game."
            ReasonKind.IMPROVE_POSITION ->
                "This will improve the position of this $movedType."
        }
    }

    private fun buildHindiHintReasonSentence(
        move: ChessMove,
        movedPieceAfter: Piece,
        enemyColor: PieceColor,
        insight: MoveInsight,
        lang: AppLanguage
    ): String {
        val enemyOblique = ChessStrings.colorOblique(enemyColor, lang)
        return when (insight.reason) {
            ReasonKind.CHECKMATE ->
                "क्योंकि इससे शह और मात हो जाएगी और आप खेल जीत जाएंगे।"
            ReasonKind.ESCAPE_CHECK ->
                if (move.piece.type == PieceType.KING) {
                    "क्योंकि इससे राजा शह से बाहर निकल जाएगा।"
                } else {
                    "क्योंकि इससे राजा शह से बच जाएगा।"
                }
            ReasonKind.GIVE_CHECK ->
                "क्योंकि इससे $enemyOblique राजा को शह लग जाएगी।"
            ReasonKind.PROMOTION -> {
                val promo = ChessStrings.pieceTypeName(move.promotion ?: PieceType.QUEEN, lang)
                "क्योंकि इससे प्यादा मज़बूत $promo बन जाएगा।"
            }
            ReasonKind.CASTLING ->
                "क्योंकि इससे राजा सुरक्षित हो जाएगा और हाथी खेल में आ जाएगा।"
            ReasonKind.CAPTURE -> {
                val capturedPiece = move.capturedPiece ?: Piece(enemyColor, PieceType.PAWN)
                if (move.isEnPassant) {
                    "क्योंकि इससे आप $enemyOblique प्यादे को एन पासां से मार देंगे।"
                } else {
                    "क्योंकि इससे आप ${ChessStrings.pieceNameObliqueHindi(capturedPiece)} को मार देंगे।"
                }
            }
            ReasonKind.PIN -> {
                val pinnedPiece = insight.pinnedPiece ?: Piece(enemyColor, PieceType.KNIGHT)
                val pinVerb = if (ChessStrings.isFeminineHindi(pinnedPiece.type)) "हो जाएगी" else "हो जाएगा"
                "क्योंकि इससे ${ChessStrings.pieceName(pinnedPiece, lang)} राजा के सामने पिन $pinVerb।"
            }
            ReasonKind.ESCAPE_ATTACK ->
                if (ChessStrings.isFeminineHindi(movedPieceAfter.type)) {
                    "क्योंकि इससे रानी ख़तरे से बाहर निकल जाएगी।"
                } else {
                    "क्योंकि इससे ${ChessStrings.pieceTypeName(movedPieceAfter.type, lang)} ख़तरे से बाहर निकल जाएगा।"
                }
            ReasonKind.ATTACK_PIECE -> {
                val targetPiece = insight.targetPiece ?: Piece(enemyColor, PieceType.PAWN)
                "क्योंकि इससे ${ChessStrings.pieceNameObliqueHindi(targetPiece)} पर हमला हो जाएगा।"
            }
            ReasonKind.DEFEND_PIECE -> {
                val allyType = insight.allyPiece?.type ?: PieceType.PAWN
                val allyPhrase = if (ChessStrings.isFeminineHindi(allyType)) {
                    "ख़तरे में पड़ी रानी"
                } else {
                    "ख़तरे में पड़े ${ChessStrings.pieceTypeObliqueHindi(allyType)}"
                }
                "क्योंकि इससे $allyPhrase की रक्षा हो जाएगी।"
            }
            ReasonKind.OPEN_PATH -> {
                val openedType = insight.openedPiece?.type ?: PieceType.BISHOP
                "क्योंकि इससे ${ChessStrings.pieceTypeObliqueHindi(openedType)} के लिए रास्ता खुल जाएगा।"
            }
            ReasonKind.CONTROL_CENTRE ->
                if (move.piece.type == PieceType.PAWN) {
                    "क्योंकि इससे बीच में ज़्यादा जगह बन जाएगी।"
                } else {
                    "क्योंकि इससे बोर्ड के बीच पर नियंत्रण बन जाएगा।"
                }
            ReasonKind.DEVELOP_PIECE -> {
                val comeVerb = if (ChessStrings.isFeminineHindi(movedPieceAfter.type)) "आ जाएगी" else "आ जाएगा"
                "क्योंकि इससे ${ChessStrings.pieceTypeName(movedPieceAfter.type, lang)} खेल में आगे $comeVerb।"
            }
            ReasonKind.IMPROVE_POSITION ->
                "क्योंकि इससे ${ChessStrings.pieceTypeObliqueHindi(movedPieceAfter.type)} की स्थिति बेहतर हो जाएगी।"
        }
    }

    private fun buildNextSentence(
        move: ChessMove,
        movedPieceAfter: Piece,
        nextState: ChessState,
        moverColor: PieceColor,
        enemyColor: PieceColor,
        insight: MoveInsight,
        lang: AppLanguage
    ): String {
        val enemyName = ChessStrings.colorName(enemyColor, lang)

        return when (lang) {
            AppLanguage.HINDI -> {
                val enemyOblique = ChessStrings.colorOblique(enemyColor, lang)
                when {
                    nextState.status is GameStatus.Checkmate ->
                        "खेल समाप्त हो गया है।"
                    nextState.status is GameStatus.Stalemate ||
                        nextState.status is GameStatus.DrawInsufficientMaterial ||
                        nextState.status is GameStatus.DrawFiftyMove ->
                        "खेल ड्रॉ पर समाप्त हो गया है।"
                    nextState.status is GameStatus.Check ->
                        "अब $enemyOblique राजा को शह से बचना होगा।"
                    insight.pinnedPiece != null -> {
                        val pinnedName = ChessStrings.pieceName(insight.pinnedPiece, lang)
                        val canMove = if (ChessStrings.isFeminineHindi(insight.pinnedPiece.type)) "सकती" else "सकता"
                        "अब $pinnedName आज़ादी से नहीं चल $canMove।"
                    }
                    insight.targetPiece != null -> {
                        val targetOblique = ChessStrings.pieceNameObliqueHindi(insight.targetPiece)
                        if (pieceValue(insight.targetPiece.type) > pieceValue(movedPieceAfter.type) ||
                            isSquareUndefended(nextState, enemyColor, insight.targetPiece)
                        ) {
                            "अब $targetOblique को हटना होगा।"
                        } else {
                            "अब $targetOblique पर हमला है।"
                        }
                    }
                    movedPieceAfter.type == PieceType.PAWN &&
                        ((moverColor == PieceColor.WHITE && move.to.rank == 6) ||
                            (moverColor == PieceColor.BLACK && move.to.rank == 1)) ->
                        "अब यह प्यादा अगली चाल में प्रमोट होने के लिए तैयार है।"
                    insight.openedPiece != null -> {
                        val opened = ChessStrings.pieceTypeName(insight.openedPiece.type, lang)
                        val canComeOut = if (ChessStrings.isFeminineHindi(insight.openedPiece.type)) "सकती" else "सकता"
                        "अब $opened खेल में आगे निकल $canComeOut है।"
                    }
                    ChessEngine.isSquareAttacked(nextState.board, move.to, enemyColor) ->
                        // Nominative doer form ("काला" / "सफ़ेद") before "कर सकता है".
                        "अब $enemyName बदले में मोहरा मारने की कोशिश कर सकता है।"
                    else ->
                        // Oblique form ("काले को" / "सफ़ेद को") before postposition "को".
                        "अब $enemyOblique को जवाब देकर अपनी स्थिति बनानी होगी।"
                }
            }

            else -> when {
                nextState.status is GameStatus.Checkmate ->
                    "The game is over."
                nextState.status is GameStatus.Stalemate ||
                    nextState.status is GameStatus.DrawInsufficientMaterial ||
                    nextState.status is GameStatus.DrawFiftyMove ->
                    "The game ended in a draw."
                nextState.status is GameStatus.Check ->
                    "Now the $enemyName king has to escape check."
                insight.pinnedPiece != null -> {
                    val pinned = ChessStrings.pieceTypeName(insight.pinnedPiece.type, lang)
                    "Now the $enemyName $pinned cannot move freely."
                }
                insight.targetPiece != null -> {
                    val target = ChessStrings.pieceTypeName(insight.targetPiece.type, lang)
                    if (pieceValue(insight.targetPiece.type) > pieceValue(movedPieceAfter.type) ||
                        isSquareUndefended(nextState, enemyColor, insight.targetPiece)
                    ) {
                        "Now the $enemyName $target has to move away."
                    } else {
                        "Now the $enemyName $target is under attack."
                    }
                }
                movedPieceAfter.type == PieceType.PAWN &&
                    ((moverColor == PieceColor.WHITE && move.to.rank == 6) ||
                        (moverColor == PieceColor.BLACK && move.to.rank == 1)) ->
                    "Now this pawn is ready to promote next turn."
                insight.openedPiece != null -> {
                    val opened = ChessStrings.pieceTypeName(insight.openedPiece.type, lang)
                    "Now the $opened can move out into the game."
                }
                ChessEngine.isSquareAttacked(nextState.board, move.to, enemyColor) ->
                    "Now $enemyName may try to capture back or trade."
                else ->
                    "Now $enemyName has to respond and build its position."
            }
        }
    }

    // ------------------------------------------------------------------------
    // Real Board Position Detectors
    // ------------------------------------------------------------------------

    private fun findPrimaryAttackedEnemy(
        previousState: ChessState,
        nextState: ChessState,
        moverColor: PieceColor,
        move: ChessMove,
        movedPieceAfter: Piece
    ): Piece? {
        val enemyColor = moverColor.opposite()
        val directAttacks = squaresAttackedByPieceAt(nextState.board, move.to, movedPieceAfter)

        // Include newly discovered attacks on enemy pieces after vacating move.from.
        val candidates = mutableListOf<Pair<Square, Piece>>()
        for (sq in directAttacks) {
            val target = nextState.pieceAt(sq)
            if (target != null && target.color == enemyColor && target.type != PieceType.KING) {
                candidates.add(sq to target)
            }
        }
        for (idx in 0 until 64) {
            val sq = Square(idx / 8, idx % 8)
            val target = nextState.pieceAt(sq) ?: continue
            if (target.color != enemyColor || target.type == PieceType.KING) continue
            if (candidates.any { it.first == sq }) continue
            val wasAttacked = ChessEngine.isSquareAttacked(previousState.board, sq, moverColor)
            val nowAttacked = ChessEngine.isSquareAttacked(nextState.board, sq, moverColor)
            if (!wasAttacked && nowAttacked) {
                candidates.add(sq to target)
            }
        }

        if (candidates.isEmpty()) return null
        return candidates.maxWithOrNull(
            compareBy<Pair<Square, Piece>>(
                { pieceValue(it.second.type) },
                { if (!ChessEngine.isSquareAttacked(nextState.board, it.first, enemyColor)) 1 else 0 }
            )
        )?.second
    }

    private fun isSquareUndefended(state: ChessState, defenderColor: PieceColor, targetPiece: Piece): Boolean {
        for (idx in 0 until 64) {
            val sq = Square(idx / 8, idx % 8)
            if (state.pieceAt(sq) == targetPiece &&
                !ChessEngine.isSquareAttacked(state.board, sq, defenderColor)
            ) {
                return true
            }
        }
        return false
    }

    private fun findNewlyPinnedEnemyPiece(
        previousState: ChessState,
        nextState: ChessState,
        enemyColor: PieceColor
    ): Piece? {
        val prevPinned = ChessEngine.findPinnedSquares(previousState.board, enemyColor)
        val nextPinned = ChessEngine.findPinnedSquares(nextState.board, enemyColor)
        val newlyPinned = nextPinned - prevPinned
        return newlyPinned
            .mapNotNull { nextState.pieceAt(it) }
            .maxByOrNull { pieceValue(it.type) }
    }

    private fun didEscapeAttack(
        previousState: ChessState,
        nextState: ChessState,
        moverColor: PieceColor,
        enemyColor: PieceColor,
        move: ChessMove
    ): Boolean {
        val wasAttacked = ChessEngine.isSquareAttacked(previousState.board, move.from, enemyColor)
        if (!wasAttacked) return false
        val stillAttacked = ChessEngine.isSquareAttacked(nextState.board, move.to, enemyColor)
        if (!stillAttacked) return true
        val wasDefended = ChessEngine.isSquareAttacked(previousState.board, move.from, moverColor)
        val nowDefended = ChessEngine.isSquareAttacked(nextState.board, move.to, moverColor)
        return !wasDefended && nowDefended
    }

    private fun findNewlyDefendedThreatenedAlly(
        previousState: ChessState,
        nextState: ChessState,
        moverColor: PieceColor,
        enemyColor: PieceColor,
        move: ChessMove,
        movedPieceAfter: Piece
    ): Piece? {
        val defendedByMoved = squaresAttackedByPieceAt(nextState.board, move.to, movedPieceAfter)
        val candidates = mutableListOf<Piece>()
        for (sq in defendedByMoved) {
            if (sq == move.to) continue
            val ally = nextState.pieceAt(sq) ?: continue
            if (ally.color != moverColor || ally.type == PieceType.KING) continue
            val wasThreatened = ChessEngine.isSquareAttacked(previousState.board, sq, enemyColor)
            val isStillThreatened = ChessEngine.isSquareAttacked(nextState.board, sq, enemyColor)
            if (wasThreatened && isStillThreatened) {
                candidates.add(ally)
            }
        }
        return candidates.maxByOrNull { pieceValue(it.type) }
    }

    private fun findOpenedFriendlySlider(
        previousState: ChessState,
        nextState: ChessState,
        moverColor: PieceColor,
        move: ChessMove
    ): Piece? {
        val opened = mutableListOf<Pair<Piece, Int>>()
        for (idx in 0 until 64) {
            val sq = Square(idx / 8, idx % 8)
            if (sq == move.from || sq == move.to) continue
            val piece = previousState.pieceAt(sq) ?: continue
            if (piece.color != moverColor) continue
            if (piece.type != PieceType.BISHOP && piece.type != PieceType.ROOK && piece.type != PieceType.QUEEN) {
                continue
            }
            if (nextState.pieceAt(sq) != piece) continue

            val beforeReach = squaresAttackedByPieceAt(previousState.board, sq, piece)
            // Only count sliders whose ray actually stopped on move.from before the move.
            if (move.from !in beforeReach) continue
            val afterReach = squaresAttackedByPieceAt(nextState.board, sq, piece)
            val gain = (afterReach - beforeReach).size
            if (gain >= 2) {
                opened.add(piece to gain)
            }
        }
        // Prefer bishops first (e.g. e2->e3 opening the bishop), then rook, then queen.
        return opened.maxWithOrNull(
            compareBy<Pair<Piece, Int>>(
                {
                    when (it.first.type) {
                        PieceType.BISHOP -> 3
                        PieceType.ROOK -> 2
                        PieceType.QUEEN -> 1
                        else -> 0
                    }
                },
                { it.second }
            )
        )?.first
    }

    private fun controlsCentre(
        nextState: ChessState,
        move: ChessMove,
        movedPieceAfter: Piece
    ): Boolean {
        if (move.to in CENTRE_SQUARES) return true
        val attacked = squaresAttackedByPieceAt(nextState.board, move.to, movedPieceAfter)
        if (attacked.any { it in CENTRE_SQUARES }) return true
        return move.piece.type == PieceType.PAWN && move.to in EXTENDED_CENTRE_SQUARES
    }

    private fun squaresAttackedByPieceAt(board: List<Piece?>, sq: Square, piece: Piece): Set<Square> {
        val result = mutableSetOf<Square>()
        when (piece.type) {
            PieceType.PAWN -> {
                val dr = if (piece.color == PieceColor.WHITE) 1 else -1
                for (df in intArrayOf(-1, 1)) {
                    val r = sq.rank + dr
                    val f = sq.file + df
                    if (Square.isValid(r, f)) result.add(Square(r, f))
                }
            }
            PieceType.KNIGHT -> {
                val offsets = arrayOf(
                    2 to 1, 2 to -1, -2 to 1, -2 to -1,
                    1 to 2, 1 to -2, -1 to 2, -1 to -2
                )
                for ((dr, df) in offsets) {
                    val r = sq.rank + dr
                    val f = sq.file + df
                    if (Square.isValid(r, f)) result.add(Square(r, f))
                }
            }
            PieceType.BISHOP -> addRayAttacks(board, sq, BISHOP_DIRS, result)
            PieceType.ROOK -> addRayAttacks(board, sq, ROOK_DIRS, result)
            PieceType.QUEEN -> {
                addRayAttacks(board, sq, BISHOP_DIRS, result)
                addRayAttacks(board, sq, ROOK_DIRS, result)
            }
            PieceType.KING -> {
                for (dr in -1..1) {
                    for (df in -1..1) {
                        if (dr == 0 && df == 0) continue
                        val r = sq.rank + dr
                        val f = sq.file + df
                        if (Square.isValid(r, f)) result.add(Square(r, f))
                    }
                }
            }
        }
        return result
    }

    private fun addRayAttacks(
        board: List<Piece?>,
        sq: Square,
        dirs: Array<Pair<Int, Int>>,
        out: MutableSet<Square>
    ) {
        for ((dr, df) in dirs) {
            var r = sq.rank + dr
            var f = sq.file + df
            while (Square.isValid(r, f)) {
                val next = Square(r, f)
                out.add(next)
                if (board[r * 8 + f] != null) break
                r += dr
                f += df
            }
        }
    }

    private fun pieceValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 1
        PieceType.KNIGHT -> 3
        PieceType.BISHOP -> 3
        PieceType.ROOK -> 5
        PieceType.QUEEN -> 9
        PieceType.KING -> 100
    }

    private val ROOK_DIRS = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private val BISHOP_DIRS = arrayOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
}
