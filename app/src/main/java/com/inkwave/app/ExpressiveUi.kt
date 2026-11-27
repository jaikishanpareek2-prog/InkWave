package com.inkwave.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

// Material 3 Expressive pieces in the InkWave style, shared by the new screens.

// A wavy progress line (replaces the plain round spinner).
@Composable
fun ExWaveBar(modifier: Modifier = Modifier) {
    val c = Ink.colors
    val t = rememberInfiniteTransition(label = "exwave")
    val ph by t.animateFloat(0f, (2.0 * PI).toFloat(), infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "exph")
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val amp = h * 0.28f
        val mid = h / 2f
        val p = Path()
        p.moveTo(0f, mid + amp * sin(ph))
        var x = 0f
        while (x <= w) {
            p.lineTo(x, mid + amp * sin(x / w * 4f * PI.toFloat() + ph))
            x += 3f
        }
        drawPath(p, c.primary, style = Stroke(width = h * 0.22f, cap = StrokeCap.Round))
    }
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
        ScRound(onClick = onBack, size = 48) { InkIcon(IconKind.BACK, c.text, Modifier.size(24.dp)) }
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
@Composable
fun ExToggle(label: String, selected: Boolean, leading: IconKind? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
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
                    ) { InkText("✕", size = 16, color = c.subtle) }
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
        ) { InkText("✕", size = 18, weight = FontWeight.Bold, color = c.onPrimaryContainer) }
        InkText(count.toString(), Modifier.padding(horizontal = 10.dp), size = 18, weight = FontWeight.Bold, color = c.onPrimaryContainer, maxLines = 1)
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
