package com.esprit.demopfe.cra;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.hibernate.validator.constraints.CodePointLength;

public record CraEntryRequest(@NotNull LocalDate date,
                              @NotNull @Positive Long projectId,
                              @NotNull @Positive Long activityId,
                              @NotNull BigDecimal fraction,
                              @CodePointLength(max = 1000) String comment) {
}
