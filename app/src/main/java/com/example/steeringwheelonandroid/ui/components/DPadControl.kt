package com.example.steeringwheelonandroid.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.steeringwheelonandroid.bluetooth.HidDescriptor
import com.example.steeringwheelonandroid.ui.theme.TextPrimary

/**
 * Xbox-layout D-pad (▲ ▼ ◄ ►) with a centre OK button (Enter). Each key is an independent
 * [HidKeyButton] so diagonal combinations work with multitouch.
 */
@Composable
fun DPadControl(
    onKeyDown: (Int) -> Unit,
    onKeyUp: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val gap = 4.dp
        val cellW = ((maxWidth - gap * 2) / 3).coerceAtLeast(1.dp)
        val cellH = ((maxHeight - gap * 2) / 3).coerceAtLeast(1.dp)
        val arrowShape = RoundedCornerShape(16.dp)
        val arrowStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp)
        val okStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp)

        HidKeyButton(
            label = "▲",
            onPress = { onKeyDown(HidDescriptor.KEY_UP) },
            onRelease = { onKeyUp(HidDescriptor.KEY_UP) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(cellW, cellH),
            shape = arrowShape,
            textStyle = arrowStyle,
            textColor = TextPrimary,
        )
        HidKeyButton(
            label = "▼",
            onPress = { onKeyDown(HidDescriptor.KEY_DOWN) },
            onRelease = { onKeyUp(HidDescriptor.KEY_DOWN) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(cellW, cellH),
            shape = arrowShape,
            textStyle = arrowStyle,
            textColor = TextPrimary,
        )
        HidKeyButton(
            label = "◄",
            onPress = { onKeyDown(HidDescriptor.KEY_LEFT) },
            onRelease = { onKeyUp(HidDescriptor.KEY_LEFT) },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(cellW, cellH),
            shape = arrowShape,
            textStyle = arrowStyle,
            textColor = TextPrimary,
        )
        HidKeyButton(
            label = "►",
            onPress = { onKeyDown(HidDescriptor.KEY_RIGHT) },
            onRelease = { onKeyUp(HidDescriptor.KEY_RIGHT) },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(cellW, cellH),
            shape = arrowShape,
            textStyle = arrowStyle,
            textColor = TextPrimary,
        )
        HidKeyButton(
            label = "OK",
            onPress = { onKeyDown(HidDescriptor.KEY_ENTER) },
            onRelease = { onKeyUp(HidDescriptor.KEY_ENTER) },
            modifier = Modifier
                .align(Alignment.Center)
                .size(cellW, cellH),
            shape = arrowShape,
            textStyle = okStyle,
            borderWidth = 2,
        )
    }
}
