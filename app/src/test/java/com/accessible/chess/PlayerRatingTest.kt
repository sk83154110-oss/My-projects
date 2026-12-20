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

    @Test fun levelBandsMeetAtTheirEdges() {
        assertEquals(PlayerLevel.BEGINNER, PlayerLevel.forRating(599))
        assertEquals(PlayerLevel.BEGINNER, PlayerLevel.forRating(600))
        assertEquals(PlayerLevel.BEGINNER, PlayerLevel.forRating(749))
        assertEquals(PlayerLevel.NOVICE, PlayerLevel.forRating(750))
        assertEquals(PlayerLevel.NOVICE, PlayerLevel.forRating(899))
        assertEquals(PlayerLevel.LEARNER, PlayerLevel.forRating(900))
        assertEquals(PlayerLevel.SENIOR_MASTER, PlayerLevel.forRating(3149))
        assertEquals(PlayerLevel.GRANDMASTER, PlayerLevel.forRating(3150))
        assertEquals(PlayerLevel.GRANDMASTER, PlayerLevel.forRating(3190))
    }

    @Test fun levelsAreEighteenBandsInOrder() {
        val levels = PlayerLevel.all()
        assertEquals(18, levels.size)
        levels.forEachIndexed { index, level ->
            assertEquals(index + 1, level.number)
            if (index > 0) assertEquals(levels[index - 1].maxRating + 1, level.minRating)
        }
        assertEquals(600, levels.first().minRating)
        assertEquals(3190, levels.last().maxRating)
        assertEquals("Beginner", PlayerLevel.BEGINNER.displayName)
        assertEquals("Novice", PlayerLevel.NOVICE.displayName)
        assertEquals("Senior Master", PlayerLevel.SENIOR_MASTER.displayName)
        assertEquals("Grandmaster", PlayerLevel.GRANDMASTER.displayName)
    }
}
