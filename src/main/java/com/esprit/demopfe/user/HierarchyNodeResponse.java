package com.esprit.demopfe.user;

public record HierarchyNodeResponse(long id, String firstName, String lastName,
                                    Role role, Long managerId, boolean active, String email, boolean hasPhoto) {
    HierarchyNodeResponse withoutManager() {
        return new HierarchyNodeResponse(id, firstName, lastName, role, null, active, email, hasPhoto);
    }
}
