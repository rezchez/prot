/*
 * Copyright (c) 2019 Proton AG
 * 
 * This file is part of ProtonVPN.
 * 
 * ProtonVPN is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * ProtonVPN is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with ProtonVPN.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.protonvpn.android.utils

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.PowerManager
import androidx.core.content.getSystemService
import com.protonvpn.android.bus.TrafficUpdate
import com.protonvpn.android.concurrency.VpnDispatcherProvider
import com.protonvpn.android.di.ElapsedRealtimeClock
import com.protonvpn.android.di.WallClock
import com.protonvpn.android.logging.LogCategory
import com.protonvpn.android.logging.ProtonLogger
import com.protonvpn.android.utils.AndroidUtils.registerBroadcastReceiver
import com.protonvpn.android.vpn.VpnState
import com.protonvpn.android.vpn.VpnStateMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

@Singleton
class TrafficMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scope: CoroutineScope,
    dispatcherProvider: VpnDispatcherProvider,
    @ElapsedRealtimeClock private val monotonicClock: () -> Long,
    @WallClock private val wallClock: () -> Long,
    private val vpnStateMonitor: VpnStateMonitor,
) {
    companion object {
        const val TRAFFIC_HISTORY_LENGTH_S = 31L
    }

    val trafficStatus = MutableStateFlow<TrafficUpdate?>(null)

    val trafficHistory = MutableStateFlow<List<TrafficUpdate>>(emptyList())

    private var sessionStart = 0L
    private var sessionDownloaded = 0L
    private var sessionUploaded = 0L
    private var lastTotalDownload = 0L
    private var lastTotalUpload = 0L
    private var lastMonotonicTimestamp = 0L
    private var isSessionActive = false

    private var updateJob: Job? = null

    init {
        scope.launch {
            vpnStateMonitor.status.collect {
                stateChanged(it.state)
            }
        }
        scope.launch {
            vpnStateMonitor.newSessionEvent.collect {
                resetSession()
            }
        }
        scope.launch(dispatcherProvider.Io) {
            registerBroadcastReceivers()
            withContext(dispatcherProvider.Main) {
                // Start job in case state has changed before broadcast receivers were registered.
                if (vpnStateMonitor.state == VpnState.Connected)
                    startUpdateJobIfScreenOn()
            }
        }
    }

    private fun registerBroadcastReceivers() {
        val onOffFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        context.registerBroadcastReceiver(onOffFilter) { intent ->
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    ProtonLogger.logCustom(LogCategory.UI, "Screen off")
                    stopUpdateJob()
                }
                Intent.ACTION_SCREEN_ON -> {
                    ProtonLogger.logCustom(LogCategory.UI, "Screen on")
                    if (vpnStateMonitor.state == VpnState.Connected)
                        startUpdateJob()
                }
            }
        }
    }

    private fun resetSession() {
        lastMonotonicTimestamp = monotonicClock()
        lastTotalDownload = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        lastTotalUpload = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)

        sessionDownloaded = 0L
        sessionUploaded = 0L
        sessionStart = wallClock()
        isSessionActive = true

        trafficStatus.value = TrafficUpdate(0, sessionStart, 0, 0, 0, 0, 0)
        trafficHistory.value = emptyList()
        TotalTrafficTracker.onSessionStarted(context)
    }

    private fun startUpdating() {
        endUpdating(sessionEnded = false)
        if (!isSessionActive) {
            resetSession()
        }
        startUpdateJobIfScreenOn()
    }

    private fun endUpdating(sessionEnded: Boolean) {
        if (sessionEnded && isSessionActive) {
            flushTrafficDelta(updateStatus = false)
            TotalTrafficTracker.onSessionEnded(context)
            isSessionActive = false
        }
        trafficStatus.value = null
        stopUpdateJob()
    }

    private fun startUpdateJobIfScreenOn() {
        if (context.getSystemService<PowerManager>()?.isInteractive != false) {
            startUpdateJob()
        }
    }

    private fun flushTrafficDelta(updateStatus: Boolean) {
        val monotonicTimestamp = monotonicClock()
        val elapsedMillis = monotonicTimestamp - lastMonotonicTimestamp
        val elapsedSeconds = elapsedMillis / 1000f
        if (elapsedSeconds <= 0.0f && updateStatus) return

        val rawTotalDownload = TrafficStats.getTotalRxBytes()
        val rawTotalUpload = TrafficStats.getTotalTxBytes()
        if (rawTotalDownload < 0L || rawTotalUpload < 0L) return

        // Speeds need to be divided by two due to TrafficStats calculating both phone and VPN
        // interfaces which leads to doubled data.
        val downloaded = (rawTotalDownload - lastTotalDownload).coerceAtLeast(0L) / 2
        val uploaded = (rawTotalUpload - lastTotalUpload).coerceAtLeast(0L) / 2
        val downloadSpeed = if (elapsedSeconds > 0.0f) (downloaded / elapsedSeconds).roundToLong() else 0L
        val uploadSpeed = if (elapsedSeconds > 0.0f) (uploaded / elapsedSeconds).roundToLong() else 0L

        sessionDownloaded += downloaded
        sessionUploaded += uploaded
        TotalTrafficTracker.addDelta(
            context = context,
            downloadedDelta = downloaded,
            uploadedDelta = uploaded,
            sessionDownloaded = sessionDownloaded,
            sessionUploaded = sessionUploaded,
            downloadSpeed = downloadSpeed,
            uploadSpeed = uploadSpeed
        )

        if (updateStatus) {
            val sessionTimeSeconds = ((wallClock() - sessionStart) / 1000).toInt()
            val update = TrafficUpdate(
                monotonicTimestamp,
                sessionStart,
                downloadSpeed,
                uploadSpeed,
                sessionDownloaded,
                sessionUploaded,
                sessionTimeSeconds
            )
            trafficStatus.value = update
            trafficHistory.value = (trafficHistory.value!! + update)
                .takeLastWhile {
                    it.monotonicTimestampMs > monotonicTimestamp - TimeUnit.SECONDS.toMillis(
                        TRAFFIC_HISTORY_LENGTH_S
                    )
                }
        }

        lastTotalDownload = rawTotalDownload
        lastTotalUpload = rawTotalUpload
        lastMonotonicTimestamp = monotonicTimestamp
    }

    private fun startUpdateJob() {
        if (updateJob == null) {
            updateJob = scope.launch(Dispatchers.Main) {
                while (true) {
                    flushTrafficDelta(updateStatus = true)
                    delay(1000)
                }
            }
        }
    }

    private fun stopUpdateJob() {
        updateJob?.cancel()
        updateJob = null
        trafficHistory.value = emptyList()
    }

    private fun stateChanged(state: VpnState) {
        if (state == VpnState.Connected)
            startUpdating()
        else
            endUpdating(sessionEnded = true)
    }
}
