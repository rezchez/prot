/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.killswitchperapp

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
class PerAppKillSwitchObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vpnStateMonitor: VpnStateMonitor,
    private val mainScope: CoroutineScope,
) {
    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        PerAppKillSwitchManager.initialize(context)
        mainScope.launch {
            combine(
                vpnStateMonitor.status,
                PerAppKillSwitchManager.state
            ) { status, ksState ->
                Triple(status.state == VpnState.Disabled, ksState.isEnabled, ksState.protectedPackages)
            }
                .distinctUntilChanged()
                .collectLatest { (isDisabled, isEnabled, packages) ->
                    if (isDisabled && isEnabled && packages.isNotEmpty()) {
                        PerAppKillSwitchManager.startBlockhole(context)
                    } else {
                        PerAppKillSwitchManager.stopBlockhole(context)
                    }
                }
        }
    }
}
