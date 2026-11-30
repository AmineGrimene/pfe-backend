package com.esprit.demopfe.catalog;

public record ActivityResponse(long id, String name, String description, boolean active, ActivityType type) {
}
