package com.esprit.demopfe.cra;

import com.esprit.demopfe.catalog.Activity;
import com.esprit.demopfe.catalog.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "cra_entries", schema = "public")
public class CraEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cra_id", nullable = false, updatable = false)
    private Cra cra;

    @Column(name = "work_date", nullable = false)
    private LocalDate date;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "activity_id", nullable = false)
    private Activity activity;

    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal fraction;

    @Column(length = 1000)
    private String comment;

    protected CraEntry() {
    }

    CraEntry(Cra cra) {
        this.cra = cra;
    }

    long getId() {
        return id;
    }

    LocalDate getDate() {
        return date;
    }

    Project getProject() {
        return project;
    }

    Long getProjectId() {
        return project == null ? null : project.getId();
    }

    Activity getActivity() {
        return activity;
    }

    BigDecimal getFraction() {
        return fraction;
    }

    void update(CraEntryRequest request, Project project, Activity activity) {
        this.date = request.date();
        this.project = project;
        this.activity = activity;
        this.fraction = request.fraction().setScale(2);
        this.comment = request.comment();
    }

    CraEntryResponse toResponse() {
        return new CraEntryResponse(id, date, getProjectId(), activity.getId(), fraction, comment);
    }
}
