package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.calculator.IpoProfitCalculatorEngine
import com.example.data.model.DividendFilter
import com.example.data.model.DividendSortMode
import com.example.data.model.DividendStockItem
import com.example.data.model.DividendTrackerSnapshot
import com.example.data.model.UiState
import com.example.ui.components.CitationChipRow
import com.example.ui.components.ModuleHeaderRow
import com.example.ui.components.SebiDisclaimerFooter
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import java.util.Locale

@Composable
fun DividendTrackerScreen(
    dividendState: UiState<DividendTrackerSnapshot>,
    selectedFilter: DividendFilter,
    selectedSort: DividendSortMode,
    watchedIds: Set<String>,
    onSelectFilter: (DividendFilter) -> Unit,
    onSelectSort: (DividendSortMode) -> Unit,
    onRefresh: () -> Unit,
    onToggleWatchlist: (DividendStockItem) -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val uriHandler = LocalUriHandler.current
    var searchQuery by remember { mutableStateOf("") }
    var showBeginnerTip by remember { mutableStateOf(false) }
    var activeCalcItem by remember { mutableStateOf<DividendStockItem?>(null) }

    val successSnap = (dividendState as? UiState.Success)?.data
    val updatedAt = successSnap?.updatedAtMs
    val todayLabel = successSnap?.todayIstDisplay?.takeIf { it.isNotBlank() }
    val dividendItems = successSnap?.items.orEmpty()
    val filteredDividends = remember(dividendItems, searchQuery, selectedFilter, selectedSort) {
        val trimmedQuery = searchQuery.trim()
        dividendItems
            .filter { item ->
                val matchesQuery = trimmedQuery.isBlank() ||
                    item.symbol.contains(trimmedQuery, ignoreCase = true) ||
                    item.companyName.contains(trimmedQuery, ignoreCase = true)
                val matchesFilter = when (selectedFilter) {
                    DividendFilter.ALL -> true
                    DividendFilter.THIS_WEEK -> item.daysUntilExDate <= 7
                    DividendFilter.HIGH_YIELD -> item.displayYieldPercent >= 3.0
                    DividendFilter.INTERIM -> item.dividendType.equals("Interim", ignoreCase = true)
                    DividendFilter.FINAL -> item.dividendType.equals("Final", ignoreCase = true)
                }
                matchesQuery && matchesFilter
            }
            .let { list ->
                when (selectedSort) {
                    DividendSortMode.SOONEST_EX_DATE ->
                        list.sortedWith(compareBy<DividendStockItem> { it.daysUntilExDate }.thenByDescending { it.displayYieldPercent })
                    DividendSortMode.HIGHEST_YIELD ->
                        list.sortedWith(compareByDescending<DividendStockItem> { it.displayYieldPercent }.thenBy { it.daysUntilExDate })
                }
            }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dividend_tracker_list"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModuleHeaderRow(
                title = "Indian Dividend Tracker",
                subtitle = if (todayLabel != null) {
                    "Live NSE Upcoming Ex-Dates & Yields • $todayLabel"
                } else {
                    "Live NSE Upcoming Ex-Dates & Expected Yields"
                },
                updatedAtMs = updatedAt,
                isRefreshing = dividendState is UiState.Loading,
                onRefresh = onRefresh,
                testTagPrefix = "dividend_tracker"
            )
        }

        // Collapsible Beginner Tip: How Ex-Dividend Dates Work
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extended.intelligenceContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showBeginnerTip = !showBeginnerTip }
                    .testTag("dividend_beginner_tip_toggle")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "How Ex-Dividend Date works",
                            tint = extended.intelligence,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "New to dividends? Buy 1 trading day BEFORE Ex-Date to earn cash",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = extended.intelligence,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showBeginnerTip) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = extended.intelligence
                        )
                    }
                    AnimatedVisibility(visible = showBeginnerTip) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            HorizontalDivider(color = extended.intelligence.copy(alpha = 0.25f))
                            Text(
                                text = "• Ex-Dividend Date: The cut-off day. If you buy on or after the Ex-Date, you do NOT get this dividend. Buy at least 1 trading day earlier.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "• Expected Dividend Yield (%): Annual cash dividends divided by the current share price. For example, a 4% yield means ₹400/year for every ₹10,000 invested.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "• Direct Bank Credit: Approved dividends are credited straight to your linked bank account, usually within 15–30 days after the record date.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        when (dividendState) {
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
                                text = "Fetching upcoming NSE ex-dividend dates & live share yields…",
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
                                text = "Dividend Feed Unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = dividendState.message,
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
                val snap = dividendState.data
                val allItems = snap.items

                // Summary Strip (3 Live Stat Cards)
                if (allItems.isNotEmpty()) {
                    val topYieldStock = allItems.maxByOrNull { it.displayYieldPercent }
                    val soonest = allItems.minByOrNull { it.daysUntilExDate }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DividendSummaryTile(
                                label = "Upcoming",
                                value = "${allItems.size} Stocks",
                                sub = "${allItems.count { it.daysUntilExDate <= 7 }} in next 7d",
                                accent = extended.intelligence,
                                modifier = Modifier.weight(1f)
                            )
                            DividendSummaryTile(
                                label = "Top Yield",
                                value = if ((topYieldStock?.displayYieldPercent ?: 0.0) > 0.0) {
                                    String.format(Locale.US, "%.2f%%", topYieldStock!!.displayYieldPercent)
                                } else "—",
                                sub = topYieldStock?.symbol ?: "Checking",
                                accent = extended.bullish,
                                modifier = Modifier.weight(1f)
                            )
                            DividendSummaryTile(
                                label = "Next Ex-Date",
                                value = soonest?.exDateDisplay?.substringBeforeLast(" ") ?: "—",
                                sub = soonest?.let { formatCountdown(it.daysUntilExDate) } ?: "—",
                                accent = extended.caution,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Search, Filter & Sort Controls Card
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
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        text = "Filter by NSE symbol or company (e.g. ITC, ONGC, TCS)…",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search dividends",
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = extended.bullish,
                                    unfocusedBorderColor = extended.cardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dividend_search_input")
                            )

                            // Filter Chips Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DividendFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = selectedFilter == filter,
                                        onClick = { onSelectFilter(filter) },
                                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = extended.bullishContainer,
                                            selectedLabelColor = extended.bullish
                                        ),
                                        modifier = Modifier.testTag("dividend_filter_${filter.name.lowercase()}")
                                    )
                                }
                            }

                            // Sort Mode Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sort,
                                    contentDescription = "Sort dividends",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Sort:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                DividendSortMode.entries.forEach { mode ->
                                    val selected = selectedSort == mode
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) extended.intelligenceContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) extended.intelligence.copy(alpha = 0.5f) else extended.cardBorder
                                        ),
                                        modifier = Modifier
                                            .clickable { onSelectSort(mode) }
                                            .testTag("dividend_sort_${mode.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) extended.intelligence else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val filtered = filteredDividends

                if (filtered.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dividend_empty_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (allItems.isEmpty()) {
                                        "No Upcoming NSE Ex-Dividend Dates Found Right Now"
                                    } else {
                                        "No Dividends Match This Filter"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (allItems.isEmpty()) {
                                        "Exchange corporate action calendars update continuously on trading days. Check live Indian dividend announcements below or tap Refresh."
                                    } else {
                                        "Try switching back to 'All Upcoming' or clearing your search query to see all ${allItems.size} scheduled Indian stock dividends."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        val isWatched = watchedIds.contains(item.symbol.lowercase()) ||
                            watchedIds.contains("${item.symbol.lowercase()}.ns") ||
                            watchedIds.contains(item.companyName.lowercase())
                        DividendStockCard(
                            item = item,
                            isWatched = isWatched,
                            onClickCard = { activeCalcItem = item },
                            onToggleWatchlist = { onToggleWatchlist(item) }
                        )
                    }
                }

                // Live 72h Corporate Dividend News Headlines
                if (snap.newsHeadlines.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Latest Indian Dividend Announcements (72h)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    itemsIndexed(
                        items = snap.newsHeadlines.distinctBy { it.url }.take(6),
                        key = { idx, item -> "${idx}_${item.url}" }
                    ) { _, cite ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extended.elevatedCard,
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (cite.url.startsWith("http")) {
                                        runCatching { uriHandler.openUri(cite.url) }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cite.title,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "${cite.source}${if (cite.publishedAt.isNotBlank()) " • ${cite.publishedAt}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extended.intelligence
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Read dividend announcement",
                                    tint = extended.intelligence,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (snap.sourcesUsed.isNotEmpty()) {
                    item {
                        CitationChipRow(citations = snap.sourcesUsed, maxCount = 4)
                    }
                }
            }
        }

        item { SebiDisclaimerFooter() }
    }

    // Interactive Dividend Cash Payout Estimator Modal Sheet
    activeCalcItem?.let { selected ->
        DividendIncomeCalculatorSheet(
            item = selected,
            onDismiss = { activeCalcItem = null }
        )
    }
}

@Composable
private fun DividendSummaryTile(
    label: String,
    value: String,
    sub: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extended.elevatedCard,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = TabularMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DividendStockCard(
    item: DividendStockItem,
    isWatched: Boolean,
    onClickCard: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val isUrgent = item.daysUntilExDate <= 3
    val countdownBg = when {
        item.daysUntilExDate == 0 -> extended.bearishContainer
        isUrgent -> extended.bullishContainer
        else -> extended.intelligenceContainer
    }
    val countdownFg = when {
        item.daysUntilExDate == 0 -> extended.bearish
        isUrgent -> extended.bullish
        else -> extended.intelligence
    }
    val yieldHigh = item.displayYieldPercent >= 3.0

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClickCard() }
            .testTag("dividend_card_${item.symbol.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Symbol + Type + Company Name + Actions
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
                            color = extended.intelligenceContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = item.symbol,
                                style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = extended.intelligence,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = item.dividendType.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = countdownBg.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = formatCountdown(item.daysUntilExDate),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = countdownFg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.companyName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onClickCard,
                        modifier = Modifier.testTag("dividend_calc_${item.symbol.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Calculate,
                            contentDescription = "Estimate dividend payout for ${item.companyName}",
                            tint = extended.bullish
                        )
                    }
                    IconButton(
                        onClick = onToggleWatchlist,
                        modifier = Modifier.testTag("dividend_bookmark_${item.symbol.lowercase()}")
                    ) {
                        Icon(
                            imageVector = if (isWatched) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Bookmark ${item.companyName}",
                            tint = if (isWatched) extended.caution else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Metrics Grid: Dividend Amount | Live LTP | Expected Dividend Yield
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dividend / Sh",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (item.dividendAmountInr > 0.0) {
                                String.format(Locale.US, "₹%.2f", item.dividendAmountInr)
                            } else {
                                "Declared"
                            },
                            style = TabularMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            color = extended.bullish
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Share Price",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (item.currentPriceInr > 0.0) {
                                String.format(Locale.US, "₹%,.1f", item.currentPriceInr)
                            } else {
                                "—"
                            },
                            style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (item.currentPriceInr > 0.0) {
                            Text(
                                text = String.format(Locale.US, "%+.2f%%", item.priceChangePercent),
                                style = TabularMonoStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                color = if (item.priceChangePercent >= 0.0) extended.bullish else extended.bearish
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1.05f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = if (item.isAnnualizedYield) "Est. Annual Yield" else "Payout Yield",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (item.displayYieldPercent > 0.0) {
                                String.format(Locale.US, "%.2f%%", item.displayYieldPercent)
                            } else {
                                "TBA"
                            },
                            style = TabularMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            color = if (yieldHigh) extended.bullish else MaterialTheme.colorScheme.onSurface
                        )
                        if (item.isAnnualizedYield && item.payoutYieldPercent > 0.0) {
                            Text(
                                text = String.format(Locale.US, "This payout: %.2f%%", item.payoutYieldPercent),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Ex-Date & Record Date Footer Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = extended.intelligence,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Ex-Date: ${item.exDateDisplay}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (item.recordDateDisplay != "TBA") "Rec: ${item.recordDateDisplay}" else item.sourceName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DividendIncomeCalculatorSheet(
    item: DividendStockItem,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = ProfitEarnThemeExtras.colors
    var sharesText by remember(item.id) { mutableStateOf("100") }

    val shares = sharesText.toIntOrNull() ?: 0
    val upcomingCashInr = shares * item.dividendAmountInr
    val estAnnualCashInr = shares * maxOf(item.trailing12mDividendInr, item.dividendAmountInr)
    val positionValueInr = shares * item.currentPriceInr
    val tdsApplies = estAnnualCashInr > 10_000.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extended.bullishContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Payments,
                        contentDescription = null,
                        tint = extended.bullish,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dividend Payout Estimator",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${item.companyName} (${item.symbol})",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.bullish,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close estimator")
                }
            }

            // Hero Cash Payout Box
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                border = BorderStroke(1.2.dp, extended.bullish.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(extended.bullishContainer.copy(alpha = 0.55f), extended.elevatedCard)
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "UPCOMING DIVIDEND PAYOUT (${item.dividendType.uppercase(Locale.US)})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = extended.bullish
                        )
                        Text(
                            text = if (item.dividendAmountInr > 0.0 && shares > 0) {
                                IpoProfitCalculatorEngine.formatInr(upcomingCashInr, showDecimals = true)
                            } else "₹0",
                            style = TabularMonoStyle.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                            color = extended.bullish,
                            modifier = Modifier.testTag("dividend_calc_payout_headline")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Est. Annual Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (estAnnualCashInr > 0.0) {
                                        "${IpoProfitCalculatorEngine.formatInr(estAnnualCashInr)} / yr"
                                    } else "—",
                                    style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Investment Value", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (positionValueInr > 0.0) {
                                        IpoProfitCalculatorEngine.formatInr(positionValueInr)
                                    } else "—",
                                    style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Shares Input + Quick Preset Chips
            OutlinedTextField(
                value = sharesText,
                onValueChange = { sharesText = it.filter { ch -> ch.isDigit() }.take(7) },
                label = { Text("Number of Shares Held") },
                suffix = { Text("shares", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = extended.bullish,
                    unfocusedBorderColor = extended.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dividend_calc_shares_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(10, 50, 100, 250, 500, 1000).forEach { qty ->
                    val selected = shares == qty
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) extended.bullishContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (selected) extended.bullish.copy(alpha = 0.6f) else extended.cardBorder),
                        modifier = Modifier.clickable { sharesText = qty.toString() }
                    ) {
                        Text(
                            text = "$qty sh",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) extended.bullish else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Buy-Before & Tax Note
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "Eligibility Deadline: Buy before ${item.exDateDisplay}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = extended.intelligence
                    )
                    if (item.purposeRaw.isNotBlank()) {
                        Text(
                            text = "Exchange Notice: ${item.purposeRaw}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (tdsApplies) {
                            "Tax Note: Annual dividend from this company exceeds ₹10,000, so 10% TDS may be deducted automatically (refundable/adjustable when filing ITR)."
                        } else {
                            "Tax Note: Under Indian tax rules, dividends are taxed at your income slab rate; companies deduct 10% TDS only if yearly payout from a single company exceeds ₹10,000."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatCountdown(daysUntil: Int): String = when {
    daysUntil < 0 -> "EX-DATE PASSED"
    daysUntil == 0 -> "EX-DATE TODAY"
    daysUntil == 1 -> "TOMORROW"
    else -> "IN ${daysUntil}D"
}
