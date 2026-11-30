# Pocket Budget

Pocket Budget is a personal ledger for income, expenses, and savings goals. It keeps the lab 3 ledger and goals, and adds live tenge exchange rates from a REST API.

The app uses Kotlin, Jetpack Compose, Material 3, Navigation Compose, Room, and Retrofit. UI state is exposed as `StateFlow` and collected with `collectAsStateWithLifecycle()`. Composables send user actions to a `ViewModel`. The `ViewModel` talks to a repository. Retrofit is created once and used only inside the rate repository.

## Exchange rates

The **Rates** tab loads the latest rates with tenge as the base currency.

`GET https://open.er-api.com/v6/latest/KZT`

The JSON payload is decoded into `ExchangeRateResponse`. Each usable quote becomes a `CurrencyRate`: the currency code, a display name, how much of that currency one tenge buys, and how many tenge one unit costs. The base currency, zero rates, and negative rates are dropped. US dollars, euros, rubles, and the other currencies a tenge balance is usually compared with stay at the top of the list. The rest follow alphabetically.

The request is a `suspend` function. `RemoteExchangeRateRepository` runs it with `withContext(Dispatchers.IO)` and returns a `Result`. `RatesViewModel` collects that result, together with the ledger balance, into one of three states:

- **Loading.** The first request is still running. The screen shows a progress indicator.
- **Success.** A `LazyColumn` shows the balance converted into the selected currency, a search field, and one card per quote. Tap a card to convert the current ledger balance into that currency. Search matches the code or the name.
- **Error.** The first request failed. The screen shows the reason and **Try again**. A later refresh that fails keeps the list and shows the error on the summary card.

The screen never calls Retrofit. It only reads `RatesUiState` and sends refresh, search, and selection events to the `ViewModel`.

## Screenshots

The sample ledger balance is **₸23,220**. With the rates from 30 Nov 2026, that is **50.62 USD**, and one dollar is **₸458.72**.

<table>
  <tr>
    <td valign="top" width="300">
      <img src="screenshots/rates-success.png" alt="Exchange rates screen with the ledger balance converted to 50.62 US dollars and a list of quotes" width="280">
    </td>
    <td valign="top">
      <h3>Rates and the ledger balance</h3>
      <p>The <strong>Rates</strong> tab shows when the feed was updated and when it updates next. The card converts the current ledger balance, here <strong>₸23,220</strong>, into the selected currency. <strong>US dollar</strong> starts selected, so the card reads <strong>50.62 USD</strong> and <strong>1 USD = ₸458.72</strong>. The list is a <code>LazyColumn</code>. The currencies most useful next to a tenge balance stay at the top.</p>
    </td>
  </tr>
  <tr>
    <td valign="top" width="300">
      <img src="screenshots/rates-search.png" alt="Search for som showing Kyrgyz som, Uzbek som, and Tajik somoni" width="280">
    </td>
    <td valign="top">
      <h3>Search</h3>
      <p>The search field matches a currency code or a name. <strong>som</strong> leaves three quotes and the count changes to <strong>3 of 165</strong>: Kyrgyz som, Uzbek som, and Tajik somoni. The balance stays converted to the selected currency, which is still the euro in this screenshot.</p>
    </td>
  </tr>
  <tr>
    <td valign="top" width="300">
      <img src="screenshots/rates-refresh-error.png" alt="Failed refresh showing a network error while the previous quotes remain on screen" width="280">
    </td>
    <td valign="top">
      <h3>Failed refresh</h3>
      <p>If a later refresh fails, the quotes stay on screen and the summary card shows the reason in red: <strong>No internet connection. Check the network and try again.</strong> The refresh icon in the app bar tries the request again.</p>
    </td>
  </tr>
  <tr>
    <td valign="top" width="300">
      <img src="screenshots/rates-error.png" alt="Rates unavailable screen with a try again button when the first request fails" width="280">
    </td>
    <td valign="top">
      <h3>First request failed</h3>
      <p>When the first request fails, there is no list yet. The screen shows <strong>Rates unavailable</strong>, the same connection message, and <strong>Try again</strong>.</p>
    </td>
  </tr>
</table>

Rates are published by [Exchange Rate API](https://www.exchangerate-api.com). The summary card links back to that site. The device needs a network connection for this tab. Ledger and goal data still come from Room and work offline.

## Features kept from lab 3

- Summary card with balance, income, expenses, and a per-category breakdown.
- Ledger list, search, category filter, and create, edit, and delete with confirmation.
- Savings goals with deposits, withdrawals, pause, resume, and complete. Moving money writes a matching ledger transaction.
- Changes on one screen show up on the others because every screen collects a Room `Flow`.

## Layout

- `data/remote` — Retrofit service, response data class, and the mapping to quotes
- `data/local` — Room entities, DAOs, converters, and the database
- `data/repository` — ledger repository and `ExchangeRateRepository`
- `domain` — balance math, validation, goal rules, and quote helpers
- `ui` — screens, ViewModels, and reusable composables

## Requirements

- Android Studio with Android SDK 37
- JDK 17 or newer (Android Studio’s bundled JDK is enough)
- A device or emulator running Android 8.0 (API 26) or newer

## Run in Android Studio

1. Open Android Studio and choose **Open**.
2. Select this project folder (`lab_04`).
3. Wait for Gradle to sync.
4. Start an emulator, or connect a device with USB debugging enabled.
5. Select the **app** run configuration and press **Run**.
6. Open the **Rates** tab. The first load shows a progress indicator, then the quote list. Turn the network off and press refresh to see the error state.

Unit tests:

```
./gradlew :app:testDebugUnitTest
```
