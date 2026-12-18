package com.example.data.calculator

import com.example.data.model.IpoGmpTrendPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class ParsedPriceBand(
    val lowerPriceInr: Double,
    val upperPriceInr: Double,
    val displayBand: String,
    val isFixedPrice: Boolean
) {
    val isUsable: Boolean
        get() = upperPriceInr > 0.0
}

data class GmpListingMathResult(
    val lowerPriceInr: Double,
    val upperPriceInr: Double,
    val priceBandDisplay: String,
    val gmpInr: Double?,
    val gmpPercent: Double?,
    val estListingLowerInr: Double?,
    val estListingUpperInr: Double?,
    val estListingDisplay: String,
    val gmpDisplay: String,
    val listingGainSummary: String,
    val estLotGainInr: Double?,
    val minLotInvestmentInr: Double?,
    val minRetailDisplay: String,
    val mathFormulaExplanation: String,
    val isAppCalculated: Boolean
)

/**
 * Deterministic mathematical engine for IPO Price Band extraction and GMP / Listing Gain calculation.
 *
 * Because SEBI restricts financial websites from commercially displaying projected listing prices,
 * GMP percentages, or expected listing gains, websites frequently blank out those columns.
 * This engine resolves usable price bands from any available source and mathematically computes
 * missing GMP ₹, GMP %, Estimated Listing Price, and per-lot Listing Gain from partial inputs.
 */
object IpoPricingMath {

    private const val MAX_REASONABLE_IPO_PRICE = 250_000.0
    private val INVALID_TEXT_TOKENS = setOf("", "-", "--", "n/a", "na", "tba", "null", "awaiting", "pending")

    /**
     * Parses a raw price band cell or string (e.g., "₹285 - ₹300", "285 to 300", "₹450", "1,240-1,305")
     * and/or separate min/max hints into a clean [ParsedPriceBand].
     */
    fun parsePriceBand(
        raw: String?,
        minHint: Double? = null,
        maxHint: Double? = null
    ): ParsedPriceBand {
        val cleaned = raw.orEmpty()
            .replace("&#8377;", "₹")
            .replace(",", "")
            .trim()

        val hintLower = minHint?.takeIf { it.isFinite() && it > 0.0 && it < MAX_REASONABLE_IPO_PRICE }
        val hintUpper = maxHint?.takeIf { it.isFinite() && it > 0.0 && it < MAX_REASONABLE_IPO_PRICE }

        val validNumbers = if (cleaned.lowercase() in INVALID_TEXT_TOKENS) {
            emptyList()
        } else {
            // Avoid accidentally grabbing trailing "per 10 shares" or percentage annotations
            val primarySegment = cleaned
                .substringBefore("per equity", cleaned)
                .substringBefore("per share", cleaned)
                .replace(Regex("[+-]?\\d+(?:\\.\\d+)?%"), " ")
            Regex("(\\d+(?:\\.\\d+)?)")
                .findAll(primarySegment)
                .mapNotNull { it.groupValues[1].toDoubleOrNull() }
                .filter { it > 0.0 && it < MAX_REASONABLE_IPO_PRICE }
                .toList()
        }

        val resolvedLower: Double
        val resolvedUpper: Double

        when {
            validNumbers.size >= 2 -> {
                val a = validNumbers[0]
                val b = validNumbers[1]
                // Guard against false pair where second number is unreasonably smaller (noise)
                if (b >= a * 0.5 && abs(b - a) <= a * 2.0) {
                    resolvedLower = min(a, b)
                    resolvedUpper = max(a, b)
                } else {
                    resolvedLower = b
                    resolvedUpper = b
                }
            }
            validNumbers.size == 1 -> {
                val single = validNumbers.first()
                resolvedLower = if (hintLower != null && hintLower <= single) hintLower else single
                resolvedUpper = if (hintUpper != null && hintUpper >= single) hintUpper else single
            }
            hintLower != null || hintUpper != null -> {
                val lo = hintLower ?: hintUpper ?: 0.0
                val hi = hintUpper ?: hintLower ?: 0.0
                resolvedLower = min(lo, hi)
                resolvedUpper = max(lo, hi)
            }
            else -> {
                return ParsedPriceBand(
                    lowerPriceInr = 0.0,
                    upperPriceInr = 0.0,
                    displayBand = "TBA",
                    isFixedPrice = false
                )
            }
        }

        val isFixed = abs(resolvedUpper - resolvedLower) < 0.01
        val display = if (isFixed) {
            formatBandPrice(resolvedUpper)
        } else {
            "${formatBandPrice(resolvedLower)} – ${formatBandPrice(resolvedUpper)}"
        }

        return ParsedPriceBand(
            lowerPriceInr = roundTwoDecimals(resolvedLower),
            upperPriceInr = roundTwoDecimals(resolvedUpper),
            displayBand = display,
            isFixedPrice = isFixed
        )
    }

    /**
     * Scans news headlines / RSS snippets / key-fact strings to recover a usable price band when
     * primary feeds show "TBA" or omit the band. Filters out issue sizes (Cr/Lakh), lot sizes,
     * and face value numbers.
     */
    fun extractPriceBandFromTexts(texts: List<String>): ParsedPriceBand {
        if (texts.isEmpty()) return parsePriceBand(null)

        val rangePatterns = listOf(
            Regex(
                """(?:price\s*band|issue\s*price|ipo\s*price|band\s*(?:of|at|fixed\s*at)|price\s*range)[^0-9₹r]{0,20}(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d+)?)\s*(?:-|–|to)\s*(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d+)?)""",
                RegexOption.IGNORE_CASE
            ),
            Regex(
                """(?:₹|rs\.?|inr)\s*(\d[\d,]*(?:\.\d+)?)\s*(?:-|–|to)\s*(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d+)?)\s*(?:per\s*(?:equity\s*)?share|apiece|band)""",
                RegexOption.IGNORE_CASE
            )
        )

        val singlePatterns = listOf(
            Regex(
                """(?:fixed\s*price|issue\s*price|cap\s*price|cut[- ]?off\s*price|upper\s*(?:price\s*)?band|price\s*band\s*(?:fixed\s*at|of))[^0-9₹r]{0,18}(?:₹|rs\.?|inr)\s*(\d[\d,]*(?:\.\d+)?)(?!\s*(?:cr|crore|lakh|lac|%))""",
                RegexOption.IGNORE_CASE
            )
        )

        val floorPattern = Regex(
            """floor\s*price[^0-9₹r]{0,15}(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d+)?)""",
            RegexOption.IGNORE_CASE
        )
        val capPattern = Regex(
            """cap\s*price[^0-9₹r]{0,15}(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d+)?)""",
            RegexOption.IGNORE_CASE
        )

        var discoveredFloor: Double? = null
        var discoveredCap: Double? = null

        for (raw in texts) {
            if (raw.isBlank()) continue
            val text = raw.replace("&#8377;", "₹")

            for (regex in rangePatterns) {
                val match = regex.find(text) ?: continue
                val n1 = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
                val n2 = match.groupValues[2].replace(",", "").toDoubleOrNull() ?: continue
                // Skip tiny face-value ranges or huge issue-size numbers
                if (n1 in 10.0..50_000.0 && n2 in 10.0..50_000.0 && n2 >= n1 && n2 <= n1 * 2.5) {
                    return parsePriceBand(null, minHint = n1, maxHint = n2)
                }
            }

            if (discoveredFloor == null) {
                discoveredFloor = floorPattern.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
                    ?.takeIf { it in 10.0..50_000.0 }
            }
            if (discoveredCap == null) {
                discoveredCap = capPattern.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
                    ?.takeIf { it in 10.0..50_000.0 }
            }
            if (discoveredFloor != null && discoveredCap != null && discoveredCap >= discoveredFloor) {
                return parsePriceBand(null, minHint = discoveredFloor, maxHint = discoveredCap)
            }

            for (regex in singlePatterns) {
                val match = regex.find(text) ?: continue
                val price = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
                if (price in 15.0..50_000.0) {
                    return parsePriceBand(null, minHint = price, maxHint = price)
                }
            }
        }

        if (discoveredCap != null) {
            return parsePriceBand(null, minHint = discoveredFloor ?: discoveredCap, maxHint = discoveredCap)
        }
        return parsePriceBand(null)
    }

    /**
     * Extracts a signed rupee amount from raw GMP or Listing cells (handles "-₹15", "+ ₹45", "₹0"),
     * ignoring percentage segments like "(+15.0%)" so a % value is never misread as a rupee price.
     */
    fun extractSignedRupeeNumber(raw: String?): Double? {
        val text = raw.orEmpty().trim()
        if (text.lowercase() in INVALID_TEXT_TOKENS) return null
        val withoutPct = text
            .replace("&#8377;", "₹")
            .replace(Regex("\\([+-]?\\d+(?:\\.\\d+)?%\\)"), " ")
            .replace(Regex("[+-]?\\d+(?:\\.\\d+)?%"), " ")
            .replace(",", "")
            .replace(Regex("(₹|Rs\\.?|INR)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("([+-])\\s+(\\d)"), "$1$2")
            .trim()
        if (withoutPct.lowercase() in INVALID_TEXT_TOKENS) return null
        return Regex("([+-]?\\d+(?:\\.\\d+)?)").find(withoutPct)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    /**
     * Extracts percentage value from text such as "₹45 (15.0%)" or "+22.5%".
     */
    fun extractPercentNumber(raw: String?): Double? {
        val text = raw.orEmpty()
        if (text.isBlank()) return null
        val match = Regex("\\(([+-]?\\d+(?:\\.\\d+)?)%\\)|([+-]?\\d+(?:\\.\\d+)?)%").find(text) ?: return null
        return (match.groupValues[1].ifBlank { match.groupValues[2] }).toDoubleOrNull()
    }

    /**
     * Mathematically resolves GMP ₹, GMP %, Estimated Listing Price Range, and Per-Lot Listing Gain
     * from whichever combination of inputs is available.
     */
    fun calculateGmpAndListingMath(
        lowerPriceInr: Double = 0.0,
        upperPriceInr: Double = 0.0,
        lotSize: Int = 0,
        rawGmpInr: Double? = null,
        rawGmpPct: Double? = null,
        rawEstListingInr: Double? = null
    ): GmpListingMathResult {
        val validEst = rawEstListingInr?.takeIf { it.isFinite() && it > 0.0 && it < MAX_REASONABLE_IPO_PRICE }
        val validRawGmp = rawGmpInr?.takeIf { it.isFinite() && abs(it) < MAX_REASONABLE_IPO_PRICE }
        val validRawPct = rawGmpPct?.takeIf { it.isFinite() && it in -95.0..500.0 }

        // Resolve usable upper & lower band prices (including back-solving upper price if site only gave Est Listing & GMP)
        var upper = upperPriceInr.takeIf { it.isFinite() && it > 0.0 && it < MAX_REASONABLE_IPO_PRICE } ?: 0.0
        var lower = lowerPriceInr.takeIf { it.isFinite() && it > 0.0 && it < MAX_REASONABLE_IPO_PRICE } ?: upper

        if (upper <= 0.0 && validEst != null && validRawGmp != null) {
            val backSolved = validEst - validRawGmp
            if (backSolved in 1.0..MAX_REASONABLE_IPO_PRICE) {
                upper = roundTwoDecimals(backSolved)
                lower = upper
            }
        } else if (upper <= 0.0 && validRawGmp != null && validRawPct != null && abs(validRawPct) >= 0.5 &&
            ((validRawGmp >= 0.0 && validRawPct > 0.0) || (validRawGmp < 0.0 && validRawPct < 0.0))
        ) {
            val backSolved = (validRawGmp / validRawPct) * 100.0
            if (backSolved in 1.0..MAX_REASONABLE_IPO_PRICE) {
                upper = roundTwoDecimals(backSolved)
                lower = upper
            }
        }

        if (lower <= 0.0 || lower > upper) lower = upper

        val bandDisplay = when {
            upper <= 0.0 -> "TBA"
            abs(upper - lower) < 0.01 -> formatBandPrice(upper)
            else -> "${formatBandPrice(lower)} – ${formatBandPrice(upper)}"
        }

        // Resolve GMP in ₹
        val resolvedGmpInr: Double? = when {
            validRawGmp != null -> validRawGmp
            upper > 0.0 && validEst != null -> roundTwoDecimals(validEst - upper)
            upper > 0.0 && validRawPct != null -> roundTwoDecimals(upper * (validRawPct / 100.0))
            else -> null
        }

        // Always compute exact mathematical GMP % when upperPriceInr and gmpInr are both known
        val resolvedGmpPct: Double? = when {
            upper > 0.0 && resolvedGmpInr != null -> (resolvedGmpInr / upper) * 100.0
            validRawPct != null -> validRawPct
            else -> null
        }

        // Compute Estimated Listing Price & Range
        val estListingUpper: Double? = when {
            upper > 0.0 && resolvedGmpInr != null -> roundTwoDecimals((upper + resolvedGmpInr).coerceAtLeast(0.0))
            validEst != null -> roundTwoDecimals(validEst)
            else -> null
        }
        val estListingLower: Double? = when {
            lower > 0.0 && resolvedGmpInr != null -> roundTwoDecimals((lower + resolvedGmpInr).coerceAtLeast(0.0))
            estListingUpper != null -> estListingUpper
            else -> null
        }

        val safeLotSize = lotSize.coerceAtLeast(0)
        val minLotInvestment = if (upper > 0.0 && safeLotSize > 0) roundTwoDecimals(upper * safeLotSize) else null
        val minRetailDisplay = if (minLotInvestment != null) {
            IpoProfitCalculatorEngine.formatInr(minLotInvestment, showPlusSign = false, showDecimals = false)
        } else {
            "TBA"
        }

        val estLotGain = if (resolvedGmpInr != null && safeLotSize > 0) {
            roundTwoDecimals(resolvedGmpInr * safeLotSize)
        } else {
            null
        }

        val gmpDisplay = when {
            resolvedGmpInr != null && resolvedGmpPct != null -> {
                val rupeeStr = formatSignedInrSmart(resolvedGmpInr)
                val pctStr = IpoProfitCalculatorEngine.formatSignedPercent(resolvedGmpPct)
                "$rupeeStr ($pctStr)"
            }
            resolvedGmpInr != null -> "${formatSignedInrSmart(resolvedGmpInr)} (Band TBA)"
            resolvedGmpPct != null -> IpoProfitCalculatorEngine.formatSignedPercent(resolvedGmpPct)
            else -> "Awaiting GMP"
        }

        val estListingDisplay = when {
            estListingLower != null && estListingUpper != null -> {
                if (abs(estListingUpper - estListingLower) < 0.5) {
                    formatBandPrice(estListingUpper)
                } else {
                    "${formatBandPrice(estListingLower)} – ${formatBandPrice(estListingUpper)}"
                }
            }
            upper > 0.0 -> "Awaiting GMP"
            else -> "Awaiting Price Band / GMP"
        }

        val listingGainSummary = when {
            resolvedGmpPct != null && resolvedGmpInr != null -> buildString {
                append(IpoProfitCalculatorEngine.formatSignedPercent(resolvedGmpPct))
                append(" (${formatSignedInrSmart(resolvedGmpInr)}/sh")
                if (estLotGain != null) {
                    append(" • ${IpoProfitCalculatorEngine.formatInr(estLotGain, showPlusSign = true)}/lot")
                }
                append(")")
            }
            resolvedGmpPct != null -> IpoProfitCalculatorEngine.formatSignedPercent(resolvedGmpPct)
            resolvedGmpInr != null -> "${formatSignedInrSmart(resolvedGmpInr)}/sh"
            else -> "Awaiting GMP"
        }

        val wasCalculated = upper > 0.0 && resolvedGmpInr != null &&
            (rawEstListingInr == null || rawGmpPct == null || rawGmpInr == null)

        val formulaExplanation = when {
            upper > 0.0 && resolvedGmpInr != null && estListingUpper != null && resolvedGmpPct != null -> buildString {
                append("App Calc: Cut-off ")
                append(formatBandPrice(upper))
                append(" ")
                append(if (resolvedGmpInr >= 0) "+ " else "- ")
                append("GMP ")
                append(formatBandPrice(abs(resolvedGmpInr)))
                append(" = ")
                append(formatBandPrice(estListingUpper))
                append(" (${IpoProfitCalculatorEngine.formatSignedPercent(resolvedGmpPct)}")
                if (estLotGain != null && safeLotSize > 0) {
                    append(" • ${IpoProfitCalculatorEngine.formatInr(estLotGain, showPlusSign = true)} for $safeLotSize sh lot")
                }
                append(")")
            }
            upper > 0.0 -> "Issue Cap Price: ${formatBandPrice(upper)} • Live GMP not active yet."
            else -> "Price band not announced yet — listing gain math activates once the band is published."
        }

        return GmpListingMathResult(
            lowerPriceInr = lower,
            upperPriceInr = upper,
            priceBandDisplay = bandDisplay,
            gmpInr = resolvedGmpInr,
            gmpPercent = resolvedGmpPct,
            estListingLowerInr = estListingLower,
            estListingUpperInr = estListingUpper,
            estListingDisplay = estListingDisplay,
            gmpDisplay = gmpDisplay,
            listingGainSummary = listingGainSummary,
            estLotGainInr = estLotGain,
            minLotInvestmentInr = minLotInvestment,
            minRetailDisplay = minRetailDisplay,
            mathFormulaExplanation = formulaExplanation,
            isAppCalculated = wasCalculated || (upper > 0.0 && resolvedGmpInr != null)
        )
    }

    /**
     * Ensures every daily GMP trend point has mathematically derived [IpoGmpTrendPoint.gmpPercent]
     * and [IpoGmpTrendPoint.estimatedListingInr] even when websites omit IPO Price / Est Listing columns.
     */
    fun backfillGmpTrendPoints(
        trend: List<IpoGmpTrendPoint>,
        upperPriceInr: Double
    ): List<IpoGmpTrendPoint> {
        if (trend.isEmpty()) return emptyList()
        return trend.mapIndexed { idx, pt ->
            val pct = pt.gmpPercent ?: if (upperPriceInr > 0.0) {
                (pt.gmpInr / upperPriceInr) * 100.0
            } else {
                null
            }
            val est = pt.estimatedListingInr?.takeIf { it > 0.0 } ?: if (upperPriceInr > 0.0) {
                roundTwoDecimals((upperPriceInr + pt.gmpInr).coerceAtLeast(0.0))
            } else {
                null
            }
            val delta = if (idx == 0) 0.0 else pt.gmpInr - trend[idx - 1].gmpInr
            pt.copy(
                gmpPercent = pct,
                estimatedListingInr = est,
                deltaInr = delta
            )
        }
    }

    fun formatBandPrice(price: Double): String {
        if (!price.isFinite() || price <= 0.0) return "TBA"
        val rounded = roundTwoDecimals(price)
        val hasDecimals = abs(rounded - rounded.roundToLong().toDouble()) >= 0.005
        return IpoProfitCalculatorEngine.formatInr(rounded, showPlusSign = false, showDecimals = hasDecimals)
    }

    private fun formatSignedInrSmart(amount: Double): String {
        val rounded = roundTwoDecimals(amount)
        val hasDecimals = abs(rounded - rounded.roundToLong().toDouble()) >= 0.005
        return if (abs(rounded) < 0.005) {
            "₹0"
        } else {
            IpoProfitCalculatorEngine.formatInr(rounded, showPlusSign = true, showDecimals = hasDecimals)
        }
    }

    private fun roundTwoDecimals(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
