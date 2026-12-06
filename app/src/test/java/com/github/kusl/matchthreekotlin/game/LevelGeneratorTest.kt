package com.github.kusl.matchthreekotlin.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelGeneratorTest {

    @Test
    fun `level one is a gentle intro`() {
        val level = LevelGenerator.generate(1)
        assertEquals(Difficulty.INTRO, level.difficulty)
        assertEquals(30, level.moves)
        assertEquals(4, level.colorCount)
        assertEquals(GoalType.CREATE_SPECIALS, level.goal.type)
        assertTrue(level.crates.isEmpty() && level.frozen.isEmpty() && level.jelly.isEmpty())
        assertFalse(level.isTimed)
    }

    @Test
    fun `every fifth level is timed only when timed challenges are on`() {
        assertFalse(LevelGenerator.generate(5).isTimed)
        val timed = LevelGenerator.generate(5, timedChallengesEnabled = true)
        assertTrue(timed.isTimed)
        assertEquals(60, timed.timeLimit)
        assertEquals(LevelGenerator.UNLIMITED_MOVES, timed.moves)
        assertNull(LevelGenerator.generate(6, timedChallengesEnabled = true).timeLimit)
    }

    @Test
    fun `chapter ends with a boss and milestones give rewards`() {
        val boss = LevelGenerator.generate(25)
        assertEquals(Difficulty.BOSS, boss.difficulty)
        assertEquals(RewardType.CHAPTER_CHEST, boss.reward.type)
        assertEquals(RewardType.GRAND_TROPHY, LevelGenerator.generate(100).reward.type)
        assertEquals(RewardType.MINI_CHEST, LevelGenerator.generate(10).reward.type)
        assertEquals(RewardType.NONE, LevelGenerator.generate(11).reward.type)
    }

    @Test
    fun `jelly levels lay out exactly the target number of jelly cells`() {
        val level = LevelGenerator.generate(3)
        assertEquals(GoalType.CLEAR_JELLY, level.goal.type)
        assertEquals(level.goal.target, level.jelly.size)
    }

    @Test
    fun `obstacles stay on the board and stars rise`() {
        for (n in listOf(8, 15, 40, 99, 250, 1000, 4999, 5001, 12345)) {
            val level = LevelGenerator.generate(n)
            for (cell in level.frozen + level.crates + level.jelly) assertTrue(cell in 0 until 64)
            assertTrue(level.star1Score < level.star2Score && level.star2Score < level.star3Score)
            assertTrue(level.colorCount in 4..6)
            val target = level.goal.targetColor
            if (target != null) assertTrue(target in 0 until level.colorCount)
        }
    }

    @Test
    fun `levels past 5000 wrap around with a prestige rank`() {
        val level = LevelGenerator.generate(5001)
        assertEquals(1000, level.effectiveLevel)
        assertEquals(1, level.prestigeRank)
        assertEquals(RewardType.PRESTIGE_CROWN, LevelGenerator.generate(10_000).reward.type)
    }

    @Test
    fun `new games always have a move and no match`() {
        for (seed in 1L..200L) {
            val game = Game.start(LevelGenerator.generate((seed % 60 + 1).toInt()), GameMode.LEVEL, seed)
            assertTrue(game.hasPossibleMove())
            assertFalse(game.board.hasAnyMatch())
        }
    }

    @Test
    fun `the generator is deterministic and stays in range`() {
        val a = Rng(42)
        val b = Rng(42)
        repeat(1000) {
            val x = a.nextInt(7)
            assertEquals(x, b.nextInt(7))
            assertTrue(x in 0 until 7)
        }
        val c = a.copy()
        assertEquals(a.nextLong(), c.nextLong())
    }
}
