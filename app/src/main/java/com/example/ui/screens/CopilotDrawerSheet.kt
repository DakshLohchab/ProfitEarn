package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CopilotMessage
import com.example.data.model.CopilotThread
import com.example.data.model.CopilotWorkflow
import com.example.data.model.FreeLlmModel
import com.example.data.model.IpoIssue
import com.example.data.model.NewsCitation
import com.example.data.model.UiState
import com.example.ui.components.ApiKeyNoticeBanner
import com.example.ui.components.CopilotFormattedContent
import com.example.ui.components.GoogleSearchGroundingCard
import com.example.ui.theme.ProfitEarnThemeExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CopilotDrawerSheet(
    contextLabel: String,
    selectedModel: FreeLlmModel,
    isOpenRouterConfigured: Boolean,
    threadsState: UiState<List<CopilotThread>>,
    activeThreadId: String?,
    messagesState: UiState<List<CopilotMessage>>,
    isStreaming: Boolean,
    researchStatus: String?,
    streamingText: String,
    searchQueries: List<String> = emptyList(),
    searchCitations: List<NewsCitation> = emptyList(),
    copilotError: String?,
    prefilledLotIpo: IpoIssue?,
    onClearPrefilledLotIpo: () -> Unit,
    onDismiss: () -> Unit,
    onSelectThread: (String) -> Unit,
    onNewThread: () -> Unit,
    onDeleteThread: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onRunMorningBrief: () -> Unit,
    onRunLotCalculator: (ipoName: String, upperBand: Double, lotSize: Int, gmpPct: Double, retailSub: Double, lots: Int) -> Unit,
    onRunCompareIpos: (String, String) -> Unit,
    onRunInvestigateDrop: (String) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = ProfitEarnThemeExtras.colors
    var inputText by remember { mutableStateOf("") }
    var historyMenuExpanded by remember { mutableStateOf(false) }

    var showLotDialog by remember { mutableStateOf(prefilledLotIpo != null) }
    var showCompareDialog by remember { mutableStateOf(false) }
    var showInvestigateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(prefilledLotIpo) {
        if (prefilledLotIpo != null) {
            showLotDialog = true
        }
    }

    val isBusy = isStreaming || !researchStatus.isNullOrBlank()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val threads = (threadsState as? UiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingText.length, researchStatus) {
        val count = messages.size + (if (isBusy) 1 else 0)
        if (count > 0) {
            val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItemsCount = listState.layoutInfo.totalItemsCount
            val isNearBottom = totalItemsCount == 0 || lastVisibleIndex >= (totalItemsCount - 3).coerceAtLeast(0)
            if (isNearBottom) {
                listState.animateScrollToItem((count - 1).coerceAtLeast(0))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp)
        ) {
            // Copilot Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extended.intelligenceContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = extended.intelligence,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.copilot_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            selectedModel.usesGeminiSearch || !isOpenRouterConfigured ->
                                "$contextLabel • Gemini 4 + Google Search"
                            else ->
                                "$contextLabel • ${selectedModel.shortLabel} via OpenRouter ($0)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.bullish,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Cloud Thread History Picker
                Box {
                    IconButton(
                        onClick = { historyMenuExpanded = true },
                        modifier = Modifier.testTag("copilot_history_button")
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = "Saved Copilot Threads")
                    }
                    DropdownMenu(
                        expanded = historyMenuExpanded,
                        onDismissRequest = { historyMenuExpanded = false }
                    ) {
                        if (threads.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No saved cloud sessions yet") },
                                onClick = { historyMenuExpanded = false }
                            )
                        } else {
                            threads.take(8).forEach { thread ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = thread.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = thread.contextLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    onDeleteThread(thread.id)
                                                    historyMenuExpanded = false
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete Thread",
                                                    tint = extended.bearish,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        historyMenuExpanded = false
                                        onSelectThread(thread.id)
                                    }
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onNewThread,
                    modifier = Modifier.testTag("copilot_new_chat_button")
                ) {
                    Icon(Icons.Rounded.AddComment, contentDescription = "New Chat")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Copilot")
                }
            }

            Spacer(Modifier.height(8.dp))

            // 4 One-Click Workflow Automation Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WorkflowChip(
                    icon = Icons.Rounded.WbSunny,
                    label = CopilotWorkflow.MORNING_BRIEF.chipTitle,
                    enabled = !isBusy,
                    onClick = onRunMorningBrief,
                    tag = "workflow_morning_brief"
                )
                WorkflowChip(
                    icon = Icons.Rounded.Calculate,
                    label = CopilotWorkflow.LOT_CALCULATOR.chipTitle,
                    enabled = !isBusy,
                    onClick = { showLotDialog = true },
                    tag = "workflow_lot_calc"
                )
                WorkflowChip(
                    icon = Icons.Rounded.CompareArrows,
                    label = CopilotWorkflow.COMPARE_IPOS.chipTitle,
                    enabled = !isBusy,
                    onClick = { showCompareDialog = true },
                    tag = "workflow_compare_ipos"
                )
                WorkflowChip(
                    icon = Icons.Rounded.TrendingDown,
                    label = CopilotWorkflow.INVESTIGATE_DROP.chipTitle,
                    enabled = !isBusy,
                    onClick = { showInvestigateDialog = true },
                    tag = "workflow_investigate_drop"
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = extended.cardBorder)

            if (!isOpenRouterConfigured) {
                Spacer(Modifier.height(8.dp))
                ApiKeyNoticeBanner()
            }

            // Messages Stream List
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty() && !isBusy) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Ask ProfitEarn Copilot Anything",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap any workflow above or ask follow-up questions about open Indian IPOs, listing gain probabilities, portfolio scenario checks, or paste a financial news headline to summarize.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(messages, key = { it.id.ifBlank { "${it.role}_${it.content.hashCode()}" } }) { msg ->
                    CopilotBubble(
                        isUser = msg.role == "user",
                        content = msg.content,
                        isStreaming = false
                    )
                }

                if (!researchStatus.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extended.intelligenceContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("copilot_research_status_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = extended.intelligence
                                )
                                Text(
                                    text = researchStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (isStreaming) {
                    item {
                        CopilotBubble(
                            isUser = false,
                            content = streamingText.ifBlank {
                                when {
                                    selectedModel.usesGeminiSearch || !isOpenRouterConfigured ->
                                        "Searching Google & synthesizing live market data via Gemini 4…"
                                    else ->
                                        "Synthesizing live market data via ${selectedModel.shortLabel} (OpenRouter $0)…"
                                }
                            },
                            isStreaming = true
                        )
                    }
                }

                if (searchQueries.isNotEmpty() || searchCitations.isNotEmpty()) {
                    item {
                        GoogleSearchGroundingCard(
                            searchQueries = searchQueries,
                            citations = searchCitations,
                            compact = true
                        )
                    }
                }

                if (!copilotError.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extended.bearishContainer,
                            border = BorderStroke(1.dp, extended.bearish.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = copilotError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Input Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            "Ask a question or paste financial news…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() && !isBusy) {
                                onSendPrompt(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = extended.intelligence,
                        unfocusedBorderColor = extended.cardBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copilot_chat_input")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (inputText.isNotBlank() && !isBusy) extended.bullish else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(50.dp)
                        .clickable(enabled = inputText.isNotBlank() && !isBusy) {
                            onSendPrompt(inputText)
                            inputText = ""
                        }
                        .testTag("copilot_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = extended.intelligence
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send to Copilot",
                                tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // Workflow 2 Dialog: IPO Lot Profit & Allotment Calculator
    if (showLotDialog) {
        LotCalculatorDialog(
            prefill = prefilledLotIpo,
            onDismiss = {
                showLotDialog = false
                onClearPrefilledLotIpo()
            },
            onCalculate = { name, price, lotSize, gmp, sub, lots ->
                showLotDialog = false
                onClearPrefilledLotIpo()
                onRunLotCalculator(name, price, lotSize, gmp, sub, lots)
            }
        )
    }

    // Workflow 3 Dialog: Compare Two IPOs
    if (showCompareDialog) {
        CompareIposDialog(
            onDismiss = { showCompareDialog = false },
            onCompare = { a, b ->
                showCompareDialog = false
                onRunCompareIpos(a, b)
            }
        )
    }

    // Workflow 4 Dialog: Investigate Stock Drop
    if (showInvestigateDialog) {
        InvestigateStockDialog(
            onDismiss = { showInvestigateDialog = false },
            onInvestigate = { ticker ->
                showInvestigateDialog = false
                onRunInvestigateDrop(ticker)
            }
        )
    }
}

@Composable
private fun WorkflowChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val extended = ProfitEarnThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = extended.elevatedCard,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .clickable(enabled = enabled) { onClick() }
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = extended.intelligence,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CopilotBubble(
    isUser: Boolean,
    content: String,
    isStreaming: Boolean
) {
    val extended = ProfitEarnThemeExtras.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isUser) 14.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 14.dp
            ),
            color = if (isUser) extended.bullishContainer else extended.elevatedCard,
            border = BorderStroke(1.dp, if (isUser) extended.bullish.copy(alpha = 0.4f) else extended.cardBorder),
            modifier = Modifier.fillMaxWidth(if (isUser) 0.85f else 0.96f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = if (isUser) "You" else "ProfitEarn Copilot",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isUser) extended.bullish else extended.intelligence
                )
                Spacer(Modifier.height(6.dp))
                if (isUser) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    CopilotFormattedContent(
                        rawText = content,
                        isStreaming = isStreaming
                    )
                }
            }
        }
    }
}

@Composable
private fun LotCalculatorDialog(
    prefill: IpoIssue?,
    onDismiss: () -> Unit,
    onCalculate: (String, Double, Int, Double, Double, Int) -> Unit
) {
    var ipoName by remember(prefill) { mutableStateOf(prefill?.companyName ?: "") }
    var upperBand by remember(prefill) {
        mutableStateOf(if ((prefill?.upperPriceInr ?: 0.0) > 0.0) prefill!!.upperPriceInr.toInt().toString() else "")
    }
    var lotSize by remember(prefill) {
        mutableStateOf(if ((prefill?.lotSize ?: 0) > 0) prefill!!.lotSize.toString() else "")
    }
    var gmpPct by remember(prefill) {
        mutableStateOf(if ((prefill?.gmpPercentEstimate ?: 0.0) != 0.0) prefill!!.gmpPercentEstimate.toString() else "")
    }
    var retailSub by remember(prefill) {
        val parsedSub = prefill?.retailSub?.replace(Regex("[^0-9.]"), "")?.toDoubleOrNull()
        mutableStateOf(if (parsedSub != null && parsedSub > 0.0) parsedSub.toString() else "")
    }
    var lots by remember { mutableStateOf("1") }

    val parsedPrice = upperBand.toDoubleOrNull()
    val parsedLotSize = lotSize.toIntOrNull()
    val canCalculate = (parsedPrice != null && parsedPrice > 0.0) &&
        (parsedLotSize != null && parsedLotSize > 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("IPO Lot Profit & Allotment Calculator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ipoName,
                    onValueChange = { ipoName = it },
                    label = { Text("IPO Name") },
                    placeholder = { Text("Enter IPO name") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = upperBand,
                        onValueChange = { upperBand = it },
                        label = { Text("Upper Band (₹)") },
                        placeholder = { Text("e.g. 500") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lotSize,
                        onValueChange = { lotSize = it },
                        label = { Text("Lot Size") },
                        placeholder = { Text("e.g. 30") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gmpPct,
                        onValueChange = { gmpPct = it },
                        label = { Text("GMP (%)") },
                        placeholder = { Text("e.g. 15") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lots,
                        onValueChange = { lots = it },
                        label = { Text("Lots to Bid") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = retailSub,
                    onValueChange = { retailSub = it },
                    label = { Text("Retail Subscription Multiple (x)") },
                    placeholder = { Text("e.g. 1.0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canCalculate,
                onClick = {
                    val price = parsedPrice ?: return@Button
                    val size = parsedLotSize ?: return@Button
                    onCalculate(
                        ipoName.ifBlank { "Selected IPO" },
                        price,
                        size,
                        gmpPct.toDoubleOrNull() ?: 0.0,
                        retailSub.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0,
                        lots.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    )
                }
            ) { Text("Calculate") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CompareIposDialog(
    onDismiss: () -> Unit,
    onCompare: (String, String) -> Unit
) {
    var ipoOne by remember { mutableStateOf("") }
    var ipoTwo by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compare Two IPOs") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = ipoOne,
                    onValueChange = { ipoOne = it },
                    label = { Text("First IPO Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = ipoTwo,
                    onValueChange = { ipoTwo = it },
                    label = { Text("Second IPO Name") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                enabled = ipoOne.isNotBlank() && ipoTwo.isNotBlank(),
                onClick = { onCompare(ipoOne.trim(), ipoTwo.trim()) }
            ) { Text("Compare") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun InvestigateStockDialog(
    onDismiss: () -> Unit,
    onInvestigate: (String) -> Unit
) {
    var ticker by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Investigate Any Stock Drop") },
        text = {
            OutlinedTextField(
                value = ticker,
                onValueChange = { ticker = it },
                label = { Text("Stock Name or Ticker (e.g. TCS.NS, NVDA)") },
                singleLine = true
            )
        },
        confirmButton = {
            Button(
                enabled = ticker.isNotBlank(),
                onClick = { onInvestigate(ticker.trim()) }
            ) { Text("Investigate") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
