package com.github.kusl.matchthreekotlin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kusl.matchthreekotlin.R
import com.github.kusl.matchthreekotlin.data.AutoplayEffort
import com.github.kusl.matchthreekotlin.data.Progress
import com.github.kusl.matchthreekotlin.data.ProgressRepository
import com.github.kusl.matchthreekotlin.ui.components.ScreenHeader
import com.github.kusl.matchthreekotlin.ui.theme.GameColors
import com.github.kusl.matchthreekotlin.ui.theme.LocalSkin
import com.github.kusl.matchthreekotlin.ui.theme.Skins

private enum class Picker { NONE, PALETTE, CRATE, BOMB }

@Composable
fun SettingsScreen(progress: Progress, repository: ProgressRepository, onBack: () -> Unit) {
    val skin = LocalSkin.current
    var picker by rememberSaveable { mutableStateOf(Picker.NONE) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    // The version is set per build output (see app/build.gradle.kts), so read it from the installed package.
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("SETTINGS", onBack, R.drawable.ic_arrow_back)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                Section("THEMES")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(Skins.all) { s ->
                        val selected = s.id == progress.themeId
                        Box(
                            Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(s.bgStart, s.bgEnd)))
                                .border(if (selected) 3.dp else 1.5.dp, if (selected) skin.accent else skin.cardBorder, CircleShape)
                                .clickable { repository.edit { it.copy(themeId = s.id) } }
                                .semantics { contentDescription = s.name + if (selected) ", selected" else "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(s.accent).border(2.dp, s.cardBg, CircleShape))
                        }
                    }
                }

                Section("EMOJI PIECE SET")
                Progress.PRESETS.forEach { (id, emojis) ->
                    PresetRow(id.uppercase(), emojis, progress.emojiPreset == id) { repository.edit { it.copy(emojiPreset = id) } }
                }
                PresetRow("CUSTOM PALETTE", progress.customEmojis, progress.emojiPreset == "custom", action = "EDIT" to { picker = Picker.PALETTE }) {
                    repository.edit { it.copy(emojiPreset = "custom") }
                }

                Section("SPECIAL TILES")
                PresetRow("STORAGE BOX", listOf(progress.crateEmoji), false, action = "EDIT" to { picker = Picker.CRATE }) { picker = Picker.CRATE }
                PresetRow("5-MATCH CANDY", listOf(progress.colorBombEmoji), false, action = "EDIT" to { picker = Picker.BOMB }) { picker = Picker.BOMB }

                Section("PREFERENCES")
                Toggle("Show hints", "Highlight the best move after 5 seconds", progress.hintsEnabled) { v -> repository.edit { it.copy(hintsEnabled = v) } }
                Toggle("Sound effects", "Play match and combo sounds", progress.soundEnabled) { v -> repository.edit { it.copy(soundEnabled = v) } }
                Toggle("Haptic feedback", "Vibrate on matches and buttons", progress.hapticsEnabled) { v -> repository.edit { it.copy(hapticsEnabled = v) } }
                Toggle("Twist limiter", "Undo a twist that makes no match", progress.twistLimiterEnabled) { v -> repository.edit { it.copy(twistLimiterEnabled = v) } }
                Toggle(
                    "Disable timed challenges",
                    "No 60-second timer on every 5th level. On by default, so autoplay never races a clock",
                    progress.disableTimedChallenges,
                ) { v -> repository.edit { it.copy(disableTimedChallenges = v) } }

                Section("AUTOPLAY")
                Text(
                    "How long autoplay may search, rewinding as often as it needs, before it plays the best line it found.",
                    style = MaterialTheme.typography.bodySmall,
                    color = skin.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutoplayEffort.entries.forEach { effort ->
                        FilterChip(
                            selected = progress.autoplayEffort == effort,
                            onClick = { repository.edit { it.copy(autoplayEffort = effort) } },
                            label = { Text("${effort.name.lowercase().replaceFirstChar(Char::uppercase)} · ${effort.seconds} s") },
                        )
                    }
                }

                Section("PROGRESS")
                TextButton(onClick = { confirmReset = true }) { Text("RESET LEVEL PROGRESS", color = GameColors.danger) }

                Section("ABOUT")
                Text("Match Three $version", style = MaterialTheme.typography.bodyMedium, color = skin.textPrimary)
                Text(
                    "A native Kotlin rewrite of the open-source Match 3 game by sidhant947. Offline, no ads, no tracking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = skin.textSecondary,
                )
                TextButton(onClick = { uri.openUri("https://github.com/kusl/matchthreekotlin") }) { Text("SOURCE CODE") }
                TextButton(onClick = { uri.openUri("https://github.com/sidhant947/Match3") }) { Text("ORIGINAL GAME") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    when (picker) {
        Picker.PALETTE -> PaletteEditorDialog(
            initial = progress.customEmojis,
            onSave = { emojis -> repository.edit { it.copy(customEmojis = emojis, emojiPreset = "custom") } },
            onDismiss = { picker = Picker.NONE },
        )
        Picker.CRATE -> SingleEmojiDialog(
            "STORAGE BOX EMOJI", progress.crateEmoji,
            onSave = { e -> repository.edit { it.copy(crateEmoji = e) } },
            onDismiss = { picker = Picker.NONE },
        )
        Picker.BOMB -> SingleEmojiDialog(
            "5-MATCH CANDY EMOJI", progress.colorBombEmoji,
            onSave = { e -> repository.edit { it.copy(colorBombEmoji = e) } },
            onDismiss = { picker = Picker.NONE },
        )
        Picker.NONE -> Unit
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("RESET PROGRESS?") },
            text = { Text("All levels and stars go back to the start. Your settings stay.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    repository.reset()
                }) { Text("RESET", color = GameColors.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("CANCEL") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    val skin = LocalSkin.current
    Spacer(Modifier.height(14.dp))
    HorizontalDivider(color = skin.cardBorder.copy(alpha = 0.4f))
    Spacer(Modifier.height(12.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = skin.textPrimary)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun PresetRow(
    title: String,
    emojis: List<String>,
    selected: Boolean,
    action: Pair<String, () -> Unit>? = null,
    onClick: () -> Unit,
) {
    val skin = LocalSkin.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(shape)
            .background(if (selected) skin.accent.copy(alpha = 0.12f) else skin.cardBg.copy(alpha = 0.5f))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) skin.accent else skin.cardBorder.copy(alpha = 0.5f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = if (selected) skin.accent else skin.textPrimary)
            Text(emojis.take(6).joinToString(" "), fontSize = 18.sp)
        }
        if (action != null) TextButton(onClick = action.second) { Text(action.first) }
        if (selected) Text("✓", color = skin.accent, fontSize = 20.sp)
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val skin = LocalSkin.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = skin.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = skin.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = value, onCheckedChange = onChange)
    }
}
