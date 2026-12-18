package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.calculator.IpoCalculatorInput
import com.example.data.calculator.IpoPricingMath
import com.example.data.calculator.IpoProfitCalculatorEngine
import com.example.data.model.IpoIssue
import com.example.data.model.IpoStatus
import com.example.ui.components.InvestmentVsListingBarCard
import com.example.ui.components.IpoReturnHeroCard
import com.example.ui.components.ListingScenarioMatrixCard
import com.example.ui.theme.ProfitEarnThemeExtras
import com.example.ui.theme.TabularMonoStyle
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IpoProfitCalculatorSheet(
    liveIpos: List<IpoIssue>,
    initialIpo: IpoIssue?,
    onDismiss: () -> Unit,
    onAskCopilot: (
        ipoName: String,
        upperPriceInr: Double,
        lotSize: Int,
        gainPercent: Double,
        retailSub: Double,
        lots: Int
    ) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = ProfitEarnThemeExtras.colors

    // Filter live IPOs that have usable numeric price/lot data for quick-pick chips
    val quickPickIpos = remember(liveIpos) {
        liveIpos
            .filter { it.upperPriceInr > 0.0 || it.lotSize > 0 }
            .sortedBy { issue ->
                when (issue.status) {
                    IpoStatus.OPEN -> 0
                    IpoStatus.UPCOMING -> 1
                    IpoStatus.LISTED -> 2
                    IpoStatus.DRHP_PIPELINE -> 3
                }
            }
            .take(12)
    }

    var selectedIpo by remember(initialIpo) { mutableStateOf(initialIpo) }
    var ipoLabel by remember(initialIpo) { mutableStateOf(initialIpo?.companyName.orEmpty()) }
    var issuePriceText by remember(initialIpo) {
        mutableStateOf(
            if ((initialIpo?.upperPriceInr ?: 0.0) > 0.0) {
                IpoProfitCalculatorEngine.formatEditablePrice(initialIpo!!.upperPriceInr)
            } else {
                ""
            }
        )
    }
    var lotSizeText by remember(initialIpo) {
        mutableStateOf(
            if ((initialIpo?.lotSize ?: 0) > 0) initialIpo!!.lotSize.toString() else ""
        )
    }
    var appliedSharesText by remember(initialIpo) {
        mutableStateOf(
            if ((initialIpo?.lotSize ?: 0) > 0) initialIpo!!.lotSize.toString() else ""
        )
    }
    var expectedListingText by remember(initialIpo) {
        mutableStateOf(
            if (initialIpo != null && initialIpo.upperPriceInr > 0.0) {
                IpoProfitCalculatorEngine.formatEditablePrice(
                    IpoProfitCalculatorEngine.deriveExpectedListingPrice(initialIpo)
                )
            } else {
                ""
            }
        )
    }
    var includeTaxAndCharges by remember { mutableStateOf(false) }

    fun applyLiveIpo(issue: IpoIssue) {
        selectedIpo = issue
        ipoLabel = issue.companyName
        issuePriceText = if (issue.upperPriceInr > 0.0) {
            IpoProfitCalculatorEngine.formatEditablePrice(issue.upperPriceInr)
        } else {
            ""
        }
        lotSizeText = if (issue.lotSize > 0) issue.lotSize.toString() else ""
        appliedSharesText = if (issue.lotSize > 0) issue.lotSize.toString() else ""
        expectedListingText = if (issue.upperPriceInr > 0.0) {
            IpoProfitCalculatorEngine.formatEditablePrice(
                IpoProfitCalculatorEngine.deriveExpectedListingPrice(issue)
            )
        } else {
            ""
        }
    }

    fun clearToCustom() {
        selectedIpo = null
        ipoLabel = ""
        issuePriceText = ""
        lotSizeText = ""
        appliedSharesText = ""
        expectedListingText = ""
    }

    val issuePrice = issuePriceText.toDoubleOrNull() ?: 0.0
    val lotSize = lotSizeText.toIntOrNull() ?: 0
    val appliedShares = appliedSharesText.toIntOrNull() ?: 0
    val expectedListingPrice = expectedListingText.toDoubleOrNull() ?: 0.0
    val liveGmpPct = selectedIpo?.gmpPercentEstimate?.takeIf { it.isFinite() && it != 0.0 }

    val result = remember(
        ipoLabel,
        issuePrice,
        lotSize,
        appliedShares,
        expectedListingPrice,
        liveGmpPct,
        includeTaxAndCharges
    ) {
        IpoProfitCalculatorEngine.calculate(
            IpoCalculatorInput(
                ipoName = ipoLabel,
                issuePriceInr = issuePrice,
                lotSize = lotSize,
                appliedShares = appliedShares,
                expectedListingPriceInr = expectedListingPrice,
                liveGmpPercent = liveGmpPct,
                includeTaxAndCharges = includeTaxAndCharges
            )
        )
    }

    val currentLotsRounded = if (lotSize > 0 && appliedShares > 0) {
        max(1, (appliedShares.toDouble() / lotSize.toDouble()).roundToInt())
    } else {
        1
    }

    val sliderGainPct = if (issuePrice > 0.0 && expectedListingPrice > 0.0) {
        (((expectedListingPrice - issuePrice) / issuePrice) * 100.0).toFloat().coerceIn(-30f, 150f)
    } else {
        0f
    }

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
            // Header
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
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = null,
                        tint = extended.bullish,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ipo_calc_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (ipoLabel.isNotBlank()) {
                            "Prefilled: $ipoLabel"
                        } else {
                            stringResource(R.string.ipo_calc_subtitle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ipoLabel.isNotBlank()) extended.bullish else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ipo_calc_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close IPO Profit Calculator")
                }
            }

            // Live IPO Quick-Prefill Strip
            if (quickPickIpos.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Quick Prefill from Live IPOs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 4.dp)
                    ) {
                        item(key = "custom_ipo_chip") {
                            FilterChip(
                                selected = selectedIpo == null,
                                onClick = { clearToCustom() },
                                label = { Text("Custom IPO", style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extended.intelligenceContainer,
                                    selectedLabelColor = extended.intelligence
                                ),
                                modifier = Modifier.testTag("ipo_calc_chip_custom")
                            )
                        }
                        items(quickPickIpos, key = { it.id }) { issue ->
                            val isChosen = selectedIpo?.id == issue.id
                            FilterChip(
                                selected = isChosen,
                                onClick = { applyLiveIpo(issue) },
                                label = {
                                    Text(
                                        text = issue.companyName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extended.bullishContainer,
                                    selectedLabelColor = extended.bullish
                                ),
                                modifier = Modifier.testTag("ipo_calc_chip_${issue.id}")
                            )
                        }
                    }
                }
            }

            // Hero Estimated Return Banner (Live reactive)
            IpoReturnHeroCard(
                result = result,
                includeTaxAndCharges = includeTaxAndCharges,
                lotSize = lotSize,
                appliedShares = appliedShares
            )

            // Interactive Inputs Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = extended.elevatedCard),
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "IPO Bid & Target Parameters",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    selectedIpo?.takeIf { it.upperPriceInr > 0.0 }?.let { active ->
                        val bandMath = remember(active) {
                            IpoPricingMath.calculateGmpAndListingMath(
                                lowerPriceInr = active.lowerPriceInr,
                                upperPriceInr = active.upperPriceInr,
                                lotSize = active.lotSize,
                                rawGmpInr = active.gmpInr ?: IpoPricingMath.extractSignedRupeeNumber(active.gmpRupeesText),
                                rawGmpPct = active.gmpPercentEstimate.takeIf { it != 0.0 },
                                rawEstListingInr = active.estimatedListingPriceInr
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extended.intelligenceContainer.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, extended.intelligence.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ipo_calc_band_math_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = bandMath.mathFormulaExplanation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (bandMath.lowerPriceInr > 0.0 && bandMath.lowerPriceInr < bandMath.upperPriceInr) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = kotlin.math.abs(issuePrice - bandMath.lowerPriceInr) < 0.05,
                                            onClick = {
                                                issuePriceText = IpoProfitCalculatorEngine.formatEditablePrice(bandMath.lowerPriceInr)
                                                if (bandMath.gmpInr != null) {
                                                    expectedListingText = IpoProfitCalculatorEngine.formatEditablePrice(
                                                        (bandMath.lowerPriceInr + bandMath.gmpInr).coerceAtLeast(0.0)
                                                    )
                                                }
                                            },
                                            label = {
                                                Text(
                                                    "Floor ${IpoPricingMath.formatBandPrice(bandMath.lowerPriceInr)}",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier.testTag("ipo_calc_floor_band_chip")
                                        )
                                        FilterChip(
                                            selected = kotlin.math.abs(issuePrice - bandMath.upperPriceInr) < 0.05,
                                            onClick = {
                                                issuePriceText = IpoProfitCalculatorEngine.formatEditablePrice(bandMath.upperPriceInr)
                                                if (bandMath.gmpInr != null) {
                                                    expectedListingText = IpoProfitCalculatorEngine.formatEditablePrice(
                                                        (bandMath.upperPriceInr + bandMath.gmpInr).coerceAtLeast(0.0)
                                                    )
                                                }
                                            },
                                            label = {
                                                Text(
                                                    "Cap ${IpoPricingMath.formatBandPrice(bandMath.upperPriceInr)}",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier.testTag("ipo_calc_cap_band_chip")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Row 1: Issue Price & Lot Size
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = issuePriceText,
                            onValueChange = { raw ->
                                val cleaned = sanitizeDecimalInput(raw)
                                val oldIssue = issuePriceText.toDoubleOrNull() ?: 0.0
                                val newIssue = cleaned.toDoubleOrNull() ?: 0.0
                                issuePriceText = cleaned
                                // If expected listing was empty and user entered issue price, mirror it smoothly
                                if (expectedListingText.isBlank() && newIssue > 0.0 && oldIssue == 0.0) {
                                    expectedListingText = cleaned
                                }
                            },
                            label = { Text("Issue Price (₹)") },
                            placeholder = { Text("e.g. 420") },
                            prefix = { Text("₹") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = extended.bullish,
                                unfocusedBorderColor = extended.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ipo_calc_issue_price_input")
                        )

                        OutlinedTextField(
                            value = lotSizeText,
                            onValueChange = { raw ->
                                val cleaned = raw.filter { it.isDigit() }.take(6)
                                val oldLot = lotSizeText.toIntOrNull() ?: 0
                                val newLot = cleaned.toIntOrNull() ?: 0
                                val curShares = appliedSharesText.toIntOrNull() ?: 0
                                lotSizeText = cleaned
                                if (newLot > 0) {
                                    if (curShares <= 0) {
                                        appliedSharesText = newLot.toString()
                                    } else if (oldLot > 0 && curShares % oldLot == 0) {
                                        val lotsCount = max(1, curShares / oldLot)
                                        appliedSharesText = (lotsCount * newLot).toString()
                                    }
                                }
                            },
                            label = { Text("Lot Size") },
                            placeholder = { Text("e.g. 35") },
                            suffix = { Text("sh", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = extended.bullish,
                                unfocusedBorderColor = extended.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ipo_calc_lot_size_input")
                        )
                    }

                    // Row 2: Applied Shares + Synchronized Lot Stepper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = appliedSharesText,
                            onValueChange = { raw ->
                                appliedSharesText = raw.filter { it.isDigit() }.take(7)
                            },
                            label = { Text("Applied Shares") },
                            placeholder = { Text("Total shares") },
                            suffix = { Text("sh", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = extended.bullish,
                                unfocusedBorderColor = extended.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("ipo_calc_applied_shares_input")
                        )

                        // Lot Stepper Control
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier.weight(0.95f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(
                                    onClick = {
                                        if (lotSize > 0) {
                                            val nextLots = max(1, currentLotsRounded - 1)
                                            appliedSharesText = (nextLots * lotSize).toString()
                                        }
                                    },
                                    enabled = lotSize > 0 && currentLotsRounded > 1,
                                    modifier = Modifier.testTag("ipo_calc_lots_minus")
                                ) {
                                    Icon(
                                        Icons.Rounded.Remove,
                                        contentDescription = "Decrease lots",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (lotSize > 0 && appliedShares > 0) {
                                            if (result.isExactLotMultiple) {
                                                "${result.exactLotsApplied.toInt()}"
                                            } else {
                                                String.format(java.util.Locale.US, "%.1f", result.exactLotsApplied)
                                            }
                                        } else {
                                            "—"
                                        },
                                        style = TabularMonoStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Lots",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (lotSize > 0) {
                                            val nextLots = if (appliedShares <= 0) 1 else currentLotsRounded + 1
                                            appliedSharesText = (nextLots * lotSize).toString()
                                        }
                                    },
                                    enabled = lotSize > 0,
                                    modifier = Modifier.testTag("ipo_calc_lots_plus")
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Increase lots",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Quick Lot Preset Pills (when Lot Size > 0)
                    if (lotSize > 0) {
                        val maxRetail = result.maxRetailLots
                        val lotPresets = buildList {
                            add("1 Lot" to 1)
                            add("2 Lots" to 2)
                            add("5 Lots" to 5)
                            if (maxRetail > 1 && maxRetail !in listOf(1, 2, 5)) {
                                add("Max Retail ($maxRetail)" to maxRetail)
                            } else if (maxRetail > 5) {
                                add("10 Lots" to 10)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            lotPresets.forEach { (label, count) ->
                                val targetShares = count * lotSize
                                val selected = appliedShares == targetShares
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) extended.bullishContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) extended.bullish.copy(alpha = 0.6f) else extended.cardBorder
                                    ),
                                    modifier = Modifier
                                        .clickable { appliedSharesText = targetShares.toString() }
                                        .testTag("ipo_calc_lot_preset_$count")
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) extended.bullish else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Non-multiple lot hint for beginners
                    AnimatedVisibility(visible = lotSize > 0 && appliedShares > 0 && !result.isExactLotMultiple) {
                        val snapLots = max(1, (appliedShares.toDouble() / lotSize.toDouble()).roundToInt())
                        val snapShares = snapLots * lotSize
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extended.cautionContainer.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, extended.caution.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = extended.caution,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "IPO bids must be in multiples of $lotSize sh. Calculating exact returns for $appliedShares sh.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = extended.caution,
                                    modifier = Modifier.clickable {
                                        appliedSharesText = snapShares.toString()
                                    }
                                ) {
                                    Text(
                                        text = "Use $snapShares",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = extended.cardBorder)

                    // Row 3: Expected Listing Price + Interactive Gain % Slider
                    OutlinedTextField(
                        value = expectedListingText,
                        onValueChange = { raw ->
                            expectedListingText = sanitizeDecimalInput(raw)
                        },
                        label = { Text("Expected Listing Price (₹ / share)") },
                        placeholder = { Text("Enter expected listing day price") },
                        prefix = { Text("₹") },
                        trailingIcon = {
                            if (result.isValid) {
                                Text(
                                    text = IpoProfitCalculatorEngine.formatSignedPercent(result.gainLossPercent),
                                    style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = if (result.gainLossPercent >= 0.0) extended.bullish else extended.bearish,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = extended.bullish,
                            unfocusedBorderColor = extended.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ipo_calc_listing_price_input")
                    )

                    if (issuePrice > 0.0) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Listing Gain / Discount Slider",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = IpoProfitCalculatorEngine.formatSignedPercent(sliderGainPct.toDouble()),
                                    style = TabularMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = if (sliderGainPct >= 0f) extended.bullish else extended.bearish
                                )
                            }
                            Slider(
                                value = sliderGainPct,
                                onValueChange = { pct ->
                                    val targetPrice = (issuePrice * (1.0 + pct / 100.0)).coerceAtLeast(0.0)
                                    expectedListingText = IpoProfitCalculatorEngine.formatEditablePrice(targetPrice)
                                },
                                valueRange = -30f..150f,
                                colors = SliderDefaults.colors(
                                    thumbColor = if (sliderGainPct >= 0f) extended.bullish else extended.bearish,
                                    activeTrackColor = if (sliderGainPct >= 0f) extended.bullish else extended.bearish
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ipo_calc_gain_slider")
                            )

                            // Quick Listing Gain % Presets
                            val quickPcts = buildList {
                                if (liveGmpPct != null) {
                                    add("Live GMP (${IpoProfitCalculatorEngine.formatSignedPercent(liveGmpPct)})" to liveGmpPct)
                                }
                                add("-10%" to -10.0)
                                add("0%" to 0.0)
                                add("+15%" to 15.0)
                                add("+30%" to 30.0)
                                add("+50%" to 50.0)
                                add("+100%" to 100.0)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                quickPcts.forEach { (label, pct) ->
                                    val isGmpChip = label.startsWith("Live GMP")
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isGmpChip) extended.bullishContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isGmpChip) extended.bullish.copy(alpha = 0.6f) else extended.cardBorder
                                        ),
                                        modifier = Modifier.clickable {
                                            val targetPrice = (issuePrice * (1.0 + pct / 100.0)).coerceAtLeast(0.0)
                                            expectedListingText = IpoProfitCalculatorEngine.formatEditablePrice(targetPrice)
                                        }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isGmpChip) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isGmpChip) extended.bullish else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Animated Capital vs Listing Value Bar Chart
            InvestmentVsListingBarCard(result = result)

            // Post-Tax & Charges Real-World Estimate Toggle Card
            if (result.isValid) {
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Include Est. 20% STCG Tax & Charges",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Estimate real take-home if sold on listing day (India equity STCG 20% + ~0.12% statutory/DP)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = includeTaxAndCharges,
                                onCheckedChange = { includeTaxAndCharges = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = extended.bullish
                                ),
                                modifier = Modifier.testTag("ipo_calc_tax_toggle")
                            )
                        }

                        AnimatedVisibility(visible = includeTaxAndCharges) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                HorizontalDivider(color = extended.cardBorder)
                                BreakdownLine(
                                    label = "Gross Listing Profit / Loss",
                                    value = IpoProfitCalculatorEngine.formatInr(result.grossProfitLossInr, showPlusSign = true),
                                    valueColor = if (result.grossProfitLossInr >= 0.0) extended.bullish else extended.bearish
                                )
                                BreakdownLine(
                                    label = "Est. Sell Charges (STT + Exchange + DP)",
                                    value = "-${IpoProfitCalculatorEngine.formatInr(result.estimatedSellChargesInr)}",
                                    valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                BreakdownLine(
                                    label = "Est. Short-Term Capital Gains Tax (20%)",
                                    value = if (result.estimatedStcgTaxInr > 0.0) {
                                        "-${IpoProfitCalculatorEngine.formatInr(result.estimatedStcgTaxInr)}"
                                    } else {
                                        "₹0"
                                    },
                                    valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(color = extended.cardBorder)
                                BreakdownLine(
                                    label = "Est. Net Take-Home Profit",
                                    value = "${IpoProfitCalculatorEngine.formatInr(result.netTakeHomeProfitInr, showPlusSign = true)} (${IpoProfitCalculatorEngine.formatSignedPercent(result.netTakeHomePercent)})",
                                    valueColor = if (result.netTakeHomeProfitInr >= 0.0) extended.bullish else extended.bearish,
                                    bold = true
                                )
                            }
                        }
                    }
                }
            }

            // Interactive What-If Scenarios Matrix
            ListingScenarioMatrixCard(
                scenarios = result.scenarios,
                currentGainPercent = result.gainLossPercent,
                onSelectScenario = { row ->
                    expectedListingText = IpoProfitCalculatorEngine.formatEditablePrice(row.listingPriceInr)
                }
            )

            // Bottom Action Row: Reset + Ask Copilot AI
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { clearToCustom() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.42f)
                        .testTag("ipo_calc_reset_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }

                Button(
                    onClick = {
                        val retailSub = selectedIpo?.retailSub
                            ?.replace(Regex("[^0-9.]"), "")
                            ?.toDoubleOrNull()
                            ?: 1.0
                        onAskCopilot(
                            ipoLabel.ifBlank { "Custom Indian IPO" },
                            issuePrice,
                            if (lotSize > 0) lotSize else appliedShares,
                            result.gainLossPercent,
                            retailSub,
                            if (lotSize > 0) currentLotsRounded else 1
                        )
                    },
                    enabled = result.isValid,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extended.bullish),
                    modifier = Modifier
                        .weight(0.58f)
                        .testTag("ipo_calc_ask_copilot_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("AI Allotment & Strategy")
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun BreakdownLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = TabularMonoStyle.copy(
                fontSize = if (bold) 13.sp else 12.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            color = valueColor
        )
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    var dotSeen = false
    val sb = StringBuilder()
    for (ch in raw) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !dotSeen) {
            dotSeen = true
            sb.append(ch)
        }
        if (sb.length >= 10) break
    }
    return sb.toString()
}
