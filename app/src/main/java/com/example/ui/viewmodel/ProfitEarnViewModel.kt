package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.UserDataRepository
import com.example.data.model.CopilotMessage
import com.example.data.model.CopilotThread
import com.example.data.model.CopilotWorkflow
import com.example.data.model.DividendFilter
import com.example.data.model.DividendSortMode
import com.example.data.model.DividendTrackerSnapshot
import com.example.data.model.FallingStockReport
import com.example.data.model.FallingStocksSnapshot
import com.example.data.model.FiiDiiRadarSnapshot
import com.example.data.model.FlowTimeframe
import com.example.data.model.FreeLlmModel
import com.example.data.model.GlobalMarketSnapshot
import com.example.data.model.IpoDeepDiveVerdict
import com.example.data.model.IpoFeedSnapshot
import com.example.data.model.IpoIssue
import com.example.data.model.IpoStatus
import com.example.data.model.MainTab
import com.example.data.model.NewsCitation
import com.example.data.model.SavedIpoVerdict
import com.example.data.model.TickerQuote
import com.example.data.model.UiState
import com.example.data.model.WatchlistItem
import com.example.data.network.GeminiStreamEvent
import com.example.data.network.LiveDataFetcher
import com.example.data.network.OpenRouterChatMessage
import com.example.data.notifications.AlertScheduler
import com.example.data.notifications.MarketAlertEngine
import com.example.data.notifications.ProfitEarnNotificationHelper
import com.example.data.preferences.AlertHistoryItem
import com.example.data.preferences.AlertPreferences
import com.example.data.preferences.AlertSettings
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.FinancialIntelligenceRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

class ProfitEarnViewModel(
    private val userDataRepository: UserDataRepository,
    private val marketRepository: FinancialIntelligenceRepository,
    private val themePreferences: ThemePreferences,
    private val alertPreferences: AlertPreferences,
    private val appContext: Context,
    val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "ProfitEarnVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val isOpenRouterConfigured: Boolean
        get() = marketRepository.isAiReady(selectedModel.value)

    val isDarkTheme: StateFlow<Boolean> = themePreferences.isDarkThemeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)

    val selectedModel: StateFlow<FreeLlmModel> = themePreferences.selectedModelFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, FreeLlmModel.OPENROUTER_FREE)

    private val _activeTab = MutableStateFlow(MainTab.IPO_HUB)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _selectedIpoStatus = MutableStateFlow(IpoStatus.OPEN)
    val selectedIpoStatus: StateFlow<IpoStatus> = _selectedIpoStatus.asStateFlow()

    private val _selectedFlowTimeframe = MutableStateFlow(FlowTimeframe.DAILY)
    val selectedFlowTimeframe: StateFlow<FlowTimeframe> = _selectedFlowTimeframe.asStateFlow()

    // Live market states
    private val _tickerQuotes = MutableStateFlow<List<TickerQuote>>(emptyList())
    val tickerQuotes: StateFlow<List<TickerQuote>> = _tickerQuotes.asStateFlow()

    private val _ipoFeedState = MutableStateFlow<UiState<IpoFeedSnapshot>>(UiState.Loading)
    val ipoFeedState: StateFlow<UiState<IpoFeedSnapshot>> = _ipoFeedState.asStateFlow()

    private val _deepDiveTargetName = MutableStateFlow<String?>(null)
    val deepDiveTargetName: StateFlow<String?> = _deepDiveTargetName.asStateFlow()

    private val _deepDiveIssueContext = MutableStateFlow<IpoIssue?>(null)
    val deepDiveIssueContext: StateFlow<IpoIssue?> = _deepDiveIssueContext.asStateFlow()

    private val _deepDiveState = MutableStateFlow<UiState<IpoDeepDiveVerdict>?>(null)
    val deepDiveState: StateFlow<UiState<IpoDeepDiveVerdict>?> = _deepDiveState.asStateFlow()

    private val _globalState = MutableStateFlow<UiState<GlobalMarketSnapshot>>(UiState.Loading)
    val globalState: StateFlow<UiState<GlobalMarketSnapshot>> = _globalState.asStateFlow()

    private val _fallingStocksState = MutableStateFlow<UiState<FallingStocksSnapshot>>(UiState.Loading)
    val fallingStocksState: StateFlow<UiState<FallingStocksSnapshot>> = _fallingStocksState.asStateFlow()

    private val _diagnosedStockState = MutableStateFlow<UiState<FallingStockReport>?>(null)
    val diagnosedStockState: StateFlow<UiState<FallingStockReport>?> = _diagnosedStockState.asStateFlow()

    private val _fiiRadarState = MutableStateFlow<UiState<FiiDiiRadarSnapshot>>(UiState.Loading)
    val fiiRadarState: StateFlow<UiState<FiiDiiRadarSnapshot>> = _fiiRadarState.asStateFlow()

    private val _dividendState = MutableStateFlow<UiState<DividendTrackerSnapshot>>(UiState.Loading)
    val dividendState: StateFlow<UiState<DividendTrackerSnapshot>> = _dividendState.asStateFlow()

    private val _selectedDividendFilter = MutableStateFlow(DividendFilter.ALL)
    val selectedDividendFilter: StateFlow<DividendFilter> = _selectedDividendFilter.asStateFlow()

    private val _selectedDividendSort = MutableStateFlow(DividendSortMode.SOONEST_EX_DATE)
    val selectedDividendSort: StateFlow<DividendSortMode> = _selectedDividendSort.asStateFlow()

    // Firestore-synced user state (Two-Tier Flow Error Handling)
    val watchlistState: StateFlow<UiState<List<WatchlistItem>>> = userDataRepository
        .observeWatchlist(currentUserId)
        .map<List<WatchlistItem>, UiState<List<WatchlistItem>>> { UiState.Success(it) }
        .catch { error -> emitFirestoreError("watchlist", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val savedVerdictsState: StateFlow<UiState<List<SavedIpoVerdict>>> = userDataRepository
        .observeSavedVerdicts(currentUserId)
        .map<List<SavedIpoVerdict>, UiState<List<SavedIpoVerdict>>> { UiState.Success(it) }
        .catch { error -> emitFirestoreError("saved_verdicts", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val copilotThreadsState: StateFlow<UiState<List<CopilotThread>>> = userDataRepository
        .observeCopilotThreads(currentUserId)
        .map<List<CopilotThread>, UiState<List<CopilotThread>>> { UiState.Success(it) }
        .catch { error -> emitFirestoreError("copilot_threads", error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _activeThreadId = MutableStateFlow<String?>(null)
    val activeThreadId: StateFlow<String?> = _activeThreadId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeThreadMessages: StateFlow<UiState<List<CopilotMessage>>> = _activeThreadId
        .flatMapLatest { threadId ->
            if (threadId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                userDataRepository.observeThreadMessages(currentUserId, threadId)
                    .map<List<CopilotMessage>, UiState<List<CopilotMessage>>> { UiState.Success(it) }
                    .catch { error -> emitFirestoreError("copilot_messages", error) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    // Copilot UI state
    private val _isCopilotOpen = MutableStateFlow(false)
    val isCopilotOpen: StateFlow<Boolean> = _isCopilotOpen.asStateFlow()

    private val _isCopilotStreaming = MutableStateFlow(false)
    val isCopilotStreaming: StateFlow<Boolean> = _isCopilotStreaming.asStateFlow()

    private val _streamingAssistantText = MutableStateFlow("")
    val streamingAssistantText: StateFlow<String> = _streamingAssistantText.asStateFlow()

    private val _copilotError = MutableStateFlow<String?>(null)
    val copilotError: StateFlow<String?> = _copilotError.asStateFlow()

    private val _copilotResearchStatus = MutableStateFlow<String?>(null)
    val copilotResearchStatus: StateFlow<String?> = _copilotResearchStatus.asStateFlow()

    private val _copilotSearchQueries = MutableStateFlow<List<String>>(emptyList())
    val copilotSearchQueries: StateFlow<List<String>> = _copilotSearchQueries.asStateFlow()

    private val _copilotSearchCitations = MutableStateFlow<List<NewsCitation>>(emptyList())
    val copilotSearchCitations: StateFlow<List<NewsCitation>> = _copilotSearchCitations.asStateFlow()

    val alertSettings: StateFlow<AlertSettings> = alertPreferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AlertSettings())

    val alertHistory: StateFlow<List<AlertHistoryItem>> = alertPreferences.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _isScanningAlerts = MutableStateFlow(false)
    val isScanningAlerts: StateFlow<Boolean> = _isScanningAlerts.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var copilotStreamJob: Job? = null
    private var tickerJob: Job? = null
    private var ipoFeedJob: Job? = null
    private var deepDiveJob: Job? = null
    private var globalJob: Job? = null
    private var fallingStocksJob: Job? = null
    private var diagnoseStockJob: Job? = null
    private var fiiRadarJob: Job? = null
    private var dividendJob: Job? = null

    init {
        ProfitEarnNotificationHelper.ensureChannelsCreated(appContext)
        // Keep WorkManager periodic schedule synced with alert preferences
        viewModelScope.launch {
            alertPreferences.settingsFlow
                .distinctUntilChangedBy { it.anyAlertsEnabled to it.syncIntervalHours }
                .collect { settings ->
                    AlertScheduler.syncSchedule(appContext, settings)
                }
        }
        // Mirror Cloud Watchlist IPO names to local DataStore for offline/background WorkManager alerts
        viewModelScope.launch {
            watchlistState.collect { state ->
                if (state is UiState.Success) {
                    val ipoNames = state.data
                        .filter { it.itemType.equals("IPO", ignoreCase = true) }
                        .map { it.name }
                        .toSet()
                    alertPreferences.syncWatchedIpoNames(ipoNames)
                }
            }
        }
        viewModelScope.launch {
            var initialModel = themePreferences.selectedModelFlow.first()
            if (initialModel.usesGeminiSearch && marketRepository.hasOpenRouterKey()) {
                initialModel = FreeLlmModel.OPENROUTER_FREE
                themePreferences.setSelectedModel(initialModel)
            }
            refreshTickerStrip(forceRefresh = false)
            loadIpoFeed(forceRefresh = false, modelOverride = initialModel)
            if (_activeTab.value != MainTab.IPO_HUB) {
                ensureTabLoaded(_activeTab.value, initialModel)
            }
        }
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.emitFirestoreError(
        label: String,
        error: Throwable
    ) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val rootError = fsError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        emit(UiState.Error(rootError.message ?: "Failed to sync $label"))
    }

    fun toggleTheme() {
        viewModelScope.launch {
            themePreferences.setDarkTheme(!isDarkTheme.value)
        }
    }

    fun selectModel(model: FreeLlmModel) {
        viewModelScope.launch {
            val effective = marketRepository.resolveEffectiveModel(model)
            themePreferences.setSelectedModel(effective)
            val msg = if (model.usesGeminiSearch && effective != model) {
                "Routed via ${effective.shortLabel} (OpenRouter $0 Fast)"
            } else {
                "Switched to ${effective.shortLabel} ($0 Free)"
            }
            showSnackbar(msg)
        }
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
        ensureTabLoaded(tab)
    }

    private fun ensureTabLoaded(tab: MainTab, modelOverride: FreeLlmModel? = null) {
        when (tab) {
            MainTab.IPO_HUB -> if (_ipoFeedState.value is UiState.Loading && ipoFeedJob?.isActive != true) {
                loadIpoFeed(forceRefresh = false, modelOverride = modelOverride)
            }
            MainTab.DIVIDENDS -> if (_dividendState.value is UiState.Loading && dividendJob?.isActive != true) {
                loadDividends(forceRefresh = false)
            }
            MainTab.GLOBAL_BTC -> if (_globalState.value is UiState.Loading && globalJob?.isActive != true) {
                loadGlobalAndBitcoin(forceRefresh = false, modelOverride = modelOverride)
            }
            MainTab.FALLING_STOCKS -> if (_fallingStocksState.value is UiState.Loading && fallingStocksJob?.isActive != true) {
                loadFallingStocks(forceRefresh = false, modelOverride = modelOverride)
            }
            MainTab.FII_RADAR -> if (_fiiRadarState.value is UiState.Loading && fiiRadarJob?.isActive != true) {
                loadFiiRadar(forceRefresh = false, modelOverride = modelOverride)
            }
        }
    }

    fun selectIpoStatus(status: IpoStatus) {
        _selectedIpoStatus.value = status
    }

    fun selectFlowTimeframe(timeframe: FlowTimeframe) {
        _selectedFlowTimeframe.value = timeframe
    }

    fun selectDividendFilter(filter: DividendFilter) {
        _selectedDividendFilter.value = filter
    }

    fun selectDividendSort(sortMode: DividendSortMode) {
        _selectedDividendSort.value = sortMode
    }

    fun showSnackbar(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    // --- Live Data Loading ---

    fun refreshTickerStrip(forceRefresh: Boolean = true) {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            try {
                val quotes = marketRepository.getTickerStrip(forceRefresh)
                if (quotes.isNotEmpty()) _tickerQuotes.value = quotes
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Ticker refresh failed: ${e.message}")
            }
        }
    }

    fun loadIpoFeed(forceRefresh: Boolean = false, modelOverride: FreeLlmModel? = null) {
        ipoFeedJob?.cancel()
        ipoFeedJob = viewModelScope.launch {
            _ipoFeedState.value = UiState.Loading
            try {
                val snapshot = marketRepository.getIpoFeed(modelOverride ?: selectedModel.value, forceRefresh)
                _ipoFeedState.value = UiState.Success(snapshot)
                launch {
                    runCatching { MarketAlertEngine.evaluateLoadedIpoIssues(appContext, snapshot.issues) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ipoFeedState.value = UiState.Error(e.message ?: "Unable to fetch live IPO feed")
            }
        }
    }

    fun openIpoDeepDive(ipoName: String, issue: IpoIssue? = null, forceRefresh: Boolean = false) {
        val cleaned = ipoName.trim()
        if (cleaned.isBlank()) return
        _deepDiveTargetName.value = cleaned
        _deepDiveIssueContext.value = issue
        _deepDiveState.value = UiState.Loading
        deepDiveJob?.cancel()
        deepDiveJob = viewModelScope.launch {
            try {
                val verdict = marketRepository.analyzeIpoDeepDive(
                    ipoName = cleaned,
                    existingIssue = issue,
                    model = selectedModel.value,
                    forceRefresh = forceRefresh
                )
                _deepDiveState.value = UiState.Success(verdict)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _deepDiveState.value = UiState.Error(e.message ?: "IPO Deep-Dive analysis failed")
            }
        }
    }

    fun closeIpoDeepDive() {
        deepDiveJob?.cancel()
        _deepDiveTargetName.value = null
        _deepDiveIssueContext.value = null
        _deepDiveState.value = null
    }

    fun loadGlobalAndBitcoin(forceRefresh: Boolean = false, modelOverride: FreeLlmModel? = null) {
        globalJob?.cancel()
        globalJob = viewModelScope.launch {
            _globalState.value = UiState.Loading
            try {
                val snapshot = marketRepository.getGlobalAndBitcoinWatch(modelOverride ?: selectedModel.value, forceRefresh)
                _globalState.value = UiState.Success(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _globalState.value = UiState.Error(e.message ?: "Unable to fetch Global & Bitcoin markets")
            }
        }
    }

    fun loadFallingStocks(forceRefresh: Boolean = false, modelOverride: FreeLlmModel? = null) {
        fallingStocksJob?.cancel()
        fallingStocksJob = viewModelScope.launch {
            _fallingStocksState.value = UiState.Loading
            try {
                val snapshot = marketRepository.getFallingStocksWatchlist(modelOverride ?: selectedModel.value, forceRefresh)
                _fallingStocksState.value = UiState.Success(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _fallingStocksState.value = UiState.Error(e.message ?: "Unable to scan falling stocks")
            }
        }
    }

    fun diagnoseFallingStock(query: String) {
        val cleaned = query.trim()
        if (cleaned.isBlank()) return
        _activeTab.value = MainTab.FALLING_STOCKS
        ensureTabLoaded(MainTab.FALLING_STOCKS)
        _diagnosedStockState.value = UiState.Loading
        diagnoseStockJob?.cancel()
        diagnoseStockJob = viewModelScope.launch {
            try {
                val report = marketRepository.diagnoseSingleStockDrop(cleaned, selectedModel.value)
                _diagnosedStockState.value = UiState.Success(report)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _diagnosedStockState.value = UiState.Error(e.message ?: "Could not diagnose $cleaned")
            }
        }
    }

    fun clearDiagnosedStock() {
        diagnoseStockJob?.cancel()
        _diagnosedStockState.value = null
    }

    fun loadFiiRadar(forceRefresh: Boolean = false, modelOverride: FreeLlmModel? = null) {
        fiiRadarJob?.cancel()
        fiiRadarJob = viewModelScope.launch {
            _fiiRadarState.value = UiState.Loading
            try {
                val snapshot = marketRepository.getFiiDiiRadar(modelOverride ?: selectedModel.value, forceRefresh)
                _fiiRadarState.value = UiState.Success(snapshot)
                launch {
                    runCatching { MarketAlertEngine.evaluateLoadedFiiSnapshot(appContext, snapshot) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _fiiRadarState.value = UiState.Error(e.message ?: "Unable to fetch FII/DII data")
            }
        }
    }

    fun loadDividends(forceRefresh: Boolean = false) {
        dividendJob?.cancel()
        dividendJob = viewModelScope.launch {
            _dividendState.value = UiState.Loading
            try {
                val snapshot = marketRepository.getDividendTracker(forceRefresh)
                _dividendState.value = UiState.Success(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _dividendState.value = UiState.Error(e.message ?: "Unable to fetch upcoming Indian dividends")
            }
        }
    }

    // --- Push Notifications & Watchlist Alert Controls ---

    fun normalizeCompanyKey(name: String): String =
        marketRepository.liveDataFetcher.normalizeCompanyKey(name)

    fun setIpoOpenAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            alertPreferences.setIpoOpenAlertsEnabled(enabled)
            showSnackbar(if (enabled) "IPO open-date alerts enabled" else "IPO open-date alerts paused")
        }
    }

    fun setIpoCloseAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            alertPreferences.setIpoCloseAlertsEnabled(enabled)
            showSnackbar(if (enabled) "IPO closing-day alerts enabled" else "IPO closing-day alerts paused")
        }
    }

    fun setWatchlistOnlyIpoAlerts(watchlistOnly: Boolean) {
        viewModelScope.launch {
            alertPreferences.setWatchlistOnlyIpoAlerts(watchlistOnly)
            showSnackbar(
                if (watchlistOnly) "IPO alerts scoped to Watchlist IPOs only"
                else "IPO alerts enabled for all live Mainboard & SME IPOs"
            )
        }
    }

    fun setFiiFlowAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            alertPreferences.setFiiFlowAlertsEnabled(enabled)
            showSnackbar(if (enabled) "FII / DII cash flow push alerts enabled" else "FII / DII push alerts paused")
        }
    }

    fun setFiiThresholdCrores(thresholdCrores: Int) {
        viewModelScope.launch {
            alertPreferences.setFiiThresholdCrores(thresholdCrores)
            val label = if (thresholdCrores <= 0) "any FII net move" else "FII moves ≥ ₹%,d Cr".format(Locale.US, thresholdCrores)
            showSnackbar("FII alert threshold set to $label")
        }
    }

    fun setAlertSyncIntervalHours(hours: Long) {
        viewModelScope.launch {
            alertPreferences.setSyncIntervalHours(hours)
            showSnackbar("Background market alert scan set to every ${hours}h")
        }
    }

    fun toggleIpoAlertMute(ipoName: String) {
        viewModelScope.launch {
            val key = normalizeCompanyKey(ipoName)
            if (key.isBlank()) return@launch
            val isMuted = alertPreferences.toggleIpoAlertMute(key)
            showSnackbar(if (isMuted) "Muted alerts for $ipoName" else "Alerts active for $ipoName")
        }
    }

    fun scanLiveAlertsNow() {
        if (_isScanningAlerts.value) return
        viewModelScope.launch {
            _isScanningAlerts.value = true
            try {
                val summary = MarketAlertEngine.evaluateLiveNetworkAlerts(
                    context = appContext,
                    forceIncludeAlreadyNotifiedToday = true
                )
                val msg = when {
                    summary.totalSent > 0 && summary.permissionGranted ->
                        "Sent ${summary.totalSent} live alert(s) (${summary.ipoAlertsSent} IPO, ${summary.fiiAlertsSent} FII)"
                    summary.totalSent > 0 && !summary.permissionGranted ->
                        "Logged ${summary.totalSent} live alert(s) to Inbox — grant notification permission for status bar push"
                    else ->
                        "Live scan complete — no matching IPO open/close events today or FII moves above threshold"
                }
                showSnackbar(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showSnackbar("Alert scan failed: ${e.message}")
            } finally {
                _isScanningAlerts.value = false
            }
        }
    }

    fun clearAlertHistory() {
        viewModelScope.launch {
            alertPreferences.clearAlertHistory()
        }
    }

    fun handleNotificationNavigation(targetTab: String?, targetIpoName: String?) {
        when (targetTab) {
            ProfitEarnNotificationHelper.TAB_FII_RADAR -> {
                _activeTab.value = MainTab.FII_RADAR
                loadFiiRadar(forceRefresh = false)
            }
            ProfitEarnNotificationHelper.TAB_IPO_HUB -> {
                _activeTab.value = MainTab.IPO_HUB
                if (!targetIpoName.isNullOrBlank()) {
                    val existing = (ipoFeedState.value as? UiState.Success)?.data?.issues?.firstOrNull {
                        normalizeCompanyKey(it.companyName) == normalizeCompanyKey(targetIpoName)
                    }
                    openIpoDeepDive(targetIpoName, existing, forceRefresh = false)
                }
            }
        }
    }

    fun handleGlobalSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.isBlank()) return
        val lower = cleaned.lowercase()
        val looksLikeStockTicker = cleaned.endsWith(".NS", true) ||
            cleaned.endsWith(".BO", true) ||
            (cleaned.length <= 5 && cleaned.all { it.isLetter() } && !lower.contains("ipo"))
        if (lower.contains("ipo") || (!looksLikeStockTicker && _activeTab.value == MainTab.IPO_HUB)) {
            openIpoDeepDive(cleaned)
        } else {
            diagnoseFallingStock(cleaned)
        }
    }

    // --- Cloud Sync Actions (Watchlist & Saved Verdicts) ---

    fun toggleWatchlist(
        symbolOrId: String,
        name: String,
        itemType: String,
        subtitle: String,
        verdictOrChange: String
    ) {
        viewModelScope.launch {
            val currentList = (watchlistState.value as? UiState.Success)?.data.orEmpty()
            val existing = currentList.firstOrNull {
                it.symbolOrId.equals(symbolOrId, ignoreCase = true) ||
                    it.name.equals(name, ignoreCase = true)
            }
            if (existing != null && existing.id.isNotBlank()) {
                userDataRepository.removeWatchlistItem(existing.id)
                    .onSuccess { showSnackbar("Removed $name from Watchlist") }
                    .onFailure { showSnackbar("Could not update Watchlist: ${it.localizedMessage}") }
            } else {
                userDataRepository.upsertWatchlistItem(symbolOrId, name, itemType, subtitle, verdictOrChange)
                    .onSuccess { showSnackbar("Saved $name to Cloud Watchlist") }
                    .onFailure { showSnackbar("Could not save to Watchlist: ${it.localizedMessage}") }
            }
        }
    }

    fun removeWatchlistById(docId: String) {
        viewModelScope.launch {
            userDataRepository.removeWatchlistItem(docId)
                .onFailure { showSnackbar("Delete failed: ${it.localizedMessage}") }
        }
    }

    fun saveDeepDiveVerdict(verdict: IpoDeepDiveVerdict, lotsPlanned: Int = 1, estimatedProfit: String = "") {
        viewModelScope.launch {
            val range = "${verdict.projectedListingPriceRange} (${verdict.expectedGainPercentRange})"
            userDataRepository.saveIpoVerdict(
                ipoName = verdict.ipoName,
                overallVerdict = verdict.overallVerdict,
                score = verdict.profitEarnScore,
                listingGainVerdict = verdict.goodForListingGain,
                listingGainRange = range,
                longTermVerdict = verdict.goodForLongTerm,
                summary = verdict.plainEnglishReasoning,
                lotsPlanned = lotsPlanned,
                estimatedProfitText = estimatedProfit.ifBlank { verdict.expectedGainPercentRange }
            ).onSuccess {
                showSnackbar("Saved ${verdict.ipoName} verdict to Cloud")
            }.onFailure {
                showSnackbar("Save failed: ${it.localizedMessage}")
            }
        }
    }

    fun deleteSavedVerdict(verdictId: String) {
        viewModelScope.launch {
            userDataRepository.deleteSavedVerdict(verdictId)
                .onFailure { showSnackbar("Delete failed: ${it.localizedMessage}") }
        }
    }

    // --- ProfitEarn Copilot Agent ---

    fun openCopilot() {
        _isCopilotOpen.value = true
    }

    fun closeCopilot() {
        _isCopilotOpen.value = false
    }

    fun selectCopilotThread(threadId: String?) {
        _activeThreadId.value = threadId
        _copilotError.value = null
    }

    fun startNewCopilotThread() {
        copilotStreamJob?.cancel()
        _isCopilotStreaming.value = false
        _copilotResearchStatus.value = null
        _streamingAssistantText.value = ""
        _copilotError.value = null
        _activeThreadId.value = null
    }

    fun deleteCopilotThread(threadId: String) {
        viewModelScope.launch {
            if (_activeThreadId.value == threadId) _activeThreadId.value = null
            userDataRepository.deleteCopilotThread(threadId)
        }
    }

    fun currentContextLabel(): String {
        val deepIpo = _deepDiveTargetName.value
        if (!deepIpo.isNullOrBlank()) return "IPO: $deepIpo"
        val diagStock = (_diagnosedStockState.value as? UiState.Success)?.data
        if (diagStock != null && _activeTab.value == MainTab.FALLING_STOCKS) {
            return "Stock: ${diagStock.companyName}"
        }
        return "Tab: ${_activeTab.value.label}"
    }

    private fun buildLiveContextSummary(): String {
        val sb = StringBuilder()
        sb.appendLine("Today's Live Date (IST): ${LiveDataFetcher.todayIstDisplay()} (${LiveDataFetcher.todayIstIso()})")
        sb.appendLine("Active Screen Context: ${currentContextLabel()}")

        if (_tickerQuotes.value.isNotEmpty()) {
            sb.appendLine(
                "Live Ticker Strip: " + _tickerQuotes.value.joinToString(" | ") {
                    String.format(Locale.US, "%s %.2f (%+.2f%%)", it.displayName, it.price, it.changePercent)
                }
            )
        }

        (_ipoFeedState.value as? UiState.Success)?.data?.let { ipoSnap ->
            val openList = ipoSnap.issues.filter { it.status == IpoStatus.OPEN }
            val upcomingList = ipoSnap.issues.filter { it.status == IpoStatus.UPCOMING }
            val drhpList = ipoSnap.issues.filter { it.status == IpoStatus.DRHP_PIPELINE }
            val listedList = ipoSnap.issues.filter { it.status == IpoStatus.LISTED }

            if (openList.isEmpty()) {
                sb.appendLine("Open IPOs Today (${ipoSnap.todayIstDisplay}): None genuinely open for bidding today.")
            } else {
                sb.appendLine(
                    "Open IPOs Today (${ipoSnap.todayIstDisplay}): " + openList.joinToString("; ") {
                        "${it.companyName} [${it.openDate}–${it.closeDate}, Band ${it.priceBandInr}, GMP ${it.gmpRupeesText}, TotalSub ${it.totalSub}, Verdict ${it.quickVerdict}]"
                    }
                )
            }
            if (upcomingList.isNotEmpty()) {
                sb.appendLine(
                    "Confirmed Upcoming IPOs: " + upcomingList.take(4).joinToString("; ") {
                        "${it.companyName} [Opens ${it.openDate}, Band ${it.priceBandInr}, GMP ${it.gmpRupeesText}]"
                    }
                )
            }
            if (drhpList.isNotEmpty()) {
                sb.appendLine("DRHP Pipeline (Dates TBA): " + drhpList.take(4).joinToString(", ") { it.companyName })
            }
            if (listedList.isNotEmpty()) {
                sb.appendLine(
                    "Recently Listed IPOs (<=21d): " + listedList.take(4).joinToString("; ") {
                        "${it.companyName} [Band ${it.priceBandInr}, GMP/Debut ${it.gmpRupeesText}]"
                    }
                )
            }
        }

        (_dividendState.value as? UiState.Success)?.data?.let { divSnap ->
            if (divSnap.items.isNotEmpty()) {
                sb.appendLine(
                    "Upcoming Indian Stock Dividends: " + divSnap.items.take(6).joinToString("; ") { d ->
                        val amtText = if (d.dividendAmountInr > 0.0) "₹${String.format(Locale.US, "%.2f", d.dividendAmountInr)}" else "Declared"
                        val yieldText = if (d.displayYieldPercent > 0.0) String.format(Locale.US, "%.2f%% yield", d.displayYieldPercent) else "yield TBA"
                        "${d.symbol} (${d.dividendType} $amtText, Ex-Date ${d.exDateDisplay}, $yieldText)"
                    }
                )
            }
        }

        (_deepDiveState.value as? UiState.Success)?.data?.let { d ->
            sb.appendLine("Focused IPO Deep-Dive: ${d.ipoName} [${d.liveStatusLabel}, ${d.issueDatesSummary}] -> Verdict=${d.overallVerdict} (${d.profitEarnScore}/100), Listing=${d.goodForListingGain} (${d.projectedListingPriceRange}, ${d.expectedGainPercentRange}), LongTerm=${d.goodForLongTerm}. Reasoning: ${d.plainEnglishReasoning.take(220)}")
        }

        (_globalState.value as? UiState.Success)?.data?.let { g ->
            sb.appendLine(
                String.format(
                    Locale.US,
                    "Live Bitcoin: $%.0f / ₹%.0f (%+.2f%% 24h, Sentiment: %s)",
                    g.bitcoin.priceUsd, g.bitcoin.priceInr, g.bitcoin.change24hPercent, g.bitcoin.sentimentLabel
                )
            )
        }

        (_fallingStocksState.value as? UiState.Success)?.data?.let { f ->
            val topDrops = f.reports.take(4).joinToString("; ") {
                String.format(Locale.US, "%s (%s) %+.2f%% [%s]", it.companyName, it.ticker, it.changePercent, it.catalystBadge)
            }
            sb.appendLine("Top Falling Stocks: $topDrops")
        }

        (_fiiRadarState.value as? UiState.Success)?.data?.let { fii ->
            fii.periods.firstOrNull()?.let { p ->
                if (p.hasPublishedNumbers) {
                    sb.appendLine(
                        String.format(
                            Locale.US,
                            "Latest FII/DII (%s): FII %+.0f Cr, DII %+.0f Cr. %s",
                            p.periodLabel, p.fiiNetCrores, p.diiNetCrores, p.summaryNote
                        )
                    )
                } else {
                    sb.appendLine("Latest FII/DII (${p.periodLabel}): Provisional ₹ Cr figures pending; ${p.summaryNote}")
                }
            }
        }

        return sb.toString()
    }

    fun sendCopilotMessage(
        userPrompt: String,
        workflowType: String = "chat",
        extraLiveContext: String = ""
    ) {
        val cleaned = userPrompt.trim()
        if (cleaned.isBlank() || _isCopilotStreaming.value) return

        copilotStreamJob?.cancel()
        copilotStreamJob = viewModelScope.launch {
            _copilotError.value = null
            _isCopilotStreaming.value = true
            _streamingAssistantText.value = ""

            val model = marketRepository.resolveEffectiveModel(selectedModel.value)
            val usesGeminiSearch = model.usesGeminiSearch || !marketRepository.hasOpenRouterKey()
            val copilotModelLabel = if (usesGeminiSearch) {
                "${model.modelId} (Google Search)"
            } else {
                model.modelId
            }
            val ctxLabel = currentContextLabel()

            // Ensure a Firestore thread exists
            var threadId = _activeThreadId.value
            if (threadId.isNullOrBlank()) {
                val created = userDataRepository.createCopilotThread(
                    title = cleaned.take(64),
                    contextLabel = ctxLabel,
                    modelUsed = copilotModelLabel
                )
                threadId = created.getOrNull()
                if (threadId != null) {
                    _activeThreadId.value = threadId
                }
            }

            // Persist user message
            if (threadId != null) {
                userDataRepository.appendCopilotMessage(
                    threadId = threadId,
                    role = "user",
                    content = cleaned,
                    workflowType = workflowType,
                    modelUsed = copilotModelLabel
                )
            }

            // Build history for multi-turn context
            val priorMsgs = (activeThreadMessages.value as? UiState.Success)?.data.orEmpty()
                .takeLast(8)
                .map { OpenRouterChatMessage(role = it.role, content = it.content) }
                .toMutableList()
            if (priorMsgs.lastOrNull()?.content != cleaned) {
                priorMsgs.add(OpenRouterChatMessage(role = "user", content = cleaned))
            }

            val fullContext = buildLiveContextSummary() +
                (if (extraLiveContext.isNotBlank()) "\n\nWORKFLOW LIVE DATA:\n$extraLiveContext" else "")

            val buffer = StringBuilder()
            var latestSearchQueries: List<String> = emptyList()
            var latestSearchCitations: List<NewsCitation> = emptyList()
            _copilotSearchQueries.value = emptyList()
            _copilotSearchCitations.value = emptyList()
            try {
                marketRepository.streamCopilotEvents(
                    history = priorMsgs,
                    systemContext = fullContext,
                    model = model
                ).collect { event ->
                    when (event) {
                        is GeminiStreamEvent.TextDelta -> {
                            buffer.append(event.text)
                            _streamingAssistantText.value = buffer.toString()
                        }
                        is GeminiStreamEvent.GroundingUpdate -> {
                            latestSearchQueries = event.searchQueries
                            latestSearchCitations = event.citations
                            _copilotSearchQueries.value = event.searchQueries
                            _copilotSearchCitations.value = event.citations
                        }
                    }
                }

                val baseReply = buffer.toString().trim()
                val finalReply = if (baseReply.isNotBlank() && latestSearchCitations.isNotEmpty()) {
                    val sourcesBlock = latestSearchCitations.take(4).joinToString("\n") { c ->
                        "- **${c.title}** (${c.source.removePrefix("Google Search • ")})"
                    }
                    "$baseReply\n\n**Verified Google Search Sources:**\n$sourcesBlock"
                } else {
                    baseReply
                }

                if (finalReply.isNotBlank() && threadId != null) {
                    userDataRepository.appendCopilotMessage(
                        threadId = threadId,
                        role = "assistant",
                        content = finalReply,
                        workflowType = workflowType,
                        modelUsed = copilotModelLabel
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Copilot stream failed", e)
                _copilotError.value = e.localizedMessage ?: "Unable to stream live market response."
            } finally {
                _isCopilotStreaming.value = false
                _streamingAssistantText.value = ""
            }
        }
    }

    // --- 4 One-Click Copilot Workflow Automations ---

    fun runMorningBriefWorkflow() {
        openCopilot()
        if (_isCopilotStreaming.value || _copilotResearchStatus.value != null) return
        val todayDisplay = LiveDataFetcher.todayIstDisplay()
        viewModelScope.launch {
            _copilotError.value = null
            _copilotResearchStatus.value = "Researching live quotes, $todayDisplay IPO calendar, 72h global/BTC news & FII flows…"
            val freshDossier = try {
                val dossier = marketRepository.buildFreshMorningBriefContext(selectedModel.value)
                // Immediately propagate fresh cached snapshots into dashboard tabs
                refreshTickerStrip(forceRefresh = false)
                loadIpoFeed(forceRefresh = false)
                loadGlobalAndBitcoin(forceRefresh = false)
                loadFallingStocks(forceRefresh = false)
                loadFiiRadar(forceRefresh = false)
                dossier
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Morning brief pre-flight research partial error: ${e.message}")
                "Live date: $todayDisplay. Partial research failure (${e.message}); use available live context."
            } finally {
                _copilotResearchStatus.value = null
            }

            val prompt = """
                Generate my 60-Second Morning Market & IPO Brief for today ($todayDisplay).
                Use ONLY the verified live research dossier attached. Structure cleanly into 5 punchy sections:
                1. Today's Verified Open IPOs & Confirmed Upcoming Issues (explicitly state if 0 IPOs are open today, plus GMP & Apply/Avoid stance)
                2. Overnight US, Asia & Europe Cues + Nifty/Sensex/USD-INR Tone
                3. Live Bitcoin & 72h Global Macro Pulse (cite dates & sources)
                4. FII / DII Cash Flow Stance in India (only cite published ₹ Cr figures if present)
                5. Top Falling Stocks & International Triggers to Watch
            """.trimIndent()
            sendCopilotMessage(
                userPrompt = prompt,
                workflowType = CopilotWorkflow.MORNING_BRIEF.id,
                extraLiveContext = freshDossier
            )
        }
    }

    fun runLotCalculatorWorkflow(
        ipoName: String,
        upperBandInr: Double,
        lotSize: Int,
        gmpPercent: Double,
        retailSubMultiple: Double,
        lotsRequested: Int
    ) {
        openCopilot()
        val safeLots = lotsRequested.coerceAtLeast(1)
        val safeLotSize = lotSize.coerceAtLeast(1)
        val safePrice = upperBandInr.coerceAtLeast(1.0)
        val totalShares = safeLots * safeLotSize
        val totalCapital = totalShares * safePrice
        val estGainPerShare = safePrice * (gmpPercent / 100.0)
        val estProfit = estGainPerShare * totalShares
        val estListingPrice = safePrice + estGainPerShare
        val oddsPct = if (retailSubMultiple > 1.0) (100.0 / retailSubMultiple) else 100.0

        val mathBlock = String.format(
            Locale.US,
            """
            Deterministic ProfitEarn Lot Calculation:
            - IPO: %s
            - Upper Band Price: ₹%.2f | Lot Size: %d shares
            - Lots Planned: %d (%d total shares)
            - Exact Capital Needed: ₹%,.0f
            - Current GMP Assumption: %+.1f%% (Est. Listing Price ₹%.2f)
            - Estimated Listing Profit / Loss: %+,.0f INR
            - Retail Subscription Multiple: %.1fx -> Approx. Retail Allotment Odds: %.1f%%
            """.trimIndent(),
            ipoName, safePrice, safeLotSize, safeLots, totalShares, totalCapital,
            gmpPercent, estListingPrice, estProfit, retailSubMultiple, oddsPct
        )

        val userMsg = "Calculate IPO Lot Profit & Allotment Odds for $ipoName ($safeLots lot(s) at ₹${"%.0f".format(safePrice)}, lot size $safeLotSize, GMP ${"%+.1f".format(gmpPercent)}%)."
        sendCopilotMessage(
            userPrompt = userMsg,
            workflowType = CopilotWorkflow.LOT_CALCULATOR.id,
            extraLiveContext = "$mathBlock\nPresent the exact deterministic numbers above clearly, explain retail vs sHNI/bHNI bidding strategy, and note listing-day risk management."
        )
    }

    fun runCompareIposWorkflow(ipoOne: String, ipoTwo: String) {
        openCopilot()
        if (_isCopilotStreaming.value || _copilotResearchStatus.value != null) return
        viewModelScope.launch {
            _copilotResearchStatus.value = "Fetching live GMP, price bands & DRHP feeds for $ipoOne vs $ipoTwo…"
            val freshContext = try {
                marketRepository.buildIpoCompareContext(ipoOne, ipoTwo)
            } finally {
                _copilotResearchStatus.value = null
            }
            val prompt = "Compare two IPOs side-by-side as of ${LiveDataFetcher.todayIstDisplay()}: \"$ipoOne\" vs \"$ipoTwo\". Build a clean comparison across Live Status & Dates, GMP & Listing Gain Potential, Valuation (P/E vs Peers), Fundamentals & Moat, Key DRHP Risks, and Final Verdict on which one deserves capital first."
            sendCopilotMessage(
                userPrompt = prompt,
                workflowType = CopilotWorkflow.COMPARE_IPOS.id,
                extraLiveContext = freshContext
            )
        }
    }

    fun runInvestigateStockDropWorkflow(stockQuery: String) {
        openCopilot()
        if (_isCopilotStreaming.value || _copilotResearchStatus.value != null) return
        viewModelScope.launch {
            _copilotResearchStatus.value = "Fetching live Yahoo Finance quote & 72h headlines for $stockQuery…"
            val freshContext = try {
                marketRepository.buildFreshStockDropContext(stockQuery)
            } finally {
                _copilotResearchStatus.value = null
            }
            val prompt = "Investigate why \"$stockQuery\" is moving/falling as of ${LiveDataFetcher.todayIstDisplay()}. Provide a structured report separating: (1) Live Price & Volume Context, (2) International / Macro Catalysts (tariffs, US/EU demand, foreign brokerage downgrades, commodities, geopolitics), (3) Domestic / Company-Specific Drivers from the last 72h, and (4) Key Watch Levels with source citations."
            sendCopilotMessage(
                userPrompt = prompt,
                workflowType = CopilotWorkflow.INVESTIGATE_DROP.id,
                extraLiveContext = freshContext
            )
        }
    }
}
