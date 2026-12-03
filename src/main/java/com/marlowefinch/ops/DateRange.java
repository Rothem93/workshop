package com.marlowefinch.ops;

import java.time.Clock;
import java.time.LocalDate;

/**
 * A closed date range for the query endpoints.
 *
 * {@link #resolve} is the validating factory used for request parameters: a missing or
 * blank bound defaults to "the last 30 days ending today"; a present bound must be an
 * ISO date (YYYY-MM-DD); {@code from} must be on or before {@code to}; and the range
 * may span at most 366 days. Violations throw {@link InvalidQueryParametersException}
 * (a 400 via {@link ApiExceptionHandler}); see {@link QueryParameters} and TODO-232.
 *
 * The canonical constructor itself does not validate, so code that already holds
 * {@link LocalDate}s (for example repository tests) can build any range.
 */
public record DateRange(LocalDate from, LocalDate to) {

    public static final int DEFAULT_DAYS = 30;

    public static DateRange resolve(String from, String to, Clock clock) {
        return QueryParameters.dateRange(from, to, clock);
    }
}
