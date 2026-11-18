package com.esprit.demopfe.auth;

import com.esprit.demopfe.user.User;
import com.esprit.demopfe.user.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthService implements UserDetailsService {
    private final UserRepository users;

    public AuthService(UserRepository users) {
        this.users = users;
    }

    public User loadEligibleAccountByEmail(String email) {
        var matches = users.findAllByEmailIgnoreCase(email.strip());
        if (matches.size() != 1) {
            throw new BadCredentialsException("Invalid credentials");
        }
        return requireEligibleAccount(matches.get(0));
    }

    public User loadEligibleAccountById(String subject) {
        long accountId;
        try {
            accountId = Long.parseLong(subject);
        } catch (NumberFormatException ex) {
            throw new BadCredentialsException("Invalid account");
        }
        User user = users.findById(accountId)
                .orElseThrow(() -> new BadCredentialsException("Invalid account"));
        return requireEligibleAccount(user);
    }

    private User requireEligibleAccount(User user) {
        String passwordHash = user.getPassword();
        if (!user.isActive() || user.getRole() == null || passwordHash == null || passwordHash.isBlank()) {
            throw new BadCredentialsException("Invalid account");
        }
        return user;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        try {
            User user = loadEligibleAccountByEmail(email);
            return org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                    .password(user.getPassword()).roles(user.getRole().name()).build();
        } catch (BadCredentialsException ex) {
            throw new UsernameNotFoundException("Invalid credentials");
        }
    }
}
