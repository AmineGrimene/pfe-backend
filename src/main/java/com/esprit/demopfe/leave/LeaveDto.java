package com.esprit.demopfe.leave;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.validator.constraints.CodePointLength;

public final class LeaveDto {
    private LeaveDto() {}

    public record Create(@NotNull LeaveType leaveType, @NotNull LocalDate startDate,
                         @NotNull LocalDate endDate, @NotNull DurationType durationType,
                         @CodePointLength(max = 500) String comment) {}

    public record Reject(@NotBlank @CodePointLength(max = 500) String reason) {}

    public record Allocation(@NotNull @PositiveOrZero @DecimalMax("999999999.5") BigDecimal allocatedDays) {}

    public record Request(long id, long employeeId, String firstName, String lastName,
                          LeaveType leaveType, LocalDate startDate, LocalDate endDate,
                          DurationType durationType, BigDecimal dayCount, String comment,
                          LeaveStatus status, Instant createdAt, Long decidedBy, Instant decidedAt,
                          String rejectionReason, Instant cancelledAt) {}

    public record Balance(int year, BigDecimal allocatedDays, BigDecimal usedDays, BigDecimal reservedDays,
                          BigDecimal remainingDays, BigDecimal availableDays, boolean closed) {}

    public record EmployeeBalance(long userId, String firstName, String lastName, Balance balance) {}

    public record Summary(int year, BigDecimal allocatedDays, BigDecimal usedDays, BigDecimal expiredDays,
                          boolean closed, String message) {}
}
