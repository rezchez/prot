/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.redesign.home_screen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.protonvpn.android.utils.TotalTrafficTracker
import com.protonvpn.android.watchdog.ConnectionWatchdogManager
import me.proton.core.compose.theme.ProtonTheme
import me.proton.core.compose.theme.captionWeak

@Composable
fun TotalTrafficBanner(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        TotalTrafficTracker.initialize(context)
        ConnectionWatchdogManager.initialize(context)
    }
    val trafficState by TotalTrafficTracker.state.collectAsStateWithLifecycle()
    val watchdogState by ConnectionWatchdogManager.state.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ProtonTheme.colors.backgroundSecondary.copy(alpha = 0.92f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "مصرف کل VPN",
                style = ProtonTheme.typography.captionMedium,
                color = ProtonTheme.colors.textWeak,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "↓ ${TotalTrafficTracker.formatBytes(trafficState.totalDownloadBytes)}",
                    style = ProtonTheme.typography.captionMedium,
                    color = ProtonTheme.colors.notificationSuccess,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "↑ ${TotalTrafficTracker.formatBytes(trafficState.totalUploadBytes)}",
                    style = ProtonTheme.typography.captionMedium,
                    color = ProtonTheme.colors.brandNorm,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        if (trafficState.isConnected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "اتصال فعلی",
                    style = ProtonTheme.typography.captionWeak,
                    color = ProtonTheme.colors.textHint
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "↓ ${TotalTrafficTracker.formatBytes(trafficState.sessionDownloadBytes)}",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textWeak
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "↑ ${TotalTrafficTracker.formatBytes(trafficState.sessionUploadBytes)}",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textWeak
                    )
                }
            }
        }
        if (watchdogState.sessionReconnectCount > 0 || watchdogState.reconnectCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "احیای Watchdog",
                    style = ProtonTheme.typography.captionWeak,
                    color = ProtonTheme.colors.textHint
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (trafficState.isConnected && watchdogState.sessionReconnectCount > 0) {
                        Text(
                            text = "فعلی: ${watchdogState.sessionReconnectCount}",
                            style = ProtonTheme.typography.captionWeak,
                            color = ProtonTheme.colors.brandNorm,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Text(
                        text = "کل: ${watchdogState.reconnectCount}",
                        style = ProtonTheme.typography.captionWeak,
                        color = ProtonTheme.colors.textWeak
                    )
                }
            }
        }
    }
}
