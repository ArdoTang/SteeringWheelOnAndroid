package com.example.steeringwheelonandroid.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.steeringwheelonandroid.ui.theme.AccentAmber
import com.example.steeringwheelonandroid.ui.theme.CockpitBorder
import com.example.steeringwheelonandroid.ui.theme.CockpitPanel
import com.example.steeringwheelonandroid.ui.theme.TextMuted
import com.example.steeringwheelonandroid.ui.theme.TextSecondary

/**
 * Independent camera touchpad.
 *  - Single-finger drag: emits relative pixel deltas via [onMouseMove] (HID mouse report 0x03).
 *  - Double-tap: emits [onDoubleTap] (C key, report 0x02).
 *
 * The whole surface consumes every pointer event, so dragging never leaks taps to neighbouring
 * controls. Additional fingers are ignored while the first finger is driving the camera.
 */
@Composable
fun CameraTouchpad(
    onMouseMove: (Float, Float) -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnMouseMove by rememberUpdatedState(onMouseMove)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    var active by remember { mutableStateOf(false) }
    var pointerPosition by remember { mutableStateOf<Offset?>(null) }

    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(CockpitPanel)
            .border(
                width = 1.5.dp,
                color = if (active) AccentAmber.copy(alpha = 0.75f) else CockpitBorder,
                shape = shape,
            )
            .pointerInput(Unit) {
                val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis.toLong()
                val doubleTapSlop = viewConfiguration.touchSlop * 2.5f
                val tapDurationLimit = viewConfiguration.longPressTimeoutMillis.coerceAtMost(260L)
                var lastTapUpTime = 0L
                var lastTapUpPosition = Offset.Zero

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val pointerId = down.id
                    val downTime = down.uptimeMillis
                    var lastPosition = down.position
                    var travel = 0f

                    active = true
                    pointerPosition = down.position
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                // Finger lifted: classify as tap (for double-tap) or drag end.
                                val upTime = change.uptimeMillis
                                val upPos = change.position
                                val isTap = travel < viewConfiguration.touchSlop &&
                                    (upTime - downTime) <= tapDurationLimit
                                if (isTap) {
                                    val isDoubleTap = lastTapUpTime != 0L &&
                                        (upTime - lastTapUpTime) in 0..doubleTapTimeout &&
                                        (upPos - lastTapUpPosition).getDistance() <= doubleTapSlop
                                    if (isDoubleTap) {
                                        currentOnDoubleTap()
                                        lastTapUpTime = 0L
                                    } else {
                                        lastTapUpTime = upTime
                                        lastTapUpPosition = upPos
                                    }
                                } else {
                                    lastTapUpTime = 0L
                                }
                                break
                            }
                            val delta = change.position - lastPosition
                            lastPosition = change.position
                            travel += delta.getDistance()
                            pointerPosition = change.position
                            if (delta.x != 0f || delta.y != 0f) {
                                currentOnMouseMove(delta.x, delta.y)
                            }
                        }
                    } finally {
                        active = false
                        pointerPosition = null
                    }
                }
            },
    ) {
        // Grid + directional hints + touch glow are drawn on a single Canvas.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridColor = Color(0xFF233142)
            val gridStep = 28.dp.toPx()
            var x = gridStep
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                x += gridStep
            }
            var y = gridStep
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += gridStep
            }

            val cx = size.width / 2f
            val cy = size.height / 2f
            val arrowColor = TextSecondary.copy(alpha = 0.42f)
            val arrowStroke = 1.6.dp.toPx()
            val arrowStart = 46.dp.toPx()
            val arrowEnd = 86.dp.toPx()
            val head = 7.dp.toPx()
            val headAngle = Math.toRadians(38.0)

            fun arrow(from: Offset, tip: Offset) {
                drawLine(arrowColor, from, tip, strokeWidth = arrowStroke, cap = StrokeCap.Round)
                val dx = tip.x - from.x
                val dy = tip.y - from.y
                val baseAngle = Math.atan2(dy.toDouble(), dx.toDouble())
                for (sign in intArrayOf(-1, 1)) {
                    val a = baseAngle + Math.PI + sign * headAngle
                    drawLine(
                        color = arrowColor,
                        start = tip,
                        end = Offset(tip.x + (head * Math.cos(a)).toFloat(), tip.y + (head * Math.sin(a)).toFloat()),
                        strokeWidth = arrowStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
            arrow(Offset(cx, cy - arrowStart), Offset(cx, cy - arrowEnd)) // up
            arrow(Offset(cx, cy + arrowStart), Offset(cx, cy + arrowEnd)) // down
            arrow(Offset(cx - arrowStart, cy), Offset(cx - arrowEnd, cy)) // left
            arrow(Offset(cx + arrowStart, cy), Offset(cx + arrowEnd, cy)) // right

            pointerPosition?.let { pos ->
                drawCircle(color = AccentAmber.copy(alpha = 0.18f), radius = 26.dp.toPx(), center = pos)
                drawCircle(color = AccentAmber.copy(alpha = 0.75f), radius = 8.dp.toPx(), center = pos)
                drawCircle(color = CockpitPanel, radius = 3.5.dp.toPx(), center = pos)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "視角觸控區",
                color = TextSecondary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "單指滑動轉視角\n雙擊切換車內／車外",
                color = TextMuted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }

        Text(
            text = "C",
            color = AccentAmber.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
        )
    }
}
