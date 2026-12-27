package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.RegisterRequest;
import com.iiitbasar.placement.dto.LoginRequest;
import com.iiitbasar.placement.dto.ConfirmRegistrationRequest;
import com.iiitbasar.placement.dto.AuthResponse;
import com.iiitbasar.placement.dto.ForgotPasswordRequest;
import com.iiitbasar.placement.dto.MessageResponse;
import com.iiitbasar.placement.dto.ResetPasswordRequest;

import com.iiitbasar.placement.service.UserService;
import com.iiitbasar.placement.service.PasswordResetService;
import com.iiitbasar.placement.service.RegistrationService;
import com.iiitbasar.placement.security.ClientAddress;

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
    private final RegistrationService registrationService;
    private final PasswordResetService passwordResetService;
    private final ClientAddress clientAddress;

    public AuthController(
            UserService userService,
            RegistrationService registrationService,
            PasswordResetService passwordResetService,
            ClientAddress clientAddress) {

        this.userService = userService;
        this.registrationService = registrationService;
        this.passwordResetService = passwordResetService;
        this.clientAddress = clientAddress;
    }

    /** The answer is the same whether or not the address already has an account. */
    @PostMapping("/register")
    public MessageResponse register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest http) {

        registrationService.request(request.name(), request.email(), clientAddress.of(http));

        return new MessageResponse("We have sent an email to this address. Open its link to finish.");
    }

    /** Creates the account. It is always a STUDENT account. */
    @PostMapping("/register/confirm")
    public ResponseEntity<MessageResponse> confirmRegistration(
            @Valid @RequestBody ConfirmRegistrationRequest request,
            HttpServletRequest http) {

        registrationService.confirm(request.token(), request.password(), clientAddress.of(http));

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(new MessageResponse("Your account is ready."));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest http) {

        return ResponseEntity.ok(userService.login(request, clientAddress.of(http)));
    }

    /** The answer is the same whether or not the account exists. */
    @PostMapping("/forgot-password")
    public MessageResponse forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest http) {

        passwordResetService.requestReset(request.email(), clientAddress.of(http));

        return new MessageResponse(
                "If an account exists for this email, a reset link is on its way."
        );
    }

    @PostMapping("/reset-password")
    public MessageResponse resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest http) {

        passwordResetService.resetPassword(
                request.token(), request.password(), clientAddress.of(http)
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