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

        if (to.toLowerCase(Locale.ROOT).endsWith(NO_MAIL_DOMAIN)) {
            return;
        }

        String link = frontendBaseUrl + path;

        transport.send(new Email(
            to,
            // A job or drive title can be part of the subject. A line break there could add a header.
            (subject + " - " + APPLICATION).replaceAll("\\s+", " "),
            text(message, button, link, note),
            html(message, button, link, note)
        ));
    }

    private static String text(String message, String button, String link, String note) {
        return """
            %s

            %s

            %s:

            %s

            %s
            """.formatted(APPLICATION, message, button, link, note);
    }

    /** Everything is escaped, because names, titles and reasons are typed by users. */
    private static String html(String message, String button, String link, String note) {
        return """
            <div style="font-family:Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;color:#0f172a">
              <h1 style="font-size:18px;margin:0 0 16px">%1$s</h1>
              <p>%2$s</p>
              <p style="margin:24px 0">
                <a href="%4$s"
                   style="background:#1e3a5f;color:#ffffff;padding:12px 20px;border-radius:6px;text-decoration:none">
                  %3$s</a>
              </p>
              <p>If the button does not work, copy this address into your browser:</p>
              <p style="word-break:break-all">
            %4$s
              </p>
              <p style="color:#475569">%5$s</p>
            </div>
            """.formatted(APPLICATION, HtmlUtils.htmlEscape(message), HtmlUtils.htmlEscape(button),
                HtmlUtils.htmlEscape(link), HtmlUtils.htmlEscape(note));
    }
}
