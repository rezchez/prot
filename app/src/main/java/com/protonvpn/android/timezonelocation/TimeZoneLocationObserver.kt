/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.timezonelocation

import android.content.Context
import com.protonvpn.android.vpn.VpnState
import com.protonvpn.android.vpn.VpnStateMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TimeZoneLocationObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vpnStateMonitor: VpnStateMonitor,
    private val mainScope: CoroutineScope,
) {
    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        TimeZoneLocationManager.initialize(context)
        mainScope.launch {
            var wasConnected = false
            combine(
                vpnStateMonitor.status,
                TimeZoneLocationManager.state
            ) { status, tzState ->
                Triple(status.state == VpnState.Connected, status.server?.exitCountry, tzState.isEnabled)
            }
                .distinctUntilChanged()
                .collectLatest { (isConnected, exitCountry, isEnabled) ->
                    if (!isEnabled) {
                        wasConnected = false
                        return@collectLatest
                    }
                    if (isConnected) {
                        wasConnected = true
                        TimeZoneLocationManager.onServerConnected(context, exitCountry)
                    } else if (wasConnected) {
                        wasConnected = false
                        TimeZoneLocationManager.onServerDisconnected(context)
                    }
                }
        }
    }
}
