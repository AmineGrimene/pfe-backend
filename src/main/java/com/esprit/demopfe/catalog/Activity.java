package com.esprit.demopfe.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "activities", schema = "public")
@DynamicUpdate
public class Activity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private boolean active = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private ActivityType type = ActivityType.TRAVAIL;

    protected Activity() {
    }

    void updateDetails(CatalogRequest request) {
        this.name = request.name();
        this.description = request.description();
    }

    void setActive(boolean active) {
        this.active = active;
    }

    public long getId() {
        return id;
    }

    public boolean isActive() {
        return active;
    }

    public ActivityType getType() {
        return type;
    }

    ActivityResponse toResponse() {
        return new ActivityResponse(id, name, description, active, type);
    }
}
