package com.esprit.demopfe.calendar;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.hibernate.validator.constraints.CodePointLength;

public record CompanyHolidayRequest(
        @NotNull LocalDate holidayDate,
        @NotBlank @CodePointLength(max = 150) String name) {

    @AssertTrue(message = "L’année doit être comprise entre 1 et 9999.")
    public boolean isYearValid() {
        return holidayDate == null || (holidayDate.getYear() >= 1 && holidayDate.getYear() <= 9999);
    }
}
