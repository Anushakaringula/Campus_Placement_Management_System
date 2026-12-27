package com.iiitbasar.placement.service;

import com.iiitbasar.placement.mail.Mailer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Writes the two emails that a registration can lead to. */
@Component
public class RegistrationMailer {

    private final Mailer mailer;
    private final long expiryHours;

    public RegistrationMailer(
            Mailer mailer,
            @Value("${app.registration.expiry-hours}") long expiryHours) {

        this.mailer = mailer;
        this.expiryHours = expiryHours;
    }

    public void sendLink(String to, String token) {
        mailer.sendSecretLink(
            to,
            "Confirm your email address",
            "Someone started a student registration with this email address. If it was you, confirm the address and "
                + "choose your password. The link works once and expires in " + expiryHours + " hours.",
            "Confirm and choose a password",
            "/confirm-registration?token=" + token,
            "If it was not you, ignore this email. No account is created."
        );
    }

    /** The page gives the same answer for every address. Only the owner of the mailbox learns that an account exists. */
    public void sendAlreadyRegistered(String to) {
        mailer.send(
            to,
            "You already have an account",
            "Someone tried to register with this email address, but it already has an account. Nothing has changed. "
                + "If you do not know your password, or the placement office created the account for you, choose a new one.",
            "Choose a new password",
            "/forgot-password",
            "If it was not you, ignore this email."
        );
    }
}
