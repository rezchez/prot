/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.proxysharing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.protonvpn.android.R
import com.protonvpn.android.logging.LogCategory
import com.protonvpn.android.logging.ProtonLogger
import com.protonvpn.android.redesign.app.ui.MainActivity

class ProxySharingService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        if (action == ACTION_STOP) {
            ProtonLogger.logCustom(LogCategory.CONN, "ProxySharingService received STOP action")
            val prefs = ProxySharingPreferences(this)
            prefs.isSharingEnabled = false
            ProxySharingManager.stopServers(this)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (action == ACTION_REPOST) {
            val prefs = ProxySharingPreferences(this)
            if (prefs.isSharingEnabled) {
                try {
                    val notification = buildNotification()
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, notification)
                    startForegroundCompat(notification)
                } catch (e: Exception) {
                    ProtonLogger.logCustom(LogCategory.CONN, "ProxySharingService repost failed: ${e.message}")
                }
            }
            return START_STICKY
        }

        // Start Foreground Notification safely
        try {
            val notification = buildNotification()
            startForegroundCompat(notification)
        } catch (e: Exception) {
            ProtonLogger.logCustom(LogCategory.CONN, "ProxySharingService startForeground failed: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        // Start Servers
        ProxySharingManager.startServers(this)

        return START_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        ProtonLogger.logCustom(LogCategory.CONN, "ProxySharingService onTimeout: startId=$startId type=$fgsType")
        ProxySharingManager.stopServers(this)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseWakeLock()
        ProxySharingManager.stopServers(this)
        ProtonLogger.logCustom(LogCategory.CONN, "ProxySharingService destroyed")
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ProtonVPN:ProxySharingWakeLock")?.apply {
                setReferenceCounted(false)
                acquire(12 * 60 * 60 * 1000L) // 12 hours max safety timeout
            }
        } catch (e: Exception) {
            ProtonLogger.logCustom(LogCategory.CONN, "Failed to acquire WakeLock: ${e.message}")
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) {
                    it.release()
                }
            }
            wakeLock = null
        } catch (_: Exception) {}
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VPN Proxy Sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows status of local LAN VPN and proxy sharing servers"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val prefs = ProxySharingPreferences(this)
        val ip = NetworkUtils.getLocalIpAddress()
        val socksPort = prefs.socksPort
        val httpPort = prefs.httpPort

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pMainIntent = PendingIntent.getActivity(
            this,
            0,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val stopIntent = Intent(this, ProxySharingService::class.java).apply {
            action = ACTION_STOP
        }
        val pStopIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val repostIntent = Intent(this, ProxySharingService::class.java).apply {
            action = ACTION_REPOST
        }
        val pRepostIntent = PendingIntent.getService(
            this,
            2,
            repostIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val title = "VPN Proxy Sharing Active"
        val content = "LAN IP: $ip | SOCKS5: $socksPort | HTTP: $httpPort"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_status_information)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setAutoCancel(false)
            .setDeleteIntent(pRepostIntent)
            .setContentIntent(pMainIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Sharing", pStopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        const val ACTION_START = "com.protonvpn.android.proxysharing.START"
        const val ACTION_STOP = "com.protonvpn.android.proxysharing.STOP"
        const val ACTION_REPOST = "com.protonvpn.android.proxysharing.REPOST"
        private const val CHANNEL_ID = "com.protonvpn.android.proxy_sharing"
        private const val NOTIFICATION_ID = 10808
    }
}
