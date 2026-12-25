package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.RegisterRequest;
import com.iiitbasar.placement.dto.LoginRequest;
import com.iiitbasar.placement.dto.UserResponse;
import com.iiitbasar.placement.dto.AuthResponse;
import com.iiitbasar.placement.dto.ForgotPasswordRequest;
import com.iiitbasar.placement.dto.MessageResponse;
import com.iiitbasar.placement.dto.ResetPasswordRequest;

import com.iiitbasar.placement.service.UserService;
import com.iiitbasar.placement.service.PasswordResetService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final PasswordResetService passwordResetService;

    public AuthController(
            UserService userService,
            PasswordResetService passwordResetService) {

        this.userService = userService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(
            @Valid @RequestBody RegisterRequest request) {

        UserResponse response = userService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request) {

        return ResponseEntity.ok(userService.login(request));
    }

    /** The answer is the same whether or not the account exists. */
    @PostMapping("/forgot-password")
    public MessageResponse forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest http) {

        passwordResetService.requestReset(request.email(), http.getRemoteAddr());

        return new MessageResponse(
                "If an account exists for this email, a reset link is on its way."
        );
    }

    @PostMapping("/reset-password")
    public MessageResponse resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest http) {

        passwordResetService.resetPassword(
                request.token(), request.password(), http.getRemoteAddr()
        );

        return new MessageResponse("Your password has been changed.");
    }


    @GetMapping("/me")
public ResponseEntity<Map<String, Object>> getCurrentUser(
        @AuthenticationPrincipal Jwt jwt) {

    return ResponseEntity.ok(
        Map.of(
            "userId", jwt.getSubject(),
            "email", jwt.getClaimAsString("email"),
            "role", jwt.getClaimAsString("role")
        )
    );
}
}