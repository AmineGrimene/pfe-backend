package com.esprit.demopfe.calendar;

import java.time.LocalDate;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class CompanyHolidayService {
    private final CompanyHolidayRepository repository;

    public CompanyHolidayService(CompanyHolidayRepository repository) {
        this.repository = repository;
    }

    public List<CompanyHolidayResponse> listByYear(int year) {
        if (year < 1 || year > 9999) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Année invalide.");
        }
        return repository.findByHolidayDateBetweenOrderByHolidayDateAsc(
                        LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
                .stream().map(CompanyHoliday::toResponse).toList();
    }

    @Transactional
    public CompanyHolidayResponse create(CompanyHolidayRequest request) {
        CompanyHoliday holiday = new CompanyHoliday();
        holiday.updateDetails(request);
        return save(holiday);
    }

    @Transactional
    public CompanyHolidayResponse update(long id, CompanyHolidayRequest request) {
        CompanyHoliday holiday = find(id);
        holiday.updateDetails(request);
        return save(holiday);
    }

    @Transactional
    public void delete(long id) {
        repository.delete(find(id));
    }

    private CompanyHoliday find(long id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Jour férié introuvable."));
    }

    private CompanyHolidayResponse save(CompanyHoliday holiday) {
        try {
            return repository.saveAndFlush(holiday).toResponse();
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uq_company_holidays_date".equals(violation.getConstraintName())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Un jour férié existe déjà pour cette date.", exception);
                }
            }
            throw exception;
        }
    }
}
