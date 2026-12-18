package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.NewsCitation
import com.example.ui.theme.LocalProfitEarnColors

/**
 * Displays live Google Search Grounding attribution, tappable Google Search suggestions/queries,
 * and clickable web sources returned by Gemini's `Tool.googleSearch()` grounding metadata.
 */
@Composable
fun GoogleSearchGroundingCard(
    searchQueries: List<String>,
    citations: List<NewsCitation> = emptyList(),
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (searchQueries.isEmpty() && citations.isEmpty()) return

    val extended = LocalProfitEarnColors.current
    val uriHandler = LocalUriHandler.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extended.intelligenceContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("google_search_grounding_card")
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 8.dp else 10.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Attribution header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TravelExplore,
                    contentDescription = "Google Search Grounding",
                    tint = extended.intelligence,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Grounded with Google Search",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = extended.intelligence
                )
            }

            // Tappable Google Search query chips
            if (searchQueries.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    searchQueries.take(5).forEachIndexed { idx, query ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .clickable {
                                    val encoded = Uri.encode(query)
                                    runCatching {
                                        uriHandler.openUri("https://www.google.com/search?q=$encoded")
                                    }
                                }
                                .testTag("google_search_query_chip_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search on Google",
                                    tint = extended.intelligence,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = query,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Clickable Google Search web sources
            if (citations.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    citations.take(5).forEachIndexed { idx, cite ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier
                                .clickable {
                                    if (cite.url.startsWith("http")) {
                                        runCatching { uriHandler.openUri(cite.url) }
                                    }
                                }
                                .testTag("google_search_source_chip_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = cite.title.take(32),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open verified web source",
                                    tint = extended.intelligence,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
