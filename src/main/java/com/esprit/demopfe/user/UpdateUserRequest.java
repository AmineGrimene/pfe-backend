package com.esprit.demopfe.user;

import jakarta.validation.constraints.*;
import java.util.Locale;

public record UpdateUserRequest(
        @NotBlank @Size(max = 255) String firstName,
        @NotBlank @Size(max = 255) String lastName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull Role role) {

    public UpdateUserRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
