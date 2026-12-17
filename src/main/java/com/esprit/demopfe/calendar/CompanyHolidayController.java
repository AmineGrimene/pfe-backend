package com.esprit.demopfe.calendar;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class CompanyHolidayController {
    private static final String ADMIN_PATH = "/api/admin/calendar/holidays";
    private final CompanyHolidayService service;

    public CompanyHolidayController(CompanyHolidayService service) {
        this.service = service;
    }

    @GetMapping("/api/calendar/holidays")
    public List<CompanyHolidayResponse> listByYear(@RequestParam int year) {
        return service.listByYear(year);
    }

    @PostMapping(ADMIN_PATH)
    public ResponseEntity<CompanyHolidayResponse> create(@Valid @RequestBody CompanyHolidayRequest request) {
        CompanyHolidayResponse holiday = service.create(request);
        return ResponseEntity.created(URI.create(ADMIN_PATH + "/" + holiday.id())).body(holiday);
    }

    @PutMapping(ADMIN_PATH + "/{id}")
    public CompanyHolidayResponse update(@PathVariable long id, @Valid @RequestBody CompanyHolidayRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping(ADMIN_PATH + "/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        service.delete(id);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> handleError(ResponseStatusException exception) {
        return ResponseEntity.of(exception.getBody()).build();
    }
}
