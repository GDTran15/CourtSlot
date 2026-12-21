package com.courtslot.courtslot_backend.jackson;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

public class StrictLocalDateTimeDeserializer extends StdScalarDeserializer<LocalDateTime> {
    public StrictLocalDateTimeDeserializer() {
        super(LocalDateTime.class);
    }

    @Override
    public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_STRING)) {
            try {
                return LocalDateTime.parse(parser.getString());
            } catch (DateTimeParseException ignored) {
                // Report the same input error for malformed strings and non-string values.
            }
        }
        return context.reportInputMismatch(LocalDateTime.class, "Use a local ISO date-time without an offset");
    }
}
