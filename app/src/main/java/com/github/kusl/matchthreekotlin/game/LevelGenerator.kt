package com.github.kusl.matchthreekotlin.game

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class GoalType { SCORE, TARGET_COLOR, CREATE_SPECIALS, COMBOS, CLEAR_JELLY }

/** What a level asks for. [targetColor] is a palette index, set only for [GoalType.TARGET_COLOR]. */
data class Goal(
    val type: GoalType,
    val title: String,
    val target: Int,
    val targetColor: Int? = null,
)

enum class Difficulty { INTRO, STANDARD, PUZZLE, HARD, BOSS }

enum class RewardType { NONE, MINI_CHEST, CHAPTER_CHEST, GRAND_TROPHY, PRESTIGE_CROWN }

data class Reward(val type: RewardType, val title: String, val description: String, val icon: String = "🎁")

data class LevelConfig(
    val levelNumber: Int,
    val effectiveLevel: Int,
    val prestigeRank: Int,
    val difficulty: Difficulty,
    val goal: Goal,
    val moves: Int,
    val targetScore: Int,
    val star1Score: Int,
    val star2Score: Int,
    val star3Score: Int,
    val colorCount: Int,
    val jelly: Set<Int>,
    val frozen: Set<Int>,
    val crates: Set<Int>,
    val reward: Reward,
    val timeLimit: Int?,
    val rows: Int = 8,
    val cols: Int = 8,
) {
    val isTimed: Boolean get() = timeLimit != null && timeLimit > 0
    val chapter: Int get() = (effectiveLevel - 1) / LevelGenerator.CHAPTER_SIZE + 1
}

/**
 * Port of the Flutter game's level_generator.dart: the same chapters, difficulty wave, goals,
 * obstacle layouts and star thresholds, so level N asks for the same thing it always did.
 * Cell sets hold board indices (`row * cols + col`).
 */
object LevelGenerator {
    const val CHAPTER_SIZE = 25
    const val MAX_DEFINED_LEVELS = 5000
    const val TIMED_SECONDS = 60
    const val UNLIMITED_MOVES = 999

    fun isBoss(levelNumber: Int): Boolean = levelNumber % CHAPTER_SIZE == 0
    fun isTimedLevel(levelNumber: Int, timedChallengesEnabled: Boolean): Boolean =
        timedChallengesEnabled && levelNumber % 5 == 0

    fun zen(levelNumber: Int = 1, rows: Int = 8, cols: Int = 8): LevelConfig = LevelConfig(
        levelNumber = levelNumber,
        effectiveLevel = levelNumber,
        prestigeRank = 0,
        difficulty = Difficulty.INTRO,
        goal = Goal(GoalType.SCORE, "ENDLESS ZEN", 999_999),
        moves = UNLIMITED_MOVES,
        targetScore = 999_999,
        star1Score = 1000,
        star2Score = 3000,
        star3Score = 6000,
        colorCount = 5,
        jelly = emptySet(),
        frozen = emptySet(),
        crates = emptySet(),
        reward = Reward(RewardType.NONE, "Zen Mastery", "Relaxation journey"),
        timeLimit = null,
        rows = rows,
        cols = cols,
    )

    fun generate(
        levelNumber: Int,
        timedChallengesEnabled: Boolean = false,
        paletteSize: Int = 8,
        rows: Int = 8,
        cols: Int = 8,
    ): LevelConfig {
        val prestigeRank = if (levelNumber > MAX_DEFINED_LEVELS) (levelNumber - 1) / MAX_DEFINED_LEVELS else 0
        val effectiveLevel = if (levelNumber > MAX_DEFINED_LEVELS) 1000 + ((levelNumber - 5001) % 4000) else levelNumber
        val cycleIndex = (effectiveLevel - 1) % CHAPTER_SIZE
        val chapterNumber = (effectiveLevel - 1) / CHAPTER_SIZE + 1

        val difficulty = difficultyFor(cycleIndex)
        val tierFactor = 1.0 + 0.18 * ln(1.0 + effectiveLevel / 12.0)
        val waveFactor = 0.8 + 0.45 * (cycleIndex / (CHAPTER_SIZE - 1.0)).pow(1.35)
        val composite = (tierFactor * waveFactor).coerceIn(0.8, 3.5)

        val fruitCount = when {
            effectiveLevel <= 10 -> 4
            effectiveLevel <= 60 -> 5
            difficulty == Difficulty.BOSS || difficulty == Difficulty.HARD -> 6
            else -> 5
        }
        val colorCount = fruitCount.coerceIn(4, maxOf(4, paletteSize))
        val targetColor = (effectiveLevel - 1) % colorCount

        val baseMoves = when (difficulty) {
            Difficulty.INTRO -> 30
            Difficulty.STANDARD -> 25
            Difficulty.PUZZLE -> 23
            Difficulty.HARD -> 20
            Difficulty.BOSS -> 22
        }
        val moves = baseMoves.coerceIn(18, 35)
        val goal = goalFor(cycleIndex, difficulty, targetColor, composite, chapterNumber, moves)

        val jelly = jellyLayout(goal, rows, cols, cycleIndex)
        val frozen = frozenLayout(effectiveLevel, difficulty, rows, cols)
        val crates = crateLayout(effectiveLevel, difficulty, rows, cols)

        val baseScorePerMove = (180 + tierFactor * 70).roundToInt()
        val targetScore = if (goal.type == GoalType.SCORE) {
            goal.target
        } else {
            (moves * baseScorePerMove * (0.9 + waveFactor * 0.3)).roundToInt()
        }

        val timed = isTimedLevel(levelNumber, timedChallengesEnabled)
        return LevelConfig(
            levelNumber = levelNumber,
            effectiveLevel = effectiveLevel,
            prestigeRank = prestigeRank,
            difficulty = difficulty,
            goal = goal,
            moves = if (timed) UNLIMITED_MOVES else moves,
            targetScore = targetScore,
            star1Score = (targetScore * 0.65).roundToInt(),
            star2Score = targetScore,
            star3Score = (targetScore * 1.45).roundToInt(),
            colorCount = colorCount,
            jelly = jelly,
            frozen = frozen,
            crates = crates,
            reward = rewardFor(levelNumber, prestigeRank, difficulty),
            timeLimit = if (timed) TIMED_SECONDS else null,
            rows = rows,
            cols = cols,
        )
    }

    private fun difficultyFor(cycleIndex: Int): Difficulty = when {
        cycleIndex == CHAPTER_SIZE - 1 -> Difficulty.BOSS
        cycleIndex <= 2 -> Difficulty.INTRO
        cycleIndex <= 10 -> Difficulty.STANDARD
        cycleIndex <= 17 -> Difficulty.PUZZLE
        else -> Difficulty.HARD
    }

    private fun goalFor(
        cycleIndex: Int,
        difficulty: Difficulty,
        targetColor: Int,
        composite: Double,
        chapterNumber: Int,
        moves: Int,
    ): Goal {
        val boss = difficulty == Difficulty.BOSS
        return when ((cycleIndex + chapterNumber % 3) % 5) {
            0 -> Goal(
                GoalType.TARGET_COLOR,
                if (boss) "ROYAL HARVEST" else "ORCHARD QUEST",
                min(14 + (composite * 11).roundToInt(), (moves * 1.6).roundToInt()),
                targetColor,
            )
            1 -> Goal(GoalType.CREATE_SPECIALS, if (boss) "MASTER CATALYST" else "SPARK CRAFT", min(2 + (composite * 2.2).roundToInt(), 10))
            2 -> Goal(GoalType.COMBOS, if (boss) "CASCADE STORM" else "CHAIN REACTION", min(3 + (composite * 1.8).roundToInt(), 9))
            3 -> Goal(GoalType.CLEAR_JELLY, if (boss) "GLACIAL CLASH" else "FROST BREAKER", min(10 + (composite * 8).roundToInt(), 32))
            else -> Goal(GoalType.SCORE, if (boss) "APEX SCORE" else "STAR VOYAGE", (moves * 240 * composite).roundToInt())
        }
    }

    private fun jellyLayout(goal: Goal, rows: Int, cols: Int, cycleIndex: Int): Set<Int> {
        if (goal.type != GoalType.CLEAR_JELLY) return emptySet()
        val centerR = (rows - 1) / 2.0
        val centerC = (cols - 1) / 2.0
        val variant = cycleIndex % 3
        val ordered = (0 until rows * cols).sortedBy { i ->
            val dr = i / cols - centerR
            val dc = i % cols - centerC
            when (variant) {
                0 -> dr * dr + dc * dc
                1 -> min(abs(dr), abs(dc))
                else -> abs(dr) + abs(dc)
            }
        }
        return ordered.take(min(goal.target, ordered.size)).toSet()
    }

    private fun frozenLayout(effectiveLevel: Int, difficulty: Difficulty, rows: Int, cols: Int): Set<Int> {
        if (effectiveLevel < 8 || difficulty == Difficulty.INTRO) return emptySet()
        val count = min(2 + effectiveLevel / 20, 8)
        val offset = effectiveLevel % 4
        return (0 until count).map { i ->
            val r = 1 + (i * 2 + offset) % (rows - 2)
            val c = 1 + (i * 3 + offset) % (cols - 2)
            r * cols + c
        }.toSet()
    }

    private fun crateLayout(effectiveLevel: Int, difficulty: Difficulty, rows: Int, cols: Int): Set<Int> {
        if (effectiveLevel < 15 || difficulty == Difficulty.INTRO) return emptySet()
        val count = min(2 + effectiveLevel / 30, 6)
        val offset = (effectiveLevel * 3) % 5
        return (0 until count).map { i ->
            val r = 2 + (i + offset) % (rows - 4)
            val c = 2 + (i * 2 + offset) % (cols - 4)
            r * cols + c
        }.toSet()
    }

    private fun rewardFor(levelNumber: Int, prestigeRank: Int, difficulty: Difficulty): Reward = when {
        prestigeRank > 0 && levelNumber % MAX_DEFINED_LEVELS == 0 ->
            Reward(RewardType.PRESTIGE_CROWN, "Prestige Crown $prestigeRank", "Immortal Conqueror of $levelNumber Levels!", "👑")
        levelNumber % 100 == 0 ->
            Reward(RewardType.GRAND_TROPHY, "Centurion Trophy", "Completed Century Milestone $levelNumber!", "🏆")
        difficulty == Difficulty.BOSS ->
            Reward(RewardType.CHAPTER_CHEST, "Chapter Victory Chest", "Conquered Chapter Milestone!", "💎")
        levelNumber % 5 == 0 ->
            Reward(RewardType.MINI_CHEST, "Milestone Badge", "Pacing milestone reached", "🎖️")
        else -> Reward(RewardType.NONE, "Standard Win", "Stars and score bonus")
    }
}
