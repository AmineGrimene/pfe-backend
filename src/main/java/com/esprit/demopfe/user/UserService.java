package com.esprit.demopfe.user;

import jakarta.persistence.EntityManager;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final EntityManager entityManager;

    public UserService(UserRepository users, PasswordEncoder passwords, EntityManager entityManager) {
        this.users = users;
        this.passwords = passwords;
        this.entityManager = entityManager;
    }

    public List<UserResponse> list() {
        return users.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(UserResponse::from)
                .toList();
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
        user.setActive(request.active());
        return saveUser(user);
    }

    private void lockWritesAndRequireAdmin(long actorId) {
        // Held until commit/rollback, across application instances. Reads remain possible.
        // Acquire BEFORE loading accounts: a waiting request must see committed changes.
        entityManager.createNativeQuery("LOCK TABLE public.users IN SHARE ROW EXCLUSIVE MODE")
                .executeUpdate();
        User actor = findUser(actorId);
        if (!actor.isActive() || actor.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Un ADMIN actif est requis.");
        }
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
