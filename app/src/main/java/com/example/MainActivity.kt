package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.UserDataRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.model.IpoIssue
import com.example.data.model.MainTab
import com.example.data.model.UiState
import com.example.data.notifications.ProfitEarnNotificationHelper
import com.example.data.preferences.AlertPreferences
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.FinancialIntelligenceRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutFromProfitEarn
import com.example.ui.components.LiveTickerStrip
import com.example.ui.components.ProfitEarnTopHeader
import com.example.ui.screens.AlertsCenterSheet
import com.example.ui.screens.CopilotDrawerSheet
import com.example.ui.screens.DividendTrackerScreen
import com.example.ui.screens.FallingStocksScreen
import com.example.ui.screens.FiiRadarScreen
import com.example.ui.screens.GlobalBitcoinScreen
import com.example.ui.screens.IpoDeepDiveModal
import com.example.ui.screens.IpoHubScreen
import com.example.ui.screens.IpoProfitCalculatorSheet
import com.example.ui.screens.WatchlistAccountSheet
import com.example.ui.theme.ProfitEarnTheme
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.viewmodel.ProfitEarnViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class NotificationDeepLink(
    val targetTab: String?,
    val targetIpoName: String?,
    val token: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {
    private val _pendingDeepLink = MutableStateFlow<NotificationDeepLink?>(null)
    private val pendingDeepLink: StateFlow<NotificationDeepLink?> = _pendingDeepLink.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        ProfitEarnNotificationHelper.ensureChannelsCreated(applicationContext)
        captureDeepLink(intent)
        setContent {
            val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
            ProfitEarnRoot(
                pendingDeepLink = deepLink,
                onConsumeDeepLink = { _pendingDeepLink.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLink(intent)
    }

    private fun captureDeepLink(intent: Intent?) {
        val tab = intent?.getStringExtra(ProfitEarnNotificationHelper.EXTRA_TARGET_TAB)
        val ipo = intent?.getStringExtra(ProfitEarnNotificationHelper.EXTRA_TARGET_IPO)
        if (!tab.isNullOrBlank() || !ipo.isNullOrBlank()) {
            _pendingDeepLink.value = NotificationDeepLink(targetTab = tab, targetIpoName = ipo)
        }
    }
}

@Composable
private fun ProfitEarnRoot(
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val rootScope = rememberCoroutineScope()
    val themePrefs = remember(context) { ThemePreferences(context.applicationContext) }
    val isDarkTheme by themePrefs.isDarkThemeFlow.collectAsStateWithLifecycle(initialValue = true)

    // Seamlessly sync Android status bar & navigation bar icon contrast with active financial theme
    DisposableEffect(isDarkTheme) {
        val activity = context as? ComponentActivity
        if (activity != null) {
            val transparent = android.graphics.Color.TRANSPARENT
            activity.enableEdgeToEdge(
                statusBarStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(transparent)
                } else {
                    SystemBarStyle.light(transparent, transparent)
                },
                navigationBarStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(transparent)
                } else {
                    SystemBarStyle.light(transparent, transparent)
                }
            )
            val insetsController = WindowCompat.getInsetsController(activity.window, view)
            insetsController.isAppearanceLightStatusBars = !isDarkTheme
            insetsController.isAppearanceLightNavigationBars = !isDarkTheme
        }
        onDispose {}
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    ProfitEarnTheme(darkTheme = isDarkTheme) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                isDarkTheme = isDarkTheme,
                onToggleTheme = {
                    rootScope.launch { themePrefs.setDarkTheme(!isDarkTheme) }
                },
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        } else {
            val uid = user.uid
            key(uid) {
                ProfitEarnAuthenticatedApp(
                    currentUserId = uid,
                    userEmail = user.email,
                    userDisplayName = user.displayName,
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = onConsumeDeepLink
                )
            }
        }
    }
}

@Composable
private fun ProfitEarnAuthenticatedApp(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?,
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: ProfitEarnViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ProfitEarnViewModel(
                    userDataRepository = UserDataRepository(db),
                    marketRepository = FinancialIntelligenceRepository(),
                    themePreferences = ThemePreferences(app),
                    alertPreferences = AlertPreferences(app),
                    appContext = app.applicationContext,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val selectedIpoStatus by viewModel.selectedIpoStatus.collectAsStateWithLifecycle()
    val selectedFlowTimeframe by viewModel.selectedFlowTimeframe.collectAsStateWithLifecycle()
    val tickerQuotes by viewModel.tickerQuotes.collectAsStateWithLifecycle()
    val ipoFeedState by viewModel.ipoFeedState.collectAsStateWithLifecycle()
    val deepDiveTargetName by viewModel.deepDiveTargetName.collectAsStateWithLifecycle()
    val deepDiveIssueContext by viewModel.deepDiveIssueContext.collectAsStateWithLifecycle()
    val deepDiveState by viewModel.deepDiveState.collectAsStateWithLifecycle()
    val globalState by viewModel.globalState.collectAsStateWithLifecycle()
    val fallingStocksState by viewModel.fallingStocksState.collectAsStateWithLifecycle()
    val diagnosedStockState by viewModel.diagnosedStockState.collectAsStateWithLifecycle()
    val fiiRadarState by viewModel.fiiRadarState.collectAsStateWithLifecycle()
    val dividendState by viewModel.dividendState.collectAsStateWithLifecycle()
    val selectedDividendFilter by viewModel.selectedDividendFilter.collectAsStateWithLifecycle()
    val selectedDividendSort by viewModel.selectedDividendSort.collectAsStateWithLifecycle()

    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val savedVerdictsState by viewModel.savedVerdictsState.collectAsStateWithLifecycle()
    val copilotThreadsState by viewModel.copilotThreadsState.collectAsStateWithLifecycle()
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val activeThreadMessages by viewModel.activeThreadMessages.collectAsStateWithLifecycle()
    val isCopilotOpen by viewModel.isCopilotOpen.collectAsStateWithLifecycle()
    val isCopilotStreaming by viewModel.isCopilotStreaming.collectAsStateWithLifecycle()
    val copilotResearchStatus by viewModel.copilotResearchStatus.collectAsStateWithLifecycle()
    val copilotSearchQueries by viewModel.copilotSearchQueries.collectAsStateWithLifecycle()
    val copilotSearchCitations by viewModel.copilotSearchCitations.collectAsStateWithLifecycle()
    val streamingAssistantText by viewModel.streamingAssistantText.collectAsStateWithLifecycle()
    val copilotError by viewModel.copilotError.collectAsStateWithLifecycle()
    val alertSettings by viewModel.alertSettings.collectAsStateWithLifecycle()
    val alertHistory by viewModel.alertHistory.collectAsStateWithLifecycle()
    val isScanningAlerts by viewModel.isScanningAlerts.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var showWatchlistSheet by remember { mutableStateOf(false) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var showProfitCalculatorSheet by remember { mutableStateOf(false) }
    var calculatorInitialIpo by remember { mutableStateOf<IpoIssue?>(null) }
    var prefilledLotIpo by remember { mutableStateOf<IpoIssue?>(null) }
    var hasNotificationPermission by remember(context) {
        mutableStateOf(ProfitEarnNotificationHelper.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) {
            viewModel.showSnackbar("Push notifications enabled for IPO & FII alerts")
        } else {
            viewModel.showSnackbar("Notification permission denied — alerts still log in the Alerts Inbox")
        }
    }

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = ProfitEarnNotificationHelper.hasNotificationPermission(context)
        }
    }

    // Handle deep-link taps from Android status bar notifications
    LaunchedEffect(pendingDeepLink?.token) {
        val link = pendingDeepLink
        if (link != null) {
            viewModel.handleNotificationNavigation(link.targetTab, link.targetIpoName)
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val watchedItems = (watchlistState as? UiState.Success)?.data.orEmpty()
    val watchedIpoCount = remember(watchedItems) {
        watchedItems.count { it.itemType.equals("IPO", ignoreCase = true) }
    }
    val watchedKeys = remember(watchedItems) {
        watchedItems.flatMap { listOf(it.symbolOrId.lowercase(), it.name.lowercase()) }.toSet()
    }

    val extended = ProfitEarnThemeExtras.colors

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    ProfitEarnTopHeader(
                        selectedModel = selectedModel,
                        isDarkTheme = isDarkTheme,
                        watchlistCount = watchedItems.size,
                        alertsEnabled = alertSettings.anyAlertsEnabled,
                        recentAlertsCount = alertHistory.size,
                        onSelectModel = viewModel::selectModel,
                        onToggleTheme = viewModel::toggleTheme,
                        onOpenAlerts = {
                            hasNotificationPermission = ProfitEarnNotificationHelper.hasNotificationPermission(context)
                            showAlertsSheet = true
                        },
                        onOpenWatchlist = { showWatchlistSheet = true },
                        onOpenCopilot = viewModel::openCopilot,
                        onGlobalSearch = viewModel::handleGlobalSearch
                    )
                    LiveTickerStrip(
                        quotes = tickerQuotes,
                        onRefreshTickers = { viewModel.refreshTickerStrip(forceRefresh = true) }
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = extended.bullish,
                                    selectedTextColor = extended.bullish,
                                    indicatorColor = extended.bullishContainer
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 780.dp)
                            .fillMaxSize()
                    ) {
                        when (activeTab) {
                            MainTab.IPO_HUB -> IpoHubScreen(
                                ipoFeedState = ipoFeedState,
                                selectedStatus = selectedIpoStatus,
                                watchedIds = watchedKeys,
                                isOpenRouterConfigured = viewModel.isOpenRouterConfigured,
                                onSelectStatus = viewModel::selectIpoStatus,
                                onRefresh = { viewModel.loadIpoFeed(forceRefresh = true) },
                                onAnalyzeIpo = { name, issue ->
                                    viewModel.openIpoDeepDive(name, issue, forceRefresh = false)
                                },
                                onToggleWatchlist = { issue ->
                                    viewModel.toggleWatchlist(
                                        symbolOrId = issue.id,
                                        name = issue.companyName,
                                        itemType = "IPO",
                                        subtitle = "${issue.sector} • ${issue.boardType}",
                                        verdictOrChange = issue.quickVerdict
                                    )
                                },
                                onOpenMorningBrief = viewModel::runMorningBriefWorkflow,
                                onOpenProfitCalculator = { issue ->
                                    calculatorInitialIpo = issue
                                    showProfitCalculatorSheet = true
                                }
                            )

                            MainTab.DIVIDENDS -> DividendTrackerScreen(
                                dividendState = dividendState,
                                selectedFilter = selectedDividendFilter,
                                selectedSort = selectedDividendSort,
                                watchedIds = watchedKeys,
                                onSelectFilter = viewModel::selectDividendFilter,
                                onSelectSort = viewModel::selectDividendSort,
                                onRefresh = { viewModel.loadDividends(forceRefresh = true) },
                                onToggleWatchlist = { div ->
                                    val yieldNote = if (div.displayYieldPercent > 0.0) {
                                        String.format(Locale.US, "%.2f%% Yield", div.displayYieldPercent)
                                    } else {
                                        "Ex ${div.exDateDisplay}"
                                    }
                                    viewModel.toggleWatchlist(
                                        symbolOrId = "${div.symbol}.NS",
                                        name = div.companyName,
                                        itemType = "STOCK",
                                        subtitle = "Dividend • Ex ${div.exDateDisplay}",
                                        verdictOrChange = yieldNote
                                    )
                                }
                            )

                            MainTab.GLOBAL_BTC -> GlobalBitcoinScreen(
                                globalState = globalState,
                                isOpenRouterConfigured = viewModel.isOpenRouterConfigured,
                                onRefresh = { viewModel.loadGlobalAndBitcoin(forceRefresh = true) }
                            )

                            MainTab.FALLING_STOCKS -> FallingStocksScreen(
                                fallingState = fallingStocksState,
                                diagnosedState = diagnosedStockState,
                                watchedIds = watchedKeys,
                                isOpenRouterConfigured = viewModel.isOpenRouterConfigured,
                                onRefresh = { viewModel.loadFallingStocks(forceRefresh = true) },
                                onDiagnoseStock = viewModel::diagnoseFallingStock,
                                onClearDiagnosis = viewModel::clearDiagnosedStock,
                                onToggleWatchlist = { report ->
                                    viewModel.toggleWatchlist(
                                        symbolOrId = report.ticker,
                                        name = report.companyName,
                                        itemType = "STOCK",
                                        subtitle = "${report.exchangeLabel} • ${report.catalystBadge}",
                                        verdictOrChange = String.format(Locale.US, "%+.2f%%", report.changePercent)
                                    )
                                }
                            )

                            MainTab.FII_RADAR -> FiiRadarScreen(
                                fiiState = fiiRadarState,
                                selectedTimeframe = selectedFlowTimeframe,
                                isOpenRouterConfigured = viewModel.isOpenRouterConfigured,
                                fiiAlertsEnabled = alertSettings.fiiFlowAlertsEnabled,
                                fiiThresholdCrores = alertSettings.fiiThresholdCrores,
                                onSelectTimeframe = viewModel::selectFlowTimeframe,
                                onOpenAlertsCenter = {
                                    hasNotificationPermission = ProfitEarnNotificationHelper.hasNotificationPermission(context)
                                    showAlertsSheet = true
                                },
                                onRefresh = { viewModel.loadFiiRadar(forceRefresh = true) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Deep-Dive IPO Decision Engine Modal
    val activeDeepIpo = deepDiveTargetName
    val activeDeepState = deepDiveState
    if (activeDeepIpo != null && activeDeepState != null) {
        IpoDeepDiveModal(
            ipoName = activeDeepIpo,
            issueContext = deepDiveIssueContext,
            state = activeDeepState,
            onDismiss = viewModel::closeIpoDeepDive,
            onRefresh = { viewModel.openIpoDeepDive(activeDeepIpo, deepDiveIssueContext, forceRefresh = true) },
            onSaveVerdict = { verdict -> viewModel.saveDeepDiveVerdict(verdict) },
            onOpenLotCalculator = { verdict, issue ->
                viewModel.closeIpoDeepDive()
                val bestUpper = verdict.upperPriceInr.takeIf { it > 0.0 } ?: issue?.upperPriceInr ?: 0.0
                val bestLower = verdict.lowerPriceInr.takeIf { it > 0.0 } ?: issue?.lowerPriceInr ?: bestUpper
                val bestLot = verdict.lotSize.takeIf { it > 0 } ?: issue?.lotSize ?: 0
                val bestBand = verdict.priceBandInr.takeIf { it.isNotBlank() && it != "TBA" }
                    ?: issue?.priceBandInr
                    ?: "TBA"
                calculatorInitialIpo = issue?.copy(
                    priceBandInr = bestBand,
                    lowerPriceInr = bestLower,
                    upperPriceInr = bestUpper,
                    lotSize = bestLot,
                    gmpInr = verdict.gmpInr ?: issue.gmpInr,
                    gmpPercentEstimate = verdict.gmpPercentEstimate.takeIf { it != 0.0 } ?: issue.gmpPercentEstimate,
                    estimatedListingPriceInr = verdict.estimatedListingPriceInr ?: issue.estimatedListingPriceInr,
                    estimatedLotGainInr = verdict.estimatedLotGainInr ?: issue.estimatedLotGainInr
                ) ?: IpoIssue(
                    id = verdict.ipoName,
                    companyName = verdict.ipoName,
                    sector = "IPO",
                    boardType = "Mainboard",
                    status = com.example.data.model.IpoStatus.OPEN,
                    openDate = "",
                    closeDate = "",
                    priceBandInr = bestBand,
                    upperPriceInr = bestUpper,
                    lotSize = bestLot,
                    minRetailInvestmentInr = "",
                    issueSizeSummary = "",
                    freshVsOfs = "",
                    qibSub = "",
                    niiSub = "",
                    retailSub = "",
                    totalSub = "",
                    gmpRupeesText = verdict.expectedGainPercentRange,
                    gmpPercentEstimate = verdict.gmpPercentEstimate,
                    quickVerdict = verdict.overallVerdict,
                    lowerPriceInr = bestLower,
                    gmpInr = verdict.gmpInr,
                    estimatedListingPriceInr = verdict.estimatedListingPriceInr,
                    estimatedListingRangeText = verdict.projectedListingPriceRange,
                    estimatedLotGainInr = verdict.estimatedLotGainInr
                )
                showProfitCalculatorSheet = true
            }
        )
    }

    // Interactive IPO Profit & Listing Gains Calculator Sheet
    if (showProfitCalculatorSheet) {
        val liveIpoList = (ipoFeedState as? UiState.Success)?.data?.issues.orEmpty()
        IpoProfitCalculatorSheet(
            liveIpos = liveIpoList,
            initialIpo = calculatorInitialIpo,
            onDismiss = {
                showProfitCalculatorSheet = false
                calculatorInitialIpo = null
            },
            onAskCopilot = { ipoName, upperPriceInr, lotSize, gainPercent, retailSub, lots ->
                showProfitCalculatorSheet = false
                calculatorInitialIpo = null
                viewModel.runLotCalculatorWorkflow(
                    ipoName = ipoName,
                    upperBandInr = upperPriceInr,
                    lotSize = lotSize,
                    gmpPercent = gainPercent,
                    retailSubMultiple = retailSub,
                    lotsRequested = lots
                )
            }
        )
    }

    // Persistent ProfitEarn Copilot Drawer Sheet
    if (isCopilotOpen) {
        CopilotDrawerSheet(
            contextLabel = viewModel.currentContextLabel(),
            selectedModel = selectedModel,
            isOpenRouterConfigured = viewModel.isOpenRouterConfigured,
            threadsState = copilotThreadsState,
            activeThreadId = activeThreadId,
            messagesState = activeThreadMessages,
            isStreaming = isCopilotStreaming,
            researchStatus = copilotResearchStatus,
            streamingText = streamingAssistantText,
            searchQueries = copilotSearchQueries,
            searchCitations = copilotSearchCitations,
            copilotError = copilotError,
            prefilledLotIpo = prefilledLotIpo,
            onClearPrefilledLotIpo = { prefilledLotIpo = null },
            onDismiss = viewModel::closeCopilot,
            onSelectThread = viewModel::selectCopilotThread,
            onNewThread = viewModel::startNewCopilotThread,
            onDeleteThread = viewModel::deleteCopilotThread,
            onSendPrompt = { prompt -> viewModel.sendCopilotMessage(prompt) },
            onRunMorningBrief = viewModel::runMorningBriefWorkflow,
            onRunLotCalculator = viewModel::runLotCalculatorWorkflow,
            onRunCompareIpos = viewModel::runCompareIposWorkflow,
            onRunInvestigateDrop = viewModel::runInvestigateStockDropWorkflow
        )
    }

    // Watchlist & Account Sheet
    if (showWatchlistSheet) {
        WatchlistAccountSheet(
            userEmail = userEmail,
            userDisplayName = userDisplayName,
            watchlistState = watchlistState,
            savedVerdictsState = savedVerdictsState,
            mutedIpoKeys = alertSettings.mutedIpoKeys,
            anyAlertsEnabled = alertSettings.anyAlertsEnabled,
            normalizeKey = viewModel::normalizeCompanyKey,
            onToggleIpoAlertMute = viewModel::toggleIpoAlertMute,
            onOpenAlertsCenter = {
                hasNotificationPermission = ProfitEarnNotificationHelper.hasNotificationPermission(context)
                showAlertsSheet = true
            },
            onDismiss = { showWatchlistSheet = false },
            onOpenIpo = { ipoName ->
                viewModel.selectTab(MainTab.IPO_HUB)
                viewModel.openIpoDeepDive(ipoName)
            },
            onOpenStock = { symbol ->
                viewModel.diagnoseFallingStock(symbol)
            },
            onDeleteWatchlist = viewModel::removeWatchlistById,
            onDeleteVerdict = viewModel::deleteSavedVerdict,
            onSignOut = {
                showWatchlistSheet = false
                signOutFromProfitEarn(credentialManager = credentialManager, scope = scope)
            }
        )
    }

    // Push Alerts & Watchlist Notification Center Sheet
    if (showAlertsSheet) {
        AlertsCenterSheet(
            settings = alertSettings,
            history = alertHistory,
            watchedIpoCount = watchedIpoCount,
            hasNotificationPermission = hasNotificationPermission,
            isScanningNow = isScanningAlerts,
            onDismiss = { showAlertsSheet = false },
            onRequestNotificationPermission = { requestNotificationsIfNeeded() },
            onToggleIpoOpenAlerts = { enabled ->
                if (enabled) requestNotificationsIfNeeded()
                viewModel.setIpoOpenAlertsEnabled(enabled)
            },
            onToggleIpoCloseAlerts = { enabled ->
                if (enabled) requestNotificationsIfNeeded()
                viewModel.setIpoCloseAlertsEnabled(enabled)
            },
            onToggleWatchlistOnly = viewModel::setWatchlistOnlyIpoAlerts,
            onToggleFiiAlerts = { enabled ->
                if (enabled) requestNotificationsIfNeeded()
                viewModel.setFiiFlowAlertsEnabled(enabled)
            },
            onSelectFiiThreshold = viewModel::setFiiThresholdCrores,
            onSelectIntervalHours = viewModel::setAlertSyncIntervalHours,
            onScanLiveAlertsNow = {
                requestNotificationsIfNeeded()
                viewModel.scanLiveAlertsNow()
            },
            onClearHistory = viewModel::clearAlertHistory,
            onOpenAlertTarget = { alert ->
                viewModel.handleNotificationNavigation(alert.targetTab, alert.targetIpoName)
            }
        )
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean): ImageVector = when (tab) {
    MainTab.IPO_HUB -> if (selected) Icons.Rounded.RocketLaunch else Icons.Outlined.RocketLaunch
    MainTab.DIVIDENDS -> if (selected) Icons.Rounded.Payments else Icons.Outlined.Payments
    MainTab.GLOBAL_BTC -> if (selected) Icons.Rounded.Public else Icons.Outlined.Public
    MainTab.FALLING_STOCKS -> if (selected) Icons.Rounded.TrendingDown else Icons.Outlined.TrendingDown
    MainTab.FII_RADAR -> if (selected) Icons.Rounded.AccountBalance else Icons.Outlined.AccountBalance
}
