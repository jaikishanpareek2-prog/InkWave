package com.inkwave.app

import androidx.compose.foundation.horizontalScroll

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

// All Material 3 Expressive helpers in one place: ExWaveBar, ExWaveSpinner, ExTitle, ExToggle, ExSearch, ExFloatingPill,
// ExpToggleGroup, ExpToggleButton and the expEnter entrance. (Merged from ExpressiveUi.kt, ExpKit.kt and ExpMotion.kt.)

// Material 3 Expressive pieces in the InkWave style, shared by the new screens.

// A wavy progress line (replaces the plain round spinner).
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExWaveBar(modifier: Modifier = Modifier) {
    val c = Ink.colors
    androidx.compose.material3.LinearWavyProgressIndicator(modifier = modifier, color = c.primary, trackColor = c.surface3)
}

// Big bold screen title with a round back button and a count pill.
@Composable
fun ExTitle(title: String, count: String?, onBack: () -> Unit) {
    val c = Ink.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ScRound(description = tr("Back", "Назад"), onClick = onBack, size = 48) { InkIcon(IconKind.BACK, c.text, Modifier.size(24.dp)) }
        Spacer(Modifier.width(12.dp))
        InkText(title, Modifier.weight(1f), size = 32, weight = FontWeight.Bold, color = c.text, maxLines = 1)
        if (count != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(c.secondaryContainer)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) { InkText(count, size = 15, weight = FontWeight.Bold, color = c.text) }
        }
    }
}

// Toggle button: the chosen one is a full pill, the others are soft rectangles.
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExToggle(label: String, selected: Boolean, leading: IconKind? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    if (onLong == null) {
        val c = Ink.colors
        val view = androidx.compose.ui.platform.LocalView.current
        val m = Ink.motion
        androidx.compose.material3.ToggleButton(
            checked = selected,
            onCheckedChange = {
                InkHaptics.fire(view, m.haptics, Hap.TICK)
                onClick()
            },
            modifier = Modifier.heightIn(min = 48.dp),
            colors = androidx.compose.material3.ToggleButtonDefaults.toggleButtonColors(
                containerColor = c.surface3,
                contentColor = c.text,
                checkedContainerColor = c.primary,
                checkedContentColor = c.onPrimary
            )
        ) {
            val fg = if (selected) c.onPrimary else c.text
            if (leading != null) {
                InkIcon(leading, fg, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            InkText(label, size = 15, weight = if (selected) FontWeight.Bold else FontWeight.Medium, color = fg, maxLines = 1)
        }
        return
    }
    ExToggleLegacy(label, selected, leading, onLong, onClick)
}

@Composable
private fun ExToggleLegacy(label: String, selected: Boolean, leading: IconKind?, onLong: (() -> Unit)?, onClick: () -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    val bg by animateColorAsState(if (selected) c.primary else c.surface3, m.effects<Color>(), label = "exTogBg")
    val pct by animateFloatAsState(if (selected) 50f else 28f, m.fastSpatial<Float>(), label = "exTogShape")
    val fg = if (selected) c.onPrimary else c.text
    Row(
        Modifier
            .scTap(onLong = onLong, onClick = onClick)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(percent = pct.roundToInt().coerceIn(0, 50)))
            .background(bg)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leading != null) {
            InkIcon(leading, fg, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        InkText(label, size = 15, weight = if (selected) FontWeight.Bold else FontWeight.Medium, color = fg, maxLines = 1)
    }
}

// Search field as a pill.
@Composable
fun ExSearch(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val c = Ink.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = c.text, fontSize = 16.sp, fontFamily = InkFonts.family(Ink.cfg.font)),
        cursorBrush = SolidColor(c.primary),
        modifier = modifier,
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.surface3)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InkIcon(IconKind.SEARCH, c.subtle, Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) InkText(hint, size = 16, color = c.subtle, maxLines = 1)
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .scTap { onChange("") },
                        contentAlignment = Alignment.Center
                    ) { InkIcon(IconKind.CLOSE, c.subtle, Modifier.size(20.dp)) }
                }
            }
        }
    )
}

// Floating pill with the actions for the selected items.
@Composable
fun ExFloatingPill(count: Int, actions: List<Pair<String, () -> Unit>>, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ink.colors
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(c.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(44.dp)
                .scTap(onClick = onClear)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) { InkIcon(IconKind.CLOSE, c.onPrimaryContainer, Modifier.size(22.dp)) }
        InkText(count.toString(), Modifier.padding(horizontal = 10.dp), size = 18, weight = FontWeight.Bold, color = c.onPrimaryContainer, maxLines = 1)
        Row(
            Modifier
                .weight(1f, fill = false)
                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (a in actions) {
                Box(
                    Modifier
                        .height(44.dp)
                        .scTap(onClick = a.second)
                        .clip(RoundedCornerShape(50))
                        .background(c.primary)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) { InkText(a.first, size = 14, weight = FontWeight.Bold, color = c.onPrimary, maxLines = 1) }
                Spacer(Modifier.width(6.dp))
            }
        }
    }
}

// InkWave Material 3 Expressive kit. One set of parts for the whole app, so every screen looks the same.
// Everything follows the theme (light, dark, OLED, any palette, your font and your motion setting).

// A group of toggle buttons. All buttons have the same height. The chosen one melts into a full pill with a rich colour;
// the others are rounded rectangles. No tick marks: the shape, the colour and the bold text show the choice.
@Composable
fun ExpToggleGroup(options: List<String>, selected: Int, columns: Int = 2, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.indices.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i -> ExpToggleButton(options[i], i == selected, Modifier.weight(1f)) { onSelect(i) } }
                for (k in row.size until columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ExpToggleButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    val radius by animateDpAsState(if (selected) 28.dp else 16.dp, m.bouncy<Dp>(), label = "expRadius")
    val bg by animateColorAsState(if (selected) c.primary else c.surface3, m.soft<Color>(220), label = "expBg")
    Box(
        modifier
            .height(56.dp)
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .clip(RoundedCornerShape(radius))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        InkText(
            label,
            size = 15,
            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) c.onPrimary else c.text,
            align = TextAlign.Center,
            maxLines = 1
        )
    }
}

// Material 3 Expressive entrance: the item fades in, rises and grows a little with a soft spring.
// Items that appear when a screen opens arrive one after another (in the order they are drawn).
// Items that appear later, for example while scrolling a long list, do not replay it. Follows the Motion setting.
private class ExpBirth(val start: Long, var count: Int = 0)

private val expBirths = java.util.WeakHashMap<android.view.View, ExpBirth>()

fun Modifier.expEnter(index: Int = -1): Modifier = composed {
    val m = Ink.motion
    val view = androidx.compose.ui.platform.LocalView.current
    val slot = remember {
        val now = android.os.SystemClock.uptimeMillis()
        val born = expBirths.getOrPut(view) { ExpBirth(now) }
        if (now - born.start > 900L) {
            -1
        } else {
            val k = if (index >= 0) index else born.count
            born.count++
            k
        }
    }
    val prog = remember { Animatable(if (m.animated && slot >= 0) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (m.animated && slot >= 0 && prog.value < 1f) {
            delay(minOf(slot, 12) * 45L)
            prog.animateTo(1f, m.spatial())
        }
    }
    this.graphicsLayer {
        val p = prog.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 36.dp.toPx()
        val s = 0.94f + 0.06f * p
        scaleX = s
        scaleY = s
    }
}

// A wavy round progress ring (replaces the plain round spinner).
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExWaveSpinner(modifier: Modifier = Modifier) {
    androidx.compose.material3.LoadingIndicator(modifier = modifier, color = Ink.colors.primary)
}
