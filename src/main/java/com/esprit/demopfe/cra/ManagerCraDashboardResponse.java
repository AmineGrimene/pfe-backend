package com.esprit.demopfe.cra;

import java.util.List;
import java.util.Map;

public record ManagerCraDashboardResponse(int year, int month, int directCollaboratorCount,
                                          Map<CraStatus, Integer> craCounts, int withoutCraCount,
                                          List<CollaboratorAction> requiresAction) {
    public record CollaboratorAction(long userId, String firstName, String lastName, String status) {
    }
}
