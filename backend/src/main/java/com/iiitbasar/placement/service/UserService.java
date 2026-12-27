package com.iiitbasar.placement.service;

import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.dto.AuthResponse;
import com.iiitbasar.placement.dto.UserResponse;
import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.repository.UserRepository;
import com.iiitbasar.placement.dto.LoginRequest;
import com.iiitbasar.placement.security.JwtService;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RateLimiter rateLimiter;
    private final int maxFailuresPerEmail;
    private final int maxFailuresPerIp;

    /** The hash of a password that nobody knows, to compare with when there is no real one. */
    private final String unusableHash;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RateLimiter rateLimiter,
                       @Value("${app.login.max-failures-per-email}") int maxFailuresPerEmail,
                       @Value("${app.login.max-failures-per-ip}") int maxFailuresPerIp) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.rateLimiter = rateLimiter;
        this.maxFailuresPerEmail = maxFailuresPerEmail;
        this.maxFailuresPerIp = maxFailuresPerIp;
        this.unusableHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Shared by registration and company creation. The caller, never the client, picks the role. */
    public User createAccount(
            String name,
            String rawEmail,
            String password,
            Role role) {

        String email = normalizeEmail(rawEmail);

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Email already registered"
            );
        }

        String passwordHash = hashPassword(password);

        User user = new User();

        user.setName(name);
        user.setEmail(email);
        user.setPassword(passwordHash);
        user.setRole(role);

        return userRepository.save(user);
    }

    /**
     * For an imported student. The text is not a BCrypt hash, so no password matches it, and nobody
     * ever knew one. The student chooses the first password through "Forgot password", which proves
     * that the email address is theirs. The random part gives every account its own value.
     */
    User createAccountWithoutPassword(String name, String email) {

        User user = new User();

        user.setName(name);
        user.setEmail(normalizeEmail(email));
        user.setPassword("!" + UUID.randomUUID());
        user.setRole(Role.STUDENT);

        return userRepository.save(user);
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Used for new accounts and password resets, so both follow the same rule. */
    String hashPassword(String password) {

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Password must not exceed 72 bytes"
            );
        }

        return passwordEncoder.encode(password);
    }

    private UserResponse toUserResponse(User user) {

        return new UserResponse(
            user.getId(),
            user.getName(),
            user.getEmail(),
            user.getRole(),
            user.getCreatedAt()
        );
    }

    /**
     * Wrong passwords are limited in two ways: for one account from one network address, and for one network
     * address over all accounts. There is no limit for the account alone, because anybody could then
     * lock its owner out by typing wrong passwords.
     */
    public AuthResponse login(LoginRequest request, String ip) {

        String email = normalizeEmail(request.email());
        String accountKey = "login:" + ip + ":" + email;
        String ipKey = "login-ip:" + ip;

        rateLimiter.require(ipKey, maxFailuresPerIp);
        rateLimiter.require(accountKey, maxFailuresPerEmail);

        User user = userRepository.findByEmail(email).orElse(null);

        // BCrypt runs for an unknown address too, and for an imported account that has no password yet.
        // Otherwise a faster answer would show which addresses have an account.
        boolean usable = user != null && user.getPassword().startsWith("$2");
        boolean tooLong = request.password().getBytes(StandardCharsets.UTF_8).length > 72;
        boolean matches = passwordEncoder.matches(
            tooLong ? "" : request.password(),
            usable ? user.getPassword() : unusableHash
        );

        if (!usable || tooLong || !matches) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        rateLimiter.undo(accountKey);
        rateLimiter.undo(ipKey);

        // Uses the user checked above, so a reset that finishes meanwhile also ends this new session.
        return new AuthResponse(jwtService.generateToken(user), "Bearer", toUserResponse(user));
    }
}
