package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.alertDataStore by preferencesDataStore(name = "profitearn_alerts")

data class AlertSettings(
    val ipoOpenAlertsEnabled: Boolean = true,
    val ipoCloseAlertsEnabled: Boolean = true,
    val watchlistOnlyIpoAlerts: Boolean = true,
    val fiiFlowAlertsEnabled: Boolean = true,
    val fiiThresholdCrores: Int = 1000,
    val syncIntervalHours: Long = 3L,
    val watchedIpoNames: Set<String> = emptySet(),
    val mutedIpoKeys: Set<String> = emptySet()
) {
    val anyAlertsEnabled: Boolean
        get() = ipoOpenAlertsEnabled || ipoCloseAlertsEnabled || fiiFlowAlertsEnabled
}

data class AlertHistoryItem(
    val id: String,
    val category: String, // "IPO_OPEN", "IPO_CLOSE", "FII_FLOW"
    val title: String,
    val body: String,
    val targetTab: String, // "ipo_hub" or "fii_radar"
    val targetIpoName: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

class AlertPreferences(private val context: Context) {
    private val keyIpoOpen = booleanPreferencesKey("alert_ipo_open_enabled")
    private val keyIpoClose = booleanPreferencesKey("alert_ipo_close_enabled")
    private val keyWatchlistOnly = booleanPreferencesKey("alert_watchlist_only")
    private val keyFiiEnabled = booleanPreferencesKey("alert_fii_flow_enabled")
    private val keyFiiThreshold = intPreferencesKey("alert_fii_threshold_cr")
    private val keySyncInterval = longPreferencesKey("alert_sync_interval_hours")
    private val keyWatchedIpos = stringSetPreferencesKey("alert_watched_ipo_names")
    private val keyMutedIpos = stringSetPreferencesKey("alert_muted_ipo_keys")
    private val keyDeliveredEvents = stringSetPreferencesKey("alert_delivered_event_keys")
    private val keyHistoryJson = stringPreferencesKey("alert_history_json")

    private val store get() = context.applicationContext.alertDataStore

    val settingsFlow: Flow<AlertSettings> = store.data.map { prefs ->
        AlertSettings(
            ipoOpenAlertsEnabled = prefs[keyIpoOpen] ?: true,
            ipoCloseAlertsEnabled = prefs[keyIpoClose] ?: true,
            watchlistOnlyIpoAlerts = prefs[keyWatchlistOnly] ?: true,
            fiiFlowAlertsEnabled = prefs[keyFiiEnabled] ?: true,
            fiiThresholdCrores = prefs[keyFiiThreshold] ?: 1000,
            syncIntervalHours = prefs[keySyncInterval] ?: 3L,
            watchedIpoNames = prefs[keyWatchedIpos] ?: emptySet(),
            mutedIpoKeys = prefs[keyMutedIpos] ?: emptySet()
        )
    }

    val historyFlow: Flow<List<AlertHistoryItem>> = store.data.map { prefs ->
        parseHistoryJson(prefs[keyHistoryJson].orEmpty())
    }

    suspend fun getSettingsSnapshot(): AlertSettings = settingsFlow.first()

    suspend fun setIpoOpenAlertsEnabled(enabled: Boolean) {
        store.edit { it[keyIpoOpen] = enabled }
    }

    suspend fun setIpoCloseAlertsEnabled(enabled: Boolean) {
        store.edit { it[keyIpoClose] = enabled }
    }

    suspend fun setWatchlistOnlyIpoAlerts(watchlistOnly: Boolean) {
        store.edit { it[keyWatchlistOnly] = watchlistOnly }
    }

    suspend fun setFiiFlowAlertsEnabled(enabled: Boolean) {
        store.edit { it[keyFiiEnabled] = enabled }
    }

    suspend fun setFiiThresholdCrores(thresholdCrores: Int) {
        store.edit { it[keyFiiThreshold] = thresholdCrores.coerceAtLeast(0) }
    }

    suspend fun setSyncIntervalHours(hours: Long) {
        store.edit { it[keySyncInterval] = hours.coerceIn(1L, 12L) }
    }

    suspend fun syncWatchedIpoNames(names: Set<String>) {
        store.edit { prefs ->
            prefs[keyWatchedIpos] = names.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        }
    }

    suspend fun toggleIpoAlertMute(normalizedKey: String): Boolean {
        var isNowMuted = false
        store.edit { prefs ->
            val current = prefs[keyMutedIpos]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(normalizedKey)) {
                current.remove(normalizedKey)
                isNowMuted = false
            } else {
                current.add(normalizedKey)
                isNowMuted = true
            }
            prefs[keyMutedIpos] = current
        }
        return isNowMuted
    }

    suspend fun getDeliveredEventKeys(): Set<String> {
        return store.data.first()[keyDeliveredEvents] ?: emptySet()
    }

    suspend fun markEventsDelivered(newKeys: Set<String>) {
        if (newKeys.isEmpty()) return
        store.edit { prefs ->
            val existing = prefs[keyDeliveredEvents]?.toMutableList() ?: mutableListOf()
            existing.addAll(newKeys)
            prefs[keyDeliveredEvents] = existing.distinct().takeLast(80).toSet()
        }
    }

    suspend fun recordAlertHistory(items: List<AlertHistoryItem>) {
        if (items.isEmpty()) return
        store.edit { prefs ->
            val current = parseHistoryJson(prefs[keyHistoryJson].orEmpty())
            val merged = (items + current)
                .distinctBy { it.id }
                .sortedByDescending { it.timestampMs }
                .take(20)
            prefs[keyHistoryJson] = serializeHistoryJson(merged)
        }
    }

    suspend fun clearAlertHistory() {
        store.edit { prefs ->
            prefs[keyHistoryJson] = "[]"
        }
    }

    suspend fun resetDeliveredKeysForRescan() {
        store.edit { prefs ->
            prefs[keyDeliveredEvents] = emptySet()
        }
    }

    private fun parseHistoryJson(raw: String): List<AlertHistoryItem> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id", "").trim()
                val title = o.optString("title", "").trim()
                if (id.isBlank() || title.isBlank()) return@mapNotNull null
                AlertHistoryItem(
                    id = id,
                    category = o.optString("category", "IPO_OPEN"),
                    title = title,
                    body = o.optString("body", ""),
                    targetTab = o.optString("targetTab", "ipo_hub"),
                    targetIpoName = o.optString("targetIpoName", ""),
                    timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeHistoryJson(items: List<AlertHistoryItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("category", item.category)
                    put("title", item.title)
                    put("body", item.body)
                    put("targetTab", item.targetTab)
                    put("targetIpoName", item.targetIpoName)
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        return arr.toString()
    }
}
