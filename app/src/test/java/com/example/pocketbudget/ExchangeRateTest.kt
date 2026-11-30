package com.example.pocketbudget

import com.example.pocketbudget.data.remote.ExchangeRateApi
import com.example.pocketbudget.data.remote.ExchangeRateResponse
import com.example.pocketbudget.data.remote.exchangeRateJson
import com.example.pocketbudget.data.remote.toSnapshot
import com.example.pocketbudget.data.repository.ExchangeRateRepository
import com.example.pocketbudget.data.repository.RemoteExchangeRateRepository
import com.example.pocketbudget.domain.CurrencyRate
import com.example.pocketbudget.domain.ExchangeRates
import com.example.pocketbudget.domain.ExchangeSnapshot
import com.example.pocketbudget.domain.RateException
import com.example.pocketbudget.ui.rates.RatesUiState
import com.example.pocketbudget.ui.rates.RatesViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.net.UnknownHostException

class ExchangeRateParserTest {
    @Test
    fun decodesThePayloadAndKeepsUsableQuotes() {
        val response = exchangeRateJson.decodeFromString<ExchangeRateResponse>(SAMPLE_JSON)
        val snapshot = response.toSnapshot().getOrThrow()

        assertEquals(ExchangeRates.BASE, snapshot.baseCode)
        assertEquals(1_700_000_000_000, snapshot.updatedAtMillis)
        assertEquals(1_700_086_400_000, snapshot.nextUpdateAtMillis)
        assertEquals(listOf("USD", "EUR", "XYZ"), snapshot.rates.map { it.code })
        assertEquals("US dollar", snapshot.rates.first().name)
        assertEquals(500.0, snapshot.rates.first().tengePerUnit, 0.001)
        assertEquals("XYZ", snapshot.rates.last().name)
        assertEquals(0.4, snapshot.rates.last().tengePerUnit, 0.001)
        assertTrue(snapshot.rates.none { it.code == "KZT" })
    }

    @Test
    fun rejectsAnUnsuccessfulPayload() {
        val parsed = ExchangeRateResponse(
            result = "error",
            baseCode = "KZT",
            rates = mapOf("USD" to 0.002),
        ).toSnapshot()

        assertEquals("The rate service did not return rates.", parsed.exceptionOrNull()?.message)
    }

    @Test
    fun rejectsAResponseThatIsNotInTenge() {
        val parsed = ExchangeRateResponse(
            result = "success",
            baseCode = "USD",
            rates = mapOf("KZT" to 500.0),
        ).toSnapshot()

        assertEquals("Expected rates in tenge.", parsed.exceptionOrNull()?.message)
    }

    @Test
    fun rejectsAnEmptyRateTable() {
        val parsed = ExchangeRateResponse(
            result = "success",
            baseCode = "KZT",
            rates = mapOf("KZT" to 1.0, "ZERO" to 0.0),
        ).toSnapshot()

        assertEquals("The rate service returned no currencies.", parsed.exceptionOrNull()?.message)
    }

    @Test
    fun searchMatchesTheCodeOrTheName() {
        val rates = sampleRates().rates

        assertEquals(listOf("USD"), ExchangeRates.matching(rates, "dol").map { it.code })
        assertEquals(listOf("EUR"), ExchangeRates.matching(rates, "eu").map { it.code })
        assertEquals(2, ExchangeRates.matching(rates, "   ").size)
        assertEquals(250.0, ExchangeRates.convert(125_000.0, rates.first()), 0.001)
    }
}

class ExchangeRateRepositoryTest {
    @Test
    fun readsQuotesFromTheApi() = runTest {
        var requested = ""
        val repository = repository { base ->
            requested = base
            Response.success(sampleResponse())
        }

        val snapshot = repository.latestRates().getOrThrow()

        assertEquals(ExchangeRates.BASE, requested)
        assertEquals(listOf("USD", "EUR"), snapshot.rates.map { it.code })
        assertEquals(500.0, snapshot.rates.first().tengePerUnit, 0.001)
    }

    @Test
    fun reportsAMissingConnection() = runTest {
        val repository = repository { _ -> throw UnknownHostException("offline") }

        val error = repository.latestRates().exceptionOrNull()

        assertTrue(error is RateException)
        assertEquals(
            "No internet connection. Check the network and try again.",
            error?.message,
        )
    }

    @Test
    fun reportsABusyService() = runTest {
        val repository = repository { _ ->
            Response.error(429, "".toResponseBody("application/json".toMediaType()))
        }

        assertEquals(
            "The rate service is busy. Wait a moment and try again.",
            repository.latestRates().exceptionOrNull()?.message,
        )
    }

    @Test
    fun reportsAnEmptyBody() = runTest {
        val repository = repository { _ -> Response.success<ExchangeRateResponse>(null) }

        assertEquals(
            "The rate service sent an empty response.",
            repository.latestRates().exceptionOrNull()?.message,
        )
    }

    @Test
    fun reportsAPayloadThatCannotBeRead() = runTest {
        val repository = repository { _ -> throw SerializationException("bad json") }

        assertEquals(
            "The rate response could not be read.",
            repository.latestRates().exceptionOrNull()?.message,
        )
    }

    private fun repository(
        behavior: suspend (String) -> Response<ExchangeRateResponse>,
    ): RemoteExchangeRateRepository {
        val api = object : ExchangeRateApi {
            override suspend fun latest(base: String): Response<ExchangeRateResponse> = behavior(base)
        }
        return RemoteExchangeRateRepository(api, Dispatchers.Unconfined)
    }

    private fun sampleResponse(): ExchangeRateResponse {
        return ExchangeRateResponse(
            result = "success",
            baseCode = "KZT",
            timeLastUpdateUnix = 1_700_000_000,
            rates = mapOf("KZT" to 1.0, "EUR" to 0.0018, "USD" to 0.002),
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RatesViewModelTest {
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun showsLoadingUntilTheRequestFinishes() {
        val gate = CompletableDeferred<Result<ExchangeSnapshot>>()
        val viewModel = RatesViewModel(DeferredRates(gate), MutableStateFlow(125_000.0))

        assertTrue(viewModel.uiState.value is RatesUiState.Loading)

        gate.complete(Result.success(sampleRates()))
        val state = viewModel.uiState.value as RatesUiState.Success
        assertEquals(250.0, state.convertedBalance!!, 0.001)
        assertEquals("USD", state.selected?.code)
        assertEquals(2, state.totalCount)
        assertFalse(state.isRefreshing)
        assertEquals(null, state.refreshError)
    }

    @Test
    fun showsTheErrorWhenTheFirstRequestFails() {
        val viewModel = RatesViewModel(
            FixedRates(Result.failure(RateException("No internet connection. Check the network and try again."))),
            MutableStateFlow(0.0),
        )

        val state = viewModel.uiState.value as RatesUiState.Error
        assertEquals("No internet connection. Check the network and try again.", state.message)
    }

    @Test
    fun filtersSelectsAndKeepsRatesWhenRefreshFails() {
        val repository = ScriptedRates(
            listOf(
                Result.success(sampleRates()),
                Result.failure(RateException("No internet connection. Check the network and try again.")),
            ),
        )
        val viewModel = RatesViewModel(repository, MutableStateFlow(125_000.0))

        viewModel.onQueryChange("usd")
        viewModel.onCurrencySelected("eur")
        viewModel.refresh()

        val state = viewModel.uiState.value as RatesUiState.Success
        assertEquals("usd", state.query)
        assertEquals(listOf("USD"), state.rates.map { it.code })
        assertEquals(2, state.totalCount)
        assertEquals("EUR", state.selected?.code)
        assertEquals(125_000.0 * 0.0018, state.convertedBalance!!, 0.001)
        assertEquals(
            "No internet connection. Check the network and try again.",
            state.refreshError,
        )
        assertFalse(state.isRefreshing)
    }
}

private fun sampleRates(): ExchangeSnapshot {
    return ExchangeSnapshot(
        baseCode = "KZT",
        updatedAtMillis = 1_700_000_000_000,
        nextUpdateAtMillis = 1_700_086_400_000,
        rates = listOf(
            CurrencyRate("USD", "US dollar", unitsPerTenge = 0.002, tengePerUnit = 500.0),
            CurrencyRate("EUR", "Euro", unitsPerTenge = 0.0018, tengePerUnit = 1.0 / 0.0018),
        ),
    )
}

private class FixedRates(
    private val result: Result<ExchangeSnapshot>,
) : ExchangeRateRepository {
    override suspend fun latestRates(): Result<ExchangeSnapshot> = result
}

private class ScriptedRates(
    results: List<Result<ExchangeSnapshot>>,
) : ExchangeRateRepository {
    private val pending = results.toMutableList()

    override suspend fun latestRates(): Result<ExchangeSnapshot> = pending.removeAt(0)
}

private class DeferredRates(
    private val gate: CompletableDeferred<Result<ExchangeSnapshot>>,
) : ExchangeRateRepository {
    override suspend fun latestRates(): Result<ExchangeSnapshot> = gate.await()
}

private const val SAMPLE_JSON = """
{
  "result": "success",
  "provider": "https://www.exchangerate-api.com",
  "documentation": "https://www.exchangerate-api.com/docs/free",
  "terms_of_use": "https://www.exchangerate-api.com/terms",
  "time_last_update_unix": 1700000000,
  "time_last_update_utc": "Tue, 14 Nov 2023 22:13:20 +0000",
  "time_next_update_unix": 1700086400,
  "time_next_update_utc": "Wed, 15 Nov 2023 22:13:20 +0000",
  "time_eol_unix": 0,
  "base_code": "KZT",
  "promotion": false,
  "rates": {
    "KZT": 1,
    "EUR": 0.0018,
    "USD": 0.002,
    "XYZ": 2.5,
    "ZERO": 0,
    "BAD": -1
  }
}
"""
