package com.iiitbasar.placement.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Sends through https://api.brevo.com/v3/smtp/email. It is an ordinary HTTPS request, so it also works
 * where outgoing SMTP is blocked. The answers of Brevo can repeat the address, so only the status is kept.
 */
@Component
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "brevo")
public class BrevoTransport implements EmailTransport {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final JsonMapper json;
    private final URI address;
    private final String apiKey;
    private final String from;

    public BrevoTransport(
            JsonMapper json,
            @Value("${app.mail.brevo.url}") URI address,
            @Value("${app.mail.brevo.api-key}") String apiKey,
            @Value("${app.mail.from}") String from) {

        if (apiKey.isBlank() || from.isBlank()) {
            throw new IllegalArgumentException("MAIL_PROVIDER=brevo needs BREVO_API_KEY and MAIL_FROM");
        }

        this.json = json;
        this.address = address;
        this.apiKey = apiKey;
        this.from = from;
    }

    @Override
    public void send(Email email) {

        // Brevo accepts one kind of content per request, so there is no plain text version here.
        String body = json.writeValueAsString(Map.of(
            "sender", Map.of("name", Mailer.APPLICATION, "email", from),
            "to", List.of(Map.of("email", email.to())),
            "subject", email.subject(),
            "htmlContent", email.html()
        ));

        HttpRequest request = HttpRequest.newBuilder(address)
                .timeout(TIMEOUT)
                .header("api-key", apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        int status;
        try {
            status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException e) {
            throw new MailSendException("Brevo could not be reached", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MailSendException("Interrupted while sending", e);
        }

        if (status == 401 || status == 403) {
            throw new MailAuthenticationException("Brevo refused the API key or this server's address");
        }
        if (status / 100 != 2) {
            throw new MailSendException("Brevo answered with status " + status);
        }
    }
}
