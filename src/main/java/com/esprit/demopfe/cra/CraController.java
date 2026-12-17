package com.esprit.demopfe.cra;

import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class CraController {
    private static final String OWNER_PATH = "/api/cra/{year}/{month}";
    private static final String MANAGER_PATH = "/api/manager/users/{userId}/cra/{year}/{month}";
    private static final String ADMIN_PATH = "/api/admin/users/{userId}/cra/{year}/{month}";

    private final CraService cras;
    private final CraPdfService pdfs;
    private final CraPrefillService prefill;

    public CraController(CraService cras, CraPdfService pdfs, CraPrefillService prefill) {
        this.cras = cras;
        this.pdfs = pdfs;
        this.prefill = prefill;
    }

    @GetMapping(OWNER_PATH + "/prefill")
    public CraPrefillResponse prefill(@PathVariable int year, @PathVariable int month,
                                      @AuthenticationPrincipal Jwt jwt) {
        return prefill.suggest(Long.parseLong(jwt.getSubject()), year, month);
    }

    @GetMapping("/api/cra")
    public List<CraHistoryResponse> listOwnHistory(@AuthenticationPrincipal Jwt jwt) {
        return cras.listOwnHistory(Long.parseLong(jwt.getSubject()));
    }

    @GetMapping(OWNER_PATH)
    public CraResponse get(@PathVariable int year, @PathVariable int month,
                           @AuthenticationPrincipal Jwt jwt) {
        return cras.get(Long.parseLong(jwt.getSubject()), year, month);
    }

    @GetMapping(value = OWNER_PATH + "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadOwnPdf(@PathVariable int year, @PathVariable int month,
                                                  @AuthenticationPrincipal Jwt jwt) throws IOException {
        return downloadPdf(cras.getPdfData(Long.parseLong(jwt.getSubject()), year, month));
    }

    @GetMapping(value = MANAGER_PATH + "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadManagerPdf(@PathVariable long userId, @PathVariable int year,
                                                      @PathVariable int month,
                                                      @AuthenticationPrincipal Jwt jwt) throws IOException {
        return downloadPdf(cras.getPdfDataForManager(Long.parseLong(jwt.getSubject()), userId, year, month));
    }

    private ResponseEntity<byte[]> downloadPdf(CraPdfData data) throws IOException {
        String filename = String.format(Locale.ROOT, "cra-%04d-%02d.pdf", data.year(), data.month());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdfs.render(data));
    }

    @PostMapping(OWNER_PATH + "/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public CraEntryResponse add(@PathVariable int year, @PathVariable int month,
                                @Valid @RequestBody CraEntryRequest request,
                                @AuthenticationPrincipal Jwt jwt) {
        return cras.add(Long.parseLong(jwt.getSubject()), year, month, request);
    }

    @PostMapping(OWNER_PATH + "/entries/batch")
    public ResponseEntity<?> addBatch(@PathVariable int year, @PathVariable int month,
                                      @Valid @RequestBody CraBatchEntryRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        try {
            List<CraEntryResponse> created = cras.addBatch(Long.parseLong(jwt.getSubject()), year, month, request);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (ResponseStatusException ex) {
            return ResponseEntity.of(ex.getBody()).build();
        }
    }

    @PutMapping(OWNER_PATH + "/entries/batch")
    public ResponseEntity<?> updateBatch(@PathVariable int year, @PathVariable int month,
                                         @Valid @RequestBody CraBatchUpdateRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        try {
            return ResponseEntity.ok(cras.updateBatch(Long.parseLong(jwt.getSubject()), year, month, request));
        } catch (ResponseStatusException ex) {
            return ResponseEntity.of(ex.getBody()).build();
        }
    }

    @PutMapping(OWNER_PATH + "/entries/{entryId}")
    public CraEntryResponse update(@PathVariable int year, @PathVariable int month, @PathVariable long entryId,
                                   @Valid @RequestBody CraEntryRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return cras.update(Long.parseLong(jwt.getSubject()), year, month, entryId, request);
    }

    @DeleteMapping(OWNER_PATH + "/entries/{entryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable int year, @PathVariable int month, @PathVariable long entryId,
                       @AuthenticationPrincipal Jwt jwt) {
        cras.delete(Long.parseLong(jwt.getSubject()), year, month, entryId);
    }

    @PostMapping(OWNER_PATH + "/submit")
    public CraResponse submit(@PathVariable int year, @PathVariable int month,
                              @AuthenticationPrincipal Jwt jwt) {
        return cras.submit(Long.parseLong(jwt.getSubject()), year, month);
    }

    @GetMapping("/api/manager/cra/dashboard/{year}/{month}")
    public ManagerCraDashboardResponse getDashboard(@PathVariable int year, @PathVariable int month,
                                                     @AuthenticationPrincipal Jwt jwt) {
        return cras.getDashboard(Long.parseLong(jwt.getSubject()), year, month);
    }

    @GetMapping("/api/manager/cra/submitted")
    public List<SubmittedCraResponse> listSubmittedForManager(@AuthenticationPrincipal Jwt jwt) {
        return cras.listSubmittedForManager(Long.parseLong(jwt.getSubject()));
    }

    @GetMapping(MANAGER_PATH)
    public CraResponse getForManager(@PathVariable long userId, @PathVariable int year, @PathVariable int month,
                                     @AuthenticationPrincipal Jwt jwt) {
        return cras.getForManager(Long.parseLong(jwt.getSubject()), userId, year, month);
    }

    @GetMapping("/api/manager/users/{userId}/cras")
    public List<CraHistoryResponse> listHistoryForManager(@PathVariable long userId,
                                                         @AuthenticationPrincipal Jwt jwt) {
        return cras.listHistoryForManager(Long.parseLong(jwt.getSubject()), userId);
    }

    @GetMapping(ADMIN_PATH)
    public CraResponse getForAdmin(@PathVariable long userId, @PathVariable int year, @PathVariable int month,
                                   @AuthenticationPrincipal Jwt jwt) {
        return cras.getForAdmin(Long.parseLong(jwt.getSubject()), userId, year, month);
    }

    @PostMapping(MANAGER_PATH + "/validate")
    public CraResponse validate(@PathVariable long userId, @PathVariable int year, @PathVariable int month,
                                @AuthenticationPrincipal Jwt jwt) {
        return cras.validate(Long.parseLong(jwt.getSubject()), userId, year, month);
    }

    @PostMapping(MANAGER_PATH + "/reject")
    public CraResponse reject(@PathVariable long userId, @PathVariable int year, @PathVariable int month,
                              @Valid @RequestBody CraRejectRequest request, @AuthenticationPrincipal Jwt jwt) {
        return cras.reject(Long.parseLong(jwt.getSubject()), userId, year, month, request);
    }
}
