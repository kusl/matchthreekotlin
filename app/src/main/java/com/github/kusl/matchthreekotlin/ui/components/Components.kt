package com.github.kusl.matchthreekotlin.ui.components

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kusl.matchthreekotlin.ui.theme.LocalSkin

/** Haptic tick for buttons, if the player allows haptics. */
@Composable
fun rememberClickFeedback(enabled: Boolean): () -> Unit {
    val view = LocalView.current
    return remember(view, enabled) {
        { if (enabled) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    }
}

/** The chunky gradient button from the Flutter game, with a press-down squash. */
@Composable
fun TangibleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondary: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 54.dp,
    color: Color? = null,
) {
    val skin = LocalSkin.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, label = "press")
    val base = color ?: if (secondary) skin.cardBg else skin.accent
    val bottom = color ?: if (secondary) skin.surfaceDark else skin.accent
    val textColor = when {
        color != null -> Color.White
        secondary -> skin.textPrimary
        else -> skin.onAccent
    }
    val border = if (secondary) skin.cardBorder else base.copy(alpha = 0.6f)
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .scale(scale)
            .alpha(if (enabled) 1f else 0.5f)
            .shadow(if (pressed) 1.dp else 4.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(base.copy(alpha = 0.88f), bottom)))
            .border(2.dp, border, shape)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            color = textColor,
            style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp),
            textAlign = TextAlign.Center,
        )
    }
}

/** Round icon button used in screen headers. */
@Composable
fun CircleIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    highlighted: Boolean = false,
    enabled: Boolean = true,
) {
    val skin = LocalSkin.current
    Box(
        modifier = modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(if (highlighted) skin.accent else skin.cardBg)
            .border(BorderStroke(1.5.dp, if (highlighted) skin.accent else skin.cardBorder), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = tint ?: if (highlighted) skin.onAccent else skin.textPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** A rounded card in the skin's colours. */
@Composable
fun SkinCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val skin = LocalSkin.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(skin.cardBg)
            .border(1.5.dp, skin.cardBorder, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) { content() }
}

/** Back button plus a centred title, as on every Flutter screen. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, @DrawableRes backIcon: Int, subtitle: String? = null) {
    val skin = LocalSkin.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        CircleIconButton(backIcon, "Back", onBack)
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f),
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = skin.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelLarge, color = skin.accent)
        }
        Spacer(Modifier.width(44.dp))
    }
}
