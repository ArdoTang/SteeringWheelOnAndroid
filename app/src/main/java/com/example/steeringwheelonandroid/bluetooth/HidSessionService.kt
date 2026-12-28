package com.example.steeringwheelonandroid.bluetooth

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.steeringwheelonandroid.MainActivity
import com.example.steeringwheelonandroid.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the HID session lifetime so [BluetoothHidManager] keeps its
 * HID app registration and host connection while [MainActivity] is destroyed or in the
 * background. Uses the `connectedDevice` foreground service type (requires BLUETOOTH_CONNECT).
 */
class HidSessionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var manager: BluetoothHidManager
    private var stateJob: Job? = null
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        manager = BluetoothHidManager.getInstance(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val promoted = try {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(manager.uiState.value),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
        if (!promoted) {
            stopSelf()
            return START_NOT_STICKY
        }
        foregroundStarted = true
        manager.start()
        observeState()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateJob?.cancel()
        stateJob = null
        scope.cancel()
        manager.stop()
        super.onDestroy()
    }

    private fun observeState() {
        if (stateJob?.isActive == true) return
        stateJob = scope.launch {
            manager.uiState.collect { state ->
                if (foregroundStarted) updateNotification(state)
            }
        }
    }

    private fun updateNotification(state: HidUiState) {
        try {
            getSystemService(NotificationManager::class.java)?.notify(
                NOTIFICATION_ID,
                buildNotification(state),
            )
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted; the foreground service itself still runs.
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.hid_session_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.hid_session_channel_description)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(state: HidUiState): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hid)
            .setContentTitle(getString(R.string.hid_session_notification_title))
            .setContentText(statusText(state))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun statusText(state: HidUiState): String {
        val host = state.deviceName ?: getString(R.string.hid_session_unknown_host)
        return when (state.status) {
            HidStatus.CONNECTED -> getString(R.string.hid_session_status_connected, host)
            HidStatus.CONNECTING -> getString(R.string.hid_session_status_connecting, host)
            HidStatus.READY -> getString(R.string.hid_session_status_ready)
            HidStatus.STARTING -> getString(R.string.hid_session_status_starting)
            HidStatus.NO_PERMISSION -> getString(R.string.hid_session_status_no_permission)
            HidStatus.NO_HARDWARE -> getString(R.string.hid_session_status_no_hardware)
            HidStatus.BLUETOOTH_OFF -> getString(R.string.hid_session_status_bluetooth_off)
            HidStatus.UNAVAILABLE -> getString(R.string.hid_session_status_unavailable)
        }
    }

    companion object {
        private const val CHANNEL_ID = "hid_session"
        private const val NOTIFICATION_ID = 1001
    }
}
