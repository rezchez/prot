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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.protonvpn.android.base.ui.ProtonSwitch
import com.protonvpn.android.timezonelocation.TimeZoneLocationManager
import me.proton.core.compose.theme.ProtonTheme
import me.proton.core.compose.theme.captionWeak
import me.proton.core.compose.theme.defaultNorm
import me.proton.core.compose.theme.defaultSmallWeak
import me.proton.core.compose.theme.headlineSmall

@Composable
fun TimeZoneLocationDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by TimeZoneLocationManager.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        TimeZoneLocationManager.initialize(context)
        TimeZoneLocationManager.refreshPrerequisites(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                TimeZoneLocationManager.refreshPrerequisites(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val prerequisitesReady = state.isDeveloperOptionsEnabled && state.isMockLocationAllowed

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ProtonTheme.colors.backgroundNorm,
        titleContentColor = ProtonTheme.colors.textNorm,
        textContentColor = ProtonTheme.colors.textNorm,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = "تایم‌زون و موقعیت مکانی",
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
                            text = "فعال‌سازی هماهنگی با سرور",
                            style = ProtonTheme.typography.defaultNorm,
                            color = ProtonTheme.colors.textNorm,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (prerequisitesReady) {
                                "پیش‌نیازها آماده است"
                            } else {
                                "وابسته به فعال بودن Developer Options و Mock Location"
                            },
                            style = ProtonTheme.typography.captionWeak,
                            color = if (prerequisitesReady) {
                                ProtonTheme.colors.notificationSuccess
                            } else {
                                ProtonTheme.colors.notificationError
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ProtonSwitch(
                        checked = state.isEnabled,
                        enabled = prerequisitesReady || state.isEnabled,
                        onCheckedChange = { checked ->
                            TimeZoneLocationManager.setEnabled(context, checked)
                        }
                    )
                }

                HorizontalDivider(color = ProtonTheme.colors.separatorNorm)

                PrerequisiteStatusRow(
                    title = "Developer Options",
                    isReady = state.isDeveloperOptionsEnabled,
                    readyText = "فعال",
                    notReadyText = "غیرفعال (۷ بار روی Build Number بزنید)",
                    actionLabel = if (!state.isDeveloperOptionsEnabled) "باز کردن About Phone" else null,
                    onActionClick = { TimeZoneLocationManager.openDeviceInfoSettings(context) }
                )

                PrerequisiteStatusRow(
                    title = "Mock Location App",
                    isReady = state.isMockLocationAllowed,
                    readyText = "مجوز صادر شده",
                    notReadyText = "این اپ در Select mock location app انتخاب نشده",
                    actionLabel = if (state.isDeveloperOptionsEnabled && !state.isMockLocationAllowed) {
                        "باز کردن Developer Options"
                    } else null,
                    onActionClick = { TimeZoneLocationManager.openDeveloperOptions(context) }
                )

                if (!state.statusMessage.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ProtonTheme.colors.backgroundSecondary)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "وضعیت فعلی",
                            style = ProtonTheme.typography.captionWeak,
                            color = ProtonTheme.colors.textHint,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = state.statusMessage.orEmpty(),
                            style = ProtonTheme.typography.defaultSmallWeak,
                            color = ProtonTheme.colors.textNorm
                        )
                        if (state.activeCountryCode != null && state.targetTimeZoneId != null) {
                            Text(
                                text = "آخرین کشور: ${state.activeCountryCode} • تایم‌زون هدف: ${state.targetTimeZoneId}",
                                style = ProtonTheme.typography.captionWeak,
                                color = ProtonTheme.colors.textWeak
                            )
                        }
                    }
                }

                val targetTz = state.targetTimeZoneId ?: "Europe/Berlin"
                val rootCommand = "su -c \"settings put global auto_time_zone 0 && setprop persist.sys.timezone $targetTz\""

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ProtonTheme.colors.backgroundSecondary)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "آموزش تغییر تایم‌زون سیستم",
                        style = ProtonTheme.typography.captionMedium,
                        color = ProtonTheme.colors.textNorm,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "اندروید به برنامه‌های عادی اجازه تغییر مستقیم تایم‌زون کل سیستم را نمی‌دهد. با فعال کردن Mock GPS موقعیت مکانی تنظیم می‌شود و برای هماهنگ‌سازی تایم‌زون یکی از ۳ روش زیر را انجام دهید:",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textWeak
                    )

                    HorizontalDivider(color = ProtonTheme.colors.separatorNorm)

                    Text(
                        text = "۱. روش دستی (ساده — بدون نیاز به روت)",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textNorm,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "وارد تنظیمات تاریخ و ساعت شوید، گزینه Automatic time zone را خاموش کنید و تایم‌زون را روی $targetTz قرار دهید.",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textWeak
                    )
                    Button(
                        onClick = { TimeZoneLocationManager.openDateSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ProtonTheme.colors.brandNorm
                        )
                    ) {
                        Text(
                            text = "باز کردن تنظیمات تاریخ و ساعت",
                            style = ProtonTheme.typography.captionMedium
                        )
                    }

                    HorizontalDivider(color = ProtonTheme.colors.separatorNorm)

                    Text(
                        text = "۲. روش Shizuku (بدون نیاز به روت)",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textNorm,
                        fontWeight = FontWeight.SemiBold
                    )
                    val shizukuCommand = "settings put global auto_time_zone 0 && service call alarm 3 s16 $targetTz"
                    Text(
                        text = "• برنامه Shizuku را نصب و از طریق Wireless Debugging (در Developer Options) فعال کنید.\n• سپس در Termux یا ابزار متصل به Shizuku (با rish) دستور زیر را اجرا کنید:",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textWeak
                    )
                    Text(
                        text = shizukuCommand,
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textNorm
                    )
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Shizuku TimeZone Command", shizukuCommand))
                            android.widget.Toast.makeText(context, "دستور Shizuku کپی شد", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text(
                            text = "کپی دستور Shizuku",
                            style = ProtonTheme.typography.captionMedium
                        )
                    }

                    HorizontalDivider(color = ProtonTheme.colors.separatorNorm)

                    Text(
                        text = "۳. روش Root (سریع با یک دستور)",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textNorm,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = rootCommand,
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textNorm
                    )
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("TimeZone Command", rootCommand))
                            android.widget.Toast.makeText(context, "دستور کپی شد", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text(
                            text = "کپی دستور Root",
                            style = ProtonTheme.typography.captionMedium
                        )
                    }

                    if (!state.previousTimeZoneId.isNullOrBlank()) {
                        HorizontalDivider(color = ProtonTheme.colors.separatorNorm)
                        val restoreCmd = TimeZoneLocationManager.getRestoreCommand(context)
                        val shizukuRestoreCmd = TimeZoneLocationManager.getShizukuRestoreCommand(context)
                        Text(
                            text = "بازگردانی به تایم‌زون قبلی (${state.previousTimeZoneId}):",
                            style = ProtonTheme.typography.captionWeak,
                            color = ProtonTheme.colors.textNorm,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "پس از قطع اتصال، Mock GPS پاک می‌شود و تایم‌زون به‌صورت خودکار (در صورت دسترسی سیستم، WRITE_SECURE_SETTINGS یا Root) به حالت قبل برگردانده می‌شود.",
                            style = ProtonTheme.typography.captionWeak,
                            color = ProtonTheme.colors.textWeak
                        )
                        Text(
                            text = shizukuRestoreCmd,
                            style = ProtonTheme.typography.captionWeak,
                            color = ProtonTheme.colors.textNorm
                        )
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Shizuku Restore TimeZone Command", shizukuRestoreCmd))
                                android.widget.Toast.makeText(context, "دستور بازگردانی Shizuku کپی شد", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text(
                                text = "کپی دستور بازگردانی Shizuku",
                                style = ProtonTheme.typography.captionMedium
                            )
                        }
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Restore TimeZone Command", restoreCmd))
                                android.widget.Toast.makeText(context, "دستور بازگردانی Root کپی شد", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text(
                                text = "کپی دستور بازگردانی Root",
                                style = ProtonTheme.typography.captionMedium
                            )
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
            TextButton(
                onClick = { TimeZoneLocationManager.refreshPrerequisites(context) }
            ) {
                Text(text = "بررسی مجدد")
            }
        }
    )
}

@Composable
private fun PrerequisiteStatusRow(
    title: String,
    isReady: Boolean,
    readyText: String,
    notReadyText: String,
    actionLabel: String?,
    onActionClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ProtonTheme.colors.backgroundSecondary)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = ProtonTheme.typography.captionMedium,
                color = ProtonTheme.colors.textNorm,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isReady) "✓ $readyText" else "✕ غیرفعال",
                style = ProtonTheme.typography.captionWeak,
                color = if (isReady) {
                    ProtonTheme.colors.notificationSuccess
                } else {
                    ProtonTheme.colors.notificationError
                },
                fontWeight = FontWeight.Medium
            )
        }
        if (!isReady) {
            Text(
                text = notReadyText,
                style = ProtonTheme.typography.captionWeak,
                color = ProtonTheme.colors.textWeak
            )
            if (actionLabel != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Button(
                    onClick = onActionClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ProtonTheme.colors.brandNorm
                    )
                ) {
                    Text(
                        text = actionLabel,
                        style = ProtonTheme.typography.captionMedium
                    )
                }
            }
        }
    }
}
