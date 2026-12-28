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
        // North & South America
        CountryGeoInfo("US", "America/New_York", 40.7128, -74.0060),
        CountryGeoInfo("CA", "America/Toronto", 43.6532, -79.3832),
        CountryGeoInfo("MX", "America/Mexico_City", 19.4326, -99.1332),
        CountryGeoInfo("BR", "America/Sao_Paulo", -23.5505, -46.6333),
        CountryGeoInfo("AR", "America/Argentina/Buenos_Aires", -34.6037, -58.3816),
        CountryGeoInfo("CL", "America/Santiago", -33.4489, -70.6693),
        CountryGeoInfo("CO", "America/Bogota", 4.7110, -74.0721),
        CountryGeoInfo("PE", "America/Lima", -12.0464, -77.0428),
        // Europe
        CountryGeoInfo("GB", "Europe/London", 51.5074, -0.1278),
        CountryGeoInfo("UK", "Europe/London", 51.5074, -0.1278),
        CountryGeoInfo("IE", "Europe/Dublin", 53.3498, -6.2603),
        CountryGeoInfo("DE", "Europe/Berlin", 52.5200, 13.4050),
        CountryGeoInfo("NL", "Europe/Amsterdam", 52.3676, 4.9041),
        CountryGeoInfo("CH", "Europe/Zurich", 47.3769, 8.5417),
        CountryGeoInfo("FR", "Europe/Paris", 48.8566, 2.3522),
        CountryGeoInfo("SE", "Europe/Stockholm", 59.3293, 18.0686),
        CountryGeoInfo("NO", "Europe/Oslo", 59.9139, 10.7522),
        CountryGeoInfo("FI", "Europe/Helsinki", 60.1699, 24.9384),
        CountryGeoInfo("DK", "Europe/Copenhagen", 55.6761, 12.5683),
        CountryGeoInfo("IS", "Atlantic/Reykjavik", 64.1466, -21.9426),
        CountryGeoInfo("ES", "Europe/Madrid", 40.4168, -3.7038),
        CountryGeoInfo("PT", "Europe/Lisbon", 38.7223, -9.1393),
        CountryGeoInfo("IT", "Europe/Rome", 41.9028, 12.4964),
        CountryGeoInfo("PL", "Europe/Warsaw", 52.2297, 21.0122),
        CountryGeoInfo("AT", "Europe/Vienna", 48.2082, 16.3738),
        CountryGeoInfo("BE", "Europe/Brussels", 50.8503, 4.3517),
        CountryGeoInfo("LU", "Europe/Luxembourg", 49.6116, 6.1319),
        CountryGeoInfo("CZ", "Europe/Prague", 50.0755, 14.4378),
        CountryGeoInfo("SK", "Europe/Bratislava", 48.1486, 17.1077),
        CountryGeoInfo("HU", "Europe/Budapest", 47.4979, 19.0402),
        CountryGeoInfo("RO", "Europe/Bucharest", 44.4268, 26.1025),
        CountryGeoInfo("BG", "Europe/Sofia", 42.6977, 23.3219),
        CountryGeoInfo("GR", "Europe/Athens", 37.9838, 23.7275),
        CountryGeoInfo("SI", "Europe/Ljubljana", 46.0569, 14.5058),
        CountryGeoInfo("HR", "Europe/Zagreb", 45.8150, 15.9819),
        CountryGeoInfo("RS", "Europe/Belgrade", 44.7866, 20.4489),
        CountryGeoInfo("UA", "Europe/Kyiv", 50.4501, 30.5234),
        CountryGeoInfo("MD", "Europe/Chisinau", 47.0105, 28.8638),
        CountryGeoInfo("EE", "Europe/Tallinn", 59.4370, 24.7536),
        CountryGeoInfo("LV", "Europe/Riga", 56.9496, 24.1052),
        CountryGeoInfo("LT", "Europe/Vilnius", 54.6872, 25.2797),
        // Middle East & Eurasia
        CountryGeoInfo("TR", "Europe/Istanbul", 41.0082, 28.9784),
        CountryGeoInfo("AE", "Asia/Dubai", 25.2048, 55.2708),
        CountryGeoInfo("IL", "Asia/Jerusalem", 31.7683, 35.2137),
        CountryGeoInfo("GE", "Asia/Tbilisi", 41.7151, 44.8271),
        CountryGeoInfo("AM", "Asia/Yerevan", 40.1792, 44.4991),
        CountryGeoInfo("AZ", "Asia/Baku", 40.4093, 49.8671),
        CountryGeoInfo("IR", "Asia/Tehran", 35.6892, 51.3890),
        // Asia-Pacific
        CountryGeoInfo("JP", "Asia/Tokyo", 35.6762, 139.6503),
        CountryGeoInfo("KR", "Asia/Seoul", 37.5665, 126.9780),
        CountryGeoInfo("TW", "Asia/Taipei", 25.0330, 121.5654),
        CountryGeoInfo("HK", "Asia/Hong_Kong", 22.3193, 114.1694),
        CountryGeoInfo("SG", "Asia/Singapore", 1.3521, 103.8198),
        CountryGeoInfo("MY", "Asia/Kuala_Lumpur", 3.1390, 101.6869),
        CountryGeoInfo("ID", "Asia/Jakarta", -6.2088, 106.8456),
        CountryGeoInfo("TH", "Asia/Bangkok", 13.7563, 100.5018),
        CountryGeoInfo("VN", "Asia/Ho_Chi_Minh", 10.8231, 106.6297),
        CountryGeoInfo("PH", "Asia/Manila", 14.5995, 120.9842),
        CountryGeoInfo("IN", "Asia/Kolkata", 28.6139, 77.2090),
        CountryGeoInfo("AU", "Australia/Sydney", -33.8688, 151.2093),
        CountryGeoInfo("NZ", "Pacific/Auckland", -36.8509, 174.7645),
        // Africa
        CountryGeoInfo("ZA", "Africa/Johannesburg", -26.2041, 28.0473),
        CountryGeoInfo("NG", "Africa/Lagos", 6.5244, 3.3792),
        CountryGeoInfo("EG", "Africa/Cairo", 30.0444, 31.2357),
    ).associateBy { it.countryCode }

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = TimeZoneLocationPreferences(context)
        _state.update {
            it.copy(
                isEnabled = prefs.isEnabled,
                activeCountryCode = prefs.lastCountryCode,
                targetTimeZoneId = prefs.lastTimeZoneId,
                statusMessage = if (prefs.isEnabled) "Waiting for VPN server connection" else null
            )
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val prefs = TimeZoneLocationPreferences(context)
        prefs.isEnabled = enabled
        if (!enabled) {
            clearMockLocation(context)
            _state.update {
                TimeZoneLocationState(isEnabled = false)
            }
        } else {
            _state.update {
                it.copy(
                    isEnabled = true,
                    statusMessage = "Waiting for VPN server connection"
                )
            }
        }
    }

    fun getGeoInfo(countryCode: String?): CountryGeoInfo? {
        if (countryCode.isNullOrBlank()) return null
        return countryMap[countryCode.trim().uppercase()]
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
