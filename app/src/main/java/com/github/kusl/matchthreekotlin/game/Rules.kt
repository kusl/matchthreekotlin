package com.github.kusl.matchthreekotlin.game

import kotlin.math.abs

/** Id of a refill tile the hint solver cannot know yet (see [BestMoveFinder]). */
internal const val UNKNOWN_ID = -1

/** What one move did. The game turns it into score and goal progress; the solvers score it. */
internal class Outcome {
    var points = 0
    var targetColor = 0
    var specials = 0
    var specialValue = 0
    var combos = 0
    var jelly = 0
    var obstacles = 0

    /** Clear steps so far: the special-combo blast plus every cascade. Drives the combo banner. */
    var steps = 0
}

/** Where new tiles come from: the game's seeded generator, or "unknown" for the hint solver. */
internal interface Refill {
    fun newId(): Int
    fun newColor(): Int
    fun crateBreakColor(): Int
}

internal interface StepListener {
    fun onClear()
    fun onFall()
}

/**
 * The match-3 rules from the Flutter game (game_view_model.dart and best_move_finder.dart), written
 * once. The real game and both solvers run exactly this code, so a hint or an autoplay line can
 * never disagree with what the board then does.
 */
internal object Rules {

    class Scan(size: Int) {
        val matched = BooleanArray(size)
        var matchedCount = 0

        /** Kind ordinal of the special created at a cell, or -1. */
        val special = IntArray(size) { -1 }

        val specialCount: Int get() = special.count { it >= 0 }
    }

    fun specialWorth(kind: Int): Int = when (kind) {
        STRIPED_H, STRIPED_V -> 150
        WRAPPED -> 200
        COLOR_BOMB -> 300
        else -> 0
    }

    fun isSpecialCombo(kindA: Int, kindB: Int): Boolean =
        kindA == COLOR_BOMB || kindB == COLOR_BOMB || (kindA != NORMAL && kindB != NORMAL)

    private fun same(b: Board, x: Int, y: Int): Boolean = b.color[x] != NO_COLOR && b.color[x] == b.color[y]

    private fun pick(b: Board, line: IntArray, prio: IntArray, fallback: Int): Int {
        for (cell in line) if (b.id[cell] in prio) return cell
        return line[fallback]
    }

    /**
     * Finds every line of 3+ and the specials it creates: 4 in a row gives a striped tile, 5+ a
     * colour bomb, and a cell shared by a horizontal and a vertical line a wrapped tile. The new
     * special goes on a [prio] tile (the ones just swapped) if the line has one.
     */
    fun scan(b: Board, prio: IntArray): Scan {
        val s = Scan(b.size)
        val horizontal = ArrayList<IntArray>()
        val vertical = ArrayList<IntArray>()

        for (r in 0 until b.rows) {
            var start = 0
            for (c in 1..b.cols) {
                val cur = if (c < b.cols) b.index(r, c) else -1
                val st = b.index(r, start)
                if (cur >= 0 && same(b, cur, st) && b.kind[cur] != COLOR_BOMB) continue
                val length = c - start
                if (length >= 3) {
                    val line = IntArray(length) { b.index(r, start + it) }
                    for (cell in line) markMatched(s, cell)
                    horizontal += intArrayOf(r, start, c - 1)
                    if (length == 4) s.special[pick(b, line, prio, 1)] = STRIPED_H
                    else if (length >= 5) s.special[pick(b, line, prio, 2)] = COLOR_BOMB
                }
                start = c
            }
        }

        for (c in 0 until b.cols) {
            var start = 0
            for (r in 1..b.rows) {
                val cur = if (r < b.rows) b.index(r, c) else -1
                val st = b.index(start, c)
                if (cur >= 0 && same(b, cur, st) && b.kind[cur] != COLOR_BOMB) continue
                val length = r - start
                if (length >= 3) {
                    val line = IntArray(length) { b.index(start + it, c) }
                    for (cell in line) markMatched(s, cell)
                    vertical += intArrayOf(c, start, r - 1)
                    if (length == 4) s.special[pick(b, line, prio, 1)] = STRIPED_V
                    else if (length >= 5) s.special[pick(b, line, prio, 2)] = COLOR_BOMB
                }
                start = r
            }
        }

        for (h in horizontal) {
            for (v in vertical) {
                val r = h[0]
                val c = v[0]
                if (c in h[1]..h[2] && r in v[1]..v[2]) {
                    val cell = b.index(r, c)
                    if (s.special[cell] != COLOR_BOMB) s.special[cell] = WRAPPED
                }
            }
        }
        return s
    }

    private fun markMatched(s: Scan, cell: Int) {
        if (!s.matched[cell]) {
            s.matched[cell] = true
            s.matchedCount++
        }
    }

    /** Chain reaction: striped tiles clear their row or column, wrapped tiles a 3x3 square. */
    fun explode(b: Board, initial: BooleanArray): BooleanArray {
        val exploded = initial.copyOf()
        val stack = IntArray(b.size * 2)
        var top = 0
        for (i in 0 until b.size) if (initial[i]) stack[top++] = i
        while (top > 0) {
            val cur = stack[--top]
            val r = b.rowOf(cur)
            val c = b.colOf(cur)
            when (b.kind[cur]) {
                STRIPED_H -> for (cc in 0 until b.cols) top = push(exploded, stack, top, b.index(r, cc))
                STRIPED_V -> for (rr in 0 until b.rows) top = push(exploded, stack, top, b.index(rr, c))
                WRAPPED -> for (rr in maxOf(0, r - 1)..minOf(b.rows - 1, r + 1)) {
                    for (cc in maxOf(0, c - 1)..minOf(b.cols - 1, c + 1)) top = push(exploded, stack, top, b.index(rr, cc))
                }
            }
        }
        return exploded
    }

    private fun push(exploded: BooleanArray, stack: IntArray, top: Int, cell: Int): Int {
        if (exploded[cell]) return top
        exploded[cell] = true
        stack[top] = cell
        return top + 1
    }

    /** Gravity: every remaining tile falls (crates and frozen tiles too), then the top refills. */
    fun cascade(b: Board, refill: Refill) {
        for (c in 0 until b.cols) {
            var target = b.rows - 1
            for (r in b.rows - 1 downTo 0) {
                val i = b.index(r, c)
                if (b.isEmpty(i)) continue
                val t = b.index(target, c)
                if (t != i) b.move(i, t)
                target--
            }
            while (target >= 0) {
                val t = b.index(target, c)
                b.id[t] = refill.newId()
                b.color[t] = refill.newColor()
                b.kind[t] = NORMAL
                b.frozen[t] = false
                b.crateHp[t] = 0
                target--
            }
        }
    }

    /**
     * Clears matches and cascades until the board is stable. [combo] is the number of clear steps
     * already made this move; every step after the first counts as a combo.
     */
    fun resolve(
        b: Board,
        prio: IntArray,
        combo: Int,
        targetColor: Int?,
        outcome: Outcome,
        refill: Refill,
        listener: StepListener?,
    ) {
        var step = combo
        var first = true
        repeat(500) {
            val scan = scan(b, if (first) prio else IntArray(0))
            first = false
            if (scan.matchedCount == 0) return

            val exploded = explode(b, scan.matched)
            val final = BooleanArray(b.size) { exploded[it] && scan.special[it] < 0 }
            var finalCount = 0
            for (i in 0 until b.size) {
                if (exploded[i] && b.jelly[i]) {
                    b.jelly[i] = false
                    outcome.jelly++
                }
                if (final[i]) {
                    finalCount++
                    if (targetColor != null && b.color[i] == targetColor) outcome.targetColor++
                }
            }
            outcome.points += finalCount * 50
            for (i in 0 until b.size) {
                val k = scan.special[i]
                if (k >= 0) {
                    outcome.specials++
                    outcome.specialValue += specialWorth(k)
                    b.kind[i] = k
                    if (k == COLOR_BOMB) b.color[i] = NO_COLOR
                }
            }
            if (step > 0) outcome.combos++
            step++
            outcome.steps++

            for (i in 0 until b.size) {
                if (final[i] || b.isEmpty(i) || !adjacentTo(b, i, final)) continue
                if (b.frozen[i]) {
                    b.frozen[i] = false
                    outcome.obstacles++
                } else if (b.kind[i] == CRATE) {
                    b.crateHp[i]--
                    outcome.obstacles++
                    if (b.crateHp[i] <= 0) {
                        b.kind[i] = NORMAL
                        b.crateHp[i] = 0
                        b.color[i] = refill.crateBreakColor()
                    }
                }
            }

            for (i in 0 until b.size) if (final[i]) b.clear(i)
            listener?.onClear()
            cascade(b, refill)
            listener?.onFall()
        }
    }

    private fun adjacentTo(b: Board, i: Int, targets: BooleanArray): Boolean {
        val r = b.rowOf(i)
        val c = b.colOf(i)
        return (c > 0 && targets[i - 1]) ||
            (c < b.cols - 1 && targets[i + 1]) ||
            (r > 0 && targets[i - b.cols]) ||
            (r < b.rows - 1 && targets[i + b.cols])
    }

    /**
     * Two specials swapped together (or a colour bomb with anything). [p1] is where the first
     * tile landed, which centres the striped and wrapped blasts. Destroyed cells are cleared but
     * not refilled; the caller cascades.
     */
    fun specialCombo(b: Board, p1: Int, p2: Int, targetColor: Int?, outcome: Outcome) {
        val k1 = b.kind[p1]
        val k2 = b.kind[p2]
        val b1 = k1 == COLOR_BOMB
        val b2 = k2 == COLOR_BOMB
        val s1 = k1 == STRIPED_H || k1 == STRIPED_V
        val s2 = k2 == STRIPED_H || k2 == STRIPED_V
        val w1 = k1 == WRAPPED
        val w2 = k2 == WRAPPED
        val tr = b.rowOf(p1)
        val tc = b.colOf(p1)
        val destroy = BooleanArray(b.size)
        destroy[p1] = true
        destroy[p2] = true

        fun sameColor(other: Int): List<Int> {
            val c = b.color[other]
            if (c == NO_COLOR) return emptyList()
            return (0 until b.size).filter { b.color[it] == c }
        }

        when {
            b1 && b2 -> for (i in 0 until b.size) if (!b.isEmpty(i)) destroy[i] = true
            (b1 && s2) || (b2 && s1) -> for (m in sameColor(if (b1) p2 else p1)) {
                destroy[m] = true
                for (i in 0 until b.size) if (b.rowOf(i) == b.rowOf(m) || b.colOf(i) == b.colOf(m)) destroy[i] = true
            }
            (b1 && w2) || (b2 && w1) -> for (m in sameColor(if (b1) p2 else p1)) {
                destroy[m] = true
                for (i in 0 until b.size) {
                    if (abs(b.rowOf(i) - b.rowOf(m)) <= 1 && abs(b.colOf(i) - b.colOf(m)) <= 1) destroy[i] = true
                }
            }
            b1 || b2 -> for (m in sameColor(if (b1) p2 else p1)) destroy[m] = true
            s1 && s2 -> for (i in 0 until b.size) if (b.rowOf(i) == tr || b.colOf(i) == tc) destroy[i] = true
            (s1 && w2) || (s2 && w1) -> for (i in 0 until b.size) {
                if (abs(b.rowOf(i) - tr) <= 1 || abs(b.colOf(i) - tc) <= 1) destroy[i] = true
            }
            w1 && w2 -> for (i in 0 until b.size) {
                if (abs(b.rowOf(i) - tr) <= 2 && abs(b.colOf(i) - tc) <= 2) destroy[i] = true
            }
        }

        var count = 0
        for (i in 0 until b.size) {
            if (!destroy[i] || b.isEmpty(i)) continue
            count++
            if (b.jelly[i]) {
                b.jelly[i] = false
                outcome.jelly++
            }
            if (targetColor != null && b.color[i] == targetColor) outcome.targetColor++
            b.clear(i)
        }
        outcome.points += count * 60
        outcome.steps++
    }

    /** Rotates the contents of four cells: a goes to b, b to c, c to d, d to a. */
    fun rotate(b: Board, a: Int, bb: Int, c: Int, d: Int) {
        b.swap(c, d)
        b.swap(bb, c)
        b.swap(a, bb)
    }
}
