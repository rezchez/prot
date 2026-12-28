/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.killswitchperapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.protonvpn.android.R
import com.protonvpn.android.logging.LogCategory
import com.protonvpn.android.logging.ProtonLogger

/**
 * Lightweight local blockhole VpnService used only when Proton VPN is disconnected.
 * Captures traffic exclusively from user-selected IP-sensitive apps via addAllowedApplication
 * and drops it without forwarding, leaving all other apps on normal internet.
 */
class PerAppKillSwitchVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopBlockhole()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val prefs = PerAppKillSwitchPreferences(this)
        val packages = prefs.protectedPackages
        if (!prefs.isEnabled || packages.isEmpty()) {
            stopBlockhole()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            val notification = buildNotification(packages.size)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            ProtonLogger.logCustom(LogCategory.CONN, "PerAppKillSwitch startForeground failed: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        startBlockhole(packages)
        return START_STICKY
    }

    override fun onRevoke() {
        stopBlockhole()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopBlockhole()
        super.onDestroy()
    }

    private fun startBlockhole(packages: Set<String>) {
        stopBlockhole()
        try {
            val builder = Builder()
                .setSession("Per-App Kill Switch")
                .addAddress("10.255.255.1", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("127.0.0.1")
                .addAddress("fd00:255::1", 128)
                .addRoute("::", 0)
                .addDnsServer("::1")

            var addedAny = false
            for (pkg in packages) {
                if (pkg == packageName) continue
                try {
                    builder.addAllowedApplication(pkg)
                    addedAny = true
                } catch (e: Exception) {
                    ProtonLogger.logCustom(LogCategory.CONN, "PerAppKillSwitch skipped $pkg: ${e.message}")
                }
            }

            if (addedAny) {
                vpnInterface = builder.establish()
                val active = vpnInterface != null
                PerAppKillSwitchManager.setBlockingActive(active)
                if (!active) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            } else {
                PerAppKillSwitchManager.setBlockingActive(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } catch (e: Exception) {
            ProtonLogger.logCustom(LogCategory.CONN, "PerAppKillSwitch failed to establish: ${e.message}")
            PerAppKillSwitchManager.setBlockingActive(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopBlockhole() {
        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        }
        vpnInterface = null
        PerAppKillSwitchManager.setBlockingActive(false)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Per-App Kill Switch",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Blocks selected apps from using internet while VPN is disconnected"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(appCount: Int): Notification {
        val stopIntent = Intent(this, PerAppKillSwitchVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val pStopIntent = PendingIntent.getService(
            this,
            10,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_status_information)
            .setContentTitle("Per-App Kill Switch Active")
            .setContentText("Blocking internet for $appCount protected app(s) while VPN is disconnected")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", pStopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.protonvpn.android.killswitchperapp.START"
        const val ACTION_STOP = "com.protonvpn.android.killswitchperapp.STOP"
        private const val CHANNEL_ID = "com.protonvpn.android.per_app_kill_switch"
        private const val NOTIFICATION_ID = 10909
    }
}
