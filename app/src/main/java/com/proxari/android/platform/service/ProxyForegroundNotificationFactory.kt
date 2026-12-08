package com.proxari.android.platform.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.proxari.android.MainActivity
import com.proxari.android.R

private const val CHANNEL_ID = "proxy_tunnel"

/**
 * Builds and updates the **ongoing** notification required for [ProxyForegroundService] foreground execution.
 *
 * Creates the high-importance channel once in `init`, then supplies [Notification] instances compatible with
 * [Service.startForeground]. Tap opens [MainActivity]; the “Stop” action sends [ProxyForegroundService.ACTION_STOP].
 *
 * @param context Typically the service; used for [NotificationManager], strings, and [PendingIntent] targets.
 */
class ProxyForegroundNotificationFactory(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** Stable id passed to [NotificationManager.notify] and [Service.startForeground]. */
    val notificationId: Int = 123

    init {
        createChannel()
    }

    /**
     * Replaces the foreground notification content while the service stays in the foreground.
     *
     * @param message Short status line shown as the notification body.
     */
    fun notify(message: String) {
        notificationManager.notify(notificationId, build(message))
    }

    /**
     * First notification shown when the service promotes itself to foreground.
     *
     * @param message Initial body text (for example “Proxy service running”).
     */
    fun buildInitial(message: String): Notification = build(message)

    /** Registers the proxy channel if it does not already exist (idempotent on API 26+). */
    private fun createChannel() {
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Proxy Tunnel",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Mobile proxy and SSH tunnel status" }
        )
    }

    /**
     * Assembles a compact ongoing notification with open and stop actions.
     *
     * @param message Body [NotificationCompat.setContentText] value.
     */
    private fun build(message: String): Notification {

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, ProxyForegroundService::class.java).apply { action = ProxyForegroundService.ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_delete, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }
}
