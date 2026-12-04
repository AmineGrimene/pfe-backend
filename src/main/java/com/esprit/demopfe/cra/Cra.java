package com.esprit.demopfe.cra;

import com.esprit.demopfe.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

@Entity
@Table(name = "cra", schema = "public")
public class Cra {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(nullable = false, updatable = false)
    private int year;

    @Column(nullable = false, updatable = false)
    private int month;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CraStatus status = CraStatus.BROUILLON;

    @Column(length = 1000)
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "validated_by")
    private User validatedBy;

    private Instant validatedAt;

    protected Cra() {
    }

    Cra(User user, YearMonth period) {
        this.user = user;
        this.year = period.getYear();
        this.month = period.getMonthValue();
    }

    long getId() {
        return id;
    }

    CraStatus getStatus() {
        return status;
    }

    User getUser() {
        return user;
    }

    Long getValidatedById() {
        return validatedBy == null ? null : validatedBy.getId();
    }

    void submit() {
        status = CraStatus.SOUMIS;
        rejectionReason = null;
    }

    void reject(String reason) {
        status = CraStatus.REJETE;
        rejectionReason = reason;
    }

    void validate(User manager) {
        status = CraStatus.VALIDE;
        validatedBy = manager;
        validatedAt = Instant.now();
    }

    CraResponse toResponse(List<CraEntryResponse> entries) {
        return new CraResponse(id, year, month, status, entries, rejectionReason, getValidatedById(), validatedAt);
    }

    CraPdfData toPdfData(List<CraPdfData.Line> lines) {
        String validator = validatedBy == null ? null : validatedBy.getFirstName() + " " + validatedBy.getLastName();
        return new CraPdfData(user.getFirstName() + " " + user.getLastName(), year, month,
                status, lines, rejectionReason, validator, validatedAt);
    }
}
