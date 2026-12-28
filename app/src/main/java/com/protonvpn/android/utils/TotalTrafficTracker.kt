/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.utils

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class TotalTrafficState(
    val totalDownloadBytes: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val sessionDownloadBytes: Long = 0L,
    val sessionUploadBytes: Long = 0L,
    val downloadSpeedBytesPerSec: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val isConnected: Boolean = false
)

object TotalTrafficTracker {

    private const val PREFS_NAME = "proton_total_traffic_prefs"
    private const val KEY_TOTAL_DOWNLOAD = "total_download_bytes"
    private const val KEY_TOTAL_UPLOAD = "total_upload_bytes"
    private const val PERSIST_INTERVAL_MS = 5_000L

    private val _state = MutableStateFlow(TotalTrafficState())
    val state: StateFlow<TotalTrafficState> = _state.asStateFlow()

    @Volatile
    private var initialized = false
    @Volatile
    private var lastPersistTimeMs = 0L

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val totalDown = prefs.getLong(KEY_TOTAL_DOWNLOAD, 0L).coerceAtLeast(0L)
            val totalUp = prefs.getLong(KEY_TOTAL_UPLOAD, 0L).coerceAtLeast(0L)
            _state.update {
                it.copy(
                    totalDownloadBytes = totalDown,
                    totalUploadBytes = totalUp
                )
            }
            initialized = true
        }
    }

    fun onSessionStarted(context: Context) {
        initialize(context)
        _state.update {
            it.copy(
                sessionDownloadBytes = 0L,
                sessionUploadBytes = 0L,
                downloadSpeedBytesPerSec = 0L,
                uploadSpeedBytesPerSec = 0L,
                isConnected = true
            )
        }
    }

    fun addDelta(
        context: Context,
        downloadedDelta: Long,
        uploadedDelta: Long,
        sessionDownloaded: Long,
        sessionUploaded: Long,
        downloadSpeed: Long,
        uploadSpeed: Long
    ) {
        initialize(context)
        val safeDown = downloadedDelta.coerceAtLeast(0L)
        val safeUp = uploadedDelta.coerceAtLeast(0L)
        var newTotalDown = 0L
        var newTotalUp = 0L
        _state.update { current ->
            newTotalDown = current.totalDownloadBytes + safeDown
            newTotalUp = current.totalUploadBytes + safeUp
            current.copy(
                totalDownloadBytes = newTotalDown,
                totalUploadBytes = newTotalUp,
                sessionDownloadBytes = sessionDownloaded.coerceAtLeast(0L),
                sessionUploadBytes = sessionUploaded.coerceAtLeast(0L),
                downloadSpeedBytesPerSec = downloadSpeed.coerceAtLeast(0L),
                uploadSpeedBytesPerSec = uploadSpeed.coerceAtLeast(0L),
                isConnected = true
            )
        }
        val now = System.currentTimeMillis()
        if (now - lastPersistTimeMs >= PERSIST_INTERVAL_MS || (safeDown + safeUp) >= 65_536L) {
            persist(context, newTotalDown, newTotalUp)
            lastPersistTimeMs = now
        }
    }

    fun onSessionEnded(context: Context) {
        initialize(context)
        val current = _state.value
        persist(context, current.totalDownloadBytes, current.totalUploadBytes)
        lastPersistTimeMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                sessionDownloadBytes = 0L,
                sessionUploadBytes = 0L,
                downloadSpeedBytesPerSec = 0L,
                uploadSpeedBytesPerSec = 0L,
                isConnected = false
            )
        }
    }

    fun resetTotals(context: Context) {
        initialize(context)
        persist(context, 0L, 0L)
        _state.update {
            it.copy(
                totalDownloadBytes = 0L,
                totalUploadBytes = 0L
            )
        }
    }

    private fun persist(context: Context, totalDown: Long, totalUp: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_TOTAL_DOWNLOAD, totalDown)
            .putLong(KEY_TOTAL_UPLOAD, totalUp)
            .apply()
    }

    fun formatBytes(bytes: Long): String {
        val value = bytes.coerceAtLeast(0L).toDouble()
        return when {
            value < 1024.0 -> String.format(Locale.US, "%d B", bytes.coerceAtLeast(0L))
            value < 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f KB", value / 1024.0)
            value < 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f MB", value / (1024.0 * 1024.0))
            value < 1024.0 * 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f GB", value / (1024.0 * 1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f TB", value / (1024.0 * 1024.0 * 1024.0 * 1024.0))
        }
    }
}
