package com.esprit.demopfe.cra;

import java.math.BigDecimal;

public record CraHistoryResponse(int year, int month, CraStatus status, BigDecimal totalDeclaredDays) {
    public CraHistoryResponse {
        if (totalDeclaredDays == null) {
            totalDeclaredDays = BigDecimal.ZERO;
        }
    }
}
