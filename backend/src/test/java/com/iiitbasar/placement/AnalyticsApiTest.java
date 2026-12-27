package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.PlacementPolicyRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.service.EligibilityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The base class has one student, who is selected for a job of company A. */
class AnalyticsApiTest extends PolicyTestSupport {

    private static final String TPO = "/tpo/analytics";
    private static final String COMPANY = "/company/analytics";

    @Autowired
    private EligibilityService eligibilityService;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private PlacementPolicyRepository policyRepository;

    @Autowired
    private TransactionTemplate transaction;

    /** Checks several numbers of one object: "students", 1, ... A null means that the value must be null. */
    private static void has(JsonNode node, Object... expected) {
        for (int i = 0; i < expected.length; i += 2) {
            JsonNode value = node.get((String) expected[i]);
            assertThat(value).as("%s in %s", expected[i], node).isNotNull();
            if (expected[i + 1] == null) {
                assertThat(value.isNull()).as("%s in %s", expected[i], node).isTrue();
            } else {
                assertThat(value.asDouble()).as("%s in %s", expected[i], node)
                    .isEqualTo(((Number) expected[i + 1]).doubleValue());
            }
        }
    }

    private static JsonNode row(JsonNode rows, String field, String value) {
        for (JsonNode row : rows) {
            if (row.get(field).asString().equals(value)) {
                return row;
            }
        }
        throw new AssertionError(value + " is not in " + rows);
    }

    private String csv(String path, String token) {
        HttpResponse<byte[]> response = download(path, token);
        String text = new String(response.body(), StandardCharsets.UTF_8);
        assertThat(response.statusCode()).as(text).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("text/csv");
        assertThat(response.headers().firstValue("Content-Disposition").orElse(""))
            .startsWith("attachment").endsWith(TODAY + ".csv\"");
        assertThat(text).startsWith("\uFEFF");
        return text.substring(1);
    }

    private long offer(long applicationId, int compensation) {
        Map<String, Object> terms = terms();
        terms.put("annualCompensation", compensation);
        Reply reply = release(applicationId, terms);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    // ---------- Numbers ----------

    @Test
    void selectionsOffersAndStudentsAreCountedSeparately() {
        // The first student is selected twice, declines one offer and accepts the next one.
        selectedElsewhere();
        decline(student, offer(application, 500000), null);
        accept(student, offer(application, 700000));
        // Two more accept, one has an offer that expired, and one is only shortlisted and then rejected.
        accept(eligibleStudent("two"), offer(selected(login("two@example.com")), 900000));
        String three = eligibleStudent("three");
        accept(three, offer(selected(three), 1000000));
        String four = eligibleStudent("four");
        letDeadlinePass(offer(selected(four), 600000));
        String five = eligibleStudent("five");
        long rejected = apply(five);
        decide(companyA, rejected, "shortlist");
        decide(companyA, rejected, "reject");
        long neverShortlisted = apply(eligibleStudent("six"));
        decide(companyA, neverShortlisted, "reject");
        // Not verified, so this student cannot apply.
        register("seven@example.com");
        call("POST", "/students/me", login("seven@example.com"), profile("SEVEN", 9, 2028));

        JsonNode all = get(TPO, tpo);
        has(all.get("funnel"), "applications", 7, "shortlisted", 6, "selected", 5, "offered", 4, "accepted", 3,
            "offersReleased", 5, "offersPending", 0, "offersAccepted", 3, "offersDeclined", 1, "offersExpired", 1,
            "shortlistRate", 85.7, "selectionRate", 71.4, "acceptanceRate", 60);
        has(all.get("students"), "students", 7, "verified", 6, "applicants", 6, "selected", 4, "accepted", 3,
            "placed", 4, "placementRate", 57.1, "multipleOffers", 0, "eligibleUnplaced", 2,
            "highest", 1000000, "average", 866666.67, "median", 900000);
        assertThat(all.get("placedFromAcceptance").asBoolean()).isFalse();
        assertThat(all.get("graduationYears").toString()).isEqualTo("[2028,2027]");
        has(all.get("activity"), "companies", 2, "participatingCompanies", 1, "jobs", 2, "drives", 0);

        has(row(all.get("branches"), "label", "CSE"), "students", 7, "placed", 4, "placementRate", 57.1);
        has(row(all.get("batches"), "label", "2028"), "students", 1, "applicants", 0, "placementRate", 0,
            "highest", null, "average", null, "median", null);
        has(row(all.get("companies"), "companyName", "Company A"), "jobs", 2, "applications", 7, "selected", 5,
            "offersReleased", 5, "studentsAccepted", 3, "acceptanceRate", 60);
        has(row(all.get("companies"), "companyName", "Company B"), "applications", 0, "selectionRate", null,
            "acceptanceRate", null);

        // With restrictions from the acceptance on, the student whose offer expired is not placed.
        policyIs("placementStartsAt", "OFFER_ACCEPTANCE");
        JsonNode later = get(TPO, tpo);
        assertThat(later.get("placedFromAcceptance").asBoolean()).isTrue();
        has(later.get("students"), "placed", 3, "selected", 4, "eligibleUnplaced", 3);
    }

    @Test
    void theMedianOfAnEvenNumberIsBetweenTheTwoInTheMiddle() {
        accept(student, offer(application, 700001));
        String two = eligibleStudent("two");
        accept(two, offer(selected(two), 900000));
        has(get(TPO, tpo).get("students"), "median", 800000.5, "average", 800000.5);
    }

    /** The best package counts, once, and the student has offers of two companies. */
    @Test
    void aStudentWithTwoOffersIsOneStudent() {
        policyIs("placementStartsAt", "OFFER_ACCEPTANCE", "placedStudents", "ANY_JOB");
        accept(student, offer(application, 700000));
        accept(student, offer(selectedElsewhere(), 1200000));
        JsonNode all = get(TPO, tpo);
        has(all.get("students"), "accepted", 1, "multipleOffers", 1, "average", 1200000);
        has(all.get("funnel"), "accepted", 2, "offersAccepted", 2);
        JsonNode months = all.get("months");
        assertThat(months.size()).isEqualTo(1);
        assertThat(months.get(0).get("month").asString()).isEqualTo(TODAY.toString().substring(0, 7));
        has(months.get(0), "applications", 2, "offersReleased", 2, "offersAccepted", 2, "newStudents", 1);
    }

    @Test
    void anEmptySystemHasNoPercentages() {
        jdbc.execute("TRUNCATE students, jobs CASCADE");
        JsonNode all = get(TPO, tpo);
        has(all.get("funnel"), "applications", 0, "shortlistRate", null, "selectionRate", null, "acceptanceRate", null);
        has(all.get("students"), "students", 0, "placementRate", null, "median", null);
        for (String list : List.of("branches", "batches", "months", "drives", "graduationYears")) {
            assertThat(all.get(list).size()).as(list).isZero();
        }
        JsonNode own = get(COMPANY, companyA);
        has(own.get("funnel"), "applications", 0);
        assertThat(own.get("jobs").size() + own.get("rounds").size()).isZero();
        assertThat(csv("/tpo/reports/OFFERS", tpo).lines()).hasSize(1);
    }

    @Test
    void filtersChooseTheApplications() {
        accept(student, offer(application, 700000));
        String two = eligibleStudent("two");
        jdbc.update("UPDATE students SET branch_code = 'ECE', branch = 'ECE' WHERE roll_number = 'TWO'");
        long other = apply(two);
        jdbc.update("UPDATE applications SET applied_at = '2020-03-31 23:59:59' WHERE id = ?", other);

        has(get(TPO + "?branch=ece", tpo).get("students"), "students", 1, "selected", 0);
        has(get(TPO + "?branch=ECE", tpo).get("funnel"), "applications", 1);
        has(get(TPO + "?graduationYear=2030", tpo).get("funnel"), "applications", 0);
        has(get(TPO + "?companyId=" + companyId("Company B"), tpo).get("funnel"), "applications", 0);
        has(get(TPO + "?companyId=" + companyId("Company B"), tpo).get("activity"), "companies", 1, "jobs", 0);
        has(get(TPO + "?from=2020-03-31&to=2020-03-31", tpo).get("funnel"), "applications", 1, "selected", 0);
        has(get(TPO + "?from=2020-04-01", tpo).get("funnel"), "applications", 1, "selected", 1);
        // Months without any event are part of the trend, but never more than two years.
        assertThat(get(TPO, tpo).get("months").size()).isEqualTo(24);
        // The placed student stays placed, although the filter hides the application.
        has(get(TPO + "?to=2020-12-31", tpo).get("students"), "placed", 0, "eligibleUnplaced", 1);

        assertThat(call("GET", TPO + "?from=2027-02-01&to=2027-01-01", tpo, null).status()).isEqualTo(400);
        assertThat(call("GET", TPO + "?from=yesterday", tpo, null).status()).isEqualTo(400);
        assertThat(call("GET", TPO + "?graduationYear=1", tpo, null).status()).isEqualTo(400);
        // Text in a filter is only ever a value.
        assertThat(get(TPO + "?branch=%27%20OR%201%3D1%20--", tpo).get("branches").size()).isZero();
    }

    @Test
    void drivesShowWhatCameOutOfThem() {
        long drive = createDrive("Company A");
        jdbc.update("UPDATE jobs SET drive_id = ? WHERE id = ?", drive, jobId);
        accept(student, offer(application, 700000));
        createDrive("Company B");
        JsonNode drives = get(TPO, tpo).get("drives");
        assertThat(drives.size()).isEqualTo(2);
        has(row(drives, "companyName", "Company A"), "jobs", 1, "applications", 1, "selected", 1, "offersAccepted", 1,
            "selectionRate", 100);
        has(row(drives, "companyName", "Company B"), "applications", 0, "selectionRate", null);
    }

    // ---------- The same rules in SQL and in Java ----------

    @Test
    void theSqlRulesAgreeWithTheEligibilityService() {
        String[] rolls = new String[8];
        for (int i = 0; i < rolls.length; i++) {
            rolls[i] = "S" + i;
            eligibleStudent(rolls[i]);
            assertThat(call("POST", "/jobs/" + jobId + "/apply", login(rolls[i] + "@example.com"), null).status())
                .isEqualTo(201);
        }
        jdbc.execute("""
            UPDATE students SET branch_code = 'CSE', branch = 'CSE', tenth_percentage = 80, active_backlogs = 0,
                total_backlogs = 1, pre_degree_qualification = 'PUC', pre_degree_percentage = 70;
            INSERT INTO student_skills SELECT id, 'JAVA' FROM students WHERE roll_number <> 'S6';
            UPDATE students SET cgpa = 7.99 WHERE roll_number = 'S1';
            UPDATE students SET tenth_percentage = NULL WHERE roll_number = 'S2';
            UPDATE students SET branch_code = NULL, branch = 'Old text' WHERE roll_number = 'S3';
            UPDATE students SET active_backlogs = 1 WHERE roll_number = 'S4';
            UPDATE students SET graduation_year = 2028 WHERE roll_number = 'S5';
            UPDATE students SET cgpa = NULL WHERE roll_number = 'S7'""");
        String[] rules = {
            "SELECT 1",
            "UPDATE jobs SET minimum_tenth_percentage = 80, minimum_pre_degree_percentage = 70 WHERE id = " + jobId,
            "UPDATE jobs SET maximum_active_backlogs = 0, maximum_total_backlogs = 1 WHERE id = " + jobId,
            "INSERT INTO job_eligible_branches VALUES (" + jobId + ", 'CSE')",
            "INSERT INTO job_required_skills VALUES (" + jobId + ", 'Java')",
        };
        for (String rule : rules) {
            jdbc.execute(rule);
            long inJava = transaction.execute(status -> {
                Job job = jobRepository.findById(jobId).orElseThrow();
                List<Student> students = studentRepository.findAll();
                var policy = policyRepository.find().orElseThrow();
                return students.stream()
                    .filter(s -> eligibilityService.check(s, job, policy, PlacementStanding.NONE).eligible())
                    .count();
            });
            has(get(COMPANY, companyA).get("jobs").get(0), "applications", 9, "eligible", inJava);
        }

        // Who may apply under the policy, before any rule of a job.
        for (Object[] change : new Object[][] {
                {}, {"graduationYears", List.of(2028)}, {"graduationYears", List.of(), "verificationRequired", false}}) {
            jdbc.update("""
                UPDATE students SET verification_status = 'PENDING', reviewed_at = NULL, reviewed_by = NULL
                WHERE roll_number = 'S0'""");
            policyIs(change);
            long inJava = transaction.execute(status -> {
                Job anyJob = jobRepository.findById(publishedWithoutRules()).orElseThrow();
                var policy = policyRepository.find().orElseThrow();
                return studentRepository.findAll().stream()
                    .filter(s -> !s.getRollNumber().equals("B200001"))
                    .filter(s -> eligibilityService.check(s, anyJob, policy, PlacementStanding.NONE).eligible())
                    .count();
            });
            has(get(TPO, tpo).get("students"), "eligibleUnplaced", inJava);
        }
    }

    private long publishedWithoutRules() {
        Map<String, Object> request = job(TODAY.plusDays(5));
        request.remove("minimumCgpa");
        request.remove("graduationYears");
        long id = createJob(companyB, request);
        call("PATCH", "/company/jobs/" + id + "/publish", companyB, null);
        return id;
    }

    // ---------- Company ----------

    @Test
    void aCompanySeesOnlyItsOwnNumbers() {
        accept(student, offer(application, 700000));
        for (String path : List.of(COMPANY, COMPANY + "?companyId=" + companyId("Company A"), COMPANY + "?jobId=" + jobId)) {
            JsonNode other = get(path, companyB);
            has(other.get("funnel"), "applications", 0);
            assertThat(other.get("jobs").size()).isZero();
        }
        String stolen = csv("/company/reports/OFFERS?companyId=" + companyId("Company A") + "&jobId=" + jobId, companyB);
        assertThat(stolen.lines()).hasSize(1);
        assertThat(csv("/company/reports/OFFERS", companyA)).contains("B200001").contains("700000.00");
        has(get(COMPANY, companyA).get("jobs").get(0), "applications", 1, "eligible", 1, "acceptanceRate", 100,
            "rounds", 0);
    }

    @Test
    void roundsShowNumbersOnlyAfterTheyArePublished() {
        long round = jdbc.queryForObject("""
            INSERT INTO recruitment_rounds (job_id, sequence_number, type, name, mandatory, status, opened_at)
            VALUES (?, 1, 'APTITUDE', 'Aptitude', TRUE, 'OPEN', now()) RETURNING id""", Long.class, jobId);
        long failed = apply(eligibleStudent("two"));
        jdbc.update("INSERT INTO round_results (round_id, application_id, status, feedback, version) VALUES "
            + "(?, ?, 'PASSED', 'secret note', 0), (?, ?, 'FAILED', NULL, 0)", round, application, round, failed);
        JsonNode open = get(COMPANY, companyA);
        assertThat(open.get("rounds").size()).isZero();
        assertThat(open.get("jobs").get(0).get("openRound").asString()).isEqualTo("Aptitude");
        assertThat(csv("/tpo/reports/ROUND_RESULTS", tpo).lines()).hasSize(1);

        jdbc.update("UPDATE recruitment_rounds SET status = 'PUBLISHED', published_at = now() WHERE id = ?", round);
        JsonNode published = get(COMPANY, companyA);
        has(published.get("rounds").get(0), "candidates", 2, "passed", 1, "failed", 1, "absent", 0,
            "qualificationRate", 50, "eliminationRate", 50);
        has(published.get("jobs").get(0), "rounds", 1, "roundsFinished", 1);
        assertThat(csv("/company/reports/ROUND_RESULTS", companyA)).contains("PASSED").contains("FAILED")
            .doesNotContain("secret note");
    }

    // ---------- Reports ----------

    @Test
    void everyReportWorksAndFollowsTheFilters() {
        accept(student, offer(application, 700000));
        eligibleStudent("two");
        for (String report : List.of("STUDENT_PLACEMENTS", "JOB_APPLICATIONS", "OFFERS")) {
            assertThat(csv("/tpo/reports/" + report, tpo)).as(report).contains("B200001").doesNotContain("TWO");
            assertThat(csv("/tpo/reports/" + report + "?branch=ECE", tpo).lines()).as(report).hasSize(1);
        }
        assertThat(csv("/tpo/reports/UNPLACED_STUDENTS", tpo)).contains("TWO").doesNotContain("B200001");
        assertThat(csv("/tpo/reports/BRANCH_PLACEMENTS", tpo)).contains("CSE,2,2,1,1,1,1,50.0");
        assertThat(csv("/tpo/reports/COMPANY_RECRUITMENT", tpo)).contains("Company A,1,1,1,1,1,1,1,100.0,100.0");
        assertThat(csv("/tpo/reports/JOB_STATISTICS", tpo)).contains("Software Engineer,Company A,PUBLISHED,1,1,1,1,1,1");
        assertThat(csv("/company/reports/JOB_STATISTICS", companyA)).contains("Software Engineer");
        assertThat(csv("/tpo/reports/ROUND_RESULTS", tpo).lines()).hasSize(1);
    }

    @Test
    void aNameCannotBecomeAFormula() {
        jdbc.update("UPDATE users SET name = ? WHERE email = 'student@example.com'", "=HYPERLINK(\"http://x\",\"Click\")");
        assertThat(csv("/tpo/reports/JOB_APPLICATIONS", tpo)).contains("\"'=HYPERLINK(\"\"http://x\"\",\"\"Click\"\")\"");
        jdbc.update("UPDATE users SET name = ? WHERE email = 'student@example.com'", "Rao, Ravi \"RK\" é");
        assertThat(csv("/tpo/reports/JOB_APPLICATIONS", tpo)).contains("\"Rao, Ravi \"\"RK\"\" é\"");
    }

    @Test
    void everyRoleReadsOnlyItsOwn() {
        assertThat(call("GET", TPO, null, null).status()).isEqualTo(401);
        for (String token : List.of(student, companyA)) {
            assertThat(call("GET", TPO, token, null).status()).isEqualTo(403);
            assertThat(call("GET", "/tpo/reports/OFFERS", token, null).status()).isEqualTo(403);
        }
        for (String token : List.of(student, tpo)) {
            assertThat(call("GET", COMPANY, token, null).status()).isEqualTo(403);
            assertThat(call("GET", "/company/reports/OFFERS", token, null).status()).isEqualTo(403);
        }
        for (String report : List.of("UNPLACED_STUDENTS", "STUDENT_PLACEMENTS", "BRANCH_PLACEMENTS", "COMPANY_RECRUITMENT")) {
            assertThat(call("GET", "/company/reports/" + report, companyA, null).status()).as(report).isEqualTo(404);
        }
        assertThat(call("GET", "/tpo/reports/PASSWORDS", tpo, null).status()).isEqualTo(400);
        assertThat(call("POST", TPO, tpo, Map.of()).status()).isEqualTo(403);
    }
}
