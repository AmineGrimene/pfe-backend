package com.esprit.demopfe.leave;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {
    boolean existsByEmployeeIdAndStatus(long employeeId, LeaveStatus status);
    Optional<LeaveRequest> findByEmployeeIdAndId(long employeeId, long id);
    List<LeaveRequest> findByEmployeeIdOrderByCreatedAtDesc(long employeeId);
    List<LeaveRequest> findByEmployeeIdAndStartDateBetweenAndStatusIn(
            long employeeId, LocalDate from, LocalDate to, List<LeaveStatus> statuses);

    @EntityGraph(attributePaths = "employee")
    List<LeaveRequest> findByEmployeeManagerIdAndStatusOrderByCreatedAtAsc(long managerId, LeaveStatus status);

    @EntityGraph(attributePaths = "employee")
    List<LeaveRequest> findByDecidedByIdOrderByDecidedAtDesc(long managerId);
}
