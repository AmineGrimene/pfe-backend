package com.esprit.demopfe.user;

public record UserResponse(long id, String firstName, String lastName, String email,
                           Role role, boolean active) {
    static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getRole(), user.isActive());
    }
}
