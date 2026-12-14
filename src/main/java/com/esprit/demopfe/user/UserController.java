package com.esprit.demopfe.user;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class UserController {
    private static final String ADMIN_PATH = "/api/admin/users";

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping(ADMIN_PATH)
    public List<UserResponse> list() {
        return users.list();
    }

    @GetMapping("/api/hierarchy")
    public List<HierarchyNodeResponse> hierarchy(@AuthenticationPrincipal Jwt jwt) {
        return users.hierarchy(Long.parseLong(jwt.getSubject()));
    }

    @GetMapping("/api/manager/users")
    public List<ManagerUserResponse> listDirectReports(@AuthenticationPrincipal Jwt jwt) {
        return users.listDirectReports(Long.parseLong(jwt.getSubject()));
    }

    @PostMapping(ADMIN_PATH)
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request,
                                               @AuthenticationPrincipal Jwt jwt) {
        UserResponse user = users.create(request, Long.parseLong(jwt.getSubject()));
        return ResponseEntity.created(URI.create(ADMIN_PATH + "/" + user.id())).body(user);
    }

    @PutMapping(ADMIN_PATH + "/{id}")
    public UserResponse update(@PathVariable long id, @Valid @RequestBody UpdateUserRequest request,
                               @AuthenticationPrincipal Jwt jwt) {
        return users.update(id, request, Long.parseLong(jwt.getSubject()));
    }

    @PatchMapping(ADMIN_PATH + "/{id}/status")
    public UserResponse updateStatus(@PathVariable long id,
                                     @Valid @RequestBody UpdateUserStatusRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        return users.updateStatus(id, request, Long.parseLong(jwt.getSubject()));
    }

    @PatchMapping(ADMIN_PATH + "/{id}/manager")
    public UserResponse updateManager(@PathVariable long id,
                                      @Valid @RequestBody UpdateUserManagerRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        return users.updateManager(id, request.managerId(), Long.parseLong(jwt.getSubject()));
    }
}
