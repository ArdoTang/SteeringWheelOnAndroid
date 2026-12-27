package com.example.steeringwheelonandroid

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.steeringwheelonandroid.bluetooth.BluetoothHidManager
import com.example.steeringwheelonandroid.bluetooth.HidDescriptor
import com.example.steeringwheelonandroid.bluetooth.HidStatus
import com.example.steeringwheelonandroid.sensor.SteeringSensorManager
import com.example.steeringwheelonandroid.ui.CockpitScreen
import com.example.steeringwheelonandroid.ui.theme.SteeringWheelOnAndroidTheme

class MainActivity : ComponentActivity() {

    private lateinit var hidManager: BluetoothHidManager
    private lateinit var steeringSensor: SteeringSensorManager

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        // Whether granted or denied, re-evaluate: denied keeps the app usable with a status hint.
        hidManager.refresh()
    }

    private val bluetoothActionResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        hidManager.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enterImmersiveMode()

        hidManager = BluetoothHidManager(applicationContext)
        steeringSensor = SteeringSensorManager(applicationContext)
        hidManager.start()
        steeringSensor.start()

        if (!hidManager.hasPermissions()) {
            permissionLauncher.launch(BluetoothHidManager.REQUIRED_PERMISSIONS)
        }

        setContent {
            val hidState by hidManager.uiState.collectAsState()
            val steeringState by steeringSensor.state.collectAsState()

            // Stream the shaped steering value to the HID gamepad report (60 Hz loop picks it up).
            LaunchedEffect(steeringState.steering) {
                hidManager.setSteering(steeringState.steering)
            }

            SteeringWheelOnAndroidTheme {
                CockpitScreen(
                    hidState = hidState,
                    steeringState = steeringState,
                    onStatusClick = { handleStatusCapsuleClick() },
                    onCalibrate = { steeringSensor.calibrate() },
                    onBrakeChange = { percent -> hidManager.setBrake(percent) },
                    onThrottleChange = { percent -> hidManager.setThrottle(percent) },
                    onMouseMove = { dx, dy -> hidManager.moveMouse(dx, dy) },
                    onKeyDown = { keycode -> hidManager.keyDown(keycode) },
                    onKeyUp = { keycode -> hidManager.keyUp(keycode) },
                    onDoubleTapView = { hidManager.tapKey(HidDescriptor.KEY_C) },
                )
            }
        }
    }

    private fun handleStatusCapsuleClick() {
        val state = hidManager.uiState.value
        when {
            !hidManager.hasPermissions() -> {
                permissionLauncher.launch(BluetoothHidManager.REQUIRED_PERMISSIONS)
            }
            state.status == HidStatus.NO_HARDWARE -> {
                hidManager.refresh()
            }
            !state.bluetoothEnabled || state.status == HidStatus.BLUETOOTH_OFF -> {
                launchSafely(hidManager.enableBluetoothIntent())
            }
            state.status == HidStatus.UNAVAILABLE -> {
                hidManager.retry()
            }
            else -> {
                // Registered: ask Android to make the phone discoverable so the PC can pair.
                if (!hidManager.hasPermissions()) {
                    permissionLauncher.launch(BluetoothHidManager.REQUIRED_PERMISSIONS)
                } else {
                    launchSafely(hidManager.discoverableIntent())
                }
            }
        }
    }

    private fun launchSafely(intent: Intent) {
        try {
            bluetoothActionResult.launch(intent)
        } catch (_: Exception) {
            // Some OEM builds do not expose the Bluetooth request activity; fall back to refresh.
            hidManager.refresh()
        }
    }

    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onResume() {
        super.onResume()
        enterImmersiveMode()
        if (::hidManager.isInitialized) {
            hidManager.refresh()
        }
        if (::steeringSensor.isInitialized) {
            steeringSensor.start()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    override fun onPause() {
        super.onPause()
        if (::hidManager.isInitialized) {
            // Do not leave keys stuck down while the app is in the background.
            hidManager.releaseAllKeys()
        }
    }

    override fun onDestroy() {
        if (::hidManager.isInitialized) hidManager.stop()
        if (::steeringSensor.isInitialized) steeringSensor.stop()
        super.onDestroy()
    }
}
