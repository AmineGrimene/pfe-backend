package com.esprit.demopfe.cra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CraPrefillResponse(int year, int month, List<Suggestion> suggestions, String message) {
    public record Suggestion(LocalDate date, long projectId, long activityId, BigDecimal fraction,
                             int confidence, String reason) {}
}
