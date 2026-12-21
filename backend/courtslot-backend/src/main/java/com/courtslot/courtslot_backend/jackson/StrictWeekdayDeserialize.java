package com.courtslot.courtslot_backend.jackson;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

public class StrictWeekdayDeserialize extends StdScalarDeserializer<Short> {
    public StrictWeekdayDeserialize() { super(Short.class); }

    @Override
    public Short deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return context.reportInputMismatch(Short.class, "Weekday must be an integer from 1 to 7");
        }
        return parser.getShortValue();
    }
}
