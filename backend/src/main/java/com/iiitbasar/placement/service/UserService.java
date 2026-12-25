package com.iiitbasar.placement.service;

import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.dto.AuthResponse;
import com.iiitbasar.placement.dto.UserResponse;
import com.iiitbasar.placement.dto.RegisterRequest;
import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.repository.UserRepository;
import com.iiitbasar.placement.dto.LoginRequest;
import com.iiitbasar.placement.security.JwtService;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.List;
import java.util.ArrayList;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public List<UserResponse> getAllUsers() {

        List<User> users = userRepository.findAll();
        List<UserResponse> responses = new ArrayList<>();

        for (User user : users) {
            responses.add(toUserResponse(user));
        }

        return responses;
    }

    /** Public registration: the role is always STUDENT. */
    public UserResponse register(RegisterRequest request) {

        return toUserResponse(createAccount(
            request.name(),
            request.email(),
            request.password(),
            Role.STUDENT
        ));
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

    public AuthResponse login(LoginRequest request) {

    String email = normalizeEmail(request.email());

    User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            ));

    if (request.password()
               .getBytes(StandardCharsets.UTF_8).length > 72
            || !passwordEncoder.matches(
                    request.password(),
                    user.getPassword())) {

        throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid email or password"
        );
    }

    // Uses the user checked above, so a reset that finishes meanwhile also ends this new session.
    return new AuthResponse(
            jwtService.generateToken(user),
            "Bearer",
            toUserResponse(user)
    );
}
}