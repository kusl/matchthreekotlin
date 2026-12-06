package com.github.kusl.matchthreekotlin.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPlayerTest {

    private fun replay(start: Game, moves: List<Move>): Game {
        val game = start.copy()
        for (m in moves) assertTrue("replayed move $m was rejected", game.trySwap(m))
        return game
    }

    @Test
    fun `wins the first levels and the line replays exactly`() {
        for (level in 1..10) {
            val start = Game.start(LevelGenerator.generate(level), GameMode.LEVEL, seed = level * 101L)
            val result = AutoPlayer(maxPositions = 5_000).solve(start)
            assertTrue("level $level", result.won)
            val end = replay(start, result.moves)
            assertTrue(end.isOver && end.isWon)
            assertEquals(result.stars, end.stars)
            assertFalse("solving must not touch the real game", start.isOver)
        }
    }

    @Test
    fun `going back in time wins a board the greedy line loses`() {
        // Level 124 with 12 instead of 20 moves, seed 20: found by scanning seeds.
        val base = LevelGenerator.generate(124)
        val start = Game.start(base.copy(moves = 12), GameMode.LEVEL, seed = 20)

        val greedy = AutoPlayer(maxDetours = 0).solve(start)
        assertFalse(greedy.won)

        val result = AutoPlayer(maxPositions = 5_000).solve(start)
        assertTrue(result.won)
        assertTrue(result.detours > 0)
        assertTrue(result.rewinds > 0)
        assertTrue(replay(start, result.moves).isWon)
    }

    @Test
    fun `a hopeless board returns the closest line instead of nothing`() {
        val base = LevelGenerator.generate(124)
        val start = Game.start(base.copy(moves = 3), GameMode.LEVEL, seed = 7)
        val result = AutoPlayer(maxPositions = 2_000).solve(start)
        assertFalse(result.won)
        assertEquals(3, result.moves.size)
        val end = replay(start, result.moves)
        assertTrue(end.isOver)
        assertFalse(end.isWon)
    }

    @Test
    fun `stops when asked`() {
        val start = Game.start(LevelGenerator.generate(124).copy(moves = 12), GameMode.LEVEL, seed = 20)
        val result = AutoPlayer().solve(start, shouldStop = { true })
        assertTrue(result.stoppedEarly)
        assertFalse(result.won)
    }

    @Test
    fun `reports progress with a board to show`() {
        var now = 0L
        var reports = 0
        val start = Game.start(LevelGenerator.generate(124).copy(moves = 12), GameMode.LEVEL, seed = 20)
        AutoPlayer(maxPositions = 5_000, progressEveryMillis = 1, clock = { now++ }).solve(start) {
            reports++
            assertEquals(64, it.snapshot.board.size)
        }
        assertTrue(reports > 0)
    }

    @Test
    fun `game copies are independent and deterministic`() {
        val a = Game.start(LevelGenerator.generate(40), GameMode.LEVEL, seed = 99)
        val b = a.copy()
        val moves = a.validSwaps()
        val move = moves.first()
        assertTrue(a.trySwap(move))
        assertEquals(LevelGenerator.generate(40).moves, b.movesLeft)
        assertTrue(b.trySwap(move))
        assertTrue(a.board.id.contentEquals(b.board.id))
        assertTrue(a.board.color.contentEquals(b.board.color))
        assertEquals(a.score, b.score)
        assertEquals(a.rngState, b.rngState)
    }

    @Test
    fun `the hint picks the move that finishes the goal`() {
        val game = Game.fromRows(
            listOf(
                "1 2 3 4 1",
                "2 3 4 1 2",
                "0 0 1 0 3",
                "3 4 2 2 4",
                "4 1 3 3 1",
            ),
            goal = Goal(GoalType.TARGET_COLOR, "T", 3, targetColor = 0),
        )
        assertEquals(Move(12, 13), BestMoveFinder(game).findBestSwap())
    }

    @Test
    fun `long random play keeps the board full and stable`() {
        val rng = Rng(5)
        for (mode in listOf(GameMode.ZEN, GameMode.TWIST)) {
            val game = Game.start(LevelGenerator.zen(), mode, seed = 3)
            repeat(300) {
                if (mode == GameMode.TWIST) {
                    val tl = game.findPossibleTwist() ?: error("no twist available")
                    // Some clusters only match after two or three turns; without the limiter each turn stays.
                    for (turn in 1..3) {
                        val before = game.score
                        assertTrue(game.tryRotate(tl / 8, tl % 8, limiter = false))
                        if (game.score > before) break
                    }
                } else {
                    val options = game.validSwaps()
                    assertTrue(options.isNotEmpty())
                    assertTrue(game.trySwap(options[rng.nextInt(options.size)]))
                }
                for (i in 0 until game.board.size) assertFalse(game.board.isEmpty(i))
                assertFalse(game.board.hasAnyMatch())
                assertTrue(game.hasPossibleMove())
            }
        }
    }
}
