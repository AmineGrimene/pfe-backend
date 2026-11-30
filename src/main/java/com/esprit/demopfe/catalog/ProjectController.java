package com.esprit.demopfe.catalog;

import com.esprit.demopfe.user.UserService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProjectController {
    private static final String ADMIN_PATH = "/api/admin/projects";

    private final ProjectService service;
    private final UserService users;

    public ProjectController(ProjectService service, UserService users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/api/projects")
    public List<CatalogResponse> listActive() {
        return service.listActive();
    }

    @GetMapping("/api/projects/me")
    public List<CatalogResponse> listMyActiveProjects(@AuthenticationPrincipal Jwt jwt) {
        return users.listMyActiveProjects(Long.parseLong(jwt.getSubject()));
    }

    @GetMapping(ADMIN_PATH)
    public List<CatalogResponse> listAll() {
        return service.listAll();
    }

    @PostMapping(ADMIN_PATH)
    public ResponseEntity<CatalogResponse> create(@Valid @RequestBody CatalogRequest request) {
        CatalogResponse entry = service.create(request);
        return ResponseEntity.created(URI.create(ADMIN_PATH + "/" + entry.id())).body(entry);
    }

    @PutMapping(ADMIN_PATH + "/{id}")
    public CatalogResponse update(@PathVariable long id, @Valid @RequestBody CatalogRequest request) {
        return service.update(id, request);
    }

    @PatchMapping(ADMIN_PATH + "/{id}/status")
    public CatalogResponse updateStatus(@PathVariable long id, @Valid @RequestBody CatalogStatusRequest request) {
        return service.updateStatus(id, request);
    }
}
