package com.esprit.demopfe.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "company_holidays", schema = "public")
public class CompanyHoliday {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "holiday_date", nullable = false, unique = true)
    private LocalDate holidayDate;

    @Column(nullable = false, length = 150)
    private String name;

    protected CompanyHoliday() {
    }

    void updateDetails(CompanyHolidayRequest request) {
        holidayDate = request.holidayDate();
        name = request.name().strip();
    }

    CompanyHolidayResponse toResponse() {
        return new CompanyHolidayResponse(id, holidayDate, name);
    }
}
