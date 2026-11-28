package com.inkwave.app

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// Material 3 Expressive entrance: the item fades in, rises and grows a little with a soft spring.
// index = its place in the list, so items arrive one after another. Follows the Motion setting (Full, Reduced, Off).
fun Modifier.expEnter(index: Int = 0): Modifier = composed {
    val m = Ink.motion
    val prog = remember { Animatable(if (m.animated) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (m.animated && prog.value < 1f) {
            delay(minOf(index, 12) * 45L)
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
