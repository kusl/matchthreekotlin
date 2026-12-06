package com.github.kusl.matchthreekotlin.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {

    /** Swapping (2,2) with (2,3) lines up three 0s; nothing else on this board matches. */
    private val threeInARow = listOf(
        "1 2 3 4 1",
        "2 3 4 1 2",
        "0 0 1 0 3",
        "3 4 2 2 4",
        "4 1 3 3 1",
    )

    private fun frames(block: (FrameSink) -> Unit): List<GameSnapshot> {
        val out = ArrayList<GameSnapshot>()
        block { out += it }
        return out
    }

    private fun assertStable(game: Game) {
        val b = game.board
        for (i in 0 until b.size) assertFalse("cell $i is empty", b.isEmpty(i))
        assertFalse("board still has a match", b.hasAnyMatch())
    }

    @Test
    fun `a match of three scores and uses a move`() {
        val game = Game.fromRows(threeInARow)
        val recorded = frames { assertTrue(game.trySwap(12, 13, it)) }
        val firstClear = recorded.first { it.kind == FrameKind.CLEAR }
        assertEquals(150, firstClear.score)
        assertEquals(EMPTY, firstClear.board.id[10])
        assertEquals(EMPTY, firstClear.board.id[11])
        assertEquals(EMPTY, firstClear.board.id[12])
        assertEquals(19, game.movesLeft)
        assertTrue(game.score >= 150)
        assertStable(game)
    }

    @Test
    fun `a swap that matches nothing is undone and costs nothing`() {
        val game = Game.fromRows(threeInARow)
        val before = game.board.id.copyOf()
        val recorded = frames { assertFalse(game.trySwap(0, 1, it)) }
        assertEquals(listOf(FrameKind.SWAP, FrameKind.REVERT), recorded.map { it.kind })
        assertEquals(20, game.movesLeft)
        assertTrue(before.contentEquals(game.board.id))
    }

    @Test
    fun `only neighbours can swap`() {
        val game = Game.fromRows(threeInARow)
        assertFalse(game.trySwap(0, 2))
        assertFalse(game.trySwap(4, 5)) // end of one row and start of the next
    }

    @Test
    fun `four in a row makes a striped tile where the swapped tile landed`() {
        val game = Game.fromRows(
            listOf(
                "1 2 3 4 1",
                "2 3 0 1 2",
                "0 0 1 0 3",
                "3 4 2 2 4",
                "4 1 3 3 1",
            ),
            goal = Goal(GoalType.CREATE_SPECIALS, "T", 5),
        )
        val clear = frames { assertTrue(game.trySwap(7, 12, it)) }.first { it.kind == FrameKind.CLEAR }
        assertEquals(TileKind.STRIPED_H, clear.board.kindAt(12))
        assertEquals(150, clear.score)
        assertEquals(1, clear.goalProgress)
    }

    @Test
    fun `an L shape makes a wrapped tile at the corner`() {
        val game = Game.fromRows(
            listOf(
                "1 2 0 4 1",
                "2 3 0 1 2",
                "0 0 1 3 4",
                "3 4 0 2 3",
                "4 1 3 3 1",
            ),
        )
        val clear = frames { assertTrue(game.trySwap(12, 17, it)) }.first { it.kind == FrameKind.CLEAR }
        assertEquals(TileKind.WRAPPED, clear.board.kindAt(12))
        assertEquals(200, clear.score)
    }

    @Test
    fun `five in a row makes a colour bomb`() {
        val game = Game.fromRows(
            listOf(
                "1 2 3 4 1",
                "2 3 0 1 2",
                "0 0 1 0 0",
                "3 4 2 2 4",
                "4 1 3 3 1",
            ),
        )
        val clear = frames { assertTrue(game.trySwap(7, 12, it)) }.first { it.kind == FrameKind.CLEAR }
        assertEquals(TileKind.COLOR_BOMB, clear.board.kindAt(12))
        assertEquals(NO_COLOR, clear.board.color[12])
        assertEquals(200, clear.score)
    }

    @Test
    fun `a striped tile in a match clears its whole row`() {
        val game = Game.fromRows(
            listOf(
                "1 2 3 4 1",
                "2 3 0 1 2",
                "0h 0 1 0 3",
                "3 4 2 2 4",
                "4 1 3 3 1",
            ),
        )
        val clear = frames { assertTrue(game.trySwap(7, 12, it)) }.first { it.kind == FrameKind.CLEAR }
        for (cell in listOf(10, 11, 13, 14)) assertEquals("cell $cell", EMPTY, clear.board.id[cell])
        assertEquals(TileKind.STRIPED_H, clear.board.kindAt(12))
        assertEquals(200, clear.score)
    }

    @Test
    fun `a colour bomb swapped with a tile clears that colour`() {
        val game = Game.fromRows(
            listOf(
                "B 1 2 3 4",
                "2 3 1 4 2",
                "3 4 2 1 3",
                "1 2 4 3 1",
                "4 3 3 2 4",
            ),
        )
        val blast = frames { assertTrue(game.trySwap(0, 1, it)) }.first { it.kind == FrameKind.BLAST }
        for (i in 0 until blast.board.size) {
            assertFalse("colour 1 left at $i", blast.board.id[i] != EMPTY && blast.board.color[i] == 1)
        }
        assertEquals(6 * 60, blast.score)
        assertEquals(19, game.movesLeft)
        assertStable(game)
    }

    @Test
    fun `two striped tiles clear a row and a column`() {
        val game = Game.fromRows(
            listOf(
                "1 2 3 4 1",
                "2 3 4 1 2",
                "0 0h 1v 0 3",
                "3 4 2 2 4",
                "4 1 3 3 1",
            ),
        )
        val blast = frames { assertTrue(game.trySwap(11, 12, it)) }.first { it.kind == FrameKind.BLAST }
        // The first tile lands on (2,2), so row 2 and column 2 go: 5 + 4 cells.
        assertEquals(9 * 60, blast.score)
        for (r in 0 until 5) assertEquals(EMPTY, blast.board.id[r * 5 + 2])
        for (c in 0 until 5) assertEquals(EMPTY, blast.board.id[10 + c])
    }

    @Test
    fun `matches next to a crate wear it down`() {
        val game = Game.fromRows(
            listOf(
                "1 2 3 4 1",
                "2 3 4 1 2",
                "0 0 1 0 3",
                "3 X 2 2 4",
                "4 1 3 3 1",
            ),
        )
        assertFalse(game.board.canSwap(16))
        val clear = frames { assertTrue(game.trySwap(12, 13, it)) }.first { it.kind == FrameKind.CLEAR }
        assertEquals(TileKind.CRATE, clear.board.kindAt(16))
        assertEquals(1, clear.board.crateHp[16])
    }

    @Test
    fun `frozen tiles cannot move and thaw next to a match`() {
        val game = Game.fromRows(
            listOf(
                "1 2 3 4 1",
                "2 3f 4 1 2",
                "0 0 1 0 3",
                "3 4 2 2 4",
                "4 1 3 3 1",
            ),
        )
        assertFalse(game.trySwap(6, 7))
        val clear = frames { assertTrue(game.trySwap(12, 13, it)) }.first { it.kind == FrameKind.CLEAR }
        assertFalse(clear.board.frozen[6])
    }

    @Test
    fun `clearing the last jelly wins and spends the leftover moves on a sugar crush`() {
        val rows = threeInARow.toMutableList().also { it[2] = "0j 0 1 0 3" }
        val game = Game.fromRows(rows, goal = Goal(GoalType.CLEAR_JELLY, "T", 1))
        val kinds = frames { assertTrue(game.trySwap(12, 13, it)) }.map { it.kind }
        assertTrue(FrameKind.SUGAR_CRUSH in kinds)
        assertTrue(game.isOver)
        assertTrue(game.isWon)
        assertEquals(0, game.movesLeft)
        assertEquals(1, game.goalProgress)
        assertTrue(game.stars in 1..3)
        assertFalse(game.trySwap(0, 1))
    }

    @Test
    fun `running out of moves loses`() {
        val game = Game.fromRows(threeInARow, goal = Goal(GoalType.TARGET_COLOR, "T", 100, 0), moves = 1)
        assertTrue(game.trySwap(12, 13))
        assertTrue(game.isOver)
        assertFalse(game.isWon)
        assertEquals(0, game.stars)
    }

    @Test
    fun `target colour goal counts cleared tiles of that colour`() {
        val game = Game.fromRows(threeInARow, goal = Goal(GoalType.TARGET_COLOR, "T", 100, 0))
        val clear = frames { game.trySwap(12, 13, it) }.first { it.kind == FrameKind.CLEAR }
        assertEquals(3, clear.goalProgress)
    }

    @Test
    fun `twist turns a cluster clockwise and the limiter undoes a dud`() {
        val rows = listOf(
            "1 2 1 1",
            "3 4 2 3",
            "2 3 4 2",
            "4 2 3 4",
        )
        val game = Game.fromRows(rows, mode = GameMode.TWIST)
        assertFalse(game.trySwap(0, 1))
        val before = game.board.color.copyOf()
        assertFalse(game.tryRotate(2, 2, limiter = true))
        assertTrue(before.contentEquals(game.board.color))
        val clear = frames { assertTrue(game.tryRotate(0, 0, limiter = false, frames = it)) }.first { it.kind == FrameKind.CLEAR }
        assertEquals(150, clear.score)
        assertStable(game)
    }

    @Test
    fun `possible move detection sees special combos`() {
        val game = Game.fromRows(
            listOf(
                "1h 2v 3",
                "2 3 1",
                "3 1 2",
            ),
        )
        assertNotNull(game.findPossibleSwap())
        assertTrue(game.isValidSwap(0, 1))
    }
}
