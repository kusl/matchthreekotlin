package com.github.kusl.matchthreekotlin.data

import kotlinx.serialization.Serializable

/** How long autoplay may think before it plays the best line it has. */
@Serializable
enum class AutoplayEffort(val positions: Int, val seconds: Int) {
    QUICK(15_000, 8),
    NORMAL(60_000, 25),
    THOROUGH(250_000, 90),
}

/**
 * Progress and settings, stored as one JSON file (see [ProgressRepository]). Every property has a
 * default so files written by older versions keep loading.
 */
@Serializable
data class Progress(
    val currentLevel: Int = 1,
    val highestLevelCompleted: Int = 0,
    val levelStars: Map<Int, Int> = emptyMap(),
    /** Levels whose best result so far came from autoplay. */
    val autoplayedLevels: Set<Int> = emptySet(),

    val hintsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val twistLimiterEnabled: Boolean = false,
    /** On by default so autoplay never races a clock; turn it off for every 5th level to be timed. */
    val disableTimedChallenges: Boolean = true,
    val autoplayEffort: AutoplayEffort = AutoplayEffort.NORMAL,

    val emojiPreset: String = "fruits",
    val customEmojis: List<String> = DEFAULT_CUSTOM,
    val crateEmoji: String = "📦",
    val colorBombEmoji: String = "🍭",
    val themeId: String = "dark_charcoal",
) {
    /** The emoji for palette indices 0, 1, 2, ... At least 6, because hard levels use 6 colours. */
    val activeEmojiSet: List<String>
        get() {
            val chosen = if (emojiPreset == "custom") customEmojis else PRESETS[emojiPreset] ?: PRESETS.getValue("fruits")
            if (chosen.size >= MIN_PALETTE) return chosen
            return chosen + DEFAULT_CUSTOM.filter { it !in chosen }.take(MIN_PALETTE - chosen.size)
        }

    fun completeLevel(level: Int, stars: Int, byAutoplay: Boolean): Progress {
        val previous = levelStars[level] ?: 0
        val improved = stars > previous
        return copy(
            currentLevel = if (level >= currentLevel) level + 1 else currentLevel,
            highestLevelCompleted = maxOf(highestLevelCompleted, level),
            levelStars = if (improved) levelStars + (level to stars) else levelStars,
            autoplayedLevels = when {
                previous == 0 && byAutoplay -> autoplayedLevels + level
                improved && !byAutoplay -> autoplayedLevels - level
                improved && byAutoplay -> autoplayedLevels + level
                else -> autoplayedLevels
            },
        )
    }

    companion object {
        const val MIN_PALETTE = 6
        val DEFAULT_CUSTOM = listOf("🍎", "🫐", "🍐", "🍋", "🍇", "🍊", "🍒", "🍉", "🍍", "🍓")
        val PRESETS: Map<String, List<String>> = linkedMapOf(
            "fruits" to DEFAULT_CUSTOM,
            "animals" to listOf("🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯"),
            "faces" to listOf("😀", "😎", "🥳", "🤩", "🤡", "👽", "🤖", "👻", "🎃", "💩"),
            "symbols" to listOf("❤️", "⭐", "🔥", "💎", "🍀", "⚡", "🎵", "☀️", "🌙", "🎯"),
        )
    }
}
