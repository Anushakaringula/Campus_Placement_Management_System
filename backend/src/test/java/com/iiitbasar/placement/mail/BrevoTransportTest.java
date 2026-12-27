package com.iiitbasar.placement.mail;

import com.iiitbasar.placement.FakeHttpService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BrevoTransportTest {

    private static final Email EMAIL = new Email("to@example.com", "Hello \"you\"", "text", "<p>é</p>");

    private final JsonMapper json = JsonMapper.builder().build();
    private FakeHttpService brevo;

    @BeforeEach
    void start() throws IOException {
        brevo = new FakeHttpService();
    }

    @AfterEach
    void stop() {
        brevo.close();
    }

    @Test
    void sendsTheEmailAsBrevoExpectsIt() {
        brevo.answer("POST /send", 201, "{\"messageId\":\"1\"}");
        transport("secret-key").send(EMAIL);

        FakeHttpService.Request request = brevo.requests.getFirst();
        assertThat(request.header("api-key")).isEqualTo("secret-key");
        JsonNode body = json.readTree(request.body());
        assertThat(body.at("/sender/email").asString()).isEqualTo("from@example.com");
        assertThat(body.at("/to/0/email").asString()).isEqualTo("to@example.com");
        assertThat(body.get("subject").asString()).isEqualTo("Hello \"you\"");
        assertThat(body.get("htmlContent").asString()).isEqualTo("<p>é</p>");
    }

    @Test
    void failuresAreMailErrorsWithoutPrivateDetails() {
        brevo.answer("POST /send", 401, "{\"message\":\"Key not found for to@example.com\"}");
        assertThatThrownBy(() -> transport("secret-key").send(EMAIL)).isInstanceOf(MailAuthenticationException.class)
            .hasMessageNotContainingAny("to@example.com", "secret-key");

        brevo.answer("POST /send", 429, "to@example.com");
        assertThatThrownBy(() -> transport("secret-key").send(EMAIL)).isInstanceOf(MailSendException.class)
            .hasMessageContaining("429").hasMessageNotContaining("example.com");

        brevo.close();
        assertThatThrownBy(() -> transport("secret-key").send(EMAIL)).isInstanceOf(MailSendException.class);
    }

    @Test
    void doesNotStartWithoutAKey() {
        assertThatThrownBy(() -> transport(" ")).hasMessageContaining("BREVO_API_KEY");
    }

    @Test
    void nothingIsSentToDemoAccounts() {
        new Mailer(transport("secret-key"), "https://placement.example.com")
            .send("student@DEMO.invalid", "Subject", "Message", "Button", "/path", "Note");
        assertThat(brevo.requests).isEmpty();
    }

    @Test
    void aSecretLinkIsOnlyTextSoThatBrevoDoesNotReplaceIt() {
        brevo.answer("POST /send", 201, "{}");
        Mailer mailer = new Mailer(transport("secret-key"), "https://placement.example.com");
        mailer.sendSecretLink("to@example.com", "Subject", "Message", "Label", "/reset?token=abc", "Note");
        mailer.send("to@example.com", "Subject", "Message", "Label", "/path", "Note");

        assertThat(html(0)).contains("https://placement.example.com/reset?token=abc", "Label")
            .doesNotContain("href", "<a ");
        assertThat(html(1)).contains("href=\"https://placement.example.com/path\"");
    }

    private String html(int request) {
        return json.readTree(brevo.requests.get(request).body()).get("htmlContent").asString();
    }

    private BrevoTransport transport(String key) {
        return new BrevoTransport(json, URI.create(brevo.url() + "/send"), key, "from@example.com");
    }
}
