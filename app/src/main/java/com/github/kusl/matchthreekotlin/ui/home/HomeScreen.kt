package com.github.kusl.matchthreekotlin.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kusl.matchthreekotlin.data.Progress
import com.github.kusl.matchthreekotlin.game.GameMode
import com.github.kusl.matchthreekotlin.ui.components.TangibleButton
import com.github.kusl.matchthreekotlin.ui.theme.LocalSkin
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    progress: Progress,
    onPlay: () -> Unit,
    onMode: (GameMode) -> Unit,
    onLevels: () -> Unit,
    onHowTo: () -> Unit,
    onSettings: () -> Unit,
) {
    val skin = LocalSkin.current
    var showModes by rememberSaveable { mutableStateOf(false) }
    var gemIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            gemIndex++
        }
    }
    val glow = rememberInfiniteTransition(label = "glow")
    val pulse by glow.animateFloat(0.6f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    val emojis = progress.activeEmojiSet

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("LEVEL ${progress.currentLevel}", style = MaterialTheme.typography.titleLarge, color = skin.textPrimary)
            Spacer(Modifier.height(32.dp))
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(140.dp)
                        .scale(pulse)
                        .alpha(0.55f)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(skin.accent.copy(alpha = 0.7f), skin.accent.copy(alpha = 0f)))),
                )
                Text(emojis[gemIndex % emojis.size], fontSize = 72.sp)
            }
            Spacer(Modifier.height(12.dp))
            Text("MATCH THREE", style = MaterialTheme.typography.headlineLarge.copy(letterSpacing = 4.sp), color = skin.textPrimary)
            Spacer(Modifier.height(36.dp))
            TangibleButton("Play", onPlay)
            Spacer(Modifier.height(16.dp))
            TangibleButton("Levels", onLevels, secondary = true)
            Spacer(Modifier.height(16.dp))
            TangibleButton("Game modes", { showModes = true }, secondary = true)
            Spacer(Modifier.height(16.dp))
            TangibleButton("How to play", onHowTo, secondary = true)
            Spacer(Modifier.height(16.dp))
            TangibleButton("Settings", onSettings, secondary = true)
        }
    }

    if (showModes) {
        AlertDialog(
            onDismissRequest = { showModes = false },
            title = { Text("GAME MODES") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TangibleButton("Time attack", {
                        showModes = false
                        onMode(GameMode.TIME_ATTACK)
                    }, secondary = true)
                    TangibleButton("Zen mode", {
                        showModes = false
                        onMode(GameMode.ZEN)
                    }, secondary = true)
                    TangibleButton("Twist mode", {
                        showModes = false
                        onMode(GameMode.TWIST)
                    }, secondary = true)
                }
            },
            confirmButton = { TextButton(onClick = { showModes = false }) { Text("CLOSE") } },
        )
    }
}
