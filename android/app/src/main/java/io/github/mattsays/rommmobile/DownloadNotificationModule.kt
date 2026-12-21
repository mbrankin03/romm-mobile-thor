package io.github.mattsays.rommmobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod

class DownloadNotificationModule(reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

    companion object {
        const val CHANNEL_ID = "romm_downloads_channel_v2"
        const val CHANNEL_NAME = "ROM Downloads"
        const val CHANNEL_DESC = "Shows real-time progress for game ROM downloads"
    }

    init {
        createNotificationChannel()
    }

    override fun getName(): String {
        return "DownloadNotification"
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                reactApplicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (notificationManager != null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = CHANNEL_DESC
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                reactApplicationContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun getContentIntent(id: Int): PendingIntent {
        val intent = Intent(reactApplicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(reactApplicationContext, id, intent, flags)
    }

    @ReactMethod
    fun showProgress(
        id: Double,
        title: String,
        message: String,
        progress: Double,
        max: Double,
        indeterminate: Boolean
    ) {
        if (!hasNotificationPermission()) return

        try {
            val notifId = id.toInt()
            val maxInt = if (max <= 0) 100 else max.toInt()
            val progInt = progress.toInt().coerceIn(0, maxInt)

            val builder = NotificationCompat.Builder(reactApplicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(message)
                .setProgress(maxInt, progInt, indeterminate)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(getContentIntent(notifId))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            val manager = NotificationManagerCompat.from(reactApplicationContext)
            manager.notify(notifId, builder.build())
        } catch (e: Throwable) {
            android.util.Log.e("DownloadNotification", "Failed to show progress notification", e)
        }
    }

    @ReactMethod
    fun showCompleted(id: Double, title: String, message: String) {
        if (!hasNotificationPermission()) return

        try {
            val notifId = id.toInt()
            val builder = NotificationCompat.Builder(reactApplicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(message)
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(getContentIntent(notifId))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            val manager = NotificationManagerCompat.from(reactApplicationContext)
            manager.notify(notifId, builder.build())
        } catch (e: Throwable) {
            android.util.Log.e("DownloadNotification", "Failed to show complete notification", e)
        }
    }

    @ReactMethod
    fun showFailed(id: Double, title: String, message: String) {
        if (!hasNotificationPermission()) return

        try {
            val notifId = id.toInt()
            val builder = NotificationCompat.Builder(reactApplicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(title)
                .setContentText(message)
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(getContentIntent(notifId))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            val manager = NotificationManagerCompat.from(reactApplicationContext)
            manager.notify(notifId, builder.build())
        } catch (e: Throwable) {
            android.util.Log.e("DownloadNotification", "Failed to show failure notification", e)
        }
    }

    @ReactMethod
    fun cancel(id: Double) {
        try {
            val notifId = id.toInt()
            val manager = NotificationManagerCompat.from(reactApplicationContext)
            manager.cancel(notifId)
        } catch (e: Throwable) {
            android.util.Log.e("DownloadNotification", "Failed to cancel notification", e)
        }
    }

    @ReactMethod
    fun cancelAll() {
        try {
            val manager = NotificationManagerCompat.from(reactApplicationContext)
            manager.cancelAll()
        } catch (e: Throwable) {
            android.util.Log.e("DownloadNotification", "Failed to cancel all notifications", e)
        }
    }

    @ReactMethod
    fun getBatteryStatus(promise: Promise) {
        try {
            val intentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val batteryStatus = reactApplicationContext.registerReceiver(null, intentFilter)
            val rawLevel = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val level = if (rawLevel >= 0 && scale > 0) ((rawLevel.toFloat() / scale.toFloat()) * 100).toInt() else rawLevel
            val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val map = Arguments.createMap().apply {
                putInt("level", level)
                putBoolean("isCharging", isCharging)
            }
            promise.resolve(map)
        } catch (e: Throwable) {
            promise.reject("BATTERY_ERROR", e.message, e)
        }
    }

    private var audioManager: android.media.AudioManager? = null

    @ReactMethod
    fun playSoundEffect(effectType: String) {
        try {
            if (audioManager == null) {
                audioManager = reactApplicationContext.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            }
            val fx = when (effectType) {
                "complete", "chime", "success" -> {
                    try {
                        val toneGen = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 85)
                        toneGen.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 180)
                    } catch (e: Throwable) {}
                    return
                }
                "select", "confirm" -> android.media.AudioManager.FX_KEYPRESS_STANDARD
                "back" -> android.media.AudioManager.FX_KEYPRESS_RETURN
                "delete" -> android.media.AudioManager.FX_KEYPRESS_DELETE
                "tab", "swap" -> android.media.AudioManager.FX_KEYPRESS_SPACEBAR
                else -> android.media.AudioManager.FX_KEY_CLICK
            }
            audioManager?.playSoundEffect(fx)
        } catch (e: Throwable) {
            // Ignore sound error
        }
    }

    @ReactMethod
    fun hasManageStoragePermission(promise: Promise) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            promise.resolve(android.os.Environment.isExternalStorageManager())
        } else {
            promise.resolve(true)
        }
    }

    @ReactMethod
    fun openManageStorageSettings(promise: Promise) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val uri = android.net.Uri.parse("package:" + reactApplicationContext.packageName)
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                reactApplicationContext.startActivity(intent)
                promise.resolve(true)
            } else {
                promise.resolve(false)
            }
        } catch (e: Exception) {
            try {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                reactApplicationContext.startActivity(intent)
                promise.resolve(true)
            } catch (err: Exception) {
                promise.reject("ERR_SETTINGS", err.message)
            }
        }
    }
}
