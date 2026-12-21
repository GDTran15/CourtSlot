package com.courtslot.courtslot_backend.facility.dto.request;

import com.courtslot.courtslot_backend.facility.validation.ValidTimezone;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import com.courtslot.courtslot_backend.support.OnCreate;
import com.courtslot.courtslot_backend.support.OnUpdate;
import jakarta.validation.constraints.Size;



public record FacilityRequest (
    @JsonSetter(nulls = Nulls.AS_EMPTY)
    @NotBlank(groups = OnCreate.class,message = "must not be blank")
    @Size(max = 255, groups = {OnCreate.class, OnUpdate.class})
     String name,

    @JsonSetter(nulls = Nulls.AS_EMPTY)
    @NotBlank(groups = OnCreate.class, message = "must not be blank")
    @Size(max = 255, groups = {OnCreate.class, OnUpdate.class})
     String address,

    @JsonSetter(nulls = Nulls.AS_EMPTY)
    @NotBlank(groups = OnCreate.class,  message = "must not be blank")
    @Size(max = 64, groups = {OnCreate.class, OnUpdate.class})
     String area,

    @JsonSetter(nulls = Nulls.AS_EMPTY)
    @NotBlank(groups = OnCreate.class,message = "must not be blank")
    @Size(max = 64, groups = {OnCreate.class, OnUpdate.class})
    @ValidTimezone(groups = {OnCreate.class, OnUpdate.class})
     String timezone

){}
