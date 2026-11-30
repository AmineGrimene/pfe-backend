package com.esprit.demopfe.user;

public record UserResponse(long id, String firstName, String lastName, String email,
                           Role role, boolean active, Long managerId) {
    static UserResponse from(User user) {
        User manager = user.getManager();
        return new UserResponse(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getRole(), user.isActive(),
                manager == null ? null : manager.getId());
    }
}
