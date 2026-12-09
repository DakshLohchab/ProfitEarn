package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.SavedIpoVerdict
import com.example.data.model.UiState
import com.example.data.model.WatchlistItem
import com.example.ui.components.VerdictPill
import com.example.ui.theme.ProfitEarnThemeExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistAccountSheet(
    userEmail: String?,
    userDisplayName: String?,
    watchlistState: UiState<List<WatchlistItem>>,
    savedVerdictsState: UiState<List<SavedIpoVerdict>>,
    mutedIpoKeys: Set<String>,
    anyAlertsEnabled: Boolean,
    normalizeKey: (String) -> String,
    onToggleIpoAlertMute: (String) -> Unit,
    onOpenAlertsCenter: () -> Unit,
    onDismiss: () -> Unit,
    onOpenIpo: (String) -> Unit,
    onOpenStock: (String) -> Unit,
    onDeleteWatchlist: (String) -> Unit,
    onDeleteVerdict: (String) -> Unit,
    onSignOut: () -> Unit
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.watchlist_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Watchlist")
                }
            }

            // Account Header Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = "Google Account",
                        tint = extended.bullish,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName?.takeIf { it.isNotBlank() } ?: "ProfitEarn Investor",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = userEmail ?: "Cloud Sync Active",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.sign_out_action))
                    }
                }
            }

            // Watchlist Section Header with Push Alerts Shortcut
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cloud Watchlist",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (anyAlertsEnabled) extended.bullishContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (anyAlertsEnabled) extended.bullish.copy(alpha = 0.45f) else extended.cardBorder),
                    modifier = Modifier
                        .clickable {
                            onDismiss()
                            onOpenAlertsCenter()
                        }
                        .testTag("watchlist_manage_alerts_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (anyAlertsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = "Manage Push Alerts",
                            tint = if (anyAlertsEnabled) extended.bullish else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (anyAlertsEnabled) "Alerts On" else "Alerts Off",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (anyAlertsEnabled) extended.bullish else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            when (watchlistState) {
                is UiState.Loading -> Text("Syncing watchlist…", style = MaterialTheme.typography.bodySmall)
                is UiState.Error -> Text(watchlistState.message, style = MaterialTheme.typography.bodySmall, color = extended.bearish)
                is UiState.Success -> {
                    if (watchlistState.data.isEmpty()) {
                        Text(
                            text = "Tap the bookmark icon on any IPO or falling stock to sync it here across devices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        watchlistState.data.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = extended.elevatedCard,
                                border = BorderStroke(1.dp, extended.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        if (item.itemType == "IPO") onOpenIpo(item.name) else onOpenStock(item.symbolOrId)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.itemType} • ${item.name}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${item.subtitle} • ${item.verdictOrChange}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (item.itemType == "IPO") {
                                        val normKey = normalizeKey(item.name)
                                        val isMuted = mutedIpoKeys.contains(normKey)
                                        IconButton(
                                            onClick = { onToggleIpoAlertMute(item.name) },
                                            modifier = Modifier.testTag("watchlist_ipo_alert_toggle_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (isMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                                                contentDescription = if (isMuted) "Enable alerts for ${item.name}" else "Mute alerts for ${item.name}",
                                                tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else extended.bullish
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteWatchlist(item.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove from Watchlist",
                                            tint = extended.bearish
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = extended.cardBorder)

            // Saved IPO Verdicts Section
            Text(
                text = "Saved IPO Decision Verdicts",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            when (savedVerdictsState) {
                is UiState.Loading -> Text("Syncing saved verdicts…", style = MaterialTheme.typography.bodySmall)
                is UiState.Error -> Text(savedVerdictsState.message, style = MaterialTheme.typography.bodySmall, color = extended.bearish)
                is UiState.Success -> {
                    if (savedVerdictsState.data.isEmpty()) {
                        Text(
                            text = "Open any IPO Deep-Dive Decision Engine and tap 'Save Verdict' to store your research in Cloud Firestore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        savedVerdictsState.data.forEach { v ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = extended.elevatedCard,
                                border = BorderStroke(1.dp, extended.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onOpenIpo(v.ipoName)
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = v.ipoName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Score: ${v.score}/100 • Listing: ${v.listingGainVerdict} • LT: ${v.longTermVerdict}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extended.intelligence
                                            )
                                        }
                                        IconButton(onClick = { onDeleteVerdict(v.id) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete Verdict",
                                                tint = extended.bearish
                                            )
                                        }
                                    }
                                    VerdictPill(v.overallVerdict)
                                    Text(
                                        text = v.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
