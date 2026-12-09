package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.notifications.ProfitEarnNotificationHelper
import com.example.data.preferences.AlertHistoryItem
import com.example.data.preferences.AlertSettings
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.ProfitEarnThemeExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsCenterSheet(
    settings: AlertSettings,
    history: List<AlertHistoryItem>,
    watchedIpoCount: Int,
    hasNotificationPermission: Boolean,
    isScanningNow: Boolean,
    onDismiss: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleIpoOpenAlerts: (Boolean) -> Unit,
    onToggleIpoCloseAlerts: (Boolean) -> Unit,
    onToggleWatchlistOnly: (Boolean) -> Unit,
    onToggleFiiAlerts: (Boolean) -> Unit,
    onSelectFiiThreshold: (Int) -> Unit,
    onSelectIntervalHours: (Long) -> Unit,
    onScanLiveAlertsNow: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenAlertTarget: (AlertHistoryItem) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = ProfitEarnThemeExtras.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = "Alerts Center",
                    tint = extended.bullish,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Push Alerts & Watchlist Radar",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Automated background checks for IPO dates & NSE FII flows",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("alerts_sheet_close")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Alerts Center")
                }
            }

            // Runtime Notification Permission Card (Android 13+)
            if (!hasNotificationPermission) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = extended.cautionContainer.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, extended.caution.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notification_permission_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = "Permission required",
                                tint = extended.caution,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Allow Push Notifications",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Grant notification permission so ProfitEarn can send live IPO open/close reminders and NSE FII flow updates to your status bar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onRequestNotificationPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = extended.bullish),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("grant_notifications_button")
                        ) {
                            Text("Enable Push Notifications")
                        }
                    }
                }
            }

            // 1. IPO Open & Close Alerts Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.RocketLaunch,
                            contentDescription = "IPO Alerts",
                            tint = extended.bullish,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "IPO Open & Close Date Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    AlertToggleRow(
                        title = "IPO Opening Reminders",
                        subtitle = "Alert when an IPO opens today or opens tomorrow (IST)",
                        checked = settings.ipoOpenAlertsEnabled,
                        onCheckedChange = onToggleIpoOpenAlerts,
                        testTag = "toggle_ipo_open_alerts"
                    )

                    AlertToggleRow(
                        title = "Closing Day Final-Call Alerts",
                        subtitle = "Alert on the final day of bidding with live subscription & GMP",
                        checked = settings.ipoCloseAlertsEnabled,
                        onCheckedChange = onToggleIpoCloseAlerts,
                        testTag = "toggle_ipo_close_alerts"
                    )

                    HorizontalDivider(color = extended.cardBorder)

                    Text(
                        text = "IPO Alert Scope",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = settings.watchlistOnlyIpoAlerts,
                            onClick = { onToggleWatchlistOnly(true) },
                            label = {
                                Text(
                                    text = "Watchlist Only ($watchedIpoCount)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.bullishContainer,
                                selectedLabelColor = extended.bullish
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scope_watchlist_only")
                        )
                        FilterChip(
                            selected = !settings.watchlistOnlyIpoAlerts,
                            onClick = { onToggleWatchlistOnly(false) },
                            label = {
                                Text(
                                    text = "All Live IPOs",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.bullishContainer,
                                selectedLabelColor = extended.bullish
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scope_all_ipos")
                        )
                    }
                }
            }

            // 2. FII / DII Market Flow Alerts Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalance,
                            contentDescription = "FII Flow Alerts",
                            tint = extended.intelligence,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "FII / DII Market Flow Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    AlertToggleRow(
                        title = "NSE Provisional FII Flow Push",
                        subtitle = "Notify when daily FII/FPI cash buying or selling updates",
                        checked = settings.fiiFlowAlertsEnabled,
                        onCheckedChange = onToggleFiiAlerts,
                        testTag = "toggle_fii_flow_alerts"
                    )

                    Text(
                        text = "Minimum FII Net Move Trigger",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val thresholds = listOf(0 to "Any", 500 to "₹500 Cr+", 1000 to "₹1,000 Cr+", 2500 to "₹2,500 Cr+", 5000 to "₹5,000 Cr+")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        thresholds.forEach { (value, label) ->
                            FilterChip(
                                selected = settings.fiiThresholdCrores == value,
                                onClick = { onSelectFiiThreshold(value) },
                                enabled = settings.fiiFlowAlertsEnabled,
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extended.intelligenceContainer,
                                    selectedLabelColor = extended.intelligence
                                ),
                                modifier = Modifier.testTag("fii_threshold_$value")
                            )
                        }
                    }
                }
            }

            // 3. Background Sync Cadence & Manual Check
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Background Check Frequency",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1L to "Every 1h", 3L to "Every 3h", 6L to "Every 6h").forEach { (hrs, label) ->
                            FilterChip(
                                selected = settings.syncIntervalHours == hrs,
                                onClick = { onSelectIntervalHours(hrs) },
                                enabled = settings.anyAlertsEnabled,
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("alert_interval_${hrs}h")
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onScanLiveAlertsNow,
                        enabled = !isScanningNow && settings.anyAlertsEnabled,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_live_alerts_now_button")
                    ) {
                        if (isScanningNow) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Scanning Live IPOs & NSE FII Flows…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Check Live IPO & FII Alerts Now")
                        }
                    }
                }
            }

            // 4. Recent Alerts Inbox
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Alerts (${history.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Clear")
                    }
                }
            }

            if (history.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No alerts triggered yet. Bookmark IPOs in your watchlist or switch to 'All Live IPOs', then tap 'Check Live IPO & FII Alerts Now'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                history.forEach { alert ->
                    val isFii = alert.targetTab == ProfitEarnNotificationHelper.TAB_FII_RADAR
                    val accent = when (alert.category) {
                        "IPO_CLOSE" -> extended.caution
                        "FII_FLOW" -> extended.intelligence
                        else -> extended.bullish
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extended.elevatedCard,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onOpenAlertTarget(alert)
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isFii) "FII FLOW" else if (alert.category == "IPO_CLOSE") "CLOSING TODAY" else "IPO SCHEDULE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Text(
                                    text = formatTimestampShort(alert.timestampMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = alert.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun AlertToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val extended = ProfitEarnThemeExtras.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = extended.bullish
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
