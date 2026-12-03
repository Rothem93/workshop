package com.marlowefinch.ops;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses and checks the query parameters shared by the {@code /api} controllers.
 *
 * Every problem in a request is collected, in parameter order (from, to, limit), and
 * reported together as an {@link InvalidQueryParametersException}, which
 * {@link ApiExceptionHandler} turns into a 400. See TODO-232.
 */
final class QueryParameters {

    static final int MAX_RANGE_DAYS = 366;
    static final int DEFAULT_LIMIT = 20;
    static final int MIN_LIMIT = 1;
    static final int MAX_LIMIT = 500;

    static final String FROM_NOT_ISO = "from must be an ISO date (YYYY-MM-DD)";
    static final String TO_NOT_ISO = "to must be an ISO date (YYYY-MM-DD)";
    static final String FROM_AFTER_TO = "from must be on or before to";
    static final String RANGE_TOO_LONG = "the range must span at most " + MAX_RANGE_DAYS + " days";
    static final String LIMIT_OUT_OF_RANGE =
            "limit must be an integer between " + MIN_LIMIT + " and " + MAX_LIMIT;

    /** A validated date range plus row limit. */
    record RangeAndLimit(DateRange range, int limit) {
    }

    private QueryParameters() {
    }

    static DateRange dateRange(String from, String to, Clock clock) {
        List<String> errors = new ArrayList<>();
        DateRange range = parseRange(from, to, clock, errors);
        throwIfAny(errors);
        return range;
    }

    static RangeAndLimit dateRangeAndLimit(String from, String to, String limit, Clock clock) {
        List<String> errors = new ArrayList<>();
        DateRange range = parseRange(from, to, clock, errors);
        int parsedLimit = parseLimit(limit, errors);
        throwIfAny(errors);
        return new RangeAndLimit(range, parsedLimit);
    }

    private static DateRange parseRange(String from, String to, Clock clock, List<String> errors) {
        LocalDate today = LocalDate.now(clock);
        LocalDate start = isBlank(from) ? today.minusDays(DateRange.DEFAULT_DAYS) : parseDate(from, FROM_NOT_ISO, errors);
        LocalDate end = isBlank(to) ? today : parseDate(to, TO_NOT_ISO, errors);
        if (start == null || end == null) {
            return null;
        }
        if (start.isAfter(end)) {
            errors.add(FROM_AFTER_TO);
        } else if (ChronoUnit.DAYS.between(start, end) > MAX_RANGE_DAYS) {
            errors.add(RANGE_TOO_LONG);
        }
        return new DateRange(start, end);
    }

    private static LocalDate parseDate(String value, String message, List<String> errors) {
        try {
            return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            errors.add(message);
            return null;
        }
    }

    private static int parseLimit(String value, List<String> errors) {
        if (isBlank(value)) {
            return DEFAULT_LIMIT;
        }
        try {
            int limit = Integer.parseInt(value);
            if (limit >= MIN_LIMIT && limit <= MAX_LIMIT) {
                return limit;
            }
        } catch (NumberFormatException e) {
            // falls through to the error below
        }
        errors.add(LIMIT_OUT_OF_RANGE);
        return DEFAULT_LIMIT;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static void throwIfAny(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new InvalidQueryParametersException(errors);
        }
    }
}
