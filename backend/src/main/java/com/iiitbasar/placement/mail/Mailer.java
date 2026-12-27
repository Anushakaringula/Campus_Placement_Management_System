package com.iiitbasar.placement.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.Locale;

/** Writes and sends one email with the look that all emails of the application share. */
@Component
public class Mailer {

    static final String APPLICATION = "Campus Placement Management System";

    /** Demo accounts use this ending. It is reserved and can never exist, so nothing is sent there. */
    public static final String NO_MAIL_DOMAIN = ".invalid";

    private final EmailTransport transport;
    private final String frontendBaseUrl;

    public Mailer(
            EmailTransport transport,
            @Value("${app.frontend-base-url}") String frontendBaseUrl) {

        if (!frontendBaseUrl.matches("https?://[^\\s?#]+")) {
            throw new IllegalArgumentException(
                "FRONTEND_BASE_URL must be an address such as https://placement.example.com");
        }

        this.transport = transport;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
    }

    /**
     * @param path the frontend page to open. The link uses the configured address, because a
     *             request's Host header could be set by an attacker.
     * @param note small print below the link
     */
    public void send(String to, String subject, String message, String button, String path, String note) {
        send(to, subject, message, button, path, note, true);
    }

    /**
     * For a link that contains a token. Brevo replaces the address of every button with one of its own, to count
     * clicks, and would then see the token. It leaves an address that is only text alone, so there is no button.
     */
    public void sendSecretLink(String to, String subject, String message, String label, String path, String note) {
        send(to, subject, message, label, path, note, false);
    }

    private void send(
            String to, String subject, String message, String label, String path, String note, boolean button) {

        if (to.toLowerCase(Locale.ROOT).endsWith(NO_MAIL_DOMAIN)) {
            return;
        }

        String link = frontendBaseUrl + path;

        transport.send(new Email(
            to,
            // A job or drive title can be part of the subject. A line break there could add a header.
            (subject + " - " + APPLICATION).replaceAll("\\s+", " "),
            text(message, label, link, note),
            html(message, label, link, note, button)
        ));
    }

    private static String text(String message, String label, String link, String note) {
        return """
            %s

            %s

            %s:

            %s

            %s
            """.formatted(APPLICATION, message, label, link, note);
    }

    /** Everything is escaped, because names, titles and reasons are typed by users. */
    private static String html(String message, String label, String link, String note, boolean button) {

        String action = button
            ? """
              <p style="margin:24px 0">
                <a href="%2$s"
                   style="background:#1e3a5f;color:#ffffff;padding:12px 20px;border-radius:6px;text-decoration:none">
                  %1$s</a>
              </p>
              <p>If the button does not work, copy this address into your browser:</p>
            """
            : """
              <p><strong>%1$s</strong> at this address. If you cannot click it, copy it into your browser:</p>
            """;

        return """
            <div style="font-family:Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;color:#0f172a">
              <h1 style="font-size:18px;margin:0 0 16px">%1$s</h1>
              <p>%2$s</p>
            %3$s
              <p style="word-break:break-all">
            %4$s
              </p>
              <p style="color:#475569">%5$s</p>
            </div>
            """.formatted(APPLICATION, HtmlUtils.htmlEscape(message),
                action.formatted(HtmlUtils.htmlEscape(label), HtmlUtils.htmlEscape(link)).stripTrailing(),
                HtmlUtils.htmlEscape(link), HtmlUtils.htmlEscape(note));
    }
}
