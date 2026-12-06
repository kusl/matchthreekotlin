package com.github.kusl.matchthreekotlin.ui.levels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kusl.matchthreekotlin.R
import com.github.kusl.matchthreekotlin.data.Progress
import com.github.kusl.matchthreekotlin.game.LevelGenerator
import com.github.kusl.matchthreekotlin.ui.components.ScreenHeader
import com.github.kusl.matchthreekotlin.ui.theme.LocalSkin

@Composable
fun LevelSelectScreen(progress: Progress, onBack: () -> Unit, onLevel: (Int) -> Unit) {
    val current = progress.currentLevel
    val count = maxOf(100, minOf(LevelGenerator.MAX_DEFINED_LEVELS, current + 50), current)
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = maxOf(0, current - 9))
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "LEVELS",
            subtitle = "CHAPTER ${(current - 1) / LevelGenerator.CHAPTER_SIZE + 1} • LEVEL $current",
            onBack = onBack,
            backIcon = R.drawable.ic_arrow_back,
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(72.dp),
            state = gridState,
            contentPadding = PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count) { index ->
                val level = index + 1
                LevelCard(level, progress, onClick = { onLevel(level) })
            }
        }
    }
}

@Composable
private fun LevelCard(level: Int, progress: Progress, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val completed = level <= progress.highestLevelCompleted || progress.levelStars.containsKey(level)
    val isCurrent = level == progress.currentLevel
    val locked = level > progress.currentLevel && !completed
    val boss = LevelGenerator.isBoss(level)
    val milestone = level % 100 == 0
    val timed = LevelGenerator.isTimedLevel(level, !progress.disableTimedChallenges)
    val stars = progress.levelStars[level] ?: 0

    val colors = when {
        isCurrent -> listOf(skin.accent.copy(alpha = 0.88f), skin.accent)
        completed && milestone -> listOf(skin.accent, skin.accent.copy(alpha = 0.7f))
        completed && boss -> listOf(Color(0xFFFF7043), Color(0xFFD84315))
        else -> listOf(skin.cardBg, skin.surfaceDark)
    }
    val border = when {
        isCurrent -> skin.accent
        completed && boss -> Color(0xFFFFAB91)
        completed -> skin.accent.copy(alpha = 0.7f)
        boss -> skin.accent.copy(alpha = 0.5f)
        else -> skin.cardBorder
    }
    val shape = RoundedCornerShape(16.dp)
    val label = when {
        locked -> "Level $level, locked"
        completed -> "Level $level, $stars stars"
        else -> "Level $level"
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Brush.verticalGradient(colors))
            .border(BorderStroke(if (boss) 2.5.dp else 2.dp, border), shape)
            .clickable(enabled = !locked, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (locked) {
            when {
                boss -> Text("👑", fontSize = 20.sp)
                timed -> Text("⏱️", fontSize = 20.sp)
                else -> Icon(painterResource(R.drawable.ic_lock), null, tint = skin.textSecondary.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$level",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isCurrent) skin.onAccent else skin.textPrimary,
                )
                if (completed) {
                    Row {
                        repeat(3) { i ->
                            Icon(
                                painterResource(R.drawable.ic_star),
                                null,
                                tint = if (i < stars) skin.accent else skin.textSecondary.copy(alpha = 0.3f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
            val badge = when {
                level in progress.autoplayedLevels -> "🤖"
                boss -> "👑"
                timed -> "⏱️"
                else -> null
            }
            if (badge != null) {
                Text(badge, fontSize = 10.sp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
            }
        }
    }
}
