package com.github.kusl.matchthreekotlin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    @Test
    fun `timed challenges are disabled by default`() {
        assertTrue(Progress().disableTimedChallenges)
        assertTrue(StoreJson.decodeFromString(Progress.serializer(), "{}").disableTimedChallenges)
    }

    @Test
    fun `unknown keys and values from other versions are tolerated`() {
        val json = """{"currentLevel":7,"autoplayEffort":"LUDICROUS","somethingNew":true,"levelStars":{"3":2}}"""
        val p = StoreJson.decodeFromString(Progress.serializer(), json)
        assertEquals(7, p.currentLevel)
        assertEquals(AutoplayEffort.NORMAL, p.autoplayEffort)
        assertEquals(2, p.levelStars[3])
    }

    @Test
    fun `progress survives a round trip`() {
        val p = Progress(currentLevel = 12, levelStars = mapOf(1 to 3, 11 to 1), autoplayedLevels = setOf(11), emojiPreset = "custom")
        assertEquals(p, StoreJson.decodeFromString(Progress.serializer(), StoreJson.encodeToString(Progress.serializer(), p)))
    }

    @Test
    fun `completing a level unlocks the next and keeps the best stars`() {
        var p = Progress()
        p = p.completeLevel(1, 2, byAutoplay = false)
        assertEquals(2, p.currentLevel)
        assertEquals(1, p.highestLevelCompleted)
        p = p.completeLevel(1, 1, byAutoplay = false)
        assertEquals(2, p.levelStars[1])
        assertEquals(2, p.currentLevel)
    }

    @Test
    fun `autoplay wins are marked until the player beats them`() {
        var p = Progress().completeLevel(1, 2, byAutoplay = true)
        assertTrue(1 in p.autoplayedLevels)
        p = p.completeLevel(1, 2, byAutoplay = false)
        assertTrue("an equal score does not replace the autoplay result", 1 in p.autoplayedLevels)
        p = p.completeLevel(1, 3, byAutoplay = false)
        assertFalse(1 in p.autoplayedLevels)
    }

    @Test
    fun `short custom palettes are padded so hard levels have six kinds`() {
        val p = Progress(emojiPreset = "custom", customEmojis = listOf("🐶", "🐱", "🐭"))
        assertEquals(Progress.MIN_PALETTE, p.activeEmojiSet.size)
        assertEquals("🐶", p.activeEmojiSet[0])
        assertEquals(p.activeEmojiSet.size, p.activeEmojiSet.toSet().size)
    }
}
