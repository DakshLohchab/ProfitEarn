package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IpoGmpTrendPoint
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class GmpChartMode(val label: String) {
    PRICE_TREND("GMP Trend (₹)"),
    DAILY_CHANGE("Daily +/- Change")
}

/**
 * Interactive Day-by-Day GMP Increase/Decrease Graph Card inside the IPO Detail View.
 * Highlights daily increases in Emerald and decreases in Crimson, with both a color-coded
 * trend line view and a diverging daily +/- change bar chart plus tap-to-inspect day chips.
 */
@Composable
fun IpoGmpTrendCard(
    ipoName: String,
    upperPriceInr: Double,
    currentGmpText: String,
    currentGmpPercent: Double,
    trend: List<IpoGmpTrendPoint>,
    note: String,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    var mode by remember { mutableStateOf(GmpChartMode.PRICE_TREND) }
    var showGuide by remember { mutableStateOf(false) }
    var selectedIdx by remember(trend) { mutableIntStateOf((trend.lastIndex).coerceAtLeast(0)) }
    val safeIdx = if (trend.isEmpty()) 0 else selectedIdx.coerceIn(0, trend.lastIndex)

    val latest = trend.lastOrNull()
    val first = trend.firstOrNull()
    val netChangeInr = if (latest != null && first != null && trend.size >= 2) {
        latest.gmpInr - first.gmpInr
    } else 0.0
    val periodHigh = trend.maxOfOrNull { it.gmpInr }
    val periodLow = trend.minOfOrNull { it.gmpInr }

    val (trendPillText, trendBg, trendFg, trendIcon) = when {
        trend.size >= 2 && netChangeInr > 0.5 -> GmpTrendBadge(
            "▲ +₹${netChangeInr.roundToInt()} Overall",
            extended.bullishContainer,
            extended.bullish,
            Icons.Rounded.TrendingUp
        )
        trend.size >= 2 && netChangeInr < -0.5 -> GmpTrendBadge(
            "▼ -₹${abs(netChangeInr).roundToInt()} Overall",
            extended.bearishContainer,
            extended.bearish,
            Icons.Rounded.TrendingDown
        )
        trend.size >= 2 -> GmpTrendBadge(
            "▬ Steady Trend",
            extended.cautionContainer,
            extended.caution,
            Icons.Rounded.TrendingFlat
        )
        else -> GmpTrendBadge(
            currentGmpText.ifBlank { "Awaiting GMP" },
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.ShowChart
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_gmp_trend_card")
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
                        color = trendBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = trendIcon,
                                contentDescription = "Daily GMP Trend",
                                tint = trendFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Daily GMP Trend (Up / Down)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Day-by-day grey market premium movement",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { showGuide = !showGuide },
                    modifier = Modifier.testTag("gmp_trend_help_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = "Explain Daily GMP Trend",
                        tint = if (showGuide) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant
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
                        text = "GMP (Grey Market Premium) shows how much extra traders are paying before listing day. Green upward moves mean rising excitement; red downward moves mean demand is cooling off. Switch to Daily +/- Change to compare exact day-by-day increases or drops.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(11.dp)
                    )
                }
            }

            if (trend.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Current GMP: ${currentGmpText.ifBlank { "Awaiting GMP" }}${if (currentGmpPercent != 0.0) String.format(Locale.US, " (%+.1f%%)", currentGmpPercent) else ""}",
                            style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = note.ifBlank {
                                "Multi-day GMP history for $ipoName will plot automatically as InvestorGain publishes daily grey market updates."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Overall Trend Badge + Chart Mode Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = trendBg,
                        border = BorderStroke(1.dp, trendFg.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = trendPillText,
                            style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 11.5.sp),
                            color = trendFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "${trend.size} daily updates",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 3-Cell Comparison Strip (Latest | High / Low | Est. Listing)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val latestPct = latest?.gmpPercent ?: if (upperPriceInr > 0.0 && latest != null) {
                        (latest.gmpInr / upperPriceInr) * 100.0
                    } else null
                    val latestDisplay = if (latest != null) {
                        val pctPart = latestPct?.let { String.format(Locale.US, " (%+.1f%%)", it) }.orEmpty()
                        "₹${latest.gmpInr.roundToInt()}$pctPart"
                    } else currentGmpText

                    GmpKpiMiniTile(
                        label = "Latest GMP",
                        value = latestDisplay,
                        valueColor = if ((latest?.gmpInr ?: 0.0) >= 0.0) extended.bullish else extended.bearish,
                        modifier = Modifier.weight(1f)
                    )
                    GmpKpiMiniTile(
                        label = "High / Low",
                        value = "₹${periodHigh?.roundToInt() ?: 0} / ₹${periodLow?.roundToInt() ?: 0}",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    val estListing = latest?.estimatedListingInr?.takeIf { it > 0.0 } ?: if (upperPriceInr > 0.0 && latest != null) {
                        (upperPriceInr + latest.gmpInr).coerceAtLeast(0.0)
                    } else null
                    GmpKpiMiniTile(
                        label = "Est. Listing",
                        value = estListing?.let { "₹${it.roundToInt()}" } ?: "TBA",
                        valueColor = extended.intelligence,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (upperPriceInr > 0.0 && latest != null) {
                    Text(
                        text = "Mathematically calculated from ₹${upperPriceInr.roundToInt()} cap price + daily GMP ₹",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Mode Switcher Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GmpChartMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.bullishContainer,
                                selectedLabelColor = extended.bullish
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gmp_mode_${m.name.lowercase()}")
                        )
                    }
                }

                // Color Legend (Green = Increase, Red = Decrease, Amber = Unchanged)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GmpLegendItem("Increased", extended.bullish)
                    GmpLegendItem("Decreased", extended.bearish)
                    GmpLegendItem("Unchanged", extended.caution)
                }

                // Interactive Graph Canvas
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        if (mode == GmpChartMode.PRICE_TREND) {
                            GmpPriceLineCanvas(
                                trend = trend,
                                selectedIndex = safeIdx,
                                upColor = extended.bullish,
                                downColor = extended.bearish,
                                flatColor = extended.caution,
                                gridColor = extended.cardBorder
                            )
                        } else {
                            GmpDailyDeltaBarCanvas(
                                trend = trend,
                                selectedIndex = safeIdx,
                                upColor = extended.bullish,
                                downColor = extended.bearish,
                                flatColor = extended.caution,
                                gridColor = extended.cardBorder
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        // Tap-to-Inspect Day Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            trend.forEachIndexed { idx, pt ->
                                val isSelected = idx == safeIdx
                                val (arrow, arrowColor) = when {
                                    idx == 0 -> "•" to MaterialTheme.colorScheme.onSurfaceVariant
                                    pt.deltaInr > 0.5 -> "▲" to extended.bullish
                                    pt.deltaInr < -0.5 -> "▼" to extended.bearish
                                    else -> "▬" to extended.caution
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) extended.intelligenceContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) extended.intelligence else extended.cardBorder
                                    ),
                                    modifier = Modifier
                                        .clickable { selectedIdx = idx }
                                        .testTag("gmp_day_chip_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = pt.dateLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) extended.intelligence else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = arrow,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = arrowColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Inspected Day Comparison Banner
                val inspected = trend[safeIdx]
                val (deltaLabel, deltaColor, deltaBg) = when {
                    safeIdx == 0 -> Triple("First tracked day", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
                    inspected.deltaInr > 0.5 -> Triple(
                        "▲ +₹${inspected.deltaInr.roundToInt()} vs prev day",
                        extended.bullish,
                        extended.bullishContainer
                    )
                    inspected.deltaInr < -0.5 -> Triple(
                        "▼ -₹${abs(inspected.deltaInr).roundToInt()} vs prev day",
                        extended.bearish,
                        extended.bearishContainer
                    )
                    else -> Triple("▬ Unchanged vs prev day", extended.caution, extended.cautionContainer)
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = deltaBg.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, deltaColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val inspectedPct = inspected.gmpPercent ?: if (upperPriceInr > 0.0) {
                            (inspected.gmpInr / upperPriceInr) * 100.0
                        } else null
                        val inspectedEst = inspected.estimatedListingInr?.takeIf { it > 0.0 } ?: if (upperPriceInr > 0.0) {
                            (upperPriceInr + inspected.gmpInr).coerceAtLeast(0.0)
                        } else null
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${inspected.dateLabel} • GMP ₹${inspected.gmpInr.roundToInt()}${inspectedPct?.let { String.format(Locale.US, " (%+.1f%%)", it) }.orEmpty()}",
                                style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 12.5.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = deltaLabel,
                                style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 11.5.sp),
                                color = deltaColor
                            )
                        }
                        val estText = inspectedEst?.let { "Est. Listing: ₹${it.roundToInt()}" }
                        val updText = inspected.lastUpdatedLabel.takeIf { it.isNotBlank() }?.let { "Updated: $it" }
                        val metaLine = listOfNotNull(estText, updText).joinToString("  •  ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
private fun GmpPriceLineCanvas(
    trend: List<IpoGmpTrendPoint>,
    selectedIndex: Int,
    upColor: Color,
    downColor: Color,
    flatColor: Color,
    gridColor: Color
) {
    val rawMin = trend.minOf { it.gmpInr }
    val rawMax = trend.maxOf { it.gmpInr }
    val minVal = min(0.0, rawMin)
    val maxVal = max(rawMax, minVal + 10.0)
    val span = (maxVal - minVal).coerceAtLeast(1.0)
    val overallPositive = (trend.last().gmpInr - trend.first().gmpInr) >= 0.0

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
    ) {
        val padH = 16.dp.toPx()
        val padV = 14.dp.toPx()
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

        val count = trend.size
        fun xFor(idx: Int): Float = if (count <= 1) padH + plotW / 2f else padH + plotW * (idx.toFloat() / (count - 1))
        fun yFor(v: Double): Float = padV + plotH * (1f - ((v - minVal) / span).toFloat().coerceIn(0f, 1f))

        // Subtle area fill under line
        if (count >= 2) {
            val fillPath = Path().apply {
                moveTo(xFor(0), size.height - padV)
                trend.forEachIndexed { idx, pt ->
                    lineTo(xFor(idx), yFor(pt.gmpInr))
                }
                lineTo(xFor(count - 1), size.height - padV)
                close()
            }
            val fillTint = if (overallPositive) upColor else downColor
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(fillTint.copy(alpha = 0.22f), fillTint.copy(alpha = 0.01f)),
                    startY = padV,
                    endY = size.height - padV
                )
            )
        }

        // Color-coded day-by-day segments (Emerald = up, Crimson = down, Amber = flat)
        for (idx in 1 until count) {
            val prev = trend[idx - 1]
            val curr = trend[idx]
            val segColor = when {
                curr.gmpInr > prev.gmpInr + 0.01 -> upColor
                curr.gmpInr < prev.gmpInr - 0.01 -> downColor
                else -> flatColor
            }
            drawLine(
                color = segColor,
                start = Offset(xFor(idx - 1), yFor(prev.gmpInr)),
                end = Offset(xFor(idx), yFor(curr.gmpInr)),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Nodes + selected highlight halo
        trend.forEachIndexed { idx, pt ->
            val center = Offset(xFor(idx), yFor(pt.gmpInr))
            val nodeColor = when {
                idx == 0 -> if (pt.gmpInr >= 0.0) upColor else downColor
                pt.deltaInr > 0.5 -> upColor
                pt.deltaInr < -0.5 -> downColor
                else -> flatColor
            }
            if (idx == selectedIndex) {
                drawCircle(
                    color = nodeColor.copy(alpha = 0.22f),
                    radius = 10.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = nodeColor,
                    radius = 5.5.dp.toPx(),
                    center = center
                )
            } else {
                drawCircle(
                    color = nodeColor,
                    radius = 3.5.dp.toPx(),
                    center = center
                )
            }
        }
    }
}

@Composable
private fun GmpDailyDeltaBarCanvas(
    trend: List<IpoGmpTrendPoint>,
    selectedIndex: Int,
    upColor: Color,
    downColor: Color,
    flatColor: Color,
    gridColor: Color
) {
    val maxAbsDelta = trend.maxOfOrNull { abs(it.deltaInr) }?.coerceAtLeast(5.0) ?: 10.0

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
    ) {
        val padH = 14.dp.toPx()
        val padV = 14.dp.toPx()
        val plotW = (size.width - padH * 2).coerceAtLeast(1f)
        val plotH = (size.height - padV * 2).coerceAtLeast(1f)
        val zeroY = padV + plotH / 2f

        // Zero center axis
        drawLine(
            color = gridColor,
            start = Offset(padH, zeroY),
            end = Offset(size.width - padH, zeroY),
            strokeWidth = 1.5.dp.toPx()
        )
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        drawLine(
            color = gridColor.copy(alpha = 0.5f),
            start = Offset(padH, padV),
            end = Offset(size.width - padH, padV),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash
        )
        drawLine(
            color = gridColor.copy(alpha = 0.5f),
            start = Offset(padH, size.height - padV),
            end = Offset(size.width - padH, size.height - padV),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash
        )

        val count = trend.size.coerceAtLeast(1)
        val slotW = plotW / count
        val barW = (slotW * 0.56f).coerceIn(8.dp.toPx(), 28.dp.toPx())
        val halfH = (plotH / 2f) - 4.dp.toPx()

        trend.forEachIndexed { idx, pt ->
            val x = padH + idx * slotW + (slotW - barW) / 2f
            if (idx == selectedIndex) {
                drawRoundRect(
                    color = gridColor.copy(alpha = 0.28f),
                    topLeft = Offset(padH + idx * slotW + 2.dp.toPx(), padV),
                    size = Size(slotW - 4.dp.toPx(), plotH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
            val frac = (abs(pt.deltaInr) / maxAbsDelta).toFloat().coerceIn(0f, 1f)
            val barH = (frac * halfH).coerceAtLeast(4.dp.toPx())

            when {
                pt.deltaInr > 0.5 -> {
                    drawRoundRect(
                        color = upColor,
                        topLeft = Offset(x, zeroY - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                pt.deltaInr < -0.5 -> {
                    drawRoundRect(
                        color = downColor,
                        topLeft = Offset(x, zeroY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                else -> {
                    drawRoundRect(
                        color = flatColor,
                        topLeft = Offset(x, zeroY - 2.dp.toPx()),
                        size = Size(barW, 4.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun GmpKpiMiniTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GmpLegendItem(label: String, color: Color) {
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

private data class GmpTrendBadge<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
