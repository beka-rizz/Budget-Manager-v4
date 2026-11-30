package com.example.pocketbudget.domain

data class CurrencyRate(
    val code: String,
    val name: String,
    val unitsPerTenge: Double,
    val tengePerUnit: Double,
)

data class ExchangeSnapshot(
    val baseCode: String,
    val updatedAtMillis: Long,
    val nextUpdateAtMillis: Long,
    val rates: List<CurrencyRate>,
)

class RateException(message: String) : Exception(message)

object ExchangeRates {
    const val BASE = "KZT"

    fun matching(rates: List<CurrencyRate>, query: String): List<CurrencyRate> {
        val needle = query.trim()
        if (needle.isEmpty()) return rates
        return rates.filter { rate ->
            rate.code.contains(needle, ignoreCase = true) ||
                rate.name.contains(needle, ignoreCase = true)
        }
    }

    fun convert(amountInTenge: Double, rate: CurrencyRate): Double {
        return amountInTenge * rate.unitsPerTenge
    }
}
