package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.CalendarEvent;
import com.iiitbasar.placement.enums.CalendarEventType;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Reads the entries of a calendar from the tables of the other modules, in one query for each viewer.
 * The viewers have separate queries on purpose: every part names its owner, and no parameter that
 * is missing by mistake could show the records of somebody else.
 */
@Repository
public class CalendarRepository {

    private static final String LAST_DAY = "LEAST(j.application_deadline, d.registration_deadline)";

    private static final String JOB_STATUS = """
        CASE WHEN d.status IN ('CANCELLED', 'COMPLETED') THEN 'CLOSED'
             WHEN j.status = 'PUBLISHED' AND LEAST(j.application_deadline, d.registration_deadline) < CAST(:now AS date)
             THEN 'EXPIRED' ELSE j.status END""";

    /** An old drive has only a date. */
    private static final String DRIVE_START = "COALESCE(d.start_at, CAST(d.drive_date AS timestamp))";

    /** A waiting offer whose deadline has passed is expired, as in Offer.statusAt(). Answered offers have no deadline any more. */
    private static final String OFFER_STATUS =
            "CASE WHEN o.status = 'RELEASED' AND o.acceptance_deadline > :now THEN 'RELEASED' ELSE 'EXPIRED' END";

    private static final String OPEN_OFFERS = " o.status IN ('RELEASED', 'EXPIRED') AND " + in("o.acceptance_deadline");

    private static String in(String time) {
        return time + " >= :start AND " + time + " < :end";
    }

    /** One part of a query. All parts have the same columns in the same order. */
    private static String part(
            CalendarEventType type, String id, String title, String jobTitle, String company, String student,
            String status, String start, String end, String allDay, String mode, String place,
            String jobId, String applicationId, String studentId, String placeKey, String from) {

        return """
            SELECT '%s' AS type, %s AS id, CAST(%s AS text) AS title, CAST(%s AS text) AS job_title,
                CAST(%s AS text) AS company, CAST(%s AS text) AS student, %s AS status,
                CAST(%s AS timestamp) AS start_at, CAST(%s AS timestamp) AS end_at, %s AS all_day,
                CAST(%s AS text) AS mode, CAST(%s AS text) AS place,
                CAST(%s AS bigint) AS job_id, CAST(%s AS bigint) AS application_id,
                CAST(%s AS bigint) AS student_id, CAST(%s AS text) AS place_key
            FROM %s
            """.formatted(type, id, title, jobTitle, company, student, status, start, end, allDay, mode, place,
                jobId, applicationId, studentId, placeKey, from);
    }

    private static String jobs(String status, String applicationId, String joinAndWhere) {
        return part(CalendarEventType.JOB_DEADLINE, "j.id", "j.title", "j.title", "c.company_name", "NULL", status,
            LAST_DAY, "NULL", "TRUE", "NULL", "NULL", "j.id", applicationId, "NULL", "NULL",
            "jobs j JOIN companies c ON c.id = j.company_id LEFT JOIN placement_drives d ON d.id = j.drive_id "
                + joinAndWhere + " AND " + in(LAST_DAY));
    }

    private static String drives(String applicationId, String studentId, String joinAndWhere) {
        return part(CalendarEventType.DRIVE, "d.id", "COALESCE(d.title, c.company_name || ' drive')", "NULL",
            "c.company_name", "NULL", "d.status", DRIVE_START, "d.end_at", "d.start_at IS NULL", "d.mode", "d.venue",
            "NULL", applicationId, studentId, "NULL",
            "placement_drives d JOIN companies c ON c.id = d.company_id " + joinAndWhere + " AND " + in(DRIVE_START));
    }

    private static String rounds(String applicationId, String studentId, String joinAndWhere) {
        return part(CalendarEventType.ROUND, "r.id", "r.name", "j.title", "c.company_name", "NULL", "r.status",
            "r.scheduled_at", "NULL", "FALSE", "r.mode", "r.venue", "j.id", applicationId, studentId, "NULL",
            "recruitment_rounds r JOIN jobs j ON j.id = r.job_id JOIN companies c ON c.id = j.company_id "
                + joinAndWhere + " AND r.status <> 'SKIPPED' AND " + in("r.scheduled_at"));
    }

    private static String interviews(String studentName, String where) {
        return part(CalendarEventType.INTERVIEW, "i.id", "i.round_name", "j.title", "c.company_name", studentName, "i.status",
            "i.scheduled_at", "i.scheduled_at + i.duration_minutes * interval '1 minute'", "FALSE", "i.mode", "i.venue", "j.id", "a.id", "s.id",
            "lower(COALESCE(i.venue, i.meeting_link))",
            "interviews i JOIN applications a ON a.id = i.application_id JOIN students s ON s.id = a.student_id "
                + "JOIN users u ON u.id = s.user_id JOIN jobs j ON j.id = a.job_id JOIN companies c ON c.id = j.company_id "
                + where + " AND " + in("i.scheduled_at"));
    }

    private static String offers(String studentName, String where) {
        return part(CalendarEventType.OFFER_DEADLINE, "o.id", "o.job_title", "o.job_title", "c.company_name", studentName,
            OFFER_STATUS, "o.acceptance_deadline", "NULL", "FALSE", "NULL", "NULL", "a.job_id", "a.id", "NULL", "NULL",
            "offers o JOIN applications a ON a.id = o.application_id JOIN students s ON s.id = a.student_id "
                + "JOIN users u ON u.id = s.user_id JOIN jobs j ON j.id = a.job_id JOIN companies c ON c.id = j.company_id "
                + where + " AND" + OPEN_OFFERS);
    }

    private static String slots(String title, String where) {
        return part(CalendarEventType.SLOT, "t.id", title, "NULL", "NULL", "NULL", "t.status",
            "t.start_at", "t.end_at", "FALSE", "NULL", "NULL", "NULL", "NULL", "NULL", "NULL",
            "drive_slots t " + where + " AND " + in("t.start_at"));
    }

    private static String requests(String where) {
        return part(CalendarEventType.BOOKING_REQUEST, "b.id", "b.drive_title", "NULL", "c.company_name", "NULL", "b.status",
            "b.requested_start_at", "b.requested_end_at", "FALSE", "b.mode", "NULL", "NULL", "NULL", "NULL", "NULL",
            "drive_booking_requests b JOIN companies c ON c.id = b.company_id "
                + where + " AND b.status = 'PENDING' AND " + in("b.requested_start_at"));
    }

    private static final String ORDER = " ORDER BY start_at, all_day DESC, type, id";

    /** The own applications, once for each job. */
    private static final String MINE = " a.student_id = (SELECT id FROM students WHERE user_id = :userId) ";

    private static final String STUDENT = String.join(" UNION ALL ",
        // Jobs that are open, and past deadlines only of those the student applied for.
        jobs("CASE WHEN a.id IS NOT NULL THEN 'APPLIED' ELSE 'OPEN' END", "a.id",
            "LEFT JOIN applications a ON a.job_id = j.id AND" + MINE
                + "WHERE (a.id IS NOT NULL AND j.status <> 'DRAFT' OR j.status = 'PUBLISHED' "
                + "AND (d.id IS NULL OR d.status IN ('SCHEDULED', 'ONGOING')) AND " + LAST_DAY + " >= CAST(:now AS date))"),
        // As on the drives page, plus drives that ended if the student took part in them.
        drives("x.application_id", "x.student_id", """
            LEFT JOIN (SELECT j.drive_id, min(a.id) AS application_id, min(a.student_id) AS student_id
                       FROM applications a JOIN jobs j ON j.id = a.job_id
                       WHERE a.status IN ('APPLIED', 'SHORTLISTED', 'SELECTED') AND""" + MINE + """
                       GROUP BY j.drive_id) x ON x.drive_id = d.id
            WHERE (d.status IN ('SCHEDULED', 'ONGOING') OR x.application_id IS NOT NULL)"""),
        /*
         * Rounds that are still to come only while the application is active. Afterwards only those in
         * which the student took part. With an own interview in the round, the interview is the entry.
         */
        rounds("a.id", "CASE WHEN r.status = 'OPEN' THEN a.student_id END",
            "JOIN applications a ON a.job_id = j.id AND" + MINE + """
            LEFT JOIN round_results x ON x.round_id = r.id AND x.application_id = a.id
            WHERE (r.status = 'PLANNED' AND a.status IN ('APPLIED', 'SHORTLISTED')
                   OR r.status = 'OPEN' AND a.status = 'SHORTLISTED' AND x.id IS NOT NULL
                   OR r.status IN ('PUBLISHED', 'CANCELLED') AND x.id IS NOT NULL)
              AND NOT EXISTS (SELECT 1 FROM interviews i WHERE i.round_id = r.id AND i.application_id = a.id)"""),
        interviews("NULL", "WHERE u.id = :userId"),
        offers("NULL", "WHERE u.id = :userId")) + ORDER;

    private static final String COMPANY = String.join(" UNION ALL ",
        jobs(JOB_STATUS, "NULL", "WHERE c.user_id = :userId AND j.status <> 'DRAFT'"),
        drives("NULL", "NULL", "WHERE c.user_id = :userId"),
        rounds("NULL", "NULL", "WHERE c.user_id = :userId"),
        interviews("u.name", "WHERE c.user_id = :userId"),
        offers("u.name", "WHERE c.user_id = :userId"),
        // The same slots as on the booking page. The notes of the TPO are left out.
        slots("NULL", "WHERE t.status = 'AVAILABLE' AND t.start_at > :now"),
        requests("WHERE c.user_id = :userId")) + ORDER;

    private static final String TPO_FILTER = "WHERE (CAST(:companyId AS bigint) IS NULL OR c.id = :companyId)";

    private static final String TPO = String.join(" UNION ALL ",
        jobs(JOB_STATUS, "NULL", TPO_FILTER + " AND j.status <> 'DRAFT'"),
        drives("NULL", "NULL", TPO_FILTER),
        rounds("NULL", "NULL", TPO_FILTER),
        interviews("u.name", TPO_FILTER),
        offers("u.name", TPO_FILTER),
        // A slot without a company cannot match a company. One that started without being used is of no interest.
        slots("COALESCE(t.block_reason, t.notes)", "WHERE CAST(:companyId AS bigint) IS NULL "
            + "AND (t.status = 'BLOCKED' OR t.status = 'AVAILABLE' AND t.start_at > :now)"),
        requests(TPO_FILTER)) + ORDER;

    private static final RowMapper<CalendarEvent> EVENT = (row, number) -> new CalendarEvent(
        CalendarEventType.valueOf(row.getString("type")),
        row.getLong("id"),
        row.getString("title"),
        row.getString("job_title"),
        row.getString("company"),
        row.getString("student"),
        row.getString("status"),
        row.getObject("start_at", LocalDateTime.class),
        row.getObject("end_at", LocalDateTime.class),
        row.getBoolean("all_day"),
        row.getString("mode"),
        row.getString("place"),
        row.getObject("job_id", Long.class),
        row.getObject("application_id", Long.class),
        List.of(),
        row.getObject("student_id", Long.class),
        row.getString("place_key")
    );

    private final JdbcClient jdbc;

    public CalendarRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** From `start` until just before `end`. */
    public List<CalendarEvent> forStudent(Long userId, LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        return jdbc.sql(STUDENT).param("userId", userId)
                .param("start", start).param("end", end).param("now", now).query(EVENT).list();
    }

    public List<CalendarEvent> forCompany(Long userId, LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        return jdbc.sql(COMPANY).param("userId", userId)
                .param("start", start).param("end", end).param("now", now).query(EVENT).list();
    }

    /** @param companyId null for every company */
    public List<CalendarEvent> forTpo(Long companyId, LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        return jdbc.sql(TPO).param("companyId", companyId)
                .param("start", start).param("end", end).param("now", now).query(EVENT).list();
    }
}
