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

    public List<ActivityResponse> listAll() {
        return repository.findAllByOrderByIdAsc().stream()
                .map(Activity::toResponse)
                .toList();
    }

    public List<ActivityResponse> listActive(ActivityType type) {
        return repository.findAllByTypeAndActiveTrueOrderByIdAsc(type).stream()
                .map(Activity::toResponse)
                .toList();
    }

    @Transactional
    public ActivityResponse create(CatalogRequest request) {
        Activity entry = new Activity();
        entry.updateDetails(request);
        return save(entry);
    }

    @Transactional
    public ActivityResponse update(long id, CatalogRequest request) {
        Activity entry = findEditable(id);
        entry.updateDetails(request);
        return save(entry);
    }

    @Transactional
    public ActivityResponse updateStatus(long id, CatalogStatusRequest request) {
        Activity entry = findEditable(id);
        entry.setActive(request.active());
        return entry.toResponse();
    }

    private Activity findEditable(long id) {
        Activity entry = repository.findById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Activité introuvable."));
        if (entry.getType() == ActivityType.ABSENCE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Une activité système ne peut pas être modifiée.");
        }
        return entry;
    }

    private ActivityResponse save(Activity entry) {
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
