package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BitcoinMetrics
import com.example.data.model.GlobalMarketSnapshot
import com.example.data.model.MacroNewsItem
import com.example.data.model.TickerQuote
import com.example.data.model.UiState
import com.example.ui.components.ApiKeyNoticeBanner
import com.example.ui.components.GoogleSearchGroundingCard
import com.example.ui.components.ModuleHeaderRow
import com.example.ui.components.SebiDisclaimerFooter
import com.example.ui.components.SparklineCanvas
import com.example.ui.components.VerdictPill
import com.example.ui.components.formatPrice
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import java.util.Locale

@Composable
fun GlobalBitcoinScreen(
    globalState: UiState<GlobalMarketSnapshot>,
    isOpenRouterConfigured: Boolean,
    onRefresh: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val uriHandler = LocalUriHandler.current
    val updatedAt = (globalState as? UiState.Success)?.data?.updatedAtMs

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModuleHeaderRow(
                title = "Global Markets & Bitcoin Watch",
                subtitle = "US, Asia, Europe, Brent Crude, FX & Crypto Desk",
                updatedAtMs = updatedAt,
                isRefreshing = globalState is UiState.Loading,
                onRefresh = onRefresh,
                testTagPrefix = "global_btc"
            )
        }

        if (!isOpenRouterConfigured) {
            item { ApiKeyNoticeBanner() }
        }

        when (globalState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = extended.intelligence)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Fetching global indices, CoinGecko BTC & macro headlines…",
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
                            Text(globalState.message, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val snap = globalState.data

                if (snap.googleSearchGrounded || snap.googleSearchQueries.isNotEmpty() || snap.googleSearchCitations.isNotEmpty()) {
                    item {
                        GoogleSearchGroundingCard(
                            searchQueries = snap.googleSearchQueries,
                            citations = snap.googleSearchCitations,
                            compact = true
                        )
                    }
                }

                // Bitcoin & Crypto Hero Desk
                item {
                    BitcoinDeskCard(
                        btc = snap.bitcoin,
                        onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } }
                    )
                }

                // Global Indices & Macro Strip (2-column pairs)
                item {
                    Text(
                        text = "Global Indices & Macro Strip",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                val rows = snap.indices.chunked(2)
                items(rows) { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPair.forEach { quote ->
                            IndexSparklineCard(
                                quote = quote,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowPair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // Global Macro News with India Equity Impact
                item {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Global Macro News & India Impact",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = extended.bullishContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "Live • Last 72h",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.bullish,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (snap.macroNews.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No global macro headlines published within the last 72 hours. Tap refresh to poll live RSS feeds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(snap.macroNews) { news ->
                        MacroNewsCard(
                            item = news,
                            onOpenUrl = { if (news.url.startsWith("http")) runCatching { uriHandler.openUri(news.url) } }
                        )
                    }
                }
            }
        }

        item { SebiDisclaimerFooter() }
    }
}

@Composable
private fun BitcoinDeskCard(
    btc: BitcoinMetrics,
    onOpenUrl: (String) -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val isUp = btc.change24hPercent >= 0.0
    val deltaColor = if (isUp) extended.bullish else extended.bearish

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.caution.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extended.cautionContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CurrencyBitcoin,
                            contentDescription = "Bitcoin",
                            tint = extended.caution,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Bitcoin & Crypto Desk",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Live CoinGecko USD & INR Feed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                VerdictPill(btc.sentimentLabel)
            }

            // Live USD & INR prices
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = if (btc.priceUsd > 0) String.format(Locale.US, "$%,.0f", btc.priceUsd) else "—",
                        style = TabularMonoStyle.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (btc.priceInr > 0) String.format(Locale.US, "₹%,.0f INR", btc.priceInr) else "INR syncing…",
                        style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isUp) extended.bullishContainer else extended.bearishContainer
                ) {
                    Text(
                        text = String.format(Locale.US, "%+.2f%% (24h)", btc.change24hPercent),
                        style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = deltaColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 24h Low - High Range Indicator Bar
            val low = btc.low24hUsd
            val high = btc.high24hUsd
            val posFraction = if (high > low && btc.priceUsd > 0) {
                ((btc.priceUsd - low) / (high - low)).toFloat().coerceIn(0.05f, 0.95f)
            } else 0.5f

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "24h Low: ${if (low > 0) String.format(Locale.US, "$%,.0f", low) else "—"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "24h High: ${if (high > 0) String.format(Locale.US, "$%,.0f", high) else "—"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val trackColor = extended.cardBorder
                val fillColor = extended.caution
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                ) {
                    drawRect(color = trackColor)
                    drawRect(color = fillColor.copy(alpha = 0.7f), size = Size(size.width * posFraction, size.height))
                    drawCircle(
                        color = fillColor,
                        radius = size.height * 0.75f,
                        center = Offset(size.width * posFraction, size.height / 2f)
                    )
                }
            }

            // Live Bitcoin News Feed with 2-line impact summaries
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Bitcoin & ETF Flow Headlines",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = extended.bullishContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "Last 72h",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.bullish,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (btc.newsItems.isEmpty()) {
                Text(
                    text = "No Bitcoin headlines published in the last 72 hours. Pull or tap refresh to re-check.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                btc.newsItems.take(4).forEach { news ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (news.url.startsWith("http")) onOpenUrl(news.url) }
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    text = news.headline,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open Bitcoin Article",
                                    tint = extended.intelligence,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = news.impactSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${news.source} • ${news.publishedAt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.intelligence
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IndexSparklineCard(
    quote: TickerQuote,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val isUp = quote.changePercent >= 0.0
    val deltaColor = if (isUp) extended.bullish else extended.bearish

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = quote.region.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "%+.2f%%", quote.changePercent),
                    style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = deltaColor
                )
            }
            Text(
                text = quote.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatPrice(quote.price, quote.currency),
                style = TabularMonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            SparklineCanvas(
                points = quote.sparkline,
                isPositive = isUp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            )
        }
    }
}

@Composable
private fun MacroNewsCard(
    item: MacroNewsItem,
    onOpenUrl: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenUrl() }
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.source} • ${item.publishedAt}",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.intelligence,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                VerdictPill("INDIA: ${item.impactDirection}")
            }
            Text(
                text = item.headline,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "India Equities Takeaway: ${item.indiaEquityImpact}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(9.dp)
                )
            }
        }
    }
}
