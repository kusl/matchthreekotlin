package com.github.kusl.matchthreekotlin.game

/** What a cell holds besides its colour. Stored as the ordinal in [Board.kind]. */
enum class TileKind {
    NORMAL, STRIPED_H, STRIPED_V, WRAPPED, COLOR_BOMB, CRATE;

    val isStriped: Boolean get() = this == STRIPED_H || this == STRIPED_V
    val isSpecial: Boolean get() = this != NORMAL && this != CRATE
}

internal const val NORMAL = 0
internal const val STRIPED_H = 1
internal const val STRIPED_V = 2
internal const val WRAPPED = 3
internal const val COLOR_BOMB = 4
internal const val CRATE = 5

/** Colour of crates, colour bombs and empty cells: never matches anything. */
const val NO_COLOR = -1

/** Id of an empty cell. Real tiles have ids from 1 up, unique within a game. */
const val EMPTY = 0

/**
 * The grid as flat primitive arrays, indexed `row * cols + col`. Primitive arrays keep copies cheap,
 * which matters because the solver copies the whole game for every move it tries.
 */
class Board(val rows: Int, val cols: Int) {
    val size = rows * cols
    val color = IntArray(size) { NO_COLOR }
    val kind = IntArray(size)
    val frozen = BooleanArray(size)
    val crateHp = IntArray(size)
    val id = IntArray(size)
    val jelly = BooleanArray(size)

    fun index(row: Int, col: Int): Int = row * cols + col
    fun rowOf(i: Int): Int = i / cols
    fun colOf(i: Int): Int = i % cols

    fun isEmpty(i: Int): Boolean = id[i] == EMPTY
    fun canSwap(i: Int): Boolean = id[i] != EMPTY && !frozen[i] && kind[i] != CRATE

    fun clear(i: Int) {
        color[i] = NO_COLOR
        kind[i] = NORMAL
        frozen[i] = false
        crateHp[i] = 0
        id[i] = EMPTY
    }

    /** Moves the tile (not the jelly, which belongs to the floor) from [from] to [to]. */
    fun move(from: Int, to: Int) {
        color[to] = color[from]
        kind[to] = kind[from]
        frozen[to] = frozen[from]
        crateHp[to] = crateHp[from]
        id[to] = id[from]
        clear(from)
    }

    fun swap(a: Int, b: Int) {
        color[a] = color[b].also { color[b] = color[a] }
        kind[a] = kind[b].also { kind[b] = kind[a] }
        frozen[a] = frozen[b].also { frozen[b] = frozen[a] }
        crateHp[a] = crateHp[b].also { crateHp[b] = crateHp[a] }
        id[a] = id[b].also { id[b] = id[a] }
    }

    fun copy(): Board = Board(rows, cols).also { it.copyFrom(this) }

    fun copyFrom(other: Board) {
        other.color.copyInto(color)
        other.kind.copyInto(kind)
        other.frozen.copyInto(frozen)
        other.crateHp.copyInto(crateHp)
        other.id.copyInto(id)
        other.jelly.copyInto(jelly)
    }

    fun indexOfId(tileId: Int): Int {
        for (i in 0 until size) if (id[i] == tileId) return i
        return -1
    }

    fun areAdjacent(a: Int, b: Int): Boolean {
        val dr = kotlin.math.abs(rowOf(a) - rowOf(b))
        val dc = kotlin.math.abs(colOf(a) - colOf(b))
        return dr + dc == 1
    }

    /** True if any line of three or more equal colours exists. */
    fun hasAnyMatch(): Boolean {
        for (i in 0 until size) if (lineThrough(i)) return true
        return false
    }

    /** True if cell [i] is part of a horizontal or vertical line of three or more. */
    fun lineThrough(i: Int): Boolean {
        val c = color[i]
        if (c == NO_COLOR) return false
        val r = rowOf(i)
        val col = colOf(i)
        var run = 1
        var x = col - 1
        while (x >= 0 && color[r * cols + x] == c) { run++; x-- }
        x = col + 1
        while (x < cols && color[r * cols + x] == c) { run++; x++ }
        if (run >= 3) return true
        run = 1
        var y = r - 1
        while (y >= 0 && color[y * cols + col] == c) { run++; y-- }
        y = r + 1
        while (y < rows && color[y * cols + col] == c) { run++; y++ }
        return run >= 3
    }

    fun snapshot(): BoardSnapshot = BoardSnapshot(
        rows, cols, color.copyOf(), kind.copyOf(), frozen.copyOf(), crateHp.copyOf(), id.copyOf(), jelly.copyOf(),
    )
}

/** An immutable copy of a [Board] for the UI. Never mutate the arrays. */
class BoardSnapshot(
    val rows: Int,
    val cols: Int,
    val color: IntArray,
    val kind: IntArray,
    val frozen: BooleanArray,
    val crateHp: IntArray,
    val id: IntArray,
    val jelly: BooleanArray,
) {
    val size: Int get() = rows * cols
    fun kindAt(i: Int): TileKind = TileKind.entries[kind[i]]
}
