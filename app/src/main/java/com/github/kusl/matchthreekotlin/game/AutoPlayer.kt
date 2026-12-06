package com.github.kusl.matchthreekotlin.game

/** Where a running search is, for the screen to show while it thinks. */
class SearchProgress(
    val positions: Int,
    val rewinds: Int,
    val furthestRewind: Int,
    val detours: Int,
    val depth: Int,
    val snapshot: GameSnapshot,
)

class AutoPlayResult(
    /** The moves to play from the starting position. Replaying them on that position reproduces the game exactly. */
    val moves: List<Move>,
    val won: Boolean,
    val stars: Int,
    val positions: Int,
    val rewinds: Int,
    /** Most moves ever undone in one go before trying something else. */
    val furthestRewind: Int,
    /** How many times the chosen line leaves the best-ranked move ("detours"). 0 = pure greedy. */
    val detours: Int,
    val stoppedEarly: Boolean,
)

/**
 * Plays a level to the end with save states and backtracking.
 *
 * Every position is a full [Game] copy, refill generator included, so "going back in time" is
 * exact: an undone move can be retried and gives the same refills it gave before, and a different
 * move gives whatever that move really gets. Candidate moves come from [BestMoveFinder], the same
 * ranking the hint uses, best [branching] first.
 *
 * The search is improved limited discrepancy search (ILDS, Korf 1996). Pass 0 just follows the
 * best-ranked move every time. Pass 1 allows exactly one detour (taking the 2nd-best move once),
 * pass 2 a detour budget of two, and so on; the 3rd-best move costs two. Inside a pass, detours
 * late in the game are tried before early ones, so the solver first rewinds a little and only
 * then further. That answers "how far back do we need to go?" by trying the cheap answers first.
 * When the budget runs out without a win, the line that got closest to the goal is returned.
 */
class AutoPlayer(
    private val branching: Int = 3,
    private val maxPositions: Int = 40_000,
    private val maxMillis: Long = 25_000,
    private val maxDetours: Int = 12,
    /** Timed levels have 999 moves; the search pretends they have this many. */
    private val timedMoveCap: Int = 60,
    private val progressEveryMillis: Long = 50,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Stop : RuntimeException(null, null, false, false)

    private var positions = 0
    private var rewinds = 0
    private var furthestRewind = 0
    private var lastLeafDepth = 0
    private var startedAt = 0L
    private var lastProgressAt = 0L
    private var reachedExactLeaf = false
    private val path = ArrayList<Move>()
    private val pathCosts = ArrayList<Int>()

    private var bestLine: List<Move> = emptyList()
    private var bestDetours = 0
    private var bestKey = doubleArrayOf(-1.0, -1.0, -1.0)
    private var bestStars = 0

    private lateinit var shouldStop: () -> Boolean
    private lateinit var onProgress: (SearchProgress) -> Unit
    private var detourBudget = 0

    fun solve(
        root: Game,
        shouldStop: () -> Boolean = { false },
        onProgress: (SearchProgress) -> Unit = {},
    ): AutoPlayResult {
        this.shouldStop = shouldStop
        this.onProgress = onProgress
        positions = 0
        rewinds = 0
        furthestRewind = 0
        lastLeafDepth = 0
        path.clear()
        pathCosts.clear()
        bestLine = emptyList()
        bestDetours = 0
        bestKey = doubleArrayOf(-1.0, -1.0, -1.0)
        bestStars = 0
        startedAt = clock()
        lastProgressAt = startedAt

        if (root.isOver) return result(won = root.isWon, stopped = false)

        var stopped = false
        try {
            for (k in 0..maxDetours) {
                detourBudget = k
                reachedExactLeaf = false
                if (search(root.copy(), k, 0)) return result(won = true, stopped = false)
                if (!reachedExactLeaf) break
            }
        } catch (_: Stop) {
            stopped = true
        }
        return result(won = false, stopped = stopped)
    }

    private fun result(won: Boolean, stopped: Boolean) = AutoPlayResult(
        moves = if (won) path.toList() else bestLine,
        won = won,
        stars = if (won) bestStars else 0,
        positions = positions,
        rewinds = rewinds,
        furthestRewind = furthestRewind,
        detours = if (won) pathCosts.sum() else bestDetours,
        stoppedEarly = stopped,
    )

    private fun movesRemaining(game: Game, depth: Int): Int =
        if (game.usesMoves) game.movesLeft else timedMoveCap - depth

    /** Depth-first, spending exactly [k] detour points before the game ends. True = won (path holds the line). */
    private fun search(game: Game, k: Int, depth: Int): Boolean {
        if (game.isOver || movesRemaining(game, depth) <= 0) {
            lastLeafDepth = depth
            if (k == 0) {
                reachedExactLeaf = true
                record(game)
                if (game.isWon) return true
            }
            return false
        }
        // Each remaining move can absorb at most (branching - 1) detour points.
        if (k > movesRemaining(game, depth) * (branching - 1)) return false

        checkBudget(game, depth)
        val ranked = BestMoveFinder(game).rankSwaps(directional = true)
        val candidates = if (ranked.isNotEmpty()) {
            ranked.take(branching).map { it.move }
        } else {
            // Only possible when every legal swap is invisible to the finder; fall back to any legal one.
            listOfNotNull(game.findPossibleSwap())
        }
        if (candidates.isEmpty()) {
            lastLeafDepth = depth
            if (k == 0) {
                reachedExactLeaf = true
                record(game)
            }
            return false
        }

        for ((cost, move) in candidates.withIndex()) {
            if (cost > k) break
            if (cost > 0) {
                rewinds++
                furthestRewind = maxOf(furthestRewind, lastLeafDepth - depth)
            }
            val child = game.copy()
            if (!child.trySwap(move)) continue
            positions++
            path += move
            pathCosts += cost
            if (search(child, k - cost, depth + 1)) return true
            path.removeAt(path.size - 1)
            pathCosts.removeAt(pathCosts.size - 1)
        }
        return false
    }

    private fun record(game: Game) {
        val fraction = if (game.goal.target > 0) minOf(1.0, game.goalProgress.toDouble() / game.goal.target) else 1.0
        val key = doubleArrayOf(if (game.isWon) 1.0 else 0.0, fraction, game.score.toDouble())
        if (compare(key, bestKey) > 0) {
            bestKey = key
            bestLine = path.toList()
            bestDetours = pathCosts.sum()
            bestStars = game.stars
        }
        if (game.isWon) bestStars = game.stars
    }

    private fun compare(x: DoubleArray, y: DoubleArray): Int {
        for (i in x.indices) {
            val c = x[i].compareTo(y[i])
            if (c != 0) return c
        }
        return 0
    }

    private fun checkBudget(game: Game, depth: Int) {
        val now = clock()
        if (shouldStop() || positions >= maxPositions || now - startedAt >= maxMillis) throw Stop()
        if (now - lastProgressAt >= progressEveryMillis) {
            lastProgressAt = now
            onProgress(SearchProgress(positions, rewinds, furthestRewind, detourBudget, depth, game.snapshot()))
        }
    }
}
