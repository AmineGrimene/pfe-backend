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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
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
    public List<CraHistoryResponse> listOwnHistory(long actorId) {
        requireEligibleOwner(findActiveActor(actorId));
        return cras.findHistoryForOwner(actorId);
    }

    @Transactional(readOnly = true)
    public CraResponse get(long actorId, int year, int month) {
        return response(findOwnCra(actorId, year, month));
    }

    @Transactional(readOnly = true)
    public CraPdfData getPdfData(long actorId, int year, int month) {
        return pdfData(findOwnCra(actorId, year, month));
    }

    private Cra findOwnCra(long actorId, int year, int month) {
        YearMonth period = period(year, month);
        requireEligibleOwner(findActiveActor(actorId));
        return findCra(actorId, period);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CraEntryResponse add(long actorId, int year, int month, CraEntryRequest request) {
        YearMonth period = period(year, month);
        validateRequest(period, request);
        return createEntries(actorId, period, List.of(request)).get(0);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<CraEntryResponse> addBatch(long actorId, int year, int month, CraBatchEntryRequest batch) {
        YearMonth period = period(year, month);
        HashSet<LocalDate> dates = new HashSet<>();
        List<CraEntryRequest> requests = new ArrayList<>();
        for (LocalDate date : batch.dates()) {
            if (!dates.add(date)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date répétée : " + date);
            }
            CraEntryRequest request = new CraEntryRequest(date, batch.projectId(), batch.activityId(),
                    batch.fraction(), batch.comment());
            validateRequest(period, request);
            requests.add(request);
        }
        return createEntries(actorId, period, requests);
    }

    // All requests share the same project and activity and have distinct dates.
    private List<CraEntryResponse> createEntries(long actorId, YearMonth period, List<CraEntryRequest> requests) {
        User owner = requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = cras.findByUserIdAndYearAndMonth(actorId, period.getYear(), period.getMonthValue())
                .orElseGet(() -> cras.save(new Cra(owner, period)));
        requireEditable(cra);
        CraEntryRequest first = requests.get(0);
        EntryContext context = resolveContext(owner, null, null, first.projectId(), first.activityId());
        List<CraEntry> created = new ArrayList<>();
        for (CraEntryRequest request : requests) {
            CraEntry entry = new CraEntry(cra);
            updateEntry(cra, entry, request, context);
            created.add(entry);
        }
        return entries.saveAll(created).stream().map(CraEntry::toResponse).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CraEntryResponse update(long actorId, int year, int month, long entryId, CraEntryRequest request) {
        YearMonth period = period(year, month);
        validateRequest(period, request);
        User owner = requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = findCra(actorId, period);
        CraEntry entry = findEntry(cra, entryId);
        requireEditable(cra);
        EntryContext context = resolveContext(owner, entry.getProject(), entry.getActivity(),
                request.projectId(), request.activityId());
        updateEntry(cra, entry, request, context);
        return entry.toResponse();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<CraEntryResponse> updateBatch(long actorId, int year, int month, CraBatchUpdateRequest batch) {
        YearMonth period = period(year, month);
        var ids = new HashSet<>(batch.entryIds());
        if (ids.size() != batch.entryIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identifiant de déclaration répété.");
        }

        User owner = requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = findCra(actorId, period);
        requireEditable(cra);

        var selected = new HashMap<Long, CraEntry>();
        var unchangedByDate = new HashMap<LocalDate, List<CraEntry>>();
        for (CraEntry entry : entries.findAllByCraIdOrderByDateAscIdAsc(cra.getId())) {
            if (ids.contains(entry.getId())) {
                selected.put(entry.getId(), entry);
            } else {
                unchangedByDate.computeIfAbsent(entry.getDate(), date -> new ArrayList<>()).add(entry);
            }
        }
        if (selected.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Déclaration introuvable.");
        }

        var dates = new HashSet<LocalDate>();
        for (CraEntry entry : selected.values()) {
            LocalDate date = entry.getDate();
            CraEntryRequest request = batch.forDate(date);
            validateRequest(period, request);
            // All selected lines receive the same project/activity pair.
            if (!dates.add(date)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Déclarations en double le " + date + ".");
            }
            validateDay(request, unchangedByDate.getOrDefault(date, List.of()));
        }

        EntryContext context = resolveContext(owner, null, null, batch.projectId(), batch.activityId());
        var result = new ArrayList<CraEntryResponse>();
        for (long id : batch.entryIds()) {
            CraEntry entry = selected.get(id);
            entry.update(batch.forDate(entry.getDate()), context.project(), context.activity());
            result.add(entry.toResponse());
        }
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(long actorId, int year, int month, long entryId) {
        YearMonth period = period(year, month);
        requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = findCra(actorId, period);
        CraEntry entry = findEntry(cra, entryId);
        requireEditable(cra);
        entries.delete(entry);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CraResponse submit(long actorId, int year, int month) {
        YearMonth period = period(year, month);
        User owner = requireEligibleOwner(userService.lockWritesAndFindActor(actorId));
        Cra cra = findCra(actorId, period);
        requireEditable(cra);
        if (LocalDate.now().isBefore(period.atEndOfMonth())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La soumission est possible à partir du dernier jour du mois.");
        }
        if (!entries.existsByCraId(cra.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le CRA doit contenir une déclaration.");
        }
        User manager = owner.getManager();
        if (manager == null || !manager.isActive() || manager.getRole() != Role.MANAGER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un manager direct actif est requis.");
        }
        cra.submit();
        return response(cra);
    }

    @Transactional(readOnly = true)
    public ManagerCraDashboardResponse getDashboard(long actorId, int year, int month) {
        requireActiveManager(actorId);
        period(year, month);
        var rows = cras.findDashboardRows(actorId, year, month);
        var counts = new EnumMap<CraStatus, Integer>(CraStatus.class);
        for (CraStatus status : CraStatus.values()) {
            counts.put(status, 0);
        }
        var requiresAction = new ArrayList<ManagerCraDashboardResponse.CollaboratorAction>();
        int withoutCraCount = 0;
        for (CraRepository.DashboardRow row : rows) {
            CraStatus status = row.getStatus();
            if (status == null) {
                withoutCraCount++;
            } else {
                counts.merge(status, 1, Integer::sum);
            }
            if (status == null || status == CraStatus.BROUILLON || status == CraStatus.REJETE) {
                requiresAction.add(new ManagerCraDashboardResponse.CollaboratorAction(
                        row.getUserId(), row.getFirstName(), row.getLastName(),
                        status == null ? "NON_COMMENCE" : status.name()));
            }
        }
        return new ManagerCraDashboardResponse(year, month, rows.size(), counts, withoutCraCount, requiresAction);
    }

    @Transactional(readOnly = true)
    public List<SubmittedCraResponse> listSubmittedForManager(long actorId) {
        requireActiveManager(actorId);
        return cras.findByManagerAndStatus(actorId, CraStatus.SOUMIS);
    }

    private void requireActiveManager(long actorId) {
        if (findActiveActor(actorId).getRole() != Role.MANAGER) {
            throw new AccessDeniedException("Un manager actif est requis.");
        }
    }

    @Transactional(readOnly = true)
    public CraResponse getForManager(long actorId, long ownerId, int year, int month) {
        return response(findCraReadableByManager(actorId, ownerId, year, month));
    }

    @Transactional(readOnly = true)
    public CraPdfData getPdfDataForManager(long actorId, long ownerId, int year, int month) {
        return pdfData(findCraReadableByManager(actorId, ownerId, year, month));
    }

    private Cra findCraReadableByManager(long actorId, long ownerId, int year, int month) {
        requireManagerOfOtherUser(findActiveActor(actorId), ownerId);
        Cra cra = findCra(ownerId, period(year, month));
        boolean directManager = isDirectManager(cra, actorId);
        if (!directManager && cra.getStatus() == CraStatus.BROUILLON) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "CRA introuvable.");
        }
        if (!directManager && !Objects.equals(cra.getValidatedById(), actorId)) {
            throw new AccessDeniedException("Ce CRA est réservé au manager direct ou à son validateur.");
        }
        return cra;
    }

    @Transactional(readOnly = true)
    public List<CraHistoryResponse> listHistoryForManager(long actorId, long ownerId) {
        requireManagerOfOtherUser(findActiveActor(actorId), ownerId);
        User owner = users.findById(ownerId).orElseThrow(() ->
                new AccessDeniedException("Ce collaborateur est réservé à son manager direct."));
        User manager = owner.getManager();
        if (manager == null || manager.getId() != actorId) {
            throw new AccessDeniedException("Ce collaborateur est réservé à son manager direct.");
        }
        return cras.findHistoryForDirectManager(ownerId, actorId);
    }

    @Transactional(readOnly = true)
    public CraResponse getForAdmin(long actorId, long ownerId, int year, int month) {
        if (findActiveActor(actorId).getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Un administrateur est requis.");
        }
        return response(findVisibleCra(ownerId, period(year, month)));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CraResponse validate(long actorId, long ownerId, int year, int month) {
        User manager = userService.lockWritesAndFindActor(actorId);
        Cra cra = findForDecision(manager, ownerId, period(year, month));
        cra.validate(manager);
        return response(cra);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CraResponse reject(long actorId, long ownerId, int year, int month, CraRejectRequest request) {
        User manager = userService.lockWritesAndFindActor(actorId);
        Cra cra = findForDecision(manager, ownerId, period(year, month));
        cra.reject(request.reason().strip());
        return response(cra);
    }

    private Cra findForDecision(User manager, long ownerId, YearMonth period) {
        requireManagerOfOtherUser(manager, ownerId);
        Cra cra = findVisibleCra(ownerId, period);
        if (!isDirectManager(cra, manager.getId())) {
            throw new AccessDeniedException("Seul le manager direct peut décider.");
        }
        if (cra.getStatus() != CraStatus.SOUMIS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un CRA soumis peut être traité.");
        }
        return cra;
    }

    private Cra findVisibleCra(long ownerId, YearMonth period) {
        Cra cra = findCra(ownerId, period);
        if (cra.getStatus() == CraStatus.BROUILLON) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "CRA introuvable.");
        }
        return cra;
    }

    private static void requireManagerOfOtherUser(User actor, long ownerId) {
        if (actor.getRole() != Role.MANAGER || actor.getId() == ownerId) {
            throw new AccessDeniedException("Un manager ne peut superviser que le CRA d’un autre utilisateur.");
        }
    }

    private static boolean isDirectManager(Cra cra, long actorId) {
        User manager = cra.getUser().getManager();
        return manager != null && manager.getId() == actorId;
    }

    private User findActiveActor(long actorId) {
        return users.findById(actorId).filter(User::isActive).orElseThrow(() ->
                new AccessDeniedException("Un compte actif est requis."));
    }

    private CraPdfData pdfData(Cra cra) {
        return cra.toPdfData(entries.findPdfLines(cra.getId()));
    }

    private CraResponse response(Cra cra) {
        List<CraEntryResponse> lines = entries.findAllByCraIdOrderByDateAscIdAsc(cra.getId())
                .stream().map(CraEntry::toResponse).toList();
        return cra.toResponse(lines);
    }

    private record EntryContext(Project project, Activity activity) {}

    private EntryContext resolveContext(User owner, Project project, Activity activity, Long projectId, long activityId) {
        // The users lock is already held. Lock any new project before any new activity.
        boolean projectChanged = !Objects.equals(project == null ? null : project.getId(), projectId);
        if (projectChanged) {
            project = projectId == null ? null : projects.findProjectById(projectId).orElse(null);
        }
        if (activity == null || activity.getId() != activityId) {
            activity = activities.findActivityById(activityId).orElseThrow(() ->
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

        return new EntryContext(project, activity);
    }

    private void updateEntry(Cra cra, CraEntry entry, CraEntryRequest request, EntryContext context) {
        validateDay(request, entries.findAllByCraIdAndDateAndIdNot(cra.getId(), request.date(), entry.getId()));
        entry.update(request, context.project(), context.activity());
    }

    private static void validateDay(CraEntryRequest request, List<CraEntry> others) {
        BigDecimal total = request.fraction();
        for (CraEntry other : others) {
            if (other.getActivity().getId() == request.activityId()
                    && Objects.equals(other.getProjectId(), request.projectId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cette déclaration existe déjà le " + request.date() + ".");
            }
            total = total.add(other.getFraction());
        }
        if (total.compareTo(BigDecimal.ONE) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le total dépasse une journée le " + request.date() + ".");
        }
    }

    private static YearMonth period(int year, int month) {
        if (year < 1 || year > 9999 || month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Période invalide.");
        }
        return YearMonth.of(year, month);
    }

    private static void validateRequest(YearMonth period, CraEntryRequest request) {
        if (!YearMonth.from(request.date()).equals(period) || request.date().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date hors période ou future : " + request.date());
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

    private static void requireEditable(Cra cra) {
        if (cra.getStatus() != CraStatus.BROUILLON && cra.getStatus() != CraStatus.REJETE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un CRA brouillon ou rejeté est modifiable.");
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
