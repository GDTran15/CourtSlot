package com.courtslot.courtslot_backend.court.dto.request;

import com.courtslot.courtslot_backend.jackson.StrictLocalDateTimeDeserializer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;
import java.time.LocalDateTime;

public record BlackoutRequest(
        @NotNull @JsonDeserialize(using = StrictLocalDateTimeDeserializer.class) LocalDateTime startsAt,
        @NotNull @JsonDeserialize(using = StrictLocalDateTimeDeserializer.class) LocalDateTime endsAt,
        @NotBlank @Size(max = 255) String reason
) {}
