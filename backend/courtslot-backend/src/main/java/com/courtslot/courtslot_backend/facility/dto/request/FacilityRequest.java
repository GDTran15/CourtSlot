package com.courtslot.courtslot_backend.facility.dto.request;

import com.courtslot.courtslot_backend.facility.validation.ValidTimezone;
import com.courtslot.courtslot_backend.support.OnCreate;
import com.courtslot.courtslot_backend.support.OnUpdate;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FacilityRequest(
        @NotBlank(groups = OnCreate.class)
        @Size(max = 255, groups = {OnCreate.class, OnUpdate.class})
        String name,

        @NotBlank(groups = OnCreate.class)
        @Size(max = 255, groups = {OnCreate.class, OnUpdate.class})
        String address,

        @NotBlank(groups = OnCreate.class)
        @Size(max = 64, groups = {OnCreate.class, OnUpdate.class})
        String area,

        @NotBlank(groups = OnCreate.class)
        @Size(max = 64, groups = {OnCreate.class, OnUpdate.class})
        @ValidTimezone(groups = {OnCreate.class, OnUpdate.class})
        String timezone
) {
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("Unsupported facility field: " + field);
    }
}
