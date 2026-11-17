package com.courtslot.courtslot_backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record  UserRequest(
        @NotBlank(message = "Please enter your email")
        @Email(message = "Email invalid")
        String email,
        @NotBlank(message = "Please enter your password")
        @Min( value = 6 , message = "Password cannot be less than 6 words")
        String password

) {
}
