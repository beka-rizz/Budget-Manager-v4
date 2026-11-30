package com.example.pocketbudget.data.repository

import com.example.pocketbudget.data.remote.ExchangeRateApi
import com.example.pocketbudget.data.remote.toSnapshot
import com.example.pocketbudget.domain.ExchangeRates
import com.example.pocketbudget.domain.ExchangeSnapshot
import com.example.pocketbudget.domain.RateException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.IOException

interface ExchangeRateRepository {
    suspend fun latestRates(): Result<ExchangeSnapshot>
}

class RemoteExchangeRateRepository(
    private val api: ExchangeRateApi,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ExchangeRateRepository {
    override suspend fun latestRates(): Result<ExchangeSnapshot> = withContext(dispatcher) {
        try {
            val response = api.latest(ExchangeRates.BASE)
            val body = response.body()
            when {
                !response.isSuccessful -> Result.failure(RateException(httpMessage(response.code())))
                body == null -> Result.failure(RateException("The rate service sent an empty response."))
                else -> body.toSnapshot()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            Result.failure(RateException("No internet connection. Check the network and try again."))
        } catch (error: SerializationException) {
            Result.failure(RateException("The rate response could not be read."))
        } catch (error: Exception) {
            Result.failure(RateException("Could not load exchange rates."))
        }
    }
}

private fun httpMessage(code: Int): String = when (code) {
    429 -> "The rate service is busy. Wait a moment and try again."
    in 500..599 -> "The rate service is unavailable. Try again later."
    else -> "The rate service returned an error ($code)."
}
