package com.esprit.demopfe.auth;

import com.esprit.demopfe.user.Role;
import com.esprit.demopfe.user.User;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {
    @Override
    public String toString() {
        return "LoginResponse[token redacted]";
    }

    public record UserResponse(long id, String firstName, String lastName, String email, Role role, boolean hasPhoto) {
        static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getFirstName(), user.getLastName(),
                    user.getEmail(), user.getRole(), user.hasPhoto());
        }
    }
}
