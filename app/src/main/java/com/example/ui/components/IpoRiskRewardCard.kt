package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.calculator.BeginnerRiskProfile
import com.example.data.calculator.IpoRiskRewardAssessment
import com.example.data.calculator.IpoRiskRewardEngine
import com.example.data.calculator.SafetyPillarCheck
import com.example.data.model.IpoDeepDiveVerdict
import com.example.data.model.IpoIssue
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun IpoRiskRewardCard(
    verdict: IpoDeepDiveVerdict,
    issueContext: IpoIssue?,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val lotCost = remember(verdict.ipoName, verdict.upperPriceInr, verdict.lotSize, issueContext?.id) {
        IpoRiskRewardEngine.defaultLotCost(verdict, issueContext)
    }
    val sliderMax = remember(lotCost) {
        val needed = lotCost?.let { ((it / 50_000.0).toInt() + 1) * 50_000f } ?: 200_000f
        max(200_000f, needed).coerceAtMost(500_000f)
    }
    val defaultBudget = remember(verdict.ipoName, lotCost, sliderMax) {
        (lotCost ?: 15_000.0).coerceIn(10_000.0, sliderMax.toDouble())
    }

    var investmentInr by remember(verdict.ipoName) { mutableDoubleStateOf(defaultBudget) }
    var riskProfile by remember(verdict.ipoName) { mutableStateOf(BeginnerRiskProfile.BALANCED) }
    var showHelp by remember { mutableStateOf(false) }
    var showSafetyBreakdown by remember { mutableStateOf(true) }

    val assessment = remember(verdict, issueContext, investmentInr, riskProfile) {
        IpoRiskRewardEngine.evaluate(
            verdict = verdict,
            issue = issueContext,
            investmentInr = investmentInr,
            riskProfile = riskProfile
        )
    }

    val isSme = remember(verdict.ipoName, issueContext?.boardType) {
        issueContext?.boardType?.equals("SME", ignoreCase = true) == true ||
            verdict.ipoName.contains("SME", ignoreCase = true)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_risk_reward_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = extended.intelligenceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Balance,
                                contentDescription = "Risk-to-Reward balance",
                                tint = extended.intelligence,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Risk-to-Reward Calculator",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Listing Gains vs Long-Term Safety",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { showHelp = !showHelp },
                    modifier = Modifier.testTag("risk_reward_help_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = "Explain Risk-to-Reward calculator",
                        tint = if (showHelp) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Beginner Zero-Jargon Explainer
            AnimatedVisibility(visible = showHelp) {
                Surface(
                    color = extended.intelligenceContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Risk-to-Reward compares how much you could earn on listing day against how much you could lose if the stock dips — and pairs that with a 3–5+ year safety check so beginners know whether to book listing gains, hold long term, or skip.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Planned Budget Section
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Planned Budget",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formatInr(investmentInr),
                            style = TabularMonoStyle.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = MaterialTheme.typography.titleMedium.fontSize
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        assessment.estimatedLots?.let { lots ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "≈ $lots ${if (lots == 1) "Lot" else "Lots"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Quick Preset Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (lotCost != null) {
                        val selected = abs(investmentInr - lotCost) < 250.0
                        BudgetPresetChip(
                            label = "1 Lot (${formatCompactInr(lotCost)})",
                            selected = selected,
                            testTag = "risk_preset_one_lot",
                            onClick = { investmentInr = lotCost.coerceIn(10_000.0, sliderMax.toDouble()) }
                        )
                    }
                    val presets = listOf(
                        Triple("₹15K", 15_000.0, "risk_preset_15k"),
                        Triple("₹30K", 30_000.0, "risk_preset_30k"),
                        Triple("₹50K", 50_000.0, "risk_preset_50k"),
                        Triple("₹1L", 100_000.0, "risk_preset_1l")
                    )
                    presets.forEach { (label, amount, tag) ->
                        BudgetPresetChip(
                            label = label,
                            selected = abs(investmentInr - amount) < 250.0,
                            testTag = tag,
                            onClick = { investmentInr = amount.coerceIn(10_000.0, sliderMax.toDouble()) }
                        )
                    }
                }

                Slider(
                    value = investmentInr.toFloat().coerceIn(10_000f, sliderMax),
                    onValueChange = { raw ->
                        investmentInr = ((raw / 1_000f).roundToInt() * 1_000.0)
                            .coerceIn(10_000.0, sliderMax.toDouble())
                    },
                    valueRange = 10_000f..sliderMax,
                    colors = SliderDefaults.colors(
                        thumbColor = extended.intelligence,
                        activeTrackColor = extended.intelligence,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("risk_investment_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "₹10K",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatCompactInr(sliderMax.toDouble()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Beginner Risk Comfort Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "How much risk feels okay?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BeginnerRiskProfile.entries.forEach { profile ->
                        val selected = riskProfile == profile
                        FilterChip(
                            selected = selected,
                            onClick = { riskProfile = profile },
                            label = { Text(profile.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.intelligenceContainer,
                                selectedLabelColor = extended.intelligence
                            ),
                            modifier = Modifier.testTag(profile.tag)
                        )
                    }
                }
                Text(
                    text = riskProfile.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Dual Gauge & Rupee Tug-of-War Panel
            RiskRewardBalancePanel(assessment = assessment)

            // Side-by-Side Comparison Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ComparisonSummaryTile(
                    icon = Icons.Rounded.TrendingUp,
                    iconTint = extended.bullish,
                    title = "Listing-Day Play",
                    headlineValue = "+${formatInr(assessment.estimatedUpsideInr)}",
                    headlineColor = if (assessment.estimatedUpsideInr > 0) extended.bullish else MaterialTheme.colorScheme.onSurface,
                    secondaryLine = "Dip risk: -${formatInr(assessment.estimatedDownsideInr)}",
                    badgeText = if (assessment.gmpDataAvailable) "Live GMP Signal" else "Est. (GMP TBA)",
                    badgeColor = if (assessment.gmpDataAvailable) extended.bullish else extended.caution,
                    badgeContainer = if (assessment.gmpDataAvailable) extended.bullishContainer else extended.cautionContainer,
                    modifier = Modifier.weight(1f)
                )
                val safetyColor = when {
                    assessment.longTermSafetyScore >= 70 -> extended.bullish
                    assessment.longTermSafetyScore >= 48 -> extended.caution
                    else -> extended.bearish
                }
                val safetyBg = when {
                    assessment.longTermSafetyScore >= 70 -> extended.bullishContainer
                    assessment.longTermSafetyScore >= 48 -> extended.cautionContainer
                    else -> extended.bearishContainer
                }
                val safetyWhyText = remember(assessment.safetyPillars, assessment.longTermSafetyScore) {
                    val primaryPillars = when {
                        assessment.longTermSafetyScore >= 70 ->
                            assessment.safetyPillars.filter { it.status == "STRONG" }.ifEmpty { assessment.safetyPillars }
                        assessment.longTermSafetyScore < 48 ->
                            assessment.safetyPillars.filter { it.status == "WATCH" }.ifEmpty { assessment.safetyPillars }
                        else ->
                            assessment.safetyPillars.filter { it.status == "WATCH" || it.status == "MODERATE" }
                                .ifEmpty { assessment.safetyPillars }
                    }
                    "Why: ${primaryPillars.take(2).joinToString(" • ") { it.title }}"
                }
                ComparisonSummaryTile(
                    icon = Icons.Rounded.Shield,
                    iconTint = safetyColor,
                    title = "3–5+ Yr Hold",
                    headlineValue = assessment.safetyGradeLabel,
                    headlineColor = safetyColor,
                    secondaryLine = "Safety Score: ${assessment.longTermSafetyScore}/100",
                    reasonLine = safetyWhyText,
                    badgeText = if (isSme) "SME • Higher Swings" else "Mainboard Liquidity",
                    badgeColor = if (isSme) extended.bearish else extended.intelligence,
                    badgeContainer = if (isSme) extended.bearishContainer else extended.intelligenceContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            // Tailored Strategy Banner
            StrategyRecommendationBanner(assessment = assessment)

            // Expandable 3-Pillar Safety Checklist
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showSafetyBreakdown = !showSafetyBreakdown }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("risk_safety_pillars_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Why this Long-Term Safety score? (${assessment.safetyPillars.size} checks)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showSafetyBreakdown) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = if (showSafetyBreakdown) "Collapse safety checks" else "Expand safety checks",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = showSafetyBreakdown) {
                        Column(
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = extended.cardBorder)
                            assessment.safetyPillars.forEach { pillar ->
                                SafetyPillarRow(pillar = pillar)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetPresetChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = extended.bullishContainer,
            selectedLabelColor = extended.bullish
        ),
        modifier = Modifier.testTag(testTag)
    )
}

@Composable
private fun RiskRewardBalancePanel(
    assessment: IpoRiskRewardAssessment
) {
    val extended = ProfitEarnThemeExtras.colors
    val listingFraction by animateFloatAsState(
        targetValue = (assessment.listingRewardScore / 100f).coerceIn(0.05f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "listing_reward_bar"
    )
    val safetyFraction by animateFloatAsState(
        targetValue = (assessment.longTermSafetyScore / 100f).coerceIn(0.05f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "long_term_safety_bar"
    )

    val totalRupeeSpan = (assessment.estimatedDownsideInr + assessment.estimatedUpsideInr).coerceAtLeast(1.0)
    val targetRiskShare = (assessment.estimatedDownsideInr / totalRupeeSpan).toFloat().coerceIn(0.12f, 0.88f)
    val animatedRiskShare by animateFloatAsState(
        targetValue = targetRiskShare,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
        label = "risk_reward_split"
    )

    val ratioText = "1 : ${String.format(Locale.US, "%.1f", assessment.rewardToRiskRatio)}"
    val (ratioColor, ratioBg) = when {
        assessment.rewardToRiskRatio >= 1.5 -> extended.bullish to extended.bullishContainer
        assessment.rewardToRiskRatio >= 0.9 -> extended.caution to extended.cautionContainer
        else -> extended.bearish to extended.bearishContainer
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScoreMeterBar(
                label = "Listing Gain Potential",
                score = assessment.listingRewardScore,
                fraction = listingFraction,
                barColor = scoreAccentColor(assessment.listingRewardScore)
            )
            ScoreMeterBar(
                label = "3–5+ Yr Holding Safety",
                score = assessment.longTermSafetyScore,
                fraction = safetyFraction,
                barColor = scoreAccentColor(assessment.longTermSafetyScore)
            )

            HorizontalDivider(color = extended.cardBorder)

            // Ratio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Listing Risk vs Reward",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    color = ratioBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$ratioText Risk : Reward",
                        style = TabularMonoStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.labelMedium.fontSize
                        ),
                        color = ratioColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Rupee Tug-of-War Balance Bar
            val riskColor = extended.bearish
            val rewardColor = extended.bullish
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val gapPx = 4.dp.toPx()
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                val riskWidth = ((size.width - gapPx) * animatedRiskShare).coerceAtLeast(8.dp.toPx())
                val rewardStart = riskWidth + gapPx
                val rewardWidth = (size.width - rewardStart).coerceAtLeast(8.dp.toPx())

                drawRoundRect(
                    color = riskColor,
                    topLeft = Offset.Zero,
                    size = Size(riskWidth, size.height),
                    cornerRadius = radius
                )
                drawRoundRect(
                    color = rewardColor,
                    topLeft = Offset(rewardStart, 0f),
                    size = Size(rewardWidth, size.height),
                    cornerRadius = radius
                )
            }

            // Rupee & Percentage Endpoints
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "-${formatInr(assessment.estimatedDownsideInr)} (-${formatPercent(assessment.estimatedDownsidePercent)})",
                        style = TabularMonoStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = MaterialTheme.typography.labelMedium.fontSize
                        ),
                        color = extended.bearish
                    )
                    Text(
                        text = "Possible listing dip",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "+${formatInr(assessment.estimatedUpsideInr)} (+${formatPercent(assessment.estimatedUpsidePercent)})",
                        style = TabularMonoStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = MaterialTheme.typography.labelMedium.fontSize
                        ),
                        color = extended.bullish
                    )
                    Text(
                        text = if (assessment.gmpDataAvailable) "Est. listing upside" else "Est. upside (GMP TBA)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreMeterBar(
    label: String,
    score: Int,
    fraction: Float,
    barColor: Color
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                text = "$score / 100",
                style = TabularMonoStyle.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = MaterialTheme.typography.labelMedium.fontSize
                ),
                color = barColor
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                color = trackColor,
                size = size,
                cornerRadius = radius
            )
            drawRoundRect(
                color = barColor,
                size = Size(size.width * fraction, size.height),
                cornerRadius = radius
            )
        }
    }
}

@Composable
private fun ComparisonSummaryTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    headlineValue: String,
    headlineColor: Color,
    secondaryLine: String,
    badgeText: String,
    badgeColor: Color,
    badgeContainer: Color,
    modifier: Modifier = Modifier,
    reasonLine: String = ""
) {
    val extended = ProfitEarnThemeExtras.colors
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = headlineValue,
                style = TabularMonoStyle.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = MaterialTheme.typography.titleSmall.fontSize
                ),
                color = headlineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = secondaryLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (reasonLine.isNotBlank()) {
                Text(
                    text = reasonLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                color = badgeContainer,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun StrategyRecommendationBanner(
    assessment: IpoRiskRewardAssessment
) {
    val extended = ProfitEarnThemeExtras.colors
    val (accent, container) = when (assessment.strategyTone) {
        "BULLISH" -> extended.bullish to extended.bullishContainer
        "INTELLIGENCE" -> extended.intelligence to extended.intelligenceContainer
        "BEARISH" -> extended.bearish to extended.bearishContainer
        else -> extended.caution to extended.cautionContainer
    }
    Surface(
        color = container.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("risk_reward_strategy_banner")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = assessment.strategyHeadline,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = assessment.strategySummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SafetyPillarRow(
    pillar: SafetyPillarCheck
) {
    val extended = ProfitEarnThemeExtras.colors
    val (icon, tint, label) = when (pillar.status) {
        "STRONG" -> Triple(Icons.Rounded.CheckCircle, extended.bullish, "Strong")
        "WATCH" -> Triple(Icons.Rounded.WarningAmber, extended.bearish, "Watch")
        else -> Triple(Icons.Rounded.Info, extended.caution, "Check")
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pillar.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = tint
                )
            }
            Text(
                text = pillar.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun scoreAccentColor(score: Int): Color {
    val extended = ProfitEarnThemeExtras.colors
    return when {
        score >= 68 -> extended.bullish
        score >= 48 -> extended.caution
        else -> extended.bearish
    }
}

private fun formatInr(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 0
    }
    return "₹${formatter.format(amount.roundToInt())}"
}

private fun formatCompactInr(amount: Double): String = when {
    amount >= 100_000.0 -> {
        val lakhs = amount / 100_000.0
        if (abs(lakhs - lakhs.roundToInt()) < 0.05) {
            "₹${lakhs.roundToInt()}L"
        } else {
            "₹${String.format(Locale.US, "%.1f", lakhs)}L"
        }
    }
    amount >= 1_000.0 -> {
        val k = amount / 1_000.0
        if (abs(k - k.roundToInt()) < 0.05) {
            "₹${k.roundToInt()}K"
        } else {
            "₹${String.format(Locale.US, "%.1f", k)}K"
        }
    }
    else -> formatInr(amount)
}

private fun formatPercent(value: Double): String =
    if (abs(value - value.roundToInt()) < 0.05) {
        "${value.roundToInt()}%"
    } else {
        "${String.format(Locale.US, "%.1f", value)}%"
    }
