package com.esprit.demopfe.user;

import com.esprit.demopfe.catalog.CatalogResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/manager/users/{userId}/projects")
public class ProjectAssignmentController {
    private final UserService users;

    public ProjectAssignmentController(UserService users) {
        this.users = users;
    }

    @GetMapping
    public List<CatalogResponse> list(@PathVariable long userId,
                                      @AuthenticationPrincipal Jwt jwt) {
        return users.listAssignedProjects(userId, Long.parseLong(jwt.getSubject()));
    }

    @PutMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void assign(@PathVariable long userId, @PathVariable long projectId,
                       @AuthenticationPrincipal Jwt jwt) {
        users.assignProject(userId, projectId, Long.parseLong(jwt.getSubject()));
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable long userId, @PathVariable long projectId,
                       @AuthenticationPrincipal Jwt jwt) {
        users.removeAssignedProject(userId, projectId, Long.parseLong(jwt.getSubject()));
    }
}
