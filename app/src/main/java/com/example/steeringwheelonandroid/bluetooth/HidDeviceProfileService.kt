package com.example.steeringwheelonandroid.bluetooth

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Minimal bound-service stub paired with the `android.bluetooth.BluetoothHidDevice`
 * intent-filter in AndroidManifest.xml. It is guarded by
 * `android.permission.BIND_BLUETOOTH_HID_DEVICE`, so only the system Bluetooth stack can bind.
 */
class HidDeviceProfileService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
