package com.github.kusl.matchthreekotlin.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kusl.matchthreekotlin.AppContainer
import com.github.kusl.matchthreekotlin.game.GameMode
import com.github.kusl.matchthreekotlin.ui.game.GameKey
import com.github.kusl.matchthreekotlin.ui.game.GameRoute
import com.github.kusl.matchthreekotlin.ui.home.HomeScreen
import com.github.kusl.matchthreekotlin.ui.howto.HowToPlayScreen
import com.github.kusl.matchthreekotlin.ui.levels.LevelSelectScreen
import com.github.kusl.matchthreekotlin.ui.settings.SettingsScreen
import com.github.kusl.matchthreekotlin.ui.theme.MatchThreeTheme
import com.github.kusl.matchthreekotlin.ui.theme.Skins
import com.github.kusl.matchthreekotlin.ui.theme.skinBackground

/** The app's screens. A plain back stack is all five of them need. */
sealed interface Screen {
    data object Home : Screen
    data object Levels : Screen
    data object HowTo : Screen
    data object Settings : Screen
    data class Play(val key: GameKey) : Screen

    fun encode(): String = when (this) {
        Home -> "home"
        Levels -> "levels"
        HowTo -> "howto"
        Settings -> "settings"
        is Play -> "play:${key.mode.name}:${key.level}"
    }

    companion object {
        fun decode(value: String): Screen = when {
            value == "levels" -> Levels
            value == "howto" -> HowTo
            value == "settings" -> Settings
            value.startsWith("play:") -> {
                val parts = value.split(':')
                val mode = runCatching { GameMode.valueOf(parts[1]) }.getOrDefault(GameMode.LEVEL)
                Play(GameKey(mode, parts.getOrNull(2)?.toIntOrNull() ?: 1))
            }
            else -> Home
        }
    }
}

private val stackSaver = listSaver<SnapshotStateList<Screen>, String>(
    save = { stack -> stack.map { it.encode() } },
    restore = { saved -> saved.map(Screen::decode).toMutableStateList() },
)

@Composable
fun AppRoot(container: AppContainer) {
    val progress by container.progress.state.collectAsStateWithLifecycle()
    val skin = Skins.byId(progress.themeId)
    val stack = rememberSaveable(saver = stackSaver) { mutableStateListOf<Screen>(Screen.Home) }
    val current = stack.last()
    val push: (Screen) -> Unit = { stack.add(it) }
    val pop: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    MatchThreeTheme(skin) {
        // The game screen asks before leaving, so it handles back itself.
        BackHandler(enabled = stack.size > 1 && current !is Screen.Play, onBack = pop)
        Box(
            Modifier
                .fillMaxSize()
                .skinBackground(skin)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            when (current) {
                Screen.Home -> HomeScreen(
                    progress = progress,
                    onPlay = { push(Screen.Play(GameKey(GameMode.LEVEL, progress.currentLevel))) },
                    onMode = { mode -> push(Screen.Play(GameKey(mode, 1))) },
                    onLevels = { push(Screen.Levels) },
                    onHowTo = { push(Screen.HowTo) },
                    onSettings = { push(Screen.Settings) },
                )
                Screen.Levels -> LevelSelectScreen(
                    progress = progress,
                    onBack = pop,
                    onLevel = { level -> push(Screen.Play(GameKey(GameMode.LEVEL, level))) },
                )
                Screen.HowTo -> HowToPlayScreen(onBack = pop)
                Screen.Settings -> SettingsScreen(progress = progress, repository = container.progress, onBack = pop)
                is Screen.Play -> GameRoute(
                    key = current.key,
                    container = container,
                    onExit = pop,
                    onOpen = { key -> stack[stack.lastIndex] = Screen.Play(key) },
                )
            }
        }
    }
}
