package com.esprit.demopfe.cra;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CraEntryResponse(long id, LocalDate date, long projectId, long activityId,
                               BigDecimal fraction, String comment) {
}
