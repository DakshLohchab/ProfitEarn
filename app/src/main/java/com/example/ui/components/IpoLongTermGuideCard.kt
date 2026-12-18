package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IpoDeepDiveVerdict
import com.example.ui.theme.ProfitEarnThemeExtras

private enum class BeginnerCheckSignal {
    HEALTHY,
    WATCH,
    RISK,
    INFO
}

private enum class BeginnerGuideTab {
    NONE,
    CHECKLIST,
    GLOSSARY
}

private data class PlainEnglishCheck(
    val id: String,
    val icon: ImageVector,
    val everydayQuestion: String,
    val proTermLabel: String,
    val glossaryLookupQuery: String,
    val companyValue: String,
    val everydayAnalogy: String,
    val greenFlagRule: String,
    val signal: BeginnerCheckSignal
)

/**
 * Beginner-first "Hold for 3-5+ Years?" card designed for users with zero stock-market background.
 * Replaces raw financial acronyms (ROE, P/E, PAT, D/E, DRHP) with everyday shop-owner questions,
 * plain-English analogies, green-flag rules of thumb, and a built-in 60-second beginner guide.
 */
@Composable
fun LongTermBeginnerGuideCard(
    verdict: IpoDeepDiveVerdict,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    var activeGuideTab by remember { mutableStateOf(BeginnerGuideTab.NONE) }
    var glossaryQuery by remember { mutableStateOf("") }

    val friendlyVerdict = when {
        verdict.goodForLongTerm.equals("Yes", ignoreCase = true) ->
            Quad("Good for 3–5+ Yrs", extended.bullishContainer, extended.bullish, Icons.Rounded.CheckCircle)
        verdict.goodForLongTerm.equals("No", ignoreCase = true) ->
            Quad("Risky for Long Term", extended.bearishContainer, extended.bearish, Icons.Rounded.WarningAmber)
        else ->
            Quad("Wait for Better Price", extended.cautionContainer, extended.caution, Icons.Rounded.Info)
    }

    val summaryText = verdict.longTermSimpleVerdictSummary.ifBlank {
        when {
            verdict.goodForLongTerm.equals("Yes", ignoreCase = true) ->
                "We chose \"Good for 3–5+ Yrs\" because ${verdict.ipoName} shows encouraging business fundamentals and financial stability for patient holding."
            verdict.goodForLongTerm.equals("No", ignoreCase = true) ->
                "We chose \"Risky for Long Term\" because for a beginner planning to hold 3–5+ years, the current risks outweigh the proven rewards."
            else ->
                "We chose \"Wait for Better Price\" because watching 1–2 quarterly results after listing helps beginners confirm steady growth without overpaying on Day 1."
        }
    }

    val checks = remember(verdict) { buildBeginnerChecks(verdict) }
    val whyReasons = remember(verdict, checks) {
        verdict.longTermVerdictReasons.ifEmpty {
            deriveWhyReasonsFromChecks(verdict, checks)
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_long_term_beginner_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Friendly Verdict Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hold for 3–5+ Years?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Plain-English guide for first-time investors",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = friendlyVerdict.second,
                    border = BorderStroke(1.dp, friendlyVerdict.third.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = friendlyVerdict.first,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = friendlyVerdict.third,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // "Why We Chose This Verdict" Plain-English Explanation Box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = friendlyVerdict.second.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, friendlyVerdict.third.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("long_term_why_chosen_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = friendlyVerdict.fourth,
                            contentDescription = friendlyVerdict.first,
                            tint = friendlyVerdict.third,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Why we chose \"${friendlyVerdict.first}\"",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = friendlyVerdict.third
                        )
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (whyReasons.isNotEmpty()) {
                        HorizontalDivider(color = friendlyVerdict.third.copy(alpha = 0.25f))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            whyReasons.forEachIndexed { idx, reason ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = friendlyVerdict.third.copy(alpha = 0.16f),
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = friendlyVerdict.third,
                                            modifier = Modifier.padding(top = 2.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                    Text(
                                        text = reason,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Built-in Beginner Guide + Searchable Stock Term Glossary Box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extended.intelligenceContainer.copy(alpha = 0.38f),
                border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                activeGuideTab = if (activeGuideTab == BeginnerGuideTab.NONE) {
                                    BeginnerGuideTab.CHECKLIST
                                } else {
                                    BeginnerGuideTab.NONE
                                }
                            }
                            .testTag("beginner_long_term_coach_toggle"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = "Beginner Stock Guide",
                            tint = extended.intelligence,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Beginner Guide & Stock Term Glossary",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = extended.intelligence
                            )
                            Text(
                                text = "Learn how to judge any stock or search P/E, EBITDA, Market Cap, ROE…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (activeGuideTab != BeginnerGuideTab.NONE) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = extended.intelligence
                        )
                    }

                    // Two instant mode buttons: 60-Sec Checklist & Search Glossary
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeGuideTab == BeginnerGuideTab.CHECKLIST,
                            onClick = {
                                activeGuideTab = if (activeGuideTab == BeginnerGuideTab.CHECKLIST) {
                                    BeginnerGuideTab.NONE
                                } else {
                                    BeginnerGuideTab.CHECKLIST
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.School,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "5-Step Guide",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.intelligenceContainer,
                                selectedLabelColor = extended.intelligence,
                                selectedLeadingIconColor = extended.intelligence
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("beginner_tab_checklist")
                        )

                        FilterChip(
                            selected = activeGuideTab == BeginnerGuideTab.GLOSSARY,
                            onClick = {
                                activeGuideTab = if (activeGuideTab == BeginnerGuideTab.GLOSSARY) {
                                    BeginnerGuideTab.NONE
                                } else {
                                    BeginnerGuideTab.GLOSSARY
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Term Glossary",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.bullishContainer,
                                selectedLabelColor = extended.bullish,
                                selectedLeadingIconColor = extended.bullish
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("beginner_tab_glossary")
                        )
                    }

                    // 60-Second Beginner Checklist Panel
                    AnimatedVisibility(visible = activeGuideTab == BeginnerGuideTab.CHECKLIST) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            HorizontalDivider(color = extended.intelligence.copy(alpha = 0.25f))
                            Text(
                                text = "Think of buying a stock for 3–5+ years like becoming a silent partner in a real shop. Forget complicated stock terms — just check 5 simple things:",
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            CoachRuleItem(
                                number = "1",
                                title = "Growing sales & real profit",
                                detail = "Every year, the business should attract more customers and keep more cash profit after all expenses."
                            )
                            CoachRuleItem(
                                number = "2",
                                title = "Fair price tag (what pros call P/E)",
                                detail = "Don't overpay! Compare the share price to its yearly profit and check if similar companies cost less."
                            )
                            CoachRuleItem(
                                number = "3",
                                title = "Profit per ₹100 invested (what pros call ROE)",
                                detail = "ROE simply means: if owners put ₹100 into the company, how many rupees of profit does it make each year? ₹15+ (15%+) is great."
                            )
                            CoachRuleItem(
                                number = "4",
                                title = "Low loans (what pros call Debt)",
                                detail = "Companies with small or zero loans survive bad markets safely instead of paying all profits to banks."
                            )
                            CoachRuleItem(
                                number = "5",
                                title = "Committed founders & loyal customers",
                                detail = "Founders still owning a large chunk (50%+) plus a product customers love gives a strong 5-year safety net."
                            )
                        }
                    }

                    // Searchable Stock Term Glossary Panel
                    AnimatedVisibility(visible = activeGuideTab == BeginnerGuideTab.GLOSSARY) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = extended.intelligence.copy(alpha = 0.25f))
                            SearchableStockGlossarySection(
                                searchQuery = glossaryQuery,
                                onSearchQueryChange = { glossaryQuery = it }
                            )
                        }
                    }
                }
            }

            // Section label for the 6 Everyday Checks
            Text(
                text = "6 Simple Checks for ${verdict.ipoName}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Render the 6 Plain-English Check Cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                checks.forEach { check ->
                    PlainEnglishCheckCard(
                        check = check,
                        onLookupInGlossary = { lookup ->
                            glossaryQuery = lookup
                            activeGuideTab = BeginnerGuideTab.GLOSSARY
                        }
                    )
                }
            }

            // Plain-English Watchouts / Risks
            if (verdict.scorecard.drhpRisks.isNotEmpty()) {
                HorizontalDivider(color = extended.cardBorder)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extended.cautionContainer.copy(alpha = 0.32f),
                    border = BorderStroke(1.dp, extended.caution.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Watchouts",
                                tint = extended.caution,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "Things to Watch Out For",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.caution
                                )
                                Text(
                                    text = "Key risks disclosed in the company's official IPO filing (RHP)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        verdict.scorecard.drhpRisks.forEach { risk ->
                            Text(
                                text = "• $risk",
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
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
private fun CoachRuleItem(number: String, title: String, detail: String) {
    val extended = ProfitEarnThemeExtras.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = extended.intelligence,
            modifier = Modifier.size(20.dp)
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.padding(top = 2.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlainEnglishCheckCard(
    check: PlainEnglishCheck,
    onLookupInGlossary: (String) -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    var expanded by remember { mutableStateOf(false) }

    val (badgeLabel, badgeBg, badgeFg, badgeIcon) = when (check.signal) {
        BeginnerCheckSignal.HEALTHY -> Quad("Good Sign", extended.bullishContainer, extended.bullish, Icons.Rounded.CheckCircle)
        BeginnerCheckSignal.WATCH -> Quad("Watch Closely", extended.cautionContainer, extended.caution, Icons.Rounded.Info)
        BeginnerCheckSignal.RISK -> Quad("Red Flag", extended.bearishContainer, extended.bearish, Icons.Rounded.WarningAmber)
        BeginnerCheckSignal.INFO -> Quad("Check Filing", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Rounded.Info)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("long_term_check_${check.id}")
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = check.icon,
                    contentDescription = null,
                    tint = extended.intelligence,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = check.everydayQuestion,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg.copy(alpha = 0.85f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = badgeLabel,
                            tint = badgeFg,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = badgeFg
                        )
                    }
                }
            }

            // Company's actual finding
            Text(
                text = check.companyValue,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurface
            )

            // Expandable "What does this mean?" + direct Glossary Lookup pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    border = BorderStroke(0.5.dp, extended.cardBorder),
                    modifier = Modifier.clickable { onLookupInGlossary(check.glossaryLookupQuery) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = "Look up ${check.proTermLabel} in glossary",
                            tint = extended.bullish,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = check.proTermLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = null,
                        tint = extended.intelligence,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (expanded) "Hide explanation" else "What does this mean?",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extended.intelligence
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = extended.intelligenceContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Simple example: ${check.everydayAnalogy}",
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "What to look for: ${check.greenFlagRule}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = extended.bullish
                        )
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun buildBeginnerChecks(v: IpoDeepDiveVerdict): List<PlainEnglishCheck> {
    val sc = v.scorecard
    val series = v.yearlyFinancials.ifEmpty { v.quarterlyFinancials }

    val growthSignal = when {
        series.size >= 2 && series.last().profitCrores > 0 && series.last().revenueCrores > series.first().revenueCrores ->
            BeginnerCheckSignal.HEALTHY
        series.isNotEmpty() && series.last().profitCrores < 0 ->
            BeginnerCheckSignal.RISK
        else -> inferSignalFromText(sc.revenuePatGrowth, positiveWords = listOf("grow", "rising", "profit", "strong", "up", "surge"), riskWords = listOf("loss", "declin", "drop", "shrunk", "negative"))
    }

    val priceSignal = inferSignalFromText(
        sc.peVsPeers,
        positiveWords = listOf("fair", "reasonable", "cheaper", "discount", "attractive", "undervalued", "lower than"),
        riskWords = listOf("expensive", "overvalued", "steep", "aggressive", "high valuation", "richly priced", "loss-making", "negative p/e")
    )

    val roeSignal = inferRoeSignal(sc.roeRoce)

    val debtSignal = inferSignalFromText(
        sc.debtToEquity,
        positiveWords = listOf("debt-free", "debt free", "zero debt", "low", "minimal", "0.0", "0.1", "0.2", "0.3", "0.4", "comfortable", "safe"),
        riskWords = listOf("high debt", "heavy", "leveraged", "elevated", "above 1", "1.5x", "2.0x", "2x", "3x")
    )

    val promoterSignal = inferSignalFromText(
        sc.promoterHoldingPostIssue,
        positiveWords = listOf("50%", "55%", "60%", "65%", "70%", "75%", "80%", "high", "strong", "majority", "100% fresh"),
        riskWords = listOf("100% ofs", "complete exit", "selling out", "below 25%", "low promoter")
    )

    val moatSignal = inferSignalFromText(
        sc.businessMoat,
        positiveWords = listOf("leader", "strong brand", "monopoly", "high barrier", "patent", "loyal", "network", "differentiated", "market share"),
        riskWords = listOf("commoditized", "intense competition", "easily copied", "no clear moat", "crowded", "weak")
    )

    return listOf(
        PlainEnglishCheck(
            id = "sales_profit",
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            everydayQuestion = "1. Are Sales & Profits Growing?",
            proTermLabel = "Revenue & PAT",
            glossaryLookupQuery = "PAT",
            companyValue = sc.revenuePatGrowth,
            everydayAnalogy = "Just like checking if a neighborhood shop is getting more customers every year AND keeping more real cash profit after paying rent, staff, and taxes.",
            greenFlagRule = "Steady growth in both total sales and final profit over 2–3+ years.",
            signal = growthSignal
        ),
        PlainEnglishCheck(
            id = "price_fair",
            icon = Icons.Rounded.LocalOffer,
            everydayQuestion = "2. Is the Share Price Fair?",
            proTermLabel = "P/E Ratio",
            glossaryLookupQuery = "P/E Ratio",
            companyValue = sc.peVsPeers,
            everydayAnalogy = "Imagine buying a small business that earns ₹1 lakh profit per year. Paying ₹15 lakh (15x) is reasonable, while paying ₹80 lakh (80x) is very expensive unless it grows super fast.",
            greenFlagRule = "Priced similar to or cheaper than rival companies already trading on NSE/BSE.",
            signal = priceSignal
        ),
        PlainEnglishCheck(
            id = "profit_per_100",
            icon = Icons.Rounded.Savings,
            everydayQuestion = "3. How Much Profit Per ₹100 Invested?",
            proTermLabel = "ROE / ROCE",
            glossaryLookupQuery = "ROE",
            companyValue = sc.roeRoce,
            everydayAnalogy = "ROE stands for Return on Equity. In simple words: if owners put ₹100 into this company and it generates ₹18 profit every year, its ROE is 18%. Higher means the company uses money very smartly.",
            greenFlagRule = "Consistently 15% or more (₹15+ profit per ₹100) signals a strong, well-run business.",
            signal = roeSignal
        ),
        PlainEnglishCheck(
            id = "loans_safe",
            icon = Icons.Rounded.AccountBalance,
            everydayQuestion = "4. Are Company Loans Under Control?",
            proTermLabel = "Debt-to-Equity",
            glossaryLookupQuery = "Debt-to-Equity",
            companyValue = sc.debtToEquity,
            everydayAnalogy = "Just like a family budget — a business with little or no loans handles slow years comfortably, while heavy loans eat up profits in bank interest.",
            greenFlagRule = "Debt-free or loans below half of the company's own money (under 0.5x).",
            signal = debtSignal
        ),
        PlainEnglishCheck(
            id = "founders_skin",
            icon = Icons.Rounded.Groups,
            everydayQuestion = "5. Do Founders Still Keep a Big Share?",
            proTermLabel = "Promoter Holding",
            glossaryLookupQuery = "Promoter Holding",
            companyValue = sc.promoterHoldingPostIssue,
            everydayAnalogy = "If the founders keep owning a large piece of the company after the IPO, they stay motivated to grow it for years — if they sell everything, be extra careful.",
            greenFlagRule = "Founders retaining 50%+ ownership (and IPO money going to grow the business, not just cash out).",
            signal = promoterSignal
        ),
        PlainEnglishCheck(
            id = "hard_to_copy",
            icon = Icons.Rounded.Shield,
            everydayQuestion = "6. Why Can't Rivals Easily Copy Them?",
            proTermLabel = "Business Moat",
            glossaryLookupQuery = "Business Moat",
            companyValue = sc.businessMoat,
            everydayAnalogy = "Think of a protective wall around a castle — a loved brand, special technology, wide store network, or loyal customers that rivals cannot steal overnight.",
            greenFlagRule = "Clear reason customers stick with this company over cheaper competitors for 5+ years.",
            signal = moatSignal
        )
    )
}

private fun inferRoeSignal(text: String): BeginnerCheckSignal {
    val lower = text.lowercase()
    if (lower.contains("not disclosed") || lower.contains("not published") || lower.contains("see investorgain") || lower.contains("check ")) {
        return BeginnerCheckSignal.INFO
    }
    if (lower.contains("negative") || lower.contains("loss")) {
        return BeginnerCheckSignal.RISK
    }
    val pctMatch = Regex("""(-?\d+(?:\.\d+)?)\s*%""").find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    if (pctMatch != null) {
        return when {
            pctMatch >= 15.0 -> BeginnerCheckSignal.HEALTHY
            pctMatch >= 8.0 -> BeginnerCheckSignal.WATCH
            else -> BeginnerCheckSignal.RISK
        }
    }
    return inferSignalFromText(
        text,
        positiveWords = listOf("strong", "high", "healthy", "above 15", "efficient"),
        riskWords = listOf("weak", "poor", "low", "negative")
    )
}

private fun inferSignalFromText(
    text: String,
    positiveWords: List<String>,
    riskWords: List<String>
): BeginnerCheckSignal {
    val lower = text.lowercase()
    if (lower.contains("not disclosed") || lower.contains("not published") || lower.contains("pending") ||
        lower.contains("see investorgain") || lower.contains("check whether") || lower.contains("check total") ||
        lower.contains("check how much") || lower.contains("check what makes") || lower.contains("check rhp")
    ) {
        return BeginnerCheckSignal.INFO
    }
    if (riskWords.any { lower.contains(it) }) return BeginnerCheckSignal.RISK
    if (positiveWords.any { lower.contains(it) }) return BeginnerCheckSignal.HEALTHY
    return BeginnerCheckSignal.WATCH
}

private fun deriveWhyReasonsFromChecks(
    verdict: IpoDeepDiveVerdict,
    checks: List<PlainEnglishCheck>
): List<String> {
    val reasons = mutableListOf<String>()
    val isYes = verdict.goodForLongTerm.equals("Yes", ignoreCase = true)
    val isNo = verdict.goodForLongTerm.equals("No", ignoreCase = true)

    val prioritized = when {
        isYes -> checks.filter { it.signal == BeginnerCheckSignal.HEALTHY } +
            checks.filter { it.signal == BeginnerCheckSignal.WATCH }
        isNo -> checks.filter { it.signal == BeginnerCheckSignal.RISK } +
            checks.filter { it.signal == BeginnerCheckSignal.WATCH || it.signal == BeginnerCheckSignal.INFO }
        else -> checks.filter { it.signal == BeginnerCheckSignal.WATCH || it.signal == BeginnerCheckSignal.RISK } +
            checks.filter { it.signal == BeginnerCheckSignal.HEALTHY }
    }

    prioritized.take(3).forEach { check ->
        val topic = check.proTermLabel
        reasons.add("$topic: ${check.companyValue}")
    }

    if (reasons.size < 3 && verdict.scorecard.drhpRisks.isNotEmpty()) {
        reasons.add("Key watchpoint: ${verdict.scorecard.drhpRisks.first()}")
    }

    return reasons.distinct().take(4)
}
