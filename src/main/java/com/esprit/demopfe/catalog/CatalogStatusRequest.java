package com.esprit.demopfe.catalog;

import jakarta.validation.constraints.NotNull;

public record CatalogStatusRequest(@NotNull Boolean active) {
}
