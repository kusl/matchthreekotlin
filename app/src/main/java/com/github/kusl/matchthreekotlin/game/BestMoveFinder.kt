package com.github.kusl.matchthreekotlin.game

import kotlin.math.max
import kotlin.math.min

/** A candidate move and how good the finder thinks it is. */
data class RankedMove(val move: Move, val value: Double)

/**
 * Port of the Flutter fork's best_move_finder.dart. It plays every legal swap (or twist) on a copy
 * of the board through matches, specials, explosions, obstacles and cascades, and scores the
 * result for the current goal: finishing the goal beats everything, then goal progress, then
 * points, specials and obstacle hits.
 *
 * Refill tiles are not known to a player, so this treats them as blanks that never match: only
 * cascades that are certain from the visible board count. That keeps hints honest.
 */
class BestMoveFinder(private val game: Game) {

    private val goal = game.goal
    private val base = game.board

    private val blankRefill = object : Refill {
        override fun newId(): Int = UNKNOWN_ID
        override fun newColor(): Int = NO_COLOR
        override fun crateBreakColor(): Int = NO_COLOR
    }

    /** The hint: the best swap, or null if no swap matches anything. */
    fun findBestSwap(): Move? = rankSwaps(directional = false).firstOrNull()?.move

    /**
     * Every accepted swap, best first. With [directional] each special-combo pair appears twice,
     * once per direction, because the blast centres on where the first tile lands; the hint
     * averages the two because a player may swipe either way.
     */
    fun rankSwaps(directional: Boolean): List<RankedMove> {
        val out = ArrayList<RankedMove>()
        for (r in 0 until base.rows) {
            for (c in 0 until base.cols) {
                val a = base.index(r, c)
                if (!base.canSwap(a)) continue
                if (c + 1 < base.cols) consider(a, a + 1, directional, out)
                if (r + 1 < base.rows) consider(a, a + base.cols, directional, out)
            }
        }
        out.sortByDescending { it.value }
        return out
    }

    private fun consider(a: Int, b: Int, directional: Boolean, out: MutableList<RankedMove>) {
        if (!base.canSwap(b)) return
        if (Rules.isSpecialCombo(base.kind[a], base.kind[b])) {
            val ab = evaluate(simulate(a, b))
            val ba = evaluate(simulate(b, a))
            if (directional) {
                out += RankedMove(Move(a, b), ab)
                out += RankedMove(Move(b, a), ba)
            } else {
                out += RankedMove(Move(a, b), (ab + ba) / 2)
            }
            return
        }
        base.swap(a, b)
        val matches = base.lineThrough(a) || base.lineThrough(b)
        base.swap(a, b)
        if (matches) out += RankedMove(Move(a, b), evaluate(simulate(a, b)))
    }

    /** Swap [a] onto [b] on a copy and play it out with blank refills. */
    private fun simulate(a: Int, b: Int): Outcome {
        val g = base.copy()
        val firstKind = g.kind[a]
        val secondKind = g.kind[b]
        g.swap(a, b)
        val outcome = Outcome()
        if (Rules.isSpecialCombo(firstKind, secondKind)) {
            Rules.specialCombo(g, b, a, goal.targetColor, outcome)
            Rules.cascade(g, blankRefill)
            Rules.resolve(g, IntArray(0), 1, goal.targetColor, outcome, blankRefill, null)
        } else {
            Rules.resolve(g, intArrayOf(g.id[a], g.id[b]), 0, goal.targetColor, outcome, blankRefill, null)
        }
        return outcome
    }

    /** Twist mode hint: top-left index of the best clockwise turn, or null. */
    fun findBestTwist(): Int? {
        var best: Int? = null
        var bestValue = Double.NEGATIVE_INFINITY
        for (r in 0 until base.rows - 1) {
            for (c in 0 until base.cols - 1) {
                val tl = base.index(r, c)
                val tr = tl + 1
                val bl = tl + base.cols
                val br = bl + 1
                if (!base.canSwap(tl) || !base.canSwap(tr) || !base.canSwap(br) || !base.canSwap(bl)) continue
                val g = base.copy()
                Rules.rotate(g, tl, tr, br, bl)
                if (!(g.lineThrough(tl) || g.lineThrough(tr) || g.lineThrough(br) || g.lineThrough(bl))) continue
                val outcome = Outcome()
                val prio = intArrayOf(g.id[tl], g.id[tr], g.id[br], g.id[bl])
                Rules.resolve(g, prio, 0, goal.targetColor, outcome, blankRefill, null)
                val value = evaluate(outcome)
                if (value > bestValue) {
                    bestValue = value
                    best = tl
                }
            }
        }
        return best
    }

    private fun evaluate(o: Outcome): Double {
        val remaining = max(0, goal.target - game.goalProgress)
        val progress = when (goal.type) {
            GoalType.SCORE -> o.points
            GoalType.TARGET_COLOR -> o.targetColor
            GoalType.CREATE_SPECIALS -> o.specials
            GoalType.COMBOS -> o.combos
            GoalType.CLEAR_JELLY -> o.jelly
        }
        var value = (o.points + o.specialValue + o.obstacles * 40).toDouble()
        if (goal.type != GoalType.SCORE) value += min(progress, remaining) * 1000.0
        if (remaining > 0 && progress >= remaining) value += 1e9
        return value
    }
}
