package com.github.kusl.matchthreekotlin.game

enum class GameMode { LEVEL, ZEN, TIME_ATTACK, TWIST }

/** Why a frame was recorded; the UI picks an animation length from it. */
enum class FrameKind { START, SWAP, REVERT, ROTATE, BLAST, CLEAR, FALL, SHUFFLE, SUGAR_CRUSH, SPECIAL_SPAWN, OVER }

/** Everything the screen shows at one instant of a move. */
class GameSnapshot(
    val kind: FrameKind,
    val board: BoardSnapshot,
    val score: Int,
    val movesLeft: Int,
    val timeLeft: Int,
    val goalProgress: Int,
    val comboCount: Int,
    val isOver: Boolean,
    val isWon: Boolean,
    val stars: Int,
    val shuffling: Boolean,
    val sugarCrush: Boolean,
)

fun interface FrameSink {
    fun accept(frame: GameSnapshot)
}

/** A swap of two adjacent cells, by board index. In twist mode, [a] is the cluster's top-left. */
data class Move(val a: Int, val b: Int)

/**
 * One game, start to finish. All state is plain fields plus a seeded [Rng], so [copy] is a
 * complete save state: copy, try a move, throw the copy away. Moves happen instantly; pass a
 * [FrameSink] to get the in-between boards for animation.
 */
class Game private constructor(
    val config: LevelConfig,
    val mode: GameMode,
    val goal: Goal,
    val board: Board,
    private val rng: Rng,
) {
    var nextId = 1
        private set
    var score = 0
        private set
    var movesLeft = 0
        private set
    var timeLeft = 0
        private set
    var goalProgress = 0
        private set
    var comboCount = 0
        private set
    var movesMade = 0
        private set
    var isOver = false
        private set
    var isWon = false
        private set
    var stars = 0
        private set

    private var shuffling = false
    private var sugarCrush = false
    private var sink: FrameSink? = null

    val usesMoves: Boolean get() = mode == GameMode.LEVEL && !config.isTimed
    val usesClock: Boolean get() = mode == GameMode.TIME_ATTACK || (mode == GameMode.LEVEL && config.isTimed)
    val isGoalComplete: Boolean get() = goalProgress >= goal.target
    val rngState: Long get() = rng.state

    private val refill = object : Refill {
        override fun newId(): Int = nextId++
        override fun newColor(): Int = rng.nextInt(config.colorCount)
        override fun crateBreakColor(): Int = rng.nextInt(minOf(4, config.colorCount))
    }

    fun copy(): Game {
        val g = Game(config, mode, goal, board.copy(), rng.copy())
        g.nextId = nextId
        g.score = score
        g.movesLeft = movesLeft
        g.timeLeft = timeLeft
        g.goalProgress = goalProgress
        g.comboCount = comboCount
        g.movesMade = movesMade
        g.isOver = isOver
        g.isWon = isWon
        g.stars = stars
        return g
    }

    fun snapshot(kind: FrameKind = FrameKind.START): GameSnapshot = GameSnapshot(
        kind = kind,
        board = board.snapshot(),
        score = score,
        movesLeft = movesLeft,
        timeLeft = timeLeft,
        goalProgress = goalProgress,
        comboCount = comboCount,
        isOver = isOver,
        isWon = isWon,
        stars = stars,
        shuffling = shuffling,
        sugarCrush = sugarCrush,
    )

    fun starsFor(points: Int): Int = when {
        points >= config.star3Score -> 3
        points >= config.star2Score -> 2
        else -> 1
    }

    // ---------------------------------------------------------------- moves

    /** Swaps two adjacent tiles. Returns false (and uses no move) if nothing would match. */
    fun trySwap(a: Int, b: Int, frames: FrameSink? = null): Boolean {
        if (isOver || mode == GameMode.TWIST) return false
        if (a !in 0 until board.size || b !in 0 until board.size || !board.areAdjacent(a, b)) return false
        if (!board.canSwap(a) || !board.canSwap(b)) return false
        sink = frames
        try {
            val kindA = board.kind[a]
            val kindB = board.kind[b]
            board.swap(a, b)
            comboCount = 0
            emit(FrameKind.SWAP)

            if (Rules.isSpecialCombo(kindA, kindB)) {
                spendMove()
                val tracker = MoveTracker()
                Rules.specialCombo(board, b, a, goal.targetColor, tracker.outcome)
                tracker.sync()
                emit(FrameKind.BLAST)
                Rules.cascade(board, refill)
                emit(FrameKind.FALL)
                Rules.resolve(board, IntArray(0), 1, goal.targetColor, tracker.outcome, refill, tracker)
                endOfMove()
                return true
            }

            if (!board.lineThrough(a) && !board.lineThrough(b)) {
                board.swap(a, b)
                emit(FrameKind.REVERT)
                return false
            }

            spendMove()
            val tracker = MoveTracker()
            Rules.resolve(board, intArrayOf(board.id[a], board.id[b]), 0, goal.targetColor, tracker.outcome, refill, tracker)
            endOfMove()
            return true
        } finally {
            sink = null
        }
    }

    fun trySwap(move: Move, frames: FrameSink? = null): Boolean = trySwap(move.a, move.b, frames)

    /**
     * Twist mode: turns the 2x2 cluster with top-left corner (row, col) clockwise. With
     * [limiter] on, a twist that makes no match is undone and returns false.
     */
    fun tryRotate(row: Int, col: Int, limiter: Boolean, frames: FrameSink? = null): Boolean {
        if (isOver || mode != GameMode.TWIST) return false
        if (row !in 0 until board.rows - 1 || col !in 0 until board.cols - 1) return false
        val tl = board.index(row, col)
        val tr = board.index(row, col + 1)
        val br = board.index(row + 1, col + 1)
        val bl = board.index(row + 1, col)
        if (!board.canSwap(tl) || !board.canSwap(tr) || !board.canSwap(br) || !board.canSwap(bl)) return false
        sink = frames
        try {
            Rules.rotate(board, tl, tr, br, bl)
            comboCount = 0
            emit(FrameKind.ROTATE)
            if (board.hasAnyMatch()) {
                val prio = intArrayOf(board.id[tl], board.id[tr], board.id[br], board.id[bl])
                val tracker = MoveTracker()
                Rules.resolve(board, prio, 0, goal.targetColor, tracker.outcome, refill, tracker)
                endOfMove()
            } else {
                if (limiter) {
                    Rules.rotate(board, tl, bl, br, tr)
                    emit(FrameKind.REVERT)
                    return false
                }
                shuffleIfNeeded()
            }
            return true
        } finally {
            sink = null
        }
    }

    /** Called by the screen's clock once a second. Returns true if the game just ended. */
    fun tick(): Boolean {
        if (isOver || !usesClock) return false
        timeLeft = maxOf(0, timeLeft - 1)
        return if (timeLeft == 0) {
            timeUp()
            true
        } else {
            false
        }
    }

    fun timeUp() {
        if (isOver) return
        timeLeft = 0
        isOver = true
        if (mode == GameMode.TIME_ATTACK) {
            isWon = false
            stars = starsFor(score)
        } else {
            isWon = isGoalComplete
            stars = if (isWon) starsFor(score) else 0
        }
    }

    // ---------------------------------------------------------------- end of a move

    private fun spendMove() {
        movesMade++
        if (usesMoves) movesLeft--
    }

    private fun endOfMove() {
        val complete = isGoalComplete
        when {
            mode == GameMode.LEVEL && !config.isTimed && complete && movesLeft > 0 -> runSugarCrush()
            (mode == GameMode.LEVEL || mode == GameMode.TIME_ATTACK) &&
                ((if (usesClock) timeLeft <= 0 else movesLeft <= 0) || complete) -> finish()
            else -> shuffleIfNeeded()
        }
    }

    private fun finish() {
        isOver = true
        if (mode == GameMode.TIME_ATTACK) {
            isWon = false
            stars = starsFor(score)
        } else {
            isWon = isGoalComplete
            stars = if (isWon) starsFor(score) else 0
        }
        emit(FrameKind.OVER)
    }

    /** Leftover moves turn random tiles into specials, which then all go off, for bonus points. */
    private fun runSugarCrush() {
        sugarCrush = true
        emit(FrameKind.SUGAR_CRUSH)
        val created = ArrayList<Int>()
        val kinds = intArrayOf(STRIPED_H, STRIPED_V, WRAPPED)
        while (movesLeft > 0) {
            val candidates = (0 until board.size).filter {
                !board.isEmpty(it) && board.kind[it] == NORMAL && !board.frozen[it] && board.id[it] !in created
            }
            if (candidates.isEmpty()) break
            val t = candidates[rng.nextInt(candidates.size)]
            board.kind[t] = kinds[rng.nextInt(3)]
            created += board.id[t]
            score += 500
            movesLeft--
            syncScoreGoal()
            emit(FrameKind.SPECIAL_SPAWN)
        }
        for (tileId in created) {
            val idx = board.indexOfId(tileId)
            if (idx < 0 || board.kind[idx] == NORMAL) continue
            val start = BooleanArray(board.size).also { it[idx] = true }
            val exploded = Rules.explode(board, start)
            var count = 0
            for (i in 0 until board.size) {
                if (!exploded[i]) continue
                count++
                board.jelly[i] = false
                board.clear(i)
            }
            score += count * 80
            comboCount++
            syncScoreGoal()
            emit(FrameKind.BLAST)
            Rules.cascade(board, refill)
            emit(FrameKind.FALL)
        }
        val tracker = MoveTracker()
        Rules.resolve(board, IntArray(0), comboCount, goal.targetColor, tracker.outcome, refill, tracker)
        sugarCrush = false
        finish()
    }

    private fun syncScoreGoal() {
        if (goal.type == GoalType.SCORE) goalProgress = score
    }

    private fun shuffleIfNeeded() {
        if (isOver || hasPossibleMove()) return
        shuffling = true
        emit(FrameKind.SHUFFLE)
        shuffleBoard()
        shuffling = false
        emit(FrameKind.FALL)
    }

    /** Reshuffles the plain tiles until there is no match and at least one move; else a new board. */
    private fun shuffleBoard() {
        val plain = (0 until board.size).filter { !board.isEmpty(it) && board.kind[it] == NORMAL }
        val colors = IntArray(plain.size) { board.color[plain[it]] }
        repeat(50) {
            for (i in colors.size - 1 downTo 1) {
                val j = rng.nextInt(i + 1)
                colors[i] = colors[j].also { colors[j] = colors[i] }
            }
            plain.forEachIndexed { n, cell -> board.color[cell] = colors[n] }
            if (!board.hasAnyMatch() && hasPossibleMove()) return
        }
        fillBoard(withObstacles = false)
    }

    // ---------------------------------------------------------------- move generation

    fun hasPossibleMove(): Boolean =
        if (mode == GameMode.TWIST) findPossibleTwist() != null else findPossibleSwap() != null

    fun findPossibleSwap(): Move? {
        for (r in 0 until board.rows) {
            for (c in 0 until board.cols) {
                val a = board.index(r, c)
                if (c + 1 < board.cols && isValidSwap(a, a + 1)) return Move(a, a + 1)
                if (r + 1 < board.rows && isValidSwap(a, a + board.cols)) return Move(a, a + board.cols)
            }
        }
        return null
    }

    /** Every swap that would be accepted, in board order. */
    fun validSwaps(): List<Move> {
        val out = ArrayList<Move>()
        for (r in 0 until board.rows) {
            for (c in 0 until board.cols) {
                val a = board.index(r, c)
                if (c + 1 < board.cols && isValidSwap(a, a + 1)) out += Move(a, a + 1)
                if (r + 1 < board.rows && isValidSwap(a, a + board.cols)) out += Move(a, a + board.cols)
            }
        }
        return out
    }

    fun isValidSwap(a: Int, b: Int): Boolean {
        if (!board.canSwap(a) || !board.canSwap(b)) return false
        if (Rules.isSpecialCombo(board.kind[a], board.kind[b])) return true
        board.swap(a, b)
        val ok = board.lineThrough(a) || board.lineThrough(b)
        board.swap(a, b)
        return ok
    }

    /** Top-left index of a cluster where some rotation (90, 180 or 270 degrees) makes a match. */
    fun findPossibleTwist(): Int? {
        for (r in 0 until board.rows - 1) {
            for (c in 0 until board.cols - 1) {
                val tl = board.index(r, c)
                val tr = tl + 1
                val bl = tl + board.cols
                val br = bl + 1
                if (!board.canSwap(tl) || !board.canSwap(tr) || !board.canSwap(br) || !board.canSwap(bl)) continue
                var found = false
                for (turn in 1..3) {
                    Rules.rotate(board, tl, tr, br, bl)
                    if (!found && (board.lineThrough(tl) || board.lineThrough(tr) || board.lineThrough(br) || board.lineThrough(bl))) {
                        found = true
                    }
                }
                Rules.rotate(board, tl, tr, br, bl)
                if (found) return tl
            }
        }
        return null
    }

    // ---------------------------------------------------------------- setup

    private fun fillBoard(withObstacles: Boolean) {
        for (i in 0 until board.size) {
            val r = board.rowOf(i)
            val c = board.colOf(i)
            board.clear(i)
            board.id[i] = nextId++
            if (withObstacles && i in config.crates) {
                board.kind[i] = CRATE
                board.crateHp[i] = 2
                continue
            }
            val banned = IntArray(2) { NO_COLOR }
            if (c >= 2) {
                val l1 = board.color[i - 1]
                if (l1 != NO_COLOR && l1 == board.color[i - 2]) banned[0] = l1
            }
            if (r >= 2) {
                val u1 = board.color[i - board.cols]
                if (u1 != NO_COLOR && u1 == board.color[i - 2 * board.cols]) banned[1] = u1
            }
            val allowed = (0 until config.colorCount).filter { it != banned[0] && it != banned[1] }
            board.color[i] = allowed[rng.nextInt(allowed.size)]
            board.frozen[i] = withObstacles && i in config.frozen
        }
    }

    private fun emit(kind: FrameKind) {
        sink?.accept(snapshot(kind))
    }

    /** Turns the running [Outcome] of a move into score, goal progress and combo count. */
    private inner class MoveTracker : StepListener {
        val outcome = Outcome()
        private val baseScore = score
        private val baseProgress = goalProgress

        fun sync() {
            score = baseScore + outcome.points
            goalProgress = when (goal.type) {
                GoalType.SCORE -> score
                GoalType.TARGET_COLOR -> baseProgress + outcome.targetColor
                GoalType.CREATE_SPECIALS -> baseProgress + outcome.specials
                GoalType.COMBOS -> baseProgress + outcome.combos
                GoalType.CLEAR_JELLY -> baseProgress + outcome.jelly
            }
            comboCount = outcome.steps
        }

        override fun onClear() {
            sync()
            emit(FrameKind.CLEAR)
        }

        override fun onFall() {
            emit(FrameKind.FALL)
        }
    }

    companion object {
        /** The goal shown in modes that have no level goal. */
        fun goalFor(config: LevelConfig, mode: GameMode): Goal = when (mode) {
            GameMode.LEVEL -> config.goal
            GameMode.ZEN -> config.goal
            GameMode.TIME_ATTACK -> Goal(GoalType.SCORE, "TIME ATTACK", 999_999)
            GameMode.TWIST -> Goal(GoalType.SCORE, "TWIST MODE", 999_999)
        }

        fun start(config: LevelConfig, mode: GameMode, seed: Long): Game {
            val game = Game(config, mode, goalFor(config, mode), Board(config.rows, config.cols), Rng(seed))
            game.movesLeft = if (game.usesMoves) config.moves else LevelGenerator.UNLIMITED_MOVES
            game.timeLeft = when {
                mode == GameMode.TIME_ATTACK -> LevelGenerator.TIMED_SECONDS
                mode == GameMode.LEVEL && config.isTimed -> config.timeLimit ?: 0
                else -> 0
            }
            game.fillBoard(withObstacles = true)
            for (i in config.jelly) game.board.jelly[i] = true
            // The Flutter game could deal a board with no move at all; reshuffle until there is one.
            if (!game.hasPossibleMove()) game.shuffleBoard()
            return game
        }

        /**
         * A hand-made board for tests. One string per row, cells separated by spaces. A cell is a
         * colour digit, `X` (crate) or `B` (colour bomb), optionally followed by `h`/`v` (striped),
         * `w` (wrapped), `f` (frozen) and `j` (jelly under it).
         */
        internal fun fromRows(
            rows: List<String>,
            goal: Goal = Goal(GoalType.SCORE, "TEST", 999_999),
            moves: Int = 20,
            colorCount: Int = 5,
            mode: GameMode = GameMode.LEVEL,
            seed: Long = 1L,
        ): Game {
            val cells = rows.map { it.trim().split(Regex("\\s+")) }
            val height = cells.size
            val width = cells.first().size
            val config = LevelConfig(
                levelNumber = 1, effectiveLevel = 1, prestigeRank = 0, difficulty = Difficulty.STANDARD,
                goal = goal, moves = moves, targetScore = 1000, star1Score = 650, star2Score = 1000, star3Score = 1450,
                colorCount = colorCount, jelly = emptySet(), frozen = emptySet(), crates = emptySet(),
                reward = Reward(RewardType.NONE, "", ""), timeLimit = null, rows = height, cols = width,
            )
            val game = Game(config, mode, goal, Board(height, width), Rng(seed))
            game.movesLeft = moves
            for (r in 0 until height) {
                for (c in 0 until width) {
                    val token = cells[r][c]
                    val i = r * width + c
                    val b = game.board
                    b.id[i] = game.nextId++
                    when (token[0]) {
                        'X' -> { b.kind[i] = CRATE; b.crateHp[i] = 2 }
                        'B' -> b.kind[i] = COLOR_BOMB
                        else -> b.color[i] = token[0].digitToInt()
                    }
                    for (m in token.drop(1)) when (m) {
                        'h' -> b.kind[i] = STRIPED_H
                        'v' -> b.kind[i] = STRIPED_V
                        'w' -> b.kind[i] = WRAPPED
                        'f' -> b.frozen[i] = true
                        'j' -> b.jelly[i] = true
                    }
                }
            }
            return game
        }
    }
}
