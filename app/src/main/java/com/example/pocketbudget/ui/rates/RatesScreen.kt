package com.example.pocketbudget.ui.rates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pocketbudget.domain.CurrencyRate
import com.example.pocketbudget.ui.activityViewModel
import com.example.pocketbudget.ui.components.BudgetScaffold
import com.example.pocketbudget.ui.components.EmptyState
import com.example.pocketbudget.ui.format.formatForeign
import com.example.pocketbudget.ui.format.formatMoney
import com.example.pocketbudget.ui.format.formatRateTimestamp
import com.example.pocketbudget.ui.theme.LocalBudgetColors

private const val RATE_ATTRIBUTION_URL = "https://www.exchangerate-api.com"

@Composable
fun RatesRoute(bottomBar: @Composable () -> Unit) {
    val viewModel = activityViewModel { container ->
        RatesViewModel(container.exchangeRates, container.repository)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    RatesScreen(
        uiState = uiState,
        onRefresh = viewModel::refresh,
        onQueryChange = viewModel::onQueryChange,
        onCurrencySelected = viewModel::onCurrencySelected,
        onOpenAttribution = { uriHandler.openUri(RATE_ATTRIBUTION_URL) },
        bottomBar = bottomBar,
    )
}

@Composable
fun RatesScreen(
    uiState: RatesUiState,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCurrencySelected: (String) -> Unit,
    onOpenAttribution: () -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit = {},
) {
    BudgetScaffold(
        title = "Exchange rates",
        actions = {
            when (val state = uiState) {
                RatesUiState.Loading -> Unit
                is RatesUiState.Success -> {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(24.dp)
                                .semantics { contentDescription = "Refreshing rates" },
                            strokeWidth = 2.dp,
                        )
                    } else {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh rates")
                        }
                    }
                }
                is RatesUiState.Error -> {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh rates")
                    }
                }
            }
        },
        bottomBar = bottomBar,
    ) { innerPadding ->
        when (val state = uiState) {
            RatesUiState.Loading -> RatesLoading(Modifier.padding(innerPadding))
            is RatesUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = "Rates unavailable",
                        body = state.message,
                        actionLabel = "Try again",
                        onAction = onRefresh,
                    )
                }
            }
            is RatesUiState.Success -> RatesList(
                state = state,
                onQueryChange = onQueryChange,
                onCurrencySelected = onCurrencySelected,
                onOpenAttribution = onOpenAttribution,
                contentPadding = innerPadding,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun RatesLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.semantics { contentDescription = "Loading exchange rates" },
            )
            Text(
                text = "Loading exchange rates",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RatesList(
    state: RatesUiState.Success,
    onQueryChange: (String) -> Unit,
    onCurrencySelected: (String) -> Unit,
    onOpenAttribution: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val focusManager = LocalFocusManager.current
    val layoutDirection = LocalLayoutDirection.current
    val countLabel = if (state.query.isBlank()) {
        "${state.totalCount} currencies"
    } else {
        "${state.rates.size} of ${state.totalCount}"
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxHeight(),
            contentPadding = PaddingValues(
                start = 16.dp + contentPadding.calculateStartPadding(layoutDirection),
                end = 16.dp + contentPadding.calculateEndPadding(layoutDirection),
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary") {
                RatesSummaryCard(
                    state = state,
                    onOpenAttribution = onOpenAttribution,
                )
            }
            item(key = "search") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search currencies") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(16.dp),
                )
            }
            item(key = "count") {
                Text(
                    text = countLabel,
                    modifier = Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.rates.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = "No matching currency",
                        body = "Try a code such as USD, or part of a name.",
                    )
                }
            } else {
                items(items = state.rates, key = { it.code }) { rate ->
                    CurrencyRateRow(
                        rate = rate,
                        selected = rate.code == state.selected?.code,
                        onClick = { onCurrencySelected(rate.code) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RatesSummaryCard(
    state: RatesUiState.Success,
    onOpenAttribution: () -> Unit,
) {
    val budgetColors = LocalBudgetColors.current
    val updated = formatRateTimestamp(state.updatedAtMillis)
    val nextUpdate = formatRateTimestamp(state.nextUpdateAtMillis)
    val selected = state.selected
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (updated.isEmpty()) "Tenge exchange rates" else "Updated $updated",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (nextUpdate.isNotEmpty()) {
                    Text(
                        text = "Next update $nextUpdate",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Balance",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatMoney(state.balance),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (state.balance < 0) {
                        budgetColors.expense
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            if (selected != null && state.convertedBalance != null) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selected.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatForeign(state.convertedBalance, selected.code),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "1 ${selected.code} = ${formatMoney(selected.tengePerUnit)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.refreshError?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = "Rates by Exchange Rate API",
                modifier = Modifier.clickable(role = Role.Button, onClick = onOpenAttribution),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun CurrencyRateRow(
    rate: CurrencyRate,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val titleColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = rate.name, style = MaterialTheme.typography.titleMedium, color = titleColor)
                Text(text = rate.code, style = MaterialTheme.typography.bodyMedium, color = subtitleColor)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatMoney(rate.tengePerUnit),
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    textAlign = TextAlign.End,
                )
                Text(
                    text = "per 1 ${rate.code}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
