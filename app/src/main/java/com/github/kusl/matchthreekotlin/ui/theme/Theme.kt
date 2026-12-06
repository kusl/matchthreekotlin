package com.github.kusl.matchthreekotlin.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** One of the colour themes from the Flutter game (app_theme_skin.dart). */
data class Skin(
    val id: String,
    val name: String,
    val bgStart: Color,
    val bgMiddle: Color,
    val bgEnd: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val accent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val surfaceDark: Color,
    val dark: Boolean,
) {
    /** Readable text on an [accent] background. */
    val onAccent: Color get() = if (accent.luminance() > 0.5f) Color(0xFF1A1A1A) else Color.White
}

object Skins {
    val all = listOf(
        Skin("dark_charcoal", "Midnight Charcoal", Color(0xFF222222), Color(0xFF161616), Color(0xFF0F0F0F), Color(0xFF222222), Color(0xFF383838), Color(0xFFFFCE31), Color.White, Color(0xFFB0B0B0), Color(0xFF2E2E2E), true),
        Skin("pastel_rose", "Pastel Rose", Color(0xFFFFF0F5), Color(0xFFFFE4E1), Color(0xFFFFD1DC), Color(0xFFFFF8F9), Color(0xFFF4C2C2), Color(0xFFE86A92), Color(0xFF4A2E35), Color(0xFF8C5F6B), Color(0xFFFFE8EC), false),
        Skin("pastel_lavender", "Pastel Lavender", Color(0xFFF3E8FF), Color(0xFFE9D5FF), Color(0xFFDDD6FE), Color(0xFFFAF5FF), Color(0xFFD8B4FE), Color(0xFF9333EA), Color(0xFF3B1F5E), Color(0xFF6B4C9A), Color(0xFFF0E5FF), false),
        Skin("pastel_mint", "Pastel Mint", Color(0xFFE6F4F1), Color(0xFFD0EBE5), Color(0xFFBBE2D8), Color(0xFFF4FAF8), Color(0xFF9CDBCF), Color(0xFF2D9C88), Color(0xFF1E423B), Color(0xFF4F7A71), Color(0xFFDCF2EC), false),
        Skin("pastel_peach", "Pastel Peach", Color(0xFFFFF3EB), Color(0xFFFFE6D5), Color(0xFFFFD4BC), Color(0xFFFFFAF7), Color(0xFFFCD0B8), Color(0xFFF07848), Color(0xFF4E2616), Color(0xFF85503B), Color(0xFFFFEFE6), false),
        Skin("pastel_sky", "Pastel Sky", Color(0xFFEBF5FF), Color(0xFFD6E9FE), Color(0xFFBEDBFE), Color(0xFFF8FAFC), Color(0xFFA5F3FC), Color(0xFF2563EB), Color(0xFF1E3A8A), Color(0xFF475569), Color(0xFFE0F2FE), false),
        Skin("pastel_matcha", "Pastel Matcha", Color(0xFFF2F7ED), Color(0xFFE2EFE0), Color(0xFFCFE4CC), Color(0xFFF8FCF6), Color(0xFFBBE4B4), Color(0xFF5B9E4C), Color(0xFF24421E), Color(0xFF53734C), Color(0xFFE6F3E3), false),
        Skin("pastel_sunshine", "Pastel Sunshine", Color(0xFFFFFBEB), Color(0xFFFEF3C7), Color(0xFFFDE68A), Color(0xFFFFFFF7), Color(0xFFFDE047), Color(0xFFD97706), Color(0xFF451A03), Color(0xFF78350F), Color(0xFFFEF9C3), false),
        Skin("pastel_bubblegum", "Cotton Candy", Color(0xFFFDF2F8), Color(0xFFFCE7F3), Color(0xFFFBCFE8), Color(0xFFFFF7ED), Color(0xFFF9A8D4), Color(0xFFDB2777), Color(0xFF500724), Color(0xFF831843), Color(0xFFFDE8E8), false),
        Skin("pastel_twilight", "Periwinkle Dusk", Color(0xFFEEF2FF), Color(0xFFE0E7FF), Color(0xFFC7D2FE), Color(0xFFF8FAFC), Color(0xFFC7D2FE), Color(0xFF4F46E5), Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFFE0E7FF), false),
    )

    fun byId(id: String?): Skin = all.firstOrNull { it.id == id } ?: all.first()
}

val LocalSkin = staticCompositionLocalOf { Skins.all.first() }

object GameColors {
    val success = Color(0xFF4ECCA3)
    val danger = Color(0xFFFF4D4D)
    val combo = Color(0xFFFF8523)
    val ice = Color(0xFF64D2FF)
    val hint = Color(0xFFFFD56B)
}

/** The skin's radial background, as in the Flutter game. */
fun Modifier.skinBackground(skin: Skin): Modifier = background(
    Brush.radialGradient(0f to skin.bgStart, 0.65f to skin.bgMiddle, 1f to skin.bgEnd),
)

private val bold = TextStyle(fontWeight = FontWeight.Black, letterSpacing = 1.sp)

@Composable
fun MatchThreeTheme(skin: Skin, content: @Composable () -> Unit) {
    val colors = if (skin.dark) {
        darkColorScheme(
            primary = skin.accent, onPrimary = skin.onAccent,
            background = skin.bgMiddle, onBackground = skin.textPrimary,
            surface = skin.cardBg, onSurface = skin.textPrimary,
            surfaceVariant = skin.surfaceDark, onSurfaceVariant = skin.textSecondary,
            surfaceContainerHigh = skin.cardBg, surfaceContainerHighest = skin.surfaceDark,
            outline = skin.cardBorder, outlineVariant = skin.cardBorder,
            error = GameColors.danger,
        )
    } else {
        lightColorScheme(
            primary = skin.accent, onPrimary = skin.onAccent,
            background = skin.bgMiddle, onBackground = skin.textPrimary,
            surface = skin.cardBg, onSurface = skin.textPrimary,
            surfaceVariant = skin.surfaceDark, onSurfaceVariant = skin.textSecondary,
            surfaceContainerHigh = skin.cardBg, surfaceContainerHighest = skin.surfaceDark,
            outline = skin.cardBorder, outlineVariant = skin.cardBorder,
            error = GameColors.danger,
        )
    }
    val base = Typography()
    val typography = base.copy(
        headlineLarge = base.headlineLarge.merge(bold),
        headlineMedium = base.headlineMedium.merge(bold),
        headlineSmall = base.headlineSmall.merge(bold),
        titleLarge = base.titleLarge.merge(bold),
        titleMedium = base.titleMedium.merge(bold),
        labelLarge = base.labelLarge.merge(bold),
    )
    CompositionLocalProvider(LocalSkin provides skin) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
