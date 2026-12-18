package com.example.data.model

enum class FreeLlmModel(
    val modelId: String,
    val shortLabel: String,
    val providerLabel: String
) {
    OPENROUTER_FREE(
        modelId = "openrouter/free",
        shortLabel = "Auto Free",
        providerLabel = "OpenRouter Free Router ($0 Fast)"
    ),
    NEMOTRON_LIGHTNING(
        modelId = "nvidia/nemotron-3.5-lightning:free",
        shortLabel = "Nemotron Fast",
        providerLabel = "NVIDIA Nemotron 3.5 Lightning (:free)"
    ),
    GEMMA_4_31B(
        modelId = "google/gemma-4-31b-it:free",
        shortLabel = "Gemma 4 31B",
        providerLabel = "Google Gemma 4 31B (:free)"
    ),
    NEMOTRON_ULTRA(
        modelId = "nvidia/nemotron-3-ultra-550b-a55b:free",
        shortLabel = "Nemotron Ultra",
        providerLabel = "NVIDIA Nemotron 3 Ultra (:free)"
    ),
    GEMINI_SEARCH(
        modelId = "gemini-4-hydrogen",
        shortLabel = "Gemini Backup",
        providerLabel = "Gemini 4 Hydrogen (Fallback)"
    );

    val usesGeminiSearch: Boolean
        get() = this == GEMINI_SEARCH

    companion object {
        val FALLBACK_CHAIN: List<String> = listOf(
            "openrouter/free",
            "nvidia/nemotron-3.5-lightning:free",
            "google/gemma-4-31b-it:free",
            "nvidia/nemotron-3-ultra-550b-a55b:free"
        )

        fun fromId(id: String): FreeLlmModel =
            entries.firstOrNull { it.modelId == id } ?: OPENROUTER_FREE

        fun isAllowedOpenRouterFreeModel(modelId: String): Boolean =
            modelId == "openrouter/free" ||
                (modelId.endsWith(":free") && !modelId.contains(":online"))

        fun isAllowedFreeModel(modelId: String): Boolean =
            modelId == "gemini-4-hydrogen" || isAllowedOpenRouterFreeModel(modelId)
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class NewsCitation(
    val title: String,
    val source: String,
    val url: String,
    val snippet: String = "",
    val publishedAt: String = "",
    val publishedAtMs: Long = 0L
)

data class TickerQuote(
    val symbol: String,
    val displayName: String,
    val region: String,
    val price: Double,
    val change: Double,
    val changePercent: Double,
    val currency: String,
    val dayHigh: Double = price,
    val dayLow: Double = price,
    val volume: Long = 0L,
    val avgVolume: Long = 0L,
    val sparkline: List<Double> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val volumeSpikeRatio: Double
        get() = if (avgVolume > 0L && volume > 0L) volume.toDouble() / avgVolume.toDouble() else 1.0
}

enum class IpoStatus(val label: String) {
    OPEN("Open Now"),
    UPCOMING("Upcoming"),
    LISTED("Recently Listed"),
    DRHP_PIPELINE("DRHP Watchlist")
}

data class IpoIssue(
    val id: String,
    val companyName: String,
    val sector: String,
    val boardType: String, // "Mainboard" or "SME"
    val status: IpoStatus,
    val openDate: String,
    val closeDate: String,
    val openDateIso: String = "",
    val closeDateIso: String = "",
    val listingDateIso: String = "",
    val priceBandInr: String,
    val upperPriceInr: Double,
    val lotSize: Int,
    val minRetailInvestmentInr: String,
    val issueSizeSummary: String,
    val freshVsOfs: String,
    val qibSub: String,
    val niiSub: String,
    val retailSub: String,
    val totalSub: String,
    val gmpRupeesText: String,
    val gmpPercentEstimate: Double,
    val quickVerdict: String,
    val detailUrl: String = "",
    val citations: List<NewsCitation> = emptyList(),
    val lowerPriceInr: Double = 0.0,
    val gmpInr: Double? = null,
    val estimatedListingPriceInr: Double? = null,
    val estimatedListingRangeText: String = "",
    val estimatedLotGainInr: Double? = null
)

data class FundamentalScorecard(
    val revenuePatGrowth: String,
    val peVsPeers: String,
    val roeRoce: String,
    val debtToEquity: String,
    val promoterHoldingPostIssue: String,
    val businessMoat: String,
    val drhpRisks: List<String>
)

data class IpoFinancialPeriod(
    val periodLabel: String,
    val revenueCrores: Double,
    val profitCrores: Double,
    val assetsCrores: Double,
    val profitMarginPercent: Double? = null
) {
    val effectiveMarginPercent: Double?
        get() = profitMarginPercent ?: if (revenueCrores > 0.0) {
            (profitCrores / revenueCrores) * 100.0
        } else {
            null
        }
}

data class FinancialHealthTag(
    val label: String,
    val polarity: String, // POSITIVE, CAUTION, RISK
    val explanation: String
)

data class IpoPeerMetricRow(
    val companyName: String,
    val ticker: String = "",
    val isIpoSubject: Boolean = false,
    val peRatio: Double? = null,
    val roePercent: Double? = null,
    val debtToEquity: Double? = null
)

data class IpoSubscriptionDayPoint(
    val dayLabel: String, // e.g., "Day 1", "Day 2", "Day 3"
    val dateLabel: String = "", // e.g., "09 Dec"
    val qibMultiple: Double = 0.0,
    val niiMultiple: Double = 0.0,
    val retailMultiple: Double = 0.0,
    val totalMultiple: Double = 0.0
)

data class IpoGmpTrendPoint(
    val dateLabel: String, // e.g., "06 Dec"
    val gmpInr: Double,
    val gmpPercent: Double? = null,
    val estimatedListingInr: Double? = null,
    val deltaInr: Double = 0.0, // +ve = increase vs prev day, -ve = decrease
    val lastUpdatedLabel: String = ""
)

data class IpoDeepDiveVerdict(
    val ipoName: String,
    val liveStatusLabel: String = "",
    val issueDatesSummary: String = "",
    val upperPriceInr: Double = 0.0,
    val lotSize: Int = 0,
    val gmpPercentEstimate: Double = 0.0,
    val overallVerdict: String, // STRONG APPLY, APPLY FOR LISTING GAINS ONLY, NEUTRAL / HIGH RISK, AVOID
    val profitEarnScore: Int, // 0..100
    val plainEnglishReasoning: String,
    val beginnerSummary: String = "",
    val healthTags: List<FinancialHealthTag> = emptyList(),
    val yearlyFinancials: List<IpoFinancialPeriod> = emptyList(),
    val quarterlyFinancials: List<IpoFinancialPeriod> = emptyList(),
    val financialUnitLabel: String = "₹ Crores",
    val financialDataNote: String = "",
    val peerComparisons: List<IpoPeerMetricRow> = emptyList(),
    val peerComparisonNote: String = "",
    val goodForListingGain: String, // Yes, No, Moderate
    val projectedListingPriceRange: String,
    val expectedGainPercentRange: String,
    val gmpAndMomentumNote: String,
    val qibSubLive: String = "TBA",
    val niiSubLive: String = "TBA",
    val retailSubLive: String = "TBA",
    val totalSubLive: String = "TBA",
    val subscriptionHistory: List<IpoSubscriptionDayPoint> = emptyList(),
    val subscriptionNote: String = "",
    val gmpDailyTrend: List<IpoGmpTrendPoint> = emptyList(),
    val gmpTrendNote: String = "",
    val goodForLongTerm: String, // Yes, No, Wait for Dip
    val longTermSimpleVerdictSummary: String = "",
    val longTermVerdictReasons: List<String> = emptyList(),
    val scorecard: FundamentalScorecard,
    val citations: List<NewsCitation>,
    val googleSearchQueries: List<String> = emptyList(),
    val googleSearchGrounded: Boolean = false,
    val modelUsed: String,
    val aiGrounded: Boolean,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val priceBandInr: String = "TBA",
    val lowerPriceInr: Double = 0.0,
    val gmpInr: Double? = null,
    val estimatedListingPriceInr: Double? = null,
    val estimatedLotGainInr: Double? = null,
    val gmpCalculationFormula: String = ""
)

data class MacroNewsItem(
    val headline: String,
    val source: String,
    val url: String,
    val publishedAt: String,
    val publishedAtMs: Long = 0L,
    val indiaEquityImpact: String,
    val impactDirection: String // BULLISH, BEARISH, NEUTRAL
)

data class BitcoinMetrics(
    val priceUsd: Double,
    val priceInr: Double,
    val change24hPercent: Double,
    val high24hUsd: Double,
    val low24hUsd: Double,
    val sentimentLabel: String, // GREED / BULLISH, NEUTRAL, FEAR / CAUTIOUS
    val newsItems: List<BitcoinNewsItem>,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class BitcoinNewsItem(
    val headline: String,
    val source: String,
    val url: String,
    val publishedAt: String,
    val publishedAtMs: Long = 0L,
    val impactSummary: String
)

data class GlobalMarketSnapshot(
    val indices: List<TickerQuote>,
    val macroNews: List<MacroNewsItem>,
    val bitcoin: BitcoinMetrics,
    val aiEnhanced: Boolean,
    val googleSearchGrounded: Boolean = false,
    val googleSearchQueries: List<String> = emptyList(),
    val googleSearchCitations: List<NewsCitation> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class FallingStockReport(
    val ticker: String,
    val companyName: String,
    val exchangeLabel: String, // NSE India / Global
    val price: Double,
    val currency: String,
    val changePercent: Double,
    val volumeSpikeRatio: Double,
    val catalystBadge: String, // International / Macro Trigger, Earnings Miss, Regulatory / SEBI Action, Block Deal / Promoter Selling, Sector Headwind
    val rootCauseBreakdown: String,
    val internationalCatalystHighlight: String,
    val citations: List<NewsCitation>,
    val googleSearchQueries: List<String> = emptyList(),
    val googleSearchGrounded: Boolean = false,
    val aiGrounded: Boolean,
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class FlowTimeframe(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

data class FiiDiiFlowPeriod(
    val timeframe: FlowTimeframe,
    val periodLabel: String,
    val fiiNetCrores: Double,
    val diiNetCrores: Double,
    val summaryNote: String,
    val hasPublishedNumbers: Boolean = true
)

data class SectorFlowItem(
    val sector: String,
    val direction: String, // INFLOW or OUTFLOW
    val estimatedMagnitude: String,
    val driverNote: String
)

data class FiiActiveStockItem(
    val companyName: String,
    val ticker: String,
    val activityType: String, // Bulk Deal, Block Deal, FPI Stake Increase, Institutional Buying
    val detailNote: String,
    val citationUrl: String,
    val source: String
)

data class FiiDiiRadarSnapshot(
    val periods: List<FiiDiiFlowPeriod>,
    val inflowSectors: List<SectorFlowItem>,
    val outflowSectors: List<SectorFlowItem>,
    val activeStocks: List<FiiActiveStockItem>,
    val headlines: List<NewsCitation>,
    val googleSearchQueries: List<String> = emptyList(),
    val googleSearchGrounded: Boolean = false,
    val aiGrounded: Boolean,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class IpoFeedSnapshot(
    val issues: List<IpoIssue>,
    val liveHeadlines: List<NewsCitation>,
    val aiGrounded: Boolean,
    val todayIstDisplay: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class FallingStocksSnapshot(
    val reports: List<FallingStockReport>,
    val aiGrounded: Boolean,
    val googleSearchGrounded: Boolean = false,
    val googleSearchQueries: List<String> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class DividendFilter(val label: String) {
    ALL("All Upcoming"),
    THIS_WEEK("Next 7 Days"),
    HIGH_YIELD("High Yield 3%+"),
    INTERIM("Interim"),
    FINAL("Final")
}

enum class DividendSortMode(val label: String) {
    SOONEST_EX_DATE("Soonest Ex-Date"),
    HIGHEST_YIELD("Highest Yield")
}

data class DividendStockItem(
    val id: String,
    val symbol: String,
    val companyName: String,
    val dividendType: String, // Interim, Final, Special, Dividend
    val dividendAmountInr: Double,
    val exDateDisplay: String,
    val exDateIso: String,
    val recordDateDisplay: String = "TBA",
    val daysUntilExDate: Int,
    val currentPriceInr: Double = 0.0,
    val priceChangePercent: Double = 0.0,
    val payoutYieldPercent: Double = 0.0, // This single payout / LTP
    val expectedAnnualYieldPercent: Double = 0.0, // Trailing 12M (or annualized) / LTP
    val trailing12mDividendInr: Double = 0.0,
    val purposeRaw: String = "",
    val sourceName: String = "NSE India",
    val sourceUrl: String = "https://www.nseindia.com/companies-listing/corporate-filings-actions"
) {
    val displayYieldPercent: Double
        get() = if (expectedAnnualYieldPercent > 0.0) expectedAnnualYieldPercent else payoutYieldPercent

    val isAnnualizedYield: Boolean
        get() = expectedAnnualYieldPercent > 0.0 && trailing12mDividendInr > dividendAmountInr * 1.05
}

data class DividendTrackerSnapshot(
    val items: List<DividendStockItem>,
    val newsHeadlines: List<NewsCitation>,
    val sourcesUsed: List<NewsCitation>,
    val todayIstDisplay: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class MainTab(val route: String, val label: String) {
    IPO_HUB("ipo_hub", "IPO Hub"),
    DIVIDENDS("dividends", "Dividends"),
    GLOBAL_BTC("global_btc", "Global & BTC"),
    FALLING_STOCKS("falling_stocks", "Falling"),
    FII_RADAR("fii_radar", "FII Radar")
}

enum class CopilotWorkflow(val id: String, val chipTitle: String, val subtitle: String) {
    MORNING_BRIEF(
        "morning_brief",
        "60-Sec Morning Brief",
        "Live research: IPOs, US/Asia cues, BTC, FII flow & decliners"
    ),
    LOT_CALCULATOR(
        "lot_calculator",
        "IPO Lot & GMP Calculator",
        "Capital needed, GMP profit & retail allotment odds"
    ),
    COMPARE_IPOS(
        "compare_ipos",
        "Compare Two IPOs",
        "Side-by-side GMP, valuation, fundamentals & verdict"
    ),
    INVESTIGATE_DROP(
        "investigate_drop",
        "Investigate Stock Drop",
        "Live international + domestic sell-off root cause"
    )
}
