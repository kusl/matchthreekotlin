package com.github.kusl.matchthreekotlin.ui.game

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kusl.matchthreekotlin.AppContainer
import com.github.kusl.matchthreekotlin.R
import com.github.kusl.matchthreekotlin.data.Progress
import com.github.kusl.matchthreekotlin.game.GameMode
import com.github.kusl.matchthreekotlin.game.Goal
import com.github.kusl.matchthreekotlin.game.GoalType
import com.github.kusl.matchthreekotlin.game.RewardType
import com.github.kusl.matchthreekotlin.ui.components.CircleIconButton
import com.github.kusl.matchthreekotlin.ui.components.SkinCard
import com.github.kusl.matchthreekotlin.ui.components.TangibleButton
import com.github.kusl.matchthreekotlin.ui.theme.GameColors
import com.github.kusl.matchthreekotlin.ui.theme.LocalSkin
import java.text.NumberFormat

/** Everything the game screen can ask the view model to do. */
class GameActions(
    val onBack: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onAutoplay: () -> Unit = {},
    val onNextLevel: () -> Unit = {},
    val onHome: () -> Unit = {},
    val onTap: (Float, Float) -> Unit = { _, _ -> },
    val onSwipe: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    val onDrag: (Float, Float) -> Unit = { _, _ -> },
    val onTwist: () -> Unit = {},
)

@Composable
fun GameRoute(
    key: GameKey,
    container: AppContainer,
    onExit: () -> Unit,
    onOpen: (GameKey) -> Unit,
    vm: GameViewModel = viewModel(),
) {
    LaunchedEffect(key) { vm.open(key) }
    val state by vm.state.collectAsStateWithLifecycle()
    val progress by container.progress.state.collectAsStateWithLifecycle()
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            val p = container.progress.state.value
            when (event) {
                GameEvent.MATCH -> {
                    if (p.soundEnabled) container.sound.playMatch()
                    if (p.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                GameEvent.SPECIAL -> {
                    if (p.soundEnabled) container.sound.playSpecial()
                    if (p.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                }
                GameEvent.WIN, GameEvent.LOSE -> if (p.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }

    val leave: () -> Unit = {
        vm.close()
        onExit()
    }
    val inProgress = state?.let { !it.frame.isOver && it.key.mode != GameMode.ZEN && it.key.mode != GameMode.TWIST } == true
    val askToLeave: () -> Unit = {
        if (inProgress) {
            confirmLeave = true
        } else {
            leave()
        }
    }
    BackHandler(onBack = askToLeave)

    val s = state
    if (s != null && s.key == key) {
        GameContent(
            state = s,
            progress = progress,
            actions = GameActions(
                onBack = askToLeave,
                onRestart = vm::restart,
                onAutoplay = vm::toggleAutoplay,
                onNextLevel = { onOpen(key.copy(level = key.level + 1)) },
                onHome = leave,
                onTap = vm::onTap,
                onSwipe = vm::onSwipe,
                onDrag = vm::onTwistDrag,
                onTwist = vm::twist,
            ),
        )
    } else {
        Box(Modifier.fillMaxSize())
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("LEAVE GAME?") },
            text = { Text("Your progress in this level will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    leave()
                }) { Text("LEAVE", color = GameColors.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("RESUME") } },
        )
    }
}

fun titleFor(state: GameUiState): String = when (state.key.mode) {
    GameMode.ZEN -> "ZEN MODE"
    GameMode.TWIST -> "TWIST MODE"
    GameMode.TIME_ATTACK -> "TIME ATTACK"
    GameMode.LEVEL -> if (state.config.isTimed) "CHALLENGE ${state.key.level}" else "LEVEL ${state.key.level}"
}

fun describeGoal(goal: Goal, emojis: List<String>): String = when (goal.type) {
    GoalType.SCORE -> "Score ${goal.target} points"
    GoalType.TARGET_COLOR -> "Collect ${goal.target} ${emojis.getOrElse(goal.targetColor ?: 0) { "" }}"
    GoalType.CREATE_SPECIALS -> "Create ${goal.target} special tiles"
    GoalType.COMBOS -> "Trigger ${goal.target} combo cascades"
    GoalType.CLEAR_JELLY -> "Clear all ${goal.target} frosting tiles"
}

private val numbers: NumberFormat = NumberFormat.getIntegerInstance()

fun autoplayLine(status: AutoplayStatus): String? = when (status) {
    AutoplayStatus.Off -> null
    is AutoplayStatus.Searching -> buildString {
        append("Thinking… ${numbers.format(status.positions)} positions")
        if (status.rewinds > 0) append(" · ${numbers.format(status.rewinds)} rewinds, up to ${status.furthestRewind} moves back")
    }
    is AutoplayStatus.Playing -> {
        val plan = if (status.summary.won) "winning line" else "closest line found"
        "Playing move ${status.move} of ${status.total} · $plan"
    }
    is AutoplayStatus.Finished -> summaryLine(status.summary)
}

fun summaryLine(s: AutoplaySummary): String {
    val effort = "${numbers.format(s.positions)} positions in ${"%.1f".format(s.millis / 1000.0)} s"
    val rewound = if (s.rewinds == 0) "no rewinds needed" else "${numbers.format(s.rewinds)} rewinds, up to ${s.furthestRewind} moves back"
    return if (s.won) {
        "Autoplay won in ${s.moves} moves: $effort, $rewound."
    } else {
        "Autoplay found no win: $effort, $rewound. It played the line that came closest."
    }
}

@Composable
fun GameContent(state: GameUiState, progress: Progress, actions: GameActions) {
    val skin = LocalSkin.current
    val frame = state.frame
    val emojis = progress.activeEmojiSet

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(state, actions)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val wide = maxWidth > maxHeight
                if (wide) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Board(state, progress, actions, Modifier.weight(1.4f).fillMaxSize())
                        Column(
                            Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Hud(state, emojis)
                            TwistButton(state, actions)
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(horizontal = 16.dp)) { Hud(state, emojis) }
                        Board(state, progress, actions, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp))
                        TwistButton(state, actions)
                    }
                }
            }
        }

        if (frame.shuffling) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                SkinCard { Text("NO MOVES! SHUFFLING…", style = MaterialTheme.typography.titleLarge, color = skin.accent) }
            }
        }
        if (frame.isOver && state.key.mode != GameMode.ZEN && state.key.mode != GameMode.TWIST && !state.autoplayActive) {
            GameOverOverlay(state, actions)
        }
    }
}

@Composable
private fun TopBar(state: GameUiState, actions: GameActions) {
    val skin = LocalSkin.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(R.drawable.ic_arrow_back, "Back", actions.onBack)
        Text(
            titleFor(state),
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 2.sp),
            color = skin.textPrimary,
            maxLines = 1,
        )
        if (state.key.mode == GameMode.LEVEL) {
            CircleIconButton(
                icon = if (state.autoplayActive) R.drawable.ic_stop else R.drawable.ic_fast_forward,
                contentDescription = if (state.autoplayActive) "Stop autoplay" else "Autoplay",
                onClick = actions.onAutoplay,
                highlighted = state.autoplayActive,
                enabled = state.autoplayAvailable || state.autoplayActive,
            )
            Spacer(Modifier.width(8.dp))
        }
        CircleIconButton(R.drawable.ic_refresh, "Restart", actions.onRestart)
    }
}

@Composable
private fun Hud(state: GameUiState, emojis: List<String>) {
    val skin = LocalSkin.current
    val frame = state.frame
    val mode = state.key.mode
    if (mode == GameMode.LEVEL) {
        val goal = state.goal
        val done = frame.goalProgress >= goal.target
        SkinCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val badge = when (goal.type) {
                    GoalType.TARGET_COLOR -> emojis.getOrElse(goal.targetColor ?: 0) { "🎯" }
                    GoalType.CREATE_SPECIALS -> "✨"
                    GoalType.COMBOS -> "⚡"
                    GoalType.CLEAR_JELLY -> "❄️"
                    GoalType.SCORE -> "⭐"
                }
                Text(badge, fontSize = 22.sp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(goal.title, style = MaterialTheme.typography.labelLarge, color = skin.accent)
                    Text(describeGoal(goal, emojis), style = MaterialTheme.typography.bodySmall, color = skin.textSecondary)
                    Spacer(Modifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = { (frame.goalProgress.toFloat() / goal.target).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = if (done) GameColors.success else skin.accent,
                        trackColor = skin.surfaceDark,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "${minOf(frame.goalProgress, goal.target)}/${goal.target}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (done) GameColors.success else skin.textPrimary,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatBadge("SCORE", numbers.format(frame.score), skin.accent, Modifier.weight(1f))
        when {
            state.usesClock -> StatBadge(
                "TIME LEFT", "${state.timeLeft}s",
                if (state.timeLeft <= 10) GameColors.danger else skin.accent, Modifier.weight(1f),
            )
            state.usesMoves -> StatBadge(
                "MOVES", frame.movesLeft.toString(),
                if (frame.movesLeft <= 5) GameColors.danger else skin.textPrimary, Modifier.weight(1f),
            )
        }
    }
    val line = autoplayLine(state.autoplay)
    if (line != null && !(frame.isOver && state.autoplay is AutoplayStatus.Finished)) {
        Spacer(Modifier.height(6.dp))
        SkinCard(Modifier.fillMaxWidth()) {
            Text("🤖  $line", style = MaterialTheme.typography.bodySmall, color = skin.textPrimary)
        }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun StatBadge(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val skin = LocalSkin.current
    SkinCard(modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = skin.textSecondary, fontWeight = FontWeight.Bold)
            Text(value, style = MaterialTheme.typography.titleMedium, color = color)
        }
    }
}

@Composable
private fun Board(state: GameUiState, progress: Progress, actions: GameActions, modifier: Modifier) {
    val skin = LocalSkin.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(Modifier.size(side), contentAlignment = Alignment.Center) {
            BoardView(
                frame = state.frame,
                animMillis = state.animMillis,
                skin = skin,
                emojis = progress.activeEmojiSet,
                crateEmoji = progress.crateEmoji,
                bombEmoji = progress.colorBombEmoji,
                selected = state.selected,
                hintIds = state.hintIds,
                twistCell = if (state.key.mode == GameMode.TWIST) state.twistCell else null,
                onTap = actions.onTap,
                onSwipe = actions.onSwipe,
                onDrag = actions.onDrag,
                modifier = Modifier.fillMaxSize(),
            )
            ComboBanner(state.frame.comboCount, enabled = !state.autoplayActive)
        }
    }
}

@Composable
private fun TwistButton(state: GameUiState, actions: GameActions) {
    if (state.key.mode != GameMode.TWIST) return
    TangibleButton(
        "TWIST ↻",
        onClick = actions.onTwist,
        modifier = Modifier.padding(horizontal = 40.dp, vertical = 8.dp),
        enabled = !state.busy,
    )
}

private val comboPhrases = listOf("SWEET!", "TASTY!", "DELICIOUS!", "DIVINE!", "UNBELIEVABLE!")

@Composable
private fun ComboBanner(comboCount: Int, enabled: Boolean) {
    val progress = remember { Animatable(1f) }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(comboCount) {
        if (enabled && comboCount > 1) {
            text = comboPhrases[minOf(comboCount - 2, comboPhrases.size - 1)]
            progress.snapTo(0f)
            progress.animateTo(1f, tween(1200))
        }
    }
    val p = progress.value
    if (p >= 1f || text.isEmpty()) return
    val alpha = when {
        p < 0.25f -> p / 0.25f
        p < 0.7f -> 1f
        else -> (1f - p) / 0.3f
    }
    val scale = if (p < 0.3f) 0.5f + p / 0.3f * 0.6f else 1.1f - (p - 0.3f) * 0.2f
    Text(
        text,
        modifier = Modifier.alpha(alpha).scale(scale),
        color = Color(0xFFFFCE31),
        fontSize = 34.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 3.sp,
        style = MaterialTheme.typography.headlineLarge.copy(
            shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 10f),
        ),
    )
}

@Composable
private fun GameOverOverlay(state: GameUiState, actions: GameActions) {
    val skin = LocalSkin.current
    val frame = state.frame
    val mode = state.key.mode
    val win = frame.isWon || mode == GameMode.TIME_ATTACK
    val timedOut = mode == GameMode.TIME_ATTACK || (state.config.isTimed && state.timeLeft <= 0)
    val title = when {
        mode == GameMode.TIME_ATTACK -> "TIME'S UP!"
        frame.isWon -> "LEVEL COMPLETE!"
        timedOut -> "TIME'S UP!"
        else -> "OUT OF MOVES!"
    }
    val message = when {
        mode == GameMode.TIME_ATTACK -> "Great run! Can you beat your score?"
        frame.isWon -> "Target reached with great combos!"
        timedOut -> "Time ran out! Try again."
        else -> "Give it another shot to clear this level."
    }
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.75f)).padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .clip(shape)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(skin.cardBg, skin.surfaceDark)))
                .border(3.dp, if (win) skin.accent else GameColors.danger, shape)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (win) {
                Row {
                    repeat(3) { i ->
                        Icon(
                            painterResource(R.drawable.ic_star),
                            contentDescription = null,
                            tint = if (i < frame.stars) skin.accent else skin.textSecondary.copy(alpha = 0.3f),
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }
            } else {
                Text("😞", fontSize = 48.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, color = skin.textPrimary)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = skin.textSecondary, textAlign = TextAlign.Center)
            val reward = state.config.reward
            if (frame.isWon && mode == GameMode.LEVEL && reward.type != RewardType.NONE) {
                Spacer(Modifier.height(12.dp))
                SkinCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(reward.icon, fontSize = 24.sp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(reward.title, style = MaterialTheme.typography.titleSmall, color = skin.accent)
                            Text(reward.description, style = MaterialTheme.typography.bodySmall, color = skin.textSecondary)
                        }
                    }
                }
            }
            val auto = state.autoplay
            if (auto is AutoplayStatus.Finished) {
                Spacer(Modifier.height(12.dp))
                Text("🤖  ${summaryLine(auto.summary)}", style = MaterialTheme.typography.bodySmall, color = skin.textSecondary, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            SkinCard {
                Text("FINAL SCORE: ${numbers.format(frame.score)}", style = MaterialTheme.typography.titleMedium, color = skin.accent)
            }
            Spacer(Modifier.height(20.dp))
            when {
                mode == GameMode.TIME_ATTACK -> TangibleButton("PLAY AGAIN", actions.onRestart, height = 46.dp)
                frame.isWon -> TangibleButton("NEXT LEVEL", actions.onNextLevel, height = 46.dp)
                else -> {
                    TangibleButton("TRY AGAIN", actions.onRestart, height = 46.dp)
                    if (mode == GameMode.LEVEL) {
                        Spacer(Modifier.height(10.dp))
                        TangibleButton("LET AUTOPLAY TRY", actions.onAutoplay, secondary = true, height = 46.dp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            TangibleButton("HOME", actions.onHome, secondary = true, height = 46.dp)
        }
    }
}
