package com.iiitbasar.placement.service;

import com.iiitbasar.placement.mail.Mailer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Writes the reset email. */
@Component
public class PasswordResetMailer {

    private final Mailer mailer;
    private final long expiryMinutes;

    public PasswordResetMailer(
            Mailer mailer,
            @Value("${app.password-reset.expiry-minutes}") long expiryMinutes) {

        this.mailer = mailer;
        this.expiryMinutes = expiryMinutes;
    }

    public void send(String to, String token) {
        mailer.sendSecretLink(
            to,
            "Reset your password",
            "We received a request to reset the password of your account. The link works once and expires in "
                + expiryMinutes + " minutes.",
            "Choose a new password",
            "/reset-password?token=" + token,
            "If you did not request this, ignore this email. Your password will not change."
        );
    }
}
