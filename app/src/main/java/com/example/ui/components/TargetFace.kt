package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.ArrowPoint
import com.example.data.Competition
import com.example.data.scoreAtTarget
import com.example.ui.theme.LocalTargetPalette
import com.example.ui.theme.TargetPalette
import com.example.ui.theme.TargetXStroke
import kotlin.math.min

private data class StickPointerState(
    val fingerX: Float,
    val fingerY: Float,
    val tipX: Float,
    val tipY: Float,
    val score: String
)

/**
 * Interactive World Archery recurve target face using exact target coordinate space (-110..110, face radius = 100).
 * Pressing and dragging shows a stick pointer above your finger for touch input; lifting places the arrow.
 */
@Composable
fun InteractiveTargetFace(
    competition: Competition,
    archerIndex: Int,
    activeEnd: Int,
    onPlaceArrow: (scoreKey: String, point: ArrowPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTargetPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val touchOffsetPx = with(density) { 64.dp.toPx() }
    val ringStrokeColor = palette.missStroke

    var pointer by remember { mutableStateOf<StickPointerState?>(null) }
    var lastHapticScore by remember { mutableStateOf<String?>(null) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .aspectRatio(1f)
            .semantics {
                contentDescription = "Interactive archery target face. Press and drag to aim, lift to place arrow."
            }
            .pointerInput(competition.id, archerIndex, activeEnd) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val side = min(size.width, size.height).toFloat()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val scale = 220f / side
                    val isTouch = down.type == PointerType.Touch

                    fun computePointer(pos: Offset): StickPointerState {
                        val fx = ((pos.x - cx) * scale).coerceIn(-110f, 110f)
                        val fy = ((pos.y - cy) * scale).coerceIn(-110f, 110f)
                        val offsetUnits = if (isTouch) touchOffsetPx * scale else 0f
                        val tx = fx.coerceIn(-110f, 110f)
                        val ty = (fy - offsetUnits).coerceIn(-110f, 110f)
                        return StickPointerState(fx, fy, tx, ty, scoreAtTarget(tx, ty))
                    }

                    var currentPtr = computePointer(down.position)
                    pointer = currentPtr
                    lastHapticScore = currentPtr.score

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            val placed = computePointer(change.position)
                            pointer = null
                            lastHapticScore = null
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlaceArrow(
                                placed.score,
                                ArrowPoint(
                                    x = placed.tipX.toDouble(),
                                    y = placed.tipY.toDouble(),
                                    k = placed.score
                                )
                            )
                            break
                        }
                        change.consume()
                        currentPtr = computePointer(change.position)
                        if (currentPtr.score != lastHapticScore) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHapticScore = currentPtr.score
                        }
                        pointer = currentPtr
                    }
                    pointer = null
                }
            }
    ) {
        drawTargetRings(palette, ringStrokeColor)

        // Arrow markers for all ends of the active archer
        for (e in 0 until competition.ends) {
            val isCurrentEnd = e == activeEnd
            val alpha = if (isCurrentEnd) 1f else 0.38f
            val rUnits = if (isCurrentEnd) 3.8f else 2.7f
            competition.endPoints(archerIndex, e).forEach { p ->
                drawArrowMarker(p.x.toFloat(), p.y.toFloat(), rUnits, alpha)
            }
        }

        // Stick pointer crosshair + top-left ring score badge while dragging
        pointer?.let { ptr ->
            val side = min(size.width, size.height)
            val unit = side / 220f
            val center = Offset(size.width / 2f, size.height / 2f)
            val finger = Offset(center.x + ptr.fingerX * unit, center.y + ptr.fingerY * unit)
            val tip = Offset(center.x + ptr.tipX * unit, center.y + ptr.tipY * unit)

            // Shaft
            drawLine(Color.Black, finger, tip, strokeWidth = 2.8f * unit, cap = StrokeCap.Round)
            drawLine(Color.White, finger, tip, strokeWidth = 1.3f * unit, cap = StrokeCap.Round)

            // Crosshair
            val arm = 7.5f * unit
            drawLine(Color.Black, Offset(tip.x - arm, tip.y), Offset(tip.x + arm, tip.y), strokeWidth = 2.8f * unit, cap = StrokeCap.Round)
            drawLine(Color.Black, Offset(tip.x, tip.y - arm), Offset(tip.x, tip.y + arm), strokeWidth = 2.8f * unit, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(tip.x - arm, tip.y), Offset(tip.x + arm, tip.y), strokeWidth = 1.3f * unit, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(tip.x, tip.y - arm), Offset(tip.x, tip.y + arm), strokeWidth = 1.3f * unit, cap = StrokeCap.Round)

            // Ring score readout badge in top-left corner of target viewport
            val labelText = ptr.score
            val textPaintStroke = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 19f * unit
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 4f * unit
                color = android.graphics.Color.BLACK
            }
            val textPaintFill = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 19f * unit
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                style = android.graphics.Paint.Style.FILL
                color = android.graphics.Color.WHITE
            }
            val tx = center.x - 104f * unit
            val ty = center.y - 88f * unit
            drawContext.canvas.nativeCanvas.drawText(labelText, tx, ty, textPaintStroke)
            drawContext.canvas.nativeCanvas.drawText(labelText, tx, ty, textPaintFill)
        }
    }
}

/**
 * Compact read-only target thumbnail for displaying an archer's arrow grouping on the Results screen.
 */
@Composable
fun GroupTargetThumbnail(
    competition: Competition,
    archerIndex: Int,
    archerName: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTargetPalette.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics {
                contentDescription = "Arrow grouping target for $archerName"
            }
    ) {
        drawTargetRings(palette, palette.missStroke)
        for (e in 0 until competition.ends) {
            competition.endPoints(archerIndex, e).forEach { p ->
                drawArrowMarker(p.x.toFloat(), p.y.toFloat(), 3.0f, 1f)
            }
        }
    }
}

/**
 * Decorative crisp World Archery target badge used on the Sign-In welcome screen.
 */
@Composable
fun WelcomeTargetGraphic(modifier: Modifier = Modifier) {
    val palette = LocalTargetPalette.current
    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = "Recurve archery target illustration" }
    ) {
        drawTargetRings(palette, palette.missStroke)
        // Subtle 3-arrow tight group near the gold X ring
        drawArrowMarker(-3.5f, 4.2f, 4.2f, 1f)
        drawArrowMarker(6.5f, -5.0f, 4.2f, 1f)
        drawArrowMarker(1.5f, 1.2f, 4.2f, 1f)
    }
}

private fun DrawScope.drawTargetRings(palette: TargetPalette, strokeColor: Color) {
    val side = min(size.width, size.height)
    val unit = side / 220f
    val center = Offset(size.width / 2f, size.height / 2f)

    val rings = listOf(
        100f to palette.white,
        90f to palette.white,
        80f to palette.black,
        70f to palette.black,
        60f to palette.blue,
        50f to palette.blue,
        40f to palette.red,
        30f to palette.red,
        20f to palette.gold,
        10f to palette.gold
    )

    rings.forEach { (r, fill) ->
        drawCircle(color = fill, radius = r * unit, center = center)
        drawCircle(
            color = strokeColor.copy(alpha = 0.65f),
            radius = r * unit,
            center = center,
            style = Stroke(width = 0.6f * unit)
        )
    }

    // Inner X ring
    drawCircle(
        color = TargetXStroke,
        radius = 5f * unit,
        center = center,
        style = Stroke(width = 0.7f * unit)
    )
}

private fun DrawScope.drawArrowMarker(x: Float, y: Float, rUnits: Float, alpha: Float) {
    val side = min(size.width, size.height)
    val unit = side / 220f
    val center = Offset(size.width / 2f, size.height / 2f)
    val pos = Offset(center.x + x * unit, center.y + y * unit)

    drawCircle(
        color = Color(0xFF111111).copy(alpha = alpha),
        radius = rUnits * unit,
        center = pos
    )
    drawCircle(
        color = Color.White.copy(alpha = alpha),
        radius = rUnits * unit,
        center = pos,
        style = Stroke(width = 1.2f * unit)
    )
}
