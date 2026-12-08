package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FinancialHealthTag
import com.example.data.model.IpoFinancialPeriod
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private enum class FinancialCadence(val label: String) {
    YEARLY("Yearly (FY)"),
    QUARTERLY("Quarterly")
}

/**
 * Beginner-friendly "In Simple Words" summary paired with interactive color-coded health tags.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeginnerSummaryAndTagsCard(
    beginnerSummary: String,
    healthTags: List<FinancialHealthTag>,
    modifier: Modifier = Modifier
) {
    if (beginnerSummary.isBlank() && healthTags.isEmpty()) return

    val extended = ProfitEarnThemeExtras.colors
    var selectedTag by remember(healthTags) { mutableStateOf<FinancialHealthTag?>(null) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_beginner_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extended.intelligenceContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lightbulb,
                        contentDescription = "Beginner Guide",
                        tint = extended.intelligence,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
                Column {
                    Text(
                        text = "In Simple Words",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Beginner-friendly snapshot — tap any tag to learn why",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (beginnerSummary.isNotBlank()) {
                Text(
                    text = beginnerSummary,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (healthTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    healthTags.forEach { tag ->
                        val (bg, fg, icon) = when (tag.polarity.uppercase()) {
                            "POSITIVE" -> Triple(extended.bullishContainer, extended.bullish, Icons.Rounded.CheckCircle)
                            "RISK" -> Triple(extended.bearishContainer, extended.bearish, Icons.Rounded.WarningAmber)
                            else -> Triple(extended.cautionContainer, extended.caution, Icons.Rounded.Info)
                        }
                        val isSelected = selectedTag?.label == tag.label
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bg.copy(alpha = if (isSelected) 1f else 0.72f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = fg.copy(alpha = if (isSelected) 0.9f else 0.45f)
                            ),
                            modifier = Modifier
                                .clickable {
                                    selectedTag = if (isSelected) null else tag
                                }
                                .testTag("health_tag_${tag.label.lowercase().replace(" ", "_")}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = tag.label,
                                    tint = fg,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = tag.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = fg
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = selectedTag != null) {
                    selectedTag?.let { active ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Why \"${active.label}\" matters:",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = active.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive IPO Financial Bar Graph Card featuring:
 * - Yearly / Quarterly toggle
 * - Grouped vertical bar graph: Revenue vs Net Profit (PAT) vs Total Assets (supports negative losses)
 * - Tap-to-inspect plain-English period summary callout
 * - Synchronized Profit Margin (%) trend bar strip underneath
 * - Expandable beginner legend explainer
 */
@Composable
fun IpoFinancialsChartCard(
    yearlyData: List<IpoFinancialPeriod>,
    quarterlyData: List<IpoFinancialPeriod>,
    unitLabel: String,
    dataNote: String,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    var cadence by remember(yearlyData, quarterlyData) {
        mutableStateOf(
            if (yearlyData.isNotEmpty() || quarterlyData.isEmpty()) {
                FinancialCadence.YEARLY
            } else {
                FinancialCadence.QUARTERLY
            }
        )
    }
    var showChartGuide by remember { mutableStateOf(false) }

    val activeSeries = when (cadence) {
        FinancialCadence.YEARLY -> yearlyData
        FinancialCadence.QUARTERLY -> quarterlyData
    }

    var selectedIdx by remember(cadence, activeSeries) {
        mutableIntStateOf((activeSeries.lastIndex).coerceAtLeast(0))
    }

    // Trigger smooth spring grow animation whenever the series changes
    var animateTrigger by remember(cadence, activeSeries) { mutableStateOf(false) }
    LaunchedEffect(cadence, activeSeries) {
        animateTrigger = true
    }
    val animProgress by animateFloatAsState(
        targetValue = if (animateTrigger) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "ipo_bar_growth"
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_financials_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header + Beginner Explainer Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoGraph,
                        contentDescription = "Financial Performance",
                        tint = extended.bullish,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Financial Performance",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Revenue, Net Profit, Assets ($unitLabel) & Margin Trend",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { showChartGuide = !showChartGuide },
                    modifier = Modifier.testTag("ipo_chart_beginner_help")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = "Explain these financial bars",
                        tint = if (showChartGuide) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Expandable Beginner Guide for the 4 Chart Metrics
            AnimatedVisibility(visible = showChartGuide) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extended.intelligenceContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "How to read this chart (Beginner Guide)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        BeginnerGuideBullet("Revenue (Indigo)", "Total sales earned by the company. Rising bars mean growing customer demand.")
                        BeginnerGuideBullet("Net Profit / PAT (Green or Red)", "Actual money kept after paying all expenses and taxes. Red downward bars mean a net loss.")
                        BeginnerGuideBullet("Total Assets (Amber)", "Everything the company owns (cash, factories, equipment). Steadily growing assets show expanding scale.")
                        BeginnerGuideBullet("Profit Margin % (Bottom Bars)", "How many rupees the company keeps as profit out of every ₹100 in sales.")
                    }
                }
            }

            // Yearly vs Quarterly Segmented Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinancialCadence.entries.forEach { option ->
                    val count = if (option == FinancialCadence.YEARLY) yearlyData.size else quarterlyData.size
                    val labelText = if (count > 0) "${option.label} ($count)" else option.label
                    FilterChip(
                        selected = cadence == option,
                        onClick = { cadence = option },
                        label = {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extended.intelligenceContainer,
                            selectedLabelColor = extended.intelligence
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("financial_cadence_${option.name.lowercase()}")
                    )
                }
            }

            if (activeSeries.isEmpty()) {
                // Honest empty state (never fabricate numbers!)
                val alternateAvailable = if (cadence == FinancialCadence.QUARTERLY) {
                    yearlyData.isNotEmpty()
                } else {
                    quarterlyData.isNotEmpty()
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ipo_financials_empty_state")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (cadence == FinancialCadence.QUARTERLY) {
                                "Quarterly DRHP Numbers Not Published"
                            } else {
                                "Audited Financial Table Pending"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = extended.caution
                        )
                        Text(
                            text = when {
                                cadence == FinancialCadence.QUARTERLY && alternateAvailable ->
                                    "Indian IPO filings typically publish audited annual (FY) results and stub periods rather than full quarter-by-quarter tables. Switch to Yearly (FY) above to view verified annual bars."
                                dataNote.isNotBlank() -> dataNote
                                else ->
                                    "Verified ₹ Crore revenue, profit, and asset figures were not disclosed in the retrieved public reports yet. ProfitEarn never invents placeholder chart numbers."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Color Legend Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(label = "Revenue", color = extended.intelligence)
                    LegendDot(label = "Net Profit", color = extended.bullish)
                    LegendDot(label = "Net Loss", color = extended.bearish)
                    LegendDot(label = "Total Assets", color = extended.caution)
                }

                // Grouped Vertical Bar Chart (Revenue, Profit/Loss, Assets)
                val maxPositive = activeSeries.maxOfOrNull {
                    max(max(it.revenueCrores, max(it.profitCrores, 0.0)), it.assetsCrores)
                }?.coerceAtLeast(1.0) ?: 1.0
                val maxNegative = activeSeries.minOfOrNull { it.profitCrores }
                    ?.let { if (it < 0.0) abs(it) else 0.0 } ?: 0.0
                val hasLosses = maxNegative > 0.0

                GroupedFinancialBarsRow(
                    periods = activeSeries,
                    selectedIndex = selectedIdx.coerceIn(0, activeSeries.lastIndex),
                    maxPositive = maxPositive,
                    maxNegative = maxNegative,
                    hasLosses = hasLosses,
                    animProgress = animProgress,
                    onSelectPeriod = { selectedIdx = it }
                )

                // Interactive Plain-English Period Callout
                val activePeriod = activeSeries.getOrNull(selectedIdx.coerceIn(0, activeSeries.lastIndex))
                if (activePeriod != null) {
                    BeginnerPeriodCallout(period = activePeriod, unitLabel = unitLabel)
                }

                HorizontalDivider(color = extended.cardBorder)

                // Synchronized Profit Margin % Trend Bar Strip
                ProfitMarginTrendSection(
                    periods = activeSeries,
                    selectedIndex = selectedIdx.coerceIn(0, activeSeries.lastIndex),
                    animProgress = animProgress,
                    onSelectPeriod = { selectedIdx = it }
                )

                if (dataNote.isNotBlank()) {
                    Text(
                        text = dataNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupedFinancialBarsRow(
    periods: List<IpoFinancialPeriod>,
    selectedIndex: Int,
    maxPositive: Double,
    maxNegative: Double,
    hasLosses: Boolean,
    animProgress: Float,
    onSelectPeriod: (Int) -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val zeroLineColor = extended.cardBorder
    val revenueColor = extended.intelligence
    val profitColor = extended.bullish
    val lossColor = extended.bearish
    val assetsColor = extended.caution

    val chartHeight = if (hasLosses) 168.dp else 142.dp
    val totalSpan = maxPositive + maxNegative
    val baselineFraction = if (hasLosses && totalSpan > 0.0) {
        (maxPositive / totalSpan).toFloat().coerceIn(0.60f, 0.85f)
    } else {
        1f
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        periods.forEachIndexed { idx, period ->
            val isSelected = idx == selectedIndex
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) {
                    extended.intelligenceContainer.copy(alpha = 0.28f)
                } else {
                    Color.Transparent
                },
                border = if (isSelected) {
                    BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.55f))
                } else null,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelectPeriod(idx) }
                    .testTag("financial_period_bar_$idx")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Compact top numeric callouts for Revenue & Profit
                    Text(
                        text = formatCompactCrores(period.revenueCrores),
                        style = TabularMonoStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = revenueColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatSignedCompactCrores(period.profitCrores),
                        style = TabularMonoStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                        color = if (period.profitCrores >= 0.0) profitColor else lossColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                    ) {
                        val baselineY = size.height * baselineFraction
                        val positiveAreaH = (baselineY - 4f).coerceAtLeast(10f)
                        val negativeAreaH = (size.height - baselineY - 4f).coerceAtLeast(10f)

                        // Baseline axis
                        drawLine(
                            color = zeroLineColor,
                            start = Offset(0f, baselineY),
                            end = Offset(size.width, baselineY),
                            strokeWidth = 2f
                        )

                        val hasAssets = period.assetsCrores > 0.0
                        val barCount = if (hasAssets) 3 else 2
                        val gap = 4.dp.toPx()
                        val barW = ((size.width - gap * (barCount + 1)) / barCount).coerceAtLeast(6.dp.toPx())
                        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                        // Bar 1: Revenue (Indigo)
                        val revFrac = (period.revenueCrores.coerceAtLeast(0.0) / maxPositive).toFloat() * animProgress
                        val revH = (positiveAreaH * revFrac).coerceAtLeast(if (period.revenueCrores > 0) 4f else 0f)
                        val x1 = gap
                        if (revH > 0f) {
                            drawRoundRect(
                                color = revenueColor,
                                topLeft = Offset(x1, baselineY - revH),
                                size = Size(barW, revH),
                                cornerRadius = corner
                            )
                        }

                        // Bar 2: Net Profit (Green upward) or Net Loss (Red downward)
                        val x2 = x1 + barW + gap
                        if (period.profitCrores >= 0.0) {
                            val patFrac = (period.profitCrores / maxPositive).toFloat() * animProgress
                            val patH = (positiveAreaH * patFrac).coerceAtLeast(if (period.profitCrores > 0) 4f else 0f)
                            if (patH > 0f) {
                                drawRoundRect(
                                    color = profitColor,
                                    topLeft = Offset(x2, baselineY - patH),
                                    size = Size(barW, patH),
                                    cornerRadius = corner
                                )
                            }
                        } else if (maxNegative > 0.0) {
                            val lossFrac = (abs(period.profitCrores) / maxNegative).toFloat() * animProgress
                            val lossH = (negativeAreaH * lossFrac).coerceAtLeast(5f)
                            drawRoundRect(
                                color = lossColor,
                                topLeft = Offset(x2, baselineY),
                                size = Size(barW, lossH),
                                cornerRadius = corner
                            )
                        }

                        // Bar 3: Total Assets (Amber) when published
                        if (hasAssets) {
                            val x3 = x2 + barW + gap
                            val assetFrac = (period.assetsCrores / maxPositive).toFloat() * animProgress
                            val assetH = (positiveAreaH * assetFrac).coerceAtLeast(4f)
                            drawRoundRect(
                                color = assetsColor,
                                topLeft = Offset(x3, baselineY - assetH),
                                size = Size(barW, assetH),
                                cornerRadius = corner
                            )
                        }
                    }

                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = period.periodLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun BeginnerPeriodCallout(
    period: IpoFinancialPeriod,
    unitLabel: String
) {
    val extended = ProfitEarnThemeExtras.colors
    val margin = period.effectiveMarginPercent
    val marginSentence = when {
        margin == null -> ""
        margin >= 0.0 -> String.format(
            Locale.US,
            " That means for every ₹100 in sales, it kept ₹%.1f as profit.",
            margin
        )
        else -> String.format(
            Locale.US,
            " That means it lost ₹%.1f for every ₹100 in sales.",
            abs(margin)
        )
    }
    val assetSentence = if (period.assetsCrores > 0.0) {
        " Total assets stood at ${formatFullCrores(period.assetsCrores)} ($unitLabel)."
    } else ""

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "${period.periodLabel} Breakdown (Tap any bar to compare)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = buildString {
                    append("Earned ${formatFullCrores(period.revenueCrores)} in revenue and reported ")
                    if (period.profitCrores >= 0.0) {
                        append("${formatFullCrores(period.profitCrores)} net profit.")
                    } else {
                        append("a net loss of ${formatFullCrores(abs(period.profitCrores))}.")
                    }
                    append(marginSentence)
                    append(assetSentence)
                },
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProfitMarginTrendSection(
    periods: List<IpoFinancialPeriod>,
    selectedIndex: Int,
    animProgress: Float,
    onSelectPeriod: (Int) -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val margins = periods.mapNotNull { it.effectiveMarginPercent }
    if (margins.isEmpty()) return

    val maxAbsMargin = margins.maxOfOrNull { abs(it) }?.coerceAtLeast(10.0) ?: 25.0
    val firstMargin = periods.firstNotNullOfOrNull { it.effectiveMarginPercent }
    val lastMargin = periods.lastOrNull()?.effectiveMarginPercent
    val trendBadge = when {
        lastMargin != null && lastMargin < 0.0 -> "Negative Margin" to extended.bearish
        firstMargin != null && lastMargin != null && lastMargin - firstMargin >= 1.5 -> "Margin Expanding" to extended.bullish
        firstMargin != null && lastMargin != null && firstMargin - lastMargin >= 1.5 -> "Margin Narrowing" to extended.caution
        else -> "Steady Margin" to extended.intelligence
    }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Profit Margin Trend (%)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = trendBadge.second.copy(alpha = 0.16f)
            ) {
                Text(
                    text = trendBadge.first,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = trendBadge.second,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        periods.forEachIndexed { idx, period ->
            val margin = period.effectiveMarginPercent ?: return@forEachIndexed
            val isPositive = margin >= 0.0
            val barColor = if (isPositive) extended.bullish else extended.bearish
            val isSelected = idx == selectedIndex
            val frac = (abs(margin) / maxAbsMargin).toFloat().coerceIn(0.06f, 1f) * animProgress
            val trackColor = extended.cardBorder.copy(alpha = 0.55f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) extended.intelligenceContainer.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelectPeriod(idx) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = period.periodLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(56.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                ) {
                    drawRect(color = trackColor)
                    drawRoundRect(
                        color = barColor,
                        size = Size(size.width * frac, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
                Text(
                    text = String.format(Locale.US, "%+.1f%%", margin),
                    style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = barColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(54.dp)
                )
            }
        }
    }
}

/**
 * Beginner-friendly fundamental metric row with a tappable ? button
 * that reveals a 1-sentence plain-English explanation.
 */
@Composable
fun BeginnerScorecardRow(
    label: String,
    value: String,
    beginnerExplanation: String,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = "Explain $label",
                    tint = if (expanded) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = extended.intelligenceContainer.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                Text(
                    text = beginnerExplanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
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

@Composable
private fun BeginnerGuideBullet(title: String, detail: String) {
    Text(
        text = "• $title: $detail",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun formatCompactCrores(value: Double): String {
    val absVal = abs(value)
    return when {
        absVal >= 10000.0 -> String.format(Locale.US, "₹%.0fK", value / 1000.0)
        absVal >= 1000.0 -> String.format(Locale.US, "₹%.1fK", value / 1000.0)
        absVal >= 10.0 -> String.format(Locale.US, "₹%.0f", value)
        absVal > 0.0 -> String.format(Locale.US, "₹%.1f", value)
        else -> "₹0"
    }
}

private fun formatSignedCompactCrores(value: Double): String {
    val absVal = abs(value)
    val sign = if (value < 0.0) "-" else ""
    return when {
        absVal >= 10000.0 -> String.format(Locale.US, "%s₹%.0fK", sign, absVal / 1000.0)
        absVal >= 1000.0 -> String.format(Locale.US, "%s₹%.1fK", sign, absVal / 1000.0)
        absVal >= 10.0 -> String.format(Locale.US, "%s₹%.0f", sign, absVal)
        absVal > 0.0 -> String.format(Locale.US, "%s₹%.1f", sign, absVal)
        else -> "₹0"
    }
}

private fun formatFullCrores(value: Double): String {
    return if (abs(value) >= 100.0) {
        String.format(Locale.US, "₹%,.0f Cr", value)
    } else {
        String.format(Locale.US, "₹%,.1f Cr", value)
    }
}
