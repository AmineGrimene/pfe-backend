package com.esprit.demopfe.cra;

import com.esprit.demopfe.catalog.Activity;
import com.esprit.demopfe.catalog.ActivityRepository;
import com.esprit.demopfe.catalog.ActivityType;
import com.esprit.demopfe.catalog.Project;
import com.esprit.demopfe.catalog.ProjectRepository;
import com.esprit.demopfe.user.Role;
import com.esprit.demopfe.user.User;
import com.esprit.demopfe.user.UserRepository;
import com.esprit.demopfe.user.UserService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CraService {
    private static final BigDecimal QUARTER_DAY = new BigDecimal("0.25");

    private final CraRepository cras;
    private final CraEntryRepository entries;
    private final UserRepository users;
    private final UserService userService;
    private final ProjectRepository projects;
    private final ActivityRepository activities;

    public CraService(CraRepository cras, CraEntryRepository entries, UserRepository users,
                      UserService userService, ProjectRepository projects, ActivityRepository activities) {
        this.cras = cras;
        this.entries = entries;
        this.users = users;
        this.userService = userService;
        this.projects = projects;
        this.activities = activities;
    }

    @Transactional(readOnly = true)
    public CraResponse get(long actorId, int year, int month) {
        YearMonth period = period(year, month);
        requireEligibleOwner(users.findById(actorId).orElseThrow(() ->
                new AccessDeniedException("Un compte actif est requis.")));
        Cra cra = findCra(actorId, period);
        List<CraEntryResponse> lines = entries.findAllByCraIdOrderByDateAscIdAsc(cra.getId())
                .stream().map(CraEntry::toResponse).toList();
        return cra.toResponse(lines);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CraEntryResponse add(long actorId, int year, int month, CraEntryRequest request) {
        YearMonth period = period(year, month);
        validateRequest(period, request);
        User owner = requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = cras.findByUserIdAndYearAndMonth(actorId, year, month)
                .orElseGet(() -> cras.save(new Cra(owner, period)));
        requireDraft(cra);
        CraEntry entry = new CraEntry(cra);
        updateEntry(owner, cra, entry, request);
        return entries.save(entry).toResponse();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CraEntryResponse update(long actorId, int year, int month, long entryId, CraEntryRequest request) {
        YearMonth period = period(year, month);
        validateRequest(period, request);
        User owner = requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = findCra(actorId, period);
        CraEntry entry = findEntry(cra, entryId);
        requireDraft(cra);
        updateEntry(owner, cra, entry, request);
        return entry.toResponse();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(long actorId, int year, int month, long entryId) {
        YearMonth period = period(year, month);
        requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = findCra(actorId, period);
        CraEntry entry = findEntry(cra, entryId);
        requireDraft(cra);
        entries.delete(entry);
    }

    private void updateEntry(User owner, Cra cra, CraEntry entry, CraEntryRequest request) {
        // The users lock is already held. Lock any new project before any new activity.
        Long projectId = request.projectId();
        boolean projectChanged = !Objects.equals(entry.getProjectId(), projectId);
        Project project = entry.getProject();
        if (projectChanged) {
            project = projectId == null ? null : projects.findProjectById(projectId).orElse(null);
        }
        Activity activity = entry.getActivity();
        if (activity == null || activity.getId() != request.activityId()) {
            activity = activities.findActivityById(request.activityId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Activité introuvable."));
            if (!activity.isActive()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "L’activité doit être active.");
            }
        }

        boolean work = activity.getType() == ActivityType.TRAVAIL;
        if (work != (projectId != null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    work ? "Un projet est obligatoire pour le travail." : "Une absence ne peut pas avoir de projet.");
        }
        if (work && projectChanged) {
            if (project == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Projet introuvable.");
            }
            if (!project.isActive() || !owner.hasAssignedProject(projectId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Le projet doit être actif et affecté.");
            }
        }

        BigDecimal total = request.fraction();
        for (CraEntry other : entries.findAllByCraIdAndDateAndIdNot(cra.getId(), request.date(), entry.getId())) {
            if (other.getActivity().getId() == request.activityId()
                    && Objects.equals(other.getProjectId(), projectId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette déclaration existe déjà.");
            }
            total = total.add(other.getFraction());
        }
        if (total.compareTo(BigDecimal.ONE) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le total quotidien dépasse une journée.");
        }
        entry.update(request, project, activity);
    }

    private static YearMonth period(int year, int month) {
        if (year < 1 || year > 9999 || month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Période invalide.");
        }
        return YearMonth.of(year, month);
    }

    private static void validateRequest(YearMonth period, CraEntryRequest request) {
        if (!YearMonth.from(request.date()).equals(period) || request.date().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date hors période ou future.");
        }
        BigDecimal fraction = request.fraction();
        if (fraction.compareTo(QUARTER_DAY) < 0 || fraction.compareTo(BigDecimal.ONE) > 0
                || fraction.remainder(QUARTER_DAY).signum() != 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fraction de journée invalide.");
        }
    }

    private static User requireEligibleOwner(User owner) {
        if (!owner.isActive() || (owner.getRole() != Role.MANAGER && owner.getRole() != Role.COLLABORATEUR)) {
            throw new AccessDeniedException("CRA réservé aux managers et collaborateurs actifs.");
        }
        return owner;
    }

    private static void requireDraft(Cra cra) {
        if (cra.getStatus() != CraStatus.BROUILLON) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un CRA brouillon est modifiable.");
        }
    }

    private Cra findCra(long userId, YearMonth period) {
        return cras.findByUserIdAndYearAndMonth(userId, period.getYear(), period.getMonthValue()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "CRA introuvable."));
    }

    private CraEntry findEntry(Cra cra, long entryId) {
        return entries.findByCraIdAndId(cra.getId(), entryId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Déclaration introuvable."));
    }
}
