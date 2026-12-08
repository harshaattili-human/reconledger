package dev.harshaattili.reconledger;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** A batch carries a calendar date, never an instant or a tuple of date parts. */
public final class BusinessDateDeserializer extends ValueDeserializer<LocalDate> {
    @Override
    public LocalDate deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_STRING)) {
            String text = parser.getString();
            try {
                LocalDate date = LocalDate.parse(text);
                // Leave canonical out-of-range years to the existing domain error.
                if (date.toString().equals(text)) return date;
            } catch (DateTimeParseException ignored) {
                // Report the same input error without copying the caller's value.
            }
        }
        return context.reportInputMismatch(LocalDate.class, "businessDate must be an ISO calendar-date string.");
    }
}
