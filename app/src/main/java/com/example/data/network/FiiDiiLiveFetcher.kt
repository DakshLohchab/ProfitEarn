package com.example.data.network

import android.util.Log
import com.example.data.model.NewsCitation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class FiiDiiDailyRow(
    val dateIso: String,
    val dateDisplay: String,
    val fiiBuyCrores: Double = 0.0,
    val fiiSellCrores: Double = 0.0,
    val fiiNetCrores: Double,
    val diiBuyCrores: Double = 0.0,
    val diiSellCrores: Double = 0.0,
    val diiNetCrores: Double,
    val sourceName: String,
    val sourceUrl: String
)

data class FiiDiiLiveData(
    val dailyRows: List<FiiDiiDailyRow>,
    val monthlyOverride: FiiDiiDailyRow? = null,
    val sourcesUsed: List<NewsCitation> = emptyList()
)

/**
 * Fetches live Indian FII/FPI & DII provisional cash segment flows (in ₹ Crores) automatically
 * across multiple public institutional endpoints:
 * 1) Official NSE India JSON API (`fiidiiTradeReact`) with session CookieJar
 * 2) Moneycontrol FII/DII Cash Activity daily & MTD table
 * 3) Groww FII/DII Next.js hydration payload & HTML table
 * 4) NiftyTrader / 5paisa FII/DII multi-day cash history
 */
class FiiDiiLiveFetcher(
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    companion object {
        private const val TAG = "FiiDiiLiveFetcher"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        const val NSE_FII_PAGE = "https://www.nseindia.com/reports/fii-dii"
        const val NSE_FII_API = "https://www.nseindia.com/api/fiidiiTradeReact"
        const val MONEYCONTROL_FII_URL = "https://www.moneycontrol.com/stocks/marketstats/fii_dii_activity/index.php"
        const val GROWW_FII_URL = "https://groww.in/fii-dii-data"
        const val NIFTYTRADER_FII_URL = "https://www.niftytrader.in/fii-dii-data"
        const val FIVEPAISA_FII_URL = "https://www.5paisa.com/share-market-today/fii-dii"

        private val IST_TZ: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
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

    suspend fun fetchLiveFiiDiiData(): FiiDiiLiveData = coroutineScope {
        val refYear = LiveDataFetcher.currentIstYear()

        val nseDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) { fetchNseOfficialDaily(refYear) }
        }
        val mcDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) { fetchHtmlOrNextDataPage("Moneycontrol FII/DII", MONEYCONTROL_FII_URL, refYear) }
                ?: (emptyList<FiiDiiDailyRow>() to null)
        }
        val growwDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) { fetchHtmlOrNextDataPage("Groww FII/DII", GROWW_FII_URL, refYear) }
                ?: (emptyList<FiiDiiDailyRow>() to null)
        }
        val ntDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) { fetchHtmlOrNextDataPage("NiftyTrader FII/DII", NIFTYTRADER_FII_URL, refYear) }
                ?: (emptyList<FiiDiiDailyRow>() to null)
        }
        val fpDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) { fetchHtmlOrNextDataPage("5paisa FII/DII", FIVEPAISA_FII_URL, refYear) }
                ?: (emptyList<FiiDiiDailyRow>() to null)
        }

        val nseRow = nseDeferred.await()
        val (mcRows, mcMonth) = mcDeferred.await()
        val (growwRows, growwMonth) = growwDeferred.await()
        val (ntRows, ntMonth) = ntDeferred.await()
        val (fpRows, fpMonth) = fpDeferred.await()

        // Merge rows in priority order: NSE Official -> Moneycontrol -> Groww -> NiftyTrader -> 5paisa
        val mergedByIso = LinkedHashMap<String, FiiDiiDailyRow>()
        val allOrdered = buildList {
            if (nseRow != null) add(nseRow)
            addAll(mcRows)
            addAll(growwRows)
            addAll(ntRows)
            addAll(fpRows)
        }
        for (row in allOrdered) {
            if (row.fiiNetCrores == 0.0 && row.diiNetCrores == 0.0) continue
            val key = row.dateIso.ifBlank { row.dateDisplay }
            if (key.isBlank()) continue
            if (!mergedByIso.containsKey(key)) {
                mergedByIso[key] = row
            }
        }

        val sortedDaily = mergedByIso.values
            .sortedByDescending { it.dateIso }
            .take(31)

        val monthlyOverride = mcMonth ?: growwMonth ?: ntMonth ?: fpMonth

        val todayDisp = LiveDataFetcher.todayIstDisplay()
        val sourcesUsed = buildList {
            if (nseRow != null) {
                add(
                    NewsCitation(
                        title = "NSE India Official FII/DII Cash Activity (${nseRow.dateDisplay})",
                        source = "NSE India",
                        url = NSE_FII_PAGE,
                        snippet = String.format(
                            Locale.US,
                            "FII Net: %+,.2f Cr | DII Net: %+,.2f Cr",
                            nseRow.fiiNetCrores,
                            nseRow.diiNetCrores
                        ),
                        publishedAt = nseRow.dateDisplay,
                        publishedAtMs = System.currentTimeMillis()
                    )
                )
            }
            if (mcRows.isNotEmpty()) {
                add(
                    NewsCitation(
                        title = "Moneycontrol FII & DII Cash Trading Activity",
                        source = "Moneycontrol",
                        url = MONEYCONTROL_FII_URL,
                        publishedAt = todayDisp,
                        publishedAtMs = System.currentTimeMillis()
                    )
                )
            }
            if (growwRows.isNotEmpty()) {
                add(
                    NewsCitation(
                        title = "Groww FII & DII Daily & Monthly Flows",
                        source = "Groww",
                        url = GROWW_FII_URL,
                        publishedAt = todayDisp,
                        publishedAtMs = System.currentTimeMillis()
                    )
                )
            }
            if (ntRows.isNotEmpty()) {
                add(
                    NewsCitation(
                        title = "NiftyTrader Institutional FII/DII Statistics",
                        source = "NiftyTrader",
                        url = NIFTYTRADER_FII_URL,
                        publishedAt = todayDisp,
                        publishedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }

        Log.i(
            TAG,
            "Live FII/DII fetch complete: ${sortedDaily.size} daily sessions (NSE=${nseRow != null}, MC=${mcRows.size}, Groww=${growwRows.size}, NT=${ntRows.size}, 5P=${fpRows.size})"
        )

        FiiDiiLiveData(
            dailyRows = sortedDaily,
            monthlyOverride = monthlyOverride,
            sourcesUsed = sourcesUsed
        )
    }

    /**
     * Tier 1: Official NSE India `fiidiiTradeReact` JSON API using an ephemeral CookieJar.
     */
    private fun fetchNseOfficialDaily(refYear: Int): FiiDiiDailyRow? {
        return try {
            val nseClient = baseClient.newBuilder()
                .cookieJar(InMemoryCookieJar())
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()

            // Step 1: Prime session cookies on NSE reports page
            val seedReq = Request.Builder()
                .url(NSE_FII_PAGE)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            nseClient.newCall(seedReq).execute().use { it.body?.close() }

            // Step 2: Query live FII/DII JSON endpoint
            val apiReq = Request.Builder()
                .url(NSE_FII_API)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", NSE_FII_PAGE)
                .header("X-Requested-With", "XMLHttpRequest")
                .build()

            nseClient.newCall(apiReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "NSE fiidiiTradeReact returned HTTP ${resp.code}")
                    return null
                }
                val body = resp.body?.string()?.trim() ?: return null
                if (!body.startsWith("[")) return null
                val arr = JSONArray(body)
                var dateRaw = ""
                var fiiBuy = 0.0
                var fiiSell = 0.0
                var fiiNet = 0.0
                var diiBuy = 0.0
                var diiSell = 0.0
                var diiNet = 0.0
                var foundFii = false
                var foundDii = false

                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val cat = obj.optString("category", "").uppercase()
                    val d = obj.optString("date", "").trim()
                    if (d.isNotBlank() && dateRaw.isBlank()) dateRaw = d
                    val buy = parseSignedCrores(obj.optString("buyValue", "")) ?: 0.0
                    val sell = parseSignedCrores(obj.optString("sellValue", "")) ?: 0.0
                    val net = parseSignedCrores(obj.optString("netValue", "")) ?: (buy - sell)

                    if (cat.contains("FII") || cat.contains("FPI")) {
                        fiiBuy = buy
                        fiiSell = sell
                        fiiNet = net
                        foundFii = true
                    } else if (cat.contains("DII")) {
                        diiBuy = buy
                        diiSell = sell
                        diiNet = net
                        foundDii = true
                    }
                }

                if (!foundFii && !foundDii) return null
                val dateIso = LiveDataFetcher.parseFlexibleIndianDateToIso(dateRaw, refYear)
                    ?: LiveDataFetcher.todayIstIso()
                val dateDisp = formatIsoToDisplay(dateIso, dateRaw)
                FiiDiiDailyRow(
                    dateIso = dateIso,
                    dateDisplay = dateDisp,
                    fiiBuyCrores = fiiBuy,
                    fiiSellCrores = fiiSell,
                    fiiNetCrores = fiiNet,
                    diiBuyCrores = diiBuy,
                    diiSellCrores = diiSell,
                    diiNetCrores = diiNet,
                    sourceName = "NSE India",
                    sourceUrl = NSE_FII_PAGE
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "NSE fiidiiTradeReact fetch failed: ${e.message}")
            null
        }
    }

    /**
     * Tier 2: Fetches public Indian FII/DII portal HTML and parses both Next.js `__NEXT_DATA__`
     * JSON payloads and server-rendered HTML `<table>` rows.
     */
    private suspend fun fetchHtmlOrNextDataPage(
        sourceName: String,
        url: String,
        refYear: Int
    ): Pair<List<FiiDiiDailyRow>, FiiDiiDailyRow?> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val html = baseClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList<FiiDiiDailyRow>() to null
                resp.body?.string() ?: return@withContext emptyList<FiiDiiDailyRow>() to null
            }

            val rows = mutableListOf<FiiDiiDailyRow>()
            var monthlyRow: FiiDiiDailyRow? = null

            // 1. Try __NEXT_DATA__ JSON payload (used by Groww, NiftyTrader, 5paisa)
            val nextDataMatch = Regex(
                """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            ).find(html)
            if (nextDataMatch != null) {
                val jsonStr = nextDataMatch.groupValues[1].trim()
                if (jsonStr.startsWith("{")) {
                    val root = runCatching { JSONObject(jsonStr) }.getOrNull()
                    if (root != null) {
                        extractFiiRowsFromJsonTree(root, sourceName, url, refYear, rows)
                    }
                }
            }

            // 2. Parse HTML <table> elements (used by Moneycontrol, 5paisa, Groww SSR, etc.)
            if (rows.isEmpty()) {
                val (tableRows, tableMonth) = parseFiiDiiHtmlTables(html, sourceName, url, refYear)
                rows.addAll(tableRows)
                if (monthlyRow == null) monthlyRow = tableMonth
            }

            rows.distinctBy { it.dateIso } to monthlyRow
        } catch (e: Exception) {
            Log.w(TAG, "FII/DII page fetch failed ($sourceName): ${e.message}")
            emptyList<FiiDiiDailyRow>() to null
        }
    }

    private fun extractFiiRowsFromJsonTree(
        node: Any?,
        sourceName: String,
        url: String,
        refYear: Int,
        out: MutableList<FiiDiiDailyRow>,
        depth: Int = 0
    ) {
        if (node == null || depth > 8 || out.size >= 40) return
        when (node) {
            is JSONObject -> {
                // Check if this object looks like a daily FII/DII cash row
                val fiiNet = firstDoubleByKeys(
                    node,
                    listOf("fiiNet", "fii_net", "fiiNetValue", "fiiCashNet", "fii_cash_net", "netFii", "fiiNetPurchaseSales")
                )
                val diiNet = firstDoubleByKeys(
                    node,
                    listOf("diiNet", "dii_net", "diiNetValue", "diiCashNet", "dii_cash_net", "netDii", "diiNetPurchaseSales")
                )
                val dateStr = firstStringByKeys(
                    node,
                    listOf("date", "tradeDate", "trade_date", "createdAt", "tradingDate", "dt", "period")
                )
                if ((fiiNet != null || diiNet != null) && dateStr.isNotBlank()) {
                    val iso = LiveDataFetcher.parseFlexibleIndianDateToIso(dateStr, refYear)
                    if (iso != null) {
                        val fiiBuy = firstDoubleByKeys(node, listOf("fiiBuy", "fii_buy", "fiiGrossBuy", "fii_gross_buy")) ?: 0.0
                        val fiiSell = firstDoubleByKeys(node, listOf("fiiSell", "fii_sell", "fiiGrossSell", "fii_gross_sell")) ?: 0.0
                        val diiBuy = firstDoubleByKeys(node, listOf("diiBuy", "dii_buy", "diiGrossBuy", "dii_gross_buy")) ?: 0.0
                        val diiSell = firstDoubleByKeys(node, listOf("diiSell", "dii_sell", "diiGrossSell", "dii_gross_sell")) ?: 0.0
                        out.add(
                            FiiDiiDailyRow(
                                dateIso = iso,
                                dateDisplay = formatIsoToDisplay(iso, dateStr),
                                fiiBuyCrores = fiiBuy,
                                fiiSellCrores = fiiSell,
                                fiiNetCrores = fiiNet ?: 0.0,
                                diiBuyCrores = diiBuy,
                                diiSellCrores = diiSell,
                                diiNetCrores = diiNet ?: 0.0,
                                sourceName = sourceName,
                                sourceUrl = url
                            )
                        )
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    extractFiiRowsFromJsonTree(node.opt(k), sourceName, url, refYear, out, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until minOf(node.length(), 60)) {
                    extractFiiRowsFromJsonTree(node.opt(i), sourceName, url, refYear, out, depth + 1)
                }
            }
        }
    }

    private fun parseFiiDiiHtmlTables(
        html: String,
        sourceName: String,
        url: String,
        refYear: Int
    ): Pair<List<FiiDiiDailyRow>, FiiDiiDailyRow?> {
        val dailyRows = mutableListOf<FiiDiiDailyRow>()
        var monthlyRow: FiiDiiDailyRow? = null

        val tableRegex = Regex("<table[^>]*>(.*?)</table>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val trRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val cellRegex = Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        for (tableMatch in tableRegex.findAll(html)) {
            val tableHtml = tableMatch.groupValues[1]
            val lowerTable = tableHtml.lowercase()
            if (!lowerTable.contains("fii") || !lowerTable.contains("dii")) continue

            val rows = trRegex.findAll(tableHtml).map { tr ->
                cellRegex.findAll(tr.groupValues[1]).map { cleanHtml(it.groupValues[1]) }.toList()
            }.filter { it.size >= 3 }.toList()

            if (rows.size < 2) continue

            val headerText = rows.take(2).flatten().joinToString(" ").lowercase()
            val isTwoColNetLayout = headerText.contains("fii") &&
                headerText.contains("dii") &&
                headerText.contains("net") &&
                !headerText.contains("buy") &&
                !headerText.contains("sell") &&
                rows.firstOrNull()?.size == 3

            // Detect column layout:
            // Format A (Moneycontrol / 7 columns): Date | FII Buy | FII Sell | FII Net | DII Buy | DII Sell | DII Net
            // Format B (Compact / 3 columns): Date | FII Net | DII Net
            for (cells in rows) {
                val firstCell = cells[0].trim()
                if (firstCell.isBlank()) continue
                val lowerFirst = firstCell.lowercase()
                if (lowerFirst.contains("date") || lowerFirst.contains("gross") || lowerFirst == "fii") continue

                val isMtdRow = lowerFirst.contains("month") || lowerFirst.contains("till date") || lowerFirst == "total"

                val parsedNums = cells.drop(1).map { parseSignedCrores(it) }
                var fiiBuy = 0.0
                var fiiSell = 0.0
                var fiiNet: Double? = null
                var diiBuy = 0.0
                var diiSell = 0.0
                var diiNet: Double? = null

                if (cells.size >= 7 && parsedNums[2] != null && parsedNums[5] != null) {
                    fiiBuy = parsedNums[0] ?: 0.0
                    fiiSell = parsedNums[1] ?: 0.0
                    fiiNet = parsedNums[2]
                    diiBuy = parsedNums[3] ?: 0.0
                    diiSell = parsedNums[4] ?: 0.0
                    diiNet = parsedNums[5]
                } else if (isTwoColNetLayout && cells.size == 3 && parsedNums[0] != null && parsedNums[1] != null) {
                    fiiNet = parsedNums[0]
                    diiNet = parsedNums[1]
                } else if (cells.size >= 5) {
                    val nonNulls = parsedNums.filterNotNull()
                    if (nonNulls.size >= 6) {
                        fiiBuy = nonNulls[0]
                        fiiSell = nonNulls[1]
                        fiiNet = nonNulls[2]
                        diiBuy = nonNulls[3]
                        diiSell = nonNulls[4]
                        diiNet = nonNulls[5]
                    } else if (isTwoColNetLayout && nonNulls.size >= 2) {
                        fiiNet = nonNulls[0]
                        diiNet = nonNulls[1]
                    }
                }

                if (fiiNet == null || diiNet == null) continue

                if (isMtdRow) {
                    if (monthlyRow == null) {
                        monthlyRow = FiiDiiDailyRow(
                            dateIso = LiveDataFetcher.todayIstIso(),
                            dateDisplay = "Month-to-Date",
                            fiiBuyCrores = fiiBuy,
                            fiiSellCrores = fiiSell,
                            fiiNetCrores = fiiNet,
                            diiBuyCrores = diiBuy,
                            diiSellCrores = diiSell,
                            diiNetCrores = diiNet,
                            sourceName = sourceName,
                            sourceUrl = url
                        )
                    }
                    continue
                }

                val iso = LiveDataFetcher.parseFlexibleIndianDateToIso(firstCell, refYear) ?: continue
                dailyRows.add(
                    FiiDiiDailyRow(
                        dateIso = iso,
                        dateDisplay = formatIsoToDisplay(iso, firstCell),
                        fiiBuyCrores = fiiBuy,
                        fiiSellCrores = fiiSell,
                        fiiNetCrores = fiiNet,
                        diiBuyCrores = diiBuy,
                        diiSellCrores = diiSell,
                        diiNetCrores = diiNet,
                        sourceName = sourceName,
                        sourceUrl = url
                    )
                )
            }

            if (dailyRows.isNotEmpty()) break
        }

        return dailyRows to monthlyRow
    }

    private fun firstDoubleByKeys(obj: JSONObject, keys: List<String>): Double? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val raw = obj.opt(k)
                when (raw) {
                    is Number -> {
                        val d = raw.toDouble()
                        if (!d.isNaN() && !d.isInfinite()) return d
                    }
                    is String -> parseSignedCrores(raw)?.let { return it }
                }
            }
        }
        return null
    }

    private fun firstStringByKeys(obj: JSONObject, keys: List<String>): String {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val s = obj.optString(k, "").trim()
                if (s.isNotBlank() && s != "null") return s
            }
        }
        return ""
    }

    private fun parseSignedCrores(raw: String): Double? {
        val cleaned = raw
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Cr", "", ignoreCase = true)
            .replace(",", "")
            .replace("−", "-")
            .replace("–", "-")
            .trim()
        if (cleaned.isBlank() || cleaned == "-" || cleaned == "--" || cleaned.equals("N/A", true)) return null
        // Support accounting negative format "(1234.56)" -> -1234.56
        val negParen = Regex("^\\(([\\d.]+)\\)$").find(cleaned)
        if (negParen != null) {
            return negParen.groupValues[1].toDoubleOrNull()?.let { -it }
        }
        return Regex("([+-]?\\d+(?:\\.\\d+)?)").find(cleaned)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun formatIsoToDisplay(iso: String, fallback: String): String {
        return try {
            val inSdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_TZ }
            val outSdf = SimpleDateFormat("dd MMM yyyy", Locale.US).apply { timeZone = IST_TZ }
            val d: Date = inSdf.parse(iso) ?: return fallback
            outSdf.format(d)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun cleanHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&nbsp;", " ")
            .replace("&#8377;", "₹")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
