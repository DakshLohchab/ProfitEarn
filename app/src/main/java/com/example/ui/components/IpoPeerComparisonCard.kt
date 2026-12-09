package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IpoPeerMetricRow
import com.example.ui.theme.LocalProfitEarnColors
import com.example.ui.theme.TabularMonoStyle
import java.util.Locale

private enum class PeerSortMode(val label: String, val tag: String) {
    DEFAULT("Default", "peer_sort_default"),
    BEST_PE("Best P/E", "peer_sort_pe"),
    TOP_ROE("Top ROE", "peer_sort_roe"),
    LOWEST_DEBT("Lowest Debt", "peer_sort_debt")
}

@Composable
fun IpoPeerComparisonCard(
    ipoName: String,
    peers: List<IpoPeerMetricRow>,
    note: String,
    modifier: Modifier = Modifier
) {
    val extended = LocalProfitEarnColors.current
    var sortMode by remember(peers) { mutableStateOf(PeerSortMode.DEFAULT) }
    var showLegend by remember { mutableStateOf(false) }

    val subjectRow = remember(peers) { peers.firstOrNull { it.isIpoSubject } }
    val listedPeers = remember(peers) { peers.filter { !it.isIpoSubject } }

    val sortedListedPeers = remember(listedPeers, sortMode) {
        when (sortMode) {
            PeerSortMode.DEFAULT -> listedPeers
            PeerSortMode.BEST_PE -> listedPeers.sortedWith(
                compareBy<IpoPeerMetricRow> { it.peRatio == null }
                    .thenBy { it.peRatio ?: Double.MAX_VALUE }
            )
            PeerSortMode.TOP_ROE -> listedPeers.sortedWith(
                compareBy<IpoPeerMetricRow> { it.roePercent == null }
                    .thenByDescending { it.roePercent ?: Double.NEGATIVE_INFINITY }
            )
            PeerSortMode.LOWEST_DEBT -> listedPeers.sortedWith(
                compareBy<IpoPeerMetricRow> { it.debtToEquity == null }
                    .thenBy { it.debtToEquity ?: Double.MAX_VALUE }
            )
        }
    }

    val avgPe = remember(listedPeers) {
        listedPeers.mapNotNull { it.peRatio }.takeIf { it.isNotEmpty() }?.average()
    }
    val avgRoe = remember(listedPeers) {
        listedPeers.mapNotNull { it.roePercent }.takeIf { it.isNotEmpty() }?.average()
    }
    val avgDebt = remember(listedPeers) {
        listedPeers.mapNotNull { it.debtToEquity }.takeIf { it.isNotEmpty() }?.average()
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_peer_comparison_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extended.intelligenceContainer,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CompareArrows,
                            contentDescription = "Peer comparison",
                            tint = extended.intelligence,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Peer Comparison",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "P/E Ratio • ROE (%) • Debt-to-Equity vs listed rivals",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showLegend = !showLegend },
                    modifier = Modifier.testTag("peer_table_help_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = "Explain P/E, ROE, and Debt-to-Equity metrics",
                        tint = if (showLegend) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Expandable Plain-English Metric Guide
            AnimatedVisibility(visible = showLegend) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        LegendMetricLine(
                            term = "P/E Ratio",
                            meaning = "Price paid per ₹1 of annual profit. Lower than rivals often means fairer pricing."
                        )
                        LegendMetricLine(
                            term = "ROE (%)",
                            meaning = "Profit earned per ₹100 of owners' money. 15%+ signals strong business efficiency."
                        )
                        LegendMetricLine(
                            term = "Debt/Eq",
                            meaning = "Company loans vs. its own capital. Under 0.5x is conservative and lower risk."
                        )
                    }
                }
            }

            if (peers.isEmpty()) {
                // Honest Empty State (e.g., early DRHP / TBA issue without RHP valuation disclosures)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ipo_peer_table_empty")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Peer comparison pending",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Listed peer ratios not disclosed yet",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Official P/E, ROE, and Debt-to-Equity benchmarks for $ipoName will appear once the final RHP price band and listed industry peer table are published.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Interactive Sort Chips (only when there are 2+ listed rivals to sort)
                if (listedPeers.size >= 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PeerSortMode.entries.forEach { mode ->
                            val selected = sortMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { sortMode = mode },
                                label = {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extended.intelligenceContainer,
                                    selectedLabelColor = extended.intelligence
                                ),
                                modifier = Modifier.testTag(mode.tag)
                            )
                        }
                    }
                }

                // Comparison Table Surface
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Table Header Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "COMPANY",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.48f)
                            )
                            Text(
                                text = "P/E",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.64f)
                            )
                            Text(
                                text = "ROE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.72f)
                            )
                            Text(
                                text = "DEBT/EQ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.72f)
                            )
                        }

                        // Pinned Subject IPO Row
                        if (subjectRow != null) {
                            PeerMetricTableRow(
                                row = subjectRow,
                                avgPe = avgPe,
                                rowTag = "peer_row_subject",
                                isPinnedSubject = true
                            )
                            if (sortedListedPeers.isNotEmpty()) {
                                HorizontalDivider(color = extended.cardBorder, thickness = 1.dp)
                            }
                        }

                        // Listed Competitor Rows
                        sortedListedPeers.forEachIndexed { idx, row ->
                            PeerMetricTableRow(
                                row = row,
                                avgPe = avgPe,
                                rowTag = "peer_row_$idx",
                                isPinnedSubject = false
                            )
                            if (idx < sortedListedPeers.lastIndex) {
                                HorizontalDivider(
                                    color = extended.cardBorder.copy(alpha = 0.6f),
                                    thickness = 0.5.dp
                                )
                            }
                        }

                        // Computed Listed Peer Average Row
                        if (listedPeers.isNotEmpty() && (avgPe != null || avgRoe != null || avgDebt != null)) {
                            HorizontalDivider(color = extended.cardBorder, thickness = 1.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                                    .testTag("peer_row_average"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Listed Peer Avg",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.48f)
                                )
                                MetricCellText(
                                    text = formatPe(avgPe),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    bold = true,
                                    modifier = Modifier.weight(0.64f)
                                )
                                MetricCellText(
                                    text = formatRoe(avgRoe),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    bold = true,
                                    modifier = Modifier.weight(0.72f)
                                )
                                MetricCellText(
                                    text = formatDebt(avgDebt),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    bold = true,
                                    modifier = Modifier.weight(0.72f)
                                )
                            }
                        }
                    }
                }

                // Plain-English Takeaway Callout
                if (note.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extended.intelligenceContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Peer takeaway",
                                tint = extended.intelligence,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeerMetricTableRow(
    row: IpoPeerMetricRow,
    avgPe: Double?,
    rowTag: String,
    isPinnedSubject: Boolean
) {
    val extended = LocalProfitEarnColors.current
    val rowBg = if (isPinnedSubject) {
        extended.intelligenceContainer.copy(alpha = 0.35f)
    } else {
        Color.Transparent
    }

    val peColor = when {
        row.peRatio == null -> MaterialTheme.colorScheme.onSurfaceVariant
        avgPe != null && avgPe > 0.0 && row.peRatio <= avgPe * 0.92 -> extended.bullish
        avgPe != null && avgPe > 0.0 && row.peRatio >= avgPe * 1.25 -> extended.caution
        else -> MaterialTheme.colorScheme.onSurface
    }
    val roeColor = when {
        row.roePercent == null -> MaterialTheme.colorScheme.onSurfaceVariant
        row.roePercent >= 15.0 -> extended.bullish
        row.roePercent < 5.0 -> extended.bearish
        else -> extended.caution
    }
    val debtColor = when {
        row.debtToEquity == null -> MaterialTheme.colorScheme.onSurfaceVariant
        row.debtToEquity <= 0.5 -> extended.bullish
        row.debtToEquity > 1.2 -> extended.bearish
        else -> extended.caution
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1.48f)
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = row.companyName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isPinnedSubject) FontWeight.Bold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (isPinnedSubject) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(extended.intelligence.copy(alpha = 0.16f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "THIS IPO",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = extended.intelligence
                    )
                }
            } else if (row.ticker.isNotBlank()) {
                Text(
                    text = row.ticker,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        MetricCellText(
            text = formatPe(row.peRatio),
            color = peColor,
            bold = isPinnedSubject,
            modifier = Modifier.weight(0.64f)
        )
        MetricCellText(
            text = formatRoe(row.roePercent),
            color = roeColor,
            bold = isPinnedSubject,
            modifier = Modifier.weight(0.72f)
        )
        MetricCellText(
            text = formatDebt(row.debtToEquity),
            color = debtColor,
            bold = isPinnedSubject,
            modifier = Modifier.weight(0.72f)
        )
    }
}

@Composable
private fun MetricCellText(
    text: String,
    color: Color,
    bold: Boolean,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = TabularMonoStyle.copy(
            fontSize = 11.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
        ),
        color = color,
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
private fun LegendMetricLine(
    term: String,
    meaning: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$term:",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(62.dp)
        )
        Text(
            text = meaning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatPe(value: Double?): String =
    value?.let { String.format(Locale.US, "%.1fx", it) } ?: "—"

private fun formatRoe(value: Double?): String =
    value?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"

private fun formatDebt(value: Double?): String =
    value?.let { String.format(Locale.US, "%.2fx", it) } ?: "—"
