package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.calculator.InvestorCategory
import com.example.data.calculator.IpoCalculatorResult
import com.example.data.calculator.IpoProfitCalculatorEngine
import com.example.data.calculator.IpoScenarioRow
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import kotlin.math.abs
import kotlin.math.max

@Composable
fun IpoReturnHeroCard(
    result: IpoCalculatorResult,
    includeTaxAndCharges: Boolean,
    lotSize: Int,
    appliedShares: Int,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val headlineProfit = if (includeTaxAndCharges) result.netTakeHomeProfitInr else result.grossProfitLossInr
    val headlinePct = if (includeTaxAndCharges) result.netTakeHomePercent else result.gainLossPercent

    val isProfit = result.isValid && headlineProfit > 0.01
    val isLoss = result.isValid && headlineProfit < -0.01

    val accentColor = when {
        !result.isValid -> extended.intelligence
        isProfit -> extended.bullish
        isLoss -> extended.bearish
        else -> extended.caution
    }
    val containerColor = when {
        !result.isValid -> extended.intelligenceContainer
        isProfit -> extended.bullishContainer
        isLoss -> extended.bearishContainer
        else -> extended.cautionContainer
    }
    val trendIcon = when {
        isProfit -> Icons.AutoMirrored.Rounded.TrendingUp
        isLoss -> Icons.AutoMirrored.Rounded.TrendingDown
        else -> Icons.AutoMirrored.Rounded.TrendingFlat
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_calc_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            containerColor.copy(alpha = 0.55f),
                            extended.elevatedCard
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (includeTaxAndCharges) {
                            "EST. POST-TAX TAKE-HOME"
                        } else {
                            "ESTIMATED LISTING RETURN"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = containerColor.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = trendIcon,
                                contentDescription = "Return direction",
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (result.isValid) {
                                    IpoProfitCalculatorEngine.formatSignedPercent(headlinePct)
                                } else {
                                    "—"
                                },
                                style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                        }
                    }
                }

                // Big Tabular Profit / Loss Display
                Text(
                    text = if (result.isValid) {
                        IpoProfitCalculatorEngine.formatInr(headlineProfit, showPlusSign = true)
                    } else {
                        "₹0"
                    },
                    style = TabularMonoStyle.copy(
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (result.isValid) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("ipo_calc_profit_headline")
                )

                // Key Metrics 3-column breakdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroMetricBox(
                        label = "Total Invested",
                        value = if (result.isValid) {
                            IpoProfitCalculatorEngine.formatInr(result.totalInvestmentInr)
                        } else {
                            "—"
                        },
                        sub = if (result.isValid && lotSize > 0) {
                            val lotsText = if (result.isExactLotMultiple) {
                                "${result.exactLotsApplied.toInt()} lot${if (result.exactLotsApplied.toInt() == 1) "" else "s"}"
                            } else {
                                String.format(java.util.Locale.US, "%.2f lots", result.exactLotsApplied)
                            }
                            "$appliedShares sh • $lotsText"
                        } else if (result.isValid) {
                            "$appliedShares shares"
                        } else {
                            "Enter shares"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricBox(
                        label = "Listing Value",
                        value = if (result.isValid) {
                            IpoProfitCalculatorEngine.formatInr(result.expectedListingValueInr)
                        } else {
                            "—"
                        },
                        sub = if (result.isValid) {
                            "${IpoProfitCalculatorEngine.formatInr(result.profitPerShareInr, showPlusSign = true, showDecimals = true)} / sh"
                        } else {
                            "At target price"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricBox(
                        label = if (lotSize > 0) "Profit / Lot" else "Gross P&L",
                        value = if (result.isValid && lotSize > 0) {
                            IpoProfitCalculatorEngine.formatInr(result.profitPerLotInr, showPlusSign = true)
                        } else if (result.isValid) {
                            IpoProfitCalculatorEngine.formatInr(result.grossProfitLossInr, showPlusSign = true)
                        } else {
                            "—"
                        },
                        sub = if (result.isValid && lotSize > 0) {
                            "1 lot = ${IpoProfitCalculatorEngine.formatCompactInr(result.singleLotInvestmentInr)}"
                        } else {
                            "Before charges"
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Investor Category Banner
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val catColor = when (result.investorCategory) {
                            InvestorCategory.RETAIL -> extended.bullish
                            InvestorCategory.SHNI -> extended.intelligence
                            InvestorCategory.BHNI -> extended.caution
                            InvestorCategory.INCOMPLETE -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "Investor Category",
                            tint = catColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Category: ${result.investorCategory.label}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = catColor
                            )
                            Text(
                                text = result.investorCategory.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricBox(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, extended.cardBorder.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun InvestmentVsListingBarCard(
    result: IpoCalculatorResult,
    modifier: Modifier = Modifier
) {
    if (!result.isValid) return
    val extended = ProfitEarnThemeExtras.colors
    val maxBarValue = max(result.totalInvestmentInr, result.expectedListingValueInr).coerceAtLeast(1.0)
    val investedTargetFraction = (result.totalInvestmentInr / maxBarValue).toFloat().coerceIn(0.02f, 1f)
    val listingTargetFraction = (result.expectedListingValueInr / maxBarValue).toFloat().coerceIn(0.02f, 1f)

    val animatedInvested by animateFloatAsState(
        targetValue = investedTargetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "invested_bar"
    )
    val animatedListing by animateFloatAsState(
        targetValue = listingTargetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "listing_bar"
    )

    val isProfit = result.grossProfitLossInr >= 0.0
    val deltaColor = if (isProfit) extended.bullish else extended.bearish
    val investedColor = extended.intelligence
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val guideColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier.fillMaxWidth()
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
                Text(
                    text = "Capital vs. Listing Payoff",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(label = "Invested", color = investedColor)
                    LegendDot(label = if (isProfit) "Gain" else "Loss", color = deltaColor)
                }
            }

            // Label + Value row for Invested
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Your Investment",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = IpoProfitCalculatorEngine.formatInr(result.totalInvestmentInr),
                    style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
            ) {
                val barHeight = 20.dp.toPx()
                val gap = 16.dp.toPx()
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                val investedWidth = size.width * animatedInvested
                val listingWidth = size.width * animatedListing

                // Row 1: Invested Capital bar
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, 2f),
                    size = Size(size.width, barHeight),
                    cornerRadius = radius
                )
                drawRoundRect(
                    color = investedColor,
                    topLeft = Offset(0f, 2f),
                    size = Size(investedWidth, barHeight),
                    cornerRadius = radius
                )

                // Row 2: Listing Value bar (base + gain or remaining + loss overlay)
                val secondTop = 2f + barHeight + gap
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, secondTop),
                    size = Size(size.width, barHeight),
                    cornerRadius = radius
                )

                if (isProfit) {
                    // Draw full listing bar in bullish color, then base invested portion in intelligence color
                    drawRoundRect(
                        color = deltaColor,
                        topLeft = Offset(0f, secondTop),
                        size = Size(listingWidth, barHeight),
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = investedColor.copy(alpha = 0.85f),
                        topLeft = Offset(0f, secondTop),
                        size = Size(investedWidth.coerceAtMost(listingWidth), barHeight),
                        cornerRadius = radius
                    )
                } else {
                    // Draw shortfall area subtly in crimson, and remaining value in solid crimson/amber
                    drawRoundRect(
                        color = deltaColor.copy(alpha = 0.25f),
                        topLeft = Offset(0f, secondTop),
                        size = Size(investedWidth, barHeight),
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = deltaColor,
                        topLeft = Offset(0f, secondTop),
                        size = Size(listingWidth, barHeight),
                        cornerRadius = radius
                    )
                }

                // Dashed vertical breakeven line aligned to investment width
                drawLine(
                    color = guideColor,
                    start = Offset(investedWidth, 0f),
                    end = Offset(investedWidth, secondTop + barHeight + 4f),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }

            // Label + Value row for Projected Listing Value
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Est. Listing Value (${IpoProfitCalculatorEngine.formatSignedPercent(result.gainLossPercent)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = deltaColor
                )
                Text(
                    text = IpoProfitCalculatorEngine.formatInr(result.expectedListingValueInr),
                    style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = deltaColor
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: androidx.compose.ui.graphics.Color) {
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

@Composable
fun ListingScenarioMatrixCard(
    scenarios: List<IpoScenarioRow>,
    currentGainPercent: Double,
    onSelectScenario: (IpoScenarioRow) -> Unit,
    modifier: Modifier = Modifier
) {
    if (scenarios.isEmpty()) return
    val extended = ProfitEarnThemeExtras.colors

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_calc_scenario_matrix")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "What-If Listing Scenarios",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap any row to preview that listing price",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = "Tap scenario row",
                    tint = extended.intelligence,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Table Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "Scenario",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.35f)
                )
                Text(
                    text = "List Price",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.95f)
                )
                Text(
                    text = "Est. P&L",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.1f)
                )
            }

            HorizontalDivider(color = extended.cardBorder)

            scenarios.forEach { row ->
                val isSelected = abs(row.gainPercent - currentGainPercent) < 0.75
                val rowAccent = when {
                    row.totalProfitLossInr > 0.01 -> extended.bullish
                    row.totalProfitLossInr < -0.01 -> extended.bearish
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val bgColor = when {
                    isSelected -> extended.intelligenceContainer.copy(alpha = 0.45f)
                    row.isGmpPreset -> extended.bullishContainer.copy(alpha = 0.25f)
                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.0f)
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = if (isSelected) BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.5f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectScenario(row) }
                        .testTag("ipo_scenario_${row.gainPercent.toInt()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected || row.isGmpPreset) FontWeight.Bold else FontWeight.Medium,
                            color = if (row.isGmpPreset) extended.bullish else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.35f)
                        )
                        Text(
                            text = IpoProfitCalculatorEngine.formatInr(row.listingPriceInr, showDecimals = true),
                            style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = IpoProfitCalculatorEngine.formatInr(row.totalProfitLossInr, showPlusSign = true),
                            style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = rowAccent,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }
            }
        }
    }
}
