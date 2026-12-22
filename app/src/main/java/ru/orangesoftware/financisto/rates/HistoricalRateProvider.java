package ru.orangesoftware.financisto.rates;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

import ru.orangesoftware.financisto.model.Currency;

/** Downloads the rates of past dates. */
public interface HistoricalRateProvider {

    /**
     * Groups dates, given newest first, into the requests that fetch them, in the same order.
     */
    List<List<LocalDate>> planRequests(List<LocalDate> dates) throws Exception;

    /**
     * Makes one of the planned requests: the rates from each currency to {@code home} on the
     * dates. A rate the provider does not have is left out; one it was not asked for has an error.
     *
     * @throws RequestLimitException when no more requests can be made for now
     */
    List<ExchangeRate> getRates(Collection<Currency> currencies, Currency home, List<LocalDate> dates) throws Exception;

    /** Called with true when a request has to wait for the provider's limit on requests a minute, then with false. */
    default void setOnWaiting(Consumer<Boolean> onWaiting) {
    }

}
