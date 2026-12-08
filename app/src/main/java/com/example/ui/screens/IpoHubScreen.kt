package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IpoDeepDiveVerdict
import com.example.data.model.IpoFeedSnapshot
import com.example.data.model.IpoIssue
import com.example.data.model.IpoStatus
import com.example.data.model.UiState
import com.example.ui.components.ApiKeyNoticeBanner
import com.example.ui.components.BeginnerScorecardRow
import com.example.ui.components.BeginnerSummaryAndTagsCard
import com.example.ui.components.CitationChipRow
import com.example.ui.components.IpoFinancialsChartCard
import com.example.ui.components.ModuleHeaderRow
import com.example.ui.components.ScoreGaugeCanvas
import com.example.ui.components.SebiDisclaimerFooter
import com.example.ui.components.VerdictPill
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle

@Composable
fun IpoHubScreen(
    ipoFeedState: UiState<IpoFeedSnapshot>,
    selectedStatus: IpoStatus,
    watchedIds: Set<String>,
    isOpenRouterConfigured: Boolean,
    onSelectStatus: (IpoStatus) -> Unit,
    onRefresh: () -> Unit,
    onAnalyzeIpo: (String, IpoIssue?) -> Unit,
    onToggleWatchlist: (IpoIssue) -> Unit,
    onOpenMorningBrief: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    var directIpoQuery by remember { mutableStateOf("") }
    val successSnap = (ipoFeedState as? UiState.Success)?.data
    val updatedAt = successSnap?.updatedAtMs
    val todayLabel = successSnap?.todayIstDisplay?.takeIf { it.isNotBlank() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModuleHeaderRow(
                title = "IPO Intelligence Hub",
                subtitle = if (todayLabel != null) {
                    "InvestorGain Live Mainboard & SME • $todayLabel"
                } else {
                    "InvestorGain Live Mainboard & SME Engine"
                },
                updatedAtMs = updatedAt,
                isRefreshing = ipoFeedState is UiState.Loading,
                onRefresh = onRefresh,
                testTagPrefix = "ipo_hub"
            )
        }

        if (!isOpenRouterConfigured) {
            item { ApiKeyNoticeBanner() }
        }

        // Instant IPO Lookup + Morning Brief CTA
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = directIpoQuery,
                        onValueChange = { directIpoQuery = it },
                        placeholder = {
                            Text(
                                "Search any Indian Mainboard or SME IPO by name…",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (directIpoQuery.isNotBlank()) {
                                    onAnalyzeIpo(directIpoQuery, null)
                                    directIpoQuery = ""
                                }
                            }
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    if (directIpoQuery.isNotBlank()) {
                                        onAnalyzeIpo(directIpoQuery, null)
                                        directIpoQuery = ""
                                    }
                                },
                                modifier = Modifier.testTag("ipo_lookup_submit")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Analyze IPO")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = extended.bullish,
                            unfocusedBorderColor = extended.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ipo_lookup_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val primaryTabs = listOf(IpoStatus.OPEN, IpoStatus.UPCOMING, IpoStatus.LISTED)
                        primaryTabs.forEach { status ->
                            val count = successSnap?.issues?.count { issue ->
                                when (status) {
                                    IpoStatus.UPCOMING -> issue.status == IpoStatus.UPCOMING || issue.status == IpoStatus.DRHP_PIPELINE
                                    else -> issue.status == status
                                }
                            }
                            val chipLabel = if (count != null) "${status.label} ($count)" else status.label
                            FilterChip(
                                selected = selectedStatus == status,
                                onClick = { onSelectStatus(status) },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extended.bullishContainer,
                                    selectedLabelColor = extended.bullish
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ipo_filter_${status.name.lowercase()}")
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extended.intelligenceContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenMorningBrief() }
                            .testTag("morning_brief_banner_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = "Morning Brief",
                                tint = extended.intelligence,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Run 60-Second Morning Market & IPO Brief in Copilot",
                                style = MaterialTheme.typography.labelLarge,
                                color = extended.intelligence
                            )
                        }
                    }
                }
            }
        }

        when (ipoFeedState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = extended.bullish)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Fetching live Indian IPOs, GMP & subscription from InvestorGain…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = extended.bearishContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "IPO Feed Unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = ipoFeedState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = onRefresh) {
                                Text("Retry Live Fetch")
                            }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val snap = ipoFeedState.data
                val allIssues = snap.issues

                when (selectedStatus) {
                    IpoStatus.OPEN -> {
                        val openIssues = allIssues.filter { it.status == IpoStatus.OPEN }
                        val nextUpcoming = allIssues.firstOrNull { it.status == IpoStatus.UPCOMING }
                        if (openIssues.isEmpty()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ipo_open_empty_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "No Indian IPOs Open Today (${snap.todayIstDisplay})",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "ProfitEarn strictly checks live open and close dates against today's IST calendar so closed or unscheduled issues are never shown as Open Now. Search any IPO above to run an instant Deep-Dive Verdict.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (nextUpcoming != null) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Next Scheduled Upcoming IPO",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = extended.intelligence
                                        )
                                        OutlinedButton(
                                            onClick = { onSelectStatus(IpoStatus.UPCOMING) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("View All Upcoming", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                                item(key = "next_upcoming_${nextUpcoming.id}") {
                                    val isWatched = watchedIds.contains(nextUpcoming.id.lowercase()) ||
                                        watchedIds.contains(nextUpcoming.companyName.lowercase())
                                    IpoIssueCard(
                                        issue = nextUpcoming,
                                        isWatched = isWatched,
                                        onClick = { onAnalyzeIpo(nextUpcoming.companyName, nextUpcoming) },
                                        onToggleWatchlist = { onToggleWatchlist(nextUpcoming) }
                                    )
                                }
                            }
                        } else {
                            items(openIssues, key = { it.id }) { issue ->
                                val isWatched = watchedIds.contains(issue.id.lowercase()) ||
                                    watchedIds.contains(issue.companyName.lowercase())
                                IpoIssueCard(
                                    issue = issue,
                                    isWatched = isWatched,
                                    onClick = { onAnalyzeIpo(issue.companyName, issue) },
                                    onToggleWatchlist = { onToggleWatchlist(issue) }
                                )
                            }
                        }
                    }

                    IpoStatus.UPCOMING, IpoStatus.DRHP_PIPELINE -> {
                        val confirmedUpcoming = allIssues.filter { it.status == IpoStatus.UPCOMING }
                        val drhpWatchlist = allIssues.filter { it.status == IpoStatus.DRHP_PIPELINE }

                        item {
                            Text(
                                text = "Confirmed Upcoming Schedule",
                                style = MaterialTheme.typography.titleMedium,
                                color = extended.bullish
                            )
                        }

                        if (confirmedUpcoming.isEmpty()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No upcoming Indian IPOs have confirmed future open dates published as of ${snap.todayIstDisplay}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(confirmedUpcoming, key = { it.id }) { issue ->
                                val isWatched = watchedIds.contains(issue.id.lowercase()) ||
                                    watchedIds.contains(issue.companyName.lowercase())
                                IpoIssueCard(
                                    issue = issue,
                                    isWatched = isWatched,
                                    onClick = { onAnalyzeIpo(issue.companyName, issue) },
                                    onToggleWatchlist = { onToggleWatchlist(issue) }
                                )
                            }
                        }

                        if (drhpWatchlist.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Column {
                                    Text(
                                        text = "DRHP Pipeline Watchlist (Dates TBA)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = extended.caution
                                    )
                                    Text(
                                        text = "SEBI-filed or upcoming pipeline issues without confirmed bidding dates yet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(drhpWatchlist, key = { it.id }) { issue ->
                                val isWatched = watchedIds.contains(issue.id.lowercase()) ||
                                    watchedIds.contains(issue.companyName.lowercase())
                                IpoIssueCard(
                                    issue = issue,
                                    isWatched = isWatched,
                                    onClick = { onAnalyzeIpo(issue.companyName, issue) },
                                    onToggleWatchlist = { onToggleWatchlist(issue) }
                                )
                            }
                        }
                    }

                    IpoStatus.LISTED -> {
                        val listedIssues = allIssues.filter { it.status == IpoStatus.LISTED }
                        if (listedIssues.isEmpty()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ipo_listed_empty_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "No Verified Recent Listings Found",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Only IPOs with confirmed NSE/BSE listing dates within the last 30 days and verified issue details appear here. Search any listed IPO name above to run an instant Deep-Dive.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(listedIssues, key = { it.id }) { issue ->
                                val isWatched = watchedIds.contains(issue.id.lowercase()) ||
                                    watchedIds.contains(issue.companyName.lowercase())
                                IpoIssueCard(
                                    issue = issue,
                                    isWatched = isWatched,
                                    onClick = { onAnalyzeIpo(issue.companyName, issue) },
                                    onToggleWatchlist = { onToggleWatchlist(issue) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item { SebiDisclaimerFooter() }
    }
}

@Composable
private fun IpoIssueCard(
    issue: IpoIssue,
    isWatched: Boolean,
    onClick: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("ipo_card_${issue.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = issue.boardType.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = issue.sector,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = issue.companyName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val scheduleLine = when {
                        issue.openDate == issue.closeDate -> issue.openDate
                        issue.closeDate.startsWith("Listed ", ignoreCase = true) -> "${issue.openDate} • ${issue.closeDate}"
                        else -> "${issue.openDate} → ${issue.closeDate}"
                    }
                    Text(
                        text = scheduleLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onToggleWatchlist,
                    modifier = Modifier.testTag("ipo_bookmark_${issue.id}")
                ) {
                    Icon(
                        imageVector = if (isWatched) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Bookmark IPO",
                        tint = if (isWatched) extended.caution else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Verdict & GMP strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VerdictPill(issue.quickVerdict)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (issue.gmpPercentEstimate >= 0) extended.bullishContainer.copy(alpha = 0.55f) else extended.bearishContainer.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = "GMP: ${issue.gmpRupeesText}",
                        style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = if (issue.gmpPercentEstimate >= 0) extended.bullish else extended.bearish,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Pricing & Issue Metrics Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricCell("Price Band", issue.priceBandInr, Modifier.weight(1f))
                MetricCell("Lot / Min Retail", "${if (issue.lotSize > 0) "${issue.lotSize} sh" else "—"} • ${issue.minRetailInvestmentInr}", Modifier.weight(1.2f))
                MetricCell("Issue Size", issue.issueSizeSummary, Modifier.weight(0.9f))
            }

            val detailSummary = if (
                issue.freshVsOfs.startsWith("Est. Listing", ignoreCase = true) ||
                issue.freshVsOfs.startsWith("Tap card", ignoreCase = true) ||
                issue.freshVsOfs.startsWith("Filed with", ignoreCase = true)
            ) {
                issue.freshVsOfs
            } else {
                "Issue Details: ${issue.freshVsOfs}"
            }
            Text(
                text = detailSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Live Subscription Multiples Row
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SubColumn("QIB", issue.qibSub)
                    SubColumn("NII", issue.niiSub)
                    SubColumn("Retail", issue.retailSub)
                    SubColumn("Total", issue.totalSub, highlight = true)
                }
            }

            CitationChipRow(citations = issue.citations, maxCount = 2)
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SubColumn(label: String, value: String, highlight: Boolean = false) {
    val extended = ProfitEarnThemeExtras.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularMonoStyle.copy(
                fontSize = 12.sp,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (highlight) extended.bullish else MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IpoDeepDiveModal(
    ipoName: String,
    issueContext: IpoIssue?,
    state: UiState<IpoDeepDiveVerdict>,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSaveVerdict: (IpoDeepDiveVerdict) -> Unit,
    onOpenLotCalculator: (IpoDeepDiveVerdict, IpoIssue?) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = ProfitEarnThemeExtras.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "IPO Decision Engine",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.bullish
                    )
                    Text(
                        text = ipoName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh IPO Deep-Dive")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            when (state) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = extended.bullish)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Grounding GMP, QIB momentum & DRHP financials via OpenRouter free model…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extended.bearish
                    )
                    Button(onClick = onRefresh) { Text("Retry Analysis") }
                }

                is UiState.Success -> {
                    val v = state.data

                    // Live Status & Dates Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VerdictPill(v.liveStatusLabel)
                        Text(
                            text = v.issueDatesSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Overall Verdict Banner + 0-100 Score Gauge
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScoreGaugeCanvas(
                                score = v.profitEarnScore,
                                modifier = Modifier.size(86.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VerdictPill(v.overallVerdict)
                                Text(
                                    text = v.plainEnglishReasoning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Model: ${v.modelUsed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Beginner Plain-English Summary & Health Tags
                    BeginnerSummaryAndTagsCard(
                        beginnerSummary = v.beginnerSummary.ifBlank { v.plainEnglishReasoning },
                        healthTags = v.healthTags
                    )

                    // Interactive Yearly / Quarterly Financial Bar Graph (Revenue, Profit, Assets & Margin)
                    IpoFinancialsChartCard(
                        yearlyData = v.yearlyFinancials,
                        quarterlyData = v.quarterlyFinancials,
                        unitLabel = v.financialUnitLabel.ifBlank { "₹ Crores" },
                        dataNote = v.financialDataNote
                    )

                    // Listing Gain Analysis & Estimator
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Good for Listing Gain?",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                VerdictPill(v.goodForListingGain)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MetricCell("Projected Listing (₹)", v.projectedListingPriceRange, Modifier.weight(1f))
                                MetricCell("Expected Gain / Loss", v.expectedGainPercentRange, Modifier.weight(1f))
                            }
                            Text(
                                text = v.gmpAndMomentumNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Long-Term Investment Analysis (3-5+ Years) with Beginner Metric Explainers
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Long-Term (3–5+ Years)?",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Tap any ? icon for a simple beginner explanation",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                VerdictPill(v.goodForLongTerm)
                            }
                            HorizontalDivider(color = extended.cardBorder)
                            BeginnerScorecardRow(
                                label = "Revenue & PAT Growth",
                                value = v.scorecard.revenuePatGrowth,
                                beginnerExplanation = "Shows how fast the company's total sales (Revenue) and final profit after tax (PAT) are growing each year. Consistent growth in both is a healthy sign."
                            )
                            BeginnerScorecardRow(
                                label = "P/E vs Listed Peers",
                                value = v.scorecard.peVsPeers,
                                beginnerExplanation = "Price-to-Earnings (P/E) compares the IPO price to its yearly profit per share. Lower than similar listed companies usually means a fairer price; much higher means it is priced expensively."
                            )
                            BeginnerScorecardRow(
                                label = "ROE / ROCE",
                                value = v.scorecard.roeRoce,
                                beginnerExplanation = "Measures how efficiently the company turns invested money into profit. For beginners, numbers consistently above 15% generally signal a strong, well-run business."
                            )
                            BeginnerScorecardRow(
                                label = "Debt-to-Equity",
                                value = v.scorecard.debtToEquity,
                                beginnerExplanation = "Compares borrowed loans against the company's own money. Under 0.5x (or debt-free) is safer because less profit goes toward paying interest."
                            )
                            BeginnerScorecardRow(
                                label = "Post-Issue Promoter Holding",
                                value = v.scorecard.promoterHoldingPostIssue,
                                beginnerExplanation = "The percentage of the company founders still own after the IPO. High promoter ownership (often 50%+) means founders still have strong skin in the game."
                            )
                            BeginnerScorecardRow(
                                label = "Business Moat",
                                value = v.scorecard.businessMoat,
                                beginnerExplanation = "The company's unique competitive advantage—such as brand loyalty, scale, or patents—that makes it hard for rivals to steal its customers."
                            )

                            if (v.scorecard.drhpRisks.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = "DRHP Risk Factors",
                                        tint = extended.caution,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Key DRHP / RHP Risk Factors",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = extended.caution
                                    )
                                }
                                v.scorecard.drhpRisks.forEach { risk ->
                                    Text(
                                        text = "• $risk",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Citations
                    if (v.citations.isNotEmpty()) {
                        Text(
                            text = "Grounded Source Citations",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        CitationChipRow(citations = v.citations, maxCount = 6)
                    }

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onSaveVerdict(v) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_ipo_verdict_button")
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Verdict")
                        }
                        OutlinedButton(
                            onClick = { onOpenLotCalculator(v, issueContext) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_lot_calc_from_verdict")
                        ) {
                            Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lot Profit Calc")
                        }
                    }

                    SebiDisclaimerFooter()
                }
            }
        }
    }
}
