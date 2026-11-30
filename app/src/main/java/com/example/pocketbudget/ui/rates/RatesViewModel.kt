package com.example.pocketbudget.ui.rates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pocketbudget.data.repository.BudgetRepository
import com.example.pocketbudget.data.repository.ExchangeRateRepository
import com.example.pocketbudget.domain.BudgetCalculator
import com.example.pocketbudget.domain.CurrencyRate
import com.example.pocketbudget.domain.ExchangeRates
import com.example.pocketbudget.domain.ExchangeSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface RatesUiState {
    data object Loading : RatesUiState

    data class Success(
        val baseCode: String,
        val updatedAtMillis: Long,
        val nextUpdateAtMillis: Long,
        val balance: Double,
        val selected: CurrencyRate?,
        val convertedBalance: Double?,
        val query: String,
        val rates: List<CurrencyRate>,
        val totalCount: Int,
        val isRefreshing: Boolean,
        val refreshError: String?,
    ) : RatesUiState

    data class Error(val message: String) : RatesUiState
}

private sealed interface LoadPhase {
    data object Loading : LoadPhase
    data object Ready : LoadPhase
    data class Failed(val message: String) : LoadPhase
}

class RatesViewModel(
    private val rates: ExchangeRateRepository,
    private val balance: Flow<Double>,
) : ViewModel() {
    constructor(rates: ExchangeRateRepository, budget: BudgetRepository) : this(
        rates,
        budget.observeTransactions()
            .map { transactions ->
                BudgetCalculator.build(transactions, "", null).balance
            }
            .distinctUntilChanged(),
    )

    private val snapshot = MutableStateFlow<ExchangeSnapshot?>(null)
    private val phase = MutableStateFlow<LoadPhase>(LoadPhase.Loading)
    private val searchQuery = MutableStateFlow("")
    private val selectedCode = MutableStateFlow("USD")
    private var requestGeneration = 0

    val uiState: StateFlow<RatesUiState> = combine(
        snapshot,
        phase,
        searchQuery,
        selectedCode,
        balance,
    ) { loaded, loadPhase, query, code, tenge ->
        ratesState(loaded, loadPhase, query, code, tenge)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RatesUiState.Loading)

    init {
        refresh()
    }

    fun refresh() {
        val generation = ++requestGeneration
        viewModelScope.launch {
            phase.value = LoadPhase.Loading
            val result = rates.latestRates()
            if (generation != requestGeneration) return@launch
            result
                .onSuccess { loaded ->
                    snapshot.value = loaded
                    phase.value = LoadPhase.Ready
                }
                .onFailure { error ->
                    phase.value = LoadPhase.Failed(
                        error.message ?: "Could not load exchange rates.",
                    )
                }
        }
    }

    fun onQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onCurrencySelected(code: String) {
        selectedCode.value = code.trim().uppercase()
    }
}

private fun ratesState(
    snapshot: ExchangeSnapshot?,
    phase: LoadPhase,
    query: String,
    selectedCode: String,
    balance: Double,
): RatesUiState {
    if (snapshot == null) {
        return when (phase) {
            is LoadPhase.Failed -> RatesUiState.Error(phase.message)
            else -> RatesUiState.Loading
        }
    }
    val selected = snapshot.rates.firstOrNull { it.code == selectedCode }
        ?: snapshot.rates.firstOrNull()
    return RatesUiState.Success(
        baseCode = snapshot.baseCode,
        updatedAtMillis = snapshot.updatedAtMillis,
        nextUpdateAtMillis = snapshot.nextUpdateAtMillis,
        balance = balance,
        selected = selected,
        convertedBalance = selected?.let { ExchangeRates.convert(balance, it) },
        query = query,
        rates = ExchangeRates.matching(snapshot.rates, query),
        totalCount = snapshot.rates.size,
        isRefreshing = phase is LoadPhase.Loading,
        refreshError = (phase as? LoadPhase.Failed)?.message,
    )
}
