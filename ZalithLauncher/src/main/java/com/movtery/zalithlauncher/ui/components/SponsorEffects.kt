/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.sponsor.SponsorPlanEffect
import com.movtery.zalithlauncher.ui.theme.festivals.FramePacer
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt

private const val NANOS_PER_SECOND = 1_000_000_000f
private const val TAU = (PI * 2.0).toFloat()

private val LAPIS_FLOW = Color(0xFFADEBFF)
private val HAT_FLOW = Color(0xFFFFD18A)
private val TOKEN_FLOW = Color(0xFFFFEDB0)

class SponsorEffectClock internal constructor(
    internal val elapsedNanos: State<Long>
)

@Composable
fun rememberSponsorEffectClock(): SponsorEffectClock {
    val elapsedNanos = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val framePacer = FramePacer()
        var firstFrameNanos = Long.MIN_VALUE
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (firstFrameNanos == Long.MIN_VALUE) firstFrameNanos = frameNanos
                if (framePacer.onVsync(frameNanos) != null) {
                    elapsedNanos.longValue = frameNanos - firstFrameNanos
                }
            }
        }
    }
    return remember { SponsorEffectClock(elapsedNanos) }
}

private data class SponsorEffectPalette(
    val baseStart: Color,
    val baseEnd: Color,
    val flowPrimary: Color,
    val particle: Color
)

@Composable
private fun sponsorEffectPalette(effect: SponsorPlanEffect): SponsorEffectPalette {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (effect) {
        SponsorPlanEffect.LAPIS -> SponsorEffectPalette(
            baseStart = if (isDark) Color(0xFF304C85) else Color(0xFF466EB8),
            baseEnd = if (isDark) Color(0xFF152B52) else Color(0xFF263F76),
            flowPrimary = LAPIS_FLOW,
            particle = LAPIS_FLOW
        )
        SponsorPlanEffect.RED_CAT_HAT -> SponsorEffectPalette(
            baseStart = if (isDark) Color(0xFF87343E) else Color(0xFFA83E45),
            baseEnd = if (isDark) Color(0xFF481E32) else Color(0xFF702A39),
            flowPrimary = HAT_FLOW,
            particle = Color(0xFFFFF9EA)
        )
        SponsorPlanEffect.GOLDEN_TOKEN -> SponsorEffectPalette(
            baseStart = if (isDark) Color(0xFF725A40) else Color(0xFFC7A567),
            baseEnd = if (isDark) Color(0xFF3F3540) else Color(0xFF917344),
            flowPrimary = TOKEN_FLOW,
            particle = Color(0xFFFFFDF4)
        )
        SponsorPlanEffect.EMERALD -> SponsorEffectPalette(
            baseStart = if (isDark) Color(0xFF26775C) else Color(0xFF379B73),
            baseEnd = if (isDark) Color(0xFF123E37) else Color(0xFF175B45),
            flowPrimary = Color(0xFFB4F4D4),
            particle = Color(0xFFFFFDF4)
        )
    }
}

private fun contrastRatio(first: Color, second: Color): Float {
    val firstLuminance = first.luminance()
    val secondLuminance = second.luminance()
    return (maxOf(firstLuminance, secondLuminance) + 0.05f) /
        (minOf(firstLuminance, secondLuminance) + 0.05f)
}

private const val CONTENT_WHITE_MIX = 0.7f

private fun contentColorFor(baseStart: Color, baseEnd: Color): Color {
    val brightestColor = if (baseStart.luminance() >= baseEnd.luminance()) baseStart else baseEnd
    val darkestColor = if (baseStart.luminance() >= baseEnd.luminance()) baseEnd else baseStart
    val target = if (brightestColor.luminance() < 0.5f) Color.White else Color.Black
    val dominant = if (target == Color.White) brightestColor else darkestColor
    var result = dominant
    var weight = 0f
    while (weight < 1f && contrastRatio(result, brightestColor) < 3f) {
        weight = (weight + 0.1f).coerceAtMost(1f)
        result = lerp(dominant, target, weight)
    }
    return if (target == Color.White) lerp(result, Color.White, CONTENT_WHITE_MIX) else result
}

class SponsorTextEnv(
    val contentColor: Color,
    val outsideColor: Color,
    val cardPath: Path?,
    val outsidePath: Path?,
    val boxCoordinates: State<LayoutCoordinates?>
)

private val LocalSponsorTextEnv = compositionLocalOf { null as SponsorTextEnv? }

@Composable
fun SponsorText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    alpha: Float = 1f
) {
    val env = LocalSponsorTextEnv.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    androidx.compose.material3.Text(
        text = text,
        style = style,
        color = Color.Transparent,
        onTextLayout = { layout = it },
        modifier = modifier
            .onGloballyPositioned { coordinates = it }
            .drawBehind {
                val result = layout ?: return@drawBehind
                val box = env?.boxCoordinates?.value
                val self = coordinates
                if (env == null || box == null || self == null || env.cardPath == null || env.outsidePath == null) {
                    drawText(result, color = env?.contentColor ?: Color.Black, alpha = alpha)
                    return@drawBehind
                }
                val offset = box.localPositionOf(self, Offset.Zero)
                withTransform({
                    translate(-offset.x, -offset.y)
                    clipPath(env.cardPath)
                }) {
                    drawText(result, color = env.contentColor, alpha = alpha, topLeft = offset)
                }
                withTransform({
                    translate(-offset.x, -offset.y)
                    clipPath(env.outsidePath)
                }) {
                    drawText(result, color = env.outsideColor, alpha = alpha, topLeft = offset)
                }
            }
    )
}

@Composable
fun SponsorText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    alpha: Float = 1f
) {
    SponsorText(AnnotatedString(text), modifier, style, alpha)
}

@Composable
fun SponsorEffectBox(
    effect: SponsorPlanEffect,
    clock: SponsorEffectClock,
    seed: Int,
    outsideColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = sponsorEffectPalette(effect)
    val contentColor = remember(palette) {
        contentColorFor(palette.baseStart, palette.baseEnd)
    }
    val localDensity = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val boxCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val textEnv = remember(effect, seed, boxSize, outsideColor, contentColor, localDensity) {
        if (boxSize.width == 0 || boxSize.height == 0) {
            SponsorTextEnv(contentColor, outsideColor, null, null, boxCoordinates)
        } else {
            with(localDensity) {
                val cardPath = Path().apply {
                    addRoundRect(RoundRect(0f, 0f, boxSize.width.toFloat(), boxSize.height.toFloat(), 18.dp.toPx(), 18.dp.toPx()))
                }
                val rectPath = Path().apply {
                    addRect(Rect(0f, 0f, boxSize.width.toFloat(), boxSize.height.toFloat()))
                }
                val outsidePath = Path().apply {
                    op(rectPath, cardPath, PathOperation.Difference)
                }
                SponsorTextEnv(contentColor, outsideColor, cardPath, outsidePath, boxCoordinates)
            }
        }
    }

    CompositionLocalProvider(LocalSponsorTextEnv provides textEnv) {
        Box(
            modifier = modifier
                .onGloballyPositioned { boxCoordinates.value = it }
                .onSizeChanged { boxSize = it }
                .drawWithCache {
                    val width = size.width
                    val height = size.height
                    val clipPath = Path().apply {
                        addRoundRect(RoundRect(0f, 0f, width, height, 18.dp.toPx(), 18.dp.toPx()))
                    }
                    val backgroundBrush = Brush.linearGradient(
                        colors = listOf(palette.baseStart, palette.baseEnd),
                        start = Offset.Zero,
                        end = Offset(width, height * 0.7f)
                    )

                    onDrawBehind {
                        clipPath(clipPath) {
                            drawRect(brush = backgroundBrush)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}
