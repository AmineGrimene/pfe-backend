package com.esprit.demopfe.auth;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

public record ChangePasswordRequest(
        @NotBlank @Size(max = 72) String currentPassword,
        @NotBlank @Size(min = 8, max = 72) String newPassword) {

    @AssertTrue
    public boolean isWithinByteLimit() {
        return withinLimit(currentPassword) && withinLimit(newPassword);
    }

    private static boolean withinLimit(String value) {
        return value == null || value.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    @Override
    public String toString() {
        return "ChangePasswordRequest[credentials redacted]";
    }
}
