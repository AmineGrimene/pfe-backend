package com.esprit.demopfe.cra;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.validator.constraints.CodePointLength;

public record CraBatchEntryRequest(@NotNull @Size(min = 1, max = 31) List<@NotNull LocalDate> dates,
                                   @Positive Long projectId,
                                   @NotNull @Positive Long activityId,
                                   @NotNull BigDecimal fraction,
                                   @CodePointLength(max = 1000) String comment) {
}
