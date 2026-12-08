package com.example.data.repository

import com.example.data.model.BitcoinMetrics
import com.example.data.model.BitcoinNewsItem
import com.example.data.model.FallingStockReport
import com.example.data.model.FallingStocksSnapshot
import com.example.data.model.FiiActiveStockItem
import com.example.data.model.FiiDiiFlowPeriod
import com.example.data.model.FiiDiiRadarSnapshot
import com.example.data.model.FinancialHealthTag
import com.example.data.model.FlowTimeframe
import com.example.data.model.FreeLlmModel
import com.example.data.model.FundamentalScorecard
import com.example.data.model.GlobalMarketSnapshot
import com.example.data.model.IpoDeepDiveVerdict
import com.example.data.model.IpoFeedSnapshot
import com.example.data.model.IpoFinancialPeriod
import com.example.data.model.IpoIssue
import com.example.data.model.IpoStatus
import com.example.data.model.MacroNewsItem
import com.example.data.model.NewsCitation
import com.example.data.model.SectorFlowItem
import com.example.data.model.TickerQuote
import com.example.data.network.FiiDiiLiveData
import com.example.data.network.FiiDiiLiveFetcher
import com.example.data.network.InvestorGainDetailSnapshot
import com.example.data.network.InvestorGainIpoRecord
import com.example.data.network.LiveDataFetcher
import com.example.data.network.OpenRouterChatMessage
import com.example.data.network.OpenRouterClient
import com.example.data.network.TtlCache
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class FinancialIntelligenceRepository(
    val liveDataFetcher: LiveDataFetcher = LiveDataFetcher(),
    val fiiDiiLiveFetcher: FiiDiiLiveFetcher = FiiDiiLiveFetcher(),
    val openRouterClient: OpenRouterClient = OpenRouterClient(),
    private val cache: TtlCache = TtlCache()
) {
    companion object {
        private const val STRICT_NEWS_AGE_HOURS = 72L // Confirmed 72-hour freshness window
        private const val RECENT_LISTING_MAX_DAYS = 30L
    }

    @Volatile
    private var cachedInvestorGainRecords: List<InvestorGainIpoRecord> = emptyList()

    fun isOpenRouterConfigured(): Boolean = openRouterClient.hasValidApiKey()

    fun todayIstDisplay(): String = LiveDataFetcher.todayIstDisplay()

    // --- 1. Live Ticker Strip ---

    suspend fun getTickerStrip(forceRefresh: Boolean = false): List<TickerQuote> {
        val cacheKey = "ticker_strip_${LiveDataFetcher.todayIstIso()}"
        cache.get<List<TickerQuote>>(cacheKey, forceRefresh)?.let { return it }
        val quotes = liveDataFetcher.fetchYahooQuotesBatch(LiveDataFetcher.TICKER_BAR_SYMBOLS)
        if (quotes.isNotEmpty()) {
            cache.put(cacheKey, quotes)
        }
        return quotes
    }

    // --- 2. Module A: InvestorGain-Powered Date-Validated IPO Intelligence Hub ---

    suspend fun getIpoFeed(
        model: FreeLlmModel,
        forceRefresh: Boolean = false
    ): IpoFeedSnapshot = coroutineScope {
        val todayIso = LiveDataFetcher.todayIstIso()
        val todayDisplay = LiveDataFetcher.todayIstDisplay()
        val cacheKey = "ipo_feed_ig_${todayIso}_${model.modelId}"
        cache.get<IpoFeedSnapshot>(cacheKey, forceRefresh)?.let { return@coroutineScope it }

        // Fetch live structured InvestorGain JSON/HTML data + fresh India IPO RSS feeds in parallel
        val igRecordsDeferred = async {
            withTimeoutOrNull(18_000L) {
                liveDataFetcher.fetchInvestorGainLiveIpos()
            }.orEmpty()
        }
        val igNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "site:investorgain.com OR \"investorgain\" IPO GMP subscription",
                    maxItems = 10,
                    maxAgeHours = 168L
                )
            }.orEmpty()
        }
        val openNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "India IPO open for subscription GMP QIB NII retail",
                    maxItems = 10,
                    maxAgeHours = 120L
                )
            }.orEmpty()
        }
        val upcomingNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "upcoming India IPO open date price band lot size GMP mainboard SME",
                    maxItems = 10,
                    maxAgeHours = 168L
                )
            }.orEmpty()
        }
        val drhpNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "India IPO SEBI approval DRHP filed upcoming pipeline",
                    maxItems = 6,
                    maxAgeHours = 240L
                )
            }.orEmpty()
        }
        val listedNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "India IPO shares list debut NSE BSE listing gain discount",
                    maxItems = 8,
                    maxAgeHours = 336L
                )
            }.orEmpty()
        }

        val igRecords = igRecordsDeferred.await()
        if (igRecords.isNotEmpty()) {
            cachedInvestorGainRecords = igRecords
        }

        val allHeadlines = (
            igNewsDeferred.await() +
                openNewsDeferred.await() +
                upcomingNewsDeferred.await() +
                listedNewsDeferred.await() +
                drhpNewsDeferred.await()
            )
            .distinctBy { it.title.lowercase() }
            .sortedByDescending { it.publishedAtMs }

        // Direct-first mapping from live InvestorGain records so valid IPOs NEVER get dropped by LLM truncation or missing API key
        val directIgIssues = if (igRecords.isNotEmpty()) {
            mapInvestorGainRecordsToIssues(
                records = igRecords,
                headlines = allHeadlines,
                todayIso = todayIso,
                todayDisplay = todayDisplay
            )
        } else {
            emptyList()
        }

        val (validatedIssues, aiGrounded) = if (directIgIssues.isNotEmpty()) {
            val supplemented = supplementDrhpFromHeadlines(directIgIssues, allHeadlines)
            supplemented to true
        } else {
            // Fallback to OpenRouter + RSS only if InvestorGain upstream was completely unreachable
            synthesizeAndValidateIpoFeed(
                todayIso = todayIso,
                todayDisplay = todayDisplay,
                headlines = allHeadlines,
                model = model
            )
        }

        val snapshot = IpoFeedSnapshot(
            issues = validatedIssues,
            liveHeadlines = allHeadlines.take(12),
            aiGrounded = aiGrounded,
            todayIstDisplay = todayDisplay,
            updatedAtMs = System.currentTimeMillis()
        )
        if (validatedIssues.isNotEmpty() || allHeadlines.isNotEmpty()) {
            cache.put(cacheKey, snapshot)
        }
        snapshot
    }

    /**
     * Classifies a live InvestorGain row using exact IST calendar dates first, and
     * InvestorGain's live status tag when date cells omit the year or are TBA.
     * Closed IPOs are strictly kept out of Open Now.
     */
    private fun classifyInvestorGainRecord(
        record: InvestorGainIpoRecord,
        todayIso: String
    ): IpoStatus? {
        val todayDay = LiveDataFetcher.isoDateToEpochDay(todayIso) ?: return null
        val openDay = LiveDataFetcher.isoDateToEpochDay(record.openDateIso)
        val closeDay = LiveDataFetcher.isoDateToEpochDay(record.closeDateIso)
        val listDay = LiveDataFetcher.isoDateToEpochDay(record.listingDateIso)
        val status = record.rawStatus.uppercase()

        // 1. Exact calendar match for OPEN NOW
        if (openDay != null && closeDay != null && todayDay in openDay..closeDay) {
            return IpoStatus.OPEN
        }
        if (openDay != null && closeDay == null && openDay == todayDay) {
            return IpoStatus.OPEN
        }

        // 2. Exact calendar match for CONFIRMED UPCOMING
        if (openDay != null && openDay > todayDay) {
            return if ((openDay - todayDay) <= 150L) IpoStatus.UPCOMING else null
        }

        // 3. Exact calendar match for RECENTLY LISTED
        if (listDay != null && listDay <= todayDay && (todayDay - listDay) <= RECENT_LISTING_MAX_DAYS) {
            return IpoStatus.LISTED
        }

        // 4. Already closed bidding window -> NEVER allow into OPEN or UPCOMING
        if (closeDay != null && closeDay < todayDay) {
            if (status == "LISTED" && (todayDay - closeDay) <= 35L) {
                return IpoStatus.LISTED
            }
            if (listDay != null && listDay <= todayDay && (todayDay - listDay) <= RECENT_LISTING_MAX_DAYS) {
                return IpoStatus.LISTED
            }
            // Closed awaiting allotment/listing or expired -> omit from Open Now
            return null
        }

        // 5. Fallback to InvestorGain's explicit live status badge when dates weren't in ISO format
        return when (status) {
            "OPEN" -> IpoStatus.OPEN
            "UPCOMING" -> {
                val hasDateText = record.openDateDisplay.isNotBlank() &&
                    !record.openDateDisplay.equals("TBA", true) &&
                    !record.openDateDisplay.equals("Dates TBA", true)
                if (hasDateText) IpoStatus.UPCOMING else IpoStatus.DRHP_PIPELINE
            }
            "LISTED" -> IpoStatus.LISTED
            "DRHP" -> IpoStatus.DRHP_PIPELINE
            "CLOSED" -> null
            else -> if (openDay == null && closeDay == null) IpoStatus.DRHP_PIPELINE else null
        }
    }

    private fun mapInvestorGainRecordsToIssues(
        records: List<InvestorGainIpoRecord>,
        headlines: List<NewsCitation>,
        todayIso: String,
        todayDisplay: String
    ): List<IpoIssue> {
        val mapped = mutableListOf<IpoIssue>()
        for (rec in records) {
            val verifiedStatus = classifyInvestorGainRecord(rec, todayIso) ?: continue
            val compKey = liveDataFetcher.normalizeCompanyKey(rec.companyName)
            val primaryUrl = rec.detailUrl.ifBlank { rec.gmpUrl.ifBlank { rec.sourceUrl } }

            val cites = mutableListOf(
                NewsCitation(
                    title = "${rec.companyName} Live GMP & Details",
                    source = rec.sourceName.ifBlank { "InvestorGain" },
                    url = primaryUrl,
                    publishedAt = todayDisplay,
                    publishedAtMs = System.currentTimeMillis()
                )
            )
            // Attach up to 1 matching fresh RSS headline for added context
            if (compKey.length >= 4) {
                headlines.firstOrNull { h ->
                    val hKey = liveDataFetcher.normalizeCompanyKey(h.title)
                    hKey.contains(compKey.take(10))
                }?.let { matchingNews ->
                    if (cites.none { it.url == matchingNews.url }) {
                        cites.add(matchingNews)
                    }
                }
            }

            val openDisplay = when {
                verifiedStatus == IpoStatus.DRHP_PIPELINE -> "Dates TBA"
                rec.openDateDisplay.isNotBlank() && rec.openDateDisplay != "TBA" -> rec.openDateDisplay
                rec.openDateIso.isNotBlank() -> rec.openDateIso
                else -> "Dates TBA"
            }
            val closeDisplay = when {
                verifiedStatus == IpoStatus.DRHP_PIPELINE -> "Awaiting RHP"
                verifiedStatus == IpoStatus.LISTED && rec.listingDateDisplay.isNotBlank() && rec.listingDateDisplay != "TBA" ->
                    "Listed ${rec.listingDateDisplay}"
                rec.closeDateDisplay.isNotBlank() && rec.closeDateDisplay != "TBA" -> rec.closeDateDisplay
                rec.closeDateIso.isNotBlank() -> rec.closeDateIso
                else -> "Dates TBA"
            }

            val verdict = computeQuickVerdictFromInvestorGain(rec)
            val splitSummary = buildString {
                if (rec.estListingText.isNotBlank() && rec.estListingText != "--") {
                    append("Est. Listing: ${rec.estListingText}")
                }
                if (rec.fireRating.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append("InvestorGain Rating: ${rec.fireRating}")
                }
                if (isEmpty()) {
                    append("Tap card for audited financials & beginner Deep-Dive")
                }
            }

            mapped.add(
                IpoIssue(
                    id = rec.id,
                    companyName = rec.companyName,
                    sector = if (rec.boardType.equals("SME", true)) "SME IPO • InvestorGain" else "Mainboard • InvestorGain",
                    boardType = rec.boardType,
                    status = verifiedStatus,
                    openDate = openDisplay,
                    closeDate = closeDisplay,
                    openDateIso = rec.openDateIso,
                    closeDateIso = rec.closeDateIso,
                    listingDateIso = rec.listingDateIso,
                    priceBandInr = rec.priceBandText.ifBlank { "TBA" },
                    upperPriceInr = rec.upperPriceInr,
                    lotSize = rec.lotSize,
                    minRetailInvestmentInr = rec.minRetailInr.ifBlank { "TBA" },
                    issueSizeSummary = rec.issueSizeText.ifBlank { "TBA" },
                    freshVsOfs = splitSummary,
                    qibSub = rec.qibSub.ifBlank { "TBA" },
                    niiSub = rec.niiSub.ifBlank { "TBA" },
                    retailSub = rec.retailSub.ifBlank { "TBA" },
                    totalSub = rec.subTotalText.ifBlank { "TBA" },
                    gmpRupeesText = rec.gmpText.ifBlank { "Awaiting GMP" },
                    gmpPercentEstimate = rec.gmpPercent,
                    quickVerdict = verdict,
                    detailUrl = rec.detailUrl.ifBlank { rec.gmpUrl },
                    citations = cites
                )
            )
        }

        return mapped
            .distinctBy { liveDataFetcher.normalizeCompanyKey(it.companyName).ifBlank { it.id } }
            .sortedWith(
                compareBy<IpoIssue> { it.status.ordinal }
                    .thenBy {
                        if (it.status == IpoStatus.LISTED) {
                            // Most recently listed first
                            "9999-99-99"
                        } else {
                            it.openDateIso.ifBlank { "9999-99-99" }
                        }
                    }
                    .thenByDescending { if (it.status == IpoStatus.LISTED) it.listingDateIso else "" }
                    .thenByDescending { it.gmpPercentEstimate }
            )
    }

    private fun computeQuickVerdictFromInvestorGain(rec: InvestorGainIpoRecord): String {
        val totalMult = Regex("(\\d+(?:\\.\\d+)?)").find(rec.subTotalText)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        return when {
            rec.gmpPercent >= 25.0 || (rec.gmpPercent >= 15.0 && totalMult >= 10.0) -> "STRONG APPLY"
            rec.gmpPercent >= 10.0 || (rec.gmpPercent >= 5.0 && totalMult >= 5.0) -> "APPLY FOR LISTING GAINS ONLY"
            rec.gmpPercent < 0.0 -> "AVOID"
            else -> "NEUTRAL / HIGH RISK"
        }
    }

    private fun supplementDrhpFromHeadlines(
        existing: List<IpoIssue>,
        headlines: List<NewsCitation>
    ): List<IpoIssue> {
        if (existing.any { it.status == IpoStatus.DRHP_PIPELINE }) return existing
        val existingKeys = existing.map { liveDataFetcher.normalizeCompanyKey(it.companyName) }.toSet()
        val extras = mutableListOf<IpoIssue>()
        headlines.filter {
            val l = it.title.lowercase()
            l.contains("drhp") || l.contains("sebi")
        }.take(5).forEachIndexed { idx, news ->
            val rawName = news.title.substringBefore(" IPO").substringBefore(":").trim().take(48)
            val key = liveDataFetcher.normalizeCompanyKey(rawName)
            if (rawName.length >= 3 && key.isNotBlank() && key !in existingKeys) {
                extras.add(
                    IpoIssue(
                        id = "drhp_rss_$idx",
                        companyName = if (rawName.contains("IPO", true)) rawName else "$rawName IPO",
                        sector = "SEBI DRHP Filing",
                        boardType = if (news.title.contains("sme", true)) "SME" else "Mainboard",
                        status = IpoStatus.DRHP_PIPELINE,
                        openDate = "Dates TBA",
                        closeDate = "Awaiting RHP",
                        priceBandInr = "TBA",
                        upperPriceInr = 0.0,
                        lotSize = 0,
                        minRetailInvestmentInr = "TBA",
                        issueSizeSummary = "See DRHP",
                        freshVsOfs = news.snippet.ifBlank { "Filed with SEBI — dates not yet announced." },
                        qibSub = "TBA",
                        niiSub = "TBA",
                        retailSub = "TBA",
                        totalSub = "DRHP Stage",
                        gmpRupeesText = "Not Active Yet",
                        gmpPercentEstimate = 0.0,
                        quickVerdict = "NEUTRAL / HIGH RISK",
                        citations = listOf(news)
                    )
                )
            }
        }
        return existing + extras
    }

    /**
     * Programmatically validates ISO dates against today's live IST date for the RSS+LLM fallback.
     */
    private fun classifyIpoDeterministically(
        rawStatus: String,
        openDateIso: String,
        closeDateIso: String,
        listingDateIso: String,
        hasRealListingDetails: Boolean,
        todayIso: String
    ): IpoStatus? {
        val todayDay = LiveDataFetcher.isoDateToEpochDay(todayIso) ?: return null
        val openDay = LiveDataFetcher.isoDateToEpochDay(openDateIso)
        val closeDay = LiveDataFetcher.isoDateToEpochDay(closeDateIso)
        val listDay = LiveDataFetcher.isoDateToEpochDay(listingDateIso)

        // 1. Strictly OPEN NOW: verified open <= today <= close
        if (openDay != null && closeDay != null && todayDay in openDay..closeDay) {
            return IpoStatus.OPEN
        }
        if (openDay != null && closeDay == null && openDay == todayDay) {
            return IpoStatus.OPEN
        }

        // 2. Strictly CONFIRMED UPCOMING: verified openDate strictly in the future
        if (openDay != null && openDay > todayDay) {
            return if (openDay - todayDay <= 150L) IpoStatus.UPCOMING else null
        }

        // 3. Strictly RECENTLY LISTED: verified listingDate <= today within 30 days AND has listing info
        if (listDay != null && listDay <= todayDay && (todayDay - listDay) <= RECENT_LISTING_MAX_DAYS) {
            return if (hasRealListingDetails) IpoStatus.LISTED else null
        }

        // 4. Closed issue whose listing date is unknown or old: drop from Open/Upcoming!
        if (closeDay != null && closeDay < todayDay) {
            if (rawStatus.uppercase().contains("LISTED") && (todayDay - closeDay) in 2L..30L && hasRealListingDetails) {
                return IpoStatus.LISTED
            }
            return null
        }

        // 5. Unscheduled SEBI DRHP / pipeline IPO
        val upper = rawStatus.uppercase()
        if (openDay == null && (upper.contains("DRHP") || upper.contains("PIPELINE") || upper.contains("UPCOMING"))) {
            return IpoStatus.DRHP_PIPELINE
        }

        return null
    }

    private suspend fun synthesizeAndValidateIpoFeed(
        todayIso: String,
        todayDisplay: String,
        headlines: List<NewsCitation>,
        model: FreeLlmModel
    ): Pair<List<IpoIssue>, Boolean> {
        if (!openRouterClient.hasValidApiKey() || headlines.isEmpty()) {
            return supplementDrhpFromHeadlines(emptyList(), headlines) to false
        }

        val newsBlock = headlines.take(24).mapIndexed { idx, n ->
            "[N${idx + 1}] (${n.publishedAt}) ${n.title} — ${n.source} | Snippet: ${n.snippet} | URL: ${n.url}"
        }.joinToString("\n")

        val prompt = """
            TODAY'S EXACT LIVE IST DATE IS: $todayIso ($todayDisplay).
            You are ProfitEarn's Indian IPO Research Desk. Extract ONLY genuinely current Indian Mainboard and SME IPOs strictly grounded in the FRESH NEWS below.

            STRICT ACCURACY RULES (CRITICAL):
            1. NEVER include old/expired IPOs that closed weeks or months before $todayIso.
            2. Provide exact ISO calendar dates ("YYYY-MM-DD") for openDateIso, closeDateIso, and listingDateIso whenever known. Leave as "" if not explicitly stated in the live data — NEVER invent or guess dates!
            3. Classify status strictly relative to TODAY ($todayIso):
               - "OPEN": ONLY if openDateIso <= $todayIso <= closeDateIso.
               - "UPCOMING": ONLY if openDateIso > $todayIso (confirmed future open date).
               - "DRHP_PIPELINE": ONLY if SEBI-approved / DRHP filed with NO confirmed open date yet (openDateIso = "").
               - "LISTED": ONLY if already listed on NSE/BSE on or before $todayIso within the last 30 days with real listing/debut info.
            4. If 0 IPOs are genuinely open on $todayIso, return 0 items with status "OPEN".
            5. For any missing metric (QIB/NII/Retail/Price Band/GMP), write "TBA" or "Awaiting Data".

            Return strictly valid JSON with key "ipos" (array of objects):
            - id, companyName, sector, boardType ("Mainboard" or "SME"), status ("OPEN", "UPCOMING", "DRHP_PIPELINE", or "LISTED")
            - openDate, closeDate, openDateIso, closeDateIso, listingDateIso
            - priceBandInr, upperPriceInr, lotSize, minRetailInvestmentInr, issueSizeSummary, freshVsOfs
            - qibSub, niiSub, retailSub, totalSub, gmpRupeesText, gmpPercentEstimate
            - quickVerdict ("STRONG APPLY", "APPLY FOR LISTING GAINS ONLY", "NEUTRAL / HIGH RISK", or "AVOID")
            - newsIndices (array of 1-based integers referencing [N1..N24])

            FRESH NEWS HEADLINES:
            $newsBlock
        """.trimIndent()

        val result = openRouterClient.complete(
            messages = listOf(
                OpenRouterChatMessage(
                    "system",
                    "You are a precision Indian IPO calendar validator. Today is $todayIso. Never hallucinate IPO dates, never place closed IPOs in OPEN, never place unlaunched IPOs in LISTED. Return strictly valid JSON."
                ),
                OpenRouterChatMessage("user", prompt)
            ),
            preferredModel = model,
            expectJson = true,
            temperature = 0.1
        )

        val json = result.getOrNull()?.content?.let { openRouterClient.extractJsonObject(it) }
        val arr = json?.optJSONArray("ipos")
        if (arr != null && arr.length() > 0) {
            val validated = mutableListOf<IpoIssue>()
            val refYear = LiveDataFetcher.currentIstYear()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val company = obj.optString("companyName", "").trim()
                if (company.isBlank()) continue

                val openDisp = obj.optString("openDate", "Dates TBA").trim()
                val closeDisp = obj.optString("closeDate", "Dates TBA").trim()
                val openIso = obj.optString("openDateIso", "").trim().ifBlank {
                    LiveDataFetcher.parseFlexibleIndianDateToIso(openDisp, refYear).orEmpty()
                }
                val closeIso = obj.optString("closeDateIso", "").trim().ifBlank {
                    LiveDataFetcher.parseFlexibleIndianDateToIso(closeDisp, refYear).orEmpty()
                }
                val listIso = obj.optString("listingDateIso", "").trim()

                val rawStatus = obj.optString("status", "")
                val gmpText = obj.optString("gmpRupeesText", "Awaiting GMP")
                val priceBand = obj.optString("priceBandInr", "TBA")
                val hasRealListingDetails = priceBand != "TBA" || gmpText != "Awaiting GMP" || listIso.isNotBlank()

                val verifiedStatus = classifyIpoDeterministically(
                    rawStatus = rawStatus,
                    openDateIso = openIso,
                    closeDateIso = closeIso,
                    listingDateIso = listIso,
                    hasRealListingDetails = hasRealListingDetails,
                    todayIso = todayIso
                ) ?: continue

                val srcIndices = obj.optJSONArray("newsIndices")
                val cites = mutableListOf<NewsCitation>()
                if (srcIndices != null) {
                    for (j in 0 until srcIndices.length()) {
                        val idx = srcIndices.optInt(j, -1) - 1
                        if (idx in headlines.indices) cites.add(headlines[idx])
                    }
                }

                validated.add(
                    IpoIssue(
                        id = obj.optString("id", "ipo_${company.lowercase().replace(Regex("[^a-z0-9]"), "_")}").ifBlank { "ipo_$i" },
                        companyName = company,
                        sector = obj.optString("sector", "India Equities").ifBlank { "India Equities" },
                        boardType = obj.optString("boardType", "Mainboard").ifBlank { "Mainboard" },
                        status = verifiedStatus,
                        openDate = if (verifiedStatus == IpoStatus.DRHP_PIPELINE) "Dates TBA" else openDisp.ifBlank { openIso.ifBlank { "Dates TBA" } },
                        closeDate = if (verifiedStatus == IpoStatus.DRHP_PIPELINE) "Awaiting RHP" else closeDisp.ifBlank { closeIso.ifBlank { "Dates TBA" } },
                        openDateIso = openIso,
                        closeDateIso = closeIso,
                        listingDateIso = listIso,
                        priceBandInr = priceBand.ifBlank { "TBA" },
                        upperPriceInr = obj.optDouble("upperPriceInr", 0.0).let { if (it.isNaN() || it < 0) 0.0 else it },
                        lotSize = obj.optInt("lotSize", 0).coerceAtLeast(0),
                        minRetailInvestmentInr = obj.optString("minRetailInvestmentInr", "TBA").ifBlank { "TBA" },
                        issueSizeSummary = obj.optString("issueSizeSummary", "TBA").ifBlank { "TBA" },
                        freshVsOfs = obj.optString("freshVsOfs", "TBA").ifBlank { "TBA" },
                        qibSub = obj.optString("qibSub", "TBA").ifBlank { "TBA" },
                        niiSub = obj.optString("niiSub", "TBA").ifBlank { "TBA" },
                        retailSub = obj.optString("retailSub", "TBA").ifBlank { "TBA" },
                        totalSub = obj.optString("totalSub", "TBA").ifBlank { "TBA" },
                        gmpRupeesText = gmpText.ifBlank { "Awaiting GMP" },
                        gmpPercentEstimate = obj.optDouble("gmpPercentEstimate", 0.0).let { if (it.isNaN()) 0.0 else it },
                        quickVerdict = obj.optString("quickVerdict", "NEUTRAL / HIGH RISK").ifBlank { "NEUTRAL / HIGH RISK" },
                        citations = cites
                    )
                )
            }

            val sorted = validated
                .distinctBy { it.companyName.lowercase() }
                .sortedWith(
                    compareBy<IpoIssue> { it.status.ordinal }
                        .thenBy { it.openDateIso.ifBlank { "9999-99-99" } }
                )
            return supplementDrhpFromHeadlines(sorted, headlines) to true
        }

        return supplementDrhpFromHeadlines(emptyList(), headlines) to false
    }

    // --- Deep-Dive IPO Decision Engine (InvestorGain Audited Financials + Multi-Angle Research) ---

    suspend fun analyzeIpoDeepDive(
        ipoName: String,
        existingIssue: IpoIssue?,
        model: FreeLlmModel,
        forceRefresh: Boolean = false
    ): IpoDeepDiveVerdict = coroutineScope {
        val cleanName = ipoName.trim()
        val todayIso = LiveDataFetcher.todayIstIso()
        val todayDisplay = LiveDataFetcher.todayIstDisplay()
        val cacheKey = "ipo_deep_ig_${todayIso}_${cleanName.lowercase()}_${model.modelId}"
        cache.get<IpoDeepDiveVerdict>(cacheKey, forceRefresh)?.let { return@coroutineScope it }

        // Look up matching InvestorGain record even when user typed the IPO name manually
        val queryKey = liveDataFetcher.normalizeCompanyKey(cleanName)
        val matchedIg = cachedInvestorGainRecords.firstOrNull { rec ->
            val rk = liveDataFetcher.normalizeCompanyKey(rec.companyName)
            rk.isNotBlank() && queryKey.isNotBlank() && (rk == queryKey || rk.contains(queryKey) || queryKey.contains(rk))
        }
        val targetDetailUrl = existingIssue?.detailUrl?.takeIf { it.isNotBlank() }
            ?: matchedIg?.detailUrl?.takeIf { it.isNotBlank() }
            ?: matchedIg?.gmpUrl.orEmpty()

        val igDetailsDeferred = async {
            withTimeoutOrNull(12_000L) {
                liveDataFetcher.fetchInvestorGainIpoDetails(cleanName, targetDetailUrl)
            }
        }
        val gmpDeferred = async {
            withTimeoutOrNull(8_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "\"$cleanName\" IPO GMP subscription QIB NII retail",
                    maxItems = 6,
                    maxAgeHours = 168L
                )
            }.orEmpty()
        }
        val scheduleDeferred = async {
            withTimeoutOrNull(8_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "\"$cleanName\" IPO open date close date price band lot size listing",
                    maxItems = 6,
                    maxAgeHours = 336L
                )
            }.orEmpty()
        }
        val fundamentalsDeferred = async {
            withTimeoutOrNull(8_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "\"$cleanName\" IPO DRHP RHP valuation PE ratio risks business model",
                    maxItems = 6,
                    maxAgeHours = 1440L
                )
            }.orEmpty()
        }
        val financialsDeferred = async {
            withTimeoutOrNull(8_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "\"$cleanName\" IPO revenue net profit PAT total assets crores FY quarterly financial results",
                    maxItems = 6,
                    maxAgeHours = 2160L
                )
            }.orEmpty()
        }
        val niftyDeferred = async {
            withTimeoutOrNull(6_000L) {
                liveDataFetcher.fetchYahooQuote("^NSEI", "Nifty 50", "India")
            }
        }

        val igDetails = igDetailsDeferred.await()
        val rssCitations = (
            gmpDeferred.await() +
                scheduleDeferred.await() +
                fundamentalsDeferred.await() +
                financialsDeferred.await()
            )
            .distinctBy { it.title.lowercase() }
            .sortedByDescending { it.publishedAtMs }
            .take(12)

        val citations = buildList {
            if (igDetails != null && igDetails.detailUrl.isNotBlank()) {
                add(
                    NewsCitation(
                        title = "$cleanName Audited Financials & Live GMP",
                        source = "InvestorGain",
                        url = igDetails.detailUrl,
                        snippet = igDetails.rawFinancialSummary.ifBlank { igDetails.rawKeyFacts }.take(200),
                        publishedAt = todayDisplay,
                        publishedAtMs = System.currentTimeMillis()
                    )
                )
            } else if (targetDetailUrl.isNotBlank()) {
                add(
                    NewsCitation(
                        title = "$cleanName Live GMP & Schedule",
                        source = "InvestorGain",
                        url = targetDetailUrl,
                        publishedAt = todayDisplay,
                        publishedAtMs = System.currentTimeMillis()
                    )
                )
            }
            addAll(rssCitations)
        }.distinctBy { it.url }.take(14)

        val nifty = niftyDeferred.await()

        val resolvedUpperPrice = existingIssue?.upperPriceInr?.takeIf { it > 0.0 }
            ?: matchedIg?.upperPriceInr?.takeIf { it > 0.0 }
            ?: igDetails?.priceBand?.let { Regex("(\\d[\\d,]*(?:\\.\\d+)?)").findAll(it).lastOrNull()?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() }
            ?: 0.0
        val resolvedLotSize = existingIssue?.lotSize?.takeIf { it > 0 }
            ?: matchedIg?.lotSize?.takeIf { it > 0 }
            ?: igDetails?.lotSize?.takeIf { it > 0 }
            ?: 0
        val resolvedGmpPct = existingIssue?.gmpPercentEstimate?.takeIf { it != 0.0 }
            ?: matchedIg?.gmpPercent
            ?: 0.0
        val resolvedGmpText = existingIssue?.gmpRupeesText?.takeIf { it.isNotBlank() && it != "Awaiting GMP" }
            ?: matchedIg?.gmpText?.takeIf { it.isNotBlank() }
            ?: "Awaiting GMP"
        val resolvedPriceBand = existingIssue?.priceBandInr?.takeIf { it.isNotBlank() && it != "TBA" }
            ?: matchedIg?.priceBandText?.takeIf { it.isNotBlank() && it != "TBA" }
            ?: igDetails?.priceBand?.takeIf { it.isNotBlank() }
            ?: "TBA"
        val resolvedDates = existingIssue?.let { "${it.openDate} – ${it.closeDate}" }
            ?: matchedIg?.let { "${it.openDateDisplay} – ${it.closeDateDisplay}" }
            ?: "Dates TBA"
        val resolvedStatusLabel = existingIssue?.status?.label
            ?: matchedIg?.rawStatus?.takeIf { it.isNotBlank() }
            ?: "LIVE CHECK"

        val issueMeta = buildString {
            append("Verified InvestorGain Metadata: Status=$resolvedStatusLabel, Dates=$resolvedDates, PriceBand=$resolvedPriceBand, LotSize=$resolvedLotSize, GMP=$resolvedGmpText.")
            if (existingIssue != null) {
                append(" Sub(QIB=${existingIssue.qibSub}, NII=${existingIssue.niiSub}, Retail=${existingIssue.retailSub}, Total=${existingIssue.totalSub}), IssueSize=${existingIssue.issueSizeSummary}.")
            } else if (matchedIg != null) {
                append(" Sub(QIB=${matchedIg.qibSub}, NII=${matchedIg.niiSub}, Retail=${matchedIg.retailSub}, Total=${matchedIg.subTotalText}), IssueSize=${matchedIg.issueSizeText}.")
            }
            if (igDetails != null) {
                if (igDetails.rawKeyFacts.isNotBlank()) {
                    append("\nInvestorGain Key Facts: ${igDetails.rawKeyFacts}")
                }
                if (igDetails.rawFinancialSummary.isNotBlank()) {
                    append("\nInvestorGain Audited Company Financials (₹ Crores): ${igDetails.rawFinancialSummary}")
                }
            }
        }

        val niftyCue = nifty?.let {
            String.format(Locale.US, "Nifty 50 live: %.2f (%+.2f%%)", it.price, it.changePercent)
        } ?: "Nifty 50 cue unavailable"

        val newsBlock = if (citations.isEmpty()) {
            "No recent news found for \"$cleanName\" within the live research window."
        } else {
            citations.mapIndexed { idx, c ->
                "[${idx + 1}] (${c.publishedAt}) ${c.title} — ${c.source} | ${c.snippet} | ${c.url}"
            }.joinToString("\n")
        }

        val igYearly = igDetails?.yearlyFinancials.orEmpty()
        val igQuarterly = igDetails?.quarterlyFinancials.orEmpty()

        if (!openRouterClient.hasValidApiKey()) {
            val fallbackVerdict = buildInvestorGainDirectVerdict(
                cleanName = cleanName,
                resolvedStatusLabel = resolvedStatusLabel,
                resolvedDates = resolvedDates,
                resolvedUpperPrice = resolvedUpperPrice,
                resolvedLotSize = resolvedLotSize,
                resolvedGmpPct = resolvedGmpPct,
                resolvedGmpText = resolvedGmpText,
                resolvedPriceBand = resolvedPriceBand,
                quickVerdict = existingIssue?.quickVerdict ?: matchedIg?.let { computeQuickVerdictFromInvestorGain(it) } ?: "NEUTRAL / HIGH RISK",
                igDetails = igDetails,
                niftyCue = niftyCue,
                todayDisplay = todayDisplay,
                citations = citations,
                noteReason = "Add OPENROUTER_API_KEY in the AI Studio Secrets panel for full $0 free-tier LLM valuation & DRHP risk scoring.",
                modelLabel = "InvestorGain Live (Key Optional)"
            )
            cache.put(cacheKey, fallbackVerdict)
            return@coroutineScope fallbackVerdict
        }

        val prompt = """
            TODAY'S EXACT LIVE IST DATE IS: $todayIso ($todayDisplay).
            Perform an institutional Indian IPO Deep-Dive Decision Engine evaluation for "$cleanName".
            $issueMeta
            Overall Indian Market Context: $niftyCue

            DATED RETRIEVED NEWS & INVESTORGAIN/DRHP SNIPPETS:
            $newsBlock

            STRICT ACCURACY RULES:
            - Determine the IPO's REAL live status as of $todayIso ("OPEN NOW", "UPCOMING", "RECENTLY LISTED", "CLOSED / ALLOTMENT", or "DRHP FILED / TBA").
            - If no confirmed dates or price band exist yet in the snippets, explicitly state "Dates / Price Band Not Announced Yet".
            - For yearlyFinancials and quarterlyFinancials: use the exact ₹ Crore numbers from InvestorGain Audited Company Financials above (or retrieved DRHP/RHP snippets). If not available anywhere above, return [] — NEVER invent numbers!

            Return strictly valid JSON with exact fields:
            - liveStatusLabel: one of "OPEN NOW", "UPCOMING", "RECENTLY LISTED", "CLOSED / ALLOTMENT", "DRHP FILED / TBA"
            - issueDatesSummary: string in "DD MMM – DD MMM YYYY" format or "Dates TBA"
            - upperPriceInr: number (0 if unknown)
            - lotSize: integer (0 if unknown)
            - gmpPercentEstimate: number (0 if unknown)
            - overallVerdict: one of "STRONG APPLY", "APPLY FOR LISTING GAINS ONLY", "NEUTRAL / HIGH RISK", "AVOID"
            - profitEarnScore: integer 0 to 100
            - plainEnglishReasoning: 3-4 crisp sentences grounded strictly in retrieved data as of $todayDisplay
            - beginnerSummary: 2-3 simple, jargon-free sentences for a first-time stock investor explaining what the business does, whether sales and profits are rising, and the single biggest watchpoint
            - healthTags: array of 2 to 4 beginner-friendly badges, each { "label": "short 2-3 word badge like Growing Revenue or Profitable or High Valuation", "polarity": "POSITIVE"|"CAUTION"|"RISK", "explanation": "1 simple beginner sentence explaining why this tag applies" }
            - yearlyFinancials: chronological array (oldest to newest, 0 to 4 items) of verified annual figures in ₹ Crores, each { "periodLabel": "FY23"|"FY24"|"FY25" etc., "revenueCrores": number, "profitCrores": number (negative if net loss), "assetsCrores": number (0 if not stated), "profitMarginPercent": number or null }
            - quarterlyFinancials: chronological array (oldest to newest, 0 to 4 items) of verified quarterly or interim stub figures in ₹ Crores (e.g. "Q1 FY26", "6M FY26", "9M FY26"), same schema as yearlyFinancials
            - financialUnitLabel: "₹ Crores"
            - financialDataNote: 1 short transparent sentence stating which audited financial periods were found
            - goodForListingGain: one of "Yes", "No", "Moderate"
            - projectedListingPriceRange: string in ₹ (or "Awaiting Price Band / GMP")
            - expectedGainPercentRange: string (e.g., "+22% to +31%" or "Awaiting GMP")
            - gmpAndMomentumNote: 2 sentences explaining GMP, QIB/NII momentum, and market mood
            - goodForLongTerm: one of "Yes", "No", "Wait for Dip"
            - revenuePatGrowth: string summarizing revenue/PAT trajectory
            - peVsPeers: string comparing P/E valuation vs listed Indian peers
            - roeRoce: string
            - debtToEquity: string
            - promoterHoldingPostIssue: string
            - businessMoat: 1-2 sentences
            - drhpRisks: array of 3 concise DRHP/RHP risk strings
        """.trimIndent()

        val result = openRouterClient.complete(
            messages = listOf(
                OpenRouterChatMessage(
                    "system",
                    "You are ProfitEarn's institutional Indian IPO research analyst who explains concepts simply for beginners. Today is $todayIso. Ground every estimate and financial bar value strictly in the InvestorGain data and retrieved snippets. Never fabricate audited financial numbers or launch dates. Output strictly valid JSON."
                ),
                OpenRouterChatMessage("user", prompt)
            ),
            preferredModel = model,
            expectJson = true,
            temperature = 0.15
        )

        val response = result.getOrNull()
        val json = response?.content?.let { openRouterClient.extractJsonObject(it) }

        val verdict = if (json != null) {
            val risksArr = json.optJSONArray("drhpRisks") ?: JSONArray()
            val risks = (0 until risksArr.length()).mapNotNull { idx ->
                risksArr.optString(idx).takeIf { it.isNotBlank() }
            }.ifEmpty { listOf("Verify final RHP financials and Day-3 QIB subscription before bidding.") }

            // Always prefer real parsed InvestorGain audited financial tables over LLM re-extraction
            val llmYearly = parseFinancialPeriods(json.optJSONArray("yearlyFinancials"))
            val llmQuarterly = parseFinancialPeriods(json.optJSONArray("quarterlyFinancials"))
            val finalYearly = igYearly.ifEmpty { llmYearly }
            val finalQuarterly = igQuarterly.ifEmpty { llmQuarterly }

            val rawTags = parseHealthTags(json.optJSONArray("healthTags"))
            val verifiedTags = augmentHealthTags(
                existing = rawTags,
                yearly = finalYearly,
                quarterly = finalQuarterly,
                debtNote = json.optString("debtToEquity", ""),
                peNote = json.optString("peVsPeers", "")
            )

            val defaultFinNote = when {
                igYearly.isNotEmpty() || igQuarterly.isNotEmpty() ->
                    "Audited financial figures loaded directly from InvestorGain (${(igYearly + igQuarterly).joinToString(", ") { it.periodLabel }})."
                finalYearly.isNotEmpty() || finalQuarterly.isNotEmpty() ->
                    "Audited financial figures extracted from live RHP/DRHP disclosures."
                else -> "Audited financial breakdown is not yet published on InvestorGain for this issue."
            }

            val llmUpper = json.optDouble("upperPriceInr", resolvedUpperPrice).let { if (it.isNaN() || it <= 0.0) resolvedUpperPrice else it }
            val llmLot = json.optInt("lotSize", resolvedLotSize).let { if (it <= 0) resolvedLotSize else it }
            val llmGmp = json.optDouble("gmpPercentEstimate", resolvedGmpPct).let { if (it.isNaN()) resolvedGmpPct else it }

            IpoDeepDiveVerdict(
                ipoName = cleanName,
                liveStatusLabel = json.optString("liveStatusLabel", resolvedStatusLabel).ifBlank { resolvedStatusLabel },
                issueDatesSummary = json.optString("issueDatesSummary", resolvedDates).ifBlank { resolvedDates },
                upperPriceInr = llmUpper,
                lotSize = llmLot,
                gmpPercentEstimate = llmGmp,
                overallVerdict = json.optString("overallVerdict", "NEUTRAL / HIGH RISK"),
                profitEarnScore = json.optInt("profitEarnScore", 60).coerceIn(0, 100),
                plainEnglishReasoning = json.optString("plainEnglishReasoning", "Grounded in live InvestorGain & news data as of $todayDisplay."),
                beginnerSummary = json.optString("beginnerSummary", "").ifBlank {
                    json.optString("plainEnglishReasoning", "")
                },
                healthTags = verifiedTags,
                yearlyFinancials = finalYearly,
                quarterlyFinancials = finalQuarterly,
                financialUnitLabel = json.optString("financialUnitLabel", "₹ Crores").ifBlank { "₹ Crores" },
                financialDataNote = json.optString("financialDataNote", "").ifBlank { defaultFinNote },
                goodForListingGain = json.optString("goodForListingGain", "Moderate"),
                projectedListingPriceRange = json.optString("projectedListingPriceRange", resolvedPriceBand),
                expectedGainPercentRange = json.optString("expectedGainPercentRange", resolvedGmpText),
                gmpAndMomentumNote = json.optString("gmpAndMomentumNote", "Based on latest live InvestorGain GMP and institutional bidding trends."),
                goodForLongTerm = json.optString("goodForLongTerm", "Wait for Dip"),
                scorecard = FundamentalScorecard(
                    revenuePatGrowth = json.optString("revenuePatGrowth", igDetails?.rawFinancialSummary?.ifBlank { "Not disclosed in retrieved snippets" } ?: "Not disclosed in retrieved snippets"),
                    peVsPeers = json.optString("peVsPeers", "Not disclosed in retrieved snippets"),
                    roeRoce = json.optString("roeRoce", "Not disclosed in retrieved snippets"),
                    debtToEquity = json.optString("debtToEquity", "Not disclosed in retrieved snippets"),
                    promoterHoldingPostIssue = json.optString("promoterHoldingPostIssue", igDetails?.freshVsOfs?.ifBlank { "Check RHP" } ?: "Check RHP"),
                    businessMoat = json.optString("businessMoat", "Evaluate competitive positioning against listed peers."),
                    drhpRisks = risks
                ),
                citations = citations,
                modelUsed = response.modelUsed,
                aiGrounded = true
            )
        } else {
            val errMsg = result.exceptionOrNull()?.message ?: "Free model rate-limited"
            buildInvestorGainDirectVerdict(
                cleanName = cleanName,
                resolvedStatusLabel = resolvedStatusLabel,
                resolvedDates = resolvedDates,
                resolvedUpperPrice = resolvedUpperPrice,
                resolvedLotSize = resolvedLotSize,
                resolvedGmpPct = resolvedGmpPct,
                resolvedGmpText = resolvedGmpText,
                resolvedPriceBand = resolvedPriceBand,
                quickVerdict = existingIssue?.quickVerdict ?: matchedIg?.let { computeQuickVerdictFromInvestorGain(it) } ?: "NEUTRAL / HIGH RISK",
                igDetails = igDetails,
                niftyCue = niftyCue,
                todayDisplay = todayDisplay,
                citations = citations,
                noteReason = "AI model temporarily busy ($errMsg) — live InvestorGain figures and audited charts are shown directly below.",
                modelLabel = "InvestorGain Live (${model.shortLabel} busy)"
            )
        }

        cache.put(cacheKey, verdict)
        verdict
    }

    private fun buildInvestorGainDirectVerdict(
        cleanName: String,
        resolvedStatusLabel: String,
        resolvedDates: String,
        resolvedUpperPrice: Double,
        resolvedLotSize: Int,
        resolvedGmpPct: Double,
        resolvedGmpText: String,
        resolvedPriceBand: String,
        quickVerdict: String,
        igDetails: InvestorGainDetailSnapshot?,
        niftyCue: String,
        todayDisplay: String,
        citations: List<NewsCitation>,
        noteReason: String,
        modelLabel: String
    ): IpoDeepDiveVerdict {
        val yearly = igDetails?.yearlyFinancials.orEmpty()
        val quarterly = igDetails?.quarterlyFinancials.orEmpty()
        val series = yearly.ifEmpty { quarterly }
        val healthTags = augmentHealthTags(
            existing = emptyList(),
            yearly = yearly,
            quarterly = quarterly,
            debtNote = "",
            peNote = ""
        )

        val beginnerText = if (series.size >= 2) {
            val first = series.first()
            val latest = series.last()
            val revDir = if (latest.revenueCrores >= first.revenueCrores) "grew" else "dipped"
            val patState = if (latest.profitCrores > 0) {
                String.format(Locale.US, "earned ₹%.1f Cr in net profit", latest.profitCrores)
            } else {
                String.format(Locale.US, "posted a net loss of ₹%.1f Cr", kotlin.math.abs(latest.profitCrores))
            }
            String.format(
                Locale.US,
                "According to InvestorGain's audited filings, %s's revenue %s from ₹%.1f Cr (%s) to ₹%.1f Cr (%s) and it %s in the latest period. Use the interactive chart below to compare yearly and quarterly numbers before deciding.",
                cleanName, revDir, first.revenueCrores, first.periodLabel, latest.revenueCrores, latest.periodLabel, patState
            )
        } else {
            "Live schedule, price band ($resolvedPriceBand), and GMP ($resolvedGmpText) loaded from InvestorGain as of $todayDisplay. Tap the InvestorGain citation below to inspect full RHP tables."
        }

        val revPatSummary = if (series.isNotEmpty()) {
            series.joinToString(" → ") { p ->
                String.format(Locale.US, "%s: Rev ₹%.1fCr, PAT ₹%.1fCr", p.periodLabel, p.revenueCrores, p.profitCrores)
            }
        } else {
            "Audited RHP revenue/PAT table not yet listed on InvestorGain."
        }

        val score = when {
            resolvedGmpPct >= 25.0 -> 78
            resolvedGmpPct >= 10.0 -> 66
            resolvedGmpPct < 0.0 -> 38
            else -> 56
        }

        return IpoDeepDiveVerdict(
            ipoName = cleanName,
            liveStatusLabel = resolvedStatusLabel,
            issueDatesSummary = resolvedDates,
            upperPriceInr = resolvedUpperPrice,
            lotSize = resolvedLotSize,
            gmpPercentEstimate = resolvedGmpPct,
            overallVerdict = quickVerdict,
            profitEarnScore = score,
            plainEnglishReasoning = "$noteReason Live market context: $niftyCue.",
            beginnerSummary = beginnerText,
            healthTags = healthTags,
            yearlyFinancials = yearly,
            quarterlyFinancials = quarterly,
            financialUnitLabel = "₹ Crores",
            financialDataNote = if (series.isNotEmpty()) {
                "Audited figures parsed directly from InvestorGain (${series.joinToString(", ") { it.periodLabel }})."
            } else {
                "Audited financial tables were not found on InvestorGain for this issue yet."
            },
            goodForListingGain = when {
                resolvedGmpPct >= 15.0 -> "Yes"
                resolvedGmpPct >= 5.0 -> "Moderate"
                else -> "No"
            },
            projectedListingPriceRange = resolvedPriceBand,
            expectedGainPercentRange = resolvedGmpText,
            gmpAndMomentumNote = "InvestorGain live GMP: $resolvedGmpText • $niftyCue.",
            goodForLongTerm = if (series.isNotEmpty() && series.last().profitCrores > 0) "Wait for Dip" else "No",
            scorecard = FundamentalScorecard(
                revenuePatGrowth = revPatSummary,
                peVsPeers = "Check InvestorGain RHP & peer comparison link below",
                roeRoce = "See InvestorGain Key Facts & RHP",
                debtToEquity = "See InvestorGain Balance Sheet",
                promoterHoldingPostIssue = igDetails?.freshVsOfs?.ifBlank { "Check RHP" } ?: "Check RHP",
                businessMoat = igDetails?.rawKeyFacts?.ifBlank { "Review InvestorGain live report and citations below." } ?: "Review InvestorGain live report and citations below.",
                drhpRisks = listOf(
                    "Verify official NSE/BSE RHP dates, Day-3 QIB demand, and valuation multiples before bidding.",
                    "Grey Market Premium (GMP) is unofficial and can shift quickly before listing."
                )
            ),
            citations = citations,
            modelUsed = modelLabel,
            aiGrounded = false
        )
    }

    private fun parseFinancialPeriods(arr: JSONArray?): List<IpoFinancialPeriod> {
        if (arr == null || arr.length() == 0) return emptyList()
        val parsed = mutableListOf<IpoFinancialPeriod>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val label = o.optString("periodLabel", "").trim()
            if (label.isBlank()) continue
            val rev = o.optDouble("revenueCrores", Double.NaN)
            val pat = o.optDouble("profitCrores", Double.NaN)
            val assets = o.optDouble("assetsCrores", 0.0).let { if (it.isNaN() || it < 0.0) 0.0 else it }
            if (rev.isNaN() && pat.isNaN()) continue
            val safeRev = if (rev.isNaN() || rev < 0.0) 0.0 else rev
            val safePat = if (pat.isNaN()) 0.0 else pat
            if (safeRev == 0.0 && safePat == 0.0 && assets == 0.0) continue
            val explicitMargin = if (o.has("profitMarginPercent") && !o.isNull("profitMarginPercent")) {
                o.optDouble("profitMarginPercent", Double.NaN).takeUnless { it.isNaN() }
            } else null
            parsed.add(
                IpoFinancialPeriod(
                    periodLabel = label,
                    revenueCrores = safeRev,
                    profitCrores = safePat,
                    assetsCrores = assets,
                    profitMarginPercent = explicitMargin
                )
            )
        }
        return parsed.take(4)
    }

    private fun parseHealthTags(arr: JSONArray?): List<FinancialHealthTag> {
        if (arr == null || arr.length() == 0) return emptyList()
        val tags = mutableListOf<FinancialHealthTag>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val label = o.optString("label", "").trim()
            val explanation = o.optString("explanation", "").trim()
            if (label.isBlank()) continue
            val polarity = o.optString("polarity", "CAUTION").uppercase().let {
                if (it in setOf("POSITIVE", "CAUTION", "RISK")) it else "CAUTION"
            }
            tags.add(
                FinancialHealthTag(
                    label = label,
                    polarity = polarity,
                    explanation = explanation.ifBlank { "Derived from the latest verified DRHP/RHP disclosures." }
                )
            )
        }
        return tags.take(4)
    }

    private fun augmentHealthTags(
        existing: List<FinancialHealthTag>,
        yearly: List<IpoFinancialPeriod>,
        quarterly: List<IpoFinancialPeriod>,
        debtNote: String,
        peNote: String
    ): List<FinancialHealthTag> {
        val result = existing.toMutableList()
        val series = yearly.ifEmpty { quarterly }
        if (series.isNotEmpty()) {
            val latest = series.last()
            val hasProfitTag = result.any {
                it.label.contains("profit", true) || it.label.contains("loss", true)
            }
            if (!hasProfitTag) {
                if (latest.profitCrores > 0.0) {
                    result.add(
                        FinancialHealthTag(
                            label = "Profitable",
                            polarity = "POSITIVE",
                            explanation = "The company earned a net profit in ${latest.periodLabel}, meaning revenue exceeded all operating costs and taxes."
                        )
                    )
                } else if (latest.profitCrores < 0.0) {
                    result.add(
                        FinancialHealthTag(
                            label = "Loss-Making",
                            polarity = "RISK",
                            explanation = "The company posted a net loss in ${latest.periodLabel}. Beginners should treat loss-making IPOs as higher risk."
                        )
                    )
                }
            }
            if (series.size >= 2) {
                val firstRev = series.first().revenueCrores
                val lastRev = latest.revenueCrores
                val hasRevTag = result.any { it.label.contains("revenue", true) || it.label.contains("growth", true) }
                if (!hasRevTag && firstRev > 0.0 && lastRev > firstRev * 1.1) {
                    result.add(
                        FinancialHealthTag(
                            label = "Growing Revenue",
                            polarity = "POSITIVE",
                            explanation = "Total sales expanded from ${series.first().periodLabel} to ${latest.periodLabel}, showing healthy customer demand."
                        )
                    )
                }
            }
            val latestMargin = latest.effectiveMarginPercent
            val hasMarginTag = result.any { it.label.contains("margin", true) }
            if (!hasMarginTag && latestMargin != null && latestMargin >= 12.0) {
                result.add(
                    FinancialHealthTag(
                        label = "Healthy Margin",
                        polarity = "POSITIVE",
                        explanation = String.format(
                            Locale.US,
                            "Keeps roughly ₹%.1f as profit out of every ₹100 earned in sales, showing strong pricing power.",
                            latestMargin
                        )
                    )
                )
            }
        }
        if (result.size < 4 && debtNote.contains("low", true) || debtNote.contains("debt-free", true) || debtNote.contains("zero debt", true)) {
            if (result.none { it.label.contains("debt", true) }) {
                result.add(
                    FinancialHealthTag(
                        label = "Low Debt",
                        polarity = "POSITIVE",
                        explanation = "Low borrowings reduce interest burden and make the business safer during slow economic cycles."
                    )
                )
            }
        }
        if (result.size < 4 && (peNote.contains("expensive", true) || peNote.contains("richly", true) || peNote.contains("premium", true))) {
            if (result.none { it.label.contains("valuation", true) || it.label.contains("priced", true) }) {
                result.add(
                    FinancialHealthTag(
                        label = "Rich Valuation",
                        polarity = "CAUTION",
                        explanation = "The IPO price asks for a higher multiple than listed peers, leaving less cushion if growth slows."
                    )
                )
            }
        }
        return result.distinctBy { it.label.lowercase() }.take(5)
    }

    // --- 3. Module B: Global Market & Bitcoin Watch (Strict 72h Freshness) ---

    suspend fun getGlobalAndBitcoinWatch(
        model: FreeLlmModel,
        forceRefresh: Boolean = false
    ): GlobalMarketSnapshot = coroutineScope {
        val todayIso = LiveDataFetcher.todayIstIso()
        val cacheKey = "global_btc_${todayIso}_${model.modelId}"
        cache.get<GlobalMarketSnapshot>(cacheKey, forceRefresh)?.let { return@coroutineScope it }

        val indicesDeferred = async {
            liveDataFetcher.fetchYahooQuotesBatch(LiveDataFetcher.GLOBAL_WATCH_SYMBOLS)
        }
        val macroNewsDeferred = async {
            liveDataFetcher.fetchGoogleNewsRss(
                query = "US Federal Reserve OR Wall Street OR tariffs OR crude oil OR inflation global markets India",
                maxItems = 8,
                maxAgeHours = STRICT_NEWS_AGE_HOURS
            )
        }
        val btcNewsDeferred = async {
            liveDataFetcher.fetchGoogleNewsRss(
                query = "Bitcoin BTC price OR spot Bitcoin ETF inflows OR crypto market",
                maxItems = 6,
                maxAgeHours = STRICT_NEWS_AGE_HOURS
            )
        }

        val indices = indicesDeferred.await()
        val macroRss = macroNewsDeferred.await()
        val btcRss = btcNewsDeferred.await()
        val btcRaw = liveDataFetcher.fetchBitcoinMetrics(btcRss)

        val (macroEnriched, btcEnriched, aiEnhanced) = enrichGlobalAndBtcWithLlm(
            todayDisplay = LiveDataFetcher.todayIstDisplay(),
            indices = indices,
            macroRss = macroRss,
            btcMetrics = btcRaw,
            model = model
        )

        val snapshot = GlobalMarketSnapshot(
            indices = indices,
            macroNews = macroEnriched,
            bitcoin = btcEnriched,
            aiEnhanced = aiEnhanced,
            updatedAtMs = System.currentTimeMillis()
        )
        cache.put(cacheKey, snapshot)
        snapshot
    }

    private suspend fun enrichGlobalAndBtcWithLlm(
        todayDisplay: String,
        indices: List<TickerQuote>,
        macroRss: List<NewsCitation>,
        btcMetrics: BitcoinMetrics,
        model: FreeLlmModel
    ): Triple<List<MacroNewsItem>, BitcoinMetrics, Boolean> {
        val defaultMacro = macroRss.take(6).map { n ->
            MacroNewsItem(
                headline = n.title,
                source = n.source,
                url = n.url,
                publishedAt = n.publishedAt,
                publishedAtMs = n.publishedAtMs,
                indiaEquityImpact = n.snippet.ifBlank { "Fresh 72h macro development — watch FII flows, Nifty IT, and USD/INR." },
                impactDirection = "NEUTRAL"
            )
        }

        if (!openRouterClient.hasValidApiKey() || (macroRss.isEmpty() && btcMetrics.newsItems.isEmpty())) {
            return Triple(defaultMacro, btcMetrics, false)
        }

        val indicesSummary = indices.joinToString(" | ") {
            String.format(Locale.US, "%s: %.2f (%+.2f%%)", it.displayName, it.price, it.changePercent)
        }
        val macroBlock = macroRss.take(6).mapIndexed { i, n ->
            "[$i] (${n.publishedAt}) ${n.title} (${n.source}): ${n.snippet}"
        }.joinToString("\n")
        val btcBlock = btcMetrics.newsItems.take(5).mapIndexed { i, n ->
            "[$i] (${n.publishedAt}) ${n.headline} (${n.source}): ${n.impactSummary}"
        }.joinToString("\n")

        val prompt = """
            Today's live date is $todayDisplay. All headlines below are verified within the last 72 hours.
            Live Global Indices: $indicesSummary
            Live Bitcoin: $${String.format(Locale.US, "%.0f", btcMetrics.priceUsd)} (${String.format(Locale.US, "%+.2f%%", btcMetrics.change24hPercent)} 24h)

            MACRO HEADLINES (LAST 72 HOURS):
            $macroBlock

            BITCOIN HEADLINES (LAST 72 HOURS):
            $btcBlock

            Return strict JSON with:
            - macroImpacts: array matching MACRO HEADLINES indices, each { "index": int, "indiaEquityImpact": "1-2 concise sentences on how this affects Indian equities/Nifty/FIIs", "impactDirection": "BULLISH"|"BEARISH"|"NEUTRAL" }
            - btcImpacts: array matching BITCOIN HEADLINES indices, each { "index": int, "impactSummary": "2-line crypto market impact summary" }
            - btcSentiment: one of "BULLISH / ACCUMULATION", "NEUTRAL / RANGEBOUND", "RISK-OFF / FEAR"
        """.trimIndent()

        val resp = openRouterClient.complete(
            messages = listOf(
                OpenRouterChatMessage("system", "Return strictly valid JSON."),
                OpenRouterChatMessage("user", prompt)
            ),
            preferredModel = model,
            expectJson = true
        )

        val json = resp.getOrNull()?.content?.let { openRouterClient.extractJsonObject(it) }
            ?: return Triple(defaultMacro, btcMetrics, false)

        val macroMap = mutableMapOf<Int, Pair<String, String>>()
        val mArr = json.optJSONArray("macroImpacts")
        if (mArr != null) {
            for (i in 0 until mArr.length()) {
                val o = mArr.optJSONObject(i) ?: continue
                macroMap[o.optInt("index", i)] = o.optString("indiaEquityImpact", "") to
                    o.optString("impactDirection", "NEUTRAL")
            }
        }

        val finalMacro = macroRss.take(6).mapIndexed { idx, n ->
            val mapped = macroMap[idx]
            MacroNewsItem(
                headline = n.title,
                source = n.source,
                url = n.url,
                publishedAt = n.publishedAt,
                publishedAtMs = n.publishedAtMs,
                indiaEquityImpact = mapped?.first?.takeIf { it.isNotBlank() }
                    ?: n.snippet.ifBlank { "Watch FII flows and USD/INR sensitivity." },
                impactDirection = mapped?.second?.takeIf { it.isNotBlank() } ?: "NEUTRAL"
            )
        }

        val btcMap = mutableMapOf<Int, String>()
        val bArr = json.optJSONArray("btcImpacts")
        if (bArr != null) {
            for (i in 0 until bArr.length()) {
                val o = bArr.optJSONObject(i) ?: continue
                btcMap[o.optInt("index", i)] = o.optString("impactSummary", "")
            }
        }

        val finalBtc = btcMetrics.copy(
            sentimentLabel = json.optString("btcSentiment", btcMetrics.sentimentLabel),
            newsItems = btcMetrics.newsItems.mapIndexed { idx, item ->
                BitcoinNewsItem(
                    headline = item.headline,
                    source = item.source,
                    url = item.url,
                    publishedAt = item.publishedAt,
                    publishedAtMs = item.publishedAtMs,
                    impactSummary = btcMap[idx]?.takeIf { it.isNotBlank() } ?: item.impactSummary
                )
            }
        )

        return Triple(finalMacro, finalBtc, true)
    }

    // --- 4. Module C: Falling Stocks & Root-Cause Tracker (Strict 72h Freshness) ---

    suspend fun getFallingStocksWatchlist(
        model: FreeLlmModel,
        forceRefresh: Boolean = false
    ): FallingStocksSnapshot = coroutineScope {
        val todayIso = LiveDataFetcher.todayIstIso()
        val cacheKey = "falling_stocks_${todayIso}_${model.modelId}"
        cache.get<FallingStocksSnapshot>(cacheKey, forceRefresh)?.let { return@coroutineScope it }

        val indianQuotesDeferred = async {
            liveDataFetcher.fetchYahooQuotesBatch(
                LiveDataFetcher.MONITORED_INDIAN_STOCKS.map { Triple(it.first, it.second, "NSE India") }
            )
        }
        val globalQuotesDeferred = async {
            liveDataFetcher.fetchYahooQuotesBatch(
                LiveDataFetcher.MONITORED_GLOBAL_STOCKS.map { Triple(it.first, it.second, "Global") }
            )
        }

        val indianDecliners = indianQuotesDeferred.await()
            .sortedBy { it.changePercent }
            .take(5)
        val globalDecliners = globalQuotesDeferred.await()
            .sortedBy { it.changePercent }
            .take(2)

        val candidates = (indianDecliners + globalDecliners).distinctBy { it.symbol }

        val newsPerStock = candidates.map { q ->
            async {
                q.symbol to liveDataFetcher.fetchGoogleNewsRss(
                    query = "${q.displayName} stock OR share price",
                    maxItems = 4,
                    maxAgeHours = STRICT_NEWS_AGE_HOURS
                )
            }
        }.awaitAll().toMap()

        val (reports, aiGrounded) = synthesizeFallingStocks(candidates, newsPerStock, model)
        val snapshot = FallingStocksSnapshot(
            reports = reports,
            aiGrounded = aiGrounded,
            updatedAtMs = System.currentTimeMillis()
        )
        cache.put(cacheKey, snapshot)
        snapshot
    }

    suspend fun diagnoseSingleStockDrop(
        query: String,
        model: FreeLlmModel
    ): FallingStockReport = coroutineScope {
        val resolved = liveDataFetcher.searchYahooTicker(query)
        val symbol = resolved?.first ?: query.trim().uppercase()
        val displayName = resolved?.second ?: query.trim()
        val exchange = if (symbol.endsWith(".NS") || symbol.endsWith(".BO")) "NSE/BSE India" else "Global"

        val quoteDeferred = async { liveDataFetcher.fetchYahooQuote(symbol, displayName, exchange) }
        val newsDeferred = async {
            liveDataFetcher.fetchGoogleNewsRss(
                query = "$displayName OR $symbol stock share price news",
                maxItems = 6,
                maxAgeHours = STRICT_NEWS_AGE_HOURS
            )
        }

        val quote = quoteDeferred.await() ?: TickerQuote(
            symbol = symbol,
            displayName = displayName,
            region = exchange,
            price = 0.0,
            change = 0.0,
            changePercent = 0.0,
            currency = if (exchange.contains("India")) "INR" else "USD"
        )
        val news = newsDeferred.await()

        val (reports, _) = synthesizeFallingStocks(
            quotes = listOf(quote),
            newsMap = mapOf(quote.symbol to news),
            model = model
        )
        reports.first()
    }

    private suspend fun synthesizeFallingStocks(
        quotes: List<TickerQuote>,
        newsMap: Map<String, List<NewsCitation>>,
        model: FreeLlmModel
    ): Pair<List<FallingStockReport>, Boolean> {
        if (quotes.isEmpty()) return emptyList<FallingStockReport>() to false

        fun fallbackReports(): List<FallingStockReport> = quotes.map { q ->
            val cites = newsMap[q.symbol].orEmpty()
            val topHeadline = cites.firstOrNull()?.let { "(${it.publishedAt}) ${it.title}" }
                ?: "No breaking 72h headline found; price move tracks broader sector/index flows."
            val lowerAll = cites.joinToString(" ") { "${it.title} ${it.snippet}" }.lowercase()
            val badge = when {
                lowerAll.contains("tariff") || lowerAll.contains("us ") || lowerAll.contains("fed") || lowerAll.contains("global") || lowerAll.contains("downgrade") ->
                    "International / Macro Trigger"
                lowerAll.contains("profit") || lowerAll.contains("q1") || lowerAll.contains("q2") || lowerAll.contains("q3") || lowerAll.contains("q4") || lowerAll.contains("earnings") ->
                    "Earnings Miss"
                lowerAll.contains("sebi") || lowerAll.contains("rbi") || lowerAll.contains("regulatory") ->
                    "Regulatory / SEBI Action"
                lowerAll.contains("block deal") || lowerAll.contains("promoter") || lowerAll.contains("stake sale") ->
                    "Block Deal / Promoter Selling"
                else -> "Sector Headwind"
            }
            FallingStockReport(
                ticker = q.symbol,
                companyName = q.displayName,
                exchangeLabel = q.region,
                price = q.price,
                currency = q.currency,
                changePercent = q.changePercent,
                volumeSpikeRatio = q.volumeSpikeRatio,
                catalystBadge = badge,
                rootCauseBreakdown = topHeadline + (cites.firstOrNull()?.snippet?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""),
                internationalCatalystHighlight = if (badge == "International / Macro Trigger") {
                    "Global / foreign macro cue flagged in latest 72h headlines."
                } else {
                    "Review attached 72h news sources or add OPENROUTER_API_KEY for AI international trigger attribution."
                },
                citations = cites,
                aiGrounded = false
            )
        }

        if (!openRouterClient.hasValidApiKey()) {
            return fallbackReports() to false
        }

        val todayDisplay = LiveDataFetcher.todayIstDisplay()
        val inputBlock = quotes.mapIndexed { idx, q ->
            val cites = newsMap[q.symbol].orEmpty().joinToString(" ; ") { "(${it.publishedAt}) ${it.title} [${it.source}]" }
            "[$idx] ${q.displayName} (${q.symbol}, ${q.region}) | Price: ${String.format(Locale.US, "%.2f", q.price)} ${q.currency} | Change: ${String.format(Locale.US, "%+.2f%%", q.changePercent)} | VolRatio: ${String.format(Locale.US, "%.1fx", q.volumeSpikeRatio)} | 72h News: ${cites.ifBlank { "None in last 72h" }}"
        }.joinToString("\n")

        val prompt = """
            Today is $todayDisplay. Analyze why each stock below is moving/falling using ONLY the live price, volume, and verified 72-hour news headlines provided.
            Explicitly identify any INTERNATIONAL catalysts (US tariffs, weak US/European client demand, global commodity swings, foreign brokerage downgrades, or global supply-chain/geopolitical disruptions).
            Return strict JSON with key "stocks" containing an array matching indices:
            - index (int)
            - catalystBadge: strictly one of "International / Macro Trigger", "Earnings Miss", "Regulatory / SEBI Action", "Block Deal / Promoter Selling", "Sector Headwind"
            - rootCauseBreakdown: 2-3 clear sentences connecting price move to exact 72h news events (or noting broad market rotation if no company-specific 72h news exists)
            - internationalCatalystHighlight: 1 crisp sentence naming the exact international trigger (or stating "No direct international catalyst reported in the last 72 hours.")

            STOCKS:
            $inputBlock
        """.trimIndent()

        val resp = openRouterClient.complete(
            messages = listOf(
                OpenRouterChatMessage("system", "Return strictly valid JSON."),
                OpenRouterChatMessage("user", prompt)
            ),
            preferredModel = model,
            expectJson = true
        )

        val json = resp.getOrNull()?.content?.let { openRouterClient.extractJsonObject(it) }
        val arr = json?.optJSONArray("stocks") ?: return fallbackReports() to false

        val byIdx = mutableMapOf<Int, JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            byIdx[o.optInt("index", i)] = o
        }

        val reports = quotes.mapIndexed { idx, q ->
            val o = byIdx[idx]
            val cites = newsMap[q.symbol].orEmpty()
            FallingStockReport(
                ticker = q.symbol,
                companyName = q.displayName,
                exchangeLabel = q.region,
                price = q.price,
                currency = q.currency,
                changePercent = q.changePercent,
                volumeSpikeRatio = q.volumeSpikeRatio,
                catalystBadge = o?.optString("catalystBadge", "Sector Headwind") ?: "Sector Headwind",
                rootCauseBreakdown = o?.optString("rootCauseBreakdown", cites.firstOrNull()?.title ?: "Monitoring intraday move.") ?: "",
                internationalCatalystHighlight = o?.optString("internationalCatalystHighlight", "No direct international catalyst reported in the last 72 hours.") ?: "",
                citations = cites,
                aiGrounded = o != null
            )
        }
        return reports to true
    }

    // --- 5. Module D: FII / FPI in India Radar (Live NSE + Multi-Portal Cash Tables + Fresh RSS) ---

    suspend fun getFiiDiiRadar(
        model: FreeLlmModel,
        forceRefresh: Boolean = false
    ): FiiDiiRadarSnapshot = coroutineScope {
        val todayIso = LiveDataFetcher.todayIstIso()
        val cacheKey = "fii_dii_live_${todayIso}_${model.modelId}"
        cache.get<FiiDiiRadarSnapshot>(cacheKey, forceRefresh)?.let { return@coroutineScope it }

        val liveTableDeferred = async {
            withTimeoutOrNull(14_000L) {
                fiiDiiLiveFetcher.fetchLiveFiiDiiData()
            } ?: FiiDiiLiveData(emptyList())
        }
        val flowNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "\"FII\" OR \"DII\" OR \"FPI\" crores India cash market",
                    maxItems = 8,
                    maxAgeHours = 96L // Covers weekend + Friday provisional data cleanly
                )
            }.orEmpty()
        }
        val sectorNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "FPI OR FII buying OR selling India sectors banking IT pharma auto",
                    maxItems = 8,
                    maxAgeHours = 120L
                )
            }.orEmpty()
        }
        val dealNewsDeferred = async {
            withTimeoutOrNull(9_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "NSE OR BSE \"bulk deal\" OR \"block deal\" FII OR foreign fund India",
                    maxItems = 6,
                    maxAgeHours = 96L
                )
            }.orEmpty()
        }

        val liveData = liveTableDeferred.await()
        val rssHeadlines = (flowNewsDeferred.await() + sectorNewsDeferred.await() + dealNewsDeferred.await())
            .distinctBy { it.title.lowercase() }
            .sortedByDescending { it.publishedAtMs }
            .take(12)

        val allCitations = (liveData.sourcesUsed + rssHeadlines)
            .distinctBy { it.url }
            .take(14)

        val snapshot = synthesizeFiiDiiRadar(liveData, rssHeadlines, allCitations, model)
        if (snapshot.periods.any { it.hasPublishedNumbers } || snapshot.headlines.isNotEmpty()) {
            cache.put(cacheKey, snapshot)
        }
        snapshot
    }

    private fun parseLiveCroreNumber(text: String, keyword: String): Double? {
        val pattern = Regex(
            "$keyword[^\\d]{0,40}(sold|bought|net\\s+outflow|net\\s+inflow|sell|buy|pumped|pulled|offloaded)?[^\\d]{0,20}(?:Rs\\.?|INR|₹)?\\s*([\\d,]+(?:\\.\\d+)?)\\s*(?:cr|crore)",
            RegexOption.IGNORE_CASE
        )
        val match = pattern.find(text) ?: return null
        val action = match.groupValues[1].lowercase()
        val rawNum = match.groupValues[2].replace(",", "").toDoubleOrNull() ?: return null
        val isNegative = action.contains("sold") || action.contains("sell") ||
            action.contains("outflow") || action.contains("pulled") || action.contains("offloaded")
        return if (isNegative) -rawNum else rawNum
    }

    private fun buildDeterministicFlowPeriods(
        liveData: FiiDiiLiveData,
        rssHeadlines: List<NewsCitation>
    ): List<FiiDiiFlowPeriod> {
        val rows = liveData.dailyRows
        val latest = rows.firstOrNull()

        // 1. Daily Period: Prefer NSE/Moneycontrol/Groww live session, else regex from fresh FII/DII headlines
        val dailyPeriod = if (latest != null) {
            val buySellNote = if (latest.fiiBuyCrores > 0.0 || latest.diiBuyCrores > 0.0) {
                String.format(
                    Locale.US,
                    "%s (%s) • FII Buy ₹%,.0f Cr / Sell ₹%,.0f Cr | DII Buy ₹%,.0f Cr / Sell ₹%,.0f Cr",
                    latest.sourceName,
                    latest.dateDisplay,
                    latest.fiiBuyCrores,
                    latest.fiiSellCrores,
                    latest.diiBuyCrores,
                    latest.diiSellCrores
                )
            } else {
                String.format(
                    Locale.US,
                    "%s (%s) • Live cash provisional net flows: FII %+,.2f Cr, DII %+,.2f Cr.",
                    latest.sourceName,
                    latest.dateDisplay,
                    latest.fiiNetCrores,
                    latest.diiNetCrores
                )
            }
            FiiDiiFlowPeriod(
                timeframe = FlowTimeframe.DAILY,
                periodLabel = latest.dateDisplay,
                fiiNetCrores = latest.fiiNetCrores,
                diiNetCrores = latest.diiNetCrores,
                summaryNote = buySellNote,
                hasPublishedNumbers = true
            )
        } else {
            val combinedText = rssHeadlines.joinToString(" | ") { "${it.title} ${it.snippet}" }
            val parsedFii = parseLiveCroreNumber(combinedText, "(?:FIIs?|FPIs?)")
            val parsedDii = parseLiveCroreNumber(combinedText, "DIIs?")
            val hasDaily = parsedFii != null || parsedDii != null
            FiiDiiFlowPeriod(
                timeframe = FlowTimeframe.DAILY,
                periodLabel = "Latest Session",
                fiiNetCrores = parsedFii ?: 0.0,
                diiNetCrores = parsedDii ?: 0.0,
                summaryNote = if (hasDaily) {
                    "Parsed directly from latest provisional FII/DII cash market reports."
                } else {
                    "Exchange provisional ₹ Cr totals update after 6:30 PM IST — tap live sources below to check directly."
                },
                hasPublishedNumbers = hasDaily
            )
        }

        // 2. Weekly Period (Last 5 Trading Sessions)
        val fiveDays = rows.take(5)
        val weeklyPeriod = if (fiveDays.size >= 2) {
            val fiiSum = fiveDays.sumOf { it.fiiNetCrores }
            val diiSum = fiveDays.sumOf { it.diiNetCrores }
            val startLbl = fiveDays.last().dateDisplay.substringBeforeLast(" ")
            val endLbl = fiveDays.first().dateDisplay
            val miniTrail = fiveDays.take(3).joinToString(" • ") { r ->
                String.format(Locale.US, "%s: FII %+,.0f Cr", r.dateDisplay.substringBeforeLast(" "), r.fiiNetCrores)
            }
            FiiDiiFlowPeriod(
                timeframe = FlowTimeframe.WEEKLY,
                periodLabel = "${fiveDays.size}-Day ($startLbl – $endLbl)",
                fiiNetCrores = fiiSum,
                diiNetCrores = diiSum,
                summaryNote = "Sum of latest ${fiveDays.size} live cash sessions ($miniTrail).",
                hasPublishedNumbers = true
            )
        } else if (latest != null) {
            FiiDiiFlowPeriod(
                timeframe = FlowTimeframe.WEEKLY,
                periodLabel = "Latest Session (${latest.dateDisplay})",
                fiiNetCrores = latest.fiiNetCrores,
                diiNetCrores = latest.diiNetCrores,
                summaryNote = "Multi-day history table temporarily limited — displaying latest verified NSE session (${latest.dateDisplay}).",
                hasPublishedNumbers = true
            )
        } else {
            FiiDiiFlowPeriod(
                timeframe = FlowTimeframe.WEEKLY,
                periodLabel = "5-Day Rolling",
                fiiNetCrores = 0.0,
                diiNetCrores = 0.0,
                summaryNote = "Multi-day exchange cash history temporarily unavailable — tap Refresh or check NSE/Moneycontrol links below.",
                hasPublishedNumbers = false
            )
        }

        // 3. Monthly Period (Month-to-Date)
        val monthlyPeriod = when {
            liveData.monthlyOverride != null -> {
                val m = liveData.monthlyOverride
                FiiDiiFlowPeriod(
                    timeframe = FlowTimeframe.MONTHLY,
                    periodLabel = m.dateDisplay,
                    fiiNetCrores = m.fiiNetCrores,
                    diiNetCrores = m.diiNetCrores,
                    summaryNote = String.format(
                        Locale.US,
                        "Live Month-to-Date cash total from %s: FII %+,.0f Cr vs DII %+,.0f Cr.",
                        m.sourceName,
                        m.fiiNetCrores,
                        m.diiNetCrores
                    ),
                    hasPublishedNumbers = true
                )
            }
            rows.isNotEmpty() -> {
                val latestMonthPrefix = rows.first().dateIso.take(7) // e.g. "2026-12"
                val mtdRows = rows.filter { it.dateIso.startsWith(latestMonthPrefix) }
                val activeRows = if (mtdRows.isNotEmpty()) mtdRows else rows
                val fiiMtd = activeRows.sumOf { it.fiiNetCrores }
                val diiMtd = activeRows.sumOf { it.diiNetCrores }
                val monthLabel = activeRows.first().dateDisplay.substringAfter(" ").ifBlank { latestMonthPrefix }
                FiiDiiFlowPeriod(
                    timeframe = FlowTimeframe.MONTHLY,
                    periodLabel = "$monthLabel MTD (${activeRows.size}d)",
                    fiiNetCrores = fiiMtd,
                    diiNetCrores = diiMtd,
                    summaryNote = String.format(
                        Locale.US,
                        "Aggregated across %d live %s cash sessions: FII %+,.0f Cr vs DII %+,.0f Cr.",
                        activeRows.size,
                        monthLabel,
                        fiiMtd,
                        diiMtd
                    ),
                    hasPublishedNumbers = true
                )
            }
            else -> FiiDiiFlowPeriod(
                timeframe = FlowTimeframe.MONTHLY,
                periodLabel = "Month-to-Date",
                fiiNetCrores = 0.0,
                diiNetCrores = 0.0,
                summaryNote = "Month-to-date cash total temporarily unavailable — tap Refresh or open live exchange links below.",
                hasPublishedNumbers = false
            )
        }

        return listOf(dailyPeriod, weeklyPeriod, monthlyPeriod)
    }

    private fun extractGroundedSectorsFromHeadlines(
        headlines: List<NewsCitation>
    ): Pair<List<SectorFlowItem>, List<SectorFlowItem>> {
        val sectorKeywords = listOf(
            "Banking & Financials" to listOf("bank", "financial", "nbfc", "bfsi"),
            "IT Services" to listOf("it stocks", "it sector", "software", "tech", "infosys", "tcs"),
            "Pharma & Healthcare" to listOf("pharma", "healthcare", "hospital"),
            "Auto & EV" to listOf("auto", "automobile", "ev"),
            "Oil, Gas & Energy" to listOf("oil", "gas", "energy", "power"),
            "Metals & Mining" to listOf("metal", "steel", "mining"),
            "Capital Goods & Infra" to listOf("capital goods", "infra", "defence", "defense"),
            "FMCG & Consumer" to listOf("fmcg", "consumer"),
            "Telecom" to listOf("telecom", "airtel", "jio"),
            "Realty" to listOf("realty", "real estate")
        )
        val inflows = mutableListOf<SectorFlowItem>()
        val outflows = mutableListOf<SectorFlowItem>()

        for ((sectorName, keywords) in sectorKeywords) {
            val matched = headlines.firstOrNull { h ->
                val txt = "${h.title} ${h.snippet}".lowercase()
                keywords.any { kw -> Regex("\\b${Regex.escape(kw)}").containsMatchIn(txt) }
            } ?: continue

            val lower = "${matched.title} ${matched.snippet}".lowercase()
            val isSell = lower.contains("sell") || lower.contains("sold") || lower.contains("outflow") ||
                lower.contains("dump") || lower.contains("pull") || lower.contains("trim") || lower.contains("exit")
            val isBuy = lower.contains("buy") || lower.contains("bought") || lower.contains("inflow") ||
                lower.contains("pour") || lower.contains("add") || lower.contains("bet on") || lower.contains("pick")

            if (isBuy && !isSell && inflows.size < 3) {
                inflows.add(
                    SectorFlowItem(
                        sector = sectorName,
                        direction = "INFLOW",
                        estimatedMagnitude = "FII Buying",
                        driverNote = "${matched.title} (${matched.source} • ${matched.publishedAt})"
                    )
                )
            } else if (isSell && outflows.size < 3) {
                outflows.add(
                    SectorFlowItem(
                        sector = sectorName,
                        direction = "OUTFLOW",
                        estimatedMagnitude = "FII Selling",
                        driverNote = "${matched.title} (${matched.source} • ${matched.publishedAt})"
                    )
                )
            }
        }
        return inflows to outflows
    }

    private suspend fun synthesizeFiiDiiRadar(
        liveData: FiiDiiLiveData,
        rssHeadlines: List<NewsCitation>,
        allCitations: List<NewsCitation>,
        model: FreeLlmModel
    ): FiiDiiRadarSnapshot {
        val verifiedPeriods = buildDeterministicFlowPeriods(liveData, rssHeadlines)
        val (rssInflows, rssOutflows) = extractGroundedSectorsFromHeadlines(rssHeadlines)

        fun directFallbackSnapshot(): FiiDiiRadarSnapshot {
            return FiiDiiRadarSnapshot(
                periods = verifiedPeriods,
                inflowSectors = rssInflows,
                outflowSectors = rssOutflows,
                activeStocks = rssHeadlines.take(5).map { h ->
                    val tag = when {
                        h.title.contains("block deal", true) -> "Block Deal"
                        h.title.contains("bulk deal", true) -> "Bulk Deal"
                        h.title.contains("buy", true) || h.title.contains("inflow", true) -> "FII Buying"
                        h.title.contains("sell", true) || h.title.contains("outflow", true) -> "FII Selling"
                        else -> "FII/FPI Flow"
                    }
                    FiiActiveStockItem(
                        companyName = h.title.take(68),
                        ticker = "NSE/BSE",
                        activityType = tag,
                        detailNote = h.snippet.ifBlank { "${h.publishedAt} — tap to open full institutional report." },
                        citationUrl = h.url,
                        source = "${h.source} • ${h.publishedAt}"
                    )
                },
                headlines = allCitations,
                aiGrounded = liveData.dailyRows.isNotEmpty(),
                updatedAtMs = System.currentTimeMillis()
            )
        }

        if (!openRouterClient.hasValidApiKey() || (rssHeadlines.isEmpty() && liveData.dailyRows.isEmpty())) {
            return directFallbackSnapshot()
        }

        val todayDisplay = LiveDataFetcher.todayIstDisplay()
        val exchangeBlock = if (liveData.dailyRows.isEmpty()) {
            "Direct exchange cash rows unavailable; rely on headlines below."
        } else {
            liveData.dailyRows.take(7).joinToString("\n") { r ->
                String.format(
                    Locale.US,
                    "- %s (%s): FII Net %+,.2f Cr (Buy %,.0f / Sell %,.0f) | DII Net %+,.2f Cr (Buy %,.0f / Sell %,.0f)",
                    r.dateDisplay, r.sourceName, r.fiiNetCrores, r.fiiBuyCrores, r.fiiSellCrores,
                    r.diiNetCrores, r.diiBuyCrores, r.diiSellCrores
                )
            }
        }

        val newsBlock = rssHeadlines.mapIndexed { idx, h ->
            "[${idx + 1}] (${h.publishedAt}) ${h.title} — ${h.source} | ${h.snippet} | URL: ${h.url}"
        }.joinToString("\n")

        val prompt = """
            Today is $todayDisplay. You are ProfitEarn's FII / FPI India Flow Desk.
            Using ONLY the LIVE EXCHANGE CASH DATA and FRESH NEWS HEADLINES below, synthesize the institutional flow commentary, sector rotation (inflows vs outflows), and stocks seeing FII/FPI buying or bulk/block deals.
            CRITICAL: Never invent ₹ Crore numbers. Ground daily/weekly/monthly numbers strictly in the exchange data or headlines below.

            LIVE EXCHANGE FII/DII CASH SESSIONS (₹ Crores):
            $exchangeBlock

            FRESH FII/FPI HEADLINES:
            $newsBlock

            Return strict JSON with exact keys:
            - daily: { "periodLabel": string, "fiiNetCrores": number, "diiNetCrores": number, "hasPublishedNumbers": boolean, "summaryNote": string }
            - weekly: { "periodLabel": string, "fiiNetCrores": number, "diiNetCrores": number, "hasPublishedNumbers": boolean, "summaryNote": string }
            - monthly: { "periodLabel": string, "fiiNetCrores": number, "diiNetCrores": number, "hasPublishedNumbers": boolean, "summaryNote": string }
            - inflowSectors: array of 0 to 3 objects { "sector": string, "estimatedMagnitude": string, "driverNote": string }
            - outflowSectors: array of 0 to 3 objects { "sector": string, "estimatedMagnitude": string, "driverNote": string }
            - activeStocks: array of 0 to 4 objects { "companyName": string, "ticker": string, "activityType": string ("Bulk Deal"|"Block Deal"|"FPI Stake Increase"|"FII Buying"|"FII Selling"), "detailNote": string, "sourceIndex": 1-based int }
        """.trimIndent()

        val resp = openRouterClient.complete(
            messages = listOf(
                OpenRouterChatMessage("system", "Return strictly valid JSON. Never fabricate FII/DII crore numbers if absent."),
                OpenRouterChatMessage("user", prompt)
            ),
            preferredModel = model,
            expectJson = true,
            temperature = 0.15
        )

        val json = resp.getOrNull()?.content?.let { openRouterClient.extractJsonObject(it) }
            ?: return directFallbackSnapshot()

        fun mergePeriod(verified: FiiDiiFlowPeriod, key: String): FiiDiiFlowPeriod {
            val o = json.optJSONObject(key)
            // Always preserve exact direct exchange numbers when we have them; enrich summaryNote if helpful
            if (verified.hasPublishedNumbers) {
                val aiNote = o?.optString("summaryNote", "").orEmpty().trim()
                return verified.copy(
                    summaryNote = if (aiNote.length > 20 && !verified.summaryNote.contains("Buy")) {
                        "$aiNote (${verified.summaryNote})"
                    } else {
                        verified.summaryNote
                    }
                )
            }
            val fii = o?.optDouble("fiiNetCrores", 0.0)?.let { if (it.isNaN()) 0.0 else it } ?: 0.0
            val dii = o?.optDouble("diiNetCrores", 0.0)?.let { if (it.isNaN()) 0.0 else it } ?: 0.0
            val hasNums = (o?.optBoolean("hasPublishedNumbers", false) == true) && (fii != 0.0 || dii != 0.0)
            return if (hasNums) {
                FiiDiiFlowPeriod(
                    timeframe = verified.timeframe,
                    periodLabel = o?.optString("periodLabel", verified.periodLabel).orEmpty().ifBlank { verified.periodLabel },
                    fiiNetCrores = fii,
                    diiNetCrores = dii,
                    summaryNote = o?.optString("summaryNote", verified.summaryNote).orEmpty().ifBlank { verified.summaryNote },
                    hasPublishedNumbers = true
                )
            } else {
                verified
            }
        }

        fun parseSectors(key: String, dir: String): List<SectorFlowItem> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("sector", "").trim()
                if (name.isBlank()) return@mapNotNull null
                SectorFlowItem(
                    sector = name,
                    direction = dir,
                    estimatedMagnitude = o.optString("estimatedMagnitude", dir),
                    driverNote = o.optString("driverNote", "")
                )
            }
        }

        val stocksArr = json.optJSONArray("activeStocks")
        val stocks = mutableListOf<FiiActiveStockItem>()
        if (stocksArr != null) {
            for (i in 0 until stocksArr.length()) {
                val o = stocksArr.optJSONObject(i) ?: continue
                val srcIdx = (o.optInt("sourceIndex", 1) - 1).coerceIn(0, (rssHeadlines.size - 1).coerceAtLeast(0))
                val cite = rssHeadlines.getOrNull(srcIdx)
                stocks.add(
                    FiiActiveStockItem(
                        companyName = o.optString("companyName", "Indian Equity"),
                        ticker = o.optString("ticker", "NSE"),
                        activityType = o.optString("activityType", "FII Buying"),
                        detailNote = o.optString("detailNote", ""),
                        citationUrl = cite?.url.orEmpty(),
                        source = cite?.let { "${it.source} • ${it.publishedAt}" } ?: "Market News"
                    )
                )
            }
        }

        val finalInflows = parseSectors("inflowSectors", "INFLOW").ifEmpty { rssInflows }
        val finalOutflows = parseSectors("outflowSectors", "OUTFLOW").ifEmpty { rssOutflows }
        val finalStocks = stocks.ifEmpty { directFallbackSnapshot().activeStocks }

        return FiiDiiRadarSnapshot(
            periods = listOf(
                mergePeriod(verifiedPeriods[0], "daily"),
                mergePeriod(verifiedPeriods[1], "weekly"),
                mergePeriod(verifiedPeriods[2], "monthly")
            ),
            inflowSectors = finalInflows,
            outflowSectors = finalOutflows,
            activeStocks = finalStocks,
            headlines = allCitations,
            aiGrounded = true,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    // --- 6. Live Pre-Flight Research for 60-Second Morning Brief & Copilot ---

    suspend fun buildFreshMorningBriefContext(model: FreeLlmModel): String = coroutineScope {
        val todayIso = LiveDataFetcher.todayIstIso()
        val todayDisplay = LiveDataFetcher.todayIstDisplay()

        val tickersDeferred = async { withTimeoutOrNull(10_000L) { getTickerStrip(forceRefresh = true) }.orEmpty() }
        val iposDeferred = async { withTimeoutOrNull(14_000L) { getIpoFeed(model = model, forceRefresh = true) } }
        val globalDeferred = async { withTimeoutOrNull(14_000L) { getGlobalAndBitcoinWatch(model = model, forceRefresh = true) } }
        val fallingDeferred = async { withTimeoutOrNull(14_000L) { getFallingStocksWatchlist(model = model, forceRefresh = true) } }
        val fiiDeferred = async { withTimeoutOrNull(14_000L) { getFiiDiiRadar(model = model, forceRefresh = true) } }

        val tickers = tickersDeferred.await()
        val ipoSnap = iposDeferred.await() ?: IpoFeedSnapshot(emptyList(), emptyList(), false, todayDisplay)
        val globalSnap = globalDeferred.await() ?: GlobalMarketSnapshot(
            indices = emptyList(),
            macroNews = emptyList(),
            bitcoin = BitcoinMetrics(0.0, 0.0, 0.0, 0.0, 0.0, "LIVE CHECK", emptyList()),
            aiEnhanced = false
        )
        val fallingSnap = fallingDeferred.await() ?: FallingStocksSnapshot(emptyList(), false)
        val fiiSnap = fiiDeferred.await() ?: FiiDiiRadarSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), false)

        val sb = StringBuilder()
        sb.appendLine("LIVE RESEARCH DOSSIER — DATE: $todayDisplay ($todayIso IST)")
        sb.appendLine()

        sb.appendLine("1. LIVE MARKET INDICES & FX:")
        tickers.forEach { q ->
            sb.appendLine(String.format(Locale.US, "- %s (%s): %.2f %s (%+.2f%%)", q.displayName, q.symbol, q.price, q.currency, q.changePercent))
        }
        sb.appendLine()

        sb.appendLine("2. DATE-VERIFIED INDIAN IPO CALENDAR (AS OF $todayDisplay):")
        val openIpos = ipoSnap.issues.filter { it.status == IpoStatus.OPEN }
        val upcomingIpos = ipoSnap.issues.filter { it.status == IpoStatus.UPCOMING }
        val listedIpos = ipoSnap.issues.filter { it.status == IpoStatus.LISTED }
        if (openIpos.isEmpty()) {
            sb.appendLine("- OPEN TODAY: None genuinely open for bidding on $todayDisplay.")
        } else {
            openIpos.forEach {
                sb.appendLine("- OPEN TODAY: ${it.companyName} (${it.boardType}) | Dates ${it.openDate}–${it.closeDate} | Band ${it.priceBandInr} | GMP ${it.gmpRupeesText} | Total Sub ${it.totalSub} | Verdict ${it.quickVerdict}")
            }
        }
        upcomingIpos.take(4).forEach {
            sb.appendLine("- CONFIRMED UPCOMING: ${it.companyName} (${it.boardType}) | Opens ${it.openDate} | Band ${it.priceBandInr} | GMP ${it.gmpRupeesText}")
        }
        listedIpos.take(3).forEach {
            sb.appendLine("- RECENTLY LISTED: ${it.companyName} | Band ${it.priceBandInr} | GMP/Debut ${it.gmpRupeesText}")
        }
        sb.appendLine()

        sb.appendLine("3. BITCOIN & GLOBAL MACRO (LAST 72 HOURS):")
        val btc = globalSnap.bitcoin
        sb.appendLine(String.format(Locale.US, "- Bitcoin Live: $%,.0f / ₹%,.0f (%+.2f%% 24h) | 24h Range $%,.0f–$%,.0f | Sentiment: %s", btc.priceUsd, btc.priceInr, btc.change24hPercent, btc.low24hUsd, btc.high24hUsd, btc.sentimentLabel))
        globalSnap.macroNews.take(4).forEach { m ->
            sb.appendLine("- Macro (${m.publishedAt}, ${m.source}): ${m.headline} -> India Impact: ${m.indiaEquityImpact} [${m.url}]")
        }
        btc.newsItems.take(2).forEach { b ->
            sb.appendLine("- BTC (${b.publishedAt}, ${b.source}): ${b.headline} [${b.url}]")
        }
        sb.appendLine()

        sb.appendLine("4. FII / DII CASH FLOWS IN INDIA (LAST 72 HOURS):")
        fiiSnap.periods.firstOrNull()?.let { p ->
            if (p.hasPublishedNumbers) {
                sb.appendLine(String.format(Locale.US, "- %s: FII %+,.0f Cr | DII %+,.0f Cr | %s", p.periodLabel, p.fiiNetCrores, p.diiNetCrores, p.summaryNote))
            } else {
                sb.appendLine("- Provisional daily ₹ Cr totals pending. Latest 72h headlines:")
            }
        }
        fiiSnap.headlines.take(3).forEach { h ->
            sb.appendLine("- FII News (${h.publishedAt}, ${h.source}): ${h.title} [${h.url}]")
        }
        sb.appendLine()

        sb.appendLine("5. TOP FALLING STOCKS & INTERNATIONAL CATALYSTS:")
        fallingSnap.reports.take(5).forEach { r ->
            sb.appendLine(String.format(Locale.US, "- %s (%s): %.2f %s (%+.2f%%) [%s] -> %s | Intl: %s", r.companyName, r.ticker, r.price, r.currency, r.changePercent, r.catalystBadge, r.rootCauseBreakdown, r.internationalCatalystHighlight))
        }

        sb.toString()
    }

    fun streamCopilotResponse(
        history: List<OpenRouterChatMessage>,
        systemContext: String,
        model: FreeLlmModel
    ): Flow<String> {
        val todayDisplay = LiveDataFetcher.todayIstDisplay()
        val todayIso = LiveDataFetcher.todayIstIso()
        val fullMessages = buildList {
            add(
                OpenRouterChatMessage(
                    role = "system",
                    content = """
                        TODAY'S LIVE DATE IS: $todayDisplay ($todayIso IST).
                        You are ProfitEarn Copilot, a clear, friendly institutional Indian IPO and Global Market research analyst powered exclusively by $0 free OpenRouter models.
                        Grounding & Presentation Rules:
                        1. Ground every number, IPO date, GMP estimate, FII flow, Bitcoin price, and stock sell-off catalyst strictly in the LIVE CONTEXT provided below.
                        2. Never cite stale months-old news or claim closed IPOs are open today ($todayDisplay). If no IPO is open today, state that clearly and highlight confirmed upcoming IPOs.
                        3. Write in clean, polished, human-readable English organized into short numbered sections (for example: "1. Today's Open IPOs", "2. Global Market & Bitcoin Pulse"). Under each section, use concise bullet points starting with "- " and put key numbers or labels in bold (**like this**).
                        4. STRICT FORMATTING BAN: NEVER output markdown tables (no "|---|---|" pipes), NEVER output horizontal divider lines ("---", "===", "***"), NEVER use hashtag headings ("###"), and NEVER clutter sentences with raw slash chains like "Apply / Avoid / Neutral" — write naturally instead.
                        5. Include source names and dates cleanly in parentheses when citing news, and never claim to be a SEBI-registered advisor.

                        LIVE APP CONTEXT:
                        $systemContext
                    """.trimIndent()
                )
            )
            addAll(history)
        }
        return openRouterClient.streamChat(fullMessages, model)
    }

    suspend fun buildFreshStockDropContext(query: String): String {
        val resolved = liveDataFetcher.searchYahooTicker(query)
        val symbol = resolved?.first ?: query.trim().uppercase()
        val name = resolved?.second ?: query.trim()
        val quote = liveDataFetcher.fetchYahooQuote(symbol, name, "Market")
        val news = liveDataFetcher.fetchGoogleNewsRss(
            query = "$name OR $symbol stock share price news",
            maxItems = 6,
            maxAgeHours = STRICT_NEWS_AGE_HOURS
        )
        val qText = quote?.let {
            String.format(
                Locale.US,
                "Live Quote (%s): %s (%s) = %.2f %s (%+.2f%%), Volume Ratio: %.1fx",
                LiveDataFetcher.todayIstDisplay(), it.displayName, it.symbol, it.price, it.currency, it.changePercent, it.volumeSpikeRatio
            )
        } ?: "Live quote not found for $query."
        val nText = if (news.isEmpty()) {
            "No breaking news published within the last 72 hours."
        } else {
            news.joinToString("\n") { "- (${it.publishedAt}) ${it.title} (${it.source}) ${it.url}" }
        }
        return "$qText\nLive 72h News:\n$nText"
    }

    suspend fun buildIpoCompareContext(ipoOne: String, ipoTwo: String): String = coroutineScope {
        val todayDisplay = LiveDataFetcher.todayIstDisplay()
        val n1 = async { liveDataFetcher.fetchGoogleNewsRss("\"$ipoOne\" IPO GMP price band subscription valuation", 5, 336L) }
        val n2 = async { liveDataFetcher.fetchGoogleNewsRss("\"$ipoTwo\" IPO GMP price band subscription valuation", 5, 336L) }
        val s1 = n1.await().joinToString("\n") { "- (${it.publishedAt}) ${it.title} (${it.source}): ${it.snippet} [${it.url}]" }
        val s2 = n2.await().joinToString("\n") { "- (${it.publishedAt}) ${it.title} (${it.source}): ${it.snippet} [${it.url}]" }
        "Comparison Date: $todayDisplay\nIPO 1 ($ipoOne) Recent Feeds:\n$s1\n\nIPO 2 ($ipoTwo) Recent Feeds:\n$s2"
    }
}
