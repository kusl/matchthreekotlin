package com.github.kusl.matchthreekotlin.ui.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.github.kusl.matchthreekotlin.game.EMPTY
import com.github.kusl.matchthreekotlin.game.FrameKind
import com.github.kusl.matchthreekotlin.game.GameSnapshot
import com.github.kusl.matchthreekotlin.game.TileKind
import com.github.kusl.matchthreekotlin.ui.theme.GameColors
import com.github.kusl.matchthreekotlin.ui.theme.Skin
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Position (in cells), scale and looks of one tile on screen, keyed by tile id. */
private class TileAnim(val id: Int, x: Float, y: Float, scale: Float) {
    val x = Animatable(x)
    val y = Animatable(y)
    val scale = Animatable(scale)
    var color by mutableIntStateOf(0)
    var kind by mutableStateOf(TileKind.NORMAL)
    var frozen by mutableStateOf(false)
    var crateHp by mutableIntStateOf(0)
    var dying = false
}

private enum class EffectType { BEAM_ROW, BEAM_COLUMN, RING, BIG_RING }

private class Effect(val type: EffectType, val x: Float, val y: Float) {
    val progress = Animatable(0f)
}

/**
 * The board. Each new [GameSnapshot] is animated to over [animMillis]: tiles slide to their new
 * cells, new ones fall in from above, cleared ones shrink away. With 0 everything snaps, which is
 * how autoplay shows its search.
 */
@Composable
fun BoardView(
    frame: GameSnapshot,
    animMillis: Int,
    skin: Skin,
    emojis: List<String>,
    crateEmoji: String,
    bombEmoji: String,
    selected: Int?,
    hintIds: Set<Int>,
    twistCell: Int?,
    onTap: (x: Float, y: Float) -> Unit,
    onSwipe: (x: Float, y: Float, dx: Float, dy: Float) -> Unit,
    onDrag: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val board = frame.board
    val cols = board.cols
    val rows = board.rows
    val tiles = remember { mutableStateMapOf<Int, TileAnim>() }
    val effects = remember { mutableStateListOf<Effect>() }
    val measurer = rememberTextMeasurer(cacheSize = 32)
    // Effects outlive the frame that started them, so they don't run in the per-frame effect below.
    val effectScope = rememberCoroutineScope()

    LaunchedEffect(frame) {
        val duration = animMillis
        val spec = tween<Float>(durationMillis = duration, easing = FastOutSlowInEasing)
        tiles.values.filter { it.dying }.map { it.id }.forEach { tiles.remove(it) }

        val newPerColumn = IntArray(cols)
        for (i in 0 until board.size) {
            val id = board.id[i]
            if (id != EMPTY && tiles[id] == null) newPerColumn[i % cols]++
        }
        val inPlace = frame.kind == FrameKind.START || tiles.isEmpty() || duration == 0
        val present = HashSet<Int>(board.size * 2)

        for (i in 0 until board.size) {
            val id = board.id[i]
            if (id == EMPTY) continue
            present += id
            val r = (i / cols).toFloat()
            val c = (i % cols).toFloat()
            var tile = tiles[id]
            if (tile == null) {
                tile = if (inPlace) {
                    TileAnim(id, c, r, if (duration == 0) 1f else 0f)
                } else {
                    TileAnim(id, c, r - newPerColumn[i % cols], 1f)
                }
                tiles[id] = tile
            }
            tile.color = board.color[i]
            tile.kind = board.kindAt(i)
            tile.frozen = board.frozen[i]
            tile.crateHp = board.crateHp[i]
            val t = tile
            if (duration == 0) {
                t.x.snapTo(c)
                t.y.snapTo(r)
                t.scale.snapTo(1f)
            } else {
                if (t.x.value != c) launch { t.x.animateTo(c, spec) }
                if (t.y.value != r) launch { t.y.animateTo(r, spec) }
                if (t.scale.value != 1f) launch { t.scale.animateTo(1f, spec) }
            }
        }

        for (t in tiles.values.toList()) {
            if (t.id in present) continue
            if (duration == 0) {
                tiles.remove(t.id)
                continue
            }
            val effectType = when (t.kind) {
                TileKind.STRIPED_H -> EffectType.BEAM_ROW
                TileKind.STRIPED_V -> EffectType.BEAM_COLUMN
                TileKind.WRAPPED -> EffectType.RING
                TileKind.COLOR_BOMB -> EffectType.BIG_RING
                else -> null
            }
            if (effectType != null) {
                val effect = Effect(effectType, t.x.value, t.y.value)
                effects += effect
                effectScope.launch {
                    effect.progress.animateTo(1f, tween(maxOf(duration, 150) + 100, easing = LinearEasing))
                    effects.remove(effect)
                }
            }
            t.dying = true
            launch {
                t.scale.animateTo(0f, tween((duration * 0.8f).toInt().coerceAtLeast(1)))
                tiles.remove(t.id)
            }
        }
    }

    val pulse = if (hintIds.isNotEmpty()) {
        val transition = rememberInfiniteTransition(label = "hint")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
            label = "hintPulse",
        )
        value
    } else {
        0f
    }

    val tapState = rememberUpdatedState(onTap)
    val swipeState = rememberUpdatedState(onSwipe)
    val dragState = rememberUpdatedState(onDrag)
    val twistMode = twistCell != null

    BoxWithConstraints(modifier) {
        val cellPx = constraints.maxWidth.toFloat() / cols
        val density = LocalDensity.current
        val emojiStyle = remember(cellPx) { TextStyle(fontSize = with(density) { (cellPx * 0.6f).toSp() }) }
        val layouts = remember(cellPx) { HashMap<String, TextLayoutResult>() }

        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Game board" }
                .pointerInput(cols, rows, twistMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = down.position
                        val unit = size.width.toFloat() / cols
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val delta = change.position - start
                            if (twistMode) {
                                if (moved || delta.getDistance() > unit * 0.25f) {
                                    moved = true
                                    dragState.value(change.position.x / unit, change.position.y / unit)
                                }
                            } else if (!moved && delta.getDistance() > unit * 0.3f) {
                                moved = true
                                swipeState.value(start.x / unit, start.y / unit, delta.x, delta.y)
                            }
                            change.consume()
                        }
                        if (!moved) tapState.value(start.x / unit, start.y / unit)
                    }
                },
        ) {
            val cell = size.width / cols
            drawCells(frame, cell, skin, selected)
            if (twistCell != null) drawTwistRotator(twistCell, cols, cell, skin)
            clipRect(0f, 0f, size.width, size.height) {
                for (t in tiles.values) {
                    val emoji = when (t.kind) {
                        TileKind.CRATE -> crateEmoji
                        TileKind.COLOR_BOMB -> bombEmoji
                        else -> emojis.getOrElse(t.color) { "❔" }
                    }
                    val layout = layouts.getOrPut(emoji) { measurer.measure(emoji, emojiStyle) }
                    drawTile(t, cell, layout, t.id in hintIds, pulse, skin)
                }
                for (e in effects) drawEffect(e, cell, skin)
            }
        }
    }
}

private fun DrawScope.drawCells(frame: GameSnapshot, cell: Float, skin: Skin, selected: Int?) {
    val board = frame.board
    val corner = CornerRadius(cell * 0.18f)
    val cellBg = skin.cardBg.copy(alpha = if (skin.dark) 0.35f else 0.55f)
    for (i in 0 until board.size) {
        val r = i / board.cols
        val c = i % board.cols
        val topLeft = Offset(c * cell + 2f, r * cell + 2f)
        val sz = Size(cell - 4f, cell - 4f)
        val isSelected = selected == i
        val jelly = board.jelly[i]
        val fill = when {
            isSelected -> skin.accent.copy(alpha = 0.35f)
            jelly -> GameColors.ice.copy(alpha = 0.38f)
            else -> cellBg
        }
        drawRoundRect(fill, topLeft, sz, corner)
        drawRoundRect(
            color = when {
                isSelected -> skin.accent
                jelly -> Color(0xFF8CE0FF).copy(alpha = 0.75f)
                else -> skin.cardBorder.copy(alpha = 0.7f)
            },
            topLeft = topLeft,
            size = sz,
            cornerRadius = corner,
            style = Stroke(if (isSelected) 2.5f * density else 1f * density),
        )
        if (jelly) drawCircle(Color.White.copy(alpha = 0.45f), cell * 0.05f, Offset(topLeft.x + cell * 0.16f, topLeft.y + cell * 0.16f))
    }
}

private fun DrawScope.drawTwistRotator(twistCell: Int, cols: Int, cell: Float, skin: Skin) {
    val r = twistCell / cols
    val c = twistCell % cols
    val topLeft = Offset(c * cell + 2f, r * cell + 2f)
    drawRoundRect(skin.accent.copy(alpha = 0.06f), topLeft, Size(cell * 2 - 4f, cell * 2 - 4f), CornerRadius(cell * 0.3f))
    drawRoundRect(
        skin.accent.copy(alpha = 0.8f), topLeft, Size(cell * 2 - 4f, cell * 2 - 4f), CornerRadius(cell * 0.3f),
        style = Stroke(2.5f * density),
    )
    val hub = Offset((c + 1) * cell, (r + 1) * cell)
    drawCircle(Color.Black.copy(alpha = 0.55f), cell * 0.34f, hub)
    drawCircle(skin.accent, cell * 0.32f, hub, style = Stroke(2f * density))
    drawArc(
        color = skin.accent,
        startAngle = -120f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = Offset(hub.x - cell * 0.18f, hub.y - cell * 0.18f),
        size = Size(cell * 0.36f, cell * 0.36f),
        style = Stroke(2.4f * density),
    )
}

private fun DrawScope.drawTile(t: TileAnim, cell: Float, layout: TextLayoutResult, hinted: Boolean, pulse: Float, skin: Skin) {
    var s = t.scale.value
    if (hinted && !t.dying) s *= 1f + sin(pulse) * 0.12f
    if (s <= 0.01f) return
    val center = Offset((t.x.value + 0.5f) * cell, (t.y.value + 0.5f) * cell)
    scale(s, pivot = center) {
        if (hinted) drawCircle(GameColors.hint.copy(alpha = 0.6f), cell * 0.46f, center, style = Stroke(3.5f * density))
        if (t.kind == TileKind.WRAPPED) drawCircle(skin.accent.copy(alpha = 0.5f), cell * 0.44f, center)
        if (t.kind == TileKind.COLOR_BOMB) drawCircle(Color.White.copy(alpha = 0.25f), cell * 0.44f, center)
        drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
        val half = cell * 0.44f
        when (t.kind) {
            TileKind.STRIPED_H -> drawLine(Color.White.copy(alpha = 0.9f), Offset(center.x - cell * 0.38f, center.y), Offset(center.x + cell * 0.38f, center.y), 3.5f * density)
            TileKind.STRIPED_V -> drawLine(Color.White.copy(alpha = 0.9f), Offset(center.x, center.y - cell * 0.38f), Offset(center.x, center.y + cell * 0.38f), 3.5f * density)
            TileKind.CRATE -> {
                val inset = cell * 0.41f
                drawRoundRect(Color(0xFF8D6E63).copy(alpha = 0.85f), Offset(center.x - inset, center.y - inset), Size(inset * 2, inset * 2), CornerRadius(cell * 0.1f), style = Stroke(2f * density))
                if (t.crateHp <= 1) {
                    drawLine(Color(0xFF5D4037), Offset(center.x - inset * 0.6f, center.y - inset * 0.7f), Offset(center.x + inset * 0.2f, center.y + inset * 0.6f), 2f * density)
                }
            }
            else -> Unit
        }
        if (t.frozen) {
            val tl = Offset(center.x - half, center.y - half)
            drawRoundRect(Color(0xFFB0ECFF).copy(alpha = 0.45f), tl, Size(half * 2, half * 2), CornerRadius(cell * 0.14f))
            drawRoundRect(Color(0xFFE0F7FF).copy(alpha = 0.9f), tl, Size(half * 2, half * 2), CornerRadius(cell * 0.14f), style = Stroke(2.5f * density))
        }
    }
}

private fun DrawScope.drawEffect(e: Effect, cell: Float, skin: Skin) {
    val p = e.progress.value
    val alpha = (1f - p).coerceIn(0f, 1f)
    val cx = (e.x + 0.5f) * cell
    val cy = (e.y + 0.5f) * cell
    when (e.type) {
        EffectType.BEAM_ROW -> {
            drawRect(GameColors.hint.copy(alpha = alpha * 0.8f), Offset(0f, cy - cell * 0.22f), Size(size.width, cell * 0.44f))
            drawRect(Color.White.copy(alpha = alpha), Offset(0f, cy - cell * 0.09f), Size(size.width, cell * 0.18f))
        }
        EffectType.BEAM_COLUMN -> {
            drawRect(GameColors.hint.copy(alpha = alpha * 0.8f), Offset(cx - cell * 0.22f, 0f), Size(cell * 0.44f, size.height))
            drawRect(Color.White.copy(alpha = alpha), Offset(cx - cell * 0.09f, 0f), Size(cell * 0.18f, size.height))
        }
        EffectType.RING -> drawCircle(skin.accent.copy(alpha = alpha * 0.85f), cell * 1.8f * p, Offset(cx, cy), style = Stroke(3.5f * density))
        EffectType.BIG_RING -> drawCircle(Color.White.copy(alpha = alpha * 0.85f), cell * 4f * p, Offset(cx, cy), style = Stroke(5f * density))
    }
}
