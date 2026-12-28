/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.watchdog

import android.content.Context
import android.os.PowerManager
import androidx.core.content.getSystemService
import com.protonvpn.android.logging.LogCategory
import com.protonvpn.android.logging.ProtonLogger
import com.protonvpn.android.vpn.VpnConnectionManager
import com.protonvpn.android.vpn.VpnState
import com.protonvpn.android.vpn.VpnStateMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionWatchdogObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vpnStateMonitor: VpnStateMonitor,
    private val vpnConnectionManager: VpnConnectionManager,
    private val mainScope: CoroutineScope,
) {
    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        ConnectionWatchdogManager.initialize(context)
        mainScope.launch {
            combine(
                vpnStateMonitor.status.map { it.state == VpnState.Connected }.distinctUntilChanged(),
                ConnectionWatchdogManager.state.map { it.isEnabled }.distinctUntilChanged()
            ) { isConnected, isEnabled ->
                isConnected && isEnabled
            }
                .distinctUntilChanged()
                .collectLatest { shouldRun ->
                    if (!shouldRun) {
                        ConnectionWatchdogManager.recordDisconnected()
                        return@collectLatest
                    }

                    // Let tunnel handshake settle after connecting
                    delay(INITIAL_SETTLE_DELAY_MS)
                    var failures = 0
                    var lastReconnectMs = 0L

                    while (isActive) {
                        val isScreenOn = context.getSystemService<PowerManager>()?.isInteractive != false
                        if (!isScreenOn) {
                            delay(NORMAL_INTERVAL_MS)
                            continue
                        }

                        if (!hasUnderlyingNetwork()) {
                            failures = 0
                            ConnectionWatchdogManager.recordNoNetwork()
                            delay(NORMAL_INTERVAL_MS)
                            continue
                        }

                        val latencyMs = probeAnyEndpoint()
                        if (latencyMs != null) {
                            failures = 0
                            ConnectionWatchdogManager.recordProbeSuccess(latencyMs)
                            delay(NORMAL_INTERVAL_MS)
                        } else {
                            failures++
                            ConnectionWatchdogManager.recordProbeFailure(failures, MAX_CONSECUTIVE_FAILURES)
                            val now = System.currentTimeMillis()
                            if (failures >= MAX_CONSECUTIVE_FAILURES && now - lastReconnectMs >= RECONNECT_COOLDOWN_MS) {
                                ProtonLogger.logCustom(
                                    LogCategory.CONN,
                                    "ConnectionWatchdog detected stalled tunnel ($failures failed probes). Triggering auto-reconnect."
                                )
                                ConnectionWatchdogManager.recordAutoReconnect(context)
                                lastReconnectMs = now
                                failures = 0
                                vpnConnectionManager.reconnect("watchdog_stalled_tunnel")
                                delay(RECONNECT_COOLDOWN_MS)
                            } else {
                                delay(RETRY_INTERVAL_MS)
                            }
                        }
                    }
                }
        }
    }

    private fun hasUnderlyingNetwork(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    private suspend fun probeAnyEndpoint(): Long? = withContext(Dispatchers.IO) {
        for ((host, port) in PROBE_ENDPOINTS) {
            val start = System.currentTimeMillis()
            var socket: Socket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
                return@withContext (System.currentTimeMillis() - start).coerceAtLeast(1L)
            } catch (_: Exception) {
                // Try next endpoint
            } finally {
                try { socket?.close() } catch (_: Exception) {}
            }
        }
        null
    }

    companion object {
        private const val INITIAL_SETTLE_DELAY_MS = 10_000L
        private const val NORMAL_INTERVAL_MS = 25_000L
        private const val RETRY_INTERVAL_MS = 5_000L
        private const val RECONNECT_COOLDOWN_MS = 45_000L
        private const val PROBE_TIMEOUT_MS = 3_500
        private const val MAX_CONSECUTIVE_FAILURES = 3

        private val PROBE_ENDPOINTS = listOf(
            "1.1.1.1" to 443,
            "8.8.8.8" to 443,
            "9.9.9.9" to 443
        )
    }
}
