package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.CompanyAnalytics;
import com.iiitbasar.placement.dto.TpoAnalytics;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

/**
 * Statistics in plain SQL, because they need more of PostgreSQL than JPQL offers. PostgreSQL does all
 * the counting, and only the finished rows reach Java. Every method expects all of the
 * parameters that AnalyticsService.parameters() makes.
 */
@Repository
public class AnalyticsRepository {

    /** Rows that PostgreSQL sends at once. Without it, a whole report would be in memory. */
    private static final int FETCH_SIZE = 500;

    /** By standard code. An older profile without one counts under its own text, as on the dashboard. */
    private static final String BRANCH = "COALESCE(s.branch_code, UPPER(s.branch))";

    private static final String STUDENT_FILTER = """
         (CAST(:branch AS text) IS NULL OR COALESCE(s.branch_code, UPPER(s.branch)) = :branch)
          AND (CAST(:graduationYear AS int) IS NULL OR s.graduation_year = :graduationYear)
        """;

    /**
     * One row for each application that the filters choose, with the state of its offers. Everything
     * else is counted from these rows, so all the numbers belong together.
     *
     * An application that ended does not say how far it came. If it was ever shortlisted, there is a
     * round result, an interview, or an audit record of it.
     */
    private static final String FACTS = """
        WITH facts AS (
            SELECT a.id, a.student_id, a.job_id, a.applied_at, j.company_id, j.drive_id,
                a.status = 'SELECTED' AS selected,
                (a.status IN ('SHORTLISTED', 'SELECTED')
                    OR a.status IN ('REJECTED', 'WITHDRAWN') AND (
                        EXISTS (SELECT 1 FROM round_results x WHERE x.application_id = a.id)
                        OR EXISTS (SELECT 1 FROM interviews i WHERE i.application_id = a.id)
                        OR EXISTS (SELECT 1 FROM audit_logs l
                                   WHERE l.resource_type = 'APPLICATION' AND l.resource_id = a.id
                                     AND l.action = 'APPLICATION_SHORTLISTED'))) AS shortlisted,
                COALESCE(o.released, 0) AS released, COALESCE(o.pending, 0) AS pending,
                COALESCE(o.accepted, 0) AS accepted, COALESCE(o.declined, 0) AS declined,
                COALESCE(o.expired, 0) AS expired, COALESCE(o.revoked, 0) AS revoked,
                o.compensation
            FROM applications a
            JOIN jobs j ON j.id = a.job_id
            JOIN students s ON s.id = a.student_id
            LEFT JOIN (
                -- The two time conditions are the same rule as Offer.statusAt().
                SELECT application_id, count(*) AS released,
                    count(*) FILTER (WHERE status = 'RELEASED' AND acceptance_deadline > :now) AS pending,
                    count(*) FILTER (WHERE status = 'ACCEPTED') AS accepted,
                    count(*) FILTER (WHERE status = 'DECLINED') AS declined,
                    count(*) FILTER (WHERE status = 'EXPIRED'
                        OR status = 'RELEASED' AND acceptance_deadline <= :now) AS expired,
                    count(*) FILTER (WHERE status = 'REVOKED') AS revoked,
                    max(annual_compensation) FILTER (WHERE status = 'ACCEPTED') AS compensation
                FROM offers GROUP BY application_id
            ) o ON o.application_id = a.id
            WHERE (CAST(:companyId AS bigint) IS NULL OR j.company_id = :companyId)
              AND (CAST(:jobId AS bigint) IS NULL OR j.id = :jobId)
              AND (CAST(:from AS date) IS NULL OR a.applied_at >= CAST(:from AS date))
              AND (CAST(:to AS date) IS NULL OR a.applied_at < CAST(:to AS date) + 1)
              AND""" + STUDENT_FILTER + ")\n";

    /** Placed by any company at any time. The same rule as PlacementPolicy.isPlaced(). */
    private static final String PLACED_ANYWHERE = """
        EXISTS (
            SELECT 1 FROM applications pa
            WHERE pa.student_id = s.id AND pa.status = 'SELECTED'
              AND (NOT :fromAcceptance OR EXISTS (
                  SELECT 1 FROM offers po WHERE po.application_id = pa.id AND po.status = 'ACCEPTED')))
        """;

    /** The placement policy lets the student apply. The same rules as in EligibilityService. */
    private static final String MAY_APPLY = """
        (s.cgpa IS NOT NULL
         AND (s.verification_status = 'VERIFIED' OR NOT :verificationRequired AND s.verification_status = 'PENDING')
         AND (NOT EXISTS (SELECT 1 FROM placement_policy_years)
              OR s.graduation_year IN (SELECT graduation_year FROM placement_policy_years)))
        """;

    /** The job's own rules, as in EligibilityService.checkRules(). AnalyticsApiTest compares the two. */
    private static final String MEETS_JOB_RULES = """
        ((j.minimum_cgpa IS NULL OR s.cgpa >= j.minimum_cgpa)
         AND (j.minimum_tenth_percentage IS NULL OR s.tenth_percentage >= j.minimum_tenth_percentage)
         AND (j.minimum_pre_degree_percentage IS NULL OR s.pre_degree_percentage >= j.minimum_pre_degree_percentage)
         AND (j.maximum_active_backlogs IS NULL OR s.active_backlogs <= j.maximum_active_backlogs)
         AND (j.maximum_total_backlogs IS NULL OR s.total_backlogs <= j.maximum_total_backlogs)
         AND (NOT EXISTS (SELECT 1 FROM job_graduation_years y WHERE y.job_id = j.id)
              OR EXISTS (SELECT 1 FROM job_graduation_years y
                         WHERE y.job_id = j.id AND y.graduation_year = s.graduation_year))
         AND (NOT EXISTS (SELECT 1 FROM job_eligible_branches b WHERE b.job_id = j.id)
              OR EXISTS (SELECT 1 FROM job_eligible_branches b
                         WHERE b.job_id = j.id AND b.branch_code = s.branch_code))
         AND NOT EXISTS (
              SELECT 1 FROM job_required_skills r
              WHERE r.job_id = j.id AND NOT EXISTS (
                  SELECT 1 FROM student_skills k WHERE k.student_id = s.id AND lower(k.skill) = lower(r.skill))))
        """;

    /** Null without a denominator: nothing to divide by is not the same as 0%. */
    private static String percent(String part, String whole) {
        return "ROUND(100.0 * (" + part + ") / NULLIF(" + whole + ", 0), 1)";
    }

    private static final String ACCEPTANCE_RATE =
            percent("sum(f.accepted)", "sum(f.accepted + f.declined + f.expired)");

    /**
     * percentile_disc gives a value that exists, so no digit is lost as with percentile_cont. From
     * both ends it gives the two middle values, or the same one twice for an odd number.
     */
    private static final String MEDIAN = """
        ROUND((percentile_disc(0.5) WITHIN GROUP (ORDER BY p.best)
             + percentile_disc(0.5) WITHIN GROUP (ORDER BY p.best DESC)) / 2, 2)""";

    /** @param label an expression over the table "students s" */
    private static String studentGroups(String label, String end) {
        return FACTS + """
            , per_student AS (
                SELECT student_id, bool_or(selected) AS selected, sum(accepted) AS accepted,
                    count(*) FILTER (WHERE released > 0) AS offered, max(compensation) AS best
                FROM facts GROUP BY student_id
            )
            SELECT %s AS label,
                count(*) AS students,
                count(*) FILTER (WHERE s.verification_status = 'VERIFIED') AS verified,
                count(p.student_id) AS applicants,
                count(*) FILTER (WHERE p.selected) AS selected,
                count(*) FILTER (WHERE p.accepted > 0) AS accepted,
                count(*) FILTER (WHERE CASE WHEN :fromAcceptance THEN p.accepted > 0 ELSE p.selected END) AS placed,
                count(*) FILTER (WHERE p.offered > 1) AS multiple_offers,
                count(*) FILTER (WHERE %s AND NOT %s) AS eligible_unplaced,
                %s AS placement_rate,
                max(p.best) AS highest, ROUND(avg(p.best), 2) AS average, %s AS median
            FROM students s LEFT JOIN per_student p ON p.student_id = s.id
            WHERE %s %s
            """.formatted(label, MAY_APPLY, PLACED_ANYWHERE,
                percent("count(*) FILTER (WHERE CASE WHEN :fromAcceptance THEN p.accepted > 0 ELSE p.selected END)",
                    "count(*)"),
                MEDIAN, STUDENT_FILTER, end);
    }

    static final String BRANCHES = studentGroups(BRANCH, "GROUP BY " + BRANCH + " ORDER BY 1");

    static final String COMPANIES = FACTS + """
        SELECT c.id, c.company_name,
            (SELECT count(*) FROM jobs j WHERE j.company_id = c.id AND j.status <> 'DRAFT') AS jobs,
            count(f.id) AS applications,
            count(*) FILTER (WHERE f.shortlisted) AS shortlisted,
            count(*) FILTER (WHERE f.selected) AS selected,
            COALESCE(sum(f.released), 0) AS offers_released,
            COALESCE(sum(f.accepted), 0) AS offers_accepted,
            count(DISTINCT f.student_id) FILTER (WHERE f.accepted > 0) AS students_accepted,
            %s AS selection_rate, %s AS acceptance_rate,
            max(f.compensation) AS highest, ROUND(avg(f.compensation), 2) AS average
        FROM companies c LEFT JOIN facts f ON f.company_id = c.id
        WHERE CAST(:companyId AS bigint) IS NULL OR c.id = :companyId
        GROUP BY c.id ORDER BY selected DESC, applications DESC, c.company_name, c.id
        """.formatted(percent("count(*) FILTER (WHERE f.selected)", "count(f.id)"), ACCEPTANCE_RATE);

    static final String JOBS = FACTS + """
        SELECT j.id, j.title, j.status,
            j.status = 'PUBLISHED' AND COALESCE(j.application_deadline < CAST(:now AS date), FALSE) AS expired,
            count(f.id) AS applications,
            count(f.id) FILTER (WHERE %s) AS eligible,
            count(*) FILTER (WHERE f.shortlisted) AS shortlisted,
            count(*) FILTER (WHERE f.selected) AS selected,
            COALESCE(sum(f.released), 0) AS offers_released,
            COALESCE(sum(f.accepted), 0) AS offers_accepted,
            %s AS selection_rate, %s AS acceptance_rate,
            (SELECT count(*) FROM recruitment_rounds r
             WHERE r.job_id = j.id AND r.status IN ('PUBLISHED', 'SKIPPED')) AS rounds_finished,
            (SELECT count(*) FROM recruitment_rounds r
             WHERE r.job_id = j.id AND r.status <> 'CANCELLED') AS rounds,
            (SELECT r.name FROM recruitment_rounds r WHERE r.job_id = j.id AND r.status = 'OPEN') AS open_round
        FROM jobs j
        LEFT JOIN facts f ON f.job_id = j.id
        LEFT JOIN students s ON s.id = f.student_id
        WHERE (CAST(:companyId AS bigint) IS NULL OR j.company_id = :companyId)
          AND (CAST(:jobId AS bigint) IS NULL OR j.id = :jobId)
          AND j.status <> 'DRAFT'
        GROUP BY j.id ORDER BY j.id DESC
        """.formatted(MEETS_JOB_RULES, percent("count(*) FILTER (WHERE f.selected)", "count(f.id)"), ACCEPTANCE_RATE);

    private final JdbcClient jdbc;

    public AnalyticsRepository(DataSource dataSource) {
        JdbcTemplate template = new JdbcTemplate(dataSource);
        template.setFetchSize(FETCH_SIZE);
        this.jdbc = JdbcClient.create(template);
    }

    public List<Integer> graduationYears() {
        return jdbc.sql("SELECT DISTINCT graduation_year FROM students ORDER BY 1 DESC").query(Integer.class).list();
    }

    public TpoAnalytics.Activity activity(Map<String, ?> parameters) {
        return jdbc.sql("""
            SELECT count(*) AS companies,
                count(*) FILTER (WHERE j.jobs > 0 OR d.drives > 0) AS participating_companies,
                COALESCE(sum(j.jobs), 0) AS jobs,
                COALESCE(sum(d.drives), 0) AS drives,
                COALESCE(sum(d.completed), 0) AS completed_drives
            FROM companies c
            LEFT JOIN (SELECT company_id, count(*) AS jobs FROM jobs
                       WHERE status <> 'DRAFT' GROUP BY company_id) j ON j.company_id = c.id
            LEFT JOIN (SELECT company_id, count(*) AS drives, count(*) FILTER (WHERE status = 'COMPLETED') AS completed
                       FROM placement_drives WHERE status <> 'CANCELLED' GROUP BY company_id) d ON d.company_id = c.id
            WHERE CAST(:companyId AS bigint) IS NULL OR c.id = :companyId
            """).params(parameters).query(TpoAnalytics.Activity.class).single();
    }

    public TpoAnalytics.Funnel funnel(Map<String, ?> parameters) {
        return jdbc.sql(FACTS + """
            SELECT count(*) AS applications,
                count(*) FILTER (WHERE f.shortlisted) AS shortlisted,
                count(*) FILTER (WHERE f.selected) AS selected,
                count(*) FILTER (WHERE f.released > 0) AS offered,
                count(*) FILTER (WHERE f.accepted > 0) AS accepted,
                COALESCE(sum(f.released), 0) AS offers_released,
                COALESCE(sum(f.pending), 0) AS offers_pending,
                COALESCE(sum(f.accepted), 0) AS offers_accepted,
                COALESCE(sum(f.declined), 0) AS offers_declined,
                COALESCE(sum(f.expired), 0) AS offers_expired,
                COALESCE(sum(f.revoked), 0) AS offers_revoked,
                %s AS shortlist_rate, %s AS selection_rate, %s AS acceptance_rate
            FROM facts f
            """.formatted(
                percent("count(*) FILTER (WHERE f.shortlisted)", "count(*)"),
                percent("count(*) FILTER (WHERE f.selected)", "count(*)"),
                ACCEPTANCE_RATE)).params(parameters).query(TpoAnalytics.Funnel.class).single();
    }

    public TpoAnalytics.StudentGroup students(Map<String, ?> parameters) {
        return jdbc.sql(studentGroups("'All students'", ""))
                .params(parameters).query(TpoAnalytics.StudentGroup.class).single();
    }

    public List<TpoAnalytics.StudentGroup> branches(Map<String, ?> parameters) {
        return jdbc.sql(BRANCHES).params(parameters).query(TpoAnalytics.StudentGroup.class).list();
    }

    public List<TpoAnalytics.StudentGroup> batches(Map<String, ?> parameters) {
        return jdbc.sql(studentGroups("CAST(s.graduation_year AS text)", "GROUP BY s.graduation_year ORDER BY 1"))
                .params(parameters).query(TpoAnalytics.StudentGroup.class).list();
    }

    public List<TpoAnalytics.CompanyRow> companies(Map<String, ?> parameters) {
        return jdbc.sql(COMPANIES).params(parameters).query(TpoAnalytics.CompanyRow.class).list();
    }

    /** Each event in the month in which it happened. Months without any event are included, at most the last 24. */
    public List<TpoAnalytics.Month> months(Map<String, ?> parameters) {
        return jdbc.sql(FACTS + """
            , accepted AS (
                SELECT f.student_id, o.closed_at,
                    row_number() OVER (PARTITION BY f.student_id ORDER BY o.closed_at, o.id) AS position
                FROM facts f JOIN offers o ON o.application_id = f.id AND o.status = 'ACCEPTED'
            ), events AS (
                SELECT date_trunc('month', applied_at) AS month, 'APPLIED' AS kind FROM facts WHERE applied_at IS NOT NULL
                UNION ALL
                SELECT date_trunc('month', o.released_at), 'RELEASED' FROM facts f JOIN offers o ON o.application_id = f.id
                UNION ALL
                SELECT date_trunc('month', closed_at), 'ACCEPTED' FROM accepted
                UNION ALL
                SELECT date_trunc('month', closed_at), 'STUDENT' FROM accepted WHERE position = 1
            ), span AS (SELECT min(month) AS first, max(month) AS last FROM events)
            SELECT to_char(m.month, 'YYYY-MM') AS month,
                count(*) FILTER (WHERE e.kind = 'APPLIED') AS applications,
                count(*) FILTER (WHERE e.kind = 'RELEASED') AS offers_released,
                count(*) FILTER (WHERE e.kind = 'ACCEPTED') AS offers_accepted,
                count(*) FILTER (WHERE e.kind = 'STUDENT') AS new_students
            FROM span
            CROSS JOIN LATERAL generate_series(
                GREATEST(span.first, span.last - interval '23 months'), span.last, interval '1 month') AS m(month)
            LEFT JOIN events e ON e.month = m.month
            GROUP BY m.month ORDER BY m.month
            """).params(parameters).query(TpoAnalytics.Month.class).list();
    }

    /** The newest drives first. */
    public List<TpoAnalytics.DriveRow> drives(Map<String, ?> parameters) {
        return jdbc.sql(FACTS + """
            SELECT d.id, COALESCE(d.title, c.company_name || ' drive') AS title, c.company_name, d.drive_date, d.status,
                (SELECT count(*) FROM jobs j WHERE j.drive_id = d.id AND j.status <> 'DRAFT') AS jobs,
                count(f.id) AS applications,
                count(*) FILTER (WHERE f.selected) AS selected,
                COALESCE(sum(f.accepted), 0) AS offers_accepted,
                %s AS selection_rate
            FROM placement_drives d
            JOIN companies c ON c.id = d.company_id
            LEFT JOIN facts f ON f.drive_id = d.id
            WHERE d.status <> 'CANCELLED' AND (CAST(:companyId AS bigint) IS NULL OR c.id = :companyId)
            GROUP BY d.id, c.id ORDER BY d.drive_date DESC, d.id DESC LIMIT 20
            """.formatted(percent("count(*) FILTER (WHERE f.selected)", "count(f.id)")))
                .params(parameters).query(TpoAnalytics.DriveRow.class).list();
    }

    public List<CompanyAnalytics.JobRow> jobs(Map<String, ?> parameters) {
        return jdbc.sql(JOBS).params(parameters).query(CompanyAnalytics.JobRow.class).list();
    }

    /** Only published rounds. A candidate who withdrew before the end has no final result and is left out. */
    public List<CompanyAnalytics.RoundRow> rounds(Map<String, ?> parameters) {
        return jdbc.sql(FACTS + """
            SELECT r.id, j.id AS job_id, j.title AS job_title, r.sequence_number, r.name, r.mandatory,
                count(*) AS candidates,
                count(*) FILTER (WHERE x.status = 'PASSED') AS passed,
                count(*) FILTER (WHERE x.status = 'FAILED') AS failed,
                count(*) FILTER (WHERE x.status = 'ABSENT') AS absent,
                %s AS qualification_rate, %s AS elimination_rate
            FROM facts f
            JOIN round_results x ON x.application_id = f.id AND x.status IN ('PASSED', 'FAILED', 'ABSENT')
            JOIN recruitment_rounds r ON r.id = x.round_id AND r.status = 'PUBLISHED'
            JOIN jobs j ON j.id = r.job_id
            GROUP BY r.id, j.id ORDER BY j.id DESC, r.sequence_number
            """.formatted(
                percent("count(*) FILTER (WHERE x.status = 'PASSED')", "count(*)"),
                percent("count(*) FILTER (WHERE x.status <> 'PASSED')", "count(*)")))
                .params(parameters).query(CompanyAnalytics.RoundRow.class).list();
    }

    /** Hands the rows over one after the other, so a long report never is in memory as a list. */
    public void report(Report report, Map<String, ?> parameters, ResultSetExtractor<Integer> reader) {
        jdbc.sql(report.sql).params(parameters).query(reader);
    }


    /** The names of the columns are the headings in the file. */
    public enum Report {

        STUDENT_PLACEMENTS(false, FACTS + """
            SELECT s.roll_number AS "Roll number", u.name AS "Student", u.email AS "Email",
                %s AS "Branch", s.graduation_year AS "Graduation year", s.cgpa AS "CGPA",
                c.company_name AS "Company", j.title AS "Job",
                %s AS "Newest offer", o.annual_compensation AS "Annual compensation (INR)",
                o.employment_type AS "Employment type", o.joining_date AS "Joining date",
                CASE WHEN NOT :fromAcceptance OR f.accepted > 0 THEN 'Yes' ELSE 'No' END AS "Counts as placed"
            FROM facts f
            JOIN students s ON s.id = f.student_id JOIN users u ON u.id = s.user_id
            JOIN jobs j ON j.id = f.job_id JOIN companies c ON c.id = j.company_id
            LEFT JOIN LATERAL (SELECT * FROM offers x WHERE x.application_id = f.id ORDER BY x.id DESC LIMIT 1) o ON TRUE
            WHERE f.selected
            ORDER BY s.roll_number, f.id
            """.formatted(BRANCH, offerStatus())),

        UNPLACED_STUDENTS(false, """
            SELECT s.roll_number AS "Roll number", u.name AS "Student", u.email AS "Email", s.phone_number AS "Phone",
                %s AS "Branch", s.graduation_year AS "Graduation year", s.cgpa AS "CGPA",
                s.active_backlogs AS "Active backlogs", s.verification_status AS "Profile",
                (SELECT count(*) FROM applications a WHERE a.student_id = s.id) AS "Applications",
                (SELECT count(*) FROM applications a WHERE a.student_id = s.id AND a.status = 'SELECTED') AS "Selections",
                CASE WHEN %s THEN 'Yes' ELSE 'No' END AS "Can apply under the placement policy"
            FROM students s JOIN users u ON u.id = s.user_id
            WHERE NOT %s AND %s
            ORDER BY s.roll_number
            """.formatted(BRANCH, MAY_APPLY, PLACED_ANYWHERE, STUDENT_FILTER)),

        BRANCH_PLACEMENTS(false, """
            SELECT label AS "Branch", students AS "Students", verified AS "Verified", applicants AS "Applied",
                selected AS "Selected", accepted AS "Accepted an offer", placed AS "Placed",
                placement_rate AS "Placed (%% of students)", multiple_offers AS "Several offers",
                eligible_unplaced AS "Can apply, not placed", highest AS "Highest package (INR)",
                average AS "Average package (INR)", median AS "Median package (INR)"
            FROM (%s) x ORDER BY 1
            """.formatted(BRANCHES)),

        COMPANY_RECRUITMENT(false, """
            SELECT company_name AS "Company", jobs AS "Jobs", applications AS "Applications",
                shortlisted AS "Shortlisted", selected AS "Selected", offers_released AS "Offers released",
                offers_accepted AS "Offers accepted", students_accepted AS "Students who accepted",
                selection_rate AS "Selected (%% of applications)", acceptance_rate AS "Accepted (%% of answered or expired offers)",
                highest AS "Highest accepted package (INR)", average AS "Average accepted package (INR)"
            FROM (%s) x ORDER BY 1
            """.formatted(COMPANIES)),

        JOB_STATISTICS(true, """
            SELECT x.title AS "Job", c.company_name AS "Company", x.status AS "Status", applications AS "Applications",
                eligible AS "Still meet the rules", shortlisted AS "Shortlisted", selected AS "Selected",
                offers_released AS "Offers released", offers_accepted AS "Offers accepted",
                selection_rate AS "Selected (%% of applications)", acceptance_rate AS "Accepted (%% of answered or expired offers)",
                rounds_finished AS "Rounds finished", rounds AS "Rounds"
            FROM (%s) x JOIN jobs j ON j.id = x.id JOIN companies c ON c.id = j.company_id ORDER BY x.id
            """.formatted(JOBS)),

        JOB_APPLICATIONS(true, FACTS + """
            SELECT c.company_name AS "Company", j.title AS "Job", s.roll_number AS "Roll number", u.name AS "Student",
                u.email AS "Email", %s AS "Branch", s.graduation_year AS "Graduation year", s.cgpa AS "CGPA",
                to_char(f.applied_at, 'YYYY-MM-DD HH24:MI') AS "Applied at (IST)", a.status AS "Status"
            FROM facts f JOIN applications a ON a.id = f.id
            JOIN students s ON s.id = f.student_id JOIN users u ON u.id = s.user_id
            JOIN jobs j ON j.id = f.job_id JOIN companies c ON c.id = j.company_id
            ORDER BY c.company_name, j.id, s.roll_number
            """.formatted(BRANCH)),

        /** Only published results, for the company too. The feedback is internal and never part of a report. */
        ROUND_RESULTS(true, FACTS + """
            SELECT c.company_name AS "Company", j.title AS "Job", r.sequence_number AS "Round", r.name AS "Round name",
                r.type AS "Type", CASE WHEN r.mandatory THEN 'Yes' ELSE 'No' END AS "Mandatory",
                s.roll_number AS "Roll number", u.name AS "Student", %s AS "Branch", x.status AS "Result",
                to_char(r.published_at, 'YYYY-MM-DD HH24:MI') AS "Published at (IST)"
            FROM facts f
            JOIN round_results x ON x.application_id = f.id AND x.status IN ('PASSED', 'FAILED', 'ABSENT')
            JOIN recruitment_rounds r ON r.id = x.round_id AND r.status = 'PUBLISHED'
            JOIN students s ON s.id = f.student_id JOIN users u ON u.id = s.user_id
            JOIN jobs j ON j.id = f.job_id JOIN companies c ON c.id = j.company_id
            ORDER BY c.company_name, j.id, r.sequence_number, s.roll_number
            """.formatted(BRANCH)),

        OFFERS(true, FACTS + """
            SELECT c.company_name AS "Company", o.job_title AS "Job", s.roll_number AS "Roll number", u.name AS "Student",
                %s AS "Branch", s.graduation_year AS "Graduation year", %s AS "Status",
                o.annual_compensation AS "Annual compensation (INR)", o.employment_type AS "Employment type",
                o.work_location AS "Work location", o.joining_date AS "Joining date",
                to_char(o.released_at, 'YYYY-MM-DD HH24:MI') AS "Released at (IST)",
                to_char(o.acceptance_deadline, 'YYYY-MM-DD HH24:MI') AS "Acceptance deadline (IST)",
                to_char(o.closed_at, 'YYYY-MM-DD HH24:MI') AS "Closed at (IST)"
            FROM facts f JOIN offers o ON o.application_id = f.id
            JOIN students s ON s.id = f.student_id JOIN users u ON u.id = s.user_id
            JOIN companies c ON c.id = f.company_id
            ORDER BY c.company_name, o.id
            """.formatted(BRANCH, offerStatus()));

        private final boolean forCompanies;
        private final String sql;

        Report(boolean forCompanies, String sql) {
            this.forCompanies = forCompanies;
            this.sql = sql;
        }

        public boolean isForCompanies() {
            return forCompanies;
        }

        /** The same rule as Offer.statusAt(). */
        private static String offerStatus() {
            return "CASE WHEN o.status = 'RELEASED' AND o.acceptance_deadline <= :now THEN 'EXPIRED' ELSE o.status END";
        }
    }
}
