package com.accessible.chess

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerRatingTest {
    @Test fun eloStep() {
        assertEquals(616, PlayerRating.updatedRating(600, 600, 1.0))
        assertEquals(600, PlayerRating.updatedRating(600, 600, 0.5))
        assertEquals(600, PlayerRating.updatedRating(600, 600, 0.0))
        assertEquals(624, PlayerRating.updatedRating(600, 800, 1.0))
        assertEquals(3190, PlayerRating.updatedRating(3180, 3150, 1.0))
        assertEquals(600, PlayerRating.updatedRating(600, 620, 0.0))
    }

    @Test fun opponentRatingAndLimits() {
        assertEquals(800, PlayerRating.opponentRating(AiDifficulty.EASY))
        assertEquals(1200, PlayerRating.opponentRating(AiDifficulty.MEDIUM))
        assertEquals(1600, PlayerRating.opponentRating(AiDifficulty.HARD))
        assertEquals(2400, PlayerRating.opponentRating(AiDifficulty.HARD, stockfishRating = 2400))
        assertEquals(1500, PlayerRating.opponentRating(AiDifficulty.EASY, maiaRating = 1500))
        assertEquals(5, PlayerRating.UNRATED_GAMES)
        assertEquals(600, PlayerRating.STARTING_RATING)
        assertEquals(32, PlayerRating.K_FACTOR)
        assertEquals(0, PlayerRating.clamp(0))
        assertEquals(3190, PlayerRating.clamp(4000))
    }
}
