package com.esprit.demopfe.cra;

import com.esprit.demopfe.calendar.CompanyHolidayService;
import com.esprit.demopfe.catalog.ActivityType;
import com.esprit.demopfe.catalog.CatalogResponse;
import com.esprit.demopfe.cra.CraPrefillResponse.Suggestion;
import com.esprit.demopfe.leave.LeaveService;
import com.esprit.demopfe.user.UserService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class CraPrefillService {
    private static final int MIN_DAYS = 5;
    private static final BigDecimal HALF_DAY = new BigDecimal("0.50");

    private final CraRepository cras;
    private final CraEntryRepository entries;
    private final UserService users;
    private final CompanyHolidayService holidays;
    private final LeaveService leaves;

    public CraPrefillService(CraRepository cras, CraEntryRepository entries, UserService users,
                             CompanyHolidayService holidays, LeaveService leaves) {
        this.cras = cras;
        this.entries = entries;
        this.users = users;
        this.holidays = holidays;
        this.leaves = leaves;
    }

    public CraPrefillResponse suggest(long actorId, int year, int month) {
        YearMonth target = CraService.period(year, month);
        // This lookup also checks that the owner is an active collaborator or manager.
        Set<Long> projects = users.listMyActiveProjects(actorId).stream()
                .map(CatalogResponse::id).collect(Collectors.toSet());

        Set<LocalDate> excluded = new HashSet<>();
        cras.findByUserIdAndYearAndMonth(actorId, year, month).ifPresent(cra -> {
            CraService.requireEditable(cra);
            for (CraEntry entry : entries.findAllByCraIdOrderByDateAscIdAsc(cra.getId())) {
                excluded.add(entry.getDate());
            }
        });

        LocalDate today = LocalDate.now();
        if (target.atDay(1).isAfter(today)) {
            return new CraPrefillResponse(year, month, List.of(), "Ce mois est entièrement futur.");
        }
        Map<LocalDate, List<Line>> history = history(actorId, target, projects);
        if (history.size() < MIN_DAYS) {
            return new CraPrefillResponse(year, month, List.of(),
                    "Historique insuffisant : au moins " + MIN_DAYS
                    + " journées complètes de travail éligibles sont nécessaires dans les CRA validés des trois mois précédents.");
        }

        holidays.listByYear(year).forEach(day -> excluded.add(day.holidayDate()));
        Map<LocalDate, Integer> blocked = leaves.blockedHalfDaysForCra(actorId, year);
        List<Suggestion> suggestions = new ArrayList<>();
        for (int day = 1; day <= target.lengthOfMonth(); day++) {
            LocalDate date = target.atDay(day);
            if (date.isAfter(today)) break;
            int halfDays = blocked.getOrDefault(date, 0);
            if (date.getDayOfWeek().getValue() > 5 || excluded.contains(date) || halfDays >= 2) {
                continue;
            }
            suggestions.addAll(suggestDay(date, history, halfDays == 1));
        }
        String message = suggestions.isEmpty()
                ? "Aucune journée disponible avec une répartition suffisamment fréquente."
                : "Propositions à vérifier. Aucune déclaration enregistrée.";
        return new CraPrefillResponse(year, month, suggestions, message);
    }

    private record Line(long projectId, long activityId, BigDecimal fraction) {}

    private Map<LocalDate, List<Line>> history(long actorId, YearMonth target, Set<Long> projects) {
        Map<LocalDate, List<Line>> days = new HashMap<>();
        // The query orders each day by project and activity, independent of input order.
        for (CraEntry entry : entries.findHistoryEntries(actorId, CraStatus.VALIDE,
                target.minusMonths(3).atDay(1), target.atDay(1))) {
            var activity = entry.getActivity();
            if (entry.getDate().getDayOfWeek().getValue() <= 5 && projects.contains(entry.getProjectId())
                    && activity.isActive() && activity.getType() == ActivityType.TRAVAIL) {
                days.computeIfAbsent(entry.getDate(), date -> new ArrayList<>())
                        .add(new Line(entry.getProjectId(), activity.getId(), entry.getFraction()));
            }
        }
        // Never inflate the remaining lines after a project or activity was excluded.
        days.values().removeIf(lines -> lines.stream().map(Line::fraction)
                .reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(BigDecimal.ONE) != 0);
        return days;
    }

    private List<Suggestion> suggestDay(LocalDate date, Map<LocalDate, List<Line>> history, boolean halfDay) {
        Map<List<Line>, Integer> scores = new HashMap<>();
        int total = 0;
        for (var day : history.entrySet()) {
            LocalDate past = day.getKey();
            int monthsAgo = (int) ChronoUnit.MONTHS.between(YearMonth.from(past), YearMonth.from(date));
            int weight = 4 - monthsAgo; // M-1, M-2, M-3 contribute 3, 2, 1.
            if (past.getDayOfWeek() == date.getDayOfWeek()) weight *= 2;
            scores.merge(day.getValue(), weight, Integer::sum);
            total += weight;
        }

        // Require a unique winner with at least half of the weighted observations.
        int best = scores.values().stream().max(Integer::compareTo).orElseThrow();
        if (2 * best < total) return List.of();
        var winners = scores.entrySet().stream().filter(e -> e.getValue() == best).toList();
        if (winners.size() != 1) return List.of();
        List<Line> pattern = winners.get(0).getKey();
        if (halfDay && pattern.size() > 1) return List.of();

        int confidence = (int) Math.round(100.0 * best / total);
        String reason = "Répartition dominante sur " + history.size()
                + " journées validées, avec priorité aux mois récents et au même jour de semaine."
                + (halfDay ? " Durée réduite pour un congé approuvé." : "");
        return pattern.stream().map(line -> new Suggestion(date, line.projectId(), line.activityId(),
                halfDay ? HALF_DAY : line.fraction(), confidence, reason)).toList();
    }
}
