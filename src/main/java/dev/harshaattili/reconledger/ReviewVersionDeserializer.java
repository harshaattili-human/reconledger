package dev.harshaattili.reconledger;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Optimistic review preconditions must never be produced by scalar coercion. */
public final class ReviewVersionDeserializer extends ValueDeserializer<Integer> {
    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return context.reportInputMismatch(Integer.class, "expectedVersion must be a JSON integer.");
        }
        // Jackson checks overflow; @NotNull and @Min on ReviewInput handle null and negatives.
        return parser.getIntValue();
    }
}
