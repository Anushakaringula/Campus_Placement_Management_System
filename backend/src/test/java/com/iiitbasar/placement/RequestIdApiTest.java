package com.iiitbasar.placement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;

import static org.assertj.core.api.Assertions.assertThat;

/** The id of a request in its answer, in its error and in the log, also when a background thread writes it. */
@ExtendWith(OutputCaptureExtension.class)
class RequestIdApiTest extends ApiTestSupport {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private FakeMailSender mail;

    @Autowired
    private ThreadPoolTaskExecutor passwordResetExecutor;

    @Test
    void everyAnswerHasItsOwnId() throws Exception {
        String ok = id(send("GET", "/health", null, null, null));
        String unauthorized = id(send("GET", "/tpo/dashboard", null, null, null));
        String forbidden = id(send("GET", "/tpo/dashboard", student, null, null));

        assertThat(ok).hasSize(36).isNotEqualTo(unauthorized).isNotEqualTo(forbidden);
        assertThat(id(send("GET", "/health", null, "from-the-proxy-1", null))).isEqualTo("from-the-proxy-1");
        assertThat(id(send("GET", "/health", null, "no spaces allowed", null))).hasSize(36);
    }

    @Test
    void theIdOfAnUnexpectedErrorIsInTheAnswerAndInTheLog(CapturedOutput log) throws Exception {
        jdbc.execute("ALTER TABLE jobs ADD CONSTRAINT refuse_all CHECK (false) NOT VALID");
        HttpResponse<String> reply;
        try {
            reply = send("POST", "/company/jobs", companyA, null, "{\"title\":\"Any\"}");
        } finally {
            jdbc.execute("ALTER TABLE jobs DROP CONSTRAINT refuse_all");
        }

        assertThat(reply.statusCode()).isEqualTo(500);
        assertThat(reply.body()).contains("\"requestId\":\"" + id(reply) + "\"").doesNotContain("refuse_all");
        assertThat(log.getOut().lines().filter(line -> line.contains("Unexpected database constraint failure")))
            .singleElement().asString().contains("[" + id(reply) + "]");

        HttpResponse<String> expected = send("GET", "/company/jobs/999999", companyA, null, null);
        assertThat(expected.statusCode()).isEqualTo(404);
        assertThat(expected.body()).doesNotContain("requestId");
    }

    @Test
    // The log shows only the last 15 characters of the name of a thread.
    void theBackgroundThreadLogsTheIdOfTheRequestThatStartedIt(CapturedOutput log) throws Exception {
        mail.failing = true;
        HttpResponse<String> reply;
        try {
            reply = send("POST", "/auth/forgot-password", null, null, "{\"email\":\"student@example.com\"}");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (!log.getOut().contains("sword-reset-") && System.nanoTime() < deadline
                    || passwordResetExecutor.getActiveCount() > 0) {
                Thread.sleep(20);
            }
        } finally {
            mail.failing = false;
        }

        assertThat(log.getOut().lines().filter(line -> line.contains("sword-reset-") && line.contains("ERROR")))
            .isNotEmpty().allMatch(line -> line.contains("[" + id(reply) + "]"));
    }

    @Test
    void readinessIsPublicAndSaysNothingElse() throws Exception {
        HttpResponse<String> reply = send("GET", "/health/ready", null, null, null);
        assertThat(reply.statusCode()).isEqualTo(200);
        assertThat(reply.body()).isEqualTo("{\"status\":\"UP\"}");
        assertThat(send("GET", "/health/other", null, null, null).statusCode()).isEqualTo(401);
    }

    private static String id(HttpResponse<?> response) {
        return response.headers().firstValue("X-Request-Id").orElseThrow();
    }

    private HttpResponse<String> send(String method, String path, String token, String requestId, String body)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path))
            .header("Content-Type", "application/json")
            .method(method, body == null
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (requestId != null) {
            request.header("X-Request-Id", requestId);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
