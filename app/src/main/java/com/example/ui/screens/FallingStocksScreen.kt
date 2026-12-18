package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.model.FallingStockReport
import com.example.data.model.FallingStocksSnapshot
import com.example.data.model.UiState
import com.example.ui.components.ApiKeyNoticeBanner
import com.example.ui.components.CitationChipRow
import com.example.ui.components.GoogleSearchGroundingCard
import com.example.ui.components.ModuleHeaderRow
import com.example.ui.components.SebiDisclaimerFooter
import com.example.ui.components.formatPrice
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import java.util.Locale

@Composable
fun FallingStocksScreen(
    fallingState: UiState<FallingStocksSnapshot>,
    diagnosedState: UiState<FallingStockReport>?,
    watchedIds: Set<String>,
    isOpenRouterConfigured: Boolean,
    onRefresh: () -> Unit,
    onDiagnoseStock: (String) -> Unit,
    onClearDiagnosis: () -> Unit,
    onToggleWatchlist: (FallingStockReport) -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    var query by remember { mutableStateOf("") }
    val updatedAt = (fallingState as? UiState.Success)?.data?.updatedAtMs

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModuleHeaderRow(
                title = "Falling Stocks & Root-Cause",
                subtitle = "Live NSE/BSE & Global Decliners + International Triggers",
                updatedAtMs = updatedAt,
                isRefreshing = fallingState is UiState.Loading,
                onRefresh = onRefresh,
                testTagPrefix = "falling_stocks"
            )
        }

        if (!isOpenRouterConfigured) {
            item { ApiKeyNoticeBanner() }
        }

        // Instant Stock Drop Diagnoser
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        "Diagnose why any stock is falling (e.g. TCS.NS, Tata Motors, NVDA)…",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (query.isNotBlank()) {
                            onDiagnoseStock(query)
                            query = ""
                        }
                    }
                ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (query.isNotBlank()) {
                                onDiagnoseStock(query)
                                query = ""
                            }
                        },
                        modifier = Modifier.testTag("diagnose_stock_submit")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Diagnose Stock Drop")
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = extended.bearish,
                    unfocusedBorderColor = extended.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diagnose_stock_input")
            )
        }

        // Custom Diagnosed Stock Result Banner
        if (diagnosedState != null) {
            item {
                when (diagnosedState) {
                    is UiState.Loading -> {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                            border = BorderStroke(1.dp, extended.bearish.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = extended.bearish
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "Diagnosing live quote, volume spike & international sell-off catalysts…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    is UiState.Error -> {
                        Card(colors = CardDefaults.cardColors(containerColor = extended.bearishContainer)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = diagnosedState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onClearDiagnosis) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                                }
                            }
                        }
                    }
                    is UiState.Success -> {
                        val rep = diagnosedState.data
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Live Diagnosis Result",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.bearish
                                )
                                IconButton(onClick = onClearDiagnosis) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear Diagnosis")
                                }
                            }
                            FallingStockCard(
                                report = rep,
                                isWatched = watchedIds.contains(rep.ticker.lowercase()),
                                highlighted = true,
                                onToggleWatchlist = { onToggleWatchlist(rep) }
                            )
                            if (rep.googleSearchGrounded || rep.googleSearchQueries.isNotEmpty()) {
                                GoogleSearchGroundingCard(
                                    searchQueries = rep.googleSearchQueries,
                                    citations = rep.citations.filter { it.source.startsWith("Google Search") },
                                    compact = true
                                )
                            }
                        }
                    }
                }
            }
        }

        when (fallingState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = extended.bearish)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Scanning live NSE/BSE & global movers via Google Search…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = extended.bearishContainer)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(fallingState.message, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = onRefresh) { Text("Retry Scan") }
                        }
                    }
                }
            }

            is UiState.Success -> {
                if (fallingState.data.googleSearchGrounded || fallingState.data.googleSearchQueries.isNotEmpty()) {
                    item {
                        GoogleSearchGroundingCard(
                            searchQueries = fallingState.data.googleSearchQueries,
                            compact = true
                        )
                    }
                }
                items(fallingState.data.reports, key = { it.ticker }) { report ->
                    FallingStockCard(
                        report = report,
                        isWatched = watchedIds.contains(report.ticker.lowercase()) ||
                            watchedIds.contains(report.companyName.lowercase()),
                        highlighted = false,
                        onToggleWatchlist = { onToggleWatchlist(report) }
                    )
                }
            }
        }

        item { SebiDisclaimerFooter() }
    }
}

@Composable
private fun FallingStockCard(
    report: FallingStockReport,
    isWatched: Boolean,
    highlighted: Boolean,
    onToggleWatchlist: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val isDrop = report.changePercent < 0.0
    val moveColor = if (isDrop) extended.bearish else extended.bullish
    val isIntlTrigger = report.catalystBadge.contains("International", ignoreCase = true)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) extended.bearish else extended.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("falling_stock_card_${report.ticker}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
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
                        Text(
                            text = report.ticker,
                            style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = extended.intelligence
                        )
                        Text(
                            text = "• ${report.exchangeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = report.companyName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (report.price > 0) formatPrice(report.price, report.currency) else "—",
                        style = TabularMonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(Locale.US, "%+.2f%%", report.changePercent),
                        style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = moveColor
                    )
                }

                IconButton(onClick = onToggleWatchlist) {
                    Icon(
                        imageVector = if (isWatched) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Track Stock in Watchlist",
                        tint = if (isWatched) extended.caution else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Catalyst Badge + Volume Spike Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isIntlTrigger) extended.bearishContainer else extended.cautionContainer,
                    border = BorderStroke(
                        1.dp,
                        (if (isIntlTrigger) extended.bearish else extended.caution).copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = "[${report.catalystBadge}]",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isIntlTrigger) extended.bearish else extended.caution,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (report.volumeSpikeRatio >= 1.15) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = String.format(Locale.US, "Vol %.1fx Avg", report.volumeSpikeRatio),
                            style = TabularMonoStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = extended.caution,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Root-Cause Breakdown
            Text(
                text = report.rootCauseBreakdown,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // International Catalyst Highlight Box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = extended.intelligenceContainer.copy(alpha = 0.35f),
                border = BorderStroke(0.5.dp, extended.intelligence.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = "International Catalyst",
                        tint = extended.intelligence,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "International Catalyst: ${report.internationalCatalystHighlight}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            CitationChipRow(citations = report.citations, maxCount = 3)
        }
    }
}
