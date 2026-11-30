package com.example.pocketbudget.data.remote

import com.example.pocketbudget.domain.CurrencyRate
import com.example.pocketbudget.domain.ExchangeRates
import com.example.pocketbudget.domain.ExchangeSnapshot
import com.example.pocketbudget.domain.RateException

fun ExchangeRateResponse.toSnapshot(): Result<ExchangeSnapshot> {
    if (!result.equals("success", ignoreCase = true)) {
        return Result.failure(RateException("The rate service did not return rates."))
    }
    if (!baseCode.equals(ExchangeRates.BASE, ignoreCase = true)) {
        return Result.failure(RateException("Expected rates in tenge."))
    }
    val quotes = rates.mapNotNull { (code, perTenge) ->
        val normalized = code.trim().uppercase()
        if (normalized.isEmpty() || normalized == ExchangeRates.BASE) return@mapNotNull null
        if (!perTenge.isFinite() || perTenge <= 0.0) return@mapNotNull null
        CurrencyRate(
            code = normalized,
            name = currencyName(normalized),
            unitsPerTenge = perTenge,
            tengePerUnit = 1.0 / perTenge,
        )
    }.sortedWith(
        compareBy<CurrencyRate> { pinRank(it.code) }
            .thenBy { it.name.lowercase() }
            .thenBy { it.code },
    )
    if (quotes.isEmpty()) {
        return Result.failure(RateException("The rate service returned no currencies."))
    }
    return Result.success(
        ExchangeSnapshot(
            baseCode = ExchangeRates.BASE,
            updatedAtMillis = timeLastUpdateUnix * 1000,
            nextUpdateAtMillis = timeNextUpdateUnix * 1000,
            rates = quotes,
        ),
    )
}

private val PINNED = listOf(
    "USD",
    "EUR",
    "RUB",
    "CNY",
    "GBP",
    "KGS",
    "UZS",
    "TRY",
    "AED",
    "JPY",
    "KRW",
    "CHF",
)

private fun pinRank(code: String): Int {
    val index = PINNED.indexOf(code)
    return if (index >= 0) index else PINNED.size
}

private fun currencyName(code: String): String = NAMES[code] ?: code

private val NAMES = mapOf(
    "USD" to "US dollar",
    "EUR" to "Euro",
    "RUB" to "Russian ruble",
    "CNY" to "Chinese yuan",
    "GBP" to "British pound",
    "KGS" to "Kyrgyz som",
    "UZS" to "Uzbek som",
    "TRY" to "Turkish lira",
    "AED" to "UAE dirham",
    "JPY" to "Japanese yen",
    "KRW" to "South Korean won",
    "CHF" to "Swiss franc",
    "CAD" to "Canadian dollar",
    "AUD" to "Australian dollar",
    "NZD" to "New Zealand dollar",
    "INR" to "Indian rupee",
    "KWD" to "Kuwaiti dinar",
    "GEL" to "Georgian lari",
    "AZN" to "Azerbaijani manat",
    "UAH" to "Ukrainian hryvnia",
    "PLN" to "Polish zloty",
    "SEK" to "Swedish krona",
    "NOK" to "Norwegian krone",
    "DKK" to "Danish krone",
    "SGD" to "Singapore dollar",
    "HKD" to "Hong Kong dollar",
    "THB" to "Thai baht",
    "MYR" to "Malaysian ringgit",
    "IDR" to "Indonesian rupiah",
    "BRL" to "Brazilian real",
    "ZAR" to "South African rand",
    "SAR" to "Saudi riyal",
    "QAR" to "Qatari riyal",
    "BHD" to "Bahraini dinar",
    "OMR" to "Omani rial",
    "AMD" to "Armenian dram",
    "TJS" to "Tajik somoni",
    "TMT" to "Turkmen manat",
    "BYN" to "Belarusian ruble",
    "MDL" to "Moldovan leu",
    "CZK" to "Czech koruna",
    "HUF" to "Hungarian forint",
    "RON" to "Romanian leu",
    "BGN" to "Bulgarian lev",
    "ILS" to "Israeli shekel",
    "MXN" to "Mexican peso",
    "PHP" to "Philippine peso",
    "VND" to "Vietnamese dong",
    "EGP" to "Egyptian pound",
    "MAD" to "Moroccan dirham",
    "NGN" to "Nigerian naira",
    "CNH" to "Chinese yuan (offshore)",
)
