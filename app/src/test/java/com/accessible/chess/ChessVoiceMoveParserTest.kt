package com.accessible.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessVoiceMoveParserTest {

    @Test
    fun runtimeGrammarsStayWithinVoskEntryCapAndContainCorePhrases() {
        for (language in VoiceInputLanguage.entries) {
            val json = ChessVoiceVocabulary.grammarJson(language)
            assertTrue(json.startsWith("[") && json.endsWith("]"))
            val entries = when (language) {
                VoiceInputLanguage.HINDI -> ChessVoiceVocabulary.buildHindiSentences()
                VoiceInputLanguage.ENGLISH -> ChessVoiceVocabulary.buildEnglishSentences()
            }
            assertTrue("Grammar entries for $language exceeded 30000: ${entries.size}", entries.size <= 30_000)
            assertTrue(entries.contains("[unk]"))
        }

        val hindiEntries = ChessVoiceVocabulary.buildHindiSentences()
        assertTrue(hindiEntries.contains("घोड़ा को जी एक से एफ़ तीन"))
        assertTrue(hindiEntries.contains("छोटी कैसलिंग"))
        assertTrue(hindiEntries.contains("वापस"))

        val englishEntries = ChessVoiceVocabulary.buildEnglishSentences()
        assertTrue(englishEntries.contains("knight g one to f three"))
        assertTrue(englishEntries.contains("castle short"))
        assertTrue(englishEntries.contains("undo"))
    }

    @Test
    fun parsesHindiAndEnglishMovesIncludingFillersAndAlgebraicTokens() {
        val initial = ChessEngine.initialState()

        // Hindi explicit piece + from + to (both with and without nukta in एफ)
        val hiKnightNukta = ChessVoiceMoveParser.parse(
            listOf("घोड़ा", "जी", "एक", "से", "एफ़", "तीन"),
            VoiceInputLanguage.HINDI,
            initial,
            PieceColor.WHITE
        )
        assertTrue(hiKnightNukta is VoiceMoveParseResult.Move)
        assertEquals("g1", (hiKnightNukta as VoiceMoveParseResult.Move).move.from.toAlgebraic())
        assertEquals("f3", hiKnightNukta.move.to.toAlgebraic())

        val hiKnightInflected = ChessVoiceMoveParser.parse(
            listOf("घोड़े", "को", "जी", "एक", "से", "एफ", "तीन"),
            VoiceInputLanguage.HINDI,
            initial,
            PieceColor.WHITE
        )
        assertTrue(hiKnightInflected is VoiceMoveParseResult.Move)
        assertEquals("g1", (hiKnightInflected as VoiceMoveParseResult.Move).move.from.toAlgebraic())
        assertEquals("f3", hiKnightInflected.move.to.toAlgebraic())

        // Hindi single destination with filler including "दो" (both rank 2 and verb filler)
        val hiPawnE4 = ChessVoiceMoveParser.parse(
            listOf("ई", "चार", "पर", "कर", "दो"),
            VoiceInputLanguage.HINDI,
            initial,
            PieceColor.WHITE
        )
        assertTrue(hiPawnE4 is VoiceMoveParseResult.Move)
        assertEquals("e2", (hiPawnE4 as VoiceMoveParseResult.Move).move.from.toAlgebraic())
        assertEquals("e4", hiPawnE4.move.to.toAlgebraic())

        // Hindi piece + destination disambiguates Knight g1->f3 from Pawn f2->f3
        val hiKnightToF3 = ChessVoiceMoveParser.parse(
            listOf("घोड़ा", "एफ", "तीन"),
            VoiceInputLanguage.HINDI,
            initial,
            PieceColor.WHITE
        )
        assertTrue(hiKnightToF3 is VoiceMoveParseResult.Move)
        assertEquals(PieceType.KNIGHT, (hiKnightToF3 as VoiceMoveParseResult.Move).move.piece.type)
        assertEquals("f3", hiKnightToF3.move.to.toAlgebraic())

        // English piece + from + to, article filler "a", punctuation, and algebraic "g1"
        val enKnight = ChessVoiceMoveParser.parse(
            listOf("knight", "g", "one", "to", "f", "three"),
            VoiceInputLanguage.ENGLISH,
            initial,
            PieceColor.WHITE
        )
        assertTrue(enKnight is VoiceMoveParseResult.Move)
        assertEquals("g1", (enKnight as VoiceMoveParseResult.Move).move.from.toAlgebraic())
        assertEquals("f3", enKnight.move.to.toAlgebraic())

        val enArticleAndAlgebraic = ChessVoiceMoveParser.parse(
            listOf("move", "a", "knight", "to", "f3."),
            VoiceInputLanguage.ENGLISH,
            initial,
            PieceColor.WHITE
        )
        assertTrue(enArticleAndAlgebraic is VoiceMoveParseResult.Move)
        assertEquals("g1", (enArticleAndAlgebraic as VoiceMoveParseResult.Move).move.from.toAlgebraic())
        assertEquals("f3", enArticleAndAlgebraic.move.to.toAlgebraic())

        // English pawn move destination only
        val enE4 = ChessVoiceMoveParser.parse(
            listOf("e", "four"),
            VoiceInputLanguage.ENGLISH,
            initial,
            PieceColor.WHITE
        )
        assertTrue(enE4 is VoiceMoveParseResult.Move)
        assertEquals("e2", (enE4 as VoiceMoveParseResult.Move).move.from.toAlgebraic())
        assertEquals("e4", enE4.move.to.toAlgebraic())
    }

    @Test
    fun parsesAmbiguousDisambiguatedIllegalNoMovePromotionCastlingUndoAndNotUnderstood() {
        val initial = ChessEngine.initialState()

        // Ambiguous destination on initial board: f3 can be reached by Pawn f2 and Knight g1.
        val ambiguousTwoTypes = ChessVoiceMoveParser.parse(
            listOf("f", "three"),
            VoiceInputLanguage.ENGLISH,
            initial,
            PieceColor.WHITE
        )
        assertTrue(ambiguousTwoTypes is VoiceMoveParseResult.Ambiguous)
        assertEquals(2, (ambiguousTwoTypes as VoiceMoveParseResult.Ambiguous).candidates.size)

        // Two knights can both reach d5 -> Ambiguous, then disambiguated by from square.
        val twoKnightsState = ChessEngine.fromFen("4k3/8/8/8/8/2N1N3/8/4K3 w - - 0 1")
        val ambKnightsHi = ChessVoiceMoveParser.parse(
            listOf("घोड़ा", "डी", "पांच"),
            VoiceInputLanguage.HINDI,
            twoKnightsState,
            PieceColor.WHITE
        )
        assertTrue(ambKnightsHi is VoiceMoveParseResult.Ambiguous)
        assertEquals("d5", (ambKnightsHi as VoiceMoveParseResult.Ambiguous).to.toAlgebraic())
        assertEquals(2, ambKnightsHi.candidates.size)

        val disambigKnights = ChessVoiceMoveParser.parse(
            listOf("knight", "c3", "to", "d5"),
            VoiceInputLanguage.ENGLISH,
            twoKnightsState,
            PieceColor.WHITE
        )
        assertTrue(disambigKnights is VoiceMoveParseResult.Move)
        assertEquals("c3", (disambigKnights as VoiceMoveParseResult.Move).move.from.toAlgebraic())
        assertEquals("d5", disambigKnights.move.to.toAlgebraic())

        // Illegal two-square command (g1 knight cannot jump to c3) -> Illegal(g1, c3)
        val illegalKnight = ChessVoiceMoveParser.parse(
            listOf("घोड़े", "को", "जी", "एक", "से", "सी", "तीन"),
            VoiceInputLanguage.HINDI,
            initial,
            PieceColor.WHITE
        )
        assertEquals(
            VoiceMoveParseResult.Illegal(Square.fromAlgebraic("g1"), Square.fromAlgebraic("c3")),
            illegalKnight
        )

        // No legal move to a5 with queen on initial board -> NoMove(a5, QUEEN)
        val noQueenMove = ChessVoiceMoveParser.parse(
            listOf("queen", "a", "five"),
            VoiceInputLanguage.ENGLISH,
            initial,
            PieceColor.WHITE
        )
        assertEquals(
            VoiceMoveParseResult.NoMove(Square.fromAlgebraic("a5"), PieceType.QUEEN),
            noQueenMove
        )

        // Promotion detection
        val promoState = ChessEngine.fromFen("k7/4P3/8/8/8/8/8/4K3 w - - 0 1")
        val promoResult = ChessVoiceMoveParser.parse(
            listOf("ई", "आठ"),
            VoiceInputLanguage.HINDI,
            promoState,
            PieceColor.WHITE
        )
        assertTrue(promoResult is VoiceMoveParseResult.NeedsPromotion)
        val needsPromo = promoResult as VoiceMoveParseResult.NeedsPromotion
        assertEquals("e7", needsPromo.from.toAlgebraic())
        assertEquals("e8", needsPromo.to.toAlgebraic())
        assertEquals(4, needsPromo.options.size)

        // Castling commands in both Hindi and English
        assertEquals(
            VoiceMoveParseResult.Castle(kingside = true),
            ChessVoiceMoveParser.parse(listOf("छोटी", "कैसलिंग"), VoiceInputLanguage.HINDI, initial, PieceColor.WHITE)
        )
        assertEquals(
            VoiceMoveParseResult.Castle(kingside = false),
            ChessVoiceMoveParser.parse(listOf("कैसलिंग", "बड़ी"), VoiceInputLanguage.HINDI, initial, PieceColor.WHITE)
        )
        assertEquals(
            VoiceMoveParseResult.Castle(kingside = true),
            ChessVoiceMoveParser.parse(listOf("castle", "kingside"), VoiceInputLanguage.ENGLISH, initial, PieceColor.WHITE)
        )
        assertEquals(
            VoiceMoveParseResult.Castle(kingside = false),
            ChessVoiceMoveParser.parse(listOf("long", "castle"), VoiceInputLanguage.ENGLISH, initial, PieceColor.WHITE)
        )

        // Undo commands
        assertEquals(
            VoiceMoveParseResult.Undo,
            ChessVoiceMoveParser.parse(listOf("वापस"), VoiceInputLanguage.HINDI, initial, PieceColor.WHITE)
        )
        assertEquals(
            VoiceMoveParseResult.Undo,
            ChessVoiceMoveParser.parse(listOf("अनडू"), VoiceInputLanguage.HINDI, initial, PieceColor.WHITE)
        )
        assertEquals(
            VoiceMoveParseResult.Undo,
            ChessVoiceMoveParser.parse(listOf("undo"), VoiceInputLanguage.ENGLISH, initial, PieceColor.WHITE)
        )

        // Not understood on noise / empty / filler-only
        assertEquals(
            VoiceMoveParseResult.NotUnderstood,
            ChessVoiceMoveParser.parse(listOf("[unk]"), VoiceInputLanguage.HINDI, initial, PieceColor.WHITE)
        )
        assertEquals(
            VoiceMoveParseResult.NotUnderstood,
            ChessVoiceMoveParser.parse(listOf("move", "the"), VoiceInputLanguage.ENGLISH, initial, PieceColor.WHITE)
        )
    }
}
