package com.esprit.demopfe.cra;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cra/{year}/{month}")
public class CraController {
    private final CraService cras;

    public CraController(CraService cras) {
        this.cras = cras;
    }

    @GetMapping
    public CraResponse get(@PathVariable int year, @PathVariable int month,
                           @AuthenticationPrincipal Jwt jwt) {
        return cras.get(Long.parseLong(jwt.getSubject()), year, month);
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public CraEntryResponse add(@PathVariable int year, @PathVariable int month,
                                @Valid @RequestBody CraEntryRequest request,
                                @AuthenticationPrincipal Jwt jwt) {
        return cras.add(Long.parseLong(jwt.getSubject()), year, month, request);
    }

    @PutMapping("/entries/{entryId}")
    public CraEntryResponse update(@PathVariable int year, @PathVariable int month, @PathVariable long entryId,
                                   @Valid @RequestBody CraEntryRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return cras.update(Long.parseLong(jwt.getSubject()), year, month, entryId, request);
    }

    @DeleteMapping("/entries/{entryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable int year, @PathVariable int month, @PathVariable long entryId,
                       @AuthenticationPrincipal Jwt jwt) {
        cras.delete(Long.parseLong(jwt.getSubject()), year, month, entryId);
    }
}
