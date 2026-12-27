package com.example.steeringwheelonandroid.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.steeringwheelonandroid.bluetooth.HidDescriptor
import com.example.steeringwheelonandroid.bluetooth.HidStatus
import com.example.steeringwheelonandroid.bluetooth.HidUiState
import com.example.steeringwheelonandroid.sensor.SteeringState
import com.example.steeringwheelonandroid.ui.components.CameraTouchpad
import com.example.steeringwheelonandroid.ui.components.DPadControl
import com.example.steeringwheelonandroid.ui.components.HidKeyButton
import com.example.steeringwheelonandroid.ui.components.VerticalPedalSlider
import com.example.steeringwheelonandroid.ui.theme.AccentAmber
import com.example.steeringwheelonandroid.ui.theme.BrakeRed
import com.example.steeringwheelonandroid.ui.theme.CockpitBg
import com.example.steeringwheelonandroid.ui.theme.CockpitBorder
import com.example.steeringwheelonandroid.ui.theme.CockpitPanel
import com.example.steeringwheelonandroid.ui.theme.CockpitSurfaceElevated
import com.example.steeringwheelonandroid.ui.theme.StatusConnected
import com.example.steeringwheelonandroid.ui.theme.StatusError
import com.example.steeringwheelonandroid.ui.theme.StatusReady
import com.example.steeringwheelonandroid.ui.theme.StatusWarning
import com.example.steeringwheelonandroid.ui.theme.SteeringWheelOnAndroidTheme
import com.example.steeringwheelonandroid.ui.theme.TextMuted
import com.example.steeringwheelonandroid.ui.theme.TextPrimary
import com.example.steeringwheelonandroid.ui.theme.TextSecondary
import com.example.steeringwheelonandroid.ui.theme.ThrottleGreen
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Landscape cockpit for the SnowRunner BT-Wheel.
 *
 * Layout (left -> right):
 *  1. Brake / reverse vertical slider (74 dp) - pressing it releases the throttle cruise lock.
 *  2. D-pad + OK panel with 大燈 (L) and 引擎 (I) toggles below.
 *  3. Camera touchpad (~240 x 280 dp): drag = relative mouse, double-tap = C.
 *  4. 2x2 off-road buttons (AWD/DIFF/快速絞盤/手煞車) + gears L/A/R/H + V 功能.
 *  5. Throttle vertical slider (74 dp) with spring-back or cruise-hold modes.
 * Above everything: status capsule, steering gauge, 校準, 定速, 地圖 (M), 選單 (Esc).
 */
@Composable
fun CockpitScreen(
    hidState: HidUiState,
    steeringState: SteeringState,
    onStatusClick: () -> Unit,
    onCalibrate: () -> Unit,
    onBrakeChange: (Float) -> Unit,
    onThrottleChange: (Float) -> Unit,
    onMouseMove: (Float, Float) -> Unit,
    onKeyDown: (Int) -> Unit,
    onKeyUp: (Int) -> Unit,
    onDoubleTapView: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // --- Local cockpit state -------------------------------------------------------------
    var brakePercent by remember { mutableFloatStateOf(0f) }
    var throttlePercent by remember { mutableFloatStateOf(0f) }
    var throttleDragging by remember { mutableStateOf(false) }
    var cruiseHold by remember { mutableStateOf(false) }

    var headlightsOn by remember { mutableStateOf(false) }
    var engineOn by remember { mutableStateOf(false) }
    var awdOn by remember { mutableStateOf(false) }
    var diffOn by remember { mutableStateOf(false) }
    var handbrakeOn by remember { mutableStateOf(false) }
    var selectedGear by remember { mutableIntStateOf(1) } // 0=L, 1=A, 2=R, 3=H

    fun releaseCruiseIfNeeded() {
        if (cruiseHold) cruiseHold = false
        if (!throttleDragging && throttlePercent != 0f) {
            throttlePercent = 0f
            onThrottleChange(0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CockpitBg)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            // ============================== TOP STATUS BAR ==============================
            Panel(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusCapsule(
                        hidState = hidState,
                        onClick = onStatusClick,
                        modifier = Modifier.width(190.dp).fillMaxHeight(),
                    )
                    SteeringGauge(
                        state = steeringState,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    val topShape = RoundedCornerShape(10.dp)
                    val topTextStyle = MaterialTheme.typography.labelLarge
                    HidKeyButton(
                        label = "校準",
                        onPress = onCalibrate,
                        onRelease = {},
                        modifier = Modifier.width(56.dp).fillMaxHeight(),
                        shape = topShape,
                        textStyle = topTextStyle,
                    )
                    HidKeyButton(
                        label = "定速",
                        onPress = {
                            cruiseHold = !cruiseHold
                            if (!cruiseHold && !throttleDragging && throttlePercent != 0f) {
                                throttlePercent = 0f
                                onThrottleChange(0f)
                            }
                        },
                        onRelease = {},
                        toggled = cruiseHold,
                        modifier = Modifier.width(56.dp).fillMaxHeight(),
                        shape = topShape,
                        textStyle = topTextStyle,
                        borderWidth = if (cruiseHold) 2 else 1,
                    )
                    HidKeyButton(
                        label = "地圖",
                        onPress = { onKeyDown(HidDescriptor.KEY_M) },
                        onRelease = { onKeyUp(HidDescriptor.KEY_M) },
                        modifier = Modifier.width(56.dp).fillMaxHeight(),
                        shape = topShape,
                        textStyle = topTextStyle,
                    )
                    HidKeyButton(
                        label = "選單",
                        onPress = { onKeyDown(HidDescriptor.KEY_ESC) },
                        onRelease = { onKeyUp(HidDescriptor.KEY_ESC) },
                        modifier = Modifier.width(56.dp).fillMaxHeight(),
                        shape = topShape,
                        textStyle = topTextStyle,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // ============================== MAIN CONTROL ROW ==============================
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // -------- 1. Far left: brake / reverse pedal (74 dp) --------
                VerticalPedalSlider(
                    value = brakePercent,
                    onValueChange = { percent ->
                        brakePercent = percent
                        onBrakeChange(percent)
                        // Any brake input automatically releases the throttle cruise lock.
                        if (percent > 0f) releaseCruiseIfNeeded()
                    },
                    label = "煞車",
                    accent = BrakeRed,
                    modifier = Modifier.width(74.dp).fillMaxHeight(),
                )

                // -------- 2. Left-centre: D-pad + OK, 大燈 / 引擎 --------
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Panel(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        DPadControl(
                            onKeyDown = onKeyDown,
                            onKeyUp = onKeyUp,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HidKeyButton(
                            label = "大燈",
                            onPress = {
                                headlightsOn = !headlightsOn
                                onKeyDown(HidDescriptor.KEY_L)
                            },
                            onRelease = { onKeyUp(HidDescriptor.KEY_L) },
                            toggled = headlightsOn,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(12.dp),
                            textStyle = MaterialTheme.typography.labelLarge,
                            borderWidth = if (headlightsOn) 2 else 1,
                        )
                        HidKeyButton(
                            label = "引擎",
                            onPress = {
                                engineOn = !engineOn
                                onKeyDown(HidDescriptor.KEY_I)
                            },
                            onRelease = { onKeyUp(HidDescriptor.KEY_I) },
                            toggled = engineOn,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(12.dp),
                            textStyle = MaterialTheme.typography.labelLarge,
                            borderWidth = if (engineOn) 2 else 1,
                        )
                    }
                }

                // -------- 3. Centre: independent camera touchpad (~240 x 280 dp) --------
                BoxWithConstraints(
                    modifier = Modifier.fillMaxHeight().width(240.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val boundedHeight: Dp = maxHeight
                    val padHeight = if (boundedHeight < 280.dp) boundedHeight else 280.dp
                    val padWidth = if (boundedHeight < 280.dp) 240.dp * (boundedHeight / 280.dp) else 240.dp
                    CameraTouchpad(
                        onMouseMove = onMouseMove,
                        onDoubleTap = onDoubleTapView,
                        modifier = Modifier.size(padWidth, padHeight),
                    )
                }

                // -------- 4. Right-centre: off-road core + one-tap gears --------
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HidKeyButton(
                                label = "AWD",
                                onPress = {
                                    awdOn = !awdOn
                                    onKeyDown(HidDescriptor.KEY_E)
                                },
                                onRelease = { onKeyUp(HidDescriptor.KEY_E) },
                                toggled = awdOn,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(14.dp),
                                textStyle = MaterialTheme.typography.titleMedium,
                                borderWidth = if (awdOn) 2 else 1,
                            )
                            HidKeyButton(
                                label = "DIFF",
                                onPress = {
                                    diffOn = !diffOn
                                    onKeyDown(HidDescriptor.KEY_Q)
                                },
                                onRelease = { onKeyUp(HidDescriptor.KEY_Q) },
                                toggled = diffOn,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(14.dp),
                                textStyle = MaterialTheme.typography.titleMedium,
                                borderWidth = if (diffOn) 2 else 1,
                            )
                        }
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HidKeyButton(
                                label = "快速絞盤",
                                onPress = { onKeyDown(HidDescriptor.KEY_F) },
                                onRelease = { onKeyUp(HidDescriptor.KEY_F) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(14.dp),
                                textStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                            )
                            HidKeyButton(
                                label = "手煞車",
                                onPress = {
                                    handbrakeOn = !handbrakeOn
                                    onKeyDown(HidDescriptor.KEY_SPACE)
                                },
                                onRelease = { onKeyUp(HidDescriptor.KEY_SPACE) },
                                toggled = handbrakeOn,
                                accent = BrakeRed,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(14.dp),
                                textStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                borderWidth = if (handbrakeOn) 2 else 1,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val gearShape = RoundedCornerShape(10.dp)
                        HidKeyButton(
                            label = "L",
                            onPress = {
                                selectedGear = 0
                                onKeyDown(HidDescriptor.KEY_1)
                            },
                            onRelease = { onKeyUp(HidDescriptor.KEY_1) },
                            toggled = selectedGear == 0,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = gearShape,
                            textStyle = MaterialTheme.typography.titleMedium,
                            borderWidth = if (selectedGear == 0) 2 else 1,
                        )
                        HidKeyButton(
                            label = "A",
                            onPress = {
                                selectedGear = 1
                                onKeyDown(HidDescriptor.KEY_2)
                            },
                            onRelease = { onKeyUp(HidDescriptor.KEY_2) },
                            toggled = selectedGear == 1,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = gearShape,
                            textStyle = MaterialTheme.typography.titleMedium,
                            borderWidth = if (selectedGear == 1) 2 else 1,
                        )
                        HidKeyButton(
                            label = "R",
                            onPress = {
                                selectedGear = 2
                                onKeyDown(HidDescriptor.KEY_3)
                            },
                            onRelease = { onKeyUp(HidDescriptor.KEY_3) },
                            toggled = selectedGear == 2,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = gearShape,
                            textStyle = MaterialTheme.typography.titleMedium,
                            borderWidth = if (selectedGear == 2) 2 else 1,
                        )
                        HidKeyButton(
                            label = "H",
                            onPress = {
                                selectedGear = 3
                                onKeyDown(HidDescriptor.KEY_4)
                            },
                            onRelease = { onKeyUp(HidDescriptor.KEY_4) },
                            toggled = selectedGear == 3,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = gearShape,
                            textStyle = MaterialTheme.typography.titleMedium,
                            borderWidth = if (selectedGear == 3) 2 else 1,
                        )
                        HidKeyButton(
                            label = "V 功能",
                            onPress = { onKeyDown(HidDescriptor.KEY_V) },
                            onRelease = { onKeyUp(HidDescriptor.KEY_V) },
                            modifier = Modifier.weight(1.9f).fillMaxHeight(),
                            shape = gearShape,
                            textStyle = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                // -------- 5. Far right: throttle pedal (74 dp) --------
                VerticalPedalSlider(
                    value = throttlePercent,
                    onValueChange = { percent ->
                        throttlePercent = percent
                        onThrottleChange(percent)
                    },
                    label = "油門",
                    accent = ThrottleGreen,
                    onDragStart = { throttleDragging = true },
                    onDragEnd = {
                        throttleDragging = false
                        // Spring back to zero unless Cruise Hold is engaged.
                        if (!cruiseHold) {
                            throttlePercent = 0f
                            onThrottleChange(0f)
                        }
                    },
                    modifier = Modifier.width(74.dp).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun Panel(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(CockpitPanel)
            .border(1.dp, CockpitBorder, shape),
        content = content,
    )
}

@Composable
private fun StatusCapsule(
    hidState: HidUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label: String
    val color: Color
    when (hidState.status) {
        HidStatus.CONNECTED -> {
            label = hidState.deviceName?.let { "已連線：$it" } ?: "藍牙已連線"
            color = StatusConnected
        }
        HidStatus.READY -> {
            label = "藍牙就緒 · 點擊配對"
            color = StatusReady
        }
        HidStatus.STARTING -> {
            label = "藍牙待命中…"
            color = StatusWarning
        }
        HidStatus.CONNECTING -> {
            label = "藍牙連線中…"
            color = StatusWarning
        }
        HidStatus.BLUETOOTH_OFF -> {
            label = "藍牙未開啟 · 點擊開啟"
            color = StatusError
        }
        HidStatus.NO_PERMISSION -> {
            label = "需要藍牙權限 · 點擊授權"
            color = StatusError
        }
        HidStatus.NO_HARDWARE -> {
            label = "不支援藍牙 HID"
            color = StatusError
        }
        HidStatus.UNAVAILABLE -> {
            label = "HID 無法使用 · 點擊重試"
            color = StatusError
        }
    }

    var pressed by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(50)

    Row(
        modifier = modifier
            .clip(shape)
            .background(if (pressed) color.copy(alpha = 0.30f) else color.copy(alpha = 0.12f))
            .border(1.5.dp, color.copy(alpha = 0.8f), shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        pressed = false
                    }
                    currentOnClick()
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SteeringGauge(
    state: SteeringState,
    modifier: Modifier = Modifier,
) {
    val angle = state.angleDegrees
    val inDeadzone = abs(angle) <= state.deadzoneDegrees
    val angleText = if (abs(angle) < 0.5f) {
        "0°"
    } else {
        "${abs(angle).roundToInt()}° ${if (angle > 0f) "R" else "L"}"
    }

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = angleText,
                color = if (inDeadzone) TextSecondary else AccentAmber,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "死區 ±${state.deadzoneDegrees.roundToInt()}°",
                color = TextMuted,
                style = MaterialTheme.typography.labelSmall,
            )
            if (!state.sensorAvailable) {
                Text(
                    text = "無感測器",
                    color = StatusError,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val maxA = state.maxAngleDegrees.coerceAtLeast(1f)
            val left = 4.dp.toPx()
            val right = (size.width - 4.dp.toPx()).coerceAtLeast(left + 1f)
            val w = right - left
            val cy = size.height / 2f
            val trackH = 4.dp.toPx()

            fun xOf(deg: Float): Float = left + ((deg + maxA) / (2f * maxA)).coerceIn(0f, 1f) * w

            // Track
            drawRoundRect(
                color = CockpitSurfaceElevated,
                topLeft = Offset(left, cy - trackH / 2f),
                size = Size(w, trackH),
                cornerRadius = CornerRadius(trackH / 2f),
            )
            // Deadzone band around the centre
            val dzL = xOf(-state.deadzoneDegrees)
            val dzR = xOf(state.deadzoneDegrees)
            drawRoundRect(
                color = AccentAmber.copy(alpha = 0.20f),
                topLeft = Offset(dzL, cy - trackH * 1.4f),
                size = Size((dzR - dzL).coerceAtLeast(1f), trackH * 2.8f),
                cornerRadius = CornerRadius(trackH),
            )
            // Ticks every 5 degrees (longer every 10 degrees)
            val steps = (maxA / 5f).roundToInt().coerceAtLeast(2)
            for (i in -steps..steps) {
                val deg = maxA * i / steps
                val x = xOf(deg)
                val major = i % 2 == 0
                val tickH = if (major) 7.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = TextMuted.copy(alpha = if (major) 0.85f else 0.45f),
                    start = Offset(x, cy - tickH),
                    end = Offset(x, cy + tickH),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            // Deviation bar from centre to current angle
            val cx = xOf(0f)
            val ax = xOf(angle)
            if (abs(ax - cx) > 0.5f) {
                drawLine(
                    color = AccentAmber.copy(alpha = 0.9f),
                    start = Offset(cx, cy),
                    end = Offset(ax, cy),
                    strokeWidth = trackH,
                    cap = StrokeCap.Round,
                )
            }
            // Centre mark and needle
            drawLine(
                color = AccentAmber,
                start = Offset(cx, cy - 8.dp.toPx()),
                end = Offset(cx, cy + 8.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = if (inDeadzone) TextSecondary else AccentAmber,
                start = Offset(ax, cy - 9.dp.toPx()),
                end = Offset(ax, cy + 9.dp.toPx()),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = if (inDeadzone) TextSecondary else AccentAmber,
                radius = 3.dp.toPx(),
                center = Offset(ax, cy),
            )
        }
    }
}

@Preview(name = "Cockpit 851x393", widthDp = 851, heightDp = 393, showBackground = true)
@Composable
private fun CockpitScreenPreview() {
    SteeringWheelOnAndroidTheme {
        CockpitScreen(
            hidState = HidUiState(
                status = HidStatus.READY,
                bluetoothEnabled = true,
                permissionsGranted = true,
            ),
            steeringState = SteeringState(
                angleDegrees = 12f,
                steering = 0.42f,
                sensorAvailable = true,
            ),
            onStatusClick = {},
            onCalibrate = {},
            onBrakeChange = {},
            onThrottleChange = {},
            onMouseMove = { _, _ -> },
            onKeyDown = {},
            onKeyUp = {},
            onDoubleTapView = {},
        )
    }
}
