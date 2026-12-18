package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FreeLlmModel
import com.example.data.model.NewsCitation
import com.example.data.model.TickerQuote
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

fun formatTimestampShort(timeMs: Long): String {
    val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return sdf.format(Date(timeMs))
}

fun formatPrice(price: Double, currency: String): String {
    val prefix = when (currency.uppercase()) {
        "INR" -> "₹"
        "USD" -> "$"
        "GBP" -> "£"
        "JPY" -> "¥"
        "HKD" -> "HK$"
        else -> ""
    }
    return when {
        price >= 10000.0 -> String.format(Locale.US, "%s%,.0f", prefix, price)
        price >= 100.0 -> String.format(Locale.US, "%s%,.2f", prefix, price)
        else -> String.format(Locale.US, "%s%.2f", prefix, price)
    }
}

@Composable
fun ProfitEarnTopHeader(
    selectedModel: FreeLlmModel,
    isDarkTheme: Boolean,
    watchlistCount: Int,
    alertsEnabled: Boolean,
    recentAlertsCount: Int,
    onSelectModel: (FreeLlmModel) -> Unit,
    onToggleTheme: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenWatchlist: () -> Unit,
    onOpenCopilot: () -> Unit,
    onGlobalSearch: (String) -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Brand Mark
                Image(
                    painter = painterResource(id = R.drawable.ic_profitearn_mark_1796368912584),
                    contentDescription = "ProfitEarn Logo",
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Free Model Selector Dropdown Trigger
                    Box {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = extended.bullishContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .clickable { modelMenuExpanded = true }
                                .testTag("model_selector_chip")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                if (selectedModel.usesGeminiSearch) {
                                    Icon(
                                        imageVector = Icons.Rounded.TravelExplore,
                                        contentDescription = "Google Search Grounded",
                                        tint = extended.bullish,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                }
                                Text(
                                    text = if (selectedModel.usesGeminiSearch) {
                                        selectedModel.shortLabel
                                    } else {
                                        "$0 ${selectedModel.shortLabel}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.bullish,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Switch AI model",
                                    tint = extended.bullish,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = modelMenuExpanded,
                            onDismissRequest = { modelMenuExpanded = false }
                        ) {
                            FreeLlmModel.entries.forEach { model ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = model.shortLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (model == selectedModel) extended.bullish else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = model.modelId,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        modelMenuExpanded = false
                                        onSelectModel(model)
                                    }
                                )
                            }
                        }
                    }
                }

                // Search Toggle
                IconButton(
                    onClick = { searchExpanded = !searchExpanded },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("global_search_toggle")
                ) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Global Search",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Seamless Light / Dark Financial Theme Toggle Switch
                ThemeModeToggleSwitch(
                    isDarkTheme = isDarkTheme,
                    onToggle = onToggleTheme,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )

                // Push Alerts & Watchlist Notifications
                IconButton(
                    onClick = onOpenAlerts,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("alerts_center_button")
                ) {
                    Box {
                        Icon(
                            imageVector = if (alertsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                            contentDescription = "Push Alerts and Notification Settings",
                            tint = if (alertsEnabled) extended.bullish else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        if (recentAlertsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(extended.caution)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                }

                // Watchlist & Account
                IconButton(
                    onClick = onOpenWatchlist,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("watchlist_account_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = "Watchlist and Account",
                        tint = if (watchlistCount > 0) extended.caution else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // ProfitEarn Copilot Button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extended.intelligenceContainer,
                    border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clickable { onOpenCopilot() }
                        .testTag("open_copilot_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Open ProfitEarn Copilot",
                            tint = extended.intelligence,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Copilot",
                            style = MaterialTheme.typography.labelMedium,
                            color = extended.intelligence
                        )
                    }
                }
            }

            if (searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (searchQuery.isNotBlank()) {
                                onGlobalSearch(searchQuery)
                                searchExpanded = false
                                searchQuery = ""
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (searchQuery.isNotBlank()) {
                                    onGlobalSearch(searchQuery)
                                    searchExpanded = false
                                    searchQuery = ""
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Run search")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = extended.bullish,
                        unfocusedBorderColor = extended.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("global_search_input")
                )
            }
        }
    }
}

/**
 * Tactile pill-shaped Light / Dark mode toggle switch with spring-animated sliding thumb,
 * dual Sun/Moon cues, and accessible Switch semantics (minimum 48dp touch target).
 */
@Composable
fun ThemeModeToggleSwitch(
    isDarkTheme: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors

    val trackColor by animateColorAsState(
        targetValue = if (isDarkTheme) extended.elevatedCard else extended.cautionContainer.copy(alpha = 0.85f),
        animationSpec = tween(durationMillis = 220),
        label = "theme_switch_track"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isDarkTheme) extended.intelligence.copy(alpha = 0.55f) else extended.caution.copy(alpha = 0.65f),
        animationSpec = tween(durationMillis = 220),
        label = "theme_switch_border"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (isDarkTheme) extended.intelligence else extended.caution,
        animationSpec = tween(durationMillis = 220),
        label = "theme_switch_thumb"
    )
    val thumbOffsetX by animateDpAsState(
        targetValue = if (isDarkTheme) 24.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "theme_switch_offset"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (isDarkTheme) 0f else 180f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "theme_switch_rotation"
    )

    val modeDesc = if (isDarkTheme) "Dark financial mode" else "Light financial mode"

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = "Switch between light and dark financial UI theme"
                stateDescription = modeDesc
            }
            .toggleable(
                value = isDarkTheme,
                role = Role.Switch,
                onValueChange = { onToggle() }
            )
            .testTag("theme_toggle_switch")
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = trackColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .width(50.dp)
                .height(28.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart
            ) {
                // Background passive Sun (left) & Moon (right) cues
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LightMode,
                        contentDescription = null,
                        tint = extended.caution.copy(alpha = if (isDarkTheme) 0.55f else 0.15f),
                        modifier = Modifier.size(13.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.DarkMode,
                        contentDescription = null,
                        tint = extended.intelligence.copy(alpha = if (isDarkTheme) 0.15f else 0.65f),
                        modifier = Modifier.size(13.dp)
                    )
                }

                // Sliding active circular thumb
                Surface(
                    shape = CircleShape,
                    color = thumbColor,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .offset(x = thumbOffsetX)
                        .size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .size(14.dp)
                                .rotate(iconRotation)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveTickerStrip(
    quotes: List<TickerQuote>,
    onRefreshTickers: () -> Unit
) {
    val extended = ProfitEarnThemeExtras.colors
    val scrollState = rememberScrollState()

    // Gentle auto-scroll marquee effect when quotes are loaded
    LaunchedEffect(quotes.size) {
        if (quotes.isNotEmpty()) {
            while (true) {
                delay(35)
                if (scrollState.maxValue > 0) {
                    val next = scrollState.value + 1
                    if (next >= scrollState.maxValue) {
                        scrollState.scrollTo(0)
                    } else {
                        scrollState.scrollTo(next)
                    }
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(0.5.dp, extended.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (quotes.isEmpty()) {
                Text(
                    text = "Connecting live Yahoo Finance & CoinGecko feeds (Nifty 50 • Sensex • S&P 500 • NASDAQ • BTC • USD/INR)…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable { onRefreshTickers() }
                )
            } else {
                // Repeat list twice for smooth visual loop
                val looped = quotes + quotes
                looped.forEach { q ->
                    val isUp = q.changePercent >= 0.0
                    val deltaColor = if (isUp) extended.bullish else extended.bearish
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = q.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = formatPrice(q.price, q.currency),
                            style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = String.format(Locale.US, "%s%.2f%%", if (isUp) "▲+" else "▼", q.changePercent),
                            style = TabularMonoStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = deltaColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ModuleHeaderRow(
    title: String,
    subtitle: String,
    updatedAtMs: Long?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (updatedAtMs != null) {
                    "$subtitle • ${stringResource(R.string.last_updated_prefix)} ${formatTimestampShort(updatedAtMs)}"
                } else subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier.testTag("${testTagPrefix}_refresh_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.refresh_action),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun ApiKeyNoticeBanner() {
    val extended = ProfitEarnThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extended.cautionContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, extended.caution.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = "OpenRouter API Key Notice",
                tint = extended.caution,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.missing_openrouter_key_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.missing_openrouter_key_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun VerdictPill(verdict: String) {
    val extended = ProfitEarnThemeExtras.colors
    val upper = verdict.uppercase()
    val (bg, fg) = when {
        upper.contains("STRONG APPLY") || upper == "YES" || upper.contains("BULLISH") || upper.contains("INFLOW") ->
            extended.bullishContainer to extended.bullish
        upper.contains("AVOID") || upper == "NO" || upper.contains("BEARISH") || upper.contains("OUTFLOW") ->
            extended.bearishContainer to extended.bearish
        else -> extended.cautionContainer to extended.caution
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Text(
            text = verdict,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SparklineCanvas(
    points: List<Double>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val lineColor = if (isPositive) extended.bullish else extended.bearish

    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minVal = points.minOrNull() ?: return@Canvas
        val maxVal = points.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        points.forEachIndexed { idx, value ->
            val x = idx * stepX
            val normalizedY = ((value - minVal) / range).toFloat()
            val y = size.height - (normalizedY * size.height * 0.84f) - size.height * 0.08f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun ScoreGaugeCanvas(
    score: Int,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val targetFraction = (score.coerceIn(0, 100) / 100f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 700),
        label = "score_gauge"
    )
    val gaugeColor = when {
        score >= 75 -> extended.bullish
        score >= 50 -> extended.caution
        else -> extended.bearish
    }
    val trackColor = extended.cardBorder

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 8.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = gaugeColor,
                startAngle = 140f,
                sweepAngle = 260f * animatedFraction,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = TabularMonoStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                color = gaugeColor
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DivergingFlowChartCanvas(
    fiiCrores: Double,
    diiCrores: Double,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val maxAbs = maxOf(abs(fiiCrores), abs(diiCrores), 100.0)
    val dividerColor = extended.cardBorder

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowBarRow(
            label = "FII / FPI Net",
            valueCrores = fiiCrores,
            maxAbs = maxAbs,
            positiveColor = extended.bullish,
            negativeColor = extended.bearish,
            trackColor = dividerColor
        )
        FlowBarRow(
            label = "DII Net",
            valueCrores = diiCrores,
            maxAbs = maxAbs,
            positiveColor = extended.bullish,
            negativeColor = extended.bearish,
            trackColor = dividerColor
        )
    }
}

@Composable
private fun FlowBarRow(
    label: String,
    valueCrores: Double,
    maxAbs: Double,
    positiveColor: Color,
    negativeColor: Color,
    trackColor: Color
) {
    val isPositive = valueCrores >= 0.0
    val barColor = if (isPositive) positiveColor else negativeColor
    val fraction = (abs(valueCrores) / maxAbs).toFloat().coerceIn(0.05f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format(Locale.US, "%+,.0f Cr", valueCrores),
                style = TabularMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = barColor
            )
        }
        Spacer(Modifier.height(5.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
        ) {
            drawRect(color = trackColor.copy(alpha = 0.45f))
            drawRect(
                color = barColor,
                size = Size(width = size.width * fraction, height = size.height)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CitationChipRow(
    citations: List<NewsCitation>,
    maxCount: Int = 3
) {
    if (citations.isEmpty()) return
    val uriHandler = LocalUriHandler.current
    val extended = ProfitEarnThemeExtras.colors

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        citations.take(maxCount).forEach { cite ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(0.5.dp, extended.cardBorder),
                modifier = Modifier.clickable {
                    if (cite.url.startsWith("http")) {
                        runCatching { uriHandler.openUri(cite.url) }
                    }
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = cite.source.take(22),
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.intelligence,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open source link",
                        tint = extended.intelligence,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SebiDisclaimerFooter() {
    val extended = ProfitEarnThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(0.5.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "SEBI Research Disclaimer",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.sebi_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
