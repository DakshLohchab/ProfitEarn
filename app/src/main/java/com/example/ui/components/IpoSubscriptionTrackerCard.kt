package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ShowChart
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IpoIssue
import com.example.data.model.IpoSubscriptionDayPoint
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import java.util.Locale
import kotlin.math.max

private enum class SubChartStyle(val label: String) {
    TREND_LINE("Trend Lines"),
    DAY_BARS("Day Bars")
}

/**
 * Live Ongoing IPOs Subscription Status Tracker displayed at the top of the Open Now tab.
 * Lets users compare QIB / NII / Retail / Total demand across all currently open IPOs at a glance.
 */
@Composable
fun OngoingIposSubscriptionTrackerCard(
    openIssues: List<IpoIssue>,
    onAnalyzeIpo: (String, IpoIssue) -> Unit,
    modifier: Modifier = Modifier
) {
    if (openIssues.isEmpty()) return

    val extended = ProfitEarnThemeExtras.colors
    var selectedIdx by remember(openIssues) { mutableIntStateOf(0) }
    val safeIdx = selectedIdx.coerceIn(0, openIssues.lastIndex)
    val activeIssue = openIssues[safeIdx]

    val qibVal = parseSubMultiple(activeIssue.qibSub)
    val niiVal = parseSubMultiple(activeIssue.niiSub)
    val retailVal = parseSubMultiple(activeIssue.retailSub)
    val totalVal = parseSubMultiple(activeIssue.totalSub)
    val maxCat = maxOf(1.0, qibVal, niiVal, retailVal, totalVal)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ongoing_ipos_subscription_tracker_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = extended.intelligenceContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = "Live IPO Subscription Tracker",
                                tint = extended.intelligence,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Live Ongoing IPO Bidding Tracker",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Real-time QIB • NII • Retail demand status",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = extended.bullishContainer
                ) {
                    Text(
                        text = "LIVE • ${openIssues.size} Open",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = extended.bullish,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (openIssues.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    openIssues.forEachIndexed { idx, issue ->
                        FilterChip(
                            selected = idx == safeIdx,
                            onClick = { selectedIdx = idx },
                            label = {
                                Text(
                                    text = issue.companyName.take(22),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.intelligenceContainer,
                                selectedLabelColor = extended.intelligence
                            ),
                            modifier = Modifier.testTag("ongoing_sub_chip_$idx")
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAnalyzeIpo(activeIssue.companyName, activeIssue) }
                    .testTag("ongoing_sub_open_detail")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeIssue.companyName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${activeIssue.openDate} – ${activeIssue.closeDate} • GMP ${activeIssue.gmpRupeesText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (totalVal > 0.0) formatSubX(totalVal) else activeIssue.totalSub,
                            style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                            color = if (totalVal >= 1.0) extended.bullish else extended.caution
                        )
                    }

                    CategorySubscriptionMeter(
                        label = "QIB (Institutions)",
                        displayText = activeIssue.qibSub,
                        value = qibVal,
                        maxScale = maxCat,
                        barColor = extended.intelligence
                    )
                    CategorySubscriptionMeter(
                        label = "NII / HNI",
                        displayText = activeIssue.niiSub,
                        value = niiVal,
                        maxScale = maxCat,
                        barColor = extended.caution
                    )
                    CategorySubscriptionMeter(
                        label = "Retail Investors",
                        displayText = activeIssue.retailSub,
                        value = retailVal,
                        maxScale = maxCat,
                        barColor = extended.bullish
                    )

                    Text(
                        text = "Tap to view Day 1–3 bidding history & daily GMP trend graph →",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extended.intelligence
                    )
                }
            }
        }
    }
}

/**
 * Full Live QIB / NII / Retail Subscription Status Tracker + Historical Day 1–3 Bidding Trends Chart
 * embedded inside the IPO Deep-Dive detail modal.
 */
@Composable
fun IpoSubscriptionTrackerCard(
    ipoName: String,
    liveStatusLabel: String,
    qibSubLive: String,
    niiSubLive: String,
    retailSubLive: String,
    totalSubLive: String,
    history: List<IpoSubscriptionDayPoint>,
    note: String,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    var chartStyle by remember { mutableStateOf(SubChartStyle.TREND_LINE) }
    var showGuide by remember { mutableStateOf(false) }

    val latestHist = history.lastOrNull()
    val liveQib = latestHist?.qibMultiple?.takeIf { it > 0.0 } ?: parseSubMultiple(qibSubLive)
    val liveNii = latestHist?.niiMultiple?.takeIf { it > 0.0 } ?: parseSubMultiple(niiSubLive)
    val liveRetail = latestHist?.retailMultiple?.takeIf { it > 0.0 } ?: parseSubMultiple(retailSubLive)
    val liveTotal = latestHist?.totalMultiple?.takeIf { it > 0.0 } ?: parseSubMultiple(totalSubLive)
    val hasAnyLiveSub = liveQib > 0.0 || liveNii > 0.0 || liveRetail > 0.0 || liveTotal > 0.0

    val chartSeries = remember(history, liveQib, liveNii, liveRetail, liveTotal) {
        when {
            history.isNotEmpty() -> history
            hasAnyLiveSub -> listOf(
                IpoSubscriptionDayPoint(
                    dayLabel = "Live",
                    dateLabel = "Today",
                    qibMultiple = liveQib,
                    niiMultiple = liveNii,
                    retailMultiple = liveRetail,
                    totalMultiple = liveTotal
                )
            )
            else -> emptyList()
        }
    }

    var selectedDayIdx by remember(chartSeries) {
        mutableIntStateOf((chartSeries.lastIndex).coerceAtLeast(0))
    }
    val safeDayIdx = if (chartSeries.isEmpty()) 0 else selectedDayIdx.coerceIn(0, chartSeries.lastIndex)

    val (statusBadgeText, statusBg, statusFg) = when {
        liveTotal >= 5.0 -> Triple("Hot Demand • ${formatSubX(liveTotal)}", extended.bullishContainer, extended.bullish)
        liveTotal >= 1.0 -> Triple("Subscribed • ${formatSubX(liveTotal)}", extended.bullishContainer, extended.bullish)
        hasAnyLiveSub -> Triple("Building • ${formatSubX(liveTotal)}", extended.cautionContainer, extended.caution)
        else -> Triple("Bidding TBA", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_subscription_tracker_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = extended.intelligenceContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = "Subscription Status Tracker",
                                tint = extended.intelligence,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "QIB / NII / Retail Subscription",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Live demand & Day 1–3 bidding trends",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { showGuide = !showGuide },
                    modifier = Modifier.testTag("subscription_help_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = "Explain QIB, NII, Retail subscription",
                        tint = if (showGuide) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Status Pill + Live Tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusBg,
                    border = BorderStroke(1.dp, statusFg.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = statusBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (liveStatusLabel.isNotBlank()) {
                    Text(
                        text = liveStatusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = showGuide) {
                Surface(
                    color = extended.intelligenceContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "How to read bidding demand: QIB = Big mutual funds & foreign banks (usually surge on Day 3), NII = High-net-worth investors (₹2L+), Retail = Everyday investors (up to ₹2L). Above 1.0x means full demand; high QIB demand is a strong confidence signal.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(11.dp)
                    )
                }
            }

            if (!hasAnyLiveSub && chartSeries.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = note.ifBlank {
                            "Live QIB, NII, and Retail subscription bars for $ipoName will appear automatically once NSE/BSE bidding starts."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                // Live Category Breakdown Bars
                val maxCatScale = maxOf(1.0, liveQib, liveNii, liveRetail, liveTotal)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CategorySubscriptionMeter(
                            label = "QIB (Institutions)",
                            displayText = if (liveQib > 0.0) formatSubX(liveQib) else qibSubLive,
                            value = liveQib,
                            maxScale = maxCatScale,
                            barColor = extended.intelligence
                        )
                        CategorySubscriptionMeter(
                            label = "NII / HNI",
                            displayText = if (liveNii > 0.0) formatSubX(liveNii) else niiSubLive,
                            value = liveNii,
                            maxScale = maxCatScale,
                            barColor = extended.caution
                        )
                        CategorySubscriptionMeter(
                            label = "Retail Investors",
                            displayText = if (liveRetail > 0.0) formatSubX(liveRetail) else retailSubLive,
                            value = liveRetail,
                            maxScale = maxCatScale,
                            barColor = extended.bullish
                        )
                        HorizontalDivider(color = extended.cardBorder)
                        CategorySubscriptionMeter(
                            label = "Total Overall",
                            displayText = if (liveTotal > 0.0) formatSubX(liveTotal) else totalSubLive,
                            value = liveTotal,
                            maxScale = maxCatScale,
                            barColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Historical Day-by-Day Bidding Trend Chart
                if (chartSeries.size >= 2) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Historical Bidding Trend",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SubChartStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = chartStyle == style,
                                        onClick = { chartStyle = style },
                                        label = {
                                            Text(style.label, style = MaterialTheme.typography.labelSmall)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = extended.intelligenceContainer,
                                            selectedLabelColor = extended.intelligence
                                        ),
                                        modifier = Modifier.testTag("sub_style_${style.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Color Legend
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubLegendDot("QIB", extended.intelligence)
                            SubLegendDot("NII", extended.caution)
                            SubLegendDot("Retail", extended.bullish)
                            SubLegendDot("Total", MaterialTheme.colorScheme.primary)
                        }

                        // Chart Canvas
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (chartStyle == SubChartStyle.TREND_LINE) {
                                    SubscriptionTrendLineCanvas(
                                        series = chartSeries,
                                        selectedIndex = safeDayIdx,
                                        qibColor = extended.intelligence,
                                        niiColor = extended.caution,
                                        retailColor = extended.bullish,
                                        totalColor = MaterialTheme.colorScheme.primary,
                                        gridColor = extended.cardBorder
                                    )
                                } else {
                                    SubscriptionGroupedBarsCanvas(
                                        series = chartSeries,
                                        selectedIndex = safeDayIdx,
                                        qibColor = extended.intelligence,
                                        niiColor = extended.caution,
                                        retailColor = extended.bullish,
                                        totalColor = MaterialTheme.colorScheme.primary,
                                        gridColor = extended.cardBorder
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                // Day X-Axis Selector Chips
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    chartSeries.forEachIndexed { idx, pt ->
                                        val isSelected = idx == safeDayIdx
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSelected) extended.intelligenceContainer else Color.Transparent,
                                            border = if (isSelected) BorderStroke(1.dp, extended.intelligence) else null,
                                            modifier = Modifier
                                                .clickable { selectedDayIdx = idx }
                                                .testTag("sub_day_tab_$idx")
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = pt.dayLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                    ),
                                                    color = if (isSelected) extended.intelligence else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (pt.dateLabel.isNotBlank()) {
                                                    Text(
                                                        text = pt.dateLabel,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Inspected Day Callout Box
                        val inspected = chartSeries[safeDayIdx]
                        val prevDay = if (safeDayIdx > 0) chartSeries[safeDayIdx - 1] else null
                        val totalJump = prevDay?.let { inspected.totalMultiple - it.totalMultiple }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extended.intelligenceContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${inspected.dayLabel}${if (inspected.dateLabel.isNotBlank()) " (${inspected.dateLabel})" else ""}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (totalJump != null) {
                                        Text(
                                            text = String.format(Locale.US, "%+.2fx vs %s", totalJump, prevDay.dayLabel),
                                            style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                                            color = if (totalJump >= 0.0) extended.bullish else extended.bearish
                                        )
                                    }
                                }
                                Text(
                                    text = "QIB ${formatSubX(inspected.qibMultiple)}  •  NII ${formatSubX(inspected.niiMultiple)}  •  Retail ${formatSubX(inspected.retailMultiple)}  •  Total ${formatSubX(inspected.totalMultiple)}",
                                    style = TabularMonoStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (note.isNotBlank()) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CategorySubscriptionMeter(
    label: String,
    displayText: String,
    value: Double,
    maxScale: Double,
    barColor: Color
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val targetFrac = if (maxScale > 0.0 && value > 0.0) {
        (value / maxScale).toFloat().coerceIn(0.04f, 1f)
    } else 0f
    val animFrac by animateFloatAsState(
        targetValue = targetFrac,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "sub_meter_$label"
    )

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = displayText,
                style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 12.5.sp),
                color = if (value >= 1.0) barColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = trackColor, size = size, cornerRadius = r)
            if (animFrac > 0f) {
                drawRoundRect(
                    color = barColor,
                    size = Size(size.width * animFrac, size.height),
                    cornerRadius = r
                )
            }
        }
    }
}

@Composable
private fun SubscriptionTrendLineCanvas(
    series: List<IpoSubscriptionDayPoint>,
    selectedIndex: Int,
    qibColor: Color,
    niiColor: Color,
    retailColor: Color,
    totalColor: Color,
    gridColor: Color
) {
    val maxVal = remember(series) {
        series.maxOfOrNull { maxOf(it.qibMultiple, it.niiMultiple, it.retailMultiple, it.totalMultiple) }
            ?.coerceAtLeast(1.0) ?: 1.0
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(145.dp)
    ) {
        val padH = 18.dp.toPx()
        val padV = 12.dp.toPx()
        val plotW = (size.width - padH * 2).coerceAtLeast(1f)
        val plotH = (size.height - padV * 2).coerceAtLeast(1f)

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 0..3) {
            val y = padV + plotH * (i / 3f)
            drawLine(
                color = gridColor.copy(alpha = 0.65f),
                start = Offset(padH, y),
                end = Offset(size.width - padH, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
        }

        val count = series.size
        fun xFor(idx: Int): Float = if (count <= 1) padH + plotW / 2f else padH + plotW * (idx.toFloat() / (count - 1))
        fun yFor(v: Double): Float = padV + plotH * (1f - (v / maxVal).toFloat().coerceIn(0f, 1f))

        // Vertical highlight line for selected day
        val selX = xFor(selectedIndex)
        drawLine(
            color = totalColor.copy(alpha = 0.28f),
            start = Offset(selX, padV),
            end = Offset(selX, size.height - padV),
            strokeWidth = 2.dp.toPx()
        )

        fun drawSeriesLine(values: List<Double>, color: Color, strokeDp: Float) {
            val path = Path()
            values.forEachIndexed { idx, v ->
                val x = xFor(idx)
                val y = yFor(v)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            values.forEachIndexed { idx, v ->
                val center = Offset(xFor(idx), yFor(v))
                val radius = if (idx == selectedIndex) 5.dp.toPx() else 3.2.dp.toPx()
                drawCircle(color = color, radius = radius, center = center)
            }
        }

        drawSeriesLine(series.map { it.qibMultiple }, qibColor, 2.5f)
        drawSeriesLine(series.map { it.niiMultiple }, niiColor, 2.5f)
        drawSeriesLine(series.map { it.retailMultiple }, retailColor, 2.5f)
        drawSeriesLine(series.map { it.totalMultiple }, totalColor, 3.0f)
    }
}

@Composable
private fun SubscriptionGroupedBarsCanvas(
    series: List<IpoSubscriptionDayPoint>,
    selectedIndex: Int,
    qibColor: Color,
    niiColor: Color,
    retailColor: Color,
    totalColor: Color,
    gridColor: Color
) {
    val maxVal = remember(series) {
        series.maxOfOrNull { maxOf(it.qibMultiple, it.niiMultiple, it.retailMultiple, it.totalMultiple) }
            ?.coerceAtLeast(1.0) ?: 1.0
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(145.dp)
    ) {
        val padH = 12.dp.toPx()
        val padV = 10.dp.toPx()
        val plotW = (size.width - padH * 2).coerceAtLeast(1f)
        val plotH = (size.height - padV * 2).coerceAtLeast(1f)
        val baselineY = size.height - padV

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 0..3) {
            val y = padV + plotH * (i / 3f)
            drawLine(
                color = gridColor.copy(alpha = 0.6f),
                start = Offset(padH, y),
                end = Offset(size.width - padH, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
        }

        val groupCount = series.size.coerceAtLeast(1)
        val groupW = plotW / groupCount
        val innerGap = 3.dp.toPx()
        val barW = ((groupW * 0.72f) - innerGap * 3) / 4f

        series.forEachIndexed { idx, pt ->
            val groupStartX = padH + idx * groupW
            if (idx == selectedIndex) {
                drawRoundRect(
                    color = totalColor.copy(alpha = 0.08f),
                    topLeft = Offset(groupStartX + 2.dp.toPx(), padV),
                    size = Size(groupW - 4.dp.toPx(), plotH),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )
            }

            val barsStart = groupStartX + (groupW - (barW * 4 + innerGap * 3)) / 2f
            val metrics = listOf(
                pt.qibMultiple to qibColor,
                pt.niiMultiple to niiColor,
                pt.retailMultiple to retailColor,
                pt.totalMultiple to totalColor
            )
            metrics.forEachIndexed { mIdx, (value, color) ->
                val h = ((value / maxVal).toFloat().coerceIn(0f, 1f) * plotH).coerceAtLeast(if (value > 0.0) 4.dp.toPx() else 0f)
                if (h > 0f) {
                    val x = barsStart + mIdx * (barW + innerGap)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, baselineY - h),
                        size = Size(barW.coerceAtLeast(4.dp.toPx()), h),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun SubLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun parseSubMultiple(raw: String): Double {
    val clean = raw.replace(",", "").trim()
    if (clean.isBlank() || clean.equals("TBA", true) || clean == "--") return 0.0
    return Regex("(\\d+(?:\\.\\d+)?)").find(clean)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
}

private fun formatSubX(v: Double): String = when {
    v >= 100.0 -> String.format(Locale.US, "%.1fx", v)
    else -> String.format(Locale.US, "%.2fx", v)
}
