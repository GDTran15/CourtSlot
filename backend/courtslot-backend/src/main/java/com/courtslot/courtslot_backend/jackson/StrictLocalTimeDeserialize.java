package com.courtslot.courtslot_backend.jackson;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import java.time.format.DateTimeParseException;

import java.time.LocalTime;

public class StrictLocalTimeDeserialize extends StdScalarDeserializer<LocalTime> {

    public StrictLocalTimeDeserialize(){
        super(LocalTime.class);
    }

    @Override
    public LocalTime deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
        if (p.hasToken(JsonToken.VALUE_STRING)){
            try {
                return LocalTime.parse(p.getString());
            } catch (DateTimeParseException ignored){

            }
        }
        return ctxt.reportInputMismatch(LocalTime.class, "Use an ISO local time without a date or offset");
    }
}
