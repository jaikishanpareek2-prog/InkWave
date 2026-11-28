package com.inkwave.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
