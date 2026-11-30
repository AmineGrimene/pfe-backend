package com.esprit.demopfe.cra;

import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;

public record CraRejectRequest(@NotBlank @CodePointLength(max = 1000) String reason) {
}
