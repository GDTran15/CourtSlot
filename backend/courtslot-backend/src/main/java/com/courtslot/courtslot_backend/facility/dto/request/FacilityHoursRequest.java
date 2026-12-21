package com.courtslot.courtslot_backend.facility.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;

public record FacilityHoursRequest(
        @NotNull @Min(1) @Max(7) @JsonDeserialize(using = WeekdayDeserializer.class)
        Short dayOfWeek,
        @NotNull @JsonDeserialize(using = TimeDeserializer.class)
        LocalTime opensAt,
        @NotNull @JsonDeserialize(using = TimeDeserializer.class)
        LocalTime closesAt
) {
    public static class TimeDeserializer extends StdScalarDeserializer<LocalTime> {
        public TimeDeserializer() { super(LocalTime.class); }

        @Override
        public LocalTime deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                try {
                    return LocalTime.parse(parser.getString());
                } catch (DateTimeParseException ignored) {
                    // Return the same input error for all unsupported time representations.
                }
            }
            return context.reportInputMismatch(LocalTime.class, "Use an ISO local time without a date or offset");
        }
    }

    public static class WeekdayDeserializer extends StdScalarDeserializer<Short> {
        public WeekdayDeserializer() { super(Short.class); }

        @Override
        public Short deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Short.class, "Weekday must be an integer from 1 to 7");
            }
            return parser.getShortValue();
        }
    }
}
