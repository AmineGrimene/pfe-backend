package com.esprit.demopfe.user;

import com.esprit.demopfe.catalog.CatalogResponse;
import com.esprit.demopfe.catalog.Project;
import com.esprit.demopfe.catalog.ProjectRepository;
import jakarta.persistence.EntityManager;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final EntityManager entityManager;
    private final ProjectRepository projects;

    public UserService(UserRepository users, PasswordEncoder passwords, EntityManager entityManager,
                       ProjectRepository projects) {
        this.users = users;
        this.passwords = passwords;
        this.entityManager = entityManager;
        this.projects = projects;
    }

    public List<UserResponse> list() {
        return users.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(UserResponse::from)
                .toList();
    }

    public List<HierarchyNodeResponse> hierarchy(long actorId) {
        return visibleNodes(actorId, users.findHierarchyNodes());
    }

    record PhotoChange(User account, String previous) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PhotoChange replaceMyPhoto(long actorId, String filename) {
        User actor = lockWritesAndFindActor(actorId);
        String previous = actor.photoFilename();
        actor.setPhotoFilename(filename);
        return new PhotoChange(actor, previous);
    }

    public String visiblePhoto(long actorId, long targetId) {
        List<User> context = users.findPhotoContext(actorId, targetId);
        List<HierarchyNodeResponse> nodes = context.stream().map(u -> new HierarchyNodeResponse(
                u.getId(), u.getFirstName(), u.getLastName(), u.getRole(),
                u.getManager() == null ? null : u.getManager().getId(),
                u.isActive(), u.getEmail(), u.hasPhoto())).toList();
        if (visibleNodes(actorId, nodes).stream().noneMatch(n -> n.id() == targetId && n.hasPhoto())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return context.stream().filter(u -> u.getId() == targetId).findFirst().orElseThrow().photoFilename();
    }

    private static List<HierarchyNodeResponse> visibleNodes(long actorId, List<HierarchyNodeResponse> nodes) {
        HierarchyNodeResponse actor = nodes.stream()
                .filter(node -> node.id() == actorId && node.active() && node.role() != null)
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Un compte actif est requis."));

        return switch (actor.role()) {
            case ADMIN -> nodes;
            case MANAGER -> managerHierarchy(actor, nodes);
            case COLLABORATEUR -> {
                for (HierarchyNodeResponse node : nodes) {
                    if (actor.managerId() != null && node.id() == actor.managerId()
                            && node.active() && node.role() == Role.MANAGER) {
                        List<HierarchyNodeResponse> team = new ArrayList<>();
                        team.add(node.withoutManager());
                        team.add(actor);
                        for (HierarchyNodeResponse member : nodes) {
                            if (member.active() && member.id() != actor.id() && member.id() != node.id()
                                    && actor.managerId().equals(member.managerId())) {
                                team.add(member);
                            }
                        }
                        yield team;
                    }
                }
                yield List.of(actor.withoutManager());
            }
        };
    }

    private static List<HierarchyNodeResponse> managerHierarchy(HierarchyNodeResponse actor,
                                                                List<HierarchyNodeResponse> nodes) {
        Map<Long, List<HierarchyNodeResponse>> reports = new HashMap<>();
        for (HierarchyNodeResponse node : nodes) {
            if (node.managerId() != null) {
                reports.computeIfAbsent(node.managerId(), key -> new ArrayList<>()).add(node);
            }
        }

        List<HierarchyNodeResponse> visible = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        ArrayDeque<HierarchyNodeResponse> queue = new ArrayDeque<>();
        queue.add(actor.withoutManager());
        while (!queue.isEmpty()) {
            HierarchyNodeResponse current = queue.remove();
            if (!visited.add(current.id())) {
                continue;
            }
            if (current.active()) {
                visible.add(current);
            }
            if (current.role() == Role.MANAGER) {
                for (HierarchyNodeResponse child : reports.getOrDefault(current.id(), List.of())) {
                    // An inactive intermediate manager must not appear in the response.
                    queue.add(current.active() ? child : child.withoutManager());
                }
            }
        }
        return visible;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public User updateMyProfile(long actorId, String firstName, String lastName) {
        User actor = lockWritesAndFindActor(actorId);
        actor.setFirstName(firstName);
        actor.setLastName(lastName);
        return actor;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeMyPassword(long actorId, String currentPassword, String newPassword) {
        // Run BCrypt before locking the users table. Reload the account under the lock before writing.
        User snapshot = findUser(actorId);
        String previousHash = snapshot.getPassword();
        entityManager.detach(snapshot);
        if (!passwords.matches(currentPassword, previousHash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mot de passe actuel incorrect.");
        }
        if (currentPassword.equals(newPassword)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisissez un autre mot de passe.");
        }
        String newHash = passwords.encode(newPassword);
        User actor = lockWritesAndFindActor(actorId);
        if (!previousHash.equals(actor.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mot de passe actuel incorrect.");
        }
        actor.setPassword(newHash);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserResponse create(CreateUserRequest request, long actorId) {
        // BCrypt is deliberately computed before taking the database lock.
        String passwordHash = passwords.encode(request.password());
        lockWritesAndRequireAdmin(actorId);
        requireUniqueEmail(request.email(), 0);
        User user = new User();
        user.setFirstName(request.firstName().strip());
        user.setLastName(request.lastName().strip());
        user.setEmail(request.email());
        user.setPassword(passwordHash);
        user.setRole(request.role());
        user.setActive(true);
        return saveUser(user);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserResponse update(long id, UpdateUserRequest request, long actorId) {
        lockWritesAndRequireAdmin(actorId);
        User user = findUser(id);
        if (id == actorId && request.role() != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Vous ne pouvez pas retirer votre propre role ADMIN.");
        }
        if (user.isActive() && user.getRole() == Role.ADMIN && request.role() != Role.ADMIN) {
            requireAnotherActiveAdmin();
        }
        requireUniqueEmail(request.email(), id);
        if (user.getRole() == Role.MANAGER && request.role() != Role.MANAGER) {
            detachDirectReports(id);
        }
        user.setFirstName(request.firstName().strip());
        user.setLastName(request.lastName().strip());
        user.setEmail(request.email());
        user.setRole(request.role());
        return saveUser(user);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserResponse updateStatus(long id, UpdateUserStatusRequest request, long actorId) {
        lockWritesAndRequireAdmin(actorId);
        User user = findUser(id);
        if (id == actorId && !request.active()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Vous ne pouvez pas desactiver votre propre compte.");
        }
        if (user.isActive() && !request.active() && user.getRole() == Role.ADMIN) {
            requireAnotherActiveAdmin();
        }
        if (!request.active() && user.getRole() == Role.MANAGER) {
            detachDirectReports(id);
        }
        user.setActive(request.active());
        return saveUser(user);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserResponse updateManager(long id, Long managerId, long actorId) {
        lockWritesAndRequireAdmin(actorId);
        User user = findUser(id);
        User manager = managerId == null ? null : findUser(managerId);
        if (manager != null) {
            if (!manager.isActive() || manager.getRole() != Role.MANAGER) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Un MANAGER actif est requis.");
            }
            Set<Long> visited = new HashSet<>();
            visited.add(id);
            for (User current = manager; current != null; current = current.getManager()) {
                if (!visited.add(current.getId())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Cycle hiérarchique interdit.");
                }
            }
        }
        user.setManager(manager);
        return UserResponse.from(user);
    }

    public List<ManagerUserResponse> listDirectReports(long actorId) {
        User actor = findUser(actorId);
        if (!actor.isActive() || actor.getRole() != Role.MANAGER) {
            throw new AccessDeniedException("Un manager actif est requis.");
        }
        return users.findAllByManagerId(actorId).stream()
                .map(ManagerUserResponse::from)
                .sorted(Comparator.comparingLong(ManagerUserResponse::id))
                .toList();
    }

    public List<CatalogResponse> listMyActiveProjects(long actorId) {
        User actor = findUser(actorId);
        if (!actor.isActive() || (actor.getRole() != Role.MANAGER && actor.getRole() != Role.COLLABORATEUR)) {
            throw new AccessDeniedException("Un manager ou collaborateur actif est requis.");
        }
        return actor.getProjects().stream()
                .filter(Project::isActive)
                .map(Project::toResponse)
                .sorted(Comparator.comparingLong(CatalogResponse::id))
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<CatalogResponse> listAssignedProjects(long userId, long actorId) {
        return requireManageableUser(userId, actorId).getProjects().stream()
                .map(Project::toResponse)
                .sorted(Comparator.comparingLong(CatalogResponse::id))
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void assignProject(long userId, long projectId, long actorId) {
        User user = requireManageableUser(userId, actorId);
        if (user.hasAssignedProject(projectId)) {
            return;
        }
        // The user lock is already held. The project row lock serializes status changes.
        Project project = projects.findProjectById(projectId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Projet introuvable."));
        if (!user.isActive() || !project.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "L’utilisateur et le projet doivent être actifs.");
        }
        user.getProjects().add(project);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeAssignedProject(long userId, long projectId, long actorId) {
        User user = requireManageableUser(userId, actorId);
        // Check pending CRA declarations here before removing the link when that module exists.
        user.getProjects().removeIf(project -> project.getId() == projectId);
    }

    private User requireManageableUser(long userId, long actorId) {
        User actor = lockWritesAndFindActor(actorId);
        if (actor.getRole() == Role.ADMIN) {
            return findUser(userId);
        }
        if (actor.getRole() != Role.MANAGER || userId == actorId) {
            throw new AccessDeniedException("Affectations non autorisées.");
        }
        User user = findUser(userId);
        User manager = user.getManager();
        if (manager == null || manager.getId() != actorId) {
            throw new AccessDeniedException("Affectations réservées au manager direct.");
        }
        return user;
    }

    private void detachDirectReports(long managerId) {
        users.findAllByManagerId(managerId).forEach(user -> user.setManager(null));
    }

    private void lockWritesAndRequireAdmin(long actorId) {
        User actor = lockWritesAndFindActor(actorId);
        if (actor.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Un ADMIN actif est requis.");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public User lockWritesAndFindActor(long actorId) {
        // Held until commit/rollback, across application instances. Reads remain possible.
        // Acquire BEFORE loading accounts: a waiting request must see committed changes.
        entityManager.createNativeQuery("LOCK TABLE public.users IN SHARE ROW EXCLUSIVE MODE")
                .executeUpdate();
        User actor = findUser(actorId);
        if (!actor.isActive()) {
            throw new AccessDeniedException("Un compte actif est requis.");
        }
        return actor;
    }

    private User findUser(long id) {
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Utilisateur introuvable."));
    }

    private void requireUniqueEmail(String email, long excludedId) {
        if (users.emailExists(email, excludedId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet email est deja utilise.");
        }
    }

    private void requireAnotherActiveAdmin() {
        if (users.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Au moins un ADMIN actif doit etre conserve.");
        }
    }

    private UserResponse saveUser(User user) {
        try {
            // Flush here so an email constraint violation is caught before transaction commit.
            return UserResponse.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uq_users_email_normalized".equals(violation.getConstraintName())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Cet email est deja utilise.", exception);
                }
            }
            // Other SQL errors must not be reported as duplicate emails.
            throw exception;
        }
    }
}
