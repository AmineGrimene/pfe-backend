package com.esprit.demopfe.cra;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.validator.constraints.CodePointLength;

public record CraBatchUpdateRequest(
        @NotNull @Size(min = 1, max = 100) List<@NotNull @Positive Long> entryIds,
        @Positive Long projectId,
        @NotNull @Positive Long activityId,
        @NotNull BigDecimal fraction,
        @CodePointLength(max = 1000) String comment) {

    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Champ de modification groupée non autorisé.");
    }

    CraEntryRequest forDate(LocalDate date) {
        return new CraEntryRequest(date, projectId, activityId, fraction, comment);
    }
}
