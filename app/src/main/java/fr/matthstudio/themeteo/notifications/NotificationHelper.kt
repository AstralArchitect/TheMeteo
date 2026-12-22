/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.forecastMainActivity.ForecastMainActivity
import fr.matthstudio.themeteo.utilsActivities.LauncherActivity
import fr.matthstudio.themeteo.widget.WidgetUtils

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_VIGILANCE_YELLOW = "channel_vigilance_yellow"
        const val CHANNEL_VIGILANCE_HIGH = "channel_vigilance_high"
        private const val LEGACY_CHANNEL_RAIN = "channel_rain"
        const val CHANNEL_RAIN = "channel_rain_v2"
        const val VIGILANCE_NOTIFICATION_ID = 1001
        const val RAIN_NOTIFICATION_ID = 1002
        const val DEFAULT_RAIN_TIMEOUT_MS = 30 * 60 * 1000L
    }

    init {
        createNotificationChannels()
    }

    fun canPostNotifications(): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun createNotificationChannels() {
        val highVigilanceChannel = NotificationChannel(
            CHANNEL_VIGILANCE_HIGH,
            context.getString(R.string.vigilance_high_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.vigilance_high_channel_description)
        }

        val yellowVigilanceChannel = NotificationChannel(
            CHANNEL_VIGILANCE_YELLOW,
            context.getString(R.string.vigilance_yellow_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.vigilance_yellow_channel_description)
        }

        val rainChannel = NotificationChannel(
            CHANNEL_RAIN,
            context.getString(R.string.rain_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.rain_channel_description)
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_RAIN)
        notificationManager.createNotificationChannel(yellowVigilanceChannel)
        notificationManager.createNotificationChannel(highVigilanceChannel)
        notificationManager.createNotificationChannel(rainChannel)
    }

    fun showVigilanceNotification(
        title: String,
        message: String,
        level: Int,
        location: LocationIdentifier? = null,
        locationKey: String? = null
    ): Boolean {
        if (!canPostNotifications()) return false

        val isHigh = level > 2
        val channelId = if (isHigh) CHANNEL_VIGILANCE_HIGH else CHANNEL_VIGILANCE_YELLOW
        val priority = if (isHigh) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT

        val serializedLoc = location?.let { WidgetUtils.serializeLocation(it) }
        val intent = Intent(context, LauncherActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (serializedLoc != null) {
                putExtra("LOCATION", serializedLoc)
            }
        }
        val tag = "vigilance_${locationKey ?: serializedLoc ?: "default"}"
        val requestCode = tag.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.code_black)
            .setLargeIcon(
                when (level) {
                    2 -> ContextCompat.getDrawable(context, R.drawable.code_yellow)?.toBitmap()
                    3 -> ContextCompat.getDrawable(context, R.drawable.code_orange)?.toBitmap()
                    4 -> ContextCompat.getDrawable(context, R.drawable.code_red)?.toBitmap()
                    else -> ContextCompat.getDrawable(context, R.drawable.code_black)?.toBitmap()
                }
            )
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        return with(NotificationManagerCompat.from(context)) {
            try {
                notify(tag, VIGILANCE_NOTIFICATION_ID, builder.build())
                true
            } catch (e: SecurityException) {
                false
            }
        }
    }

    fun showRainNotification(
        title: String,
        message: String,
        locationKey: String? = null,
        location: LocationIdentifier? = null,
        timeoutAfterMs: Long = DEFAULT_RAIN_TIMEOUT_MS
    ): Boolean {
        if (!canPostNotifications()) return false

        val intent = Intent(context, LauncherActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            val locExtra = when {
                location != null -> WidgetUtils.serializeLocation(location)
                locationKey != null -> locationKey
                else -> null
            }
            if (locExtra != null) {
                putExtra("LOCATION", locExtra)
            }
        }
        val requestCode = locationKey?.hashCode() ?: location?.hashCode() ?: 0
        val pendingIntent = PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = Intent(context, NotificationDismissReceiver::class.java).apply {
            action = NotificationDismissReceiver.ACTION_RAIN_NOTIFICATION_DISMISSED
            if (locationKey != null) {
                putExtra(NotificationDismissReceiver.EXTRA_LOCATION_KEY, locationKey)
            }
        }
        val deleteRequestCode = locationKey?.hashCode() ?: RAIN_NOTIFICATION_ID
        val deletePendingIntent = PendingIntent.getBroadcast(
            context,
            deleteRequestCode,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_RAIN)
            .setSmallIcon(IconCompat.createWithBitmap(WidgetUtils.createRainNotificationIconBitmap()))
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setTimeoutAfter(timeoutAfterMs.coerceAtLeast(60_000L))
            .setContentIntent(pendingIntent)
            .setDeleteIntent(deletePendingIntent)

        return with(NotificationManagerCompat.from(context)) {
            try {
                if (locationKey != null) {
                    // Supprime une éventuelle ancienne notification sans tag
                    cancel(RAIN_NOTIFICATION_ID)
                    notify(locationKey, RAIN_NOTIFICATION_ID, builder.build())
                } else {
                    notify(RAIN_NOTIFICATION_ID, builder.build())
                }
                true
            } catch (e: SecurityException) {
                false
            }
        }
    }

    fun cancelRainNotification(locationKey: String? = null) {
        with(NotificationManagerCompat.from(context)) {
            if (locationKey != null) {
                cancel(locationKey, RAIN_NOTIFICATION_ID)
            } else {
                cancel(RAIN_NOTIFICATION_ID)
            }
        }
    }

    fun cancelStaleRainNotifications(activeTags: Set<String>) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.activeNotifications
            .filter { it.id == RAIN_NOTIFICATION_ID && (it.tag == null || it.tag !in activeTags) }
            .forEach { notificationManager.cancel(it.tag, it.id) }
    }

    fun cancelAllRainNotifications() {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.activeNotifications
            .filter { it.id == RAIN_NOTIFICATION_ID }
            .forEach { notificationManager.cancel(it.tag, it.id) }
        notificationManager.cancel(RAIN_NOTIFICATION_ID)
    }
}
