/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.timezonelocation

import android.content.Context
import android.content.SharedPreferences

class TimeZoneLocationPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var lastCountryCode: String?
        get() = prefs.getString(KEY_LAST_COUNTRY, null)
        set(value) = prefs.edit().putString(KEY_LAST_COUNTRY, value).apply()

    var lastTimeZoneId: String?
        get() = prefs.getString(KEY_LAST_TIMEZONE, null)
        set(value) = prefs.edit().putString(KEY_LAST_TIMEZONE, value).apply()

    companion object {
        private const val PREFS_NAME = "time_zone_location_prefs"
        private const val KEY_ENABLED = "key_enabled"
        private const val KEY_LAST_COUNTRY = "key_last_country"
        private const val KEY_LAST_TIMEZONE = "key_last_timezone"
    }
}
