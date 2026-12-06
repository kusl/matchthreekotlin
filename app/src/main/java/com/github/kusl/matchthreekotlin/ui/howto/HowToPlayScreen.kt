package com.github.kusl.matchthreekotlin.ui.howto

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kusl.matchthreekotlin.R
import com.github.kusl.matchthreekotlin.ui.components.ScreenHeader
import com.github.kusl.matchthreekotlin.ui.theme.LocalSkin

private data class Rule(val emoji: String, val title: String, val text: String)

private val rules = listOf(
    Rule("🍎", "BASIC MATCHING", "Swipe adjacent tiles horizontally or vertically (or tap one, then its neighbour) to line up 3 or more of the same kind. Matched tiles pop and new ones drop in from the top."),
    Rule("↔️", "STRIPED TILES", "Match 4 in a row to make a striped tile. When it is matched, it clears its whole row or column."),
    Rule("💣", "WRAPPED TILES", "Match in a T or L shape to make a wrapped tile with a glowing ring. When it is matched, it blows up a 3x3 area."),
    Rule("🍭", "COLOUR BOMB", "Match 5 in a row to make a colour bomb. Swap it with any tile to clear every tile of that kind."),
    Rule("💥", "SPECIAL COMBINATIONS", "Swap two specials together:\n• Stripe + stripe: a full row and column.\n• Stripe + wrapped: 3 rows and 3 columns.\n• Wrapped + wrapped: a 5x5 blast.\n• Colour bomb + stripe or wrapped: every tile of that kind blasts its rows, columns or neighbours.\n• Colour bomb + colour bomb: the whole board."),
    Rule("📦", "STORAGE BOXES", "Crates block a cell and can't be swapped. Two matches next to a crate break it open."),
    Rule("❄️", "FROZEN TILES", "Ice stops a tile from being swapped. A match next to it, or with it, breaks the ice."),
    Rule("🧊", "FROSTED CELLS", "Frosting sits under the tiles. Clear a tile on top of it to remove it."),
    Rule("🎯", "LEVEL GOALS", "Every level has one goal: collect a kind of tile, create specials, trigger combo cascades, clear frosting, or reach a score. Moves left over when you finish turn into bonus specials. Timed challenges (every 5th level, off by default) give you 60 seconds instead of a move limit."),
    Rule("⏩", "AUTOPLAY", "The button next to restart plays the level for you. It saves the game before every move it tries, so when a line runs out of moves it goes back in time and tries the next best move, first a little way back, then further. While it thinks you can watch the positions it explores; then it plays the line it chose at high speed. Tap it again to stop. Choose how long it may think under Settings."),
    Rule("🎮", "GAME MODES", "• Adventure: chapters of levels with limited moves.\n• Time attack: score as much as you can in 60 seconds.\n• Zen: no limits and no game over.\n• Twist: turn 2x2 clusters clockwise instead of swapping."),
)

@Composable
fun HowToPlayScreen(onBack: () -> Unit) {
    val skin = LocalSkin.current
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader("HOW TO PLAY", onBack, R.drawable.ic_arrow_back)
        LazyColumn(Modifier.widthIn(max = 640.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(rules) { rule ->
                Column(Modifier.padding(horizontal = 24.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(rule.emoji, fontSize = 22.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(rule.title, style = MaterialTheme.typography.titleMedium, color = skin.textPrimary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(rule.text, style = MaterialTheme.typography.bodyMedium, color = skin.textSecondary)
                }
                HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = skin.cardBorder.copy(alpha = 0.5f))
            }
        }
    }
}
