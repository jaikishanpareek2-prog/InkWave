package com.inkwave.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import kotlin.math.PI
import kotlin.math.cos

// Material 3 Expressive shapes for the Settings tiles.
// Real rounded polygons and morphs (Google graphics-shapes, Apache 2.0). The shapes turn and change form slowly.
// One shared clock drives every tile and is only read while drawing, so the screen is not rebuilt each frame.
// The "Moving shapes" switch in Make it yours turns the movement off; the shapes then stay still.

private object ExShapes {
    val cookie9 = RoundedPolygon.star(9, innerRadius = 0.8f, rounding = CornerRounding(0.5f))
    val cookie12 = RoundedPolygon.star(12, innerRadius = 0.8f, rounding = CornerRounding(0.5f))
    val cookie6 = RoundedPolygon.star(6, innerRadius = 0.75f, rounding = CornerRounding(0.5f))
    val cookie7 = RoundedPolygon.star(7, innerRadius = 0.75f, rounding = CornerRounding(0.5f))
    val clover4 = RoundedPolygon.star(4, innerRadius = 0.45f, rounding = CornerRounding(0.5f))
    val sunny = RoundedPolygon.star(8, innerRadius = 0.8f, rounding = CornerRounding(0.15f))
    val burst = RoundedPolygon.star(12, innerRadius = 0.7f, rounding = CornerRounding(0.1f))
    val pentagon = RoundedPolygon(5, rounding = CornerRounding(0.25f))
    val hexagon = RoundedPolygon(6, rounding = CornerRounding(0.25f))

    val tile: List<Morph> by lazy {
        listOf(
            Morph(cookie9, clover4),
            Morph(sunny, cookie12),
            Morph(pentagon, burst),
            Morph(cookie6, hexagon)
        )
    }
    val badge: List<Morph> by lazy {
        listOf(
            Morph(cookie9, sunny),
            Morph(cookie6, cookie12),
            Morph(clover4, cookie9),
            Morph(hexagon, cookie7)
        )
    }
}

private object ConstClock : State<Float> {
    override val value: Float get() = 0.08f
}

val LocalShapeClock = compositionLocalOf<State<Float>> { ConstClock }

@Composable
fun rememberShapeClock(): State<Float> {
    val moving = Ink.cfg.shapesMove && Ink.motion.mode == MotionMode.FULL
    if (!moving) return ConstClock
    val clock = rememberInfiniteTransition(label = "inkShapes")
    return clock.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween<Float>(60000, easing = LinearEasing)),
        label = "inkShapesPhase"
    )
}

@Composable
fun ShapeClockHost(content: @Composable () -> Unit) {
    val clock = rememberShapeClock()
    CompositionLocalProvider(LocalShapeClock provides clock) { content() }
}

private fun pingPong(phase: Float, cycles: Int, offset: Float): Float =
    0.5f - 0.5f * cos(2f * PI.toFloat() * (phase * cycles + offset))

private fun DrawScope.drawMorph(m: Morph, progress: Float, cx: Float, cy: Float, r: Float, degrees: Float, color: Color) {
    val path = m.toPath(progress).asComposePath()
    withTransform({
        translate(cx, cy)
        rotate(degrees, Offset.Zero)
        scale(r, r, Offset.Zero)
    }) {
        drawPath(path, color)
    }
}

// Large soft shape in the lower right corner of a tile. k is the entrance scale (0.55 to 1).
internal fun DrawScope.drawExpressiveTile(variant: Int, color: Color, k: Float, phase: Float) {
    val m = ExShapes.tile[variant % ExShapes.tile.size]
    val dir = if (variant % 2 == 0) 1f else -1f
    drawMorph(
        m, pingPong(phase, 5, variant * 0.23f),
        size.width * 0.86f, size.height * 0.84f, size.height * 0.56f * k,
        360f * phase * dir, color
    )
}

// Shape behind the icon. The icon itself stays upright.
internal fun DrawScope.drawExpressiveBadge(variant: Int, color: Color, phase: Float) {
    val m = ExShapes.badge[variant % ExShapes.badge.size]
    drawMorph(
        m, pingPong(phase, 3, variant * 0.31f),
        size.width / 2f, size.height / 2f, size.minDimension / 2f * 0.98f,
        -360f * phase, color
    )
}
