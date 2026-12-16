package com.esprit.demopfe.auth;

import com.esprit.demopfe.security.SecurityConfig;
import com.esprit.demopfe.user.User;
import com.esprit.demopfe.user.UserService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager authentication;
    private final AuthService accounts;
    private final UserService users;
    private final JwtEncoder encoder;
    private final String issuer;
    private final long ttl;

    public AuthController(AuthenticationManager authentication, AuthService accounts, UserService users,
                          JwtEncoder encoder,
                          @Value("${app.jwt.issuer}") String issuer,
                          @Value("${app.jwt.ttl-seconds}") long ttl) {
        if (ttl < 60 || ttl > 3600) throw new IllegalArgumentException("JWT TTL must be 60..3600 seconds");
        this.authentication = authentication;
        this.accounts = accounts;
        this.users = users;
        this.encoder = encoder;
        this.issuer = issuer;
        this.ttl = ttl;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        authentication.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                request.email(), request.password()));

        User user = accounts.loadEligibleAccountByEmail(request.email());
        String token = issueToken(user);
        return new LoginResponse(token, "Bearer", ttl, LoginResponse.UserResponse.from(user));
    }

    @GetMapping("/me")
    public LoginResponse.UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return LoginResponse.UserResponse.from(accounts.loadEligibleAccountById(jwt.getSubject()));
    }

    @PutMapping("/me")
    public LoginResponse.UserResponse updateMe(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody UpdateMyProfileRequest request) {
        User user = users.updateMyProfile(Long.parseLong(jwt.getSubject()), request.firstName(), request.lastName());
        return LoginResponse.UserResponse.from(user);
    }

    // Existing JWTs remain valid until expiry (currently 15 minutes). The client should sign out on success.
    @PutMapping("/me/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody ChangePasswordRequest request,
                                               BindingResult validation) {
        // Keep rejected password values out of validation exception logs and responses.
        if (validation.hasErrors()) {
            return ResponseEntity.badRequest().build();
        }
        users.changeMyPassword(Long.parseLong(jwt.getSubject()), request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    private String issueToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(Long.toString(user.getId()))
                .audience(List.of(SecurityConfig.JWT_AUDIENCE))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ttl))
                .id(UUID.randomUUID().toString())
                .claim("role", user.getRole().name())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    // Local to /api/auth: invalid credentials must remain 401, never a generic 500.
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> authenticationFailed() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Identifiants invalides."));
    }
}
