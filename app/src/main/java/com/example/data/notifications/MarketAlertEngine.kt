package com.example.data.notifications

import android.content.Context
import android.util.Log
import com.example.data.model.FiiDiiRadarSnapshot
import com.example.data.model.FlowTimeframe
import com.example.data.model.IpoIssue
import com.example.data.network.FiiDiiDailyRow
import com.example.data.network.FiiDiiLiveFetcher
import com.example.data.network.InvestorGainIpoRecord
import com.example.data.network.LiveDataFetcher
import com.example.data.preferences.AlertHistoryItem
import com.example.data.preferences.AlertPreferences
import com.example.data.preferences.AlertSettings
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs

data class AlertEvaluationSummary(
    val ipoAlertsSent: Int,
    val fiiAlertsSent: Int,
    val permissionGranted: Boolean
) {
    val totalSent: Int get() = ipoAlertsSent + fiiAlertsSent
}

object MarketAlertEngine {
    private const val TAG = "MarketAlertEngine"

    /**
     * Full live check executed by WorkManager in the background or when the user taps
     * "Scan Live Alerts Now" in the Alerts Center.
     */
    suspend fun evaluateLiveNetworkAlerts(
        context: Context,
        forceIncludeAlreadyNotifiedToday: Boolean = false
    ): AlertEvaluationSummary = coroutineScope {
        val prefs = AlertPreferences(context)
        val settings = prefs.getSettingsSnapshot()
        if (!settings.anyAlertsEnabled) {
            return@coroutineScope AlertEvaluationSummary(
                ipoAlertsSent = 0,
                fiiAlertsSent = 0,
                permissionGranted = ProfitEarnNotificationHelper.hasNotificationPermission(context)
            )
        }

        val fetcher = LiveDataFetcher()
        val fiiFetcher = FiiDiiLiveFetcher()

        val igDeferred = async {
            if (settings.ipoOpenAlertsEnabled || settings.ipoCloseAlertsEnabled) {
                withTimeoutOrNull(16_000L) { fetcher.fetchInvestorGainLiveIpos() }.orEmpty()
            } else {
                emptyList()
            }
        }
        val fiiDeferred = async {
            if (settings.fiiFlowAlertsEnabled) {
                withTimeoutOrNull(14_000L) { fiiFetcher.fetchLiveFiiDiiData().dailyRows.firstOrNull() }
            } else {
                null
            }
        }

        val igRecords = igDeferred.await()
        val latestFiiRow = fiiDeferred.await()

        val ipoCount = evaluateInvestorGainRecords(
            context = context,
            prefs = prefs,
            settings = settings,
            records = igRecords,
            fetcher = fetcher,
            ignoreDedup = forceIncludeAlreadyNotifiedToday
        )
        val fiiCount = evaluateFiiRow(
            context = context,
            prefs = prefs,
            settings = settings,
            latestRow = latestFiiRow,
            ignoreDedup = forceIncludeAlreadyNotifiedToday
        )

        Log.i(TAG, "Alert evaluation complete: ipoAlerts=$ipoCount, fiiAlerts=$fiiCount")
        AlertEvaluationSummary(
            ipoAlertsSent = ipoCount,
            fiiAlertsSent = fiiCount,
            permissionGranted = ProfitEarnNotificationHelper.hasNotificationPermission(context)
        )
    }

    /**
     * Lightweight foreground check using already-loaded IPO feed cards (zero extra network calls).
     */
    suspend fun evaluateLoadedIpoIssues(
        context: Context,
        issues: List<IpoIssue>
    ): Int {
        if (issues.isEmpty()) return 0
        val prefs = AlertPreferences(context)
        val settings = prefs.getSettingsSnapshot()
        if (!settings.ipoOpenAlertsEnabled && !settings.ipoCloseAlertsEnabled) return 0

        val fetcher = LiveDataFetcher()
        val pseudoRecords = issues.map { issue ->
            InvestorGainIpoRecord(
                id = issue.id,
                companyName = issue.companyName,
                boardType = issue.boardType,
                rawStatus = issue.status.name,
                openDateDisplay = issue.openDate,
                closeDateDisplay = issue.closeDate,
                listingDateDisplay = issue.listingDateIso,
                openDateIso = issue.openDateIso,
                closeDateIso = issue.closeDateIso,
                listingDateIso = issue.listingDateIso,
                priceBandText = issue.priceBandInr,
                upperPriceInr = issue.upperPriceInr,
                lotSize = issue.lotSize,
                minRetailInr = issue.minRetailInvestmentInr,
                issueSizeText = issue.issueSizeSummary,
                gmpText = issue.gmpRupeesText,
                gmpPercent = issue.gmpPercentEstimate,
                estListingText = "",
                subTotalText = issue.totalSub,
                detailUrl = issue.detailUrl
            )
        }
        return evaluateInvestorGainRecords(
            context = context,
            prefs = prefs,
            settings = settings,
            records = pseudoRecords,
            fetcher = fetcher,
            ignoreDedup = false
        )
    }

    /**
     * Lightweight foreground check using already-loaded FII/DII Radar snapshot.
     */
    suspend fun evaluateLoadedFiiSnapshot(
        context: Context,
        snapshot: FiiDiiRadarSnapshot
    ): Int {
        val daily = snapshot.periods.firstOrNull { it.timeframe == FlowTimeframe.DAILY } ?: return 0
        if (!daily.hasPublishedNumbers) return 0
        val prefs = AlertPreferences(context)
        val settings = prefs.getSettingsSnapshot()
        if (!settings.fiiFlowAlertsEnabled) return 0

        val todayIso = LiveDataFetcher.todayIstIso()
        val dateIso = LiveDataFetcher.parseFlexibleIndianDateToIso(daily.periodLabel) ?: todayIso
        val row = FiiDiiDailyRow(
            dateIso = dateIso,
            dateDisplay = daily.periodLabel,
            fiiNetCrores = daily.fiiNetCrores,
            diiNetCrores = daily.diiNetCrores,
            sourceName = "NSE / Exchange Live",
            sourceUrl = FiiDiiLiveFetcher.NSE_FII_PAGE
        )
        return evaluateFiiRow(
            context = context,
            prefs = prefs,
            settings = settings,
            latestRow = row,
            ignoreDedup = false
        )
    }

    private suspend fun evaluateInvestorGainRecords(
        context: Context,
        prefs: AlertPreferences,
        settings: AlertSettings,
        records: List<InvestorGainIpoRecord>,
        fetcher: LiveDataFetcher,
        ignoreDedup: Boolean
    ): Int {
        if (records.isEmpty()) return 0
        val todayIso = LiveDataFetcher.todayIstIso()
        val todayDay = LiveDataFetcher.isoDateToEpochDay(todayIso) ?: return 0
        val delivered = if (ignoreDedup) emptySet() else prefs.getDeliveredEventKeys()

        val watchedKeys = settings.watchedIpoNames
            .map { fetcher.normalizeCompanyKey(it) }
            .filter { it.isNotBlank() }
            .toSet()

        val newKeys = mutableSetOf<String>()
        val historyItems = mutableListOf<AlertHistoryItem>()
        var sentCount = 0

        for (rec in records) {
            if (sentCount >= 4) break // Cap per batch so we never flood the shade
            val compKey = fetcher.normalizeCompanyKey(rec.companyName)
            if (compKey.isBlank()) continue
            if (settings.mutedIpoKeys.contains(compKey)) continue

            val isWatched = watchedKeys.any { wk ->
                wk == compKey || (wk.length >= 4 && (compKey.contains(wk) || wk.contains(compKey)))
            }
            if (settings.watchlistOnlyIpoAlerts && !isWatched) continue

            val openDay = LiveDataFetcher.isoDateToEpochDay(rec.openDateIso)
            val closeDay = LiveDataFetcher.isoDateToEpochDay(rec.closeDateIso)

            val watchTag = if (isWatched) "Watchlist IPO" else "${rec.boardType} IPO"
            val gmpInfo = rec.gmpText.takeIf { it.isNotBlank() && it != "Awaiting GMP" }?.let { " • GMP $it" }.orEmpty()
            val bandInfo = rec.priceBandText.takeIf { it.isNotBlank() && it != "TBA" }?.let { " • Band $it" }.orEmpty()
            val subInfo = rec.subTotalText.takeIf { it.isNotBlank() && it != "TBA" && it != "--" }?.let { " • Sub $it" }.orEmpty()

            // Case 1: Closing Today (Highest Urgency)
            if (settings.ipoCloseAlertsEnabled && closeDay != null && closeDay == todayDay) {
                val eventKey = "ipo_close_${todayIso}_$compKey"
                if (eventKey !in delivered) {
                    val title = "Closing Today: ${rec.companyName}"
                    val body = "$watchTag bidding closes today (${rec.closeDateDisplay.ifBlank { todayIso }})$bandInfo$subInfo$gmpInfo. Tap to review financials & verdict."
                    ProfitEarnNotificationHelper.showIpoAlert(
                        context = context,
                        notificationId = eventKey.hashCode(),
                        title = title,
                        body = body,
                        ipoName = rec.companyName
                    )
                    newKeys.add(eventKey)
                    historyItems.add(
                        AlertHistoryItem(
                            id = eventKey,
                            category = "IPO_CLOSE",
                            title = title,
                            body = body,
                            targetTab = ProfitEarnNotificationHelper.TAB_IPO_HUB,
                            targetIpoName = rec.companyName
                        )
                    )
                    sentCount++
                    continue
                }
            }

            // Case 2: Opens Today
            if (settings.ipoOpenAlertsEnabled && openDay != null && openDay == todayDay) {
                val eventKey = "ipo_open_${todayIso}_$compKey"
                if (eventKey !in delivered) {
                    val title = "IPO Opens Today: ${rec.companyName}"
                    val body = "$watchTag is now open for bidding (${rec.openDateDisplay} – ${rec.closeDateDisplay})$bandInfo$gmpInfo."
                    ProfitEarnNotificationHelper.showIpoAlert(
                        context = context,
                        notificationId = eventKey.hashCode(),
                        title = title,
                        body = body,
                        ipoName = rec.companyName
                    )
                    newKeys.add(eventKey)
                    historyItems.add(
                        AlertHistoryItem(
                            id = eventKey,
                            category = "IPO_OPEN",
                            title = title,
                            body = body,
                            targetTab = ProfitEarnNotificationHelper.TAB_IPO_HUB,
                            targetIpoName = rec.companyName
                        )
                    )
                    sentCount++
                    continue
                }
            }

            // Case 3: Opens Tomorrow (Advance Reminder)
            if (settings.ipoOpenAlertsEnabled && openDay != null && openDay == todayDay + 1L) {
                val eventKey = "ipo_tomorrow_${todayIso}_$compKey"
                if (eventKey !in delivered) {
                    val title = "Opens Tomorrow: ${rec.companyName}"
                    val body = "$watchTag opens tomorrow (${rec.openDateDisplay})$bandInfo$gmpInfo. Tap to check audited charts & lot sizing."
                    ProfitEarnNotificationHelper.showIpoAlert(
                        context = context,
                        notificationId = eventKey.hashCode(),
                        title = title,
                        body = body,
                        ipoName = rec.companyName
                    )
                    newKeys.add(eventKey)
                    historyItems.add(
                        AlertHistoryItem(
                            id = eventKey,
                            category = "IPO_OPEN",
                            title = title,
                            body = body,
                            targetTab = ProfitEarnNotificationHelper.TAB_IPO_HUB,
                            targetIpoName = rec.companyName
                        )
                    )
                    sentCount++
                }
            }
        }

        if (newKeys.isNotEmpty()) {
            prefs.markEventsDelivered(newKeys)
            prefs.recordAlertHistory(historyItems)
        }
        return sentCount
    }

    private suspend fun evaluateFiiRow(
        context: Context,
        prefs: AlertPreferences,
        settings: AlertSettings,
        latestRow: FiiDiiDailyRow?,
        ignoreDedup: Boolean
    ): Int {
        if (!settings.fiiFlowAlertsEnabled || latestRow == null) return 0
        if (latestRow.fiiNetCrores == 0.0 && latestRow.diiNetCrores == 0.0) return 0

        val threshold = settings.fiiThresholdCrores.toDouble()
        if (threshold > 0.0 && abs(latestRow.fiiNetCrores) < threshold) {
            return 0
        }

        val eventKey = "fii_flow_${latestRow.dateIso}"
        val delivered = if (ignoreDedup) emptySet() else prefs.getDeliveredEventKeys()
        if (eventKey in delivered) return 0

        val directionLabel = if (latestRow.fiiNetCrores >= 0.0) "FII Net Buyer" else "FII Net Seller"
        val title = String.format(
            Locale.US,
            "%s: ₹%+,.0f Cr (%s)",
            directionLabel,
            latestRow.fiiNetCrores,
            latestRow.dateDisplay
        )
        val body = String.format(
            Locale.US,
            "%s cash provisional update — FII/FPI: ₹%+,.2f Cr | DII: ₹%+,.2f Cr. Tap to open FII Flow Radar.",
            latestRow.sourceName,
            latestRow.fiiNetCrores,
            latestRow.diiNetCrores
        )

        ProfitEarnNotificationHelper.showFiiFlowAlert(
            context = context,
            notificationId = eventKey.hashCode(),
            title = title,
            body = body
        )

        prefs.markEventsDelivered(setOf(eventKey))
        prefs.recordAlertHistory(
            listOf(
                AlertHistoryItem(
                    id = eventKey,
                    category = "FII_FLOW",
                    title = title,
                    body = body,
                    targetTab = ProfitEarnNotificationHelper.TAB_FII_RADAR
                )
            )
        )
        return 1
    }
}
