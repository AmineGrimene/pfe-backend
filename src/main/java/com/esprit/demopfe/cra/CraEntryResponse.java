package com.esprit.demopfe.cra;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CraEntryResponse(long id, LocalDate date, Long projectId, long activityId,
                               BigDecimal fraction, String comment) {
}
