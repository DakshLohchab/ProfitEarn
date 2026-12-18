package com.example.data.network

import android.util.Log
import com.example.data.model.DividendStockItem
import com.example.data.model.DividendTrackerSnapshot
import com.example.data.model.NewsCitation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private data class RawDividendEvent(
    val symbol: String,
    val companyName: String,
    val dividendType: String,
    val dividendAmountInr: Double,
    val exDateIso: String,
    val exDateDisplay: String,
    val recordDateDisplay: String,
    val purposeRaw: String,
    val sourceName: String,
    val sourceUrl: String
)

private data class YahooDividendQuoteMetrics(
    val currentPriceInr: Double,
    val changePercent: Double,
    val trailing12mDividendInr: Double
)

/**
 * Fetches live upcoming Indian stock dividends (ex-dividend dates, payout ₹/share, record dates)
 * from public Indian market sources and enriches each stock with live NSE share prices and
 * trailing 12-month dividend yield from Yahoo Finance:
 * 1) Official NSE India Corporate Actions JSON API (`corporates-corporateActions`) with CookieJar
 * 2) Moneycontrol Upcoming Dividends table
 * 3) Groww / Trendlyne public dividend calendar pages
 * 4) Yahoo Finance `.NS` live LTP + 1-year dividend events for expected dividend yield (%)
 * 5) Google News RSS (last 72h) for live Indian dividend announcements
 */
class DividendLiveFetcher(
    private val liveDataFetcher: LiveDataFetcher,
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    companion object {
        private const val TAG = "DividendLiveFetcher"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        const val NSE_CORP_ACTIONS_PAGE = "https://www.nseindia.com/companies-listing/corporate-filings-actions"
        const val NSE_CORP_ACTIONS_API = "https://www.nseindia.com/api/corporates-corporateActions"
        const val MONEYCONTROL_DIVIDENDS_URL = "https://www.moneycontrol.com/stocks/marketinfo/dividends_declared/index.php"
        const val GROWW_DIVIDENDS_URL = "https://groww.in/markets/corporate-actions/dividends"
        const val TICKERTAPE_DIVIDENDS_URL = "https://www.tickertape.in/market-movers/dividends"

        private val IST_TZ: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
        private const val MAX_ENRICHED_STOCKS = 24
    }

    private class InMemoryCookieJar : CookieJar {
        private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            val existing = store.getOrPut(host) { mutableListOf() }
            synchronized(existing) {
                for (c in cookies) {
                    existing.removeAll { it.name == c.name }
                    existing.add(c)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val result = mutableListOf<Cookie>()
            store.forEach { (host, list) ->
                if (url.host == host || url.host.endsWith(".$host")) {
                    synchronized(list) {
                        result.addAll(list.filter { it.expiresAt >= now })
                    }
                }
            }
            return result
        }
    }

    suspend fun fetchLiveDividendTracker(): DividendTrackerSnapshot = coroutineScope {
        val nowMs = System.currentTimeMillis()
        val todayIso = LiveDataFetcher.todayIstIso(nowMs)
        val todayDisplay = LiveDataFetcher.todayIstDisplay(nowMs)
        val todayEpochDay = LiveDataFetcher.isoDateToEpochDay(todayIso) ?: 0L
        val refYear = LiveDataFetcher.currentIstYear(nowMs)

        // Fetch upcoming dividend calendars and live 72h dividend news in parallel
        val nseDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(10_000L) { fetchNseUpcomingDividends(nowMs, refYear) }.orEmpty()
        }
        val mcDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) { fetchMoneycontrolDividends(refYear) }.orEmpty()
        }
        val growwDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) { fetchGrowwOrNextDataDividends(GROWW_DIVIDENDS_URL, "Groww Dividends", refYear) }.orEmpty()
        }
        val newsDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(8_000L) {
                liveDataFetcher.fetchGoogleNewsRss(
                    query = "\"ex-dividend\" OR \"interim dividend\" OR \"final dividend\" NSE BSE India stock",
                    maxItems = 10,
                    maxAgeHours = 72
                )
            }.orEmpty()
        }

        val nseEvents = nseDeferred.await()
        val mcEvents = mcDeferred.await()
        val growwEvents = growwDeferred.await()
        val newsHeadlines = newsDeferred.await()

        val sourcesUsed = mutableListOf<NewsCitation>()
        if (nseEvents.isNotEmpty()) {
            sourcesUsed += NewsCitation(
                title = "NSE India Corporate Actions (Dividends)",
                source = "NSE India",
                url = NSE_CORP_ACTIONS_PAGE
            )
        }
        if (mcEvents.isNotEmpty()) {
            sourcesUsed += NewsCitation(
                title = "Moneycontrol Upcoming Dividends",
                source = "Moneycontrol",
                url = MONEYCONTROL_DIVIDENDS_URL
            )
        }
        if (growwEvents.isNotEmpty()) {
            sourcesUsed += NewsCitation(
                title = "Groww Corporate Actions (Dividends)",
                source = "Groww",
                url = GROWW_DIVIDENDS_URL
            )
        }

        // Combine & deduplicate by (symbol + exDateIso) keeping NSE official entries first
        val combined = mutableListOf<RawDividendEvent>()
        combined.addAll(nseEvents)
        combined.addAll(mcEvents)
        combined.addAll(growwEvents)

        val dedupedByKey = LinkedHashMap<String, RawDividendEvent>()
        for (ev in combined) {
            val epoch = LiveDataFetcher.isoDateToEpochDay(ev.exDateIso) ?: continue
            val daysUntil = (epoch - todayEpochDay).toInt()
            // Keep today and future ex-dividend dates (up to 120 days ahead)
            if (daysUntil < 0 || daysUntil > 120) continue
            val normKey = "${normalizeSymbolKey(ev.symbol, ev.companyName)}|${ev.exDateIso}"
            val existing = dedupedByKey[normKey]
            if (existing == null) {
                dedupedByKey[normKey] = ev
            } else {
                // Merge missing fields (e.g., better symbol or dividend amount)
                val mergedSymbol = if (existing.symbol.isNotBlank()) existing.symbol else ev.symbol
                val mergedAmount = if (existing.dividendAmountInr > 0.0) existing.dividendAmountInr else ev.dividendAmountInr
                val mergedRec = if (existing.recordDateDisplay != "TBA") existing.recordDateDisplay else ev.recordDateDisplay
                dedupedByKey[normKey] = existing.copy(
                    symbol = mergedSymbol,
                    dividendAmountInr = mergedAmount,
                    recordDateDisplay = mergedRec
                )
            }
        }

        // Sort soonest ex-date first, then highest ₹ dividend, and cap for fast Yahoo quote enrichment
        val upcomingSorted = dedupedByKey.values
            .sortedWith(compareBy<RawDividendEvent> { it.exDateIso }.thenByDescending { it.dividendAmountInr })
            .take(MAX_ENRICHED_STOCKS)

        // Enrich each upcoming dividend stock with live NSE LTP + 12M dividend history via Yahoo Finance
        val yahooSemaphore = Semaphore(4)
        val enrichedItems = upcomingSorted.map { ev ->
            async(Dispatchers.IO) {
                val epoch = LiveDataFetcher.isoDateToEpochDay(ev.exDateIso) ?: todayEpochDay
                val daysUntil = (epoch - todayEpochDay).toInt().coerceAtLeast(0)

                val (resolvedSymbol, yahooMetrics) = yahooSemaphore.withPermit {
                    val sym = resolveNseTicker(ev.symbol, ev.companyName)
                    val metrics = if (sym.isNotBlank()) {
                        withTimeoutOrNull(6_000L) { fetchYahooDividendMetrics(sym) }
                    } else null
                    sym to metrics
                }

                val ltp = yahooMetrics?.currentPriceInr ?: 0.0
                val changePct = yahooMetrics?.changePercent ?: 0.0
                val ttmDiv = yahooMetrics?.trailing12mDividendInr ?: 0.0

                val payoutYield = if (ltp > 0.0 && ev.dividendAmountInr > 0.0) {
                    (ev.dividendAmountInr / ltp) * 100.0
                } else 0.0

                val effectiveAnnualDiv = maxOf(ttmDiv, ev.dividendAmountInr)
                val expectedAnnualYield = if (ltp > 0.0 && effectiveAnnualDiv > 0.0) {
                    (effectiveAnnualDiv / ltp) * 100.0
                } else 0.0

                DividendStockItem(
                    id = "${resolvedSymbol.ifBlank { ev.companyName }}_${ev.exDateIso}"
                        .lowercase(Locale.US)
                        .replace(Regex("[^a-z0-9]+"), "_"),
                    symbol = resolvedSymbol.ifBlank { ev.symbol.ifBlank { "NSE" } },
                    companyName = ev.companyName.ifBlank { resolvedSymbol },
                    dividendType = ev.dividendType,
                    dividendAmountInr = ev.dividendAmountInr,
                    exDateDisplay = ev.exDateDisplay,
                    exDateIso = ev.exDateIso,
                    recordDateDisplay = ev.recordDateDisplay,
                    daysUntilExDate = daysUntil,
                    currentPriceInr = ltp,
                    priceChangePercent = changePct,
                    payoutYieldPercent = payoutYield,
                    expectedAnnualYieldPercent = expectedAnnualYield,
                    trailing12mDividendInr = ttmDiv,
                    purposeRaw = ev.purposeRaw,
                    sourceName = ev.sourceName,
                    sourceUrl = ev.sourceUrl
                )
            }
        }.awaitAll()

        if (enrichedItems.any { it.currentPriceInr > 0.0 }) {
            sourcesUsed += NewsCitation(
                title = "Yahoo Finance NSE Live Quotes & Dividend Yield",
                source = "Yahoo Finance",
                url = "https://finance.yahoo.com"
            )
        }

        DividendTrackerSnapshot(
            items = enrichedItems,
            newsHeadlines = newsHeadlines,
            sourcesUsed = sourcesUsed.distinctBy { it.source },
            todayIstDisplay = todayDisplay,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    private suspend fun fetchNseUpcomingDividends(nowMs: Long, refYear: Int): List<RawDividendEvent> =
        withContext(Dispatchers.IO) {
            try {
                val nseClient = baseClient.newBuilder()
                    .cookieJar(InMemoryCookieJar())
                    .build()

                // Step 1: Warm up NSE session cookies
                val warmupReq = Request.Builder()
                    .url(NSE_CORP_ACTIONS_PAGE)
                    .header("User-Agent", DESKTOP_UA)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                nseClient.newCall(warmupReq).execute().use { /* collect cookies */ }

                // Step 2: Query upcoming 60-day corporate actions in DD-MM-YYYY format
                val ddmmyyyy = SimpleDateFormat("dd-MM-yyyy", Locale.US).apply { timeZone = IST_TZ }
                val fromCal = Calendar.getInstance(IST_TZ).apply { timeInMillis = nowMs }
                val toCal = Calendar.getInstance(IST_TZ).apply {
                    timeInMillis = nowMs
                    add(Calendar.DAY_OF_YEAR, 60)
                }
                val fromStr = ddmmyyyy.format(fromCal.time)
                val toStr = ddmmyyyy.format(toCal.time)

                val apiUrl = "$NSE_CORP_ACTIONS_API?index=equities&from_date=$fromStr&to_date=$toStr"
                val apiReq = Request.Builder()
                    .url(apiUrl)
                    .header("User-Agent", DESKTOP_UA)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Referer", NSE_CORP_ACTIONS_PAGE)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build()

                nseClient.newCall(apiReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "NSE Corporate Actions API returned HTTP ${resp.code}")
                        return@withContext emptyList()
                    }
                    val body = resp.body?.string().orEmpty().trim()
                    if (!body.startsWith("[")) return@withContext emptyList()
                    val arr = JSONArray(body)
                    val out = mutableListOf<RawDividendEvent>()

                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val subject = obj.optString("subject", "").trim()
                        if (!subject.contains("dividend", ignoreCase = true)) continue

                        val symbol = obj.optString("symbol", "").trim().uppercase(Locale.US)
                        val comp = obj.optString("comp", "").trim().ifBlank { symbol }
                        val rawExDate = obj.optString("exDate", "").trim()
                        val rawRecDate = obj.optString("recDate", "").trim()
                        val faceVal = obj.optString("faceVal", "").toDoubleOrNull() ?: 0.0

                        val exIso = LiveDataFetcher.parseFlexibleIndianDateToIso(rawExDate, refYear) ?: continue
                        val exDisplay = formatIsoToDisplay(exIso)
                        val recIso = LiveDataFetcher.parseFlexibleIndianDateToIso(rawRecDate, refYear)
                        val recDisplay = if (recIso != null) formatIsoToDisplay(recIso) else "TBA"

                        val amount = extractDividendRupees(subject, faceVal)
                        val divType = extractDividendType(subject)

                        out += RawDividendEvent(
                            symbol = symbol,
                            companyName = comp,
                            dividendType = divType,
                            dividendAmountInr = amount,
                            exDateIso = exIso,
                            exDateDisplay = exDisplay,
                            recordDateDisplay = recDisplay,
                            purposeRaw = subject,
                            sourceName = "NSE India",
                            sourceUrl = NSE_CORP_ACTIONS_PAGE
                        )
                    }
                    Log.i(TAG, "NSE Corporate Actions returned ${out.size} upcoming dividend events")
                    out
                }
            } catch (e: Exception) {
                Log.w(TAG, "NSE Corporate Actions fetch failed: ${e.message}")
                emptyList()
            }
        }

    private suspend fun fetchMoneycontrolDividends(refYear: Int): List<RawDividendEvent> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(MONEYCONTROL_DIVIDENDS_URL)
                    .header("User-Agent", DESKTOP_UA)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-IN,en;q=0.9")
                    .build()

                baseClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList()
                    val html = resp.body?.string().orEmpty()
                    if (html.isBlank()) return@withContext emptyList()
                    parseHtmlDividendTables(html, "Moneycontrol", MONEYCONTROL_DIVIDENDS_URL, refYear)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Moneycontrol dividends fetch failed: ${e.message}")
                emptyList()
            }
        }

    private suspend fun fetchGrowwOrNextDataDividends(
        url: String,
        sourceName: String,
        refYear: Int
    ): List<RawDividendEvent> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-IN,en;q=0.9")
                .build()

            baseClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return@withContext emptyList()

                val results = mutableListOf<RawDividendEvent>()

                // Try Next.js __NEXT_DATA__ JSON payload first
                val nextMatch = Regex(
                    """<script[^>]*id="__NEXT_DATA__"[^>]*>(.*?)</script>""",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                ).find(html)
                if (nextMatch != null) {
                    runCatching {
                        val root = JSONObject(nextMatch.groupValues[1])
                        collectDividendObjectsFromJson(root, sourceName, url, refYear, results)
                    }
                }

                if (results.isEmpty()) {
                    results.addAll(parseHtmlDividendTables(html, sourceName, url, refYear))
                }
                results
            }
        } catch (e: Exception) {
            Log.w(TAG, "$sourceName fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun collectDividendObjectsFromJson(
        node: Any?,
        sourceName: String,
        sourceUrl: String,
        refYear: Int,
        out: MutableList<RawDividendEvent>
    ) {
        when (node) {
            is JSONObject -> {
                val exDateRaw = node.optString("exDate", "")
                    .ifBlank { node.optString("ex_date", "") }
                    .ifBlank { node.optString("exDividendDate", "") }
                val compName = node.optString("companyName", "")
                    .ifBlank { node.optString("company_name", "") }
                    .ifBlank { node.optString("name", "") }
                    .ifBlank { node.optString("comp", "") }
                val sym = node.optString("nseScriptCode", "")
                    .ifBlank { node.optString("symbol", "") }
                    .ifBlank { node.optString("ticker", "") }
                    .trim()
                    .uppercase(Locale.US)

                if (exDateRaw.isNotBlank() && (compName.isNotBlank() || sym.isNotBlank())) {
                    val exIso = LiveDataFetcher.parseFlexibleIndianDateToIso(exDateRaw, refYear)
                    if (exIso != null) {
                        val rawAmt = listOf("dividendAmount", "dividend_amount", "amount", "dividendPerShare", "divAmount")
                            .firstNotNullOfOrNull { k ->
                                node.optDouble(k, Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                            } ?: 0.0
                        val purpose = node.optString("remarks", "")
                            .ifBlank { node.optString("subject", "") }
                            .ifBlank { node.optString("dividendType", "Dividend") }
                        val recRaw = node.optString("recordDate", "").ifBlank { node.optString("record_date", "") }
                        val recIso = LiveDataFetcher.parseFlexibleIndianDateToIso(recRaw, refYear)

                        val finalAmt = if (rawAmt > 0.0) rawAmt else extractDividendRupees(purpose, 0.0)
                        if (finalAmt > 0.0 || purpose.contains("dividend", ignoreCase = true)) {
                            out += RawDividendEvent(
                                symbol = sym,
                                companyName = compName.ifBlank { sym },
                                dividendType = extractDividendType(purpose),
                                dividendAmountInr = finalAmt,
                                exDateIso = exIso,
                                exDateDisplay = formatIsoToDisplay(exIso),
                                recordDateDisplay = if (recIso != null) formatIsoToDisplay(recIso) else "TBA",
                                purposeRaw = purpose,
                                sourceName = sourceName,
                                sourceUrl = sourceUrl
                            )
                        }
                    }
                }

                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    collectDividendObjectsFromJson(node.opt(k), sourceName, sourceUrl, refYear, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectDividendObjectsFromJson(node.opt(i), sourceName, sourceUrl, refYear, out)
                }
            }
        }
    }

    private fun parseHtmlDividendTables(
        html: String,
        sourceName: String,
        sourceUrl: String,
        refYear: Int
    ): List<RawDividendEvent> {
        val out = mutableListOf<RawDividendEvent>()
        val tableRegex = Regex("<table[^>]*>(.*?)</table>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val rowRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val cellRegex = Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        val tableBlocks = tableRegex.findAll(html).map { it.groupValues[1] }.toList().ifEmpty { listOf(html) }

        for (tableHtml in tableBlocks) {
            var amountColIdx = -1
            var pctColIdx = -1

            for (rowMatch in rowRegex.findAll(tableHtml)) {
                val rawRowHtml = rowMatch.groupValues[1]
                val rawCells = cellRegex.findAll(rawRowHtml)
                    .map { stripHtml(it.groupValues[1]) }
                    .toList()
                val cells = rawCells.filter { it.isNotBlank() }
                if (cells.size < 4) continue

                val headerCheck = rawCells.joinToString(" ").lowercase(Locale.US)
                val isHeaderRow = rawRowHtml.contains("<th", ignoreCase = true) ||
                    (headerCheck.contains("company") &&
                        (headerCheck.contains("ex-date") ||
                            headerCheck.contains("ex-dividend") ||
                            headerCheck.contains("dividend") ||
                            headerCheck.contains("amount") ||
                            headerCheck.contains("%")))

                if (isHeaderRow) {
                    amountColIdx = -1
                    pctColIdx = -1
                    rawCells.forEachIndexed { idx, hRaw ->
                        val h = hRaw.lowercase(Locale.US)
                        when {
                            h.contains("%") || h.contains("percent") -> pctColIdx = idx
                            h.contains("amount") ||
                                h.contains("₹") ||
                                h.contains("rs") ||
                                h.contains("inr") ||
                                h.contains("dividend/share") ||
                                h.contains("per share") -> amountColIdx = idx
                        }
                    }
                    continue
                }

                val company = cells[0].trim()
                if (company.length < 2 || company.all { it.isDigit() }) continue

                // Find first valid date cell that looks like an ex-dividend date (usually later columns in Moneycontrol)
                val parsedDates = cells.mapIndexedNotNull { idx, c ->
                    val iso = LiveDataFetcher.parseFlexibleIndianDateToIso(c, refYear)
                    if (iso != null) idx to iso else null
                }
                if (parsedDates.isEmpty()) continue
                // Ex-Date is typically the last or second-to-last date column after announcement date
                val exDateIso = parsedDates.last().second

                val typeCell = cells.firstOrNull {
                    it.contains("interim", true) || it.contains("final", true) || it.contains("special", true)
                } ?: "Dividend"

                // Parse ₹ dividend amount only from explicit amount/₹ columns or currency-prefixed cells (never from Dividend (%))
                var amountInr = 0.0
                if (amountColIdx in rawCells.indices) {
                    val amtCell = rawCells[amountColIdx]
                    if (amtCell.isNotBlank() && !amtCell.contains("%")) {
                        val explicit = extractDividendRupees(amtCell, 0.0)
                        val directNum = if (explicit <= 0.0) {
                            amtCell.replace(",", "").trim().toDoubleOrNull()
                        } else null
                        val candidate = if (explicit > 0.0) explicit else (directNum ?: 0.0)
                        if (candidate > 0.0 && candidate < 5000.0) {
                            amountInr = candidate
                        }
                    }
                }
                if (amountInr <= 0.0) {
                    for (idx in 1 until rawCells.size) {
                        if (idx == pctColIdx) continue
                        val c = rawCells[idx]
                        if (c.isBlank() || c.contains("%")) continue
                        val amt = extractDividendRupees(c, 0.0)
                        if (amt > 0.0 && amt < 5000.0) {
                            amountInr = amt
                            break
                        }
                    }
                }

                out += RawDividendEvent(
                    symbol = "",
                    companyName = company,
                    dividendType = extractDividendType(typeCell),
                    dividendAmountInr = amountInr,
                    exDateIso = exDateIso,
                    exDateDisplay = formatIsoToDisplay(exDateIso),
                    recordDateDisplay = "TBA",
                    purposeRaw = "$typeCell Dividend",
                    sourceName = sourceName,
                    sourceUrl = sourceUrl
                )
            }
        }
        return out
    }

    private suspend fun resolveNseTicker(rawSymbol: String, companyName: String): String {
        val cleaned = rawSymbol.trim().uppercase(Locale.US)
        if (cleaned.isNotBlank() && Regex("^[A-Z0-9&-]{2,20}$").matches(cleaned)) {
            return cleaned
        }
        val searched = liveDataFetcher.searchYahooTicker(companyName) ?: return ""
        return searched.first
            .removeSuffix(".NS")
            .removeSuffix(".BO")
            .uppercase(Locale.US)
    }

    /**
     * Fetches live NSE share price + 1-year historical dividend events from Yahoo Finance v8 chart API
     * in a single lightweight HTTP call (`range=1y&interval=1d&events=div`).
     */
    private suspend fun fetchYahooDividendMetrics(nseSymbol: String): YahooDividendQuoteMetrics? =
        withContext(Dispatchers.IO) {
            try {
                val yahooSymbol = if (nseSymbol.endsWith(".NS", true) || nseSymbol.endsWith(".BO", true)) {
                    nseSymbol
                } else {
                    "$nseSymbol.NS"
                }
                val url = "https://query1.finance.yahoo.com/v8/finance/chart/$yahooSymbol?range=1y&interval=1d&events=div"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", DESKTOP_UA)
                    .header("Accept", "application/json")
                    .build()

                baseClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string() ?: return@withContext null
                    val result = JSONObject(body)
                        .optJSONObject("chart")
                        ?.optJSONArray("result")
                        ?.optJSONObject(0) ?: return@withContext null

                    val meta = result.optJSONObject("meta") ?: return@withContext null
                    val price = meta.optDouble("regularMarketPrice", Double.NaN)
                    if (price.isNaN() || price <= 0.0) return@withContext null

                    val prevClose = meta.optDouble("chartPreviousClose", price)
                        .let { if (it.isNaN() || it <= 0.0) price else it }
                    // Use last 2 closes for accurate 1-day % change when available
                    val closes = result.optJSONObject("indicators")
                        ?.optJSONArray("quote")
                        ?.optJSONObject(0)
                        ?.optJSONArray("close")
                    var dayPrev = prevClose
                    if (closes != null && closes.length() >= 2) {
                        for (idx in closes.length() - 2 downTo 0) {
                            val v = closes.optDouble(idx, Double.NaN)
                            if (!v.isNaN() && v > 0.0) {
                                dayPrev = v
                                break
                            }
                        }
                    }
                    val changePct = if (dayPrev > 0.0) ((price - dayPrev) / dayPrev) * 100.0 else 0.0

                    // Sum dividends paid in the trailing 12 months
                    var trailingDivSum = 0.0
                    val divObj = result.optJSONObject("events")?.optJSONObject("dividends")
                    if (divObj != null) {
                        val keys = divObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val amt = divObj.optJSONObject(k)?.optDouble("amount", 0.0) ?: 0.0
                            if (!amt.isNaN() && amt > 0.0) {
                                trailingDivSum += amt
                            }
                        }
                    }

                    YahooDividendQuoteMetrics(
                        currentPriceInr = price,
                        changePercent = changePct,
                        trailing12mDividendInr = trailingDivSum
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Yahoo dividend metrics failed for $nseSymbol: ${e.message}")
                null
            }
        }

    private fun extractDividendRupees(text: String, faceValue: Double): Double {
        // Explicit "Rs 12.50" / "Rs.12.50" / "₹12.50" / "INR 12.50"
        val rsRegex = Regex("""(?:Rs\.?|₹|INR)\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
        val matches = rsRegex.findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        if (matches.isNotEmpty()) {
            // If subject mentions multiple dividends (e.g. Interim + Special), sum them!
            return matches.sum()
        }
        // Fallback: percentage of face value (e.g., "Dividend - 150%" with faceVal = 10 -> ₹15)
        if (faceValue > 0.0) {
            val pctMatch = Regex("""([0-9]+(?:\.[0-9]+)?)\s*%""").find(text)
            val pct = pctMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (pct != null && pct > 0.0) {
                return (faceValue * pct) / 100.0
            }
        }
        return 0.0
    }

    private fun extractDividendType(text: String): String {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("special") -> "Special"
            lower.contains("interim") -> "Interim"
            lower.contains("final") -> "Final"
            else -> "Dividend"
        }
    }

    private fun normalizeSymbolKey(symbol: String, companyName: String): String {
        val base = symbol.ifBlank { companyName }
        return base.lowercase(Locale.US)
            .replace(Regex("""\b(limited|ltd|india|industries|enterprises|corporation|corp)\b"""), "")
            .replace(Regex("[^a-z0-9]"), "")
    }

    private fun formatIsoToDisplay(isoDate: String): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_TZ }
            val outFmt = SimpleDateFormat("dd MMM yyyy", Locale.US).apply { timeZone = IST_TZ }
            val d = inFmt.parse(isoDate) ?: return isoDate
            outFmt.format(d)
        } catch (_: Exception) {
            isoDate
        }
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&nbsp;", " ")
            .replace("&#8377;", "₹")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
