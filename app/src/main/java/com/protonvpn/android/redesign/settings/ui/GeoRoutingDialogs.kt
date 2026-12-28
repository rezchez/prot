/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.redesign.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.protonvpn.android.base.ui.ProtonSwitch
import com.protonvpn.android.utils.GeoRoutingManager
import kotlinx.coroutines.launch
import me.proton.core.compose.theme.ProtonTheme
import me.proton.core.compose.theme.captionWeak
import me.proton.core.compose.theme.defaultNorm
import me.proton.core.compose.theme.defaultSmallWeak
import me.proton.core.compose.theme.headlineSmall

@Composable
fun GeoIpConfigDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by GeoRoutingManager.state.collectAsStateWithLifecycle()
    var customCidrsText by remember { mutableStateOf(state.customCidrs) }

    LaunchedEffect(Unit) {
        GeoRoutingManager.initialize(context)
        customCidrsText = GeoRoutingManager.state.value.customCidrs
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ProtonTheme.colors.backgroundNorm,
        titleContentColor = ProtonTheme.colors.textNorm,
        textContentColor = ProtonTheme.colors.textNorm,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = "GeoIP ایران",
                style = ProtonTheme.typography.headlineSmall,
                color = ProtonTheme.colors.textNorm
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "عبور مستقیم رنج‌های IP ایران",
                            style = ProtonTheme.typography.defaultNorm,
                            color = ProtonTheme.colors.textNorm,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${state.geoIpCidrCount} رنج IPv4 فعال",
                            style = ProtonTheme.typography.captionWeak,
                            color = if (state.isGeoIpEnabled) {
                                ProtonTheme.colors.notificationSuccess
                            } else {
                                ProtonTheme.colors.textWeak
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ProtonSwitch(
                        checked = state.isGeoIpEnabled,
                        onCheckedChange = { GeoRoutingManager.setGeoIpEnabled(context, it) }
                    )
                }

                Text(
                    text = "با فعال بودن این گزینه، تمام ترافیک به مقصد آدرس‌های IP ایران بدون عبور از VPN (به‌صورت مستقیم) ارسال می‌شود. برای اعمال روی اتصال فعلی، یک‌بار قطع و وصل کنید.",
                    style = ProtonTheme.typography.captionWeak,
                    color = ProtonTheme.colors.textHint
                )

                HorizontalDivider(color = ProtonTheme.colors.separatorNorm)

                Button(
                    onClick = {
                        scope.launch {
                            GeoRoutingManager.updateGeoIpFromRemote(context)
                        }
                    },
                    enabled = !state.isUpdatingGeoIp,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ProtonTheme.colors.brandNorm
                    )
                ) {
                    if (state.isUpdatingGeoIp) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ProtonTheme.colors.textInverted
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("در حال دریافت...")
                    } else {
                        Text("به‌روزرسانی آنلاین GeoIP ایران")
                    }
                }

                if (!state.geoIpStatusMessage.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ProtonTheme.colors.backgroundSecondary)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = state.geoIpStatusMessage.orEmpty(),
                            style = ProtonTheme.typography.captionWeak,
                            color = ProtonTheme.colors.textNorm
                        )
                    }
                }

                OutlinedTextField(
                    value = customCidrsText,
                    onValueChange = { customCidrsText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ProtonTheme.colors.textNorm,
                        unfocusedTextColor = ProtonTheme.colors.textNorm,
                        focusedBorderColor = ProtonTheme.colors.brandNorm,
                        unfocusedBorderColor = ProtonTheme.colors.separatorNorm,
                        focusedLabelColor = ProtonTheme.colors.brandNorm,
                        unfocusedLabelColor = ProtonTheme.colors.textWeak,
                        focusedPlaceholderColor = ProtonTheme.colors.textHint,
                        unfocusedPlaceholderColor = ProtonTheme.colors.textHint,
                        cursorColor = ProtonTheme.colors.brandNorm
                    ),
                    label = { Text("رنج‌های CIDR دلخواه (هر خط یکی)") },
                    placeholder = {
                        Text(
                            text = "مثال:\n185.143.232.0/22\n5.160.0.0/12",
                            style = ProtonTheme.typography.defaultSmallWeak
                        )
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    GeoRoutingManager.setCustomCidrs(context, customCidrsText)
                    onDismiss()
                }
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن")
            }
        }
    )
}

@Composable
fun GeoSiteConfigDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by GeoRoutingManager.state.collectAsStateWithLifecycle()
    var customDomainsText by remember { mutableStateOf(state.customDomains) }

    LaunchedEffect(Unit) {
        GeoRoutingManager.initialize(context)
        customDomainsText = GeoRoutingManager.state.value.customDomains
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ProtonTheme.colors.backgroundNorm,
        titleContentColor = ProtonTheme.colors.textNorm,
        textContentColor = ProtonTheme.colors.textNorm,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = "GeoSite ایران",
                style = ProtonTheme.typography.headlineSmall,
                color = ProtonTheme.colors.textNorm
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "عبور مستقیم دامنه‌های ایرانی",
                            style = ProtonTheme.typography.defaultNorm,
                            color = ProtonTheme.colors.textNorm,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${state.geoSiteDomainCount} دامنه • ${state.geoSiteResolvedIpCount} IP کش‌شده",
                            style = ProtonTheme.typography.captionWeak,
                            color = if (state.isGeoSiteEnabled) {
                                ProtonTheme.colors.notificationSuccess
                            } else {
                                ProtonTheme.colors.textWeak
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ProtonSwitch(
                        checked = state.isGeoSiteEnabled,
                        onCheckedChange = { GeoRoutingManager.setGeoSiteEnabled(context, it) }
                    )
                }

                Text(
                    text = "مبتنی بر لیست رسمی Chocolate4U/Iran-v2ray-rules (بیش از ۴۱٬۰۰۰ دامنه ایرانی + تمام ‎.ir و دامنه‌های دلخواه). با زدن دکمه زیر لیست به‌روز شده و IP سرویس‌های اصلی برای عبور مستقیم در تونل VPN کش می‌شود.",
                    style = ProtonTheme.typography.captionWeak,
                    color = ProtonTheme.colors.textHint
                )

                HorizontalDivider(color = ProtonTheme.colors.separatorNorm)

                Button(
                    onClick = {
                        scope.launch {
                            GeoRoutingManager.setCustomDomains(context, customDomainsText)
                            GeoRoutingManager.resolveAndCacheGeoSiteDomains(context)
                        }
                    },
                    enabled = !state.isUpdatingGeoSite,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ProtonTheme.colors.brandNorm
                    )
                ) {
                    if (state.isUpdatingGeoSite) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ProtonTheme.colors.textInverted
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("در حال Resolve...")
                    } else {
                        Text("به‌روزرسانی و Resolve دامنه‌ها")
                    }
                }

                if (!state.geoSiteStatusMessage.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ProtonTheme.colors.backgroundSecondary)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = state.geoSiteStatusMessage.orEmpty(),
                            style = ProtonTheme.typography.captionWeak,
                            color = ProtonTheme.colors.textNorm
                        )
                    }
                }

                OutlinedTextField(
                    value = customDomainsText,
                    onValueChange = { customDomainsText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ProtonTheme.colors.textNorm,
                        unfocusedTextColor = ProtonTheme.colors.textNorm,
                        focusedBorderColor = ProtonTheme.colors.brandNorm,
                        unfocusedBorderColor = ProtonTheme.colors.separatorNorm,
                        focusedLabelColor = ProtonTheme.colors.brandNorm,
                        unfocusedLabelColor = ProtonTheme.colors.textWeak,
                        focusedPlaceholderColor = ProtonTheme.colors.textHint,
                        unfocusedPlaceholderColor = ProtonTheme.colors.textHint,
                        cursorColor = ProtonTheme.colors.brandNorm
                    ),
                    label = { Text("دامنه‌های دلخواه (هر خط یکی)") },
                    placeholder = {
                        Text(
                            text = "مثال:\nexample.com\nmybank.ir",
                            style = ProtonTheme.typography.defaultSmallWeak
                        )
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    GeoRoutingManager.setCustomDomains(context, customDomainsText)
                    onDismiss()
                }
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن")
            }
        }
    )
}
