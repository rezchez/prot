/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.killswitchperapp

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PerAppKillSwitchState(
    val isEnabled: Boolean = false,
    val isBlockingActive: Boolean = false,
    val hasVpnPermission: Boolean = true,
    val protectedPackages: Set<String> = emptySet()
)

object PerAppKillSwitchManager {

    private val _state = MutableStateFlow(PerAppKillSwitchState())
    val state: StateFlow<PerAppKillSwitchState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun refreshVpnPermission(context: Context): Boolean {
        val granted = try {
            VpnService.prepare(context) == null
        } catch (_: Exception) {
            false
        }
        _state.update { it.copy(hasVpnPermission = granted) }
        return granted
    }

    fun initialize(context: Context) {
        if (initialized) {
            refreshVpnPermission(context)
            return
        }
        initialized = true
        val prefs = PerAppKillSwitchPreferences(context)
        val granted = try {
            VpnService.prepare(context) == null
        } catch (_: Exception) {
            false
        }
        _state.update {
            it.copy(
                isEnabled = prefs.isEnabled,
                hasVpnPermission = granted,
                protectedPackages = prefs.protectedPackages
            )
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val prefs = PerAppKillSwitchPreferences(context)
        prefs.isEnabled = enabled
        _state.update { it.copy(isEnabled = enabled) }
        if (!enabled) {
            stopBlockhole(context)
        }
    }

    fun setProtectedPackages(context: Context, packages: Set<String>) {
        val prefs = PerAppKillSwitchPreferences(context)
        prefs.protectedPackages = packages
        _state.update { it.copy(protectedPackages = packages) }
    }

    fun togglePackage(context: Context, packageName: String) {
        val current = _state.value.protectedPackages.toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        setProtectedPackages(context, current)
    }

    fun setBlockingActive(active: Boolean) {
        _state.update { it.copy(isBlockingActive = active) }
    }

    fun startBlockhole(context: Context): Boolean {
        val prefs = PerAppKillSwitchPreferences(context)
        if (!prefs.isEnabled || prefs.protectedPackages.isEmpty()) return false
        if (VpnService.prepare(context) != null) {
            // VPN permission not yet granted by user
            return false
        }
        val intent = Intent(context, PerAppKillSwitchVpnService::class.java).apply {
            action = PerAppKillSwitchVpnService.ACTION_START
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stopBlockhole(context: Context) {
        try {
            val intent = Intent(context, PerAppKillSwitchVpnService::class.java)
            context.stopService(intent)
        } catch (_: Exception) {
        }
        setBlockingActive(false)
    }
}
