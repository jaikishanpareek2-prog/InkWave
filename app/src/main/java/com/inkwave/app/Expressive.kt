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
import kotlin.math.min
import kotlin.math.sin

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
    // smart: weaker phones turn the shapes a bit lighter, strong phones stay full
    val lite = InkDevice.weak(androidx.compose.ui.platform.LocalContext.current) && Ink.cfg.perf != PerfMode.QUALITY
    if (lite) {
        val st = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0f) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            val t0 = System.nanoTime()
            while (true) {
                val el = (System.nanoTime() - t0) / 14_000_000_000.0
                st.value = (el - Math.floor(el)).toFloat()
                kotlinx.coroutines.delay(40)
            }
        }
        return st
    }
    val clock = rememberInfiniteTransition(label = "inkShapes")
    return clock.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween<Float>(14000, easing = LinearEasing)),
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

// ---------- Crisp tile shapes: one clean Material shape per tile, cached once, no slime ----------

private class Crisp(val poly: RoundedPolygon, val swing: Boolean, val scale: Float) {
    val path by lazy { Morph(poly, poly).toPath(0f).asComposePath() }
}

private object ExCrisp {
    val arch = RoundedPolygon(
        floatArrayOf(-0.6f, -0.8f, 0.6f, -0.8f, 0.6f, 0.8f, -0.6f, 0.8f),
        perVertexRounding = listOf(CornerRounding(0.6f), CornerRounding(0.6f), CornerRounding(0.12f), CornerRounding(0.12f))
    )
    // Round cookie shapes for the small icon badges, so every badge looks full and friendly.
    val badgeList: List<Crisp> by lazy {
        listOf(
            Crisp(ExShapes.cookie9, false, 1f),
            Crisp(ExShapes.sunny, false, 1f),
            Crisp(ExShapes.cookie12, false, 1f),
            Crisp(ExShapes.cookie7, false, 1f),
            Crisp(ExShapes.cookie6, false, 1f),
            Crisp(ExShapes.burst, false, 1f),
            Crisp(ExShapes.pentagon, false, 1f),
            Crisp(ExShapes.hexagon, false, 1f),
            Crisp(RoundedPolygon.star(10, innerRadius = 0.85f, rounding = CornerRounding(0.4f)), false, 1f),
            Crisp(RoundedPolygon.star(5, innerRadius = 0.8f, rounding = CornerRounding(0.6f)), false, 1f),
            Crisp(RoundedPolygon.star(14, innerRadius = 0.82f, rounding = CornerRounding(0.4f)), false, 1f)
        )
    }
    val list: List<Crisp> by lazy {
        listOf(
            Crisp(RoundedPolygon.star(8, innerRadius = 0.6f, rounding = CornerRounding(0.45f)), false, 1f),
            Crisp(ExShapes.sunny, false, 1f),
            Crisp(ExShapes.clover4, false, 1f),
            Crisp(arch, true, 1.2f),
            Crisp(RoundedPolygon.star(5, innerRadius = 0.78f, rounding = CornerRounding(0.65f)), true, 1f),
            Crisp(RoundedPolygon.star(12, innerRadius = 0.75f, rounding = CornerRounding(0.28f)), false, 1f),
            Crisp(ExShapes.cookie9, false, 1f),
            Crisp(RoundedPolygon(6, rounding = CornerRounding(0.12f)), true, 1f),
            Crisp(ExShapes.cookie7, false, 1f),
            Crisp(ExShapes.burst, false, 1f),
            Crisp(ExShapes.pentagon, true, 1f),
            Crisp(ExShapes.cookie12, false, 1f)
        )
    }
}

private fun DrawScope.drawCrisp(cr: Crisp, cx: Float, cy: Float, r: Float, degrees: Float, color: Color) {
    withTransform({
        translate(cx, cy)
        rotate(degrees, Offset.Zero)
        scale(r * cr.scale, r * cr.scale, Offset.Zero)
    }) {
        drawPath(cr.path, color)
    }
}

// Shape in the lower right corner of a tile, cropped by the tile edge. k is the entrance scale (0.55 to 1).
// Round shapes turn slowly, the arch, puffy and gem sway gently. Both stop when Moving shapes is off.
internal fun DrawScope.drawCrispTile(variant: Int, color: Color, k: Float, phase: Float) {
    val cr = ExCrisp.list[variant % ExCrisp.list.size]
    val deg = if (cr.swing) 12f * sin(2f * PI.toFloat() * phase * 5f) else 360f * phase * (if (variant % 2 == 0) 1f else -1f)
    drawCrisp(cr, size.width * 0.9f, size.height * 0.88f, min(size.width, size.height) * 0.46f * k * (1f + 0.05f * sin(2f * PI.toFloat() * phase * 7f)), deg, color)
}

// The same shape, small and upright, behind the icon.
internal fun DrawScope.drawCrispBadge(variant: Int, color: Color) {
    val cr = ExCrisp.badgeList[variant % ExCrisp.badgeList.size]
    drawCrisp(cr, size.width / 2f, size.height / 2f, size.minDimension / 2f * 0.98f, 0f, color)
}
