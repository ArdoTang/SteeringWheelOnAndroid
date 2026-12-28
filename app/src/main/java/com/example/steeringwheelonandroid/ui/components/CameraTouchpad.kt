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
 * Virtual Right Analog Stick (Rx / Ry) touchpad.
 *  - Dragging from touch-down point deflects the right stick (-1..1) and springs back to (0, 0) on release.
 *  - Double-tapping emits [onDoubleTap] (R3 click to toggle cockpit / chase camera).
 */
@Composable
fun CameraTouchpad(
    onRightStickMove: (Float, Float) -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnStickMove by rememberUpdatedState(onRightStickMove)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    var active by remember { mutableStateOf(false) }
    var anchorPosition by remember { mutableStateOf<Offset?>(null) }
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
                // Full stick deflection reached at 65 dp drag radius (responsive for camera & gear shifting)
                val maxRadiusPx = 65.dp.toPx().coerceAtLeast(1f)
                var lastTapUpTime = 0L
                var lastTapUpPosition = Offset.Zero

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val pointerId = down.id
                    val downTime = down.uptimeMillis
                    val origin = down.position
                    var travel = 0f
                    var lastPos = origin

                    active = true
                    anchorPosition = origin
                    pointerPosition = origin
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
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
                            travel += (change.position - lastPos).getDistance()
                            lastPos = change.position
                            pointerPosition = change.position

                            val offset = change.position - origin
                            val normX = (offset.x / maxRadiusPx).coerceIn(-1f, 1f)
                            val normY = (offset.y / maxRadiusPx).coerceIn(-1f, 1f)
                            currentOnStickMove(normX, normY)
                        }
                    } finally {
                        active = false
                        anchorPosition = null
                        pointerPosition = null
                        // Spring right stick back to center on release
                        currentOnStickMove(0f, 0f)
                    }
                }
            },
    ) {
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
            arrow(Offset(cx, cy - arrowStart), Offset(cx, cy - arrowEnd))
            arrow(Offset(cx, cy + arrowStart), Offset(cx, cy + arrowEnd))
            arrow(Offset(cx - arrowStart, cy), Offset(cx - arrowEnd, cy))
            arrow(Offset(cx + arrowStart, cy), Offset(cx + arrowEnd, cy))

            anchorPosition?.let { anchor ->
                drawCircle(color = AccentAmber.copy(alpha = 0.25f), radius = 32.dp.toPx(), center = anchor)
            }
            pointerPosition?.let { pos ->
                drawCircle(color = AccentAmber.copy(alpha = 0.18f), radius = 26.dp.toPx(), center = pos)
                drawCircle(color = AccentAmber.copy(alpha = 0.85f), radius = 9.dp.toPx(), center = pos)
                drawCircle(color = CockpitPanel, radius = 4.dp.toPx(), center = pos)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "右搖桿觸控區",
                color = TextSecondary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "拖曳轉視角／RB+推拉換檔\n雙擊 R3 切換視角",
                color = TextMuted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }

        Text(
            text = "RS / R3",
            color = AccentAmber.copy(alpha = 0.75f),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
        )
    }
}
