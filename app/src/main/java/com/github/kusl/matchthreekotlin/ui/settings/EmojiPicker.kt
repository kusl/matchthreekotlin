package com.github.kusl.matchthreekotlin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.kusl.matchthreekotlin.data.Progress
import com.github.kusl.matchthreekotlin.ui.components.TangibleButton
import com.github.kusl.matchthreekotlin.ui.theme.LocalSkin
import java.text.BreakIterator

private val categories: List<Pair<String, List<String>>> = listOf(
    "Food" to listOf(
        "🍎", "🫐", "🍐", "🍋", "🍇", "🍊", "🍒", "🍉", "🍍", "🍓", "🍑", "🥭", "🍌", "🍏",
        "🍈", "🥝", "🥑", "🍆", "🥕", "🌽", "🌶️", "🥒", "🥦", "🍄", "🥜", "🌰", "🍞", "🥐",
        "🥖", "🥨", "🧁", "🍰", "🎂", "🍩", "🍪", "🍫", "🍬", "🍭", "🍮", "🍯", "🍿", "🧃",
        "🥤", "🍕", "🍔", "🍟", "🌭", "🥓", "🍳", "🧇",
    ),
    "Animals" to listOf(
        "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐮", "🐷", "🐸",
        "🐵", "🐔", "🐧", "🐦", "🐣", "🦆", "🦅", "🦉", "🦇", "🐺", "🐗", "🐴", "🦄", "🐝",
        "🐛", "🦋", "🐌", "🐞", "🐜", "🦂", "🐍", "🦎", "🦖", "🦕", "🐙", "🦑", "🦐",
        "🦞", "🦀", "🐡", "🐠", "🐟", "🐬", "🐳", "🦈", "🐊", "🦍", "🐘", "🦏", "🐪", "🦒",
    ),
    "Faces" to listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇", "🙂", "🙃", "😉", "😌",
        "😍", "🥰", "😘", "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐", "🤓",
        "😎", "🤩", "🥳", "😏", "😒", "😞", "😔", "😟", "😕", "🙁", "😣", "😖", "😫", "😩",
        "🥺", "😢", "😭", "😤", "😠", "😡", "🤬", "🤯", "😳", "🥵", "🥶", "😱", "😨", "😰",
        "🤡", "💩", "👻", "💀", "👽", "👾", "🤖", "🎃",
    ),
    "Magic" to listOf(
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔", "❣️", "💕", "💞", "💓",
        "💗", "💖", "💘", "💝", "⭐", "🌟", "✨", "⚡", "💥", "🔥", "🌪️", "🌈", "☀️", "🌙",
        "💫", "💎", "🔮", "🧿", "🍀", "🍁", "🎯", "🎨", "🎭", "🎤", "🎧", "🎷", "🎸",
        "🎹", "🎺", "🎻", "🎲", "♟️", "🎮", "🎰", "🧩",
    ),
    "Arcade" to listOf(
        "🏆", "👑", "🎖️", "🥇", "🥈", "🥉", "⚽", "🏀", "🏈", "⚾", "🥎", "🎾", "🏐", "🏉",
        "🥏", "🎱", "🏓", "🏸", "🥊", "🥋", "🛹", "🚗", "🚀", "🛸", "⛵", "⚓", "💣", "🧨",
        "🗡️", "⚔️", "🛡️", "🔑", "🗝️", "💡", "⏰", "📱", "💻", "🔔", "🧲",
    ),
)

/** First user-perceived character (grapheme) of typed text, so "👍🏽" stays one emoji. */
internal fun firstGrapheme(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val it = BreakIterator.getCharacterInstance()
    it.setText(trimmed)
    val end = it.next()
    return if (end == BreakIterator.DONE) trimmed else trimmed.substring(0, end)
}

@Composable
private fun EmojiCell(emoji: String, selected: Boolean, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(if (selected) skin.accent.copy(alpha = 0.25f) else skin.surfaceDark)
            .border(if (selected) 2.dp else 1.dp, if (selected) skin.accent else skin.cardBorder, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = 22.sp) }
}

@Composable
private fun EmojiBrowser(selectedEmoji: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    var category by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it },
                label = { Text("Type or paste any emoji") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = {
                firstGrapheme(typed)?.let(onPick)
                typed = ""
            }) { Text("SET") }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories.size) { i ->
                FilterChip(selected = category == i, onClick = { category = i }, label = { Text(categories[i].first) })
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(categories[category].second) { emoji ->
                EmojiCell(emoji, emoji == selectedEmoji) { onPick(emoji) }
            }
        }
    }
}

@Composable
private fun PickerDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val skin = LocalSkin.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(24.dp))
                .background(skin.cardBg)
                .border(1.5.dp, skin.cardBorder, RoundedCornerShape(24.dp))
                .padding(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = skin.textPrimary)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

/** Edits the custom palette: tap a slot, then pick an emoji for it. */
@Composable
fun PaletteEditorDialog(initial: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val skin = LocalSkin.current
    val slots = remember {
        val start = initial.take(10).toMutableList()
        while (start.size < 8) start += Progress.DEFAULT_CUSTOM[start.size]
        start.toMutableStateList()
    }
    var selected by remember { mutableIntStateOf(0) }
    PickerDialog("CUSTOM PALETTE", onDismiss) {
        Text("Tap a slot, then an emoji. Slot ${selected + 1} is selected.", style = MaterialTheme.typography.bodySmall, color = skin.textSecondary)
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(112.dp),
            userScrollEnabled = false,
        ) {
            items(slots.size) { i -> EmojiCell(slots[i], i == selected) { selected = i } }
        }
        Spacer(Modifier.height(8.dp))
        EmojiBrowser(
            selectedEmoji = slots.getOrNull(selected),
            onPick = { emoji ->
                slots[selected] = emoji
                if (selected < slots.size - 1) selected++
            },
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TangibleButton("Reset", {
                slots.clear()
                slots.addAll(Progress.DEFAULT_CUSTOM)
                selected = 0
            }, secondary = true, height = 46.dp, modifier = Modifier.weight(1f))
            TangibleButton("Save", {
                onSave(slots.toList())
                onDismiss()
            }, height = 46.dp, modifier = Modifier.weight(1f))
        }
    }
}

/** Picks one emoji, for the crate or the colour bomb. */
@Composable
fun SingleEmojiDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(initial) }
    PickerDialog(title, onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Chosen:", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(48.dp)) { EmojiCell(chosen, selected = true) {} }
        }
        Spacer(Modifier.height(8.dp))
        EmojiBrowser(selectedEmoji = chosen, onPick = { chosen = it }, modifier = Modifier.weight(1f))
        TangibleButton("Save", {
            onSave(chosen)
            onDismiss()
        }, height = 46.dp)
    }
}
