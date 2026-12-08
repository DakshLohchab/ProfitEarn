package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalance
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.UserDataRepository
import com.example.data.model.IpoIssue
import com.example.data.model.MainTab
import com.example.data.model.UiState
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.FinancialIntelligenceRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutFromProfitEarn
import com.example.ui.components.LiveTickerStrip
import com.example.ui.components.ProfitEarnTopHeader
import com.example.ui.screens.CopilotDrawerSheet
import com.example.ui.screens.FallingStocksScreen
import com.example.ui.screens.FiiRadarScreen
import com.example.ui.screens.GlobalBitcoinScreen
import com.example.ui.screens.IpoDeepDiveModal
import com.example.ui.screens.IpoHubScreen
import com.example.ui.screens.WatchlistAccountSheet
import com.example.ui.theme.ProfitEarnTheme
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.viewmodel.ProfitEarnViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ProfitEarnRoot()
        }
    }
}

@Composable
private fun ProfitEarnRoot() {
    val context = LocalContext.current
    val themePrefs = remember(context) { ThemePreferences(context.applicationContext) }
    val isDarkTheme by themePrefs.isDarkThemeFlow.collectAsStateWithLifecycle(initialValue = true)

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
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        } else {
            val uid = user.uid
            key(uid) {
                ProfitEarnAuthenticatedApp(
                    currentUserId = uid,
                    userEmail = user.email,
                    userDisplayName = user.displayName
                )
            }
        }
    }
}

@Composable
private fun ProfitEarnAuthenticatedApp(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?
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

    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val savedVerdictsState by viewModel.savedVerdictsState.collectAsStateWithLifecycle()
    val copilotThreadsState by viewModel.copilotThreadsState.collectAsStateWithLifecycle()
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val activeThreadMessages by viewModel.activeThreadMessages.collectAsStateWithLifecycle()
    val isCopilotOpen by viewModel.isCopilotOpen.collectAsStateWithLifecycle()
    val isCopilotStreaming by viewModel.isCopilotStreaming.collectAsStateWithLifecycle()
    val copilotResearchStatus by viewModel.copilotResearchStatus.collectAsStateWithLifecycle()
    val streamingAssistantText by viewModel.streamingAssistantText.collectAsStateWithLifecycle()
    val copilotError by viewModel.copilotError.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var showWatchlistSheet by remember { mutableStateOf(false) }
    var prefilledLotIpo by remember { mutableStateOf<IpoIssue?>(null) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val watchedItems = (watchlistState as? UiState.Success)?.data.orEmpty()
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
                        onSelectModel = viewModel::selectModel,
                        onToggleTheme = viewModel::toggleTheme,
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
                                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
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
                                onOpenMorningBrief = viewModel::runMorningBriefWorkflow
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
                                onSelectTimeframe = viewModel::selectFlowTimeframe,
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
                prefilledLotIpo = issue ?: IpoIssue(
                    id = verdict.ipoName,
                    companyName = verdict.ipoName,
                    sector = "IPO",
                    boardType = "Mainboard",
                    status = com.example.data.model.IpoStatus.OPEN,
                    openDate = "",
                    closeDate = "",
                    priceBandInr = verdict.projectedListingPriceRange,
                    upperPriceInr = verdict.upperPriceInr,
                    lotSize = verdict.lotSize,
                    minRetailInvestmentInr = "",
                    issueSizeSummary = "",
                    freshVsOfs = "",
                    qibSub = "",
                    niiSub = "",
                    retailSub = "",
                    totalSub = "",
                    gmpRupeesText = verdict.expectedGainPercentRange,
                    gmpPercentEstimate = verdict.gmpPercentEstimate,
                    quickVerdict = verdict.overallVerdict
                )
                viewModel.openCopilot()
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
}

private fun tabIcon(tab: MainTab, selected: Boolean): ImageVector = when (tab) {
    MainTab.IPO_HUB -> if (selected) Icons.Rounded.RocketLaunch else Icons.Outlined.RocketLaunch
    MainTab.GLOBAL_BTC -> if (selected) Icons.Rounded.Public else Icons.Outlined.Public
    MainTab.FALLING_STOCKS -> if (selected) Icons.Rounded.TrendingDown else Icons.Outlined.TrendingDown
    MainTab.FII_RADAR -> if (selected) Icons.Rounded.AccountBalance else Icons.Outlined.AccountBalance
}
