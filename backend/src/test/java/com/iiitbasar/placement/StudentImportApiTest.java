package com.iiitbasar.placement;

import com.iiitbasar.placement.service.NotificationEmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StudentImportApiTest extends ConcurrencyTestSupport {

    private static final String PATH = "/tpo/student-imports";
    private static final String HEAD = "name,email,roll_number,branch,graduation_year,cgpa,degree,tenth_percentage,"
            + "pre_degree_qualification,pre_degree_percentage,active_backlogs,total_backlogs,phone_number\n";
    private static final String ANU = "\"Rao, Anu\",Anu@Example.com,imp1,cse,2027,8.45,B.Tech,92.5,puc,90,0,1,9876543210\n";
    private static final String BEN = "Ben,ben@example.com,IMP2,ECE,2028,7\n";

    @Autowired
    private NotificationEmailSender emails;

    @Autowired
    private FakeMailSender mail;

    private Reply send(String path, String token, String text, Map<String, String> fields) {
        return uploadTo(PATH + path, token, "students.csv", text.getBytes(StandardCharsets.UTF_8), fields);
    }

    private JsonNode preview(String text) {
        Reply reply = send("/preview", tpo, text, Map.of());
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        return reply.body();
    }

    private Reply confirm(String text, String fingerprint) {
        return send("", tpo, text, Map.of("fingerprint", fingerprint));
    }

    private Reply importAll(String text) {
        return confirm(text, preview(text).get("fingerprint").asString());
    }

    private String problems(String row) {
        return preview(HEAD + row).get("rows").get(0).get("problems").toString();
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    @Test
    void importsTheValidRowsAndNothingElse() {
        saveProfile("POST", 9.0, 2027);
        int users = count("users");
        String file = HEAD + ANU + BEN + "Cy,not-an-email,IMP3,CSE,2027,11\nDi,student@example.com,IMP4,CSE,2027,8\n";

        JsonNode preview = preview(file);
        assertThat(preview.get("valid").asInt()).isEqualTo(2);
        assertThat(preview.get("invalid").asInt()).isEqualTo(1);
        assertThat(preview.get("duplicate").asInt()).isEqualTo(1);
        assertThat(count("users")).as("a preview saves nothing").isEqualTo(users);

        Reply reply = confirm(file, preview.get("fingerprint").asString());
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        assertThat(reply.body().get("imported").asInt()).isEqualTo(2);
        assertThat(reply.body().get("skipped").asInt()).isEqualTo(2);
        assertThat(count("users")).isEqualTo(users + 2);

        Map<String, Object> anu = jdbc.queryForMap("""
            SELECT u.name, u.role, s.* FROM students s JOIN users u ON u.id = s.user_id WHERE u.email = 'anu@example.com'""");
        assertThat(anu).containsEntry("name", "Rao, Anu").containsEntry("role", "STUDENT")
            .containsEntry("roll_number", "IMP1").containsEntry("branch", "CSE").containsEntry("degree", "BTECH")
            .containsEntry("pre_degree_qualification", "PUC").containsEntry("verification_status", "PENDING")
            .containsEntry("total_backlogs", 1);
        assertThat(jdbc.queryForList("SELECT resource_label FROM audit_logs WHERE action = 'STUDENT_IMPORTED' ORDER BY id",
            String.class)).containsExactly("Rao, Anu (IMP1)", "Ben (IMP2)");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'ACCOUNT_CREATED'", Integer.class))
            .isEqualTo(2);
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM notifications n JOIN students s ON s.id = n.resource_id
            WHERE n.type = 'PROFILE_SUBMITTED' AND s.roll_number LIKE 'IMP%'""", Integer.class)).isZero();

        // The same file again finds only duplicates and changes nothing.
        assertThat(preview(file).get("duplicate").asInt()).isEqualTo(3);
        assertThat(importAll(file).status()).isEqualTo(409);
    }

    @Test
    void importedStudentsChooseTheirFirstPasswordByEmail() throws Exception {
        assertThat(importAll(HEAD + ANU + BEN).status()).isEqualTo(201);
        List<String> stored = jdbc.queryForList(
            "SELECT password FROM users WHERE email IN ('anu@example.com', 'ben@example.com')", String.class);
        assertThat(stored).doesNotHaveDuplicates().allMatch(value -> !value.startsWith("$2"));
        // Not even the stored text itself opens the account.
        for (String guess : List.of(stored.get(0), PASSWORD, "IMP1", "anu@example.com")) {
            assertThat(login("anu@example.com", guess).status()).isEqualTo(401);
        }

        mail.sent.clear();
        emails.sendDue();
        assertThat(mail.sent).hasSize(2);
        String text = text(mail.sent.take());
        assertThat(text).contains("/forgot-password").doesNotContain("token=", stored.get(0), stored.get(1));

        mail.sent.clear();
        assertThat(call("POST", "/auth/forgot-password", null, Map.of("email", "anu@example.com")).status()).isLessThan(300);
        String token = text(mail.sent.poll(10, java.util.concurrent.TimeUnit.SECONDS))
            .replaceAll("(?s).*?token=([\\w-]+).*", "$1");
        assertThat(call("POST", "/auth/reset-password", null, Map.of("token", token, "password", "my own words 1")).status())
            .isLessThan(300);
        String anu = login("anu@example.com", "my own words 1").text("token");
        assertThat(call("GET", "/students/me", anu, null).text("rollNumber")).isEqualTo("IMP1");
    }

    private static String text(jakarta.mail.internet.MimeMessage message) throws Exception {
        var out = new java.io.ByteArrayOutputStream();
        message.saveChanges();
        message.writeTo(out);
        // Undoes the quoted-printable line breaks and "=".
        return out.toString(StandardCharsets.UTF_8).replaceAll("=\\r?\\n", "").replace("=3D", "=");
    }

    @Test
    void aVerifiedProfileIsNeverChanged() {
        saveProfile("POST", 9.0, 2027);
        jdbc.update("UPDATE students SET verification_status = 'VERIFIED', reviewed_at = now(), "
            + "reviewed_by = (SELECT id FROM users WHERE role = 'TPO')");
        String roll = jdbc.queryForObject("SELECT roll_number FROM students", String.class);
        Map<String, Object> before = jdbc.queryForMap("SELECT * FROM students");

        String byRoll = "Eve,eve@example.com," + roll.toLowerCase() + ",CSE,2027,5\n";
        String byEmail = "Eve,STUDENT@example.com,NEW1,CSE,2027,5\n";
        for (String row : List.of(byRoll, byEmail)) {
            JsonNode preview = preview(HEAD + row);
            assertThat(preview.get("rows").get(0).get("status").asString()).isEqualTo("DUPLICATE");
            assertThat(confirm(HEAD + row, preview.get("fingerprint").asString()).status()).isEqualTo(409);
        }
        assertThat(jdbc.queryForMap("SELECT * FROM students")).isEqualTo(before);
    }

    @Test
    void wrongValuesAreExplained() {
        String start = "Al,al@example.com,IMP9,CSE,2027,8,";
        for (String[] wrong : new String[][] {
                {"Al,,IMP9,CSE,2027,8", "email: Email is required"},
                {",al@example.com,,CSE,2027,8", "name: Name is required"},
                {",al@example.com,,CSE,2027,8", "roll_number: Roll number is required"},
                {"Al,al@example.com,IMP9,XYZ,2027,8", "branch: Use one of"},
                {"Al,al@example.com,IMP9,CSE,1999,8", "graduation_year:"},
                {"Al,al@example.com,IMP9,CSE,next,8", "graduation_year: Enter a whole number"},
                {"Al,al@example.com,IMP9,CSE,2027,10.01", "cgpa:"},
                {"Al,al@example.com,IMP9,CSE,2027,1e999999999", "cgpa: Enter a number"},
                {"Al,al@example.com,IMP9,CSE,2027,", "cgpa: CGPA is required"},
                {start + "BTECH,101", "tenth_percentage: 10th percentage must be between"},
                {start + "PhD", "degree: Use one of"},
                {start + ",,PUC,", "pre_degree_percentage: Add your PUC percentage"},
                {start + ",,,,2,1", "active_backlogs: Active backlogs cannot be more"},
                {start + ",,,,-1,1", "active_backlogs: Active backlogs cannot be negative"},
                {start + ",,,,,,12345", "phone_number: Phone number"},
                {start + ",,,,,,,extra", "more cells"},
                {"Al,sample.one@example.com,IMP9,CSE,2027,8", "sample row"}}) {
            assertThat(problems(wrong[0] + "\n")).as(wrong[0]).contains(wrong[1]);
        }
    }

    @Test
    void everyCopyInsideTheFileIsRefused() {
        JsonNode rows = preview(HEAD + ANU + BEN + "Eve,eve@example.com,IMP1,CSE,2027,8\nBen,BEN@example.com,IMP7,CSE,2027,8\n")
            .get("rows");
        for (JsonNode row : rows) {
            assertThat(row.get("status").asString()).isEqualTo("DUPLICATE");
        }
        assertThat(rows.get(0).get("problems").toString()).contains("Roll number is also in row 4");
        assertThat(rows.get(3).get("problems").toString()).contains("Email is also in row 3");
    }

    @Test
    void anOldPreviewCannotBeConfirmed() {
        String file = HEAD + ANU + BEN;
        String fingerprint = preview(file).get("fingerprint").asString();
        int users = count("users");

        assertThat(confirm(file + "Cy,cy@example.com,IMP3,CSE,2027,8\n", fingerprint).status()).isEqualTo(409);
        assertThat(confirm(file, "0".repeat(64)).status()).isEqualTo(409);
        assertThat(send("", tpo, file, Map.of()).status()).isEqualTo(400);
        assertThat(count("users")).isEqualTo(users);

        // Somebody registers with an address of the file after the preview.
        register("ben@example.com");
        Reply late = confirm(file, fingerprint);
        assertThat(late.status()).isEqualTo(409);
        assertThat(late.text("message")).contains("Nothing was saved");
        assertThat(count("students")).isZero();
    }

    @Test
    void theSameImportTwiceAtOnceCreatesEachStudentOnce() throws Exception {
        String file = HEAD + ANU + BEN;
        String fingerprint = preview(file).get("fingerprint").asString();
        List<Integer> statuses = race(4, i -> () -> confirm(file, fingerprint).status());
        assertThat(statuses).containsOnlyOnce(201).containsOnly(201, 409);
        assertThat(count("students")).isEqualTo(2);
    }

    @Test
    void theReportCanBeCorrectedAndUploadedAgain() {
        Reply report = send("/problems", tpo, HEAD + ANU + "=Cy,cy@example.com,IMP3,CSE,2027,11\n", Map.of());
        assertThat(report.status()).isEqualTo(200);
        assertThat(report.raw()).contains("'=Cy", "cgpa: ").doesNotContain("anu").contains(",3,");

        String corrected = report.raw().replace(",11,", ",9,");
        assertThat(importAll(corrected).body().get("imported").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT name FROM users WHERE email = 'cy@example.com'", String.class))
            .isEqualTo("=Cy");
    }

    @Test
    void theTemplateFitsTheImportButItsSamplesAreRefused() {
        String template = new String(download(PATH + "/template", tpo).body(), StandardCharsets.UTF_8);
        assertThat(template).contains("roll_number").doesNotContain("password");
        JsonNode preview = preview(template);
        assertThat(preview.get("invalid").asInt()).isEqualTo(2);
        for (JsonNode row : preview.get("rows")) {
            assertThat(row.get("problems")).hasSize(1);
        }
    }

    @Test
    void largeFilesAndOtherRolesAreRefused() {
        assertThat(send("/preview", tpo, HEAD + "x".repeat(1024 * 1024), Map.of()).status()).isEqualTo(413);
        assertThat(send("/preview", tpo, HEAD + BEN.repeat(501), Map.of()).text("message")).contains("more than 500");
        assertThat(uploadTo(PATH + "/preview", tpo, "x.csv", null, Map.of()).status()).isEqualTo(400);
        for (String token : new String[] {student, companyA, null}) {
            int expected = token == null ? 401 : 403;
            for (String path : List.of("", "/preview", "/problems")) {
                assertThat(send(path, token, HEAD + ANU, Map.of("fingerprint", "x")).status()).isEqualTo(expected);
            }
            assertThat(download(PATH + "/template", token).statusCode()).isEqualTo(expected);
        }
    }
}
