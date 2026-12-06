package com.github.kusl.matchthreekotlin.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.kusl.matchthreekotlin.data.Progress
import com.github.kusl.matchthreekotlin.game.FrameKind
import com.github.kusl.matchthreekotlin.game.Game
import com.github.kusl.matchthreekotlin.game.GameMode
import com.github.kusl.matchthreekotlin.game.LevelGenerator
import com.github.kusl.matchthreekotlin.ui.game.AutoplayStatus
import com.github.kusl.matchthreekotlin.ui.game.GameActions
import com.github.kusl.matchthreekotlin.ui.game.GameContent
import com.github.kusl.matchthreekotlin.ui.game.GameKey
import com.github.kusl.matchthreekotlin.ui.game.GameUiState
import com.github.kusl.matchthreekotlin.ui.home.HomeScreen
import com.github.kusl.matchthreekotlin.ui.theme.MatchThreeTheme
import com.github.kusl.matchthreekotlin.ui.theme.Skins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// A plain Application keeps MatchThreeApp (DataStore, sound synthesis) out of these screen tests.
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private fun stateFor(mode: GameMode, level: Int = 1, autoplay: AutoplayStatus = AutoplayStatus.Off, over: Game? = null): GameUiState {
        val config = if (mode == GameMode.LEVEL) LevelGenerator.generate(level) else LevelGenerator.zen()
        val game = over ?: Game.start(config, mode, seed = 1)
        return GameUiState(
            key = GameKey(mode, level),
            config = config,
            goal = game.goal,
            frame = game.snapshot(FrameKind.START),
            animMillis = 0,
            timeLeft = game.timeLeft,
            usesClock = game.usesClock,
            usesMoves = game.usesMoves,
            busy = false,
            selected = null,
            twistCell = 27,
            hintIds = emptySet(),
            autoplay = autoplay,
        )
    }

    private fun show(state: GameUiState, actions: GameActions = GameActions()) {
        compose.setContent {
            MatchThreeTheme(Skins.all.first()) { GameContent(state, Progress(), actions) }
        }
    }

    @Test
    fun `the autoplay button sits just left of restart on a level`() {
        var autoplays = 0
        show(stateFor(GameMode.LEVEL, level = 4), GameActions(onAutoplay = { autoplays++ }))
        compose.onNodeWithText("LEVEL 4").assertIsDisplayed()
        val autoplay = compose.onNodeWithContentDescription("Autoplay").assertIsDisplayed().getBoundsInRoot()
        val restart = compose.onNodeWithContentDescription("Restart").assertIsDisplayed().getBoundsInRoot()
        assertTrue("autoplay must be left of restart", autoplay.right <= restart.left)
        assertEquals(autoplay.top, restart.top)
        compose.onNodeWithContentDescription("Autoplay").performClick()
        assertEquals(1, autoplays)
    }

    @Test
    fun `while autoplay runs the button stops it and the search is described`() {
        show(stateFor(GameMode.LEVEL, autoplay = AutoplayStatus.Searching(positions = 1234, rewinds = 5, furthestRewind = 7, detours = 1)))
        compose.onNodeWithContentDescription("Stop autoplay").assertIsDisplayed()
        compose.onNodeWithText("🤖  Thinking… 1,234 positions · 5 rewinds, up to 7 moves back").assertIsDisplayed()
    }

    @Test
    fun `zen mode has no autoplay button`() {
        show(stateFor(GameMode.ZEN))
        compose.onNodeWithText("ZEN MODE").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithContentDescriptionCount("Autoplay"))
    }

    @Test
    fun `a lost level offers autoplay`() {
        val config = LevelGenerator.generate(1).copy(moves = 1)
        val game = Game.start(config, GameMode.LEVEL, seed = 1)
        game.trySwap(game.validSwaps().first())
        assertTrue(game.isOver)
        show(stateFor(GameMode.LEVEL, over = game).copy(frame = game.snapshot(FrameKind.OVER)))
        compose.onNodeWithText("OUT OF MOVES!").assertIsDisplayed()
        compose.onNodeWithText("LET AUTOPLAY TRY").assertIsDisplayed()
    }

    @Test
    fun `home shows every entry point`() {
        compose.setContent {
            MatchThreeTheme(Skins.all.first()) {
                HomeScreen(Progress(currentLevel = 3), onPlay = {}, onMode = {}, onLevels = {}, onHowTo = {}, onSettings = {})
            }
        }
        compose.onNodeWithText("LEVEL 3").assertIsDisplayed()
        listOf("PLAY", "LEVELS", "GAME MODES", "HOW TO PLAY", "SETTINGS").forEach { compose.onNodeWithText(it).assertExists() }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescriptionCount(label: String): Int =
        onAllNodes(androidx.compose.ui.test.hasContentDescription(label)).fetchSemanticsNodes().size
}
