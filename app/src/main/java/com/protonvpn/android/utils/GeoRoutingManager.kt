/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.utils

import android.content.Context
import android.content.SharedPreferences
import inet.ipaddr.IPAddress
import inet.ipaddr.IPAddressString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.Locale

data class GeoRoutingState(
    val isGeoIpEnabled: Boolean = false,
    val isGeoSiteEnabled: Boolean = false,
    val isUpdatingGeoIp: Boolean = false,
    val isUpdatingGeoSite: Boolean = false,
    val geoIpCidrCount: Int = 0,
    val geoSiteDomainCount: Int = 0,
    val geoSiteResolvedIpCount: Int = 0,
    val customCidrs: String = "",
    val customDomains: String = "",
    val geoIpStatusMessage: String? = null,
    val geoSiteStatusMessage: String? = null,
    val lastUpdatedMs: Long = 0L
)

object GeoRoutingManager {

    private const val PREFS_NAME = "geo_routing_prefs"
    private const val KEY_GEOIP_ENABLED = "geoip_enabled"
    private const val KEY_GEOSITE_ENABLED = "geosite_enabled"
    private const val KEY_DOWNLOADED_CIDRS = "downloaded_cidrs"
    private const val KEY_DOWNLOADED_DOMAINS = "downloaded_domains"
    private const val KEY_CUSTOM_CIDRS = "custom_cidrs"
    private const val KEY_CUSTOM_DOMAINS = "custom_domains"
    private const val KEY_CACHED_SITE_IPS = "cached_geosite_ips"
    private const val KEY_LAST_UPDATED_MS = "last_updated_ms"

    private const val IR_GEOIP_URL =
        "https://raw.githubusercontent.com/Chocolate4U/Iran-v2ray-rules/release/text/ir.txt"
    private const val IR_GEOSITE_URL =
        "https://raw.githubusercontent.com/Chocolate4U/Iran-v2ray-rules/release/category-ir.txt"

    val BUILT_IN_IR_DOMAINS: Set<String> = setOf(
        "digikala.com",
        "snapp.ir",
        "snapp.taxi",
        "snappfood.ir",
        "snappmarket.com",
        "aparat.com",
        "filimo.com",
        "namava.ir",
        "telewebion.com",
        "divar.ir",
        "sheypoor.com",
        "torob.com",
        "emalls.ir",
        "basalam.com",
        "bale.ai",
        "eitaa.com",
        "rubika.ir",
        "igap.net",
        "soroush.ir",
        "gap.im",
        "cafebazaar.ir",
        "myket.ir",
        "neshan.org",
        "balad.ir",
        "tapsi.ir",
        "alibaba.ir",
        "mrbilit.com",
        "flytoday.ir",
        "varzesh3.com",
        "zoomit.ir",
        "digiato.com",
        "jobinja.ir",
        "jobvision.ir",
        "irancell.ir",
        "mci.ir",
        "rightel.ir",
        "shatel.ir",
        "asiatech.ir",
        "parsonline.com",
        "arvancloud.ir",
        "arvancloud.com",
        "sotoon.com",
        "zarinpal.com",
        "idpay.ir",
        "shaparak.ir",
        "sadadpsp.ir",
        "mellatbank.ir",
        "bmi.ir",
        "bsi.ir",
        "tejaratbank.ir",
        "refah-bank.ir",
        "banksepah.ir",
        "parsian-bank.ir",
        "pasargad.ir",
        "bpi.ir",
        "blu.ir",
        "blubank.com",
        "wepod.ir",
        "nobitex.ir",
        "wallex.ir",
        "ramzinex.com",
        "exir.io",
        "bitpin.ir",
        "zoodex.ir",
        "okala.com",
        "fidibo.com",
        "taaghche.com",
        "ketabrah.ir"
    )

    private val _state = MutableStateFlow(GeoRoutingState())
    val state: StateFlow<GeoRoutingState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var cachedGeoIpRanges: List<IPAddress> = IranBypassUtils.IRAN_IPV4_RANGES

    @Volatile
    private var cachedGeoSiteIps: List<IPAddress> = emptyList()

    @Volatile
    private var cachedAllDomains: Set<String> = BUILT_IN_IR_DOMAINS

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            val geoIpEnabled = p.getBoolean(KEY_GEOIP_ENABLED, false)
            val geoSiteEnabled = p.getBoolean(KEY_GEOSITE_ENABLED, false)
            val downloadedCidrs = p.getString(KEY_DOWNLOADED_CIDRS, "").orEmpty()
            val downloadedDomains = p.getString(KEY_DOWNLOADED_DOMAINS, "").orEmpty()
            val customCidrs = p.getString(KEY_CUSTOM_CIDRS, "").orEmpty()
            val customDomains = p.getString(KEY_CUSTOM_DOMAINS, "").orEmpty()
            val cachedIpsRaw = p.getString(KEY_CACHED_SITE_IPS, "").orEmpty()
            val lastUpdated = p.getLong(KEY_LAST_UPDATED_MS, 0L)

            val allCidrs = buildCidrList(downloadedCidrs, customCidrs)
            cachedGeoIpRanges = parseIpList(allCidrs)

            cachedAllDomains = buildDomainSet(downloadedDomains, customDomains)
            cachedGeoSiteIps = parseIpList(splitEntries(cachedIpsRaw))

            _state.value = GeoRoutingState(
                isGeoIpEnabled = geoIpEnabled,
                isGeoSiteEnabled = geoSiteEnabled,
                geoIpCidrCount = cachedGeoIpRanges.size,
                geoSiteDomainCount = cachedAllDomains.size,
                geoSiteResolvedIpCount = cachedGeoSiteIps.size,
                customCidrs = customCidrs,
                customDomains = customDomains,
                lastUpdatedMs = lastUpdated
            )
            initialized = true
        }
    }

    fun isGeoIpEnabled(): Boolean = _state.value.isGeoIpEnabled
    fun isGeoSiteEnabled(): Boolean = _state.value.isGeoSiteEnabled

    fun getActiveGeoIpRanges(): List<IPAddress> = cachedGeoIpRanges
    fun getCachedGeoSiteIps(): List<IPAddress> = cachedGeoSiteIps

    fun shouldBypassDomain(host: String): Boolean {
        if (!_state.value.isGeoSiteEnabled) return false
        val clean = IranBypassUtils.cleanHost(host)
        if (clean.isBlank()) return false
        if (IranBypassUtils.isIrDomain(clean)) return true
        val domains = cachedAllDomains
        var candidate = clean
        while (candidate.isNotEmpty()) {
            if (domains.contains(candidate)) return true
            val dotIdx = candidate.indexOf('.')
            if (dotIdx == -1) break
            candidate = candidate.substring(dotIdx + 1)
        }
        return false
    }

    fun setGeoIpEnabled(context: Context, enabled: Boolean) {
        initialize(context)
        prefs(context).edit().putBoolean(KEY_GEOIP_ENABLED, enabled).apply()
        _state.update { it.copy(isGeoIpEnabled = enabled) }
    }

    fun setGeoSiteEnabled(context: Context, enabled: Boolean) {
        initialize(context)
        prefs(context).edit().putBoolean(KEY_GEOSITE_ENABLED, enabled).apply()
        _state.update { it.copy(isGeoSiteEnabled = enabled) }
    }

    fun setCustomCidrs(context: Context, raw: String) {
        initialize(context)
        val p = prefs(context)
        p.edit().putString(KEY_CUSTOM_CIDRS, raw).apply()
        val downloaded = p.getString(KEY_DOWNLOADED_CIDRS, "").orEmpty()
        cachedGeoIpRanges = parseIpList(buildCidrList(downloaded, raw))
        _state.update {
            it.copy(
                customCidrs = raw,
                geoIpCidrCount = cachedGeoIpRanges.size,
                geoIpStatusMessage = "رنج‌های GeoIP ذخیره شد (${cachedGeoIpRanges.size} رنج)"
            )
        }
    }

    fun setCustomDomains(context: Context, raw: String) {
        initialize(context)
        val p = prefs(context)
        p.edit().putString(KEY_CUSTOM_DOMAINS, raw).apply()
        val downloaded = p.getString(KEY_DOWNLOADED_DOMAINS, "").orEmpty()
        cachedAllDomains = buildDomainSet(downloaded, raw)
        _state.update {
            it.copy(
                customDomains = raw,
                geoSiteDomainCount = cachedAllDomains.size,
                geoSiteStatusMessage = "دامنه‌های GeoSite ذخیره شد (${cachedAllDomains.size} دامنه)"
            )
        }
    }

    suspend fun updateGeoIpFromRemote(context: Context): Boolean {
        initialize(context)
        _state.update { it.copy(isUpdatingGeoIp = true, geoIpStatusMessage = "در حال دریافت لیست GeoIP ایران...") }
        return withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(IR_GEOIP_URL)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    requestMethod = "GET"
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    _state.update {
                        it.copy(
                            isUpdatingGeoIp = false,
                            geoIpStatusMessage = "خطای سرور هنگام دریافت GeoIP (HTTP $code)"
                        )
                    }
                    return@withContext false
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }

                val validCidrs = body.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("/") && !it.contains(":") }
                    .filter {
                        val addr = parseSingleIp(it)
                        addr != null && addr.isIPv4 && !addr.isLoopback && !addr.isZero
                    }
                    .distinct()
                    .toList()

                if (validCidrs.size < 20) {
                    _state.update {
                        it.copy(
                            isUpdatingGeoIp = false,
                            geoIpStatusMessage = "خطا: لیست دریافتی معتبر نیست"
                        )
                    }
                    return@withContext false
                }

                val now = System.currentTimeMillis()
                val p = prefs(context)
                val customCidrs = p.getString(KEY_CUSTOM_CIDRS, "").orEmpty()
                val downloadedRaw = validCidrs.joinToString("\n")
                p.edit()
                    .putString(KEY_DOWNLOADED_CIDRS, downloadedRaw)
                    .putLong(KEY_LAST_UPDATED_MS, now)
                    .apply()

                cachedGeoIpRanges = parseIpList(buildCidrList(downloadedRaw, customCidrs))
                _state.update {
                    it.copy(
                        isUpdatingGeoIp = false,
                        geoIpCidrCount = cachedGeoIpRanges.size,
                        lastUpdatedMs = now,
                        geoIpStatusMessage = "GeoIP ایران به‌روزرسانی شد (${cachedGeoIpRanges.size} رنج)"
                    )
                }
                true
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isUpdatingGeoIp = false,
                        geoIpStatusMessage = "خطا در دریافت GeoIP: ${e.message ?: "نامشخص"}"
                    )
                }
                false
            } finally {
                conn?.disconnect()
            }
        }
    }

    suspend fun resolveAndCacheGeoSiteDomains(context: Context): Int {
        initialize(context)
        _state.update {
            it.copy(
                isUpdatingGeoSite = true,
                geoSiteStatusMessage = "در حال دریافت لیست GeoSite از Iran-v2ray-rules و Resolve دامنه‌ها..."
            )
        }
        return withContext(Dispatchers.IO) {
            val p = prefs(context)
            var downloadedRaw = p.getString(KEY_DOWNLOADED_DOMAINS, "").orEmpty()
            var downloadedOk = false

            var conn: HttpURLConnection? = null
            try {
                conn = (URL(IR_GEOSITE_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    requestMethod = "GET"
                }
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val parsedDomains = body.lineSequence()
                        .map { it.trim().lowercase(Locale.ROOT) }
                        .filter { it.isNotEmpty() && !it.startsWith("#") }
                        .filter { !it.startsWith("regexp:") && !it.startsWith("keyword:") }
                        .map { line ->
                            line.removePrefix("domain:")
                                .removePrefix("full:")
                                .substringBefore(" ")
                                .substringBefore("@")
                                .trim()
                        }
                        .filter { it.contains(".") && !it.contains(":") }
                        .distinct()
                        .toList()
                    if (parsedDomains.size >= 100) {
                        downloadedRaw = parsedDomains.joinToString("\n")
                        p.edit().putString(KEY_DOWNLOADED_DOMAINS, downloadedRaw).apply()
                        downloadedOk = true
                    }
                }
            } catch (_: Exception) {
                // Keep existing downloaded list / built-in fallback
            } finally {
                conn?.disconnect()
            }

            val customRaw = p.getString(KEY_CUSTOM_DOMAINS, "").orEmpty()
            cachedAllDomains = buildDomainSet(downloadedRaw, customRaw)

            // Resolve built-in priority Iranian services + user custom domains for instant VPN tunnel exclusion
            val priorityDomains = buildDomainSet("", customRaw).toList()
            val resolvedSet = linkedSetOf<String>()
            val chunks = priorityDomains.chunked(12)
            for (chunk in chunks) {
                val results = coroutineScope {
                    chunk.map { domain ->
                        async {
                            try {
                                InetAddress.getAllByName(domain)
                                    .mapNotNull { it.hostAddress }
                                    .filter { !it.contains(":") && parseSingleIp(it) != null }
                            } catch (_: Exception) {
                                emptyList()
                            }
                        }
                    }.awaitAll()
                }
                results.forEach { resolvedSet.addAll(it) }
            }

            val now = System.currentTimeMillis()
            val joined = resolvedSet.joinToString("\n")
            p.edit()
                .putString(KEY_CACHED_SITE_IPS, joined)
                .putLong(KEY_LAST_UPDATED_MS, now)
                .apply()

            cachedGeoSiteIps = parseIpList(resolvedSet.toList())
            val sourceNote = if (downloadedOk) "Iran-v2ray-rules" else "لیست داخلی/قبلی"
            _state.update {
                it.copy(
                    isUpdatingGeoSite = false,
                    geoSiteDomainCount = cachedAllDomains.size,
                    geoSiteResolvedIpCount = cachedGeoSiteIps.size,
                    lastUpdatedMs = now,
                    geoSiteStatusMessage = "GeoSite به‌روز شد ($sourceNote): ${cachedAllDomains.size} دامنه • ${cachedGeoSiteIps.size} IP کش‌شده"
                )
            }
            cachedGeoSiteIps.size
        }
    }

    private fun buildCidrList(downloadedRaw: String, customRaw: String): List<String> {
        val result = linkedSetOf<String>()
        result.addAll(IranBypassUtils.IRAN_IPV4_CIDR_STRINGS)
        result.addAll(splitEntries(downloadedRaw))
        result.addAll(splitEntries(customRaw))
        return result.toList()
    }

    private fun buildDomainSet(downloadedRaw: String, customRaw: String): Set<String> {
        val result = linkedSetOf<String>()
        result.addAll(BUILT_IN_IR_DOMAINS)
        if (downloadedRaw.isNotEmpty()) {
            downloadedRaw.lineSequence()
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .forEach { result.add(it) }
        }
        splitEntries(customRaw).forEach { raw ->
            val cleaned = IranBypassUtils.cleanHost(raw)
            if (cleaned.isNotBlank()) result.add(cleaned)
        }
        return result
    }

    private fun splitEntries(raw: String): List<String> =
        raw.split('\n', ',', ';', ' ')
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

    private fun parseIpList(entries: List<String>): List<IPAddress> =
        entries.mapNotNull { parseSingleIp(it) }

    private fun parseSingleIp(entry: String): IPAddress? {
        return try {
            IPAddressString(entry.trim()).address
        } catch (_: Exception) {
            null
        }
    }
}
