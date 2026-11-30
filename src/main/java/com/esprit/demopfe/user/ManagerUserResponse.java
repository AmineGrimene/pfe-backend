package com.esprit.demopfe.user;

public record ManagerUserResponse(long id, String firstName, String lastName, String email) {
    static ManagerUserResponse from(User user) {
        return new ManagerUserResponse(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail());
    }
}
