/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.killswitchperapp

import android.content.Context
import android.content.SharedPreferences

class PerAppKillSwitchPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var protectedPackages: Set<String>
        get() = prefs.getStringSet(KEY_PROTECTED_PACKAGES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_PROTECTED_PACKAGES, value).apply()

    companion object {
        private const val PREFS_NAME = "per_app_kill_switch_prefs"
        private const val KEY_ENABLED = "key_enabled"
        private const val KEY_PROTECTED_PACKAGES = "key_protected_packages"
    }
}
