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
public class ActivityService {
    private final ActivityRepository repository;

    public ActivityService(ActivityRepository repository) {
        this.repository = repository;
    }

    public List<CatalogResponse> listAll() {
        return repository.findAllByOrderByIdAsc().stream()
                .map(Activity::toResponse)
                .toList();
    }

    public List<CatalogResponse> listActive() {
        return repository.findAllByActiveTrueOrderByIdAsc().stream()
                .map(Activity::toResponse)
                .toList();
    }

    @Transactional
    public CatalogResponse create(CatalogRequest request) {
        Activity entry = new Activity();
        entry.updateDetails(request);
        return save(entry);
    }

    @Transactional
    public CatalogResponse update(long id, CatalogRequest request) {
        Activity entry = find(id);
        entry.updateDetails(request);
        return save(entry);
    }

    @Transactional
    public CatalogResponse updateStatus(long id, CatalogStatusRequest request) {
        Activity entry = find(id);
        entry.setActive(request.active());
        return entry.toResponse();
    }

    private Activity find(long id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Activité introuvable."));
    }

    private CatalogResponse save(Activity entry) {
        try {
            return repository.saveAndFlush(entry).toResponse();
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uq_activities_name_normalized".equals(violation.getConstraintName())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ce nom est déjà utilisé.", exception);
                }
            }
            throw exception;
        }
    }
}
