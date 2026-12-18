package com.example.data.calculator

import com.example.data.model.IpoDeepDiveVerdict
import com.example.data.model.IpoIssue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class BeginnerRiskProfile(
    val label: String,
    val subtitle: String,
    val tag: String
) {
    CAUTIOUS("Play Safe", "Protect capital first", "risk_profile_cautious"),
    BALANCED("Balanced", "Steady gains, moderate risk", "risk_profile_balanced"),
    GROWTH("Okay With Swings", "Can handle listing ups & downs", "risk_profile_growth")
}

data class SafetyPillarCheck(
    val title: String,
    val status: String, // "STRONG", "MODERATE", "WATCH"
    val explanation: String
)

data class IpoRiskRewardAssessment(
    val investmentInr: Double,
    val lotCostInr: Double?,
    val estimatedLots: Int?,
    val listingRewardScore: Int, // 0..100
    val longTermSafetyScore: Int, // 0..100
    val estimatedUpsidePercent: Double,
    val estimatedDownsidePercent: Double, // positive magnitude, e.g. 12.0 means -12%
    val estimatedUpsideInr: Double,
    val estimatedDownsideInr: Double,
    val rewardToRiskRatio: Double, // e.g., 2.1 means 1 : 2.1
    val gmpDataAvailable: Boolean,
    val safetyGradeLabel: String, // "High Safety", "Moderate Safety", "Cautious / Wait"
    val strategyHeadline: String,
    val strategySummary: String,
    val strategyTone: String, // "BULLISH", "INTELLIGENCE", "CAUTION", "BEARISH"
    val safetyPillars: List<SafetyPillarCheck>
)

object IpoRiskRewardEngine {

    fun defaultLotCost(verdict: IpoDeepDiveVerdict, issue: IpoIssue?): Double? {
        val price = verdict.upperPriceInr.takeIf { it > 0.0 }
            ?: issue?.upperPriceInr?.takeIf { it > 0.0 }
            ?: return null
        val lot = verdict.lotSize.takeIf { it > 0 }
            ?: issue?.lotSize?.takeIf { it > 0 }
            ?: return null
        val cost = price * lot
        return cost.takeIf { it in 2_000.0..500_000.0 }
    }

    fun evaluate(
        verdict: IpoDeepDiveVerdict,
        issue: IpoIssue?,
        investmentInr: Double,
        riskProfile: BeginnerRiskProfile
    ): IpoRiskRewardAssessment {
        val safeInvestment = investmentInr.coerceIn(5_000.0, 500_000.0)
        val lotCost = defaultLotCost(verdict, issue)
        val estLots = lotCost?.let { max(1, (safeInvestment / it).roundToInt()) }

        val gmpPct = verdict.gmpPercentEstimate.takeIf { it != 0.0 }
            ?: issue?.gmpPercentEstimate?.takeIf { it != 0.0 }
            ?: 0.0
        val hasLiveGmp = gmpPct != 0.0

        val isSme = issue?.boardType?.equals("SME", ignoreCase = true) == true ||
            verdict.ipoName.contains("SME", ignoreCase = true)

        // 1. Listing Gain Reward Score (0..100)
        val gmpScore = when {
            gmpPct >= 40.0 -> 92
            gmpPct >= 25.0 -> 82
            gmpPct >= 15.0 -> 72
            gmpPct >= 8.0 -> 60
            gmpPct > 0.0 -> 48
            gmpPct < -5.0 -> 18
            gmpPct < 0.0 -> 28
            else -> when {
                verdict.goodForListingGain.equals("Yes", ignoreCase = true) -> 74
                verdict.goodForListingGain.equals("Moderate", ignoreCase = true) -> 54
                else -> 32
            }
        }
        val listingVerdictAdj = when {
            verdict.goodForListingGain.equals("Yes", ignoreCase = true) -> 8
            verdict.goodForListingGain.equals("No", ignoreCase = true) -> -14
            else -> 0
        }
        val listingRewardScore = (gmpScore + listingVerdictAdj).coerceIn(10, 98)

        // 2. Long-Term Holding Safety Pillars & Score (0..100)
        val series = verdict.yearlyFinancials.ifEmpty { verdict.quarterlyFinancials }
        val latestFin = series.lastOrNull()
        val firstFin = series.firstOrNull()

        var safetyScore = 52
        val pillars = mutableListOf<SafetyPillarCheck>()

        // Pillar A: Profitability & Sales Trend
        when {
            latestFin != null && latestFin.profitCrores > 0.0 && firstFin != null && series.size >= 2 &&
                latestFin.revenueCrores >= firstFin.revenueCrores -> {
                safetyScore += 18
                pillars.add(
                    SafetyPillarCheck(
                        title = "Growing Sales & Real Profits",
                        status = "STRONG",
                        explanation = "Audited filings show rising sales and positive net profit — a healthy base for holding 3–5+ years."
                    )
                )
            }
            latestFin != null && latestFin.profitCrores > 0.0 -> {
                safetyScore += 10
                pillars.add(
                    SafetyPillarCheck(
                        title = "Profitable Business",
                        status = "MODERATE",
                        explanation = "The company is profitable in its latest filing, though tracking 1–2 post-listing quarters helps confirm consistency."
                    )
                )
            }
            latestFin != null && latestFin.profitCrores < 0.0 -> {
                safetyScore -= 18
                pillars.add(
                    SafetyPillarCheck(
                        title = "Currently Loss-Making",
                        status = "WATCH",
                        explanation = "Latest audited period shows a net loss, making long-term holding riskier for first-time investors."
                    )
                )
            }
            else -> {
                safetyScore -= 4
                pillars.add(
                    SafetyPillarCheck(
                        title = "Limited Financial History",
                        status = "MODERATE",
                        explanation = "Multi-year audited profit trends aren't fully listed yet — check final RHP figures before holding long term."
                    )
                )
            }
        }

        // Pillar B: Valuation (P/E vs Peers) & Debt Comfort
        val subjectPeer = verdict.peerComparisons.firstOrNull { it.isIpoSubject }
        val listedPeers = verdict.peerComparisons.filter { !it.isIpoSubject }
        val avgPeerPe = listedPeers.mapNotNull { it.peRatio }.takeIf { it.isNotEmpty() }?.average()
        val subjectPe = subjectPeer?.peRatio
        val subjectDebt = subjectPeer?.debtToEquity
        val subjectRoe = subjectPeer?.roePercent

        val peIsExpensive = subjectPe != null && avgPeerPe != null && avgPeerPe > 0.0 && subjectPe > avgPeerPe * 1.25
        val peIsFair = subjectPe != null && avgPeerPe != null && avgPeerPe > 0.0 && subjectPe <= avgPeerPe * 1.05
        val debtIsLow = subjectDebt != null && subjectDebt <= 0.5
        val debtIsHigh = subjectDebt != null && subjectDebt > 1.2

        when {
            (peIsFair || (subjectRoe != null && subjectRoe >= 15.0)) && !debtIsHigh -> {
                safetyScore += 14
                pillars.add(
                    SafetyPillarCheck(
                        title = "Fair Pricing & Healthy Balance Sheet",
                        status = "STRONG",
                        explanation = "Valuation and efficiency stack up sensibly against listed industry rivals without heavy loan stress."
                    )
                )
            }
            peIsExpensive || debtIsHigh -> {
                safetyScore -= 12
                val reason = when {
                    peIsExpensive && debtIsHigh -> "Price is steeper than listed rivals and loans are elevated."
                    peIsExpensive -> "IPO share price asks a notable premium over listed industry peers."
                    else -> "Debt-to-Equity is elevated, which adds risk if business slows down."
                }
                pillars.add(
                    SafetyPillarCheck(
                        title = "Valuation / Loan Watchpoint",
                        status = "WATCH",
                        explanation = reason
                    )
                )
            }
            debtIsLow -> {
                safetyScore += 8
                pillars.add(
                    SafetyPillarCheck(
                        title = "Low Company Loans",
                        status = "STRONG",
                        explanation = "Low Debt-to-Equity ratio gives the business a strong safety cushion during market dips."
                    )
                )
            }
            else -> {
                pillars.add(
                    SafetyPillarCheck(
                        title = "Peer Pricing Check",
                        status = "MODERATE",
                        explanation = "Compare the Peer Comparison table above once full RHP valuation ratios settle."
                    )
                )
            }
        }

        // Pillar C: Long-Term Verdict & Market Liquidity Cushion
        when {
            verdict.goodForLongTerm.equals("Yes", ignoreCase = true) && !isSme -> {
                safetyScore += 12
                pillars.add(
                    SafetyPillarCheck(
                        title = "Mainboard Stability & Long-Term Fit",
                        status = "STRONG",
                        explanation = "Mainboard liquidity and constructive 3–5+ year outlook support patient holding."
                    )
                )
            }
            isSme -> {
                safetyScore -= 14
                pillars.add(
                    SafetyPillarCheck(
                        title = "SME Board Swing Risk",
                        status = "WATCH",
                        explanation = "SME IPOs trade in fixed lots with sharper price swings and lower liquidity — best for experienced investors."
                    )
                )
            }
            verdict.goodForLongTerm.equals("No", ignoreCase = true) -> {
                safetyScore -= 16
                pillars.add(
                    SafetyPillarCheck(
                        title = "Better Watched After Listing",
                        status = "WATCH",
                        explanation = "Current fundamentals favor waiting for post-listing performance instead of locking money for years."
                    )
                )
            }
            else -> {
                pillars.add(
                    SafetyPillarCheck(
                        title = "Wait-for-Dip Flexibility",
                        status = "MODERATE",
                        explanation = "You don't need to rush on Day 1 — letting listing hype cool off often gives calmer entry prices."
                    )
                )
            }
        }

        // Light alignment with ProfitEarn overall score
        safetyScore = ((safetyScore * 0.8) + (verdict.profitEarnScore * 0.2)).roundToInt().coerceIn(12, 95)

        val safetyGrade = when {
            safetyScore >= 70 -> "High Safety"
            safetyScore >= 48 -> "Moderate Safety"
            else -> "Cautious / Wait"
        }

        // 3. Listing Upside vs Downside Risk Estimation (in % and ₹)
        val upsidePct = when {
            hasLiveGmp && gmpPct > 0.0 -> gmpPct.coerceAtMost(120.0)
            hasLiveGmp && gmpPct < 0.0 -> 0.0
            verdict.goodForListingGain.equals("Yes", ignoreCase = true) -> 18.0
            verdict.goodForListingGain.equals("Moderate", ignoreCase = true) -> 8.0
            else -> 3.0
        }

        // Realistic downside buffer based on board type, safety score, and negative GMP
        val baseDownsidePct = when {
            hasLiveGmp && gmpPct < 0.0 -> max(abs(gmpPct), if (isSme) 18.0 else 10.0)
            isSme && safetyScore < 55 -> 22.0
            isSme -> 16.0
            safetyScore >= 70 -> 7.5
            safetyScore >= 50 -> 11.0
            else -> 15.0
        }.coerceIn(5.0, 35.0)

        val upsideInr = safeInvestment * (upsidePct / 100.0)
        val downsideInr = safeInvestment * (baseDownsidePct / 100.0)
        val ratio = if (baseDownsidePct > 0.0) upsidePct / baseDownsidePct else 0.0

        // 4. Beginner Strategy Recommendation tailored to Risk Profile
        val (headline, summary, tone) = buildStrategyAdvice(
            ipoName = verdict.ipoName,
            listingScore = listingRewardScore,
            safetyScore = safetyScore,
            ratio = ratio,
            hasLiveGmp = hasLiveGmp,
            isSme = isSme,
            riskProfile = riskProfile
        )

        return IpoRiskRewardAssessment(
            investmentInr = safeInvestment,
            lotCostInr = lotCost,
            estimatedLots = estLots,
            listingRewardScore = listingRewardScore,
            longTermSafetyScore = safetyScore,
            estimatedUpsidePercent = upsidePct,
            estimatedDownsidePercent = baseDownsidePct,
            estimatedUpsideInr = upsideInr,
            estimatedDownsideInr = downsideInr,
            rewardToRiskRatio = ratio,
            gmpDataAvailable = hasLiveGmp,
            safetyGradeLabel = safetyGrade,
            strategyHeadline = headline,
            strategySummary = summary,
            strategyTone = tone,
            safetyPillars = pillars
        )
    }

    private fun buildStrategyAdvice(
        ipoName: String,
        listingScore: Int,
        safetyScore: Int,
        ratio: Double,
        hasLiveGmp: Boolean,
        isSme: Boolean,
        riskProfile: BeginnerRiskProfile
    ): Triple<String, String, String> {
        val gmpCaveat = if (!hasLiveGmp) " (Note: live GMP isn't active yet, so listing upside is an estimate.)" else ""

        return when {
            listingScore >= 68 && safetyScore >= 68 && ratio >= 1.5 -> Triple(
                "Strong All-Rounder (Listing + Hold)",
                "$ipoName offers both healthy listing-day reward and solid long-term safety. ${
                    if (riskProfile == BeginnerRiskProfile.CAUTIOUS) {
                        "Even for cautious beginners, booking partial profits on listing day and holding the rest is a balanced move."
                    } else {
                        "Fits a apply-and-hold approach with comfortable risk-to-reward."
                    }
                }$gmpCaveat",
                "BULLISH"
            )
            listingScore >= 66 && safetyScore < 58 -> Triple(
                "Better for Listing Gains Than Long-Term Hold",
                if (riskProfile == BeginnerRiskProfile.CAUTIOUS) {
                    "Short-term GMP buzz looks upbeat, but long-term safety is modest. For a Play Safe beginner, consider either skipping or exiting promptly on listing day.$gmpCaveat"
                } else {
                    "Listing-day momentum outpaces long-term fundamentals. If allotted, consider locking in listing gains rather than holding for 3–5+ years.$gmpCaveat"
                },
                "INTELLIGENCE"
            )
            listingScore < 52 && safetyScore >= 66 -> Triple(
                "Long-Term Quality Over Quick Listing Pop",
                "Listing-day pop looks muted, so don't expect overnight fireworks. Because business safety is solid, beginners can let $ipoName list first and buy calmly on dips for 3–5+ years.$gmpCaveat",
                "INTELLIGENCE"
            )
            isSme && riskProfile == BeginnerRiskProfile.CAUTIOUS -> Triple(
                "High Volatility for a Play Safe Profile",
                "$ipoName is an SME issue with larger fixed lot sizes and sharper post-listing swings. Beginners prioritizing safety are usually better off sticking to Mainboard IPOs.$gmpCaveat",
                "BEARISH"
            )
            listingScore < 45 && safetyScore < 48 -> Triple(
                "Risk Outweighs Reward — Safer to Skip",
                "Both the listing cushion and long-term safety score are weak right now. Protecting your cash and waiting for stronger opportunities is the smartest beginner move.$gmpCaveat",
                "BEARISH"
            )
            else -> Triple(
                "Moderate Risk — Wait for Day-3 Demand",
                "The balance between listing reward and long-term safety is middling. Watch final-day institutional (QIB) bidding before committing your money.$gmpCaveat",
                "CAUTION"
            )
        }
    }
}
