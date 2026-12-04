package com.esprit.demopfe.cra;

import com.esprit.demopfe.catalog.ActivityType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

record CraPdfData(String ownerName, int year, int month, CraStatus status, List<Line> lines,
                  String rejectionReason, String validatorName, Instant validatedAt) {
    public record Line(LocalDate date, String project, String activity, ActivityType type,
                       BigDecimal fraction, String comment) {
    }
}
