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
import androidx.compose.runtime.State
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.semantics.liveRegion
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
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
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
    val cfg: ThemeConfig
        @Composable @ReadOnlyComposable get() = LocalInkCfg.current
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
    val isError = color == Ink.colors.error
    Text(
        text = text,
        modifier = if (isError && A11y.speakResults) modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Assertive } else modifier,
        color = color,
        fontSize = size.sp,
        lineHeight = (size * 1.3f).sp,
        fontWeight = weight,
        textAlign = align,
        fontFamily = InkFonts.family(Ink.cfg.font),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

// The InkWave name: two colors, bold, with a small wave under "Wave".
@Composable
fun InkWordmark(size: Int, modifier: Modifier = Modifier) {
    val c = Ink.colors
    val wave = c.primary
    val flow: State<Float>? = if (Ink.motion.mode == MotionMode.FULL) {
        rememberInfiniteTransition(label = "wmFlow").animateFloat(
            initialValue = 0f, targetValue = 2f * PI.toFloat(),
            animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "wmPhase"
        )
    } else null
    androidx.compose.material3.Text(
        text = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = c.text))
            append("Ink")
            pop()
            pushStyle(androidx.compose.ui.text.SpanStyle(color = c.primary))
            append("Wave")
            pop()
        },
        modifier = modifier.drawBehind {
            val w = this.size.width * 0.46f
            val x0 = this.size.width - w
            val y0 = this.size.height - 9.dp.toPx()
            val ph = flow?.value ?: 0f
            val p = Path()
            p.moveTo(x0, y0)
            var x = 0f
            while (x <= w) {
                p.lineTo(x0 + x, y0 + 2.2.dp.toPx() * sin(x / w * 5f * PI.toFloat() - ph))
                x += 3f
            }
            drawPath(p, wave.copy(alpha = 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        },
        fontSize = size.sp,
        lineHeight = (size * 1.3f).sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFamily = InkFonts.family(Ink.cfg.font),
        maxLines = 1
    )
}

// Press feedback (Material 3 Expressive): springs down, springs back with a small overshoot, small haptic.
// A screen can pass its own interaction source to read the pressed state, for example for a shape morph.
@Composable
fun Modifier.inkClick(
    hap: Hap = Hap.TICK,
    enabled: Boolean = true,
    source: MutableInteractionSource? = null,
    onClick: () -> Unit
): Modifier {
    val own = remember { MutableInteractionSource() }
    val src = source ?: own
    val pressed by src.collectIsPressedAsState()
    val m = Ink.motion
    val sc by animateFloatAsState(if (pressed && m.animated) 0.95f else 1f, m.fastSpatial<Float>(), label = "press")
    val view = LocalView.current
    return this
        .graphicsLayer {
            scaleX = sc
            scaleY = sc
            alpha = if (pressed) 0.8f else 1f
        }
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button) {
            InkHaptics.fire(view, m.haptics, hap)
            onClick()
        }
}

// Expressive shape morph: a pill relaxes into a softer rounded rectangle while pressed, then springs back.
// Only the Expressive and Pill shape styles morph; the other styles keep their own shape.
@Composable
fun inkPressShape(pressed: Boolean, rest: Shape): Shape {
    val s = Ink.cfg.shape
    val m = Ink.motion
    val morph = s == ShapeStyle.EXPRESSIVE || s == ShapeStyle.PILL
    val t by animateFloatAsState(if (pressed && m.animated && morph) 1f else 0f, m.fastSpatial<Float>(), label = "morph")
    if (!morph) return rest
    return RoundedCornerShape(percent = (50f - 22f * t).roundToInt().coerceIn(0, 50))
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    hap: Hap = Hap.TICK
) {
    val c = Ink.colors
    val m = Ink.motion
    val view = LocalView.current
    androidx.compose.material3.Button(
        onClick = {
            InkHaptics.fire(view, m.haptics, hap)
            onClick()
        },
        modifier = modifier.heightIn(min = 56.dp),
        shapes = androidx.compose.material3.ButtonDefaults.shapes(
            shape = Ink.shapes.button,
            pressedShape = RoundedCornerShape(16.dp)
        ),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = if (filled) c.primary else c.secondaryContainer,
            contentColor = if (filled) c.onPrimary else c.text
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
    ) {
        InkText(text, size = 16, weight = FontWeight.Bold, color = if (filled) c.onPrimary else c.text, align = TextAlign.Center)
    }
}

// The big extended action button (Material 3 Expressive extended FAB): icon and label, springs and morphs when pressed.
@Composable
fun InkExtendedFab(
    text: String,
    icon: IconKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hap: Hap = Hap.STRONG
) {
    val c = Ink.colors
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shape = inkPressShape(pressed, Ink.shapes.button)
    Row(
        modifier = modifier
            .inkClick(hap = hap, source = src, onClick = onClick)
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(c.primary)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        InkIcon(icon, c.onPrimary, Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        InkText(text, size = 18, weight = FontWeight.Bold, color = c.onPrimary)
    }
}

@Composable
fun InkChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ink.colors
    val m = Ink.motion
    val bg by animateColorAsState(if (selected) c.secondaryContainer else c.surface3, m.effects<Color>(), label = "chip")
    val fg = c.text
    // Expressive: the chip morphs from a soft rounded rectangle to a full pill when it is selected.
    val style = Ink.cfg.shape
    val morph = style == ShapeStyle.EXPRESSIVE || style == ShapeStyle.PILL
    val pct by animateFloatAsState(if (selected) 50f else 30f, m.fastSpatial<Float>(), label = "chipShape")
    val shape: Shape = if (morph) RoundedCornerShape(percent = pct.roundToInt().coerceIn(0, 50)) else Ink.shapes.chip
    Row(
        modifier = modifier
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(bg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (selected) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(fg))
            Spacer(Modifier.width(6.dp))
        }
        InkText(label, size = 14, weight = if (selected) FontWeight.Bold else FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
fun InkSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // Material 3 Expressive connected button group: the chosen button is a full pill, the others are soft rectangles
    val c = Ink.colors
    val m = Ink.motion
    val n = options.size
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) c.primary else c.surface3, m.effects<Color>(), label = "seg")
            val outer = 50f
            val inner = 16f
            val ts by animateFloatAsState(if (sel || i == 0) outer else inner, m.fastSpatial<Float>(), label = "segTs")
            val te by animateFloatAsState(if (sel || i == n - 1) outer else inner, m.fastSpatial<Float>(), label = "segTe")
            val shape = RoundedCornerShape(
                topStartPercent = ts.roundToInt().coerceIn(0, 50),
                topEndPercent = te.roundToInt().coerceIn(0, 50),
                bottomEndPercent = te.roundToInt().coerceIn(0, 50),
                bottomStartPercent = ts.roundToInt().coerceIn(0, 50)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .inkClick(onClick = { onSelect(i) })
                    .semantics(mergeDescendants = true) { this.selected = sel }
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                InkText(
                    label, size = 14,
                    weight = if (sel) FontWeight.Bold else FontWeight.Medium,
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
        InkSwitch(checked)
    }
}

@Composable
fun InkSection(title: String, icon: IconKind? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = Ink.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                InkIcon(icon, c.primary, Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
            }
            InkText(title, size = 22, weight = FontWeight.Bold)
        }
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
    if (brush == null) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            InkText(label, size = 13, color = c.subtle)
            androidx.compose.material3.Slider(
                value = value.coerceIn(min, max),
                onValueChange = onChange,
                valueRange = min..max,
                modifier = Modifier.semantics { contentDescription = label },
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = c.primary,
                    activeTrackColor = c.primary,
                    inactiveTrackColor = c.surface3
                )
            )
        }
        return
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
fun InkWaveBackdrop(modifier: Modifier = Modifier, single: Boolean = false) {
    val c = Ink.colors
    val m = Ink.motion
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var visible by remember { mutableStateOf(true) }
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) visible = true
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) visible = false
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (m.bgFx && visible) {
        // smart: weaker phones draw the slow waves a bit lighter, strong phones stay full
        val lite = InkDevice.weak(androidx.compose.ui.platform.LocalContext.current) && Ink.cfg.perf != PerfMode.QUALITY
        if (lite) {
            val ph = remember { mutableStateOf(0f) }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                val t0 = System.nanoTime()
                while (true) {
                    val el = (System.nanoTime() - t0) / 14_000_000_000.0
                    ph.value = ((el - Math.floor(el)) * 2.0 * PI).toFloat()
                    kotlinx.coroutines.delay(45)
                }
            }
            WavesCanvas(modifier, c.primary, c.tertiary, single) { ph.value }
        } else {
            val t = rememberInfiniteTransition(label = "waves")
            val ph by t.animateFloat(
                initialValue = 0f,
                targetValue = (2.0 * PI).toFloat(),
                animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
                label = "ph"
            )
            WavesCanvas(modifier, c.primary, c.tertiary, single) { ph }
        }
    } else {
        WavesCanvas(modifier, c.primary, c.tertiary, single) { 0f }
    }
}

@Composable
private fun WavesCanvas(modifier: Modifier, a: Color, b: Color, single: Boolean, phase: () -> Float) {
    Canvas(modifier) {
        val p = phase()
        drawWave(0.55f, 0.07f, 1.0f, p, a.copy(alpha = 0.16f))
        if (!single) drawWave(0.70f, 0.06f, 1.6f, 1f - p * 1.3f, b.copy(alpha = 0.12f))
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
        x += 24f
    }
    path.lineTo(w, h)
    path.close()
    drawPath(path, color)
}

// ---------- polar shapes: cookie, flower, squircle, circle, square (they can morph into each other) ----------

private fun polarR(kind: IconShape, a: Float): Float {
    val c = cos(a)
    val s = sin(a)
    return when (kind) {
        IconShape.CIRCLE -> 1f
        IconShape.COOKIE -> (1f + 0.06f * cos(9f * a)) / 1.06f
        IconShape.FLOWER -> (1f + 0.17f * cos(7f * a)) / 1.17f
        IconShape.SQUIRCLE -> {
            val q = abs(c).toDouble().pow(4.0) + abs(s).toDouble().pow(4.0)
            (1.0 / q.pow(0.25)).toFloat()
        }
        IconShape.SQUARE -> {
            val q = abs(c).toDouble().pow(12.0) + abs(s).toDouble().pow(12.0)
            (1.0 / q.pow(1.0 / 12.0)).toFloat()
        }
    }
}

private fun buildPolar(size: Size, rAt: (Float) -> Float): Outline {
    val p = Path()
    val n = 120
    for (i in 0..n) {
        val a = (i.toFloat() / n) * 2f * PI.toFloat()
        val r = rAt(a)
        val x = size.width / 2f * (1f + r * cos(a))
        val y = size.height / 2f * (1f + r * sin(a))
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return Outline.Generic(p)
}

data class PolarShape(val kind: IconShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        buildPolar(size) { a -> polarR(kind, a) }
}

// t = 0 is the first shape, t = 1 is the second shape.
class MorphShape(private val from: IconShape, private val to: IconShape, private val t: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        buildPolar(size) { a -> polarR(from, a) * (1f - t) + polarR(to, a) * t }
}

// A card with a soft wave along the bottom edge, like ink.
class WavyShape(private val amp: Dp = 9.dp, private val waves: Int = 3, private val corner: Dp = 28.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val a = with(density) { amp.toPx() }
        val cr = with(density) { corner.toPx() }
        val k = cr * 0.45f
        val p = Path()
        p.moveTo(0f, cr)
        p.cubicTo(0f, k, k, 0f, cr, 0f)
        p.lineTo(size.width - cr, 0f)
        p.cubicTo(size.width - k, 0f, size.width, k, size.width, cr)
        p.lineTo(size.width, size.height - a)
        val n = 60
        for (i in 0..n) {
            val f = i.toFloat() / n
            val x = size.width * (1f - f)
            val y = size.height - a - a * sin(f * waves * 2f * PI.toFloat())
            p.lineTo(x, y)
        }
        p.close()
        return Outline.Generic(p)
    }
}

// ---------- connected rows (big outer corners, small inner corners) ----------

enum class RowPos { ONLY, FIRST, MIDDLE, LAST }

fun rowShape(pos: RowPos): Shape = when (pos) {
    RowPos.ONLY -> RoundedCornerShape(28.dp)
    RowPos.FIRST -> RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 6.dp, bottomStart = 6.dp)
    RowPos.MIDDLE -> RoundedCornerShape(6.dp)
    RowPos.LAST -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomEnd = 28.dp, bottomStart = 28.dp)
}

fun posOf(i: Int, n: Int): RowPos = when {
    n <= 1 -> RowPos.ONLY
    i == 0 -> RowPos.FIRST
    i == n - 1 -> RowPos.LAST
    else -> RowPos.MIDDLE
}

@Composable
fun InkGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
}

@Composable
fun InkRow(
    pos: RowPos,
    title: String,
    sub: String,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    trailing: @Composable () -> Unit = {},
    action: Boolean = false,
    chevron: Boolean = false
) {
    val c = Ink.colors
    val compact = Ink.cfg.compact
    Row(
        modifier
            .fillMaxWidth()
            .clip(rowShape(pos))
            .background(c.surface2)
            .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Rows you can press keep the coloured badge; information rows show a plain icon.
        Box(
            Modifier.size(if (compact) 44.dp else 48.dp).then(if (action) Modifier.background(c.primaryContainer, PolarShape(Ink.cfg.iconShape)) else Modifier),
            contentAlignment = Alignment.Center
        ) { icon() }
        Spacer(Modifier.width(if (action) 14.dp else 10.dp))
        Column(Modifier.weight(1f)) {
            InkText(title, size = 16, weight = FontWeight.Bold)
            if (sub.isNotEmpty()) InkText(sub, size = 14, color = c.subtle)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
        if (chevron) InkIcon(IconKind.CHEVRON, c.subtle, Modifier.size(20.dp))
    }
}

// The official Material 3 switch, shown inside a row that handles the tap. A mark in the thumb
// keeps the state clear without relying on colour alone.
@Composable
fun InkSwitch(checked: Boolean) {
    val c = Ink.colors
    androidx.compose.material3.Switch(
        checked = checked,
        onCheckedChange = null,
        thumbContent = if (checked) {
            { Box(Modifier.size(10.dp).clip(CircleShape).background(c.primary)) }
        } else null,
        colors = androidx.compose.material3.SwitchDefaults.colors(
            checkedThumbColor = c.onPrimary,
            checkedTrackColor = c.primary,
            uncheckedThumbColor = c.subtle,
            uncheckedTrackColor = c.surface3,
            uncheckedBorderColor = c.outline
        )
    )
}

@Composable
fun InkToggleRow(
    pos: RowPos,
    title: String,
    sub: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: @Composable () -> Unit
) {
    val m = Ink.motion
    val view = LocalView.current
    InkRow(
        pos, title, sub,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = {
            InkHaptics.fire(view, m.haptics, Hap.TICK)
            onChange(it)
        }),
        icon = icon,
        trailing = { InkSwitch(checked) },
        action = true
    )
}

// ---------- preview: a small copy of the real Home, only things that exist on it ----------

@Composable
private fun MiniTile(label: String, glyph: Int, scan: Boolean, index: Int, modifier: Modifier) {
    val c = Ink.colors
    val bg = when (index % 3) {
        0 -> c.primaryContainer
        1 -> c.secondaryContainer
        else -> c.tertiaryContainer
    }
    val fg = when (index % 3) {
        0 -> c.onPrimaryContainer
        1 -> c.secondary
        else -> c.tertiary
    }
    Column(
        modifier.clip(Ink.shapes.card).background(c.surface2).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(34.dp).background(bg, PolarShape(Ink.cfg.iconShape)), contentAlignment = Alignment.Center) {
            if (scan) InkIcon(IconKind.SCAN, fg, Modifier.size(20.dp)) else ToolGlyph(glyph, fg, 20.dp)
        }
        Spacer(Modifier.height(6.dp))
        InkText(label, size = 11, weight = FontWeight.Medium, align = TextAlign.Center, maxLines = 2)
    }
}

@Composable
fun MiniHome(modifier: Modifier = Modifier) {
    val c = Ink.colors
    val sh = Ink.shapes
    val frame = RoundedCornerShape(28.dp)
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(frame)
                .background(c.bg)
                .border(1.dp, c.outline, frame)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    InkWordmark(22)
                    InkText(tr("Good morning", "Доброе утро"), size = 12, color = c.subtle)
                }
                Box(Modifier.size(34.dp).background(c.surface3, PolarShape(Ink.cfg.iconShape)), contentAlignment = Alignment.Center) {
                    InkIcon(IconKind.SLIDERS, c.text, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(34.dp).background(c.primaryContainer, PolarShape(Ink.cfg.iconShape)), contentAlignment = Alignment.Center) {
                    ToolGlyph(1, c.onPrimaryContainer, 20.dp)
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
                    .clip(sh.hero)
                    .background(c.primaryContainer)
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                        .background(c.primary.copy(alpha = 0.22f), PolarShape(Ink.cfg.iconShape)),
                    contentAlignment = Alignment.Center
                ) { InkIcon(IconKind.SCAN, c.onPrimaryContainer, Modifier.size(24.dp)) }
                Column(Modifier.padding(16.dp)) {
                    InkText(tr("Ready to scan?", "Готовы сканировать?"), size = 18, weight = FontWeight.Medium, color = c.onPrimaryContainer)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.clip(sh.button).background(c.primary).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InkIcon(IconKind.SCAN, c.onPrimary, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        InkText(tr("Scan document", "Сканировать"), size = 13, weight = FontWeight.Medium, color = c.onPrimary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniTile(tr("Scan", "Скан"), 0, true, 0, Modifier.weight(1f))
                MiniTile(tr("Photos to PDF", "Фото в PDF"), 4, false, 1, Modifier.weight(1f))
                MiniTile(tr("My scans", "Мои сканы"), 1, false, 2, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(6.dp))
        InkText(
            tr("Preview only. Your Home looks like this.", "Только просмотр. Так будет выглядеть главный экран."),
            size = 12, color = c.subtle, modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}
