package com.esprit.demopfe.catalog;

import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ProjectService {
    private final ProjectRepository repository;

    public ProjectService(ProjectRepository repository) {
        this.repository = repository;
    }

    public List<CatalogResponse> listAll() {
        return repository.findAllByOrderByIdAsc().stream()
                .map(Project::toResponse)
                .toList();
    }

    public List<CatalogResponse> listActive() {
        return repository.findAllByActiveTrueOrderByIdAsc().stream()
                .map(Project::toResponse)
                .toList();
    }

    @Transactional
    public CatalogResponse create(CatalogRequest request) {
        Project entry = new Project();
        entry.updateDetails(request);
        return save(entry);
    }

    @Transactional
    public CatalogResponse update(long id, CatalogRequest request) {
        Project entry = find(id);
        entry.updateDetails(request);
        return save(entry);
    }

    @Transactional
    public CatalogResponse updateStatus(long id, CatalogStatusRequest request) {
        Project entry = find(id);
        entry.setActive(request.active());
        return entry.toResponse();
    }

    private Project find(long id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Projet introuvable."));
    }

    private CatalogResponse save(Project entry) {
        try {
            return repository.saveAndFlush(entry).toResponse();
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uq_projects_name_normalized".equals(violation.getConstraintName())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ce nom est déjà utilisé.", exception);
                }
            }
            throw exception;
        }
    }
}
