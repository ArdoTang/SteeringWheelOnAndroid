package com.example.steeringwheelonandroid.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.steeringwheelonandroid.ui.theme.AccentAmber
import com.example.steeringwheelonandroid.ui.theme.CockpitBg
import com.example.steeringwheelonandroid.ui.theme.CockpitBorderStrong
import com.example.steeringwheelonandroid.ui.theme.CockpitSurfaceElevated
import com.example.steeringwheelonandroid.ui.theme.TextPrimary

/**
 * Multitouch-safe momentary HID key button.
 *
 * Sends [onPress] as soon as the pointer goes down and [onRelease] when the pointer lifts,
 * is cancelled, or the button leaves composition. Each button owns its own pointer input so
 * several buttons (and pedals) can be held at the same time.
 */
@Composable
fun HidKeyButton(
    label: String,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = AccentAmber,
    toggled: Boolean = false,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(12.dp),
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    textColor: Color = TextPrimary,
    borderWidth: Int = 1,
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)

    val background = when {
        pressed -> accent
        toggled -> accent.copy(alpha = 0.20f)
        else -> CockpitSurfaceElevated
    }
    val borderColor = when {
        pressed -> accent
        toggled -> accent.copy(alpha = 0.9f)
        else -> CockpitBorderStrong
    }
    val resolvedTextColor = when {
        pressed -> CockpitBg
        toggled -> accent
        else -> textColor
    }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        label = "hidKeyScale",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.5f
            }
            .clip(shape)
            .background(background, shape)
            .border(borderWidth.dp, borderColor, shape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    currentOnPress()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        if (pressed) {
                            pressed = false
                            currentOnRelease()
                        }
                    }
                }
            }
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = resolvedTextColor,
            style = textStyle,
            fontWeight = if (pressed || toggled) FontWeight.Bold else textStyle.fontWeight,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}
