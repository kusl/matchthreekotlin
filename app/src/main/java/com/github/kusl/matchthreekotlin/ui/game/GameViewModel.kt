package com.github.kusl.matchthreekotlin.ui.game

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.kusl.matchthreekotlin.MatchThreeApp
import com.github.kusl.matchthreekotlin.data.Progress
import com.github.kusl.matchthreekotlin.game.AutoPlayer
import com.github.kusl.matchthreekotlin.game.BestMoveFinder
import com.github.kusl.matchthreekotlin.game.FrameKind
import com.github.kusl.matchthreekotlin.game.FrameSink
import com.github.kusl.matchthreekotlin.game.Game
import com.github.kusl.matchthreekotlin.game.GameMode
import com.github.kusl.matchthreekotlin.game.GameSnapshot
import com.github.kusl.matchthreekotlin.game.Goal
import com.github.kusl.matchthreekotlin.game.LevelConfig
import com.github.kusl.matchthreekotlin.game.LevelGenerator
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GameKey(val mode: GameMode, val level: Int)

data class AutoplaySummary(
    val won: Boolean,
    val moves: Int,
    val positions: Int,
    val rewinds: Int,
    val furthestRewind: Int,
    val detours: Int,
    val stoppedEarly: Boolean,
    val millis: Long,
)

sealed interface AutoplayStatus {
    data object Off : AutoplayStatus
    data class Searching(val positions: Int, val rewinds: Int, val furthestRewind: Int, val detours: Int) : AutoplayStatus
    data class Playing(val move: Int, val total: Int, val summary: AutoplaySummary) : AutoplayStatus
    data class Finished(val summary: AutoplaySummary) : AutoplayStatus
}

data class GameUiState(
    val key: GameKey,
    val config: LevelConfig,
    val goal: Goal,
    val frame: GameSnapshot,
    /** How long the board should take to animate to [frame]; 0 snaps. */
    val animMillis: Int,
    val timeLeft: Int,
    val usesClock: Boolean,
    val usesMoves: Boolean,
    val busy: Boolean,
    val selected: Int?,
    val twistCell: Int,
    val hintIds: Set<Int>,
    val autoplay: AutoplayStatus,
) {
    val autoplayActive: Boolean get() = autoplay is AutoplayStatus.Searching || autoplay is AutoplayStatus.Playing
    val autoplayAvailable: Boolean get() = key.mode == GameMode.LEVEL && !(frame.isOver && frame.isWon)
}

enum class GameEvent { MATCH, SPECIAL, WIN, LOSE }

/**
 * Runs one game for the game screen. The engine applies a move instantly and hands back the boards
 * in between; this class shows them one after another with a pause for each animation. Autoplay
 * does exactly the same with much shorter pauses, after searching a winning line on a copy.
 */
class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as MatchThreeApp).container
    private val settings: Progress get() = container.progress.state.value

    private val _state = MutableStateFlow<GameUiState?>(null)
    val state: StateFlow<GameUiState?> = _state.asStateFlow()

    private val _events = MutableSharedFlow<GameEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<GameEvent> = _events.asSharedFlow()

    private var game: Game? = null
    private var moveJob: Job? = null
    private var hintJob: Job? = null
    private var clockJob: Job? = null
    private var autoplayJob: Job? = null
    private var resultSaved = false

    /** Starts [key] unless it is already the game on screen (for example after a rotation). */
    fun open(key: GameKey) {
        if (_state.value?.key != key) start(key)
    }

    fun start(key: GameKey) {
        stopEverything()
        val p = settings
        val config = when (key.mode) {
            GameMode.LEVEL -> LevelGenerator.generate(
                key.level,
                timedChallengesEnabled = !p.disableTimedChallenges,
                paletteSize = p.activeEmojiSet.size,
            )
            else -> LevelGenerator.zen()
        }
        val g = Game.start(config, key.mode, Random.nextLong())
        game = g
        resultSaved = false
        _state.value = GameUiState(
            key = key,
            config = config,
            goal = g.goal,
            frame = g.snapshot(FrameKind.START),
            animMillis = 0,
            timeLeft = g.timeLeft,
            usesClock = g.usesClock,
            usesMoves = g.usesMoves,
            busy = false,
            selected = null,
            twistCell = g.board.index(3, 3),
            hintIds = emptySet(),
            autoplay = AutoplayStatus.Off,
        )
        if (g.usesClock) startClock()
        scheduleHint()
    }

    fun restart() {
        _state.value?.key?.let(::start)
    }

    /** The player left the screen. */
    fun close() {
        stopEverything()
        _state.value = null
    }

    override fun onCleared() {
        stopEverything()
    }

    private fun stopEverything() {
        game = null
        listOf(moveJob, hintJob, clockJob, autoplayJob).forEach { it?.cancel() }
    }

    // ---------------------------------------------------------------- input (cell units: 1.0 = one cell)

    fun onTap(x: Float, y: Float) {
        val s = _state.value ?: return
        val g = game ?: return
        if (s.busy || g.isOver) return
        clearHint()
        if (g.mode == GameMode.TWIST) {
            val tr = s.twistCell / g.board.cols
            val tc = s.twistCell % g.board.cols
            if (x >= tc && x <= tc + 2 && y >= tr && y <= tr + 2) twist() else moveTwist(x, y)
            return
        }
        val cell = cellAt(g, x, y)
        if (cell == null) {
            _state.update { it?.copy(selected = null) }
            return
        }
        val selected = s.selected
        if (selected != null && g.board.areAdjacent(selected, cell)) {
            _state.update { it?.copy(selected = null) }
            swap(g, selected, cell)
        } else {
            // Tapping the selected tile again deselects it; any other tile becomes the selection.
            _state.update { it?.copy(selected = if (selected == cell) null else cell) }
        }
    }

    fun onSwipe(x: Float, y: Float, dx: Float, dy: Float) {
        val s = _state.value ?: return
        val g = game ?: return
        if (s.busy || g.isOver) return
        clearHint()
        if (g.mode == GameMode.TWIST) {
            moveTwist(x + dx, y + dy)
            return
        }
        val from = cellAt(g, x, y) ?: return
        val r = from / g.board.cols
        val c = from % g.board.cols
        val (tr, tc) = if (abs(dx) > abs(dy)) r to c + if (dx > 0) 1 else -1 else (r + if (dy > 0) 1 else -1) to c
        if (tr !in 0 until g.board.rows || tc !in 0 until g.board.cols) return
        _state.update { it?.copy(selected = null) }
        swap(g, from, tr * g.board.cols + tc)
    }

    fun onTwistDrag(x: Float, y: Float) {
        val s = _state.value ?: return
        if (s.busy || game?.mode != GameMode.TWIST) return
        moveTwist(x, y)
    }

    fun twist() {
        val s = _state.value ?: return
        val g = game ?: return
        if (s.busy || g.isOver || g.mode != GameMode.TWIST) return
        clearHint()
        val row = s.twistCell / g.board.cols
        val col = s.twistCell % g.board.cols
        moveJob = viewModelScope.launch {
            val frames = record { g.tryRotate(row, col, settings.twistLimiterEnabled, it) }
            playFrames(frames, speed = 1f, feedback = true)
            afterMove(g)
        }
    }

    private fun moveTwist(x: Float, y: Float) {
        val g = game ?: return
        val c = (x - 1f).roundToInt().coerceIn(0, g.board.cols - 2)
        val r = (y - 1f).roundToInt().coerceIn(0, g.board.rows - 2)
        _state.update { it?.copy(twistCell = r * g.board.cols + c) }
    }

    private fun cellAt(g: Game, x: Float, y: Float): Int? {
        val r = floor(y).toInt()
        val c = floor(x).toInt()
        if (r !in 0 until g.board.rows || c !in 0 until g.board.cols) return null
        return r * g.board.cols + c
    }

    private fun swap(g: Game, a: Int, b: Int) {
        moveJob = viewModelScope.launch {
            val frames = record { g.trySwap(a, b, it) }
            playFrames(frames, speed = 1f, feedback = true)
            afterMove(g)
        }
    }

    // ---------------------------------------------------------------- playing frames

    private inline fun record(block: (FrameSink) -> Unit): List<GameSnapshot> {
        val frames = ArrayList<GameSnapshot>()
        block(FrameSink { frames += it })
        return frames
    }

    private suspend fun playFrames(frames: List<GameSnapshot>, speed: Float, feedback: Boolean) {
        _state.update { it?.copy(busy = true) }
        for (frame in frames) {
            val millis = (durationOf(frame.kind) * speed).toInt()
            _state.update { it?.copy(frame = frame, animMillis = millis) }
            if (feedback) {
                when (frame.kind) {
                    FrameKind.CLEAR -> _events.tryEmit(GameEvent.MATCH)
                    FrameKind.BLAST -> _events.tryEmit(GameEvent.SPECIAL)
                    else -> Unit
                }
            }
            if (millis > 0) delay(millis.toLong())
        }
    }

    private fun afterMove(g: Game) {
        if (game !== g) return
        _state.update { it?.copy(busy = false) }
        if (g.isOver) finish(g, byAutoplay = false) else scheduleHint()
    }

    private fun finish(g: Game, byAutoplay: Boolean) {
        if (game !== g) return
        clockJob?.cancel()
        _state.update { it?.copy(frame = g.snapshot(FrameKind.OVER), animMillis = 0, busy = false, timeLeft = g.timeLeft) }
        if (resultSaved) return
        resultSaved = true
        val key = _state.value?.key ?: return
        if (key.mode == GameMode.LEVEL && g.isWon) container.progress.completeLevel(key.level, g.stars, byAutoplay)
        _events.tryEmit(if (g.isWon || key.mode == GameMode.TIME_ATTACK) GameEvent.WIN else GameEvent.LOSE)
    }

    // ---------------------------------------------------------------- clock and hints

    private fun startClock() {
        clockJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val g = game ?: break
                if (g.isOver) break
                // Autoplay stops the clock: it plays far faster than any timer anyway.
                if (autoplayJob?.isActive == true) continue
                val ended = g.tick()
                _state.update { it?.copy(timeLeft = g.timeLeft) }
                if (ended) {
                    if (moveJob?.isActive != true) finish(g, byAutoplay = false)
                    break
                }
            }
        }
    }

    private fun clearHint() {
        hintJob?.cancel()
        if (_state.value?.hintIds?.isNotEmpty() == true) _state.update { it?.copy(hintIds = emptySet()) }
    }

    private fun scheduleHint() {
        hintJob?.cancel()
        if (!settings.hintsEnabled) return
        val g = game ?: return
        hintJob = viewModelScope.launch {
            delay(HINT_DELAY_MS)
            val s = _state.value ?: return@launch
            if (game !== g || g.isOver || s.busy || s.autoplayActive) return@launch
            val copy = g.copy()
            val ids = withContext(Dispatchers.Default) {
                val finder = BestMoveFinder(copy)
                val b = copy.board
                if (copy.mode == GameMode.TWIST) {
                    val tl = finder.findBestTwist() ?: copy.findPossibleTwist()
                    tl?.let { setOf(b.id[it], b.id[it + 1], b.id[it + b.cols], b.id[it + b.cols + 1]) }
                } else {
                    (finder.findBestSwap() ?: copy.findPossibleSwap())?.let { setOf(b.id[it.a], b.id[it.b]) }
                }
            }
            if (game === g && ids != null) _state.update { it?.copy(hintIds = ids) }
        }
    }

    // ---------------------------------------------------------------- autoplay

    /** Starts autoplay on this level, or stops it if it is running. A lost game restarts first. */
    fun toggleAutoplay() {
        if (autoplayJob?.isActive == true) {
            autoplayJob?.cancel()
            return
        }
        val s = _state.value ?: return
        if (!s.autoplayAvailable || moveJob?.isActive == true) return
        var g = game ?: return
        if (g.isOver) {
            start(s.key)
            g = game ?: return
        }
        val target = g
        autoplayJob = viewModelScope.launch { runAutoplay(target) }
    }

    private suspend fun runAutoplay(g: Game) {
        clearHint()
        _state.update { it?.copy(busy = true, selected = null, autoplay = AutoplayStatus.Searching(0, 0, 0, 0)) }
        val effort = settings.autoplayEffort
        val root = g.copy()
        val startedAt = SystemClock.elapsedRealtime()
        try {
            val result = withContext(Dispatchers.Default) {
                val job = coroutineContext.job
                AutoPlayer(maxPositions = effort.positions, maxMillis = effort.seconds * 1000L)
                    .solve(root, shouldStop = { !job.isActive }) { p ->
                        // Show the position the search is looking at right now, rewinds and all.
                        _state.update {
                            it?.copy(
                                frame = p.snapshot,
                                animMillis = 0,
                                autoplay = AutoplayStatus.Searching(p.positions, p.rewinds, p.furthestRewind, p.detours),
                            )
                        }
                    }
            }
            val summary = AutoplaySummary(
                won = result.won,
                moves = result.moves.size,
                positions = result.positions,
                rewinds = result.rewinds,
                furthestRewind = result.furthestRewind,
                detours = result.detours,
                stoppedEarly = result.stoppedEarly,
                millis = SystemClock.elapsedRealtime() - startedAt,
            )
            // Back to the real board, which still equals the root of the search.
            _state.update { it?.copy(frame = g.snapshot(), animMillis = 0, autoplay = AutoplayStatus.Playing(0, summary.moves, summary)) }
            delay(250)
            for ((i, move) in result.moves.withIndex()) {
                if (g.isOver) break
                var accepted = false
                val frames = record { accepted = g.trySwap(move, it) }
                if (!accepted) break
                _state.update { it?.copy(autoplay = AutoplayStatus.Playing(i + 1, summary.moves, summary)) }
                playFrames(frames, speed = AUTOPLAY_SPEED, feedback = false)
            }
            _state.update { it?.copy(busy = false, autoplay = AutoplayStatus.Finished(summary)) }
            if (g.isOver) finish(g, byAutoplay = true) else scheduleHint()
        } catch (e: CancellationException) {
            // Stopped by the player: show the real game again. Moves already played stay played.
            if (game === g) {
                _state.update { it?.copy(frame = g.snapshot(), animMillis = 0, busy = false, autoplay = AutoplayStatus.Off) }
                if (g.isOver) finish(g, byAutoplay = true) else scheduleHint()
            }
            throw e
        }
    }

    companion object {
        const val HINT_DELAY_MS = 5_000L
        const val AUTOPLAY_SPEED = 0.2f

        fun durationOf(kind: FrameKind): Int = when (kind) {
            FrameKind.START, FrameKind.OVER -> 0
            FrameKind.SWAP -> 160
            FrameKind.REVERT -> 200
            FrameKind.ROTATE -> 260
            FrameKind.BLAST, FrameKind.CLEAR -> 300
            FrameKind.FALL -> 350
            FrameKind.SHUFFLE -> 800
            FrameKind.SUGAR_CRUSH -> 900
            FrameKind.SPECIAL_SPAWN -> 250
        }
    }
}
