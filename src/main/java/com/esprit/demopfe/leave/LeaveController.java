package com.esprit.demopfe.leave;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class LeaveController {
    private final LeaveService service;

    public LeaveController(LeaveService service) {
        this.service = service;
    }

    private static long actor(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }

    @PostMapping("/api/leaves")
    @ResponseStatus(HttpStatus.CREATED)
    public LeaveDto.Request create(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody LeaveDto.Create input) {
        return service.create(actor(jwt), input);
    }

    @GetMapping("/api/leaves/me")
    public List<LeaveDto.Request> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(actor(jwt));
    }

    @GetMapping("/api/leaves/me/{id}")
    public LeaveDto.Request detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.detail(actor(jwt), id);
    }

    @PostMapping("/api/leaves/{id}/cancel")
    public LeaveDto.Request cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.cancel(actor(jwt), id);
    }

    @GetMapping("/api/manager/leaves/pending")
    public List<LeaveDto.Request> pending(@AuthenticationPrincipal Jwt jwt) {
        return service.pending(actor(jwt));
    }

    @GetMapping("/api/manager/leaves/{id}")
    public LeaveDto.Request managerDetail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.managerDetail(actor(jwt), id);
    }

    @PostMapping("/api/manager/leaves/{id}/approve")
    public LeaveDto.Request approve(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.decide(actor(jwt), id, null);
    }

    @PostMapping("/api/manager/leaves/{id}/reject")
    public LeaveDto.Request reject(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody LeaveDto.Reject input) {
        return service.decide(actor(jwt), id, input);
    }

    @GetMapping("/api/manager/leaves/history")
    public List<LeaveDto.Request> history(@AuthenticationPrincipal Jwt jwt) {
        return service.history(actor(jwt));
    }

    @GetMapping("/api/leaves/balance")
    public LeaveDto.Balance balance(@AuthenticationPrincipal Jwt jwt, @RequestParam int year) {
        return service.balance(actor(jwt), year);
    }

    @GetMapping("/api/leaves/balance/summary")
    public LeaveDto.Summary summary(@AuthenticationPrincipal Jwt jwt, @RequestParam int year) {
        return service.summary(actor(jwt), year);
    }

    @PutMapping("/api/admin/leaves/balances/{userId}/{year}")
    public LeaveDto.Balance allocate(@AuthenticationPrincipal Jwt jwt, @PathVariable long userId, @PathVariable int year,
            @Valid @RequestBody LeaveDto.Allocation input) {
        return service.allocate(actor(jwt), userId, year, input.allocatedDays());
    }

    @GetMapping("/api/admin/leaves/balances")
    public List<LeaveDto.EmployeeBalance> listBalances(@AuthenticationPrincipal Jwt jwt, @RequestParam int year) {
        return service.listBalances(actor(jwt), year);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> businessError(ResponseStatusException exception) {
        return ResponseEntity.of(exception.getBody()).build();
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<?> concurrentDecision() {
        return ResponseEntity.of(org.springframework.http.ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "La demande a changé. Actualisez la liste.")).build();
    }
}
