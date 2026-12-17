package com.esprit.demopfe.leave;

import com.esprit.demopfe.user.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Entity
@Table(schema = "public", name = "leave_requests")
public class LeaveRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id")
    private User employee;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private LeaveType leaveType;
    private LocalDate startDate;
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DurationType durationType;

    // Freeze the working dates so later holiday edits cannot change past reservations.
    @Column(columnDefinition = "date[]", nullable = false)
    private LocalDate[] countedDates;

    @Column(precision = 4, scale = 1)
    private BigDecimal dayCount;

    @Column(length = 500)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private LeaveStatus status;
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private User decidedBy;
    private Instant decidedAt;

    @Column(length = 500)
    private String rejectionReason;
    private Instant cancelledAt;

    @Version
    private long version;

    protected LeaveRequest() {}

    LeaveRequest(User employee, LeaveDto.Create input, List<LocalDate> dates) {
        this.employee = employee;
        leaveType = input.leaveType();
        startDate = input.startDate();
        endDate = input.endDate();
        durationType = input.durationType();
        countedDates = dates.toArray(LocalDate[]::new);
        dayCount = durationType == DurationType.DEMI_JOURNEE
                ? new BigDecimal("0.5") : BigDecimal.valueOf(dates.size());
        comment = input.comment() == null ? null : input.comment().strip();
        createdAt = Instant.now();
        status = LeaveStatus.EN_ATTENTE;
    }

    User getEmployee() { return employee; }
    LeaveStatus getStatus() { return status; }
    LeaveType getLeaveType() { return leaveType; }
    BigDecimal getDayCount() { return dayCount; }
    List<LocalDate> dates() { return List.of(countedDates); }
    int halfDaysPerDate() { return durationType == DurationType.DEMI_JOURNEE ? 1 : 2; }
    Long deciderId() { return decidedBy == null ? null : decidedBy.getId(); }

    void cancel() {
        status = LeaveStatus.ANNULEE;
        cancelledAt = Instant.now();
    }

    void decide(User manager, String reason) {
        status = reason == null ? LeaveStatus.APPROUVEE : LeaveStatus.REFUSEE;
        decidedBy = manager;
        decidedAt = Instant.now();
        rejectionReason = reason;
    }

    LeaveDto.Request toResponse() {
        return new LeaveDto.Request(id, employee.getId(), employee.getFirstName(), employee.getLastName(),
                leaveType, startDate, endDate, durationType, dayCount, comment, status,
                createdAt, deciderId(), decidedAt, rejectionReason, cancelledAt);
    }
}
