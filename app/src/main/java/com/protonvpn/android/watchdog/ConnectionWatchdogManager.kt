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
    val reconnectCount: Int = 0,
    val lastLatencyMs: Long? = null,
    val statusMessage: String = "فعال • در انتظار اتصال VPN"
)

object ConnectionWatchdogManager {

    private const val PREFS_NAME = "connection_watchdog_prefs"
    private const val KEY_ENABLED = "key_enabled"

    private val _state = MutableStateFlow(ConnectionWatchdogState())
    val state: StateFlow<ConnectionWatchdogState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val enabled = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true)
            _state.value = ConnectionWatchdogState(
                isEnabled = enabled,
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

    fun recordAutoReconnect() {
        _state.update {
            it.copy(
                consecutiveFailures = 0,
                reconnectCount = it.reconnectCount + 1,
                statusMessage = "عدم انتقال دیتا تشخیص داده شد • اتصال مجدد خودکار"
            )
        }
    }

    fun recordDisconnected() {
        _state.update {
            it.copy(
                consecutiveFailures = 0,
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
