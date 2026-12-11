package com.accessible.chess

/**
 * Generates short, plain-language game-end explanations in English or Hindi (Devanagari).
 * Explains why checkmate, stalemate, or draw occurred and suggests a concrete alternative
 * move from the position that could have avoided that ending.
 */
object ChessGameEndExplainer {

    fun explainGameEnd(
        finalState: ChessState,
        history: List<ChessState>,
        lang: AppLanguage
    ): String {
        return when (val status = finalState.status) {
            is GameStatus.Checkmate -> explainCheckmate(finalState, history, status.winner, lang)
            is GameStatus.Stalemate -> explainStalemate(finalState, history, lang)
            is GameStatus.DrawInsufficientMaterial -> explainInsufficientMaterial(finalState, history, lang)
            is GameStatus.DrawFiftyMove -> explainFiftyMoveDraw(lang)
            else -> ""
        }
    }

    private fun explainCheckmate(
        finalState: ChessState,
        history: List<ChessState>,
        winner: PieceColor,
        lang: AppLanguage
    ): String {
        val loser = winner.opposite()
        val matingMove = finalState.lastMove
        // Find the losing side's turn just before the final mating move to suggest an escape.
        val loserTurnBeforeMate = history.dropLast(1).lastOrNull()?.takeIf { it.turn == loser }
        val savingMove = loserTurnBeforeMate?.let { findMoveAvoidingImmediateMate(it) }

        val reasonSentence = if (matingMove != null) {
            when (lang) {
                AppLanguage.ENGLISH -> {
                    val pieceDesc = ChessStrings.pieceName(matingMove.piece, lang).replaceFirstChar { it.uppercase() }
                    "$pieceDesc moved from ${matingMove.from.toSpoken()} to ${matingMove.to.toSpoken()}, trapping ${loser.label}'s king in check with no escape."
                }
                AppLanguage.HINDI -> {
                    val pieceDesc = ChessStrings.pieceName(matingMove.piece, lang)
                    val wentVerb = if (ChessStrings.isFeminineHindi(matingMove.piece.type)) "गई" else "गया"
                    val fromSq = ChessStrings.squareSpoken(matingMove.from, lang)
                    val toSq = ChessStrings.squareSpoken(matingMove.to, lang)
                    "$pieceDesc $fromSq से $toSq पर $wentVerb, जिससे ${ChessStrings.colorName(loser, lang)} राजा शह में फँस गया और कोई चाल नहीं बची।"
                }
            }
        } else {
            when (lang) {
                AppLanguage.ENGLISH -> "${loser.capitalized()}'s king is in check with no legal way to escape, block, or capture the attacker."
                AppLanguage.HINDI -> "${ChessStrings.colorName(loser, lang)} राजा शह में है और बचने या हमला रोकने की कोई वैध चाल नहीं है।"
            }
        }

        val adviceSentence = if (savingMove != null) {
            when (lang) {
                AppLanguage.ENGLISH -> {
                    val pieceLabel = savingMove.piece.type.label
                    "If ${loser.capitalized()} had moved the $pieceLabel from ${savingMove.from.toSpoken()} to ${savingMove.to.toSpoken()} instead, ${loser.capitalized()} could have avoided checkmate."
                }
                AppLanguage.HINDI -> {
                    val pieceLabel = ChessStrings.pieceTypeObliqueHindi(savingMove.piece.type)
                    val fromSq = ChessStrings.squareSpoken(savingMove.from, lang)
                    val toSq = ChessStrings.squareSpoken(savingMove.to, lang)
                    val loserOblique = ChessStrings.colorOblique(loser, lang)
                    "अगर $loserOblique ने इसके बजाय $pieceLabel को $fromSq से $toSq पर चला होता, तो शह और मात से बचा जा सकता था।"
                }
            }
        } else {
            when (lang) {
                AppLanguage.ENGLISH -> "Giving the king an escape square or defending the mating square earlier could have avoided checkmate."
                AppLanguage.HINDI -> "पहले ही राजा के लिए सुरक्षित खाना बनाने या हमलावर खाने की रक्षा करने से शह और मात से बचा जा सकता था।"
            }
        }

        return "$reasonSentence $adviceSentence"
    }

    private fun explainStalemate(
        finalState: ChessState,
        history: List<ChessState>,
        lang: AppLanguage
    ): String {
        val trappedSide = finalState.turn
        val moverSide = trappedSide.opposite()
        val lastMove = finalState.lastMove
        val stateBeforeStalemate = history.lastOrNull()
        val betterMove = stateBeforeStalemate?.let { findAlternativeAvoidingStalemate(it) }

        val reasonSentence = if (lastMove != null) {
            when (lang) {
                AppLanguage.ENGLISH -> {
                    val pieceDesc = ChessStrings.pieceName(lastMove.piece, lang).replaceFirstChar { it.uppercase() }
                    "$pieceDesc moved from ${lastMove.from.toSpoken()} to ${lastMove.to.toSpoken()}, leaving ${trappedSide.label} with no legal moves even though the king is not in check."
                }
                AppLanguage.HINDI -> {
                    val pieceDesc = ChessStrings.pieceName(lastMove.piece, lang)
                    val wentVerb = if (ChessStrings.isFeminineHindi(lastMove.piece.type)) "गई" else "गया"
                    val fromSq = ChessStrings.squareSpoken(lastMove.from, lang)
                    val toSq = ChessStrings.squareSpoken(lastMove.to, lang)
                    "$pieceDesc $fromSq से $toSq पर $wentVerb, जिससे ${ChessStrings.colorOblique(trappedSide, lang)} के पास कोई वैध चाल नहीं बची जबकि राजा शह में नहीं था।"
                }
            }
        } else {
            when (lang) {
                AppLanguage.ENGLISH -> "${trappedSide.capitalized()} has no legal moves left while not in check, so the game ends in a stalemate draw."
                AppLanguage.HINDI -> "${ChessStrings.colorOblique(trappedSide, lang)} के पास कोई वैध चाल नहीं बची और राजा शह में भी नहीं है, इसलिए खेल स्टेलमेट हो गया।"
            }
        }

        val adviceSentence = if (betterMove != null) {
            val givesMate = ChessEngine.applyMove(stateBeforeStalemate, betterMove).status is GameStatus.Checkmate
            when (lang) {
                AppLanguage.ENGLISH -> {
                    val pieceLabel = betterMove.piece.type.label
                    val outcome = if (givesMate) "won by checkmate" else "avoided stalemate and kept playing"
                    "If ${moverSide.capitalized()} had moved the $pieceLabel from ${betterMove.from.toSpoken()} to ${betterMove.to.toSpoken()} instead, ${moverSide.capitalized()} could have $outcome."
                }
                AppLanguage.HINDI -> {
                    val pieceLabel = ChessStrings.pieceTypeObliqueHindi(betterMove.piece.type)
                    val fromSq = ChessStrings.squareSpoken(betterMove.from, lang)
                    val toSq = ChessStrings.squareSpoken(betterMove.to, lang)
                    val moverOblique = ChessStrings.colorOblique(moverSide, lang)
                    val outcome = if (givesMate) "शह और मात से जीत मिलती" else "स्टेलमेट से बचा जा सकता था"
                    "अगर $moverOblique ने इसके बजाय $pieceLabel को $fromSq से $toSq पर चला होता, तो $outcome।"
                }
            }
        } else {
            when (lang) {
                AppLanguage.ENGLISH -> "Giving ${trappedSide.label}'s king a legal square or delivering check would have avoided stalemate."
                AppLanguage.HINDI -> "${ChessStrings.colorOblique(trappedSide, lang)} राजा को एक वैध खाना देने या शह देने से स्टेलमेट से बचा जा सकता था।"
            }
        }

        return "$reasonSentence $adviceSentence"
    }

    private fun explainInsufficientMaterial(
        finalState: ChessState,
        history: List<ChessState>,
        lang: AppLanguage
    ): String {
        val lastMove = finalState.lastMove
        val prevState = history.lastOrNull()
        val moverSide = finalState.turn.opposite()
        val keepMaterialMove = prevState?.let { findMoveAvoidingInsufficientMaterial(it) }

        val reasonSentence = if (lastMove?.capturedPiece != null) {
            when (lang) {
                AppLanguage.ENGLISH -> {
                    val actor = ChessStrings.pieceName(lastMove.piece, lang).replaceFirstChar { it.uppercase() }
                    val captured = ChessStrings.pieceName(lastMove.capturedPiece, lang)
                    "$actor captured $captured on ${lastMove.to.toSpoken()}, leaving neither side with enough pieces to force checkmate."
                }
                AppLanguage.HINDI -> {
                    val actor = ChessStrings.pieceNameObliqueHindi(lastMove.piece)
                    val captured = ChessStrings.pieceNameObliqueHindi(lastMove.capturedPiece)
                    val toSq = ChessStrings.squareSpoken(lastMove.to, lang)
                    "$actor ने $toSq पर $captured को मारा, जिससे किसी भी पक्ष के पास शह और मात देने लायक मोहरे नहीं बचे।"
                }
            }
        } else {
            when (lang) {
                AppLanguage.ENGLISH -> "Neither side has enough pieces left on the board to deliver checkmate."
                AppLanguage.HINDI -> "बोर्ड पर किसी भी पक्ष के पास शह और मात देने के लिए पर्याप्त मोहरे नहीं बचे हैं।"
            }
        }

        val adviceSentence = if (keepMaterialMove != null) {
            when (lang) {
                AppLanguage.ENGLISH -> {
                    val pieceLabel = keepMaterialMove.piece.type.label
                    "If ${moverSide.capitalized()} had moved the $pieceLabel from ${keepMaterialMove.from.toSpoken()} to ${keepMaterialMove.to.toSpoken()} instead, enough pieces would have remained to keep playing."
                }
                AppLanguage.HINDI -> {
                    val pieceLabel = ChessStrings.pieceTypeObliqueHindi(keepMaterialMove.piece.type)
                    val fromSq = ChessStrings.squareSpoken(keepMaterialMove.from, lang)
                    val toSq = ChessStrings.squareSpoken(keepMaterialMove.to, lang)
                    val moverOblique = ChessStrings.colorOblique(moverSide, lang)
                    "अगर $moverOblique ने इसके बजाय $pieceLabel को $fromSq से $toSq पर चला होता, तो खेल जारी रखने के लिए पर्याप्त मोहरे बचे रहते।"
                }
            }
        } else {
            when (lang) {
                AppLanguage.ENGLISH -> "Avoiding equal piece trades earlier and keeping a pawn, rook, or queen could have prevented this draw."
                AppLanguage.HINDI -> "पहले बराबरी के मोहरे न बदलकर प्यादा, हाथी या रानी बचाने से यह ड्रॉ रोका जा सकता था।"
            }
        }

        return "$reasonSentence $adviceSentence"
    }

    private fun explainFiftyMoveDraw(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH ->
            "Fifty consecutive moves were played by both sides without moving a pawn or capturing a piece. Advancing a pawn or making a capture earlier would have reset the count and avoided the draw."
        AppLanguage.HINDI ->
            "दोनों पक्षों ने बिना कोई प्यादा चले या मोहरा मारे लगातार पचास चालें खेलीं। पहले कोई प्यादा चलने या मोहरा मारने से गिनती फिर से शुरू हो जाती और ड्रॉ से बचा जा सकता था।"
    }

    /** Finds a legal move from [loserState] that prevents the opponent from delivering mate on the next move. */
    private fun findMoveAvoidingImmediateMate(loserState: ChessState): ChessMove? {
        val legal = ChessEngine.allLegalMoves(loserState)
        val safeMoves = legal.filter { move ->
            val after = ChessEngine.applyMove(loserState, move)
            if (after.status is GameStatus.Checkmate) return@filter true
            val oppMoves = ChessEngine.allLegalMoves(after)
            oppMoves.none { ChessEngine.applyMove(after, it).status is GameStatus.Checkmate }
        }
        if (safeMoves.isEmpty()) return null
        // Prefer king escape or capturing an attacking piece so the advice is intuitive.
        return safeMoves.firstOrNull { it.piece.type == PieceType.KING }
            ?: safeMoves.firstOrNull { it.isCapture }
            ?: safeMoves.first()
    }

    /** Finds a legal move from [stateBeforeStalemate] that wins by checkmate or avoids stalemate. */
    private fun findAlternativeAvoidingStalemate(stateBeforeStalemate: ChessState): ChessMove? {
        val legal = ChessEngine.allLegalMoves(stateBeforeStalemate)
        // First prefer an immediate checkmate if one existed.
        legal.firstOrNull { ChessEngine.applyMove(stateBeforeStalemate, it).status is GameStatus.Checkmate }
            ?.let { return it }
        // Otherwise pick a move that keeps the game active (preferring checks or non-hanging moves).
        val activeMoves = legal.filter { !ChessEngine.applyMove(stateBeforeStalemate, it).status.isGameOver }
        if (activeMoves.isEmpty()) return null
        return activeMoves.firstOrNull { ChessEngine.applyMove(stateBeforeStalemate, it).status is GameStatus.Check }
            ?: activeMoves.first()
    }

    /** Finds a legal move from [prevState] that keeps mating material on the board. */
    private fun findMoveAvoidingInsufficientMaterial(prevState: ChessState): ChessMove? {
        val legal = ChessEngine.allLegalMoves(prevState)
        return legal.firstOrNull { move ->
            val after = ChessEngine.applyMove(prevState, move)
            after.status !is GameStatus.DrawInsufficientMaterial && after.status !is GameStatus.Stalemate
        }
    }
}
