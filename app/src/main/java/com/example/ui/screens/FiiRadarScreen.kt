package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FiiActiveStockItem
import com.example.data.model.FiiDiiRadarSnapshot
import com.example.data.model.FlowTimeframe
import com.example.data.model.SectorFlowItem
import com.example.data.model.UiState
import com.example.ui.components.ApiKeyNoticeBanner
import com.example.ui.components.CitationChipRow
import com.example.ui.components.DivergingFlowChartCanvas
import com.example.ui.components.GoogleSearchGroundingCard
import com.example.ui.components.ModuleHeaderRow
import com.example.ui.components.SebiDisclaimerFooter
import com.example.ui.components.VerdictPill
import com.example.ui.theme.ProfitEarnThemeExtras

@Composable
fun FiiRadarScreen(
    fiiState: UiState<FiiDiiRadarSnapshot>,
    selectedTimeframe: FlowTimeframe,
    isOpenRouterConfigured: Boolean,
    fiiAlertsEnabled: Boolean,
    fiiThresholdCrores: Int,
    onSelectTimeframe: (FlowTimeframe) -> Unit,
    onOpenAlertsCenter: () -> Unit,
    onRefresh: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val uriHandler = LocalUriHandler.current
    val updatedAt = (fiiState as? UiState.Success)?.data?.updatedAtMs

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModuleHeaderRow(
                title = "International Investors (FII/FPI)",
                subtitle = "Live NSE & Multi-Session Cash Flow Radar in India",
                updatedAtMs = updatedAt,
                isRefreshing = fiiState is UiState.Loading,
                onRefresh = onRefresh,
                testTagPrefix = "fii_radar"
            )
        }

        if (!isOpenRouterConfigured) {
            item { ApiKeyNoticeBanner() }
        }

        // Quick FII Flow Push Alert Trigger Strip
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (fiiAlertsEnabled) extended.intelligenceContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(
                    1.dp,
                    if (fiiAlertsEnabled) extended.intelligence.copy(alpha = 0.45f) else extended.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAlertsCenter() }
                    .testTag("fii_alerts_shortcut_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (fiiAlertsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        contentDescription = "FII Flow Push Alerts",
                        tint = if (fiiAlertsEnabled) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    val thresholdText = if (fiiThresholdCrores <= 0) "any FII move" else "moves ≥ ₹%,d Cr".format(java.util.Locale.US, fiiThresholdCrores)
                    Text(
                        text = if (fiiAlertsEnabled) {
                            "FII Push Alerts Active • Trigger on $thresholdText"
                        } else {
                            "FII Flow Push Alerts Paused • Tap to configure"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (fiiAlertsEnabled) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Configure",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = extended.bullish
                    )
                }
            }
        }

        when (fiiState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = extended.bullish)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Fetching live NSE FII/DII cash flows, multi-day history & FPI sector moves…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = extended.bearishContainer)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(fiiState.message, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val snap = fiiState.data
                val activePeriod = snap.periods.firstOrNull { it.timeframe == selectedTimeframe }
                    ?: snap.periods.firstOrNull()

                if (snap.googleSearchGrounded || snap.googleSearchQueries.isNotEmpty()) {
                    item {
                        GoogleSearchGroundingCard(
                            searchQueries = snap.googleSearchQueries,
                            citations = snap.headlines.filter { it.source.startsWith("Google Search") },
                            compact = true
                        )
                    }
                }

                // FII vs DII Cash Flow Dashboard Card
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "FII vs. DII Cash Flow (₹ Crores)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (activePeriod != null) {
                                    Text(
                                        text = activePeriod.periodLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extended.intelligence
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlowTimeframe.entries.forEach { tf ->
                                    FilterChip(
                                        selected = selectedTimeframe == tf,
                                        onClick = { onSelectTimeframe(tf) },
                                        label = {
                                            Text(tf.label, style = MaterialTheme.typography.labelMedium)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = extended.intelligenceContainer,
                                            selectedLabelColor = extended.intelligence
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fii_timeframe_${tf.name.lowercase()}")
                                    )
                                }
                            }

                            if (activePeriod != null) {
                                if (activePeriod.hasPublishedNumbers) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FlowNetPill(
                                            label = "FII / FPI Net",
                                            crores = activePeriod.fiiNetCrores,
                                            modifier = Modifier.weight(1f)
                                        )
                                        FlowNetPill(
                                            label = "DII Net",
                                            crores = activePeriod.diiNetCrores,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    DivergingFlowChartCanvas(
                                        fiiCrores = activePeriod.fiiNetCrores,
                                        diiCrores = activePeriod.diiNetCrores,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, extended.cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Awaiting Live Exchange ₹ Cr Data",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = extended.caution
                                            )
                                            Text(
                                                text = "Exchange provisional FII/DII cash numbers update after market close (~6:30 PM IST). ProfitEarn never displays fake placeholder figures.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Button(
                                                onClick = onRefresh,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("fii_pending_retry")
                                            ) {
                                                Text("Retry Live Fetch", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = activePeriod.summaryNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Sectors Attracting FII Inflows
                if (snap.inflowSectors.isNotEmpty()) {
                    item {
                        Text(
                            text = "Sectors Attracting Foreign Inflows",
                            style = MaterialTheme.typography.titleLarge,
                            color = extended.bullish
                        )
                    }

                    items(snap.inflowSectors) { sec ->
                        SectorFlowCard(sec, isInflow = true)
                    }
                }

                // Sectors Facing Foreign Outflows
                if (snap.outflowSectors.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Sectors Facing Foreign Outflows",
                            style = MaterialTheme.typography.titleLarge,
                            color = extended.bearish
                        )
                    }

                    items(snap.outflowSectors) { sec ->
                        SectorFlowCard(sec, isInflow = false)
                    }
                }

                // Specific Indian Stocks Witnessing FII Buying / Bulk & Block Deals
                if (snap.activeStocks.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Stocks Seeing FII Buying & Block Deals",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    items(snap.activeStocks) { stock ->
                        FiiActiveStockCard(
                            item = stock,
                            onOpenUrl = {
                                if (stock.citationUrl.startsWith("http")) {
                                    runCatching { uriHandler.openUri(stock.citationUrl) }
                                }
                            }
                        )
                    }
                }

                if (snap.headlines.isNotEmpty()) {
                    item {
                        Text(
                            text = "Live FII/FPI News Sources",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        CitationChipRow(citations = snap.headlines, maxCount = 6)
                    }
                }
            }
        }

        item { SebiDisclaimerFooter() }
    }
}

@Composable
private fun FlowNetPill(
    label: String,
    crores: Double,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val isPositive = crores >= 0.0
    val accent = if (isPositive) extended.bullish else extended.bearish
    val bg = if (isPositive) extended.bullishContainer.copy(alpha = 0.45f) else extended.bearishContainer.copy(alpha = 0.45f)
    val formatted = java.lang.String.format(java.util.Locale.US, "%+,.2f Cr", crores)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "₹$formatted",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectorFlowCard(item: SectorFlowItem, isInflow: Boolean) {
    val extended = ProfitEarnThemeExtras.colors
    val accent = if (isInflow) extended.bullish else extended.bearish

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isInflow) extended.bullishContainer else extended.bearishContainer
            ) {
                Icon(
                    imageVector = if (isInflow) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                    contentDescription = item.direction,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.sector,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = item.estimatedMagnitude,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.driverNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FiiActiveStockCard(
    item: FiiActiveStockItem,
    onOpenUrl: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenUrl() }
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.companyName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                VerdictPill(item.activityType)
            }
            Text(
                text = item.detailNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Source: ${item.source}",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.intelligence
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open source",
                    tint = extended.intelligence,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
