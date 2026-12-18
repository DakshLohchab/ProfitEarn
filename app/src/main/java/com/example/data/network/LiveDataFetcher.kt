package com.example.data.network

import android.util.Log
import android.util.Xml
import com.example.data.calculator.IpoPricingMath
import com.example.data.model.BitcoinMetrics
import com.example.data.model.BitcoinNewsItem
import com.example.data.model.NewsCitation
import com.example.data.model.TickerQuote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class InvestorGainIpoRecord(
    val id: String,
    val companyName: String,
    val boardType: String, // "Mainboard" or "SME"
    val rawStatus: String, // "OPEN", "UPCOMING", "LISTED", "CLOSED", "DRHP"
    val openDateDisplay: String,
    val closeDateDisplay: String,
    val listingDateDisplay: String,
    val openDateIso: String,
    val closeDateIso: String,
    val listingDateIso: String,
    val priceBandText: String,
    val upperPriceInr: Double,
    val lotSize: Int,
    val minRetailInr: String,
    val issueSizeText: String,
    val gmpText: String,
    val gmpPercent: Double,
    val estListingText: String,
    val subTotalText: String,
    val qibSub: String = "TBA",
    val niiSub: String = "TBA",
    val retailSub: String = "TBA",
    val fireRating: String = "",
    val detailUrl: String = "",
    val gmpUrl: String = "",
    val sourceName: String = "InvestorGain",
    val sourceUrl: String = "https://www.investorgain.com/report/live-ipo-gmp/331/",
    val lowerPriceInr: Double = 0.0,
    val gmpInr: Double? = null,
    val estListingInr: Double? = null
)

data class InvestorGainDetailSnapshot(
    val ipoName: String,
    val detailUrl: String,
    val priceBand: String = "",
    val lowerPriceInr: Double = 0.0,
    val upperPriceInr: Double = 0.0,
    val lotSize: Int = 0,
    val issueSize: String = "",
    val freshVsOfs: String = "",
    val qibSub: String = "",
    val niiSub: String = "",
    val retailSub: String = "",
    val totalSub: String = "",
    val gmpInr: Double? = null,
    val yearlyFinancials: List<com.example.data.model.IpoFinancialPeriod> = emptyList(),
    val quarterlyFinancials: List<com.example.data.model.IpoFinancialPeriod> = emptyList(),
    val peerComparisons: List<com.example.data.model.IpoPeerMetricRow> = emptyList(),
    val subscriptionHistory: List<com.example.data.model.IpoSubscriptionDayPoint> = emptyList(),
    val gmpDailyTrend: List<com.example.data.model.IpoGmpTrendPoint> = emptyList(),
    val ipoPeRatio: Double? = null,
    val ipoRoePercent: Double? = null,
    val ipoDebtToEquity: Double? = null,
    val rawFinancialSummary: String = "",
    val rawKeyFacts: String = ""
)

class LiveDataFetcher(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    companion object {
        private const val TAG = "LiveDataFetcher"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        const val INVESTORGAIN_GMP_PAGE = "https://www.investorgain.com/report/live-ipo-gmp/331/"
        const val INVESTORGAIN_SUB_PAGE = "https://www.investorgain.com/report/ipo-subscription-live/333/"

        private val IST_TZ: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

        fun todayIstIso(nowMs: Long = System.currentTimeMillis()): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_TZ }
            return sdf.format(Date(nowMs))
        }

        fun todayIstDisplay(nowMs: Long = System.currentTimeMillis()): String {
            val sdf = SimpleDateFormat("dd MMM yyyy", Locale.US).apply { timeZone = IST_TZ }
            return sdf.format(Date(nowMs))
        }

        fun currentIstYear(nowMs: Long = System.currentTimeMillis()): Int {
            val cal = Calendar.getInstance(IST_TZ).apply { timeInMillis = nowMs }
            return cal.get(Calendar.YEAR)
        }

        fun currentIstMonth(nowMs: Long = System.currentTimeMillis()): Int {
            val cal = Calendar.getInstance(IST_TZ).apply { timeInMillis = nowMs }
            return cal.get(Calendar.MONTH) + 1
        }

        /**
         * Returns Indian financial year string used by InvestorGain API, e.g. "2026-27" or "2025-26".
         */
        fun currentIndianFinancialYear(nowMs: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance(IST_TZ).apply { timeInMillis = nowMs }
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val startYear = if (month >= 4) year else year - 1
            val endYearShort = (startYear + 1) % 100
            return String.format(Locale.US, "%d-%02d", startYear, endYearShort)
        }

        fun dateDaysAgoIso(daysAgo: Int, nowMs: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance(IST_TZ).apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_TZ }
            return sdf.format(cal.time)
        }

        fun isoDateToEpochDay(isoDate: String): Long? {
            val trimmed = isoDate.trim()
            if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) return null
            return try {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = IST_TZ
                    isLenient = false
                }
                val parsed = sdf.parse(trimmed) ?: return null
                val offsetMs = IST_TZ.getOffset(parsed.time)
                (parsed.time + offsetMs) / (24L * 3600_000L)
            } catch (_: Exception) {
                null
            }
        }

        fun parseFlexibleIndianDateToIso(
            raw: String,
            referenceYear: Int = currentIstYear(),
            rawStatusHint: String = ""
        ): String? {
            val cleaned = raw.trim()
                .replace(Regex("(\\d)(st|nd|rd|th)\\b", RegexOption.IGNORE_CASE), "$1")
                .replace(",", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isBlank() || cleaned.equals("TBA", true) || cleaned.equals("N/A", true) || cleaned == "--" || cleaned == "-") {
                return null
            }

            // Already ISO YYYY-MM-DD (or timestamp starting with YYYY-MM-DD)
            Regex("^(\\d{4}-\\d{2}-\\d{2})").find(cleaned)?.let { return it.groupValues[1] }

            // Normalize hyphens between day/month/year into spaces for uniform parsing: e.g. "08-Dec-2026" or "8-Dec"
            val spaceNorm = cleaned.replace("-", " ").replace("/", " ").replace(Regex("\\s+"), " ").trim()

            val hasFourDigitYear = Regex("""\b(19|20)\d{2}\b""").containsMatchIn(spaceNorm)
            val withYearFormats = if (hasFourDigitYear) {
                listOf(
                    "d MMM yyyy", "dd MMM yyyy", "MMM d yyyy", "MMM dd yyyy",
                    "d MMMM yyyy", "MMMM d yyyy", "dd MM yyyy", "d M yyyy"
                )
            } else {
                listOf("d MMM yy", "dd MMM yy", "MMM d yy")
            }
            for (pattern in withYearFormats) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = IST_TZ
                        isLenient = false
                    }
                    val date = sdf.parse(spaceNorm)
                    if (date != null) {
                        val cal = Calendar.getInstance(IST_TZ).apply { time = date }
                        if (cal.get(Calendar.YEAR) < 2000) continue
                        val out = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_TZ }
                        return out.format(date)
                    }
                } catch (_: Exception) {
                    // try next
                }
            }

            // Patterns without explicit year: e.g. "8-Dec", "08 Dec", "Dec 8"
            val noYearFormats = listOf("d MMM", "dd MMM", "MMM d", "MMM dd", "d MMMM", "MMMM d")
            val currentMonth = currentIstMonth()
            val statusUpper = rawStatusHint.trim().uppercase(Locale.US)
            val isPastOrListedStatus = statusUpper.contains("LISTED") || statusUpper.contains("CLOSE")
            for (pattern in noYearFormats) {
                try {
                    val sdf = SimpleDateFormat("$pattern yyyy", Locale.US).apply {
                        timeZone = IST_TZ
                        isLenient = false
                    }
                    val date = sdf.parse("$spaceNorm $referenceYear")
                    if (date != null) {
                        val cal = Calendar.getInstance(IST_TZ).apply { time = date }
                        val parsedMonth = cal.get(Calendar.MONTH) + 1
                        // Handle Dec -> Jan and Jan -> Dec year boundary cleanly
                        if (currentMonth == 12 && parsedMonth <= 2 && !isPastOrListedStatus) {
                            cal.add(Calendar.YEAR, 1)
                        } else if (currentMonth == 1 && parsedMonth >= 11) {
                            cal.add(Calendar.YEAR, -1)
                        }
                        val out = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_TZ }
                        return out.format(cal.time)
                    }
                } catch (_: Exception) {
                    // try next
                }
            }
            return null
        }

        fun parseRfc2822ToMillis(raw: String): Long? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            val patterns = listOf(
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "EEE, dd MMM yyyy HH:mm:ss Z",
                "EEE, d MMM yyyy HH:mm:ss zzz",
                "EEE, d MMM yyyy HH:mm:ss Z",
                "dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
            )
            for (p in patterns) {
                try {
                    val sdf = SimpleDateFormat(p, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("GMT")
                    }
                    val d = sdf.parse(trimmed)
                    if (d != null) return d.time
                } catch (_: Exception) {
                    // try next
                }
            }
            return null
        }

        fun formatFreshTimestamp(publishedAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
            if (publishedAtMs <= 0L) return "Live"
            val diffMs = (nowMs - publishedAtMs).coerceAtLeast(0L)
            val mins = diffMs / 60_000L
            val hours = diffMs / 3_600_000L
            val days = diffMs / 86_400_000L
            val dateTag = SimpleDateFormat("dd MMM", Locale.US).apply { timeZone = IST_TZ }.format(Date(publishedAtMs))
            return when {
                mins < 60L -> "${mins.coerceAtLeast(1)}m ago • $dateTag"
                hours < 24L -> "${hours}h ago • $dateTag"
                days == 1L -> "Yesterday • $dateTag"
                else -> "${days}d ago • $dateTag"
            }
        }

        val TICKER_BAR_SYMBOLS = listOf(
            Triple("^NSEI", "Nifty 50", "India"),
            Triple("^BSESN", "Sensex", "India"),
            Triple("^GSPC", "S&P 500", "US"),
            Triple("^IXIC", "NASDAQ", "US"),
            Triple("BTC-USD", "Bitcoin", "Crypto"),
            Triple("INR=X", "USD/INR", "FX")
        )

        val GLOBAL_WATCH_SYMBOLS = listOf(
            Triple("^GSPC", "S&P 500", "US"),
            Triple("^IXIC", "NASDAQ", "US"),
            Triple("^DJI", "Dow Jones", "US"),
            Triple("^NSEI", "Nifty 50 / GIFT Cue", "India"),
            Triple("^N225", "Nikkei 225", "Asia"),
            Triple("^HSI", "Hang Seng", "Asia"),
            Triple("^FTSE", "FTSE 100", "Europe"),
            Triple("BZ=F", "Brent Crude", "Macro"),
            Triple("INR=X", "USD/INR", "FX")
        )

        val MONITORED_INDIAN_STOCKS = listOf(
            "RELIANCE.NS" to "Reliance Industries",
            "TCS.NS" to "Tata Consultancy Services",
            "INFY.NS" to "Infosys",
            "HDFCBANK.NS" to "HDFC Bank",
            "ICICIBANK.NS" to "ICICI Bank",
            "WIPRO.NS" to "Wipro",
            "TATAMOTORS.NS" to "Tata Motors",
            "SUNPHARMA.NS" to "Sun Pharma",
            "ADANIENT.NS" to "Adani Enterprises",
            "BAJFINANCE.NS" to "Bajaj Finance",
            "ASIANPAINT.NS" to "Asian Paints",
            "DRREDDY.NS" to "Dr. Reddy's Labs"
        )

        val MONITORED_GLOBAL_STOCKS = listOf(
            "NVDA" to "NVIDIA Corp",
            "AAPL" to "Apple Inc",
            "TSLA" to "Tesla Inc",
            "MSFT" to "Microsoft Corp",
            "AMD" to "AMD Inc",
            "META" to "Meta Platforms"
        )
    }

    suspend fun fetchYahooQuote(
        symbol: String,
        displayName: String = symbol,
        region: String = "Market"
    ): TickerQuote? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(symbol, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=1d&interval=15m"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val root = JSONObject(body)
                val results = root.optJSONObject("chart")?.optJSONArray("result")
                    ?: return@withContext null
                if (results.length() == 0) return@withContext null
                val first = results.getJSONObject(0)
                val meta = first.optJSONObject("meta") ?: return@withContext null

                val price = meta.optDouble("regularMarketPrice", Double.NaN)
                if (price.isNaN() || price <= 0.0) return@withContext null

                val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
                val change = price - prevClose
                val changePct = if (prevClose > 0.0) (change / prevClose) * 100.0 else 0.0
                val currency = meta.optString(
                    "currency",
                    if (symbol.endsWith(".NS") || symbol.endsWith(".BO")) "INR" else "USD"
                )
                val dayHigh = meta.optDouble("regularMarketDayHigh", price)
                    .let { if (it.isNaN() || it <= 0.0) price else it }
                val dayLow = meta.optDouble("regularMarketDayLow", price)
                    .let { if (it.isNaN() || it <= 0.0) price else it }
                val volume = meta.optLong("regularMarketVolume", 0L)
                val avgVol = meta.optLong("averageDailyVolume10Day", 0L)

                val sparkline = mutableListOf<Double>()
                val quotesArr = first.optJSONObject("indicators")
                    ?.optJSONArray("quote")
                    ?.optJSONObject(0)
                    ?.optJSONArray("close")
                if (quotesArr != null) {
                    for (i in 0 until quotesArr.length()) {
                        if (!quotesArr.isNull(i)) {
                            val v = quotesArr.optDouble(i, Double.NaN)
                            if (!v.isNaN() && v > 0.0) sparkline.add(v)
                        }
                    }
                }
                if (sparkline.size < 2) {
                    sparkline.clear()
                    sparkline.add(prevClose)
                    sparkline.add(price)
                }

                val effectiveAvgVol = if (avgVol > 0L) avgVol else {
                    val volArr = first.optJSONObject("indicators")
                        ?.optJSONArray("quote")
                        ?.optJSONObject(0)
                        ?.optJSONArray("volume")
                    var nonZero = 0
                    var sum = 0L
                    if (volArr != null) {
                        for (i in 0 until volArr.length()) {
                            val v = volArr.optLong(i, 0L)
                            if (v > 0L) {
                                sum += v
                                nonZero++
                            }
                        }
                    }
                    if (nonZero > 0) (sum * 24L / nonZero.coerceAtLeast(1)).coerceAtLeast(1L) else volume
                }

                TickerQuote(
                    symbol = symbol,
                    displayName = displayName.ifBlank { meta.optString("shortName", symbol) },
                    region = region,
                    price = price,
                    change = change,
                    changePercent = changePct,
                    currency = currency,
                    dayHigh = dayHigh,
                    dayLow = dayLow,
                    volume = volume,
                    avgVolume = effectiveAvgVol,
                    sparkline = sparkline.takeLast(24),
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch Yahoo quote for $symbol: ${e.message}")
            null
        }
    }

    suspend fun fetchYahooQuotesBatch(
        items: List<Triple<String, String, String>>
    ): List<TickerQuote> = coroutineScope {
        items.map { (symbol, name, region) ->
            async { fetchYahooQuote(symbol, name, region) }
        }.awaitAll().filterNotNull()
    }

    suspend fun searchYahooTicker(query: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        try {
            val cleaned = query.trim()
            if (cleaned.isBlank()) return@withContext null
            if (cleaned.endsWith(".NS", ignoreCase = true) || cleaned.endsWith(".BO", ignoreCase = true)) {
                return@withContext cleaned.uppercase() to cleaned.uppercase()
            }
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v1/finance/search?q=$encoded&quotesCount=6&newsCount=0"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val quotes = JSONObject(body).optJSONArray("quotes") ?: return@withContext null
                var fallback: Pair<String, String>? = null
                for (i in 0 until quotes.length()) {
                    val q = quotes.getJSONObject(i)
                    val sym = q.optString("symbol")
                    val name = q.optString("shortname", q.optString("longname", sym))
                    if (sym.isBlank()) continue
                    if (sym.endsWith(".NS") || sym.endsWith(".BO")) {
                        return@withContext sym to name
                    }
                    if (fallback == null) fallback = sym to name
                }
                fallback
            }
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo search failed for $query: ${e.message}")
            null
        }
    }

    suspend fun fetchBitcoinMetrics(btcNews: List<NewsCitation>): BitcoinMetrics = withContext(Dispatchers.IO) {
        var priceUsd = 0.0
        var priceInr = 0.0
        var change24h = 0.0
        var high24h = 0.0
        var low24h = 0.0

        try {
            val marketReq = Request.Builder()
                .url("https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd&ids=bitcoin")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(marketReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val arr = JSONArray(resp.body?.string() ?: "[]")
                    if (arr.length() > 0) {
                        val obj = arr.getJSONObject(0)
                        priceUsd = obj.optDouble("current_price", 0.0)
                        change24h = obj.optDouble("price_change_percentage_24h", 0.0)
                        high24h = obj.optDouble("high_24h", priceUsd)
                        low24h = obj.optDouble("low_24h", priceUsd)
                    }
                }
            }

            val simpleReq = Request.Builder()
                .url("https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd,inr&include_24hr_change=true")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(simpleReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val btcObj = JSONObject(resp.body?.string() ?: "{}").optJSONObject("bitcoin")
                    if (btcObj != null) {
                        if (priceUsd <= 0.0) priceUsd = btcObj.optDouble("usd", 0.0)
                        priceInr = btcObj.optDouble("inr", 0.0)
                        if (change24h == 0.0) change24h = btcObj.optDouble("usd_24h_change", 0.0)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko fetch warning: ${e.message}")
        }

        if (priceUsd <= 0.0 || priceInr <= 0.0) {
            val btcYahoo = fetchYahooQuote("BTC-USD", "Bitcoin", "Crypto")
            val fxYahoo = fetchYahooQuote("INR=X", "USD/INR", "FX")
            val fxRate = fxYahoo?.price ?: 84.5
            if (btcYahoo != null) {
                if (priceUsd <= 0.0) priceUsd = btcYahoo.price
                if (change24h == 0.0) change24h = btcYahoo.changePercent
                if (high24h <= 0.0) high24h = btcYahoo.dayHigh
                if (low24h <= 0.0) low24h = btcYahoo.dayLow
            }
            if (priceInr <= 0.0 && priceUsd > 0.0) {
                priceInr = priceUsd * fxRate
            }
        }

        val sentiment = when {
            change24h >= 2.0 -> "BULLISH MOMENTUM"
            change24h <= -2.0 -> "RISK-OFF / CAUTIOUS"
            else -> "NEUTRAL / CONSOLIDATING"
        }

        BitcoinMetrics(
            priceUsd = priceUsd,
            priceInr = priceInr,
            change24hPercent = change24h,
            high24hUsd = if (high24h > 0.0) high24h else priceUsd,
            low24hUsd = if (low24h > 0.0) low24h else priceUsd,
            sentimentLabel = sentiment,
            newsItems = btcNews.take(6).map { citation ->
                BitcoinNewsItem(
                    headline = citation.title,
                    source = citation.source,
                    url = citation.url,
                    publishedAt = citation.publishedAt,
                    publishedAtMs = citation.publishedAtMs,
                    impactSummary = citation.snippet.ifBlank {
                        "Live Bitcoin & institutional flow update from ${citation.source}."
                    }
                )
            },
            updatedAtMs = System.currentTimeMillis()
        )
    }

    /**
     * Fetches Google News RSS with dynamic query-time recency (`when:Xd`)
     * AND strict client-side RFC-2822 pubDate freshness enforcement.
     * Drops any article older than [maxAgeHours] and sorts strictly newest-first.
     */
    suspend fun fetchGoogleNewsRss(
        query: String,
        maxItems: Int = 8,
        maxAgeHours: Long = 72L
    ): List<NewsCitation> = withContext(Dispatchers.IO) {
        try {
            val nowMs = System.currentTimeMillis()
            val whenDays = ((maxAgeHours + 23L) / 24L).coerceAtLeast(1L)
            val effectiveQuery = if (query.contains("when:") || query.contains("after:")) {
                query
            } else {
                "$query when:${whenDays}d"
            }

            val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
            val url = "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val xml = resp.body?.string() ?: return@withContext emptyList()
                val parsed = parseRssXml(xml, nowMs = nowMs, maxAgeHours = maxAgeHours)
                parsed.sortedByDescending { it.publishedAtMs }.take(maxItems)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Google News RSS failed for [$query]: ${e.message}")
            emptyList()
        }
    }

    /**
     * Primary Indian IPO data fetcher powered directly by InvestorGain.com:
     * 1. Queries InvestorGain's live JSON report endpoints (Report 331: Live IPO GMP & Calendar,
     *    Report 333: Live QIB/NII/Retail Subscription) using dynamic IST month/year/FY.
     * 2. Merges QIB/NII/Retail subscription multiples onto each IPO by normalized company name.
     * 3. Automatically falls back to InvestorGain's live HTML tables (and IPOWatch) if JSON is unavailable.
     */
    suspend fun fetchInvestorGainLiveIpos(): List<InvestorGainIpoRecord> = coroutineScope {
        val month = currentIstMonth()
        val year = currentIstYear()
        val fy = currentIndianFinancialYear()
        val cacheBust = System.currentTimeMillis() / 60_000L

        val gmpJsonDeferred = async(Dispatchers.IO) {
            fetchInvestorGainReportJson(
                urls = listOf(
                    "https://webnodejs.investorgain.com/cloud/report/data-read/331/1/$month/$year/$fy/0/all?search=&v=$cacheBust",
                    "https://webnodejs.investorgain.com/cloud/v2/report/data-read/331/1/$month/$year/$fy/0/all?search=&v=$cacheBust",
                    "https://webnodejs.investorgain.com/cloud/report/data-read/331/1/$month/$year/$fy/0/ipo?search=&v=$cacheBust"
                ),
                referer = INVESTORGAIN_GMP_PAGE
            )
        }
        val subJsonDeferred = async(Dispatchers.IO) {
            fetchInvestorGainReportJson(
                urls = listOf(
                    "https://webnodejs.investorgain.com/cloud/report/data-read/333/1/$month/$year/$fy/0/all?search=&v=$cacheBust",
                    "https://webnodejs.investorgain.com/cloud/v2/report/data-read/333/1/$month/$year/$fy/0/all?search=&v=$cacheBust"
                ),
                referer = INVESTORGAIN_SUB_PAGE
            )
        }

        val gmpRows = gmpJsonDeferred.await()
        val subRows = subJsonDeferred.await()

        // Build lookup map of QIB / NII / Retail / Total subscription multiples from Report 333
        val subMap = mutableMapOf<String, List<String>>()
        if (subRows != null) {
            for (i in 0 until subRows.length()) {
                val obj = subRows.optJSONObject(i) ?: continue
                val rawName = firstNonBlankField(obj, listOf("Name", "IPO", "Company", "IPO Name"))
                val cleanName = extractCompanyNameFromInvestorGainCell(rawName).first
                val key = normalizeCompanyKey(cleanName)
                if (key.isBlank()) continue
                val qib = cleanHtml(firstNonBlankField(obj, listOf("QIB", "QIB (x)"))).ifBlank { "TBA" }
                val nii = cleanHtml(firstNonBlankField(obj, listOf("NII", "SHNI", "NII (x)"))).ifBlank { "TBA" }
                val retail = cleanHtml(firstNonBlankField(obj, listOf("RII", "Retail", "RII (x)"))).ifBlank { "TBA" }
                val total = cleanHtml(firstNonBlankField(obj, listOf("Total", "Sub", "Total (x)"))).ifBlank { "TBA" }
                subMap[key] = listOf(qib, nii, retail, total)
            }
        }

        val parsedFromJson = mutableListOf<InvestorGainIpoRecord>()
        if (gmpRows != null && gmpRows.length() > 0) {
            for (i in 0 until gmpRows.length()) {
                val obj = gmpRows.optJSONObject(i) ?: continue
                parseInvestorGainJsonRow(obj, year, subMap)?.let { parsedFromJson.add(it) }
            }
        }

        if (parsedFromJson.isNotEmpty()) {
            Log.i(TAG, "InvestorGain JSON loaded ${parsedFromJson.size} live IPOs")
            return@coroutineScope parsedFromJson.distinctBy { normalizeCompanyKey(it.companyName) }.take(40)
        }

        // Fallback 2: Parse InvestorGain live HTML report pages directly
        val htmlUrls = listOf(
            "InvestorGain Live GMP" to "https://www.investorgain.com/report/live-ipo-gmp/331/all/",
            "InvestorGain Live GMP" to INVESTORGAIN_GMP_PAGE,
            "IPO Watch GMP" to "https://ipowatch.in/ipo-grey-market-premium-latest-ipo-gmp/"
        )
        val htmlResults = htmlUrls.map { (sourceName, url) ->
            async(Dispatchers.IO) { parseInvestorGainHtmlTable(sourceName, url, year) }
        }.awaitAll().flatten()

        Log.i(TAG, "InvestorGain HTML fallback loaded ${htmlResults.size} live IPOs")
        htmlResults.distinctBy { normalizeCompanyKey(it.companyName) }.take(36)
    }

    private fun fetchInvestorGainReportJson(urls: List<String>, referer: String): JSONArray? {
        val client = httpClient.newBuilder()
            .connectTimeout(9, TimeUnit.SECONDS)
            .readTimeout(11, TimeUnit.SECONDS)
            .build()
        for (url in urls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Origin", "https://www.investorgain.com")
                    .header("Referer", referer)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string()?.trim() ?: return@use
                    if (body.startsWith("{")) {
                        val root = JSONObject(body)
                        val arr = root.optJSONArray("reportTableData")
                            ?: root.optJSONArray("data")
                            ?: root.optJSONObject("data")?.optJSONArray("reportTableData")
                        if (arr != null && arr.length() > 0) return arr
                    } else if (body.startsWith("[")) {
                        val arr = JSONArray(body)
                        if (arr.length() > 0) return arr
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "InvestorGain JSON probe failed ($url): ${e.message}")
            }
        }
        return null
    }

    private fun parseInvestorGainJsonRow(
        obj: JSONObject,
        refYear: Int,
        subMap: Map<String, List<String>>
    ): InvestorGainIpoRecord? {
        val rawNameCell = firstNonBlankField(obj, listOf("Name", "IPO", "Company", "IPO Name", "~ipo_name"))
        if (rawNameCell.isBlank()) return null

        val (companyName, badgeHint, extractedHref) = extractCompanyNameFromInvestorGainCell(rawNameCell)
        if (companyName.length < 2) return null

        val rawCat = cleanHtml(firstNonBlankField(obj, listOf("~ipo_category", "Category", "Type"))).uppercase()
        val boardType = if (
            rawCat.contains("SME") ||
            companyName.contains("SME", ignoreCase = true) ||
            rawNameCell.contains("BSE SME", ignoreCase = true) ||
            rawNameCell.contains("NSE SME", ignoreCase = true)
        ) "SME" else "Mainboard"

        val rawStatusField = cleanHtml(firstNonBlankField(obj, listOf("~Str_Status", "Status", "~status")))
        val combinedStatusHint = "$rawStatusField $badgeHint".trim()
        val normalizedStatus = mapInvestorGainStatus(combinedStatusHint)
        val dateStatusHint = normalizedStatus.ifBlank { combinedStatusHint }

        val openDispRaw = cleanHtml(firstNonBlankField(obj, listOf("Open", "Open Date")))
        val closeDispRaw = cleanHtml(firstNonBlankField(obj, listOf("Close", "Close Date")))
        val listDispRaw = cleanHtml(firstNonBlankField(obj, listOf("Listing", "Listing Date")))

        val openIsoRaw = firstNonBlankField(obj, listOf("~Srt_Open", "~Open_Date", "Open_ISO"))
        val closeIsoRaw = firstNonBlankField(obj, listOf("~Srt_Close", "~Close_Date", "Close_ISO"))
        val listIsoRaw = firstNonBlankField(obj, listOf("~Str_Listing", "~Srt_Listing", "Listing_ISO"))

        val openIso = parseFlexibleIndianDateToIso(openIsoRaw, refYear, dateStatusHint)
            ?: parseFlexibleIndianDateToIso(openDispRaw, refYear, dateStatusHint)
            ?: ""
        val closeIso = parseFlexibleIndianDateToIso(closeIsoRaw, refYear, dateStatusHint)
            ?: parseFlexibleIndianDateToIso(closeDispRaw, refYear, dateStatusHint)
            ?: ""
        val listingIso = parseFlexibleIndianDateToIso(listIsoRaw, refYear, dateStatusHint)
            ?: parseFlexibleIndianDateToIso(listDispRaw, refYear, dateStatusHint)
            ?: ""

        val priceRaw = cleanHtml(
            firstNonBlankField(
                obj,
                listOf("Price", "Price Band", "Issue Price", "Cut-off Price", "Cap Price", "~ipo_price", "~price_band", "Price(₹)")
            )
        )
        val minPriceHint = extractFirstSignedNumber(firstNonBlankField(obj, listOf("~min_price", "Floor Price", "Min Price")))
        val maxPriceHint = extractFirstSignedNumber(firstNonBlankField(obj, listOf("~max_price", "Cap Price", "Max Price", "~ipo_price")))
        val parsedBand = IpoPricingMath.parsePriceBand(priceRaw, minHint = minPriceHint, maxHint = maxPriceHint)

        val lotRaw = cleanHtml(firstNonBlankField(obj, listOf("Lot", "Lot Size", "~lot_size")))
        val lotSize = Regex("(\\d+)").find(lotRaw.replace(",", ""))?.groupValues?.get(1)?.toIntOrNull() ?: 0

        val issueSizeRaw = cleanHtml(firstNonBlankField(obj, listOf("IPO Size", "Issue Size", "Size")))
        val issueSizeText = when {
            issueSizeRaw.isBlank() || issueSizeRaw == "--" -> "TBA"
            issueSizeRaw.contains("Cr", true) -> issueSizeRaw
            else -> "₹$issueSizeRaw Cr"
        }

        val gmpRaw = cleanHtml(firstNonBlankField(obj, listOf("GMP", "GMP(₹)", "Latest GMP", "~gmp", "~gmp_price")))
        val estListingRaw = cleanHtml(firstNonBlankField(obj, listOf("Est Listing", "Est. Listing", "Expected Listing", "~est_listing")))
        val rawGmpInr = IpoPricingMath.extractSignedRupeeNumber(gmpRaw)
        val rawPct = IpoPricingMath.extractPercentNumber(estListingRaw)
            ?: IpoPricingMath.extractPercentNumber(gmpRaw)
        val rawEstInr = IpoPricingMath.extractSignedRupeeNumber(estListingRaw)?.takeIf { it > 0.0 }

        val math = IpoPricingMath.calculateGmpAndListingMath(
            lowerPriceInr = parsedBand.lowerPriceInr,
            upperPriceInr = parsedBand.upperPriceInr,
            lotSize = lotSize,
            rawGmpInr = rawGmpInr,
            rawGmpPct = rawPct,
            rawEstListingInr = rawEstInr
        )

        val subInline = cleanHtml(firstNonBlankField(obj, listOf("Sub", "~Sub", "Subscription")))
        val mergedSubs = subMap[normalizeCompanyKey(companyName)]
        val qibSub = mergedSubs?.getOrNull(0) ?: cleanHtml(firstNonBlankField(obj, listOf("QIB"))).ifBlank { "TBA" }
        val niiSub = mergedSubs?.getOrNull(1) ?: cleanHtml(firstNonBlankField(obj, listOf("NII"))).ifBlank { "TBA" }
        val retailSub = mergedSubs?.getOrNull(2) ?: cleanHtml(firstNonBlankField(obj, listOf("RII", "Retail"))).ifBlank { "TBA" }
        val totalSub = subInline.takeIf { it.isNotBlank() && it != "--" }
            ?: mergedSubs?.getOrNull(3)
            ?: "TBA"

        val idVal = cleanHtml(firstNonBlankField(obj, listOf("~id", "id")))
        val slugPath = cleanHtml(firstNonBlankField(obj, listOf("~urlrewrite_folder_name", "~url")))
        val gmpUrl = when {
            slugPath.startsWith("http") -> slugPath
            slugPath.startsWith("/") -> "https://www.investorgain.com$slugPath"
            slugPath.isNotBlank() -> "https://www.investorgain.com/$slugPath"
            extractedHref.startsWith("http") -> extractedHref
            extractedHref.startsWith("/") -> "https://www.investorgain.com$extractedHref"
            else -> INVESTORGAIN_GMP_PAGE
        }
        val detailUrl = gmpUrl.replace("/gmp/", "/ipo/")

        val fireRating = cleanHtml(firstNonBlankField(obj, listOf("Fire Rating", "Rating")))

        val slugId = "ig_${idVal.ifBlank { normalizeCompanyKey(companyName) }.take(32)}"
        return InvestorGainIpoRecord(
            id = slugId,
            companyName = companyName,
            boardType = boardType,
            rawStatus = normalizedStatus,
            openDateDisplay = openDispRaw.ifBlank { openIso.ifBlank { "Dates TBA" } },
            closeDateDisplay = closeDispRaw.ifBlank { closeIso.ifBlank { "Dates TBA" } },
            listingDateDisplay = listDispRaw.ifBlank { listingIso },
            openDateIso = openIso,
            closeDateIso = closeIso,
            listingDateIso = listingIso,
            priceBandText = math.priceBandDisplay,
            upperPriceInr = math.upperPriceInr,
            lotSize = lotSize,
            minRetailInr = math.minRetailDisplay,
            issueSizeText = issueSizeText,
            gmpText = math.gmpDisplay,
            gmpPercent = math.gmpPercent ?: 0.0,
            estListingText = math.estListingDisplay,
            subTotalText = totalSub,
            qibSub = qibSub,
            niiSub = niiSub,
            retailSub = retailSub,
            fireRating = fireRating,
            detailUrl = detailUrl,
            gmpUrl = gmpUrl,
            sourceName = "InvestorGain Live",
            sourceUrl = gmpUrl,
            lowerPriceInr = math.lowerPriceInr,
            gmpInr = math.gmpInr,
            estListingInr = math.estListingUpperInr
        )
    }

    private fun parseInvestorGainHtmlTable(
        sourceName: String,
        url: String,
        refYear: Int
    ): List<InvestorGainIpoRecord> {
        return try {
            val shortClient = httpClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Referer", "https://www.investorgain.com/")
                .build()

            shortClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val html = resp.body?.string() ?: return emptyList()
                val records = mutableListOf<InvestorGainIpoRecord>()

                val tableRegex = Regex("<table[^>]*>(.*?)</table>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                val trRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                val cellRegex = Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

                tableRegex.findAll(html).forEach { tableMatch ->
                    val rows = trRegex.findAll(tableMatch.groupValues[1]).toList()
                    if (rows.size < 2) return@forEach

                    var nameIdx = 0
                    var gmpIdx = -1
                    var priceIdx = -1
                    var openIdx = -1
                    var closeIdx = -1
                    var listIdx = -1
                    var subIdx = -1
                    var sizeIdx = -1
                    var lotIdx = -1
                    var estIdx = -1

                    // Inspect header row if present
                    val headerCells = cellRegex.findAll(rows.first().groupValues[1])
                        .map { cleanHtml(it.groupValues[1]).lowercase() }
                        .toList()
                    headerCells.forEachIndexed { idx, h ->
                        when {
                            h.contains("name") || h == "ipo" || h.contains("company") -> nameIdx = idx
                            h.contains("est") && h.contains("list") -> estIdx = idx
                            h.contains("gmp") -> gmpIdx = idx
                            h.contains("price") || h.contains("band") -> priceIdx = idx
                            h.contains("open") -> openIdx = idx
                            h.contains("close") -> closeIdx = idx
                            h.contains("list") -> listIdx = idx
                            h.contains("sub") -> subIdx = idx
                            h.contains("size") -> sizeIdx = idx
                            h.contains("lot") -> lotIdx = idx
                        }
                    }

                    rows.drop(1).forEachIndexed { rIdx, tr ->
                        val rawCells = cellRegex.findAll(tr.groupValues[1]).map { it.groupValues[1] }.toList()
                        if (rawCells.size < 3) return@forEachIndexed
                        val rawName = rawCells.getOrNull(nameIdx) ?: return@forEachIndexed
                        val (companyName, badgeHint, href) = extractCompanyNameFromInvestorGainCell(rawName)
                        val lowerName = companyName.lowercase()
                        if (companyName.length < 3 || companyName.length > 90 || lowerName.contains("ipo name") || lowerName == "company") {
                            return@forEachIndexed
                        }

                        val cleanCells = rawCells.map { cleanHtml(it) }
                        val openRaw = if (openIdx in cleanCells.indices) cleanCells[openIdx] else ""
                        val closeRaw = if (closeIdx in cleanCells.indices) cleanCells[closeIdx] else ""
                        val listRaw = if (listIdx in cleanCells.indices) cleanCells[listIdx] else ""
                        val priceRaw = if (priceIdx in cleanCells.indices) cleanCells[priceIdx] else ""
                        val gmpRaw = if (gmpIdx in cleanCells.indices) cleanCells[gmpIdx] else ""
                        val estRaw = if (estIdx in cleanCells.indices) cleanCells[estIdx] else ""
                        val subRaw = if (subIdx in cleanCells.indices) cleanCells[subIdx] else "TBA"
                        val sizeRaw = if (sizeIdx in cleanCells.indices) cleanCells[sizeIdx] else "TBA"
                        val lotRaw = if (lotIdx in cleanCells.indices) cleanCells[lotIdx] else ""

                        val normalizedStatus = mapInvestorGainStatus(badgeHint)
                        val dateStatusHint = normalizedStatus.ifBlank { badgeHint }
                        val openIso = parseFlexibleIndianDateToIso(openRaw, refYear, dateStatusHint).orEmpty()
                        val closeIso = parseFlexibleIndianDateToIso(closeRaw, refYear, dateStatusHint).orEmpty()
                        val listIso = parseFlexibleIndianDateToIso(listRaw, refYear, dateStatusHint).orEmpty()

                        val parsedBand = IpoPricingMath.parsePriceBand(priceRaw)
                        val lotSize = Regex("(\\d+)").find(lotRaw.replace(",", ""))?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        val rawGmpInr = IpoPricingMath.extractSignedRupeeNumber(gmpRaw)
                        val rawPct = IpoPricingMath.extractPercentNumber(estRaw)
                            ?: IpoPricingMath.extractPercentNumber(gmpRaw)
                        val rawEstInr = IpoPricingMath.extractSignedRupeeNumber(estRaw)?.takeIf { it > 0.0 }
                        val math = IpoPricingMath.calculateGmpAndListingMath(
                            lowerPriceInr = parsedBand.lowerPriceInr,
                            upperPriceInr = parsedBand.upperPriceInr,
                            lotSize = lotSize,
                            rawGmpInr = rawGmpInr,
                            rawGmpPct = rawPct,
                            rawEstListingInr = rawEstInr
                        )

                        val fullHref = when {
                            href.startsWith("http") -> href
                            href.startsWith("/") && url.contains("investorgain") -> "https://www.investorgain.com$href"
                            else -> url
                        }
                        val boardType = if (companyName.contains("SME", true) || rawName.contains("SME", true)) "SME" else "Mainboard"

                        records.add(
                            InvestorGainIpoRecord(
                                id = "ig_html_${rIdx}_${normalizeCompanyKey(companyName).take(24)}",
                                companyName = companyName,
                                boardType = boardType,
                                rawStatus = normalizedStatus,
                                openDateDisplay = openRaw.ifBlank { openIso.ifBlank { "Dates TBA" } },
                                closeDateDisplay = closeRaw.ifBlank { closeIso.ifBlank { "Dates TBA" } },
                                listingDateDisplay = listRaw.ifBlank { listIso },
                                openDateIso = openIso,
                                closeDateIso = closeIso,
                                listingDateIso = listIso,
                                priceBandText = math.priceBandDisplay,
                                upperPriceInr = math.upperPriceInr,
                                lotSize = lotSize,
                                minRetailInr = math.minRetailDisplay,
                                issueSizeText = sizeRaw.ifBlank { "TBA" },
                                gmpText = math.gmpDisplay,
                                gmpPercent = math.gmpPercent ?: 0.0,
                                estListingText = math.estListingDisplay,
                                subTotalText = subRaw.ifBlank { "TBA" },
                                detailUrl = fullHref.replace("/gmp/", "/ipo/"),
                                gmpUrl = fullHref,
                                sourceName = sourceName,
                                sourceUrl = fullHref,
                                lowerPriceInr = math.lowerPriceInr,
                                gmpInr = math.gmpInr,
                                estListingInr = math.estListingUpperInr
                            )
                        )
                    }
                }
                records.take(30)
            }
        } catch (e: Exception) {
            Log.w(TAG, "InvestorGain HTML table parse skipped ($sourceName): ${e.message}")
            emptyList()
        }
    }

    /**
     * Fetches an individual IPO's InvestorGain pages (`/ipo/`, `/gmp/`, `/subscription/`) in parallel
     * to extract live audited Company Financials, Peer Comparison ratios, day-by-day QIB/NII/Retail
     * subscription bidding trends, and day-wise GMP up/down trend tables.
     */
    suspend fun fetchInvestorGainIpoDetails(
        ipoName: String,
        detailUrl: String,
        fallbackUpperPriceInr: Double = 0.0
    ): InvestorGainDetailSnapshot? = coroutineScope {
        if (detailUrl.isBlank() || !detailUrl.contains("investorgain.com", ignoreCase = true)) {
            return@coroutineScope null
        }

        val ipoPageUrl = detailUrl
            .replace("/gmp/", "/ipo/")
            .replace("/subscription/", "/ipo/")
        val gmpPageUrl = ipoPageUrl.replace("/ipo/", "/gmp/")
        val subPageUrl = ipoPageUrl.replace("/ipo/", "/subscription/")

        val client = httpClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        suspend fun fetchPageHtml(url: String, referer: String): String? = withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("Referer", referer)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    resp.body?.string()
                }
            } catch (e: Exception) {
                Log.w(TAG, "InvestorGain page fetch skipped ($url): ${e.message}")
                null
            }
        }

        val ipoHtmlDef = async { fetchPageHtml(ipoPageUrl, INVESTORGAIN_GMP_PAGE) }
        val gmpHtmlDef = async {
            if (gmpPageUrl != ipoPageUrl) fetchPageHtml(gmpPageUrl, INVESTORGAIN_GMP_PAGE) else null
        }
        val subHtmlDef = async {
            if (subPageUrl != ipoPageUrl) fetchPageHtml(subPageUrl, INVESTORGAIN_SUB_PAGE) else null
        }

        val ipoHtml = ipoHtmlDef.await()
        val gmpHtml = gmpHtmlDef.await()
        val subHtml = subHtmlDef.await()

        val parsedPages = listOfNotNull(
            ipoHtml?.let { parseInvestorGainDetailHtml(ipoName, ipoPageUrl, it) },
            gmpHtml?.let { parseInvestorGainDetailHtml(ipoName, gmpPageUrl, it) },
            subHtml?.let { parseInvestorGainDetailHtml(ipoName, subPageUrl, it) }
        )
        if (parsedPages.isEmpty()) return@coroutineScope null

        val primary = parsedPages.first()
        val mergedYearly = parsedPages.flatMap { it.yearlyFinancials }
            .distinctBy { it.periodLabel }
            .sortedBy { financialPeriodSortKey(it.periodLabel) }
            .takeLast(4)
        val mergedQuarterly = parsedPages.flatMap { it.quarterlyFinancials }
            .distinctBy { it.periodLabel }
            .sortedBy { financialPeriodSortKey(it.periodLabel) }
            .takeLast(4)
        val mergedPeers = parsedPages.flatMap { it.peerComparisons }
            .distinctBy { normalizeCompanyKey(it.companyName) }
            .take(6)
        val mergedSubHistory = parsedPages
            .maxByOrNull { it.subscriptionHistory.size }
            ?.subscriptionHistory
            .orEmpty()
        val rawGmpTrend = parsedPages
            .maxByOrNull { it.gmpDailyTrend.size }
            ?.gmpDailyTrend
            .orEmpty()

        val mergedRawBandText = parsedPages.firstNotNullOfOrNull { it.priceBand.takeIf { s -> s.isNotBlank() && s != "TBA" } }.orEmpty()
        val bestBand = parsedPages.firstOrNull { it.upperPriceInr > 0.0 }?.let {
            IpoPricingMath.parsePriceBand(it.priceBand, minHint = it.lowerPriceInr, maxHint = it.upperPriceInr)
        } ?: IpoPricingMath.parsePriceBand(mergedRawBandText)

        val resolvedUpper = bestBand.upperPriceInr.takeIf { it > 0.0 } ?: fallbackUpperPriceInr
        val resolvedLower = bestBand.lowerPriceInr.takeIf { it > 0.0 } ?: resolvedUpper
        val mergedBandDisplay = if (bestBand.isUsable) bestBand.displayBand else mergedRawBandText
        val mergedGmpTrend = IpoPricingMath.backfillGmpTrendPoints(rawGmpTrend, resolvedUpper)

        InvestorGainDetailSnapshot(
            ipoName = ipoName,
            detailUrl = primary.detailUrl,
            priceBand = mergedBandDisplay,
            lowerPriceInr = resolvedLower,
            upperPriceInr = resolvedUpper,
            lotSize = parsedPages.firstNotNullOfOrNull { it.lotSize.takeIf { n -> n > 0 } } ?: 0,
            issueSize = parsedPages.firstNotNullOfOrNull { it.issueSize.takeIf { s -> s.isNotBlank() } }.orEmpty(),
            freshVsOfs = parsedPages.firstNotNullOfOrNull { it.freshVsOfs.takeIf { s -> s.isNotBlank() } }.orEmpty(),
            qibSub = parsedPages.firstNotNullOfOrNull { it.qibSub.takeIf { s -> s.isNotBlank() } }.orEmpty(),
            niiSub = parsedPages.firstNotNullOfOrNull { it.niiSub.takeIf { s -> s.isNotBlank() } }.orEmpty(),
            retailSub = parsedPages.firstNotNullOfOrNull { it.retailSub.takeIf { s -> s.isNotBlank() } }.orEmpty(),
            totalSub = parsedPages.firstNotNullOfOrNull { it.totalSub.takeIf { s -> s.isNotBlank() } }.orEmpty(),
            gmpInr = parsedPages.firstNotNullOfOrNull { it.gmpInr } ?: mergedGmpTrend.lastOrNull()?.gmpInr,
            yearlyFinancials = mergedYearly,
            quarterlyFinancials = mergedQuarterly,
            peerComparisons = mergedPeers,
            subscriptionHistory = mergedSubHistory,
            gmpDailyTrend = mergedGmpTrend,
            ipoPeRatio = parsedPages.firstNotNullOfOrNull { it.ipoPeRatio },
            ipoRoePercent = parsedPages.firstNotNullOfOrNull { it.ipoRoePercent },
            ipoDebtToEquity = parsedPages.firstNotNullOfOrNull { it.ipoDebtToEquity },
            rawFinancialSummary = parsedPages.firstNotNullOfOrNull { it.rawFinancialSummary.takeIf { s -> s.isNotBlank() } }.orEmpty(),
            rawKeyFacts = parsedPages.flatMap { it.rawKeyFacts.split(" | ") }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(14)
                .joinToString(" | ")
        )
    }

    private fun parseInvestorGainDetailHtml(
        ipoName: String,
        url: String,
        html: String
    ): InvestorGainDetailSnapshot {
        val tableRegex = Regex("<table[^>]*>(.*?)</table>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val trRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val cellRegex = Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        val yearly = mutableListOf<com.example.data.model.IpoFinancialPeriod>()
        val quarterly = mutableListOf<com.example.data.model.IpoFinancialPeriod>()
        val peerRows = mutableListOf<com.example.data.model.IpoPeerMetricRow>()
        val subscriptionDays = mutableListOf<com.example.data.model.IpoSubscriptionDayPoint>()
        val rawGmpPoints = mutableListOf<Triple<String, com.example.data.model.IpoGmpTrendPoint, Int>>()
        val keyFacts = mutableListOf<String>()
        val financialNotes = mutableListOf<String>()
        var priceBand = ""
        var floorPriceHint: Double? = null
        var capPriceHint: Double? = null
        var lotSize = 0
        var issueSize = ""
        var freshVsOfs = ""
        var qibSub = ""
        var niiSub = ""
        var retailSub = ""
        var totalSub = ""
        var detailGmpInr: Double? = null
        var ipoPeRatio: Double? = null
        var ipoRoePercent: Double? = null
        var ipoDebtToEquity: Double? = null

        tableRegex.findAll(html).forEach { tbl ->
            val rows = trRegex.findAll(tbl.groupValues[1]).map { tr ->
                cellRegex.findAll(tr.groupValues[1]).map { cleanHtml(it.groupValues[1]) }.toList()
            }.filter { it.isNotEmpty() }.toList()
            if (rows.size < 2) return@forEach

            val headerJoined = rows.first().joinToString(" ").lowercase()
            val firstColJoined = rows.mapNotNull { it.firstOrNull()?.lowercase() }.joinToString(" ")

            // Case 1: Company Financials table (Row-oriented: Period Ended | Assets | Revenue/Total Income | Profit After Tax)
            if (
                (headerJoined.contains("period") || headerJoined.contains("year")) &&
                (headerJoined.contains("asset") || headerJoined.contains("revenue") || headerJoined.contains("income") || headerJoined.contains("profit"))
            ) {
                val headers = rows.first().map { it.lowercase() }
                val periodIdx = headers.indexOfFirst { it.contains("period") || it.contains("year") || it.contains("ended") }.coerceAtLeast(0)
                val assetsIdx = headers.indexOfFirst { it.contains("asset") }
                val revIdx = headers.indexOfFirst { it.contains("revenue") || it.contains("total income") || it.contains("income") }
                val patIdx = headers.indexOfFirst { it.contains("profit after tax") || it.contains("pat") || it.contains("net profit") }

                rows.drop(1).forEach { r ->
                    val rawPeriod = r.getOrNull(periodIdx).orEmpty().trim()
                    if (rawPeriod.isBlank()) return@forEach
                    val rev = revIdx.takeIf { it in r.indices }?.let { extractFirstSignedNumber(r[it]) } ?: 0.0
                    val pat = patIdx.takeIf { it in r.indices }?.let { extractFirstSignedNumber(r[it]) } ?: 0.0
                    val assets = assetsIdx.takeIf { it in r.indices }?.let { extractFirstSignedNumber(r[it]) } ?: 0.0
                    if (rev == 0.0 && pat == 0.0 && assets == 0.0) return@forEach

                    val (label, isYearly) = normalizeFinancialPeriodLabel(rawPeriod)
                    val periodObj = com.example.data.model.IpoFinancialPeriod(
                        periodLabel = label,
                        revenueCrores = rev.coerceAtLeast(0.0),
                        profitCrores = pat,
                        assetsCrores = assets.coerceAtLeast(0.0)
                    )
                    if (isYearly) yearly.add(periodObj) else quarterly.add(periodObj)
                    financialNotes.add("$label: Rev ₹$rev Cr, PAT ₹$pat Cr, Assets ₹$assets Cr")
                }
            }
            // Case 2: Transposed Financials table (First column has "Period Ended", "Assets", "Total Income", "Profit After Tax")
            else if (
                firstColJoined.contains("period ended") &&
                (firstColJoined.contains("profit after tax") || firstColJoined.contains("total income") || firstColJoined.contains("revenue"))
            ) {
                val periodRow = rows.firstOrNull { it.first().contains("period", true) } ?: return@forEach
                val assetsRow = rows.firstOrNull { it.first().contains("asset", true) }
                val revRow = rows.firstOrNull { it.first().contains("revenue", true) || it.first().contains("total income", true) }
                val patRow = rows.firstOrNull { it.first().contains("profit after tax", true) || it.first().contains("pat", true) || it.first().contains("net profit", true) }

                for (colIdx in 1 until periodRow.size) {
                    val rawPeriod = periodRow[colIdx].trim()
                    if (rawPeriod.isBlank()) continue
                    val rev = revRow?.getOrNull(colIdx)?.let { extractFirstSignedNumber(it) } ?: 0.0
                    val pat = patRow?.getOrNull(colIdx)?.let { extractFirstSignedNumber(it) } ?: 0.0
                    val assets = assetsRow?.getOrNull(colIdx)?.let { extractFirstSignedNumber(it) } ?: 0.0
                    if (rev == 0.0 && pat == 0.0 && assets == 0.0) continue

                    val (label, isYearly) = normalizeFinancialPeriodLabel(rawPeriod)
                    val periodObj = com.example.data.model.IpoFinancialPeriod(
                        periodLabel = label,
                        revenueCrores = rev.coerceAtLeast(0.0),
                        profitCrores = pat,
                        assetsCrores = assets.coerceAtLeast(0.0)
                    )
                    if (isYearly) yearly.add(periodObj) else quarterly.add(periodObj)
                    financialNotes.add("$label: Rev ₹$rev Cr, PAT ₹$pat Cr, Assets ₹$assets Cr")
                }
            }
            // Case 2B: Peer Comparison table (Company/Peer | P/E | ROE/RoNW | Debt/Equity)
            else if (
                (headerJoined.contains("company") || headerJoined.contains("peer") || headerJoined.contains("name")) &&
                (headerJoined.contains("p/e") || headerJoined.contains("pe ") || headerJoined.contains("ronw") || headerJoined.contains("roe"))
            ) {
                val headers = rows.first().map { it.lowercase() }
                val nameIdx = headers.indexOfFirst { it.contains("company") || it.contains("peer") || it.contains("name") }.coerceAtLeast(0)
                val peIdx = headers.indexOfFirst { it.contains("p/e") || it == "pe" || it.contains("pe ratio") }
                val roeIdx = headers.indexOfFirst { it.contains("roe") || it.contains("ronw") || it.contains("return on net worth") }
                val deIdx = headers.indexOfFirst { it.contains("debt") || it.contains("d/e") }

                rows.drop(1).forEach { r ->
                    val comp = r.getOrNull(nameIdx).orEmpty().trim()
                    if (comp.length < 2 || comp.equals("total", true) || comp.equals("average", true)) return@forEach
                    val pe = peIdx.takeIf { it in r.indices }?.let { extractOptionalMetric(r[it]) }
                    val roe = roeIdx.takeIf { it in r.indices }?.let { extractOptionalMetric(r[it]) }
                    val de = deIdx.takeIf { it in r.indices }?.let { extractOptionalMetric(r[it]) }
                    if (pe == null && roe == null && de == null) return@forEach

                    val normComp = normalizeCompanyKey(comp)
                    val normIpo = normalizeCompanyKey(ipoName)
                    val isSubject = normComp.isNotBlank() && normIpo.isNotBlank() &&
                        (normComp == normIpo || normComp.contains(normIpo) || normIpo.contains(normComp))

                    peerRows.add(
                        com.example.data.model.IpoPeerMetricRow(
                            companyName = comp,
                            isIpoSubject = isSubject,
                            peRatio = pe,
                            roePercent = roe,
                            debtToEquity = de
                        )
                    )
                }
            }
            // Case 2C: Day-wise GMP Trend table (GMP Date | IPO Price | GMP | Sub2 | Estimated Listing Price | Last Updated)
            else if (
                headerJoined.contains("gmp") &&
                (headerJoined.contains("date") || headerJoined.contains("listing") || headerJoined.contains("updated")) &&
                !headerJoined.contains("qib")
            ) {
                val headers = rows.first().map { it.lowercase() }
                val dateIdx = headers.indexOfFirst { it.contains("date") }.coerceAtLeast(0)
                val ipoPriceIdx = headers.indexOfFirst {
                    it.contains("ipo price") || it.contains("cap price") || it.contains("issue price") || it == "price"
                }
                val gmpIdx = headers.indexOfFirst { (it == "gmp" || it.contains("gmp(") || it.contains("gmp (") || it.startsWith("gmp")) && !it.contains("date") }
                    .takeIf { it >= 0 } ?: (headers.withIndex().firstOrNull { (i, h) -> h.contains("gmp") && i != dateIdx }?.index ?: -1)
                val estIdx = headers.indexOfFirst { it.contains("est") && it.contains("list") }
                val updIdx = headers.indexOfFirst { it.contains("update") || it.contains("time") }

                if (gmpIdx >= 0) {
                    val refYear = currentIstYear()
                    rows.drop(1).forEachIndexed { idx, r ->
                        val rawDate = r.getOrNull(dateIdx).orEmpty().trim()
                        val rawGmp = r.getOrNull(gmpIdx).orEmpty().trim()
                        if (rawDate.isBlank() || rawGmp.isBlank() || rawGmp == "--") return@forEachIndexed
                        val gmpVal = IpoPricingMath.extractSignedRupeeNumber(rawGmp) ?: return@forEachIndexed
                        val ipoPriceCell = ipoPriceIdx.takeIf { it in r.indices }?.let { r[it] }
                        val ipoPrice = IpoPricingMath.parsePriceBand(ipoPriceCell).upperPriceInr.takeIf { it > 0.0 }
                        if (ipoPrice != null && capPriceHint == null) {
                            capPriceHint = ipoPrice
                        }
                        val estRaw = estIdx.takeIf { it in r.indices }?.let { r[it] }.orEmpty()
                        val estPrice = IpoPricingMath.extractSignedRupeeNumber(estRaw)?.takeIf { it > 0.0 }
                        val pctVal = IpoPricingMath.extractPercentNumber("$estRaw $rawGmp")
                        val pointMath = IpoPricingMath.calculateGmpAndListingMath(
                            upperPriceInr = ipoPrice ?: 0.0,
                            rawGmpInr = gmpVal,
                            rawGmpPct = pctVal,
                            rawEstListingInr = estPrice
                        )
                        val isoDate = parseFlexibleIndianDateToIso(rawDate, refYear).orEmpty()
                        val shortDate = formatShortDayLabel(rawDate, isoDate)
                        val updLabel = updIdx.takeIf { it in r.indices }?.let { r[it].trim() }.orEmpty()

                        rawGmpPoints.add(
                            Triple(
                                isoDate.ifBlank { String.format(Locale.US, "%04d", 9999 - idx) },
                                com.example.data.model.IpoGmpTrendPoint(
                                    dateLabel = shortDate,
                                    gmpInr = gmpVal,
                                    gmpPercent = pointMath.gmpPercent,
                                    estimatedListingInr = pointMath.estListingUpperInr,
                                    deltaInr = 0.0,
                                    lastUpdatedLabel = updLabel
                                ),
                                idx
                            )
                        )
                    }
                }
            }
            // Case 2D: Day-by-Day QIB / NII / Retail Subscription History table
            else if (
                (headerJoined.contains("day") || headerJoined.contains("date")) &&
                listOf(
                    headerJoined.contains("qib"),
                    headerJoined.contains("nii") || headerJoined.contains("hni"),
                    headerJoined.contains("rii") || headerJoined.contains("retail"),
                    headerJoined.contains("total")
                ).count { it } >= 2
            ) {
                val headers = rows.first().map { it.lowercase() }
                val dayIdx = headers.indexOfFirst { it.contains("day") || it.contains("date") }.coerceAtLeast(0)
                val qibIdx = headers.indexOfFirst { it.contains("qib") }
                val niiIdx = headers.indexOfFirst { it.contains("nii") || (it.contains("hni") && !it.contains("bhni") && !it.contains("shni")) }
                    .takeIf { it >= 0 } ?: headers.indexOfFirst { it.contains("hni") }
                val retailIdx = headers.indexOfFirst { it.contains("rii") || it.contains("retail") }
                val totalIdx = headers.indexOfFirst { it.contains("total") }

                rows.drop(1).forEachIndexed { idx, r ->
                    val rawDayCell = r.getOrNull(dayIdx).orEmpty().trim()
                    if (rawDayCell.isBlank()) return@forEachIndexed
                    val qibVal = qibIdx.takeIf { it in r.indices }?.let { extractOptionalMetric(r[it]) } ?: 0.0
                    val niiVal = niiIdx.takeIf { it in r.indices }?.let { extractOptionalMetric(r[it]) } ?: 0.0
                    val retailVal = retailIdx.takeIf { it in r.indices }?.let { extractOptionalMetric(r[it]) } ?: 0.0
                    val totalVal = totalIdx.takeIf { it in r.indices }?.let { extractOptionalMetric(r[it]) } ?: 0.0
                    if (qibVal <= 0.0 && niiVal <= 0.0 && retailVal <= 0.0 && totalVal <= 0.0) return@forEachIndexed

                    val dayMatch = Regex("Day\\s*(\\d+)", RegexOption.IGNORE_CASE).find(rawDayCell)
                    val dayLabel = dayMatch?.let { "Day ${it.groupValues[1]}" } ?: "Day ${idx + 1}"
                    val datePart = rawDayCell
                        .replace(Regex("Day\\s*\\d+\\s*[-:(]*", RegexOption.IGNORE_CASE), "")
                        .replace(")", "")
                        .trim()
                        .take(14)

                    subscriptionDays.add(
                        com.example.data.model.IpoSubscriptionDayPoint(
                            dayLabel = dayLabel,
                            dateLabel = datePart,
                            qibMultiple = qibVal.coerceAtLeast(0.0),
                            niiMultiple = niiVal.coerceAtLeast(0.0),
                            retailMultiple = retailVal.coerceAtLeast(0.0),
                            totalMultiple = totalVal.coerceAtLeast(0.0)
                        )
                    )
                }
            }
            // Case 3: Key-value IPO details, KPIs & subscription tables
            else {
                rows.forEach { r ->
                    if (r.size >= 2) {
                        val k = r[0].lowercase()
                        val v = r[1]
                        if (v.isNotBlank() && v.length < 90) {
                            when {
                                k.contains("price band") || k.contains("issue price") || k.contains("cut-off price") || k.contains("cut off price") -> {
                                    if (priceBand.isBlank() || IpoPricingMath.parsePriceBand(v).isUsable) {
                                        priceBand = v
                                    }
                                    keyFacts.add("${r[0]}: $v")
                                }
                                k.contains("floor price") -> {
                                    floorPriceHint = extractFirstSignedNumber(v)
                                    keyFacts.add("${r[0]}: $v")
                                }
                                k.contains("cap price") -> {
                                    capPriceHint = extractFirstSignedNumber(v)
                                    keyFacts.add("${r[0]}: $v")
                                }
                                (k == "gmp" || k.contains("grey market premium") || k.contains("latest gmp")) && detailGmpInr == null -> {
                                    detailGmpInr = IpoPricingMath.extractSignedRupeeNumber(v)
                                    keyFacts.add("${r[0]}: $v")
                                }
                                (k.contains("lot size") || k.contains("market lot")) && lotSize == 0 -> {
                                    lotSize = Regex("(\\d+)").find(v.replace(",", ""))?.groupValues?.get(1)?.toIntOrNull() ?: 0
                                    keyFacts.add("Lot Size: $v")
                                }
                                k.contains("total issue size") || k == "issue size" -> { issueSize = v; keyFacts.add("Issue Size: $v") }
                                k.contains("fresh issue") || k.contains("offer for sale") -> {
                                    freshVsOfs = if (freshVsOfs.isBlank()) "${r[0]}: $v" else "$freshVsOfs | ${r[0]}: $v"
                                    keyFacts.add("${r[0]}: $v")
                                }
                                k == "qib" || k.contains("qualified institutional") -> qibSub = v
                                k == "nii" || k.contains("non-institutional") -> niiSub = v
                                k == "rii" || k.contains("retail") -> retailSub = v
                                k == "total" && v.contains("x", true) -> totalSub = v
                                k.contains("p/e") || k == "pe" || k.contains("pe ratio") -> {
                                    if (ipoPeRatio == null) ipoPeRatio = extractOptionalMetric(v)
                                    keyFacts.add("${r[0]}: $v")
                                }
                                k.contains("roe") || k.contains("ronw") -> {
                                    if (ipoRoePercent == null) ipoRoePercent = extractOptionalMetric(v)
                                    keyFacts.add("${r[0]}: $v")
                                }
                                k.contains("debt/equity") || k.contains("debt to equity") || k.contains("debt-to-equity") -> {
                                    if (ipoDebtToEquity == null) ipoDebtToEquity = extractOptionalMetric(v)
                                    keyFacts.add("${r[0]}: $v")
                                }
                                k.contains("roce") || k.contains("debt") || k.contains("promoter") -> {
                                    keyFacts.add("${r[0]}: $v")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Order chronological oldest -> newest (InvestorGain often lists newest first)
        val orderedYearly = yearly.distinctBy { it.periodLabel }.sortedBy { financialPeriodSortKey(it.periodLabel) }.takeLast(4)
        val orderedQuarterly = quarterly.distinctBy { it.periodLabel }.sortedBy { financialPeriodSortKey(it.periodLabel) }.takeLast(4)
        val dedupedPeers = peerRows.distinctBy { normalizeCompanyKey(it.companyName) }.take(6)

        val orderedSubDays = subscriptionDays
            .distinctBy { it.dayLabel }
            .sortedBy { Regex("(\\d+)").find(it.dayLabel)?.groupValues?.get(1)?.toIntOrNull() ?: 99 }
            .take(6)

        val resolvedBand = IpoPricingMath.parsePriceBand(priceBand, minHint = floorPriceHint, maxHint = capPriceHint).let { parsed ->
            if (parsed.isUsable) parsed else IpoPricingMath.extractPriceBandFromTexts(keyFacts)
        }

        val orderedGmpRaw = rawGmpPoints
            .distinctBy { it.second.dateLabel }
            .sortedBy { it.first }
            .map { it.second }
            .takeLast(12)
        val orderedGmpWithDeltas = IpoPricingMath.backfillGmpTrendPoints(orderedGmpRaw, resolvedBand.upperPriceInr)

        return InvestorGainDetailSnapshot(
            ipoName = ipoName,
            detailUrl = url,
            priceBand = if (resolvedBand.isUsable) resolvedBand.displayBand else priceBand,
            lowerPriceInr = resolvedBand.lowerPriceInr,
            upperPriceInr = resolvedBand.upperPriceInr,
            lotSize = lotSize,
            issueSize = issueSize,
            freshVsOfs = freshVsOfs,
            qibSub = qibSub,
            niiSub = niiSub,
            retailSub = retailSub,
            totalSub = totalSub,
            gmpInr = detailGmpInr ?: orderedGmpWithDeltas.lastOrNull()?.gmpInr,
            yearlyFinancials = orderedYearly,
            quarterlyFinancials = orderedQuarterly,
            peerComparisons = dedupedPeers,
            subscriptionHistory = orderedSubDays,
            gmpDailyTrend = orderedGmpWithDeltas,
            ipoPeRatio = ipoPeRatio,
            ipoRoePercent = ipoRoePercent,
            ipoDebtToEquity = ipoDebtToEquity,
            rawFinancialSummary = financialNotes.joinToString(" | "),
            rawKeyFacts = keyFacts.distinct().take(12).joinToString(" | ")
        )
    }

    private fun formatShortDayLabel(rawDate: String, isoDate: String): String {
        if (isoDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            return try {
                val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_TZ }.parse(isoDate)
                if (parsed != null) {
                    SimpleDateFormat("dd MMM", Locale.US).apply { timeZone = IST_TZ }.format(parsed)
                } else {
                    rawDate.take(10)
                }
            } catch (_: Exception) {
                rawDate.take(10)
            }
        }
        return rawDate.replace(Regex(",?\\s*20\\d{2}"), "").trim().take(10)
    }

    private fun extractOptionalMetric(raw: String): Double? {
        val cleaned = raw.trim()
        if (cleaned.isBlank() || cleaned == "-" || cleaned == "--" || cleaned.equals("N/A", true) || cleaned.equals("NA", true)) {
            return null
        }
        val m = Regex("(-?\\d+(?:\\.\\d+)?)").find(cleaned.replace(",", "")) ?: return null
        return m.groupValues[1].toDoubleOrNull()
    }

    private fun normalizeFinancialPeriodLabel(raw: String): Pair<String, Boolean> {
        val cleaned = raw.trim()
        val yearMatch = Regex("(20\\d{2})").find(cleaned)?.groupValues?.get(1)
        val shortYr = yearMatch?.takeLast(2) ?: ""
        val lower = cleaned.lowercase()
        return when {
            lower.contains("mar") && shortYr.isNotBlank() -> "FY$shortYr" to true
            Regex("^fy\\s?\\d{2,4}$", RegexOption.IGNORE_CASE).matches(cleaned) -> {
                val digits = cleaned.replace(Regex("[^0-9]"), "").takeLast(2)
                "FY$digits" to true
            }
            lower.contains("jun") && shortYr.isNotBlank() -> {
                val fy = (shortYr.toIntOrNull() ?: 0) + 1
                String.format(Locale.US, "Q1 FY%02d", fy % 100) to false
            }
            lower.contains("sep") && shortYr.isNotBlank() -> {
                val fy = (shortYr.toIntOrNull() ?: 0) + 1
                String.format(Locale.US, "6M FY%02d", fy % 100) to false
            }
            lower.contains("dec") && shortYr.isNotBlank() -> {
                val fy = (shortYr.toIntOrNull() ?: 0) + 1
                String.format(Locale.US, "9M FY%02d", fy % 100) to false
            }
            lower.contains("q1") || lower.contains("q2") || lower.contains("q3") || lower.contains("q4") ||
                lower.contains("6m") || lower.contains("9m") || lower.contains("3m") -> cleaned.take(10) to false
            else -> cleaned.take(10) to true
        }
    }

    private fun financialPeriodSortKey(label: String): Int {
        val yr = Regex("(\\d{2})$").find(label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val sub = when {
            label.startsWith("Q1", true) -> 1
            label.startsWith("Q2", true) || label.startsWith("6M", true) -> 2
            label.startsWith("Q3", true) || label.startsWith("9M", true) -> 3
            label.startsWith("Q4", true) || label.startsWith("FY", true) -> 4
            else -> 5
        }
        return yr * 10 + sub
    }

    private fun firstNonBlankField(obj: JSONObject, keys: List<String>): String {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val v = obj.optString(k, "").trim()
                if (v.isNotBlank() && v != "null") return v
            }
        }
        return ""
    }

    private fun extractCompanyNameFromInvestorGainCell(rawCell: String): Triple<String, String, String> {
        val href = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(rawCell)?.groupValues?.get(1).orEmpty()
        // If anchor text exists, use it cleanly
        val anchorText = Regex("""<a[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(rawCell)?.groupValues?.get(1)?.let { cleanHtml(it) }.orEmpty()

        val fullClean = cleanHtml(rawCell)
        val fullWordBadges = listOf("Closing Today", "Upcoming", "Listed", "Open", "Close")
        val shortCodeBadges = listOf("CT", "O", "U", "L")
        var detectedBadge = ""
        val afterAnchor = if (anchorText.isNotBlank()) fullClean.replace(anchorText, "").trim() else ""
        for (kw in fullWordBadges) {
            val regex = Regex("""\b${Regex.escape(kw)}\b""", RegexOption.IGNORE_CASE)
            if (regex.containsMatchIn(afterAnchor) || regex.containsMatchIn(fullClean)) {
                detectedBadge = kw
                break
            }
        }
        if (detectedBadge.isEmpty() && afterAnchor.isNotBlank()) {
            for (code in shortCodeBadges) {
                val regex = Regex("""\b${Regex.escape(code)}\b""")
                if (regex.containsMatchIn(afterAnchor)) {
                    detectedBadge = code
                    break
                }
            }
        }

        val name = (anchorText.ifBlank { fullClean })
            .replace(Regex("\\b(Closing Today|Upcoming|Listed|Open|Close|IPO GMP)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return Triple(name, detectedBadge, href)
    }

    private fun mapInvestorGainStatus(raw: String): String {
        val u = raw.trim().uppercase()
        return when {
            u == "O" || u == "CT" || u.contains("OPEN") || u.contains("CLOSING TODAY") || u.contains("LIVE") -> "OPEN"
            u == "U" || u.contains("UPCOMING") || u.contains("ANNOUNCE") -> "UPCOMING"
            u == "L" || u.contains("LISTED") -> "LISTED"
            u == "C" || u.contains("CLOSE") -> "CLOSED"
            u.contains("DRHP") || u.contains("FILED") -> "DRHP"
            else -> ""
        }
    }

    private fun extractLastNumber(raw: String): Double? {
        val matches = Regex("(\\d[\\d,]*(?:\\.\\d+)?)").findAll(raw).toList()
        return matches.lastOrNull()?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    }

    private fun extractFirstSignedNumber(raw: String): Double? {
        val clean = raw
            .replace("&#8377;", "₹")
            .replace(",", "")
            .replace(Regex("(₹|Rs\\.?|INR)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("([+-])\\s+(\\d)"), "$1$2")
        return Regex("([+-]?\\d+(?:\\.\\d+)?)").find(clean)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    fun normalizeCompanyKey(name: String): String {
        return name.lowercase()
            .replace(Regex("\\b(ipo|ltd|limited|india|private|pvt|sme|bse|nse|mainboard)\\b"), "")
            .replace(Regex("[^a-z0-9]"), "")
            .trim()
    }

    private fun parseRssXml(
        xml: String,
        nowMs: Long,
        maxAgeHours: Long
    ): List<NewsCitation> {
        val results = mutableListOf<NewsCitation>()
        val cutoffMs = nowMs - (maxAgeHours * 3_600_000L)
        val maxFutureSkewMs = nowMs + (12L * 3_600_000L)

        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var eventType = parser.eventType
            var insideItem = false
            var title = ""
            var link = ""
            var description = ""
            var pubDate = ""
            var source = ""

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name.lowercase()) {
                            "item" -> {
                                insideItem = true
                                title = ""
                                link = ""
                                description = ""
                                pubDate = ""
                                source = ""
                            }
                            "title" -> if (insideItem) title = safeNextText(parser)
                            "link" -> if (insideItem) link = safeNextText(parser)
                            "description" -> if (insideItem) description = safeNextText(parser)
                            "pubdate" -> if (insideItem) pubDate = safeNextText(parser)
                            "source" -> if (insideItem) source = safeNextText(parser)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("item", ignoreCase = true) && insideItem) {
                            insideItem = false
                            val pubMs = parseRfc2822ToMillis(pubDate)
                            // Strict client-side recency filter: drop undated or stale articles!
                            if (pubMs == null || pubMs < cutoffMs || pubMs > maxFutureSkewMs) {
                                eventType = parser.next()
                                continue
                            }

                            val cleanTitle = cleanHtml(title)
                            val inferredSource = source.ifBlank {
                                cleanTitle.substringAfterLast(" - ", "Market News")
                            }
                            val strippedTitle = cleanTitle.substringBeforeLast(" - ").ifBlank { cleanTitle }
                            val cleanSnippet = cleanHtml(description)
                                .replace(strippedTitle, "")
                                .trim()
                                .take(240)

                            if (strippedTitle.isNotBlank() && link.isNotBlank()) {
                                results.add(
                                    NewsCitation(
                                        title = strippedTitle,
                                        source = inferredSource.take(48),
                                        url = link.trim(),
                                        snippet = cleanSnippet,
                                        publishedAt = formatFreshTimestamp(pubMs, nowMs),
                                        publishedAtMs = pubMs
                                    )
                                )
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            Log.w(TAG, "RSS parse warning: ${e.message}")
        }
        return results
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            parser.nextText() ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun cleanHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#8377;", "₹")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
