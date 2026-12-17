package com.esprit.demopfe.leave;

import com.esprit.demopfe.calendar.CompanyHolidayService;
import com.esprit.demopfe.user.Role;
import com.esprit.demopfe.user.User;
import com.esprit.demopfe.user.UserRepository;
import com.esprit.demopfe.user.UserService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.esprit.demopfe.leave.LeaveStatus.*;
import static java.math.BigDecimal.ZERO;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class LeaveService {
    private final LeaveRequestRepository requests;
    private final LeaveBalanceRepository balances;
    private final CompanyHolidayService holidays;
    private final UserRepository users;
    private final UserService userService;

    public LeaveService(LeaveRequestRepository requests, LeaveBalanceRepository balances,
                        CompanyHolidayService holidays, UserRepository users, UserService userService) {
        this.requests = requests;
        this.balances = balances;
        this.holidays = holidays;
        this.users = users;
        this.userService = userService;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LeaveDto.Request create(long actorId, LeaveDto.Create input) {
        User employee = userService.lockWritesAndFindActor(actorId);
        requireEmployee(employee);
        User manager = employee.getManager();
        if (manager == null || manager.getId() == actorId || !manager.isActive() || manager.getRole() != Role.MANAGER) {
            throw new ResponseStatusException(CONFLICT, "Un manager direct actif est requis.");
        }
        if (requests.existsByEmployeeIdAndStatus(actorId, EN_ATTENTE)) {
            throw new ResponseStatusException(CONFLICT, "Vous avez déjà une demande en attente.");
        }

        List<LocalDate> dates = workingDates(input);
        int year = input.startDate().getYear();
        LeaveRequest request = new LeaveRequest(employee, input, dates);
        List<LeaveRequest> active = activeRequests(actorId, year);
        checkOverlap(request, active);
        if (input.leaveType() == LeaveType.ANNUEL) {
            var balance = calculate(year, allocated(actorId, year), active);
            if (request.getDayCount().compareTo(balance.availableDays()) > 0) {
                throw new ResponseStatusException(CONFLICT, "Solde annuel disponible insuffisant.");
            }
        }
        return requests.saveAndFlush(request).toResponse();
    }

    private List<LocalDate> workingDates(LeaveDto.Create input) {
        LocalDate start = input.startDate();
        LocalDate end = input.endDate();
        checkYear(start.getYear());
        if (end.isBefore(start)) {
            throw new ResponseStatusException(BAD_REQUEST, "La fin doit suivre ou égaler la date de début.");
        }
        if (start.getYear() != end.getYear()) {
            throw new ResponseStatusException(BAD_REQUEST, "Créez deux demandes distinctes, une par année civile.");
        }
        if (start.isBefore(LocalDate.now())) {
            throw new ResponseStatusException(BAD_REQUEST, "Une demande rétroactive est interdite.");
        }
        if (input.durationType() == DurationType.DEMI_JOURNEE && !start.equals(end)) {
            throw new ResponseStatusException(BAD_REQUEST, "Une demi-journée exige une date unique.");
        }
        Set<LocalDate> excluded = new HashSet<>();
        holidays.listByYear(start.getYear())
                .forEach(day -> excluded.add(day.holidayDate()));
        List<LocalDate> dates = start.datesUntil(end.plusDays(1))
                .filter(date -> date.getDayOfWeek().getValue() <= 5 && !excluded.contains(date)).toList();
        if (dates.isEmpty()) {
            throw new ResponseStatusException(BAD_REQUEST, "La période ne contient aucun jour ouvré non férié.");
        }
        return dates;
    }

    private static void checkOverlap(LeaveRequest candidate, List<LeaveRequest> active) {
        Map<LocalDate, Integer> occupied = new HashMap<>();
        for (LeaveRequest prior : active) {
            for (LocalDate date : prior.dates()) {
                occupied.merge(date, prior.halfDaysPerDate(), Integer::sum);
            }
        }
        for (LocalDate date : candidate.dates()) {
            if (occupied.getOrDefault(date, 0) + candidate.halfDaysPerDate() > 2) {
                throw new ResponseStatusException(CONFLICT, "Cumul supérieur à un jour le " + date + ".");
            }
        }
    }

    public List<LeaveDto.Request> mine(long actorId) {
        requireEmployee(user(actorId));
        return requests.findByEmployeeIdOrderByCreatedAtDesc(actorId).stream().map(LeaveRequest::toResponse).toList();
    }

    public LeaveDto.Request detail(long actorId, long id) {
        requireEmployee(user(actorId));
        return own(actorId, id).toResponse();
    }

    private LeaveRequest own(long actorId, long id) {
        return requests.findByEmployeeIdAndId(actorId, id).orElseThrow(LeaveService::missing);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LeaveDto.Request cancel(long actorId, long id) {
        requireEmployee(userService.lockWritesAndFindActor(actorId));
        LeaveRequest request = own(actorId, id);
        requirePending(request);
        request.cancel();
        return request.toResponse();
    }

    public List<LeaveDto.Request> pending(long actorId) {
        requireRole(user(actorId), Role.MANAGER);
        return requests.findByEmployeeManagerIdAndStatusOrderByCreatedAtAsc(actorId, EN_ATTENTE).stream()
                .map(LeaveRequest::toResponse).toList();
    }

    public List<LeaveDto.Request> history(long actorId) {
        requireRole(user(actorId), Role.MANAGER);
        return requests.findByDecidedByIdOrderByDecidedAtDesc(actorId).stream()
                .map(LeaveRequest::toResponse).toList();
    }

    public LeaveDto.Request managerDetail(long actorId, long id) {
        requireRole(user(actorId), Role.MANAGER);
        LeaveRequest request = requests.findById(id).orElseThrow(LeaveService::missing);
        if (!Objects.equals(request.deciderId(), actorId)) {
            requireDirectManager(actorId, request.getEmployee());
        }
        return request.toResponse();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LeaveDto.Request decide(long actorId, long id, LeaveDto.Reject rejection) {
        User manager = userService.lockWritesAndFindActor(actorId);
        requireRole(manager, Role.MANAGER);
        LeaveRequest request = requests.findById(id).orElseThrow(LeaveService::missing);
        User employee = request.getEmployee();
        requireDirectManager(actorId, employee);
        requirePending(request);
        if (!employee.isActive() || employee.getRole() == Role.ADMIN) {
            throw new ResponseStatusException(CONFLICT, "Le demandeur n’est plus éligible.");
        }
        request.decide(manager, rejection == null ? null : rejection.reason().strip());
        return request.toResponse();
    }

    private static void requireDirectManager(long actorId, User employee) {
        if (employee.getId() == actorId || employee.getManager() == null || employee.getManager().getId() != actorId) {
            throw new AccessDeniedException("Demande hors périmètre.");
        }
    }

    private static void requirePending(LeaveRequest request) {
        if (request.getStatus() != EN_ATTENTE) {
            throw new ResponseStatusException(CONFLICT, "Cette demande a déjà été traitée ou annulée.");
        }
    }

    public LeaveDto.Balance balance(long actorId, int year) {
        requireEmployee(user(actorId));
        checkYear(year);
        return balanceFor(actorId, year);
    }

    public LeaveDto.Summary summary(long actorId, int year) {
        var balance = balance(actorId, year);
        return new LeaveDto.Summary(year, balance.allocatedDays(), balance.usedDays(),
                balance.closed() ? balance.remainingDays() : ZERO, balance.closed(),
                balance.closed() ? "Votre solde de congés " + year + " est clôturé. Consultez votre bilan annuel." : null);
    }

    public List<LeaveDto.EmployeeBalance> listBalances(long actorId, int year) {
        requireRole(user(actorId), Role.ADMIN);
        checkYear(year);
        return users.findAll(Sort.by("id")).stream()
                .filter(LeaveService::employeeRole)
                .map(u -> new LeaveDto.EmployeeBalance(u.getId(), u.getFirstName(), u.getLastName(),
                        balanceFor(u.getId(), year))).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LeaveDto.Balance allocate(long actorId, long userId, int year, BigDecimal days) {
        requireRole(userService.lockWritesAndFindActor(actorId), Role.ADMIN);
        checkYear(year);
        if (year < LocalDate.now().getYear()) {
            throw new ResponseStatusException(CONFLICT, "Les droits de cette année sont clôturés.");
        }
        if (days.remainder(new BigDecimal("0.5")).signum() != 0) {
            throw new ResponseStatusException(BAD_REQUEST, "L’attribution doit être un multiple de 0,5 jour.");
        }
        User employee = user(userId);
        if (!employeeRole(employee)) {
            throw new ResponseStatusException(BAD_REQUEST, "Ce compte ne bénéficie pas de congés.");
        }
        var result = calculate(year, days, activeRequests(userId, year));
        if (result.availableDays().signum() < 0) {
            throw new ResponseStatusException(CONFLICT, "Attribution inférieure aux jours approuvés et réservés.");
        }
        LeaveBalance balance = balances.findByUserIdAndYear(userId, year)
                .orElseGet(() -> new LeaveBalance(employee, year));
        balance.allocate(days);
        balances.save(balance);
        return result;
    }

    private LeaveDto.Balance balanceFor(long employeeId, int year) {
        return calculate(year, allocated(employeeId, year), activeRequests(employeeId, year));
    }

    private BigDecimal allocated(long employeeId, int year) {
        return balances.findByUserIdAndYear(employeeId, year).map(LeaveBalance::getAllocatedDays).orElse(ZERO);
    }

    // A pending request blocks the whole date until the manager decides.
    public Map<LocalDate, Integer> blockedHalfDaysForCra(long employeeId, int year) {
        Map<LocalDate, Integer> blocked = new HashMap<>();
        for (LeaveRequest request : activeRequests(employeeId, year)) {
            int units = request.getStatus() == EN_ATTENTE ? 2 : request.halfDaysPerDate();
            for (LocalDate date : request.dates()) {
                blocked.merge(date, units, Integer::sum);
            }
        }
        return blocked;
    }

    private List<LeaveRequest> activeRequests(long employeeId, int year) {
        return requests.findByEmployeeIdAndStartDateBetweenAndStatusIn(employeeId,
                LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), List.of(EN_ATTENTE, APPROUVEE));
    }

    private static LeaveDto.Balance calculate(int year, BigDecimal allocated, List<LeaveRequest> active) {
        BigDecimal used = ZERO;
        BigDecimal reserved = ZERO;
        for (LeaveRequest request : active) {
            if (request.getLeaveType() != LeaveType.ANNUEL) continue;
            if (request.getStatus() == APPROUVEE) used = used.add(request.getDayCount());
            if (request.getStatus() == EN_ATTENTE) reserved = reserved.add(request.getDayCount());
        }
        BigDecimal remaining = allocated.subtract(used);
        boolean closed = year < LocalDate.now().getYear();
        return new LeaveDto.Balance(year, allocated, used, reserved, remaining,
                closed ? ZERO : remaining.subtract(reserved), closed);
    }

    private static void checkYear(int year) {
        if (year < 1 || year > 9999) throw new ResponseStatusException(BAD_REQUEST, "Année invalide.");
    }

    private User user(long id) {
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Utilisateur introuvable."));
    }

    private static boolean employeeRole(User user) {
        return user.getRole() == Role.COLLABORATEUR || user.getRole() == Role.MANAGER;
    }

    private static void requireEmployee(User user) {
        if (!user.isActive() || !employeeRole(user)) throw new AccessDeniedException("Salarié actif requis.");
    }

    private static void requireRole(User user, Role role) {
        if (!user.isActive() || user.getRole() != role) throw new AccessDeniedException("Accès interdit.");
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(NOT_FOUND, "Demande introuvable.");
    }
}
