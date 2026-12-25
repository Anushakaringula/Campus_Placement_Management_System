package com.iiitbasar.placement.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/** Builds and sends the reset email. */
@Component
public class PasswordResetMailer {

    private static final String APPLICATION = "Campus Placement Management System";

    private final JavaMailSender mailSender;
    private final String from;
    private final String frontendBaseUrl;
    private final long expiryMinutes;

    public PasswordResetMailer(
            JavaMailSender mailSender,
            @Value("${app.mail.from}") String from,
            @Value("${app.frontend-base-url}") String frontendBaseUrl,
            @Value("${app.password-reset.expiry-minutes}") long expiryMinutes) {

        if (!frontendBaseUrl.matches("https?://[^\\s?#]+")) {
            throw new IllegalArgumentException(
                "FRONTEND_BASE_URL must be an address such as https://placement.example.com");
        }

        this.mailSender = mailSender;
        this.from = from;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
        this.expiryMinutes = expiryMinutes;
    }

    /** The link uses the configured address. A request's Host header could be set by an attacker. */
    public void send(String to, String token) {
        String link = frontendBaseUrl + "/reset-password?token=" + token;
        MimeMessage message = mailSender.createMimeMessage();

        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from, APPLICATION);
            helper.setTo(to);
            helper.setSubject("Reset your password - " + APPLICATION);
            helper.setText(text(link), html(link));
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new MailPreparationException(e);
        }

        mailSender.send(message);
    }

    private String text(String link) {
        return """
            %s

            We received a request to reset the password of your account.
            Open this link to choose a new password:

            %s

            The link works once and expires in %d minutes.

            If you did not request this, ignore this email. Your password will not change.
            """.formatted(APPLICATION, link, expiryMinutes);
    }

    private String html(String link) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;color:#0f172a">
              <h1 style="font-size:18px;margin:0 0 16px">%1$s</h1>
              <p>We received a request to reset the password of your account.</p>
              <p style="margin:24px 0">
                <a href="%2$s"
                   style="background:#1e3a5f;color:#ffffff;padding:12px 20px;border-radius:6px;text-decoration:none">
                  Choose a new password</a>
              </p>
              <p>The link works once and expires in %3$d minutes.</p>
              <p>If the button does not work, copy this address into your browser:</p>
              <p style="word-break:break-all">
            %2$s
              </p>
              <p style="color:#475569">
                If you did not request this, ignore this email. Your password will not change.</p>
            </div>
            """.formatted(APPLICATION, link, expiryMinutes);
    }
}
