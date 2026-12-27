package com.example.steeringwheelonandroid.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.steeringwheelonandroid.ui.theme.CockpitBg
import com.example.steeringwheelonandroid.ui.theme.CockpitPanel
import kotlin.math.roundToInt

/**
 * Vertical 0..100 % pedal slider (brake or throttle) designed for the far-left / far-right
 * 74 dp strips. The whole strip is the touch target; touching/dragging maps the finger's Y
 * position to the percentage. Every [hapticStepPercent] crossing triggers a light linear
 * motor tick.
 */
@Composable
fun VerticalPedalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    enabled: Boolean = true,
    hapticStepPercent: Int = 10,
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val view = LocalView.current
    val shape = RoundedCornerShape(16.dp)
    val step = hapticStepPercent.coerceAtLeast(1)

    Box(
        modifier = modifier
            .clip(shape)
            .background(CockpitPanel)
            .border(1.5.dp, accent.copy(alpha = 0.65f), shape)
            .semantics { contentDescription = "$label ${value.roundToInt()}%" }
            .pointerInput(enabled, step) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val pointerId = down.id
                    val height = size.height.toFloat().coerceAtLeast(1f)

                    fun percentAt(y: Float): Float = ((1f - y / height) * 100f).coerceIn(0f, 100f)

                    var lastStep = (percentAt(down.position.y) / step).toInt()
                    currentOnDragStart()
                    try {
                        var y = down.position.y
                        while (true) {
                            val percent = percentAt(y)
                            val currentStep = (percent / step).toInt()
                            if (currentStep != lastStep) {
                                lastStep = currentStep
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            currentOnValueChange(percent)

                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null || !change.pressed) break
                            y = change.position.y
                        }
                    } finally {
                        currentOnDragEnd()
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                color = accent,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${value.roundToInt()}%",
                color = accent,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val fraction = (value.coerceIn(0f, 100f)) / 100f
                val trackW = 12.dp.toPx()
                val cx = size.width / 2f
                val padV = 12.dp.toPx()
                val top = padV
                val bottom = size.height - padV
                val h = (bottom - top).coerceAtLeast(1f)
                val radius = CornerRadius(trackW / 2f, trackW / 2f)

                // Track background
                drawRoundRect(
                    color = accent.copy(alpha = 0.15f),
                    topLeft = Offset(cx - trackW / 2f, top),
                    size = Size(trackW, h),
                    cornerRadius = radius,
                )

                // Filled portion from the bottom
                val fillTop = bottom - h * fraction
                if (fraction > 0f) {
                    drawRoundRect(
                        color = accent.copy(alpha = 0.88f),
                        topLeft = Offset(cx - trackW / 2f, fillTop),
                        size = Size(trackW, (bottom - fillTop).coerceAtLeast(trackW)),
                        cornerRadius = radius,
                    )
                }

                // Side tick marks every 10 %
                val majorLen = 10.dp.toPx()
                val minorLen = 6.5.dp.toPx()
                val gap = 5.dp.toPx()
                for (i in 0..10) {
                    val y = bottom - h * (i / 10f)
                    val major = i % 5 == 0
                    val len = if (major) majorLen else minorLen
                    val lit = i * 10 <= value + 0.5f
                    val tickColor = accent.copy(alpha = if (lit) 0.9f else 0.3f)
                    val stroke = (if (major) 2f else 1.2f).dp.toPx()
                    drawLine(
                        color = tickColor,
                        start = Offset(cx - trackW / 2f - gap - len, y),
                        end = Offset(cx - trackW / 2f - gap, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = tickColor,
                        start = Offset(cx + trackW / 2f + gap, y),
                        end = Offset(cx + trackW / 2f + gap + len, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }

                // Thumb
                val thumbR = 9.dp.toPx()
                drawCircle(color = CockpitBg, radius = thumbR + 2.dp.toPx(), center = Offset(cx, fillTop))
                drawCircle(color = accent, radius = thumbR, center = Offset(cx, fillTop))
                drawCircle(color = CockpitBg.copy(alpha = 0.6f), radius = thumbR * 0.32f, center = Offset(cx, fillTop))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${value.roundToInt()}%",
                color = accent.copy(alpha = 0.95f),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
