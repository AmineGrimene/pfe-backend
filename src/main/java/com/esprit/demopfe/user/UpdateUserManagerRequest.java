package com.esprit.demopfe.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Positive;

public record UpdateUserManagerRequest(@JsonProperty(required = true) @Positive Long managerId) {
}
