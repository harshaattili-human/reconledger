package dev.harshaattili.reconledger;

import java.time.LocalDate;

/** Finite, four-digit business dates shared by creation and exact-date browsing. */
final class BusinessDates {
    private BusinessDates() {}

    static void requireSupported(LocalDate date) {
        if (date == null || date.getYear() < 1 || date.getYear() > 9999) {
            throw ApiException.badRequest("businessDate must be between 0001-01-01 and 9999-12-31.");
        }
    }
}
