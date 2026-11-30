package com.esprit.demopfe.catalog;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ActivityController {
    private static final String ADMIN_PATH = "/api/admin/activities";

    private final ActivityService service;

    public ActivityController(ActivityService service) {
        this.service = service;
    }

    @GetMapping("/api/activities")
    public List<ActivityResponse> listActive(@RequestParam(defaultValue = "TRAVAIL") ActivityType type) {
        return service.listActive(type);
    }

    @GetMapping(ADMIN_PATH)
    public List<ActivityResponse> listAll() {
        return service.listAll();
    }

    @PostMapping(ADMIN_PATH)
    public ResponseEntity<ActivityResponse> create(@Valid @RequestBody CatalogRequest request) {
        ActivityResponse entry = service.create(request);
        return ResponseEntity.created(URI.create(ADMIN_PATH + "/" + entry.id())).body(entry);
    }

    @PutMapping(ADMIN_PATH + "/{id}")
    public ActivityResponse update(@PathVariable long id, @Valid @RequestBody CatalogRequest request) {
        return service.update(id, request);
    }

    @PatchMapping(ADMIN_PATH + "/{id}/status")
    public ActivityResponse updateStatus(@PathVariable long id, @Valid @RequestBody CatalogStatusRequest request) {
        return service.updateStatus(id, request);
    }
}
