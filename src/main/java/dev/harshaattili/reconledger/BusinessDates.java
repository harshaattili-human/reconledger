package dev.harshaattili.reconledger;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Finite, four-digit business dates shared by creation and exact-date browsing. */
final class BusinessDates {
    private BusinessDates() {}

    static LocalDate parseCanonical(String text) {
        LocalDate date = LocalDate.parse(text);
        // Leave canonical out-of-range years to the existing domain error.
        if (!date.toString().equals(text)) {
            throw new DateTimeParseException("Expected a canonical calendar date", text, 0);
        }
        return date;
    }

    static LocalDate parseFilter(String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            return parseCanonical(text);
        } catch (DateTimeParseException ignored) {
            throw ApiException.badRequest("Query parameter 'businessDate' must be an ISO date (yyyy-MM-dd).");
        }
    }

    static void requireSupported(LocalDate date) {
        if (date == null || date.getYear() < 1 || date.getYear() > 9999) {
            throw ApiException.badRequest("businessDate must be between 0001-01-01 and 9999-12-31.");
        }
    }
}
