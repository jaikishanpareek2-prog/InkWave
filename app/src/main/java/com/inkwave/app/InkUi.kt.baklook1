package com.inkwave.app

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Reusable InkWave building blocks. Every Compose screen uses these, so everything looks related.

object Ink {
    val colors: InkColors
        @Composable @ReadOnlyComposable get() = LocalInkColors.current
    val shapes: InkShapes
        @Composable @ReadOnlyComposable get() = LocalInkShapes.current
    val motion: InkMotion
        @Composable @ReadOnlyComposable get() = LocalInkMotion.current
}

// One haptic language: tick = small, medium = important, strong = capture, success = done.
enum class Hap { TICK, MEDIUM, STRONG, SUCCESS }

object InkHaptics {
    fun fire(v: View, on: Boolean, k: Hap) {
        if (!on) return
        val c = when (k) {
            Hap.TICK -> HapticFeedbackConstants.CLOCK_TICK
            Hap.MEDIUM -> HapticFeedbackConstants.KEYBOARD_TAP
            Hap.STRONG -> HapticFeedbackConstants.LONG_PRESS
            Hap.SUCCESS -> if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP
        }
        v.performHapticFeedback(c)
    }
}

// A soft rounded cookie, the InkWave signature shape.
class CookieShape(private val lobes: Int = 9, private val amp: Float = 0.06f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = min(size.width, size.height) / 2f / (1f + amp)
        val n = 96
        for (i in 0..n) {
            val a = (i.toFloat() / n) * 2f * PI.toFloat()
            val rad = r * (1f + amp * cos(lobes * a))
            val x = cx + rad * cos(a)
            val y = cy + rad * sin(a)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return Outline.Generic(p)
    }
}

@Composable
fun InkText(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 15,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Ink.colors.text,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        lineHeight = (size * 1.3f).sp,
        fontWeight = weight,
        textAlign = align,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

// Press feedback: springs down a little, springs back, small haptic.
@Composable
fun Modifier.inkClick(hap: Hap = Hap.TICK, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val m = Ink.motion
    val sc by animateFloatAsState(if (pressed && m.animated) 0.96f else 1f, m.bouncy<Float>(), label = "press")
    val view = LocalView.current
    return this
        .graphicsLayer {
            scaleX = sc
            scaleY = sc
        }
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button) {
            InkHaptics.fire(view, m.haptics, hap)
            onClick()
        }
}

@Composable
fun InkCard(
    modifier: Modifier = Modifier,
    shape: Shape = Ink.shapes.card,
    color: Color = Ink.colors.surface2,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val base = if (onClick != null) modifier.inkClick(onClick = onClick) else modifier
    Column(modifier = base.clip(shape).background(color).padding(16.dp), content = content)
}

@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    hap: Hap = Hap.TICK
) {
    val c = Ink.colors
    val bg = if (filled) c.primary else c.surface3
    val fg = if (filled) c.onPrimary else c.text
    Box(
        modifier = modifier
            .inkClick(hap = hap, onClick = onClick)
            .heightIn(min = 52.dp)
            .clip(Ink.shapes.button)
            .background(bg)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        InkText(text, size = 16, weight = FontWeight.Medium, color = fg, align = TextAlign.Center)
    }
}

@Composable
fun InkChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ink.colors
    val m = Ink.motion
    val bg by animateColorAsState(if (selected) c.primaryContainer else c.surface3, m.soft<Color>(220), label = "chip")
    val fg = if (selected) c.onPrimaryContainer else c.text
    Row(
        modifier = modifier
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .heightIn(min = 44.dp)
            .clip(Ink.shapes.chip)
            .background(bg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (selected) {
            InkText("✓", size = 14, weight = FontWeight.Bold, color = fg)
            Spacer(Modifier.width(6.dp))
        }
        InkText(label, size = 14, color = fg, maxLines = 1)
    }
}

@Composable
fun InkSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Ink.shapes.button)
            .background(c.surface3)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) c.primary else Color.Transparent, m.soft<Color>(220), label = "seg")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .inkClick(onClick = { onSelect(i) })
                    .semantics(mergeDescendants = true) { this.selected = sel }
                    .heightIn(min = 44.dp)
                    .clip(Ink.shapes.button)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                InkText(
                    label, size = 14,
                    weight = if (sel) FontWeight.Medium else FontWeight.Normal,
                    color = if (sel) c.onPrimary else c.text,
                    align = TextAlign.Center, maxLines = 1
                )
            }
        }
    }
}

@Composable
fun InkSwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    val view = LocalView.current
    val track by animateColorAsState(if (checked) c.primary else c.surface3, m.soft<Color>(220), label = "trk")
    val thumbX by animateDpAsState(if (checked) 22.dp else 0.dp, m.bouncy(), label = "thx")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Ink.shapes.medium)
            .toggleable(value = checked, role = Role.Switch, onValueChange = {
                InkHaptics.fire(view, m.haptics, Hap.TICK)
                onChange(it)
            })
            .heightIn(min = 52.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            InkText(title, size = 16, weight = FontWeight.Medium)
            if (sub.isNotEmpty()) InkText(sub, size = 13, color = c.subtle)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(width = 52.dp, height = 30.dp)
                .clip(RoundedCornerShape(50))
                .background(track)
                .padding(3.dp)
        ) {
            Box(
                Modifier
                    .offset(x = thumbX)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (checked) c.onPrimary else c.subtle)
            )
        }
    }
}

@Composable
fun InkSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InkText(title.uppercase(), size = 12, weight = FontWeight.Medium, color = Ink.colors.subtle)
        content()
    }
}

// A slider with a colored track (used for hue, saturation, tint). Works with touch and screen readers.
@Composable
fun InkSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    brush: Brush?,
    onChange: (Float) -> Unit
) {
    val c = Ink.colors
    val density = LocalDensity.current
    val thumb = 28.dp
    val thumbPx = with(density) { thumb.toPx() }
    var wPx by remember { mutableStateOf(1f) }
    val cb by rememberUpdatedState(onChange)
    val range = min..max
    fun setFrom(x: Float) {
        val usable = (wPx - thumbPx).coerceAtLeast(1f)
        val f = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
        cb(min + f * (max - min))
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InkText(label, size = 13, color = c.subtle)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .onSizeChanged { wPx = it.width.toFloat() }
                .pointerInput(Unit) { detectTapGestures { off -> setFrom(off.x) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(onDragStart = { setFrom(it.x) }) { change, _ ->
                        change.consume()
                        setFrom(change.position.x)
                    }
                }
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(min, max), range)
                    setProgress(action = { v ->
                        cb(v.coerceIn(min, max))
                        true
                    })
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val trackMod = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .clip(RoundedCornerShape(50))
            if (brush != null) {
                Box(trackMod.background(brush))
            } else {
                Box(trackMod.background(Ink.colors.surface3))
            }
            val frac = if (max > min) ((value - min) / (max - min)).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .offset { IntOffset(((wPx - thumbPx).coerceAtLeast(0f) * frac).roundToInt(), 0) }
                    .size(thumb)
                    .border(3.dp, Color.White, CircleShape)
                    .padding(3.dp)
                    .background(Color(0xFF202020), CircleShape)
            )
        }
    }
}

// Slow flowing ink waves. Cheap to draw and switched off automatically in performance mode.
@Composable
fun InkWaveBackdrop(modifier: Modifier = Modifier) {
    val c = Ink.colors
    val m = Ink.motion
    if (m.bgFx) {
        val t = rememberInfiniteTransition(label = "waves")
        val ph by t.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
            label = "ph"
        )
        WavesCanvas(modifier, c.primary, c.tertiary) { ph }
    } else {
        WavesCanvas(modifier, c.primary, c.tertiary) { 0f }
    }
}

@Composable
private fun WavesCanvas(modifier: Modifier, a: Color, b: Color, phase: () -> Float) {
    Canvas(modifier) {
        val p = phase()
        drawWave(0.55f, 0.07f, 1.0f, p, a.copy(alpha = 0.16f))
        drawWave(0.70f, 0.06f, 1.6f, 1f - p * 1.3f, b.copy(alpha = 0.12f))
    }
}

private fun DrawScope.drawWave(baseFrac: Float, ampFrac: Float, freq: Float, phase: Float, color: Color) {
    val w = size.width
    val h = size.height
    val path = Path()
    path.moveTo(0f, h)
    var x = 0f
    while (x <= w) {
        val y = h * baseFrac + h * ampFrac * sin((x / w) * 2f * PI.toFloat() * freq + phase)
        path.lineTo(x, y)
        x += 12f
    }
    path.lineTo(w, h)
    path.close()
    drawPath(path, color)
}

@Composable
private fun MiniTile(bg: Color, dot: Color, shape: Shape, modifier: Modifier) {
    Box(
        modifier.height(56.dp).clip(shape).background(bg),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(20.dp).background(dot, CookieShape(6, 0.10f)))
    }
}

// A small picture of the InkWave home screen that follows the chosen theme live.
@Composable
fun MiniInkPreview(modifier: Modifier = Modifier) {
    val c = Ink.colors
    val sh = Ink.shapes
    val frame = RoundedCornerShape(28.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(frame)
            .background(c.bg)
            .border(1.dp, c.outline, frame)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                InkText("InkWave", size = 24, weight = FontWeight.Medium)
                InkText(tr("Ready to scan?", "Готовы сканировать?"), size = 13, color = c.subtle)
            }
            Box(
                Modifier.size(40.dp).background(c.secondaryContainer, CookieShape()),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(14.dp).background(c.secondary, CircleShape))
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(sh.hero)
                .background(c.primaryContainer)
                .padding(16.dp)
        ) {
            Box(
                Modifier
                    .size(92.dp)
                    .align(Alignment.CenterEnd)
                    .background(c.primary.copy(alpha = 0.25f), CookieShape(7, 0.08f))
            )
            Column(Modifier.align(Alignment.CenterStart)) {
                InkText(tr("Scan document", "Сканировать"), size = 18, weight = FontWeight.Medium, color = c.onPrimaryContainer)
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .clip(sh.button)
                        .background(c.primary)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    InkText("+ " + tr("Scan", "Скан"), size = 14, weight = FontWeight.Medium, color = c.onPrimary)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniTile(c.secondaryContainer, c.secondary, sh.card, Modifier.weight(1f))
            MiniTile(c.tertiaryContainer, c.tertiary, sh.cardAlt, Modifier.weight(1f))
            MiniTile(c.surface3, c.primary, sh.card, Modifier.weight(1f))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(sh.button)
                .background(c.surface2)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(width = 44.dp, height = 24.dp).clip(RoundedCornerShape(50)).background(c.primaryContainer))
            Box(Modifier.size(18.dp).background(c.subtle.copy(alpha = 0.5f), CircleShape))
            Box(Modifier.size(18.dp).background(c.subtle.copy(alpha = 0.5f), CircleShape))
            Box(Modifier.size(18.dp).background(c.subtle.copy(alpha = 0.5f), CircleShape))
        }
    }
}
