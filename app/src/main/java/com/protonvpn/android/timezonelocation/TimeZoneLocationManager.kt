/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.timezonelocation

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import com.protonvpn.android.logging.LogCategory
import com.protonvpn.android.logging.ProtonLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.TimeZone

data class CountryGeoInfo(
    val countryCode: String,
    val timeZoneId: String,
    val latitude: Double,
    val longitude: Double
)

data class TimeZoneLocationState(
    val isEnabled: Boolean = false,
    val activeCountryCode: String? = null,
    val targetTimeZoneId: String? = null,
    val mockLocationApplied: Boolean = false,
    val timeZoneApplied: Boolean = false,
    val statusMessage: String? = null
)

object TimeZoneLocationManager {

    private val _state = MutableStateFlow(TimeZoneLocationState())
    val state: StateFlow<TimeZoneLocationState> = _state.asStateFlow()

    private val countryMap: Map<String, CountryGeoInfo> = listOf(
        CountryGeoInfo("US", "America/New_York", 40.7128, -74.0060),
        CountryGeoInfo("GB", "Europe/London", 51.5074, -0.1278),
        CountryGeoInfo("UK", "Europe/London", 51.5074, -0.1278),
        CountryGeoInfo("DE", "Europe/Berlin", 52.5200, 13.4050),
        CountryGeoInfo("NL", "Europe/Amsterdam", 52.3676, 4.9041),
        CountryGeoInfo("CH", "Europe/Zurich", 47.3769, 8.5417),
        CountryGeoInfo("FR", "Europe/Paris", 48.8566, 2.3522),
        CountryGeoInfo("SE", "Europe/Stockholm", 59.3293, 18.0686),
        CountryGeoInfo("NO", "Europe/Oslo", 59.9139, 10.7522),
        CountryGeoInfo("FI", "Europe/Helsinki", 60.1699, 24.9384),
        CountryGeoInfo("ES", "Europe/Madrid", 40.4168, -3.7038),
        CountryGeoInfo("IT", "Europe/Rome", 41.9028, 12.4964),
        CountryGeoInfo("PL", "Europe/Warsaw", 52.2297, 21.0122),
        CountryGeoInfo("AT", "Europe/Vienna", 48.2082, 16.3738),
        CountryGeoInfo("BE", "Europe/Brussels", 50.8503, 4.3517),
        CountryGeoInfo("CA", "America/Toronto", 43.6532, -79.3832),
        CountryGeoInfo("JP", "Asia/Tokyo", 35.6762, 139.6503),
        CountryGeoInfo("SG", "Asia/Singapore", 1.3521, 103.8198),
        CountryGeoInfo("AU", "Australia/Sydney", -33.8688, 151.2093),
        CountryGeoInfo("HK", "Asia/Hong_Kong", 22.3193, 114.1694),
        CountryGeoInfo("TR", "Europe/Istanbul", 41.0082, 28.9784),
        CountryGeoInfo("AE", "Asia/Dubai", 25.2048, 55.2708),
        CountryGeoInfo("RO", "Europe/Bucharest", 44.4268, 26.1025),
        CountryGeoInfo("IR", "Asia/Tehran", 35.6892, 51.3890),
    ).associateBy { it.countryCode }

    fun initialize(context: Context) {
        val prefs = TimeZoneLocationPreferences(context)
        _state.update {
            it.copy(
                isEnabled = prefs.isEnabled,
                activeCountryCode = prefs.lastCountryCode,
                targetTimeZoneId = prefs.lastTimeZoneId
            )
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val prefs = TimeZoneLocationPreferences(context)
        prefs.isEnabled = enabled
        _state.update {
            it.copy(
                isEnabled = enabled,
                statusMessage = if (enabled) "Waiting for VPN server connection" else null
            )
        }
        if (!enabled) {
            clearMockLocation(context)
        }
    }

    fun getGeoInfo(countryCode: String?): CountryGeoInfo? {
        if (countryCode.isNullOrBlank()) return null
        return countryMap[countryCode.uppercase()]
    }

    fun onServerConnected(context: Context, countryCode: String?) {
        val prefs = TimeZoneLocationPreferences(context)
        if (!prefs.isEnabled) return

        val info = getGeoInfo(countryCode) ?: run {
            _state.update {
                it.copy(
                    activeCountryCode = countryCode,
                    targetTimeZoneId = null,
                    mockLocationApplied = false,
                    timeZoneApplied = false,
                    statusMessage = "No timezone/location mapping for $countryCode"
                )
            }
            return
        }

        prefs.lastCountryCode = info.countryCode
        prefs.lastTimeZoneId = info.timeZoneId

        val mockOk = applyMockLocation(context, info.latitude, info.longitude)
        val tzOk = TimeZone.getDefault().id == info.timeZoneId

        _state.update {
            it.copy(
                activeCountryCode = info.countryCode,
                targetTimeZoneId = info.timeZoneId,
                mockLocationApplied = mockOk,
                timeZoneApplied = tzOk,
                statusMessage = buildString {
                    append("Server: ${info.countryCode} (${info.timeZoneId})")
                    if (mockOk) append(" • Mock GPS active")
                    else append(" • Enable mock location in Developer Options")
                    if (!tzOk) append(" • Manual/Shizuku timezone needed")
                }
            )
        }
    }

    fun onServerDisconnected(context: Context) {
        clearMockLocation(context)
        _state.update {
            it.copy(
                mockLocationApplied = false,
                timeZoneApplied = false,
                statusMessage = if (it.isEnabled) "Disconnected" else null
            )
        }
    }

    @Suppress("MissingPermission")
    private fun applyMockLocation(context: Context, lat: Double, lng: Double): Boolean {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return false
            val provider = LocationManager.GPS_PROVIDER
            try {
                lm.removeTestProvider(provider)
            } catch (_: Exception) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                lm.addTestProvider(
                    provider,
                    false,
                    false,
                    false,
                    false,
                    true,
                    true,
                    true,
                    android.location.provider.ProviderProperties.POWER_USAGE_LOW,
                    android.location.provider.ProviderProperties.ACCURACY_FINE
                )
            } else {
                @Suppress("DEPRECATION")
                lm.addTestProvider(
                    provider,
                    false,
                    false,
                    false,
                    false,
                    true,
                    true,
                    true,
                    1,
                    1
                )
            }
            lm.setTestProviderEnabled(provider, true)
            val mockLocation = Location(provider).apply {
                latitude = lat
                longitude = lng
                altitude = 10.0
                accuracy = 5f
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            }
            lm.setTestProviderLocation(provider, mockLocation)
            true
        } catch (e: SecurityException) {
            ProtonLogger.logCustom(LogCategory.SETTINGS, "Mock location permission not granted: ${e.message}")
            false
        } catch (e: Exception) {
            ProtonLogger.logCustom(LogCategory.SETTINGS, "Failed to apply mock location: ${e.message}")
            false
        }
    }

    private fun clearMockLocation(context: Context) {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            lm.removeTestProvider(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) {
        }
    }
}
