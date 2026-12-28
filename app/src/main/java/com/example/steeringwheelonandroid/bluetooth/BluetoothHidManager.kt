package com.example.steeringwheelonandroid.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** High level Bluetooth HID connection state exposed to the UI. */
enum class HidStatus {
    /** Nearby-devices runtime permissions have not been granted yet. */
    NO_PERMISSION,

    /** No usable Bluetooth adapter on this device. */
    NO_HARDWARE,

    /** Bluetooth is switched off. */
    BLUETOOTH_OFF,

    /** Profile proxy / HID app registration is in progress. */
    STARTING,

    /** HID app is registered and waiting for the host (PC) to connect. */
    READY,

    /** A host is connecting. */
    CONNECTING,

    /** A host is connected and reports are being sent. */
    CONNECTED,

    /** HID profile could not be acquired or the app failed to register. */
    UNAVAILABLE,
}

data class HidUiState(
    val status: HidStatus = HidStatus.NO_PERMISSION,
    val bluetoothEnabled: Boolean = false,
    val deviceName: String? = null,
    val permissionsGranted: Boolean = false,
)

/**
 * Owns the [BluetoothHidDevice] profile proxy, registers the composite HID SDP record
 * (Gamepad + Keyboard + Mouse) and streams input reports to the connected host at ~60 Hz.
 *
 * All public input methods are safe to call from the UI thread at any time; they only update
 * local state and are no-ops for the radio while no host is connected.
 */
class BluetoothHidManager private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(HidUiState())
    val uiState: StateFlow<HidUiState> = _uiState.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sendJob: Job? = null
    private var retryJob: Job? = null
    private var reconnectJob: Job? = null

    /** Guards every field below. */
    private val lock = Any()
    private var hidDevice: BluetoothHidDevice? = null
    private var proxyAcquiring = false
    private var registered = false
    private var registering = false
    private var registerFailed = false
    private var connectedDevice: BluetoothDevice? = null
    private var connectingDevice: BluetoothDevice? = null

    // Input state (guarded by lock)
    // Input state (guarded by lock)
    private var steeringAxis = 0
    private var rightStickX = 0
    private var rightStickY = 0
    private var brakeAxis = -127
    private var throttleAxis = -127
    private var gamepadButtons = 0
    private var gamepadHat = HidDescriptor.HAT_CENTER
    private var started = false
    private var receiverRegistered = false

    private val mainExecutor = ContextCompat.getMainExecutor(appContext)

    // ---------------------------------------------------------------------------------------
    // Public lifecycle
    // ---------------------------------------------------------------------------------------

    /** Starts listening for Bluetooth state changes and registers the HID app. */
    fun start() {
        if (started) {
            refresh()
            return
        }
        started = true
        registerAdapterReceiver()
        startSendLoop()
        refresh()
    }

    /** Unregisters the HID app, releases the profile proxy and stops the 60 Hz loop. */
    fun stop() {
        if (!started && sendJob == null) return
        started = false
        retryJob?.cancel()
        retryJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        sendJob?.cancel()
        sendJob = null
        if (receiverRegistered) {
            try {
                appContext.unregisterReceiver(adapterStateReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
            receiverRegistered = false
        }
        val proxyToClose: BluetoothHidDevice?
        synchronized(lock) {
            val dev = hidDevice
            if (dev != null) {
                if (registered || registering) {
                    try {
                        dev.unregisterApp()
                    } catch (_: SecurityException) {
                    } catch (_: IllegalStateException) {
                    }
                }
                proxyToClose = dev
            } else {
                proxyToClose = null
            }
            hidDevice = null
            proxyAcquiring = false
            registered = false
            registering = false
            registerFailed = false
            connectedDevice = null
            connectingDevice = null
        }
        if (proxyToClose != null) {
            try {
                bluetoothManager?.adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxyToClose)
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        publishState()
    }

    /** Re-evaluates permissions / adapter state and (re)acquires the HID profile proxy. */
    fun refresh() {
        if (!started) return
        if (!hasPermissions()) {
            publishState()
            return
        }
        val adapter = adapterOrNull()
        if (adapter == null) {
            publishState()
            return
        }
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!enabled) {
            synchronized(lock) {
                connectedDevice = null
                connectingDevice = null
                registered = false
                registering = false
                registerFailed = false
                proxyAcquiring = false
            }
            cancelReconnect()
            publishState()
            return
        }

        val needProxy: Boolean
        val existingProxy: BluetoothHidDevice?
        synchronized(lock) {
            if (!proxyAcquiring && hidDevice == null) proxyAcquiring = true
            needProxy = proxyAcquiring && hidDevice == null
            existingProxy = hidDevice
        }
        if (needProxy) {
            val requested = try {
                adapter.getProfileProxy(appContext, serviceListener, BluetoothProfile.HID_DEVICE)
            } catch (_: SecurityException) {
                false
            }
            if (!requested) {
                synchronized(lock) { proxyAcquiring = false }
            }
        }
        publishState()
        if (existingProxy != null) registerAppIfPossible(existingProxy)
    }

    /** Retries HID app registration after a failure. */
    fun retry() {
        synchronized(lock) { registerFailed = false }
        val proxy = synchronized(lock) { hidDevice }
        if (proxy != null) registerAppIfPossible(proxy) else refresh()
    }

    /**
     * Reconnects the last host that was connected to this HID device, if one was remembered and
     * the profile is currently registered and idle. Safe to call repeatedly (e.g. from onResume);
     * performs a small bounded number of attempts and never loops while the host is absent.
     */
    fun reconnectLastHostIfNeeded() {
        if (!started) return
        if (lastHostAddress() == null) return
        synchronized(lock) {
            if (!registered || hidDevice == null) return
            if (connectedDevice != null || connectingDevice != null) return
            if (reconnectJob?.isActive == true) return
            reconnectJob = scope.launch {
                for (delayMs in RECONNECT_DELAYS_MS) {
                    delay(delayMs)
                    if (!started) return@launch
                    if (tryConnectLastHost()) return@launch
                }
            }
        }
    }

    private fun cancelReconnect() {
        synchronized(lock) {
            reconnectJob?.cancel()
            reconnectJob = null
        }
    }

    /**
     * One bounded reconnect attempt. Returns true when retrying further is pointless (request
     * sent, already connected/connecting, or preconditions no longer hold), false when the
     * connect() call was rejected and another delayed attempt may succeed.
     */
    private fun tryConnectLastHost(): Boolean {
        if (!started || !hasPermissions()) return true
        val adapter = adapterOrNull() ?: return true
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!enabled) return true
        val address = lastHostAddress() ?: return true
        val proxy: BluetoothHidDevice?
        synchronized(lock) {
            if (!registered || connectedDevice != null || connectingDevice != null) return true
            proxy = hidDevice
        }
        val target = proxy ?: return true
        val remote = try {
            adapter.bondedDevices?.firstOrNull { it.address == address }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return true
        return try {
            // connect() returning true means the request was accepted; wait for the state callback.
            target.connect(remote)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun lastHostAddress(): String? =
        runCatching { prefs.getString(KEY_LAST_HOST_ADDRESS, null) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }

    private fun persistLastHost(device: BluetoothDevice) {
        runCatching {
            val address = device.address
            if (address.isNullOrBlank()) return
            val name = runCatching { device.name }.getOrNull()
            prefs.edit().apply {
                putString(KEY_LAST_HOST_ADDRESS, address)
                if (!name.isNullOrBlank()) putString(KEY_LAST_HOST_NAME, name)
            }.apply()
        }
    }

    // ---------------------------------------------------------------------------------------
    // Permissions & system intents
    // ---------------------------------------------------------------------------------------

    fun hasPermissions(): Boolean = REQUIRED_PERMISSIONS.all { permission ->
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    /** Intent that asks the user to make the phone discoverable for 120 seconds. */
    fun discoverableIntent(): Intent =
        Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, DISCOVERABLE_DURATION_SECONDS)
        }

    /** Intent that asks the user to turn Bluetooth on. */
    fun enableBluetoothIntent(): Intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)

    private fun adapterOrNull(): BluetoothAdapter? {
        if (!hasPermissions()) return null
        return try {
            bluetoothManager?.adapter
        } catch (_: SecurityException) {
            null
        }
    }

    // ---------------------------------------------------------------------------------------
    // Input API (UI -> HID)
    // ---------------------------------------------------------------------------------------

    /** Steering in -1..1 (negative = left, positive = right). */
    /** Steering in -1..1 (negative = left, positive = right). */
    fun setSteering(value: Float) {
        synchronized(lock) { steeringAxis = HidDescriptor.stickToAxis(value) }
    }

    /** Right analog stick in -1..1 (used for camera & gear shifting). */
    fun setRightStick(x: Float, y: Float) {
        synchronized(lock) {
            rightStickX = HidDescriptor.stickToAxis(x)
            rightStickY = HidDescriptor.stickToAxis(y)
        }
    }

    /** Brake position 0..100 %. */
    fun setBrake(percent: Float) {
        synchronized(lock) { brakeAxis = HidDescriptor.percentToAxis(percent) }
    }

    /** Throttle position 0..100 %. */
    fun setThrottle(percent: Float) {
        synchronized(lock) { throttleAxis = HidDescriptor.percentToAxis(percent) }
    }

    /** Presses a gamepad button bitmask (Button 1..12). */
    fun gamepadButtonDown(mask: Int) {
        synchronized(lock) { gamepadButtons = gamepadButtons or (mask and 0xFFF) }
    }

    /** Releases a gamepad button bitmask (Button 1..12). */
    fun gamepadButtonUp(mask: Int) {
        synchronized(lock) { gamepadButtons = gamepadButtons and (mask and 0xFFF).inv() }
    }

    /** Briefly taps a gamepad button (used for R3 double-tap camera toggle). */
    fun tapGamepadButton(mask: Int, holdMillis: Long = 45L) {
        gamepadButtonDown(mask)
        scope.launch {
            delay(holdMillis)
            gamepadButtonUp(mask)
        }
    }

    /** Sets D-Pad Hat Switch direction (0..7, 8 = center). */
    fun setGamepadHat(hat: Int) {
        synchronized(lock) { gamepadHat = hat }
    }

    /** Resets all transient gamepad inputs when the activity pauses. */
    fun releaseAllKeys() {
        synchronized(lock) {
            brakeAxis = HidDescriptor.percentToAxis(0f)
            rightStickX = 0
            rightStickY = 0
            gamepadButtons = 0
            gamepadHat = HidDescriptor.HAT_CENTER
        }
    }

    // ---------------------------------------------------------------------------------------
    // HID profile registration
    // ---------------------------------------------------------------------------------------

    private val serviceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile != BluetoothProfile.HID_DEVICE || proxy !is BluetoothHidDevice) return
            if (!started) {
                try {
                    adapterOrNull()?.closeProfileProxy(profile, proxy)
                } catch (_: Exception) {
                }
                return
            }
            synchronized(lock) {
                hidDevice = proxy
                proxyAcquiring = false
            }
            registerAppIfPossible(proxy)
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            cancelReconnect()
            synchronized(lock) {
                hidDevice = null
                proxyAcquiring = false
                registered = false
                registering = false
                connectedDevice = null
                connectingDevice = null
            }
            publishState()
            if (started) {
                retryJob?.cancel()
                retryJob = scope.launch {
                    delay(500)
                    if (started) refresh()
                }
            }
        }
    }

    private fun registerAppIfPossible(device: BluetoothHidDevice) {
        if (!started || !hasPermissions()) return
        val shouldRegister = synchronized(lock) {
            if (registered || registering) false else {
                registering = true
                registerFailed = false
                true
            }
        }
        if (!shouldRegister) return
        val sdp = BluetoothHidDeviceAppSdpSettings(
            DEVICE_NAME,
            DEVICE_DESCRIPTION,
            DEVICE_PROVIDER,
            HidDescriptor.DEVICE_SUBCLASS.toByte(),
            HidDescriptor.REPORT_DESCRIPTOR,
        )
        val ok = try {
            device.registerApp(sdp, null, null, mainExecutor, deviceCallback)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
        if (!ok) {
            synchronized(lock) {
                registering = false
                registerFailed = true
            }
            publishState()
        }
    }

    private val deviceCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            if (!started) return
            synchronized(lock) {
                registering = false
                this@BluetoothHidManager.registered = registered
                if (registered) {
                    registerFailed = false
                } else {
                    registerFailed = true
                    connectedDevice = null
                    connectingDevice = null
                }
            }
            publishState()
            if (registered) {
                // Registration succeeded (fresh start or Bluetooth stack restart): bring the
                // remembered host back instead of waiting for it to initiate the connection.
                reconnectLastHostIfNeeded()
            } else {
                cancelReconnect()
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (!started) return
            var newlyConnected: BluetoothDevice? = null
            synchronized(lock) {
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        connectedDevice = device
                        connectingDevice = null
                        newlyConnected = device
                        reconnectJob?.cancel()
                        reconnectJob = null
                    }
                    BluetoothProfile.STATE_CONNECTING -> {
                        connectingDevice = device
                    }
                    BluetoothProfile.STATE_DISCONNECTING -> {
                        if (connectingDevice == device) connectingDevice = null
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        if (connectedDevice == device) connectedDevice = null
                        if (connectingDevice == device) connectingDevice = null
                    }
                }
            }
            newlyConnected?.let { persistLastHost(it) }
            publishState()
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice?) {
            if (!started) return
            synchronized(lock) {
                if (connectedDevice == device) connectedDevice = null
                if (connectingDevice == device) connectingDevice = null
            }
            publishState()
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufSize: Int) {
            val dev = device ?: return
            val reportId = id.toInt() and 0xFF
            val payload = when (reportId) {
                HidDescriptor.REPORT_ID_GAMEPAD -> ByteArray(HidDescriptor.GAMEPAD_REPORT_SIZE)
                else -> ByteArray(bufSize.coerceIn(0, 64))
            }
            val proxy = synchronized(lock) { hidDevice } ?: return
            try {
                proxy.replyReport(dev, type, id, payload)
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            val dev = device ?: return
            val proxy = synchronized(lock) { hidDevice } ?: return
            try {
                proxy.reportError(dev, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            } catch (_: SecurityException) {
            }
        }

        override fun onSetProtocol(device: BluetoothDevice?, protocol: Byte) {
            // Report mode only; nothing to reconfigure.
        }

        override fun onInterruptData(device: BluetoothDevice?, reportId: Byte, data: ByteArray?) {
            // No output reports consumed by this device.
        }
    }

    // ---------------------------------------------------------------------------------------
    // 60 Hz report streaming
    // ---------------------------------------------------------------------------------------

    private fun startSendLoop() {
        sendJob?.cancel()
        sendJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                sendPeriodicReports()
                delay(FRAME_INTERVAL_MS)
            }
        }
    }

    private fun sendPeriodicReports() {
        synchronized(lock) {
            val device = connectedDevice ?: return
            sendLocked(
                device,
                HidDescriptor.REPORT_ID_GAMEPAD,
                HidDescriptor.gamepadReport(
                    steering = steeringAxis,
                    rightX = rightStickX,
                    rightY = rightStickY,
                    brake = brakeAxis,
                    throttle = throttleAxis,
                    buttons = gamepadButtons,
                    hat = gamepadHat,
                ),
            )
        }
    }


    private fun sendLocked(device: BluetoothDevice, reportId: Int, data: ByteArray) {
        val proxy = hidDevice ?: return
        try {
            proxy.sendReport(device, reportId, data)
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    // ---------------------------------------------------------------------------------------
    // State publishing & Bluetooth adapter receiver
    // ---------------------------------------------------------------------------------------

    private val adapterStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> {
                    refresh()
                }
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                    synchronized(lock) {
                        connectedDevice = null
                        connectingDevice = null
                        registered = false
                        registering = false
                        registerFailed = false
                        proxyAcquiring = false
                    }
                    cancelReconnect()
                    publishState()
                }
                BluetoothAdapter.STATE_TURNING_ON -> publishState()
            }
        }
    }

    private fun registerAdapterReceiver() {
        if (receiverRegistered) return
        try {
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            // Bluetooth is a mainline module, so the receiver must be exported on Android 14+.
            ContextCompat.registerReceiver(appContext, adapterStateReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            receiverRegistered = true
        } catch (_: Exception) {
            receiverRegistered = false
        }
    }

    private fun publishState() {
        val permissions = hasPermissions()
        val adapter = if (permissions) adapterOrNull() else null
        val enabled = if (adapter != null) runCatching { adapter.isEnabled }.getOrDefault(false) else false

        val connectedName: String?
        val connectingName: String?
        val reg: Boolean
        val regFailed: Boolean
        val acquiring: Boolean
        val hasProxy: Boolean
        synchronized(lock) {
            connectedName = safeDeviceName(connectedDevice)
            connectingName = safeDeviceName(connectingDevice)
            reg = registered
            regFailed = registerFailed
            acquiring = proxyAcquiring
            hasProxy = hidDevice != null
        }
        val status = when {
            !permissions -> HidStatus.NO_PERMISSION
            adapter == null -> HidStatus.NO_HARDWARE
            !enabled -> HidStatus.BLUETOOTH_OFF
            connectedName != null -> HidStatus.CONNECTED
            connectingName != null -> HidStatus.CONNECTING
            reg -> HidStatus.READY
            regFailed -> HidStatus.UNAVAILABLE
            acquiring || hasProxy -> HidStatus.STARTING
            else -> HidStatus.UNAVAILABLE
        }
        _uiState.value = HidUiState(
            status = status,
            bluetoothEnabled = enabled,
            deviceName = connectedName ?: connectingName,
            permissionsGranted = permissions,
        )
    }

    private fun safeDeviceName(device: BluetoothDevice?): String? {
        if (device == null) return null
        return try {
            device.name ?: device.address
        } catch (_: SecurityException) {
            null
        }
    }

    companion object {
        /** Nearby devices runtime permissions requested on Android 12+. */
        val REQUIRED_PERMISSIONS: Array<String> = arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )

        const val DISCOVERABLE_DURATION_SECONDS = 120

        private const val DEVICE_NAME = "SnowRunner BT-Wheel"
        private const val DEVICE_DESCRIPTION = "Pure Gamepad HID Controller"
        private const val DEVICE_PROVIDER = "SteeringWheelOnAndroid"

        private const val FRAME_INTERVAL_MS = 16L
        private const val MOUSE_SENSITIVITY = 0.35f
        private const val MAX_MOUSE_ACCUM = 508f

        private const val PREFS_NAME = "hid_prefs"
        private const val KEY_LAST_HOST_ADDRESS = "last_host_address"
        private const val KEY_LAST_HOST_NAME = "last_host_name"

        /** Bounded reconnect schedule: first 600 ms after registration, then two retries. */
        private val RECONNECT_DELAYS_MS = longArrayOf(600L, 2500L, 4000L)

        @Volatile
        private var instance: BluetoothHidManager? = null

        fun getInstance(context: Context): BluetoothHidManager {
            return instance ?: synchronized(this) {
                instance ?: BluetoothHidManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
