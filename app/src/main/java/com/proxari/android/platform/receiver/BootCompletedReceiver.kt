package com.proxari.android.platform.receiver

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.proxari.android.platform.service.ProxyForegroundService

/**
 * Starts [ProxyForegroundService] after the system reports boot completion so the tunnel and proxy can run without
 * opening the app.
 *
 * **Manifest:** declare this receiver with `android:exported="true"` and an `intent-filter` for
 * [Intent.ACTION_BOOT_COMPLETED]. The app must hold [Manifest.permission.RECEIVE_BOOT_COMPLETED].
 */
class BootCompletedReceiver : BroadcastReceiver() {

    /**
     * @param context Used only to deliver the start [Intent]; not stored.
     * @param intent Must carry [Intent.ACTION_BOOT_COMPLETED] to trigger a start.
     */
    override fun onReceive(context: Context, intent: Intent) {

        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ProxyForegroundService.start(context)
        }
    }
}
