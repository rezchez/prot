/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.redesign.settings.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.protonvpn.android.base.ui.ProtonSwitch
import com.protonvpn.android.killswitchperapp.PerAppKillSwitchManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.proton.core.compose.theme.ProtonTheme
import me.proton.core.compose.theme.captionWeak
import me.proton.core.compose.theme.defaultNorm
import me.proton.core.compose.theme.defaultSmallWeak
import me.proton.core.compose.theme.headlineSmall

private data class KillSwitchAppItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?
)

@Composable
fun PerAppKillSwitchDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val state by PerAppKillSwitchManager.state.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<KillSwitchAppItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        PerAppKillSwitchManager.initialize(context)
        apps = loadInternetApps(context, state.protectedPackages)
        isLoading = false
    }

    val filteredApps = remember(apps, searchQuery, state.protectedPackages) {
        val query = searchQuery.trim().lowercase()
        apps
            .filter {
                query.isEmpty() ||
                    it.label.lowercase().contains(query) ||
                    it.packageName.lowercase().contains(query)
            }
            .sortedWith(
                compareByDescending<KillSwitchAppItem> { state.protectedPackages.contains(it.packageName) }
                    .thenBy { it.label.lowercase() }
            )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "کیل‌سوییچ به ازای هر برنامه",
                style = ProtonTheme.typography.headlineSmall,
                color = ProtonTheme.colors.textNorm
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "فعال‌سازی کیل‌سوییچ انتخابی",
                            style = ProtonTheme.typography.defaultNorm,
                            color = ProtonTheme.colors.textNorm,
                            fontWeight = FontWeight.Medium
                        )
                        val statusText = when {
                            !state.isEnabled -> "غیرفعال"
                            state.protectedPackages.isEmpty() -> "فعال • هیچ برنامه‌ای انتخاب نشده"
                            state.isBlockingActive -> "در حال مسدودسازی ${state.protectedPackages.size} برنامه"
                            else -> "آماده • ${state.protectedPackages.size} برنامه محافظت‌شده"
                        }
                        Text(
                            text = statusText,
                            style = ProtonTheme.typography.captionWeak,
                            color = when {
                                state.isBlockingActive -> ProtonTheme.colors.notificationSuccess
                                state.isEnabled -> ProtonTheme.colors.brandNorm
                                else -> ProtonTheme.colors.textWeak
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ProtonSwitch(
                        checked = state.isEnabled,
                        onCheckedChange = { enabled ->
                            PerAppKillSwitchManager.setEnabled(context, enabled)
                        }
                    )
                }

                Text(
                    text = "وقتی VPN قطع شود، اینترنت فقط برای برنامه‌های انتخاب‌شده مسدود می‌ماند تا IP واقعی شما لو نرود.",
                    style = ProtonTheme.typography.captionWeak,
                    color = ProtonTheme.colors.textHint
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "جستجوی نام برنامه یا پکیج...",
                            style = ProtonTheme.typography.defaultSmallWeak
                        )
                    }
                )

                HorizontalDivider(color = ProtonTheme.colors.separatorNorm)

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = ProtonTheme.colors.brandNorm
                        )
                    }
                } else if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "برنامه‌ای پیدا نشد",
                            style = ProtonTheme.typography.defaultSmallWeak,
                            color = ProtonTheme.colors.textWeak
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isSelected = state.protectedPackages.contains(app.packageName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) {
                                            ProtonTheme.colors.brandNorm.copy(alpha = 0.08f)
                                        } else {
                                            ProtonTheme.colors.backgroundNorm
                                        }
                                    )
                                    .clickable {
                                        PerAppKillSwitchManager.togglePackage(context, app.packageName)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (app.icon != null) {
                                    Image(
                                        bitmap = app.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(32.dp)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(32.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = ProtonTheme.typography.defaultSmallWeak,
                                        color = ProtonTheme.colors.textNorm,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = ProtonTheme.typography.captionWeak,
                                        color = ProtonTheme.colors.textHint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = {
                                        PerAppKillSwitchManager.togglePackage(context, app.packageName)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "بستن")
            }
        },
        dismissButton = {
            if (state.protectedPackages.isNotEmpty()) {
                TextButton(
                    onClick = { PerAppKillSwitchManager.setProtectedPackages(context, emptySet()) }
                ) {
                    Text(text = "پاک کردن همه (${state.protectedPackages.size})")
                }
            }
        }
    )
}

@Suppress("DEPRECATION")
private suspend fun loadInternetApps(
    context: Context,
    selectedPackages: Set<String>
): List<KillSwitchAppItem> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val selfPackage = context.packageName
    val iconSizePx = (32 * context.resources.displayMetrics.density).toInt().coerceAtLeast(32)
    val packages = try {
        pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
    } catch (_: Exception) {
        emptyList()
    }
    packages
        .asSequence()
        .filter { pkg ->
            pkg.packageName != selfPackage &&
                (pkg.requestedPermissions?.contains(Manifest.permission.INTERNET) == true ||
                    selectedPackages.contains(pkg.packageName))
        }
        .mapNotNull { pkg ->
            val appInfo = pkg.applicationInfo ?: return@mapNotNull null
            val label = try {
                pm.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                pkg.packageName
            }
            val icon = try {
                pm.getApplicationIcon(appInfo).toBitmap(width = iconSizePx, height = iconSizePx).asImageBitmap()
            } catch (_: Exception) {
                null
            }
            KillSwitchAppItem(
                packageName = pkg.packageName,
                label = label,
                icon = icon
            )
        }
        .sortedWith(
            compareByDescending<KillSwitchAppItem> { selectedPackages.contains(it.packageName) }
                .thenBy { it.label.lowercase() }
        )
        .toList()
}
