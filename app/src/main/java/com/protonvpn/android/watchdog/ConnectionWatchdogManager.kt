/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.watchdog

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ConnectionWatchdogState(
    val isEnabled: Boolean = true,
    val consecutiveFailures: Int = 0,
    val sessionReconnectCount: Int = 0,
    val reconnectCount: Int = 0,
    val lastLatencyMs: Long? = null,
    val statusMessage: String = "فعال • در انتظار اتصال VPN"
)

object ConnectionWatchdogManager {

    private const val PREFS_NAME = "connection_watchdog_prefs"
    private const val KEY_ENABLED = "key_enabled"
    private const val KEY_TOTAL_RECONNECT_COUNT = "key_total_reconnect_count"

    private val _state = MutableStateFlow(ConnectionWatchdogState())
    val state: StateFlow<ConnectionWatchdogState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var pendingWatchdogReconnect = false

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val enabled = prefs.getBoolean(KEY_ENABLED, true)
            val totalReconnects = prefs.getInt(KEY_TOTAL_RECONNECT_COUNT, 0).coerceAtLeast(0)
            _state.value = ConnectionWatchdogState(
                isEnabled = enabled,
                reconnectCount = totalReconnects,
                statusMessage = if (enabled) "فعال • در انتظار اتصال VPN" else "غیرفعال"
            )
            initialized = true
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        initialize(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        _state.update {
            it.copy(
                isEnabled = enabled,
                consecutiveFailures = 0,
                statusMessage = if (enabled) "فعال • در انتظار بررسی تونل" else "غیرفعال"
            )
        }
    }

    fun recordProbeSuccess(latencyMs: Long) {
        pendingWatchdogReconnect = false
        _state.update {
            it.copy(
                consecutiveFailures = 0,
                lastLatencyMs = latencyMs,
                statusMessage = "فعال • سالم (${latencyMs}ms)"
            )
        }
    }

    fun recordProbeFailure(failures: Int, maxFailures: Int) {
        _state.update {
            it.copy(
                consecutiveFailures = failures,
                statusMessage = "بررسی مجدد تونل ($failures/$maxFailures)..."
            )
        }
    }

    fun recordAutoReconnect(context: Context? = null) {
        pendingWatchdogReconnect = true
        var newTotal = 0
        _state.update {
            newTotal = it.reconnectCount + 1
            it.copy(
                consecutiveFailures = 0,
                sessionReconnectCount = it.sessionReconnectCount + 1,
                reconnectCount = newTotal,
                statusMessage = "عدم انتقال دیتا تشخیص داده شد • اتصال مجدد خودکار"
            )
        }
        if (context != null) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_TOTAL_RECONNECT_COUNT, newTotal)
                .apply()
        }
    }

    fun recordDisconnected() {
        val preserveSessionCount = pendingWatchdogReconnect
        pendingWatchdogReconnect = false
        _state.update {
            it.copy(
                consecutiveFailures = 0,
                sessionReconnectCount = if (preserveSessionCount) it.sessionReconnectCount else 0,
                lastLatencyMs = null,
                statusMessage = if (it.isEnabled) "فعال • در انتظار اتصال VPN" else "غیرفعال"
            )
        }
    }

    fun recordNoNetwork() {
        _state.update {
            it.copy(
                consecutiveFailures = 0,
                lastLatencyMs = null,
                statusMessage = "بدون شبکه اینترنت گوشی (در حال انتظار)"
            )
        }
    }
}
