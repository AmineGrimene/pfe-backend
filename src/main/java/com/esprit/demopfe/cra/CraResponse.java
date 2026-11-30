package com.esprit.demopfe.cra;

import java.util.List;

public record CraResponse(long id, int year, int month, CraStatus status,
                          List<CraEntryResponse> entries) {
}
