package com.example.data.calculator

import com.example.data.model.IpoIssue
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class InvestorCategory(val label: String, val detail: String) {
    RETAIL(
        label = "Retail (RII)",
        detail = "Investment up to ₹2,00,000 • Eligible for Retail quota"
    ),
    SHNI(
        label = "sHNI (Small HNI)",
        detail = "Investment ₹2,00,001 – ₹10,00,000 • Non-Institutional small quota"
    ),
    BHNI(
        label = "bHNI (Big HNI)",
        detail = "Investment above ₹10,00,000 • Non-Institutional big quota"
    ),
    INCOMPLETE(
        label = "Enter Details",
        detail = "Fill issue price and applied shares to see category"
    )
}

data class IpoScenarioRow(
    val label: String,
    val gainPercent: Double,
    val listingPriceInr: Double,
    val totalProfitLossInr: Double,
    val isGmpPreset: Boolean = false
)

data class IpoCalculatorInput(
    val ipoName: String = "",
    val issuePriceInr: Double = 0.0,
    val lotSize: Int = 0,
    val appliedShares: Int = 0,
    val expectedListingPriceInr: Double = 0.0,
    val liveGmpPercent: Double? = null,
    val includeTaxAndCharges: Boolean = false
)

data class IpoCalculatorResult(
    val isValid: Boolean,
    val totalInvestmentInr: Double,
    val expectedListingValueInr: Double,
    val grossProfitLossInr: Double,
    val gainLossPercent: Double,
    val profitPerShareInr: Double,
    val profitPerLotInr: Double,
    val singleLotInvestmentInr: Double,
    val exactLotsApplied: Double,
    val isExactLotMultiple: Boolean,
    val maxRetailLots: Int,
    val investorCategory: InvestorCategory,
    val estimatedSellChargesInr: Double,
    val estimatedStcgTaxInr: Double,
    val netTakeHomeProfitInr: Double,
    val netTakeHomePercent: Double,
    val scenarios: List<IpoScenarioRow>
)

object IpoProfitCalculatorEngine {
    const val RETAIL_LIMIT_INR = 200_000.0
    const val SHNI_LIMIT_INR = 1_000_000.0

    // Indian listed equity delivery sell-side statutory + DP estimate (~0.115% + ₹16 DP)
    private const val SELL_STATUTORY_RATE = 0.00115
    private const val ESTIMATED_DP_CHARGE_INR = 16.0

    // Indian Short-Term Capital Gains (STCG) rate on listed equity (20%)
    private const val INDIA_STCG_TAX_RATE = 0.20

    fun calculate(input: IpoCalculatorInput): IpoCalculatorResult {
        val issuePrice = input.issuePriceInr.coerceAtLeast(0.0)
        val lotSize = input.lotSize.coerceAtLeast(0)
        val shares = input.appliedShares.coerceAtLeast(0)
        val listingPrice = input.expectedListingPriceInr.coerceAtLeast(0.0)

        val isValid = issuePrice > 0.0 && shares > 0
        val totalInvestment = if (isValid) issuePrice * shares else 0.0
        val expectedValue = if (isValid) listingPrice * shares else 0.0
        val grossProfit = expectedValue - totalInvestment
        val gainPct = if (totalInvestment > 0.0) (grossProfit / totalInvestment) * 100.0 else 0.0
        val profitPerShare = if (isValid) listingPrice - issuePrice else 0.0

        val singleLotCost = if (issuePrice > 0.0 && lotSize > 0) issuePrice * lotSize else 0.0
        val profitPerLot = if (isValid && lotSize > 0) profitPerShare * lotSize else 0.0
        val exactLots = if (lotSize > 0 && shares > 0) shares.toDouble() / lotSize.toDouble() else 0.0
        val isExactMultiple = lotSize <= 0 || (shares > 0 && shares % lotSize == 0)
        val maxRetailLots = if (singleLotCost > 0.0) {
            max(1, (RETAIL_LIMIT_INR / singleLotCost).toInt())
        } else {
            1
        }

        val category = when {
            !isValid -> InvestorCategory.INCOMPLETE
            totalInvestment <= RETAIL_LIMIT_INR -> InvestorCategory.RETAIL
            totalInvestment <= SHNI_LIMIT_INR -> InvestorCategory.SHNI
            else -> InvestorCategory.BHNI
        }

        val sellCharges = if (isValid && expectedValue > 0.0) {
            (expectedValue * SELL_STATUTORY_RATE) + ESTIMATED_DP_CHARGE_INR
        } else {
            0.0
        }
        val taxableGain = (grossProfit - sellCharges).coerceAtLeast(0.0)
        val stcgTax = taxableGain * INDIA_STCG_TAX_RATE
        val netTakeHome = grossProfit - sellCharges - stcgTax
        val netTakeHomePct = if (totalInvestment > 0.0) (netTakeHome / totalInvestment) * 100.0 else 0.0

        val scenarios = buildScenarios(
            issuePrice = issuePrice,
            shares = shares,
            liveGmpPercent = input.liveGmpPercent
        )

        return IpoCalculatorResult(
            isValid = isValid,
            totalInvestmentInr = totalInvestment,
            expectedListingValueInr = expectedValue,
            grossProfitLossInr = grossProfit,
            gainLossPercent = gainPct,
            profitPerShareInr = profitPerShare,
            profitPerLotInr = profitPerLot,
            singleLotInvestmentInr = singleLotCost,
            exactLotsApplied = exactLots,
            isExactLotMultiple = isExactMultiple,
            maxRetailLots = maxRetailLots,
            investorCategory = category,
            estimatedSellChargesInr = sellCharges,
            estimatedStcgTaxInr = stcgTax,
            netTakeHomeProfitInr = netTakeHome,
            netTakeHomePercent = netTakeHomePct,
            scenarios = scenarios
        )
    }

    private fun buildScenarios(
        issuePrice: Double,
        shares: Int,
        liveGmpPercent: Double?
    ): List<IpoScenarioRow> {
        if (issuePrice <= 0.0 || shares <= 0) return emptyList()

        val presets = mutableListOf(
            Triple("Bearish (-10%)", -10.0, false),
            Triple("Flat Debut (0%)", 0.0, false),
            Triple("Steady (+15%)", 15.0, false),
            Triple("Strong (+35%)", 35.0, false),
            Triple("Bumper (+75%)", 75.0, false)
        )

        if (liveGmpPercent != null && liveGmpPercent.isFinite() && abs(liveGmpPercent) >= 0.5) {
            val roundedGmp = (liveGmpPercent * 10.0).roundToInt() / 10.0
            val alreadyNear = presets.any { abs(it.second - roundedGmp) < 1.5 }
            if (!alreadyNear) {
                presets.add(Triple("Live GMP (${formatSignedPercent(roundedGmp)})", roundedGmp, true))
                presets.sortBy { it.second }
            }
        }

        return presets.map { (label, pct, isGmp) ->
            val listPrice = (issuePrice * (1.0 + pct / 100.0)).coerceAtLeast(0.0)
            val profit = (listPrice - issuePrice) * shares
            IpoScenarioRow(
                label = label,
                gainPercent = pct,
                listingPriceInr = listPrice,
                totalProfitLossInr = profit,
                isGmpPreset = isGmp
            )
        }
    }

    fun deriveExpectedListingPrice(issue: IpoIssue): Double {
        if (issue.estimatedListingPriceInr != null && issue.estimatedListingPriceInr > 0.0) {
            return (issue.estimatedListingPriceInr * 100.0).roundToLong() / 100.0
        }
        if (issue.upperPriceInr <= 0.0) return 0.0
        if (issue.gmpInr != null && issue.gmpInr.isFinite()) {
            return ((issue.upperPriceInr + issue.gmpInr).coerceAtLeast(0.0) * 100.0).roundToLong() / 100.0
        }
        val gmpPct = issue.gmpPercentEstimate
        return if (gmpPct.isFinite() && gmpPct != 0.0) {
            ((issue.upperPriceInr * (1.0 + gmpPct / 100.0)) * 100.0).roundToLong() / 100.0
        } else {
            issue.upperPriceInr
        }
    }

    /**
     * Formats INR amounts with Indian numbering commas (e.g., ₹1,47,500 or +₹14,750).
     */
    fun formatInr(amount: Double, showPlusSign: Boolean = false, showDecimals: Boolean = false): String {
        if (!amount.isFinite()) return "₹0"
        val isNegative = amount < -0.005
        val absVal = abs(amount)
        val sign = when {
            isNegative -> "-"
            showPlusSign && absVal >= 0.005 -> "+"
            else -> ""
        }

        val wholePart: Long
        val decimalSuffix: String
        if (showDecimals) {
            val roundedCents = (absVal * 100.0).roundToLong()
            wholePart = roundedCents / 100L
            val paise = (roundedCents % 100L).toInt()
            decimalSuffix = if (paise == 0) "" else String.format(Locale.US, ".%02d", paise)
        } else {
            wholePart = absVal.roundToLong()
            decimalSuffix = ""
        }

        return "${sign}₹${formatIndianDigits(wholePart)}$decimalSuffix"
    }

    fun formatCompactInr(amount: Double, showPlusSign: Boolean = false): String {
        if (!amount.isFinite()) return "₹0"
        val isNegative = amount < -0.005
        val absVal = abs(amount)
        val sign = when {
            isNegative -> "-"
            showPlusSign && absVal >= 0.005 -> "+"
            else -> ""
        }
        return when {
            absVal >= 10_000_000.0 -> String.format(Locale.US, "%s₹%.2f Cr", sign, absVal / 10_000_000.0)
            absVal >= 100_000.0 -> String.format(Locale.US, "%s₹%.2f L", sign, absVal / 100_000.0)
            else -> formatInr(amount, showPlusSign = showPlusSign, showDecimals = false)
        }
    }

    fun formatSignedPercent(value: Double): String {
        if (!value.isFinite()) return "0.0%"
        return if (abs(value) < 0.05) {
            "0.0%"
        } else {
            String.format(Locale.US, "%+.1f%%", value)
        }
    }

    fun formatEditablePrice(price: Double): String {
        if (!price.isFinite() || price <= 0.0) return ""
        val rounded = (price * 100.0).roundToLong() / 100.0
        return if (abs(rounded - rounded.roundToLong().toDouble()) < 0.001) {
            rounded.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    private fun formatIndianDigits(value: Long): String {
        val raw = value.toString()
        if (raw.length <= 3) return raw
        val lastThree = raw.takeLast(3)
        val remaining = raw.dropLast(3)
        val groupedRemaining = remaining.reversed().chunked(2).joinToString(",").reversed()
        return "$groupedRemaining,$lastThree"
    }
}
