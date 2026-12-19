package dev.harshaattili.reconledger;

import dev.harshaattili.reconledger.Model.ReviewState;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Only state names are part of the API. Enum positions can change. */
public final class ReviewStateDeserializer extends ValueDeserializer<ReviewState> {
    @Override
    public ReviewState deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_STRING)) {
            try {
                return ReviewState.valueOf(parser.getString());
            } catch (IllegalArgumentException ignored) {
                // Report an invalid name without echoing the caller's text.
            }
        }
        return context.reportInputMismatch(ReviewState.class, "targetState must be a review state name.");
    }
}
