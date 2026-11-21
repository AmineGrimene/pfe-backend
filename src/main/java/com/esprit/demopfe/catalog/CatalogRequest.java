package com.esprit.demopfe.catalog;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;

public record CatalogRequest(
        @NotNull
        @Pattern(regexp = "(?s).*[^ \\t\\n\\r\\f\\x0B].*", message = "Le nom ne peut pas être blanc.")
        @CodePointLength(max = 150) String name,
        @CodePointLength(max = 1000) String description) {
}
