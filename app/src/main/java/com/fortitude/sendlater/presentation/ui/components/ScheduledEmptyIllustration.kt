package com.fortitude.sendlater.presentation.ui.components

import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fortitude.sendlater.presentation.ui.theme.AutoTextTheme
import com.fortitude.sendlater.presentation.ui.theme.Dimens
import kotlin.math.PI
import kotlin.math.sin

private const val VIEWBOX_SIZE = 220f
private val ClockSweepEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val PlaneGlideEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Animated Material You illustration for the empty Scheduled Messages state.
 * Respects Android's "Remove animations" system setting by freezing cleanly to a static pose.
 */
@Composable
fun ScheduledEmptyIllustration(
    modifier: Modifier = Modifier,
    animate: Boolean = !isReducedMotionEnabled(),
) {
    val paths = remember { buildIllustrationPaths() }
    val motion = rememberIllustrationMotion(animate = animate)
    val palette = rememberIllustrationPalette()

    Canvas(
        modifier = modifier
            .size(208.dp)
            .clearAndSetSemantics {},
    ) {
        scale(
            scaleX = size.width / VIEWBOX_SIZE,
            scaleY = size.height / VIEWBOX_SIZE,
            pivot = Offset.Zero,
        ) {
            drawScallopAndHalo(paths, motion, palette)
            drawSparkles(paths, motion, palette)
            drawGroundingShadow(motion, palette)
            drawSpeechBubble(paths, motion, palette)
            drawClockBadge(motion, palette)
            drawPaperPlaneAndTrail(paths, motion, palette)
        }
    }
}

@Composable
private fun isReducedMotionEnabled(): Boolean {
    if (LocalInspectionMode.current) return true
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Immutable
private data class EmptyIllustrationPaths(
    val scallopPath: Path,
    val scallopCenter: Offset,
    val sparkle1Path: Path,
    val sparkle1Center: Offset,
    val sparkle2Path: Path,
    val sparkle2Center: Offset,
    val bubblePath: Path,
    val bubbleCenter: Offset,
    val trailPath: Path,
    val planePath: Path,
    val planeCenter: Offset,
)

private fun buildIllustrationPaths(): EmptyIllustrationPaths {
    val scallop = parseSvgPath(
        "M110 22 C125 22, 134 33, 148 37 C162 41, 176 37, 185 48 C194 59, 188 73, 193 87 " +
            "C198 101, 208 110, 204 125 C200 140, 186 146, 179 159 C172 172, 174 187, 161 194 " +
            "C148 201, 135 191, 120 194 C105 197, 96 208, 81 204 C66 200, 62 185, 50 177 " +
            "C38 169, 23 171, 17 157 C11 143, 22 131, 21 116 C20 101, 10 91, 15 76 " +
            "C20 61, 35 58, 44 47 C53 36, 54 22, 69 18 C84 14, 95 22, 110 22 Z",
    )
    val sparkle1 = parseSvgPath("M44 58 L47 67 L56 70 L47 73 L44 82 L41 73 L32 70 L41 67 Z")
    val sparkle2 = parseSvgPath("M174 148 L176.5 155 L183.5 157.5 L176.5 160 L174 167 L171.5 160 L164.5 157.5 L171.5 155 Z")
    val bubble = parseSvgPath(
        "M54 88 C54 73.64, 65.64 62, 80 62 H136 C150.36 62, 162 73.64, 162 88 V124 " +
            "C162 138.36, 150.36 150, 136 150 H84 L62 164 C58.6 166.1, 54.2 163.5, 54.5 159.5 " +
            "L56 144.5 C54.7 139.2, 54 132.7, 54 124 V88 Z",
    )
    val trail = parseSvgPath("M22 162 Q 32 152, 42 142")
    val plane = parseSvgPath("M34 134 L58 124 L49 148 L43 139 Z")

    return EmptyIllustrationPaths(
        scallopPath = scallop,
        scallopCenter = scallop.getBounds().center,
        sparkle1Path = sparkle1,
        sparkle1Center = Offset(44f, 70f),
        sparkle2Path = sparkle2,
        sparkle2Center = Offset(174f, 157.5f),
        bubblePath = bubble,
        bubbleCenter = bubble.getBounds().center,
        trailPath = trail,
        planePath = plane,
        planeCenter = plane.getBounds().center,
    )
}

private fun parseSvgPath(data: String): Path = PathParser().parsePathString(data).toPath()

@Immutable
private data class IllustrationPalette(
    val scallopColor: Color,
    val haloColor: Color,
    val sparklePrimary: Color,
    val sparkleSecondary: Color,
    val shadowColor: Color,
    val bubbleFill: Color,
    val bubbleStroke: Color,
    val accentBarColor: Color,
    val dot1Color: Color,
    val dot2Color: Color,
    val dot3Fill: Color,
    val dot3Stroke: Color,
    val clockFill: Color,
    val clockStroke: Color,
    val clockHandColor: Color,
    val planeFill: Color,
    val planeStroke: Color,
    val trailColor: Color,
)

@Composable
private fun rememberIllustrationPalette(): IllustrationPalette {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    return IllustrationPalette(
        scallopColor = scheme.surfaceContainerHigh,
        haloColor = scheme.secondaryContainer,
        sparklePrimary = scheme.primary,
        sparkleSecondary = scheme.secondary,
        shadowColor = scheme.outlineVariant,
        bubbleFill = if (isDark) scheme.surfaceContainer else scheme.surfaceContainerLowest,
        bubbleStroke = scheme.primary,
        accentBarColor = scheme.secondaryContainer,
        dot1Color = scheme.primary,
        dot2Color = scheme.secondary,
        dot3Fill = scheme.primaryContainer,
        dot3Stroke = scheme.primary,
        clockFill = scheme.primaryContainer,
        clockStroke = scheme.primary,
        clockHandColor = scheme.onPrimaryContainer,
        planeFill = scheme.primaryContainer,
        planeStroke = scheme.primary,
        trailColor = scheme.primary,
    )
}

@Immutable
private data class IllustrationMotion(
    val backdropRotation: Float,
    val backdropScale: Float,
    val sparkle1T: Float,
    val sparkle2T: Float,
    val bubbleT: Float,
    val dot1T: Float,
    val dot2T: Float,
    val dot3T: Float,
    val badgeT: Float,
    val clockAngle: Float,
    val planeTx: Float,
    val planeTy: Float,
    val planeRot: Float,
    val planeScale: Float,
    val planeAlpha: Float,
    val trailPhase: Float,
    val trailAlpha: Float,
)

@Composable
private fun rememberIllustrationMotion(animate: Boolean): IllustrationMotion {
    if (!animate) {
        return IllustrationMotion(
            backdropRotation = 0f,
            backdropScale = 1f,
            sparkle1T = 0.65f,
            sparkle2T = 0.45f,
            bubbleT = 0f,
            dot1T = 0.5f,
            dot2T = 0.5f,
            dot3T = 0.5f,
            badgeT = 0f,
            clockAngle = 0f,
            planeTx = 6f,
            planeTy = -6f,
            planeRot = -2f,
            planeScale = 1f,
            planeAlpha = 1f,
            trailPhase = 12f,
            trailAlpha = 0.65f,
        )
    }

    val infinite = rememberInfiniteTransition(label = "scheduled_empty_illustration")

    val backdropP by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "backdrop",
    )

    val sparkle1T by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sparkle_1",
    )

    val sparkle2T by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset(950),
        ),
        label = "sparkle_2",
    )

    val bubbleT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_300, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bubble",
    )

    val dotSpec1 = rememberDotAnimSpec(offsetMillis = 0)
    val dotSpec2 = rememberDotAnimSpec(offsetMillis = 180)
    val dotSpec3 = rememberDotAnimSpec(offsetMillis = 360)

    val dot1T by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = dotSpec1,
        label = "dot_1",
    )
    val dot2T by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = dotSpec2,
        label = "dot_2",
    )
    val dot3T by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = dotSpec3,
        label = "dot_3",
    )

    val badgeT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_550, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "clock_badge",
    )

    val clockAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3_600
                0f at 0 using ClockSweepEasing
                90f at 720
                90f at 900 using ClockSweepEasing
                180f at 1_620
                180f at 1_800 using ClockSweepEasing
                270f at 2_520
                270f at 2_700 using ClockSweepEasing
                360f at 3_420
                360f at 3_600
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "clock_sweep",
    )

    val planeP by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "plane_glide",
    )

    val planeTx: Float
    val planeTy: Float
    val planeRot: Float
    val planeScale: Float
    val trailPhase: Float
    if (planeP <= 0.75f) {
        val u = PlaneGlideEasing.transform(planeP / 0.75f)
        planeTx = lerp(-4f, 16f, u)
        planeTy = lerp(4f, -16f, u)
        planeRot = lerp(4f, -6f, u)
        planeScale = lerp(0.9f, 1.08f, u)
        trailPhase = lerp(36f, 0f, u)
    } else {
        val u = PlaneGlideEasing.transform((planeP - 0.75f) / 0.25f)
        planeTx = lerp(16f, 24f, u)
        planeTy = lerp(-16f, -24f, u)
        planeRot = lerp(-6f, -10f, u)
        planeScale = lerp(1.08f, 0.95f, u)
        trailPhase = lerp(0f, -12f, u)
    }

    val planeAlpha = when {
        planeP < 0.20f -> planeP / 0.20f
        planeP <= 0.75f -> 1f
        else -> 1f - (planeP - 0.75f) / 0.25f
    }
    val trailAlpha = when {
        planeP < 0.25f -> 0.7f * (planeP / 0.25f)
        planeP <= 0.75f -> 0.7f
        else -> 0.7f * (1f - (planeP - 0.75f) / 0.25f)
    }

    return IllustrationMotion(
        backdropRotation = backdropP * 360f,
        backdropScale = 0.97f + 0.07f * sin(backdropP * PI).toFloat(),
        sparkle1T = sparkle1T,
        sparkle2T = sparkle2T,
        bubbleT = bubbleT,
        dot1T = dot1T,
        dot2T = dot2T,
        dot3T = dot3T,
        badgeT = badgeT,
        clockAngle = clockAngle,
        planeTx = planeTx,
        planeTy = planeTy,
        planeRot = planeRot,
        planeScale = planeScale,
        planeAlpha = planeAlpha,
        trailPhase = trailPhase,
        trailAlpha = trailAlpha,
    )
}

@Composable
private fun rememberDotAnimSpec(offsetMillis: Int) = remember(offsetMillis) {
    infiniteRepeatable<Float>(
        animation = keyframes {
            durationMillis = 1_350
            0f at 0 using EaseInOut
            1f at 378 using EaseInOut
            0f at 742
            0f at 1_350
        },
        repeatMode = RepeatMode.Restart,
        initialStartOffset = StartOffset(offsetMillis),
    )
}

private fun DrawScope.drawScallopAndHalo(
    paths: EmptyIllustrationPaths,
    motion: IllustrationMotion,
    palette: IllustrationPalette,
) {
    withTransform({
        rotate(degrees = motion.backdropRotation, pivot = paths.scallopCenter)
        scale(
            scaleX = motion.backdropScale,
            scaleY = motion.backdropScale,
            pivot = paths.scallopCenter,
        )
    }) {
        drawPath(path = paths.scallopPath, color = palette.scallopColor)
    }
    drawCircle(
        color = palette.haloColor.copy(alpha = 0.7f),
        radius = 64f,
        center = Offset(110f, 112f),
    )
}

private fun DrawScope.drawSparkles(
    paths: EmptyIllustrationPaths,
    motion: IllustrationMotion,
    palette: IllustrationPalette,
) {
    drawSingleSparkle(
        path = paths.sparkle1Path,
        center = paths.sparkle1Center,
        t = motion.sparkle1T,
        color = palette.sparklePrimary,
        baseAlpha = 0.75f,
    )
    drawSingleSparkle(
        path = paths.sparkle2Path,
        center = paths.sparkle2Center,
        t = motion.sparkle2T,
        color = palette.sparkleSecondary,
        baseAlpha = 0.65f,
    )
}

private fun DrawScope.drawSingleSparkle(
    path: Path,
    center: Offset,
    t: Float,
    color: Color,
    baseAlpha: Float,
) {
    val s = lerp(0.55f, 1.25f, t)
    val rot = lerp(0f, 22f, t)
    val alpha = lerp(0.35f, 1f, t) * baseAlpha
    withTransform({
        rotate(degrees = rot, pivot = center)
        scale(scaleX = s, scaleY = s, pivot = center)
    }) {
        drawPath(path = path, color = color.copy(alpha = alpha))
    }
}

private fun DrawScope.drawGroundingShadow(
    motion: IllustrationMotion,
    palette: IllustrationPalette,
) {
    val sx = lerp(1f, 0.82f, motion.bubbleT)
    val sy = lerp(1f, 0.85f, motion.bubbleT)
    val alpha = lerp(0.45f, 0.25f, motion.bubbleT)
    val center = Offset(108f, 172f)
    scale(scaleX = sx, scaleY = sy, pivot = center) {
        drawOval(
            color = palette.shadowColor.copy(alpha = alpha),
            topLeft = Offset(108f - 44f, 172f - 7f),
            size = Size(88f, 14f),
        )
    }
}

private fun DrawScope.drawSpeechBubble(
    paths: EmptyIllustrationPaths,
    motion: IllustrationMotion,
    palette: IllustrationPalette,
) {
    val ty = lerp(0f, -12f, motion.bubbleT)
    val rot = lerp(0f, -1.5f, motion.bubbleT)
    withTransform({
        translate(top = ty)
        rotate(degrees = rot, pivot = paths.bubbleCenter)
    }) {
        drawPath(path = paths.bubblePath, color = palette.bubbleFill)
        drawPath(
            path = paths.bubblePath,
            color = palette.bubbleStroke,
            style = Stroke(width = 3f, join = StrokeJoin.Round),
        )
        drawRoundRect(
            color = palette.accentBarColor,
            topLeft = Offset(70f, 82f),
            size = Size(46f, 8f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        drawTypingDot(cx = 82f, t = motion.dot1T, fill = palette.dot1Color)
        drawTypingDot(cx = 104f, t = motion.dot2T, fill = palette.dot2Color)
        drawTypingDot(cx = 126f, t = motion.dot3T, fill = palette.dot3Fill, stroke = palette.dot3Stroke)
    }
}

private fun DrawScope.drawTypingDot(
    cx: Float,
    t: Float,
    fill: Color,
    stroke: Color? = null,
) {
    val cy = 114f
    val dy = lerp(0f, -6f, t)
    val s = lerp(1f, 1.25f, t)
    val alpha = lerp(0.5f, 1f, t)
    val center = Offset(cx, cy)
    withTransform({
        translate(top = dy)
        scale(scaleX = s, scaleY = s, pivot = center)
    }) {
        drawCircle(color = fill.copy(alpha = alpha), radius = 6f, center = center)
        if (stroke != null) {
            drawCircle(
                color = stroke.copy(alpha = alpha),
                radius = 6f,
                center = center,
                style = Stroke(width = 2f),
            )
        }
    }
}

private fun DrawScope.drawClockBadge(
    motion: IllustrationMotion,
    palette: IllustrationPalette,
) {
    val badgeCenter = Offset(154f, 68f)
    val tx = lerp(0f, 4f, motion.badgeT)
    val ty = lerp(0f, -9f, motion.badgeT)
    val rot = lerp(0f, 6f, motion.badgeT)
    withTransform({
        translate(left = tx, top = ty)
        rotate(degrees = rot, pivot = badgeCenter)
    }) {
        drawCircle(color = palette.clockFill, radius = 26f, center = badgeCenter)
        drawCircle(
            color = palette.clockStroke,
            radius = 26f,
            center = badgeCenter,
            style = Stroke(width = 3f),
        )
        drawLine(
            color = palette.clockHandColor,
            start = badgeCenter,
            end = Offset(154f, 54f),
            strokeWidth = 3f,
            cap = StrokeCap.Round,
        )
        rotate(degrees = motion.clockAngle, pivot = badgeCenter) {
            drawLine(
                color = palette.clockHandColor,
                start = badgeCenter,
                end = Offset(165f, 68f),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(color = palette.clockHandColor, radius = 3f, center = badgeCenter)
    }
}

private fun DrawScope.drawPaperPlaneAndTrail(
    paths: EmptyIllustrationPaths,
    motion: IllustrationMotion,
    palette: IllustrationPalette,
) {
    if (motion.trailAlpha > 0f) {
        drawPath(
            path = paths.trailPath,
            color = palette.trailColor.copy(alpha = motion.trailAlpha),
            style = Stroke(
                width = 2f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(
                    intervals = floatArrayOf(4f, 5f),
                    phase = -motion.trailPhase,
                ),
            ),
        )
    }
    if (motion.planeAlpha > 0f) {
        withTransform({
            translate(left = motion.planeTx, top = motion.planeTy)
            rotate(degrees = motion.planeRot, pivot = paths.planeCenter)
            scale(
                scaleX = motion.planeScale,
                scaleY = motion.planeScale,
                pivot = paths.planeCenter,
            )
        }) {
            drawPath(
                path = paths.planePath,
                color = palette.planeFill.copy(alpha = motion.planeAlpha),
            )
            drawPath(
                path = paths.planePath,
                color = palette.planeStroke.copy(alpha = motion.planeAlpha),
                style = Stroke(width = 2.2f, join = StrokeJoin.Round),
            )
        }
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ScheduledEmptyIllustrationPreview() {
    AutoTextTheme(dynamicColor = false) {
        Surface {
            ScheduledEmptyIllustration(
                modifier = Modifier.padding(Dimens.SpaceLg),
                animate = false,
            )
        }
    }
}
