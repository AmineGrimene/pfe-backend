package com.esprit.demopfe.calendar;

import java.time.LocalDate;

public record CompanyHolidayResponse(Long id, LocalDate holidayDate, String name) {
}
