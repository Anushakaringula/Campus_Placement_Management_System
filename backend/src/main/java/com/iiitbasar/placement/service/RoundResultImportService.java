package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CsvFile;
import com.iiitbasar.placement.dto.ImportPreview;
import com.iiitbasar.placement.dto.RoundCandidateResponse;
import com.iiitbasar.placement.dto.RoundResultsRequest;
import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.ImportRowStatus;
import com.iiitbasar.placement.enums.RoundResultStatus;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.RoundResultRepository;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Attendance and results of one open round from a CSV file. This class only turns the file into the request
 * that the results page sends. RoundService checks and saves it, so the rules, the audit record and the
 * locks are the same, and the students see nothing before the company publishes the round.
 */
@Service
public class RoundResultImportService {

    /** As in RoundResultsRequest. */
    static final int MAXIMUM_ROWS = 1000;

    private static final List<String> REQUIRED = List.of("roll_number", "attendance", "result");
    private static final List<String> OPTIONAL = List.of("student_name", "feedback");
    private static final List<String> TEMPLATE =
            List.of("roll_number", "student_name", "attendance", "result", "feedback");

    /** @param item what to save. Null unless the row is valid. */
    private record Checked(RoundResultsRequest.Item item, ImportPreview.Row row) {
    }

    private final RoundSetupService setup;
    private final RoundService roundService;
    private final JobRepository jobRepository;
    private final RoundResultRepository resultRepository;
    private final Validator validator;

    public RoundResultImportService(
            RoundSetupService setup,
            RoundService roundService,
            JobRepository jobRepository,
            RoundResultRepository resultRepository,
            Validator validator) {

        this.setup = setup;
        this.roundService = roundService;
        this.jobRepository = jobRepository;
        this.resultRepository = resultRepository;
        this.validator = validator;
    }


    // userId always comes from the JWT

    /** One row for everybody still in the process, with what is recorded so far. */
    @Transactional(readOnly = true)
    public CsvFile template(Long userId, Long jobId, Long roundId) {

        RecruitmentRound round = ownRound(userId, jobId, roundId);
        // It can be downloaded before the round starts, but not before its candidates are known.
        if (round.getStatus() != RoundStatus.OPEN) {
            throw conflict("A template is available only while the round is open");
        }

        List<RoundResult> results = resultRepository.findAllWithStudents(roundId);

        return new CsvFile("round-" + roundId + "-results.csv", Csv.write(printer -> {
            Csv.row(printer, TEMPLATE.toArray());
            for (RoundResult result : results) {
                if (result.getApplication().getStatus() == ApplicationStatus.SHORTLISTED) {
                    RoundResultStatus status = result.getStatus();
                    Csv.row(printer,
                        result.getApplication().getStudent().getRollNumber(),
                        result.getApplication().getStudent().getUser().getName(),
                        status == RoundResultStatus.PENDING ? ""
                            : status == RoundResultStatus.ABSENT ? "ABSENT" : "PRESENT",
                        status == RoundResultStatus.PASSED || status == RoundResultStatus.FAILED ? status.name() : "",
                        Objects.requireNonNullElse(result.getFeedback(), ""));
                }
            }
        }));
    }

    @Transactional(readOnly = true)
    public ImportPreview preview(Long userId, Long jobId, Long roundId, MultipartFile file) {

        byte[] content = ImportFiles.read(file);
        return preview(content, check(ownRound(userId, jobId, roundId), table(content)));
    }

    @Transactional(readOnly = true)
    public CsvFile problems(Long userId, Long jobId, Long roundId, MultipartFile file) {

        byte[] content = ImportFiles.read(file);
        Csv.Table table = table(content);
        return ImportFiles.problems("round-" + roundId + "-problems.csv", table.columns(),
            preview(content, check(ownRound(userId, jobId, roundId), table)));
    }

    /** All or nothing, like saving on the page: one wrong row stops the whole file. */
    @Transactional
    public List<RoundCandidateResponse> confirm(
            Long userId, Long jobId, Long roundId, MultipartFile file, String fingerprint) {

        byte[] content = ImportFiles.read(file);
        Csv.Table table = table(content);

        // From here on nobody else can save into this round or publish it.
        setup.lockJob(userId, jobId);
        List<Checked> rows = check(RoundSetupService.find(setup.rounds(jobId), roundId), table);
        ImportPreview preview = preview(content, rows);
        ImportFiles.requireSame(preview, fingerprint);

        if (preview.invalid() + preview.duplicate() > 0) {
            throw conflict("Nothing was saved. Correct every row with a problem first");
        }
        if (preview.valid() == 0) {
            throw conflict("The file changes nothing");
        }

        return roundService.saveResults(userId, jobId, roundId, new RoundResultsRequest(
            rows.stream().map(Checked::item).filter(Objects::nonNull).toList()
        ));
    }


    // Checking

    /** 404 for a job of another company, as everywhere else. */
    private RecruitmentRound ownRound(Long userId, Long jobId, Long roundId) {

        if (jobRepository.findOwned(jobId, userId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
        }
        return RoundSetupService.find(setup.rounds(jobId), roundId);
    }

    private static Csv.Table table(byte[] content) {
        return Csv.read(content, REQUIRED, OPTIONAL, MAXIMUM_ROWS);
    }

    /** With the versions of the saved results, so a change by a colleague after the preview is noticed. */
    private static ImportPreview preview(byte[] content, List<Checked> rows) {
        return ImportFiles.preview(content, rows.stream().map(Checked::row).toList(),
            rows.stream().map(Checked::item).filter(Objects::nonNull)
                .map(item -> item.applicationId() + ":" + item.version()).collect(Collectors.joining(" ")));
    }

    private List<Checked> check(RecruitmentRound round, Csv.Table table) {

        RoundService.Recording recording = roundService.recording(round);
        Map<String, RoundResult> candidates = recording.results().values().stream().collect(Collectors.toMap(
            result -> result.getApplication().getStudent().getRollNumber().toUpperCase(Locale.ROOT),
            Function.identity()
        ));
        Map<String, List<Integer>> byRollNumber =
                ImportFiles.rowsBy(table, RoundResultImportService::rollNumber);

        return table.lines().stream().map(line -> {
            List<String> repeated = new ArrayList<>();
            ImportFiles.addRepeated(repeated, "Roll number", byRollNumber.get(rollNumber(line)), line.row());
            return check(recording, candidates.get(rollNumber(line)), line, repeated);
        }).toList();
    }

    private Checked check(
            RoundService.Recording recording, RoundResult result, Csv.Line line, List<String> repeated) {

        List<String> problems = new ArrayList<>();
        if (line.problem() != null) {
            problems.add(line.problem());
        }
        if (result == null) {
            // The same words for an unknown roll number and for a student of another round or company.
            problems.add(rollNumber(line).isEmpty()
                ? "roll_number: Roll number is required"
                : "This roll number does not take part in this round");
        } else if (!isSameName(result, line.get("student_name"))) {
            problems.add("student_name: This roll number belongs to "
                + result.getApplication().getStudent().getUser().getName() + ". Is the row shifted?");
        }

        RoundResultStatus status = status(line, problems);
        RoundResultsRequest.Item item = null;
        boolean changes = false;

        if (result != null) {
            // An empty cell never deletes what is saved.
            String feedback = TextUtils.trimToNull(line.get("feedback"));
            item = new RoundResultsRequest.Item(
                result.getApplication().getId(),
                status == null ? result.getStatus() : status,
                feedback == null ? result.getFeedback() : feedback,
                result.getVersion()
            );
            changes = item.status() != result.getStatus() || !Objects.equals(item.feedback(), result.getFeedback());

            validator.validate(item).forEach(violation ->
                problems.add(violation.getPropertyPath() + ": " + violation.getMessage()));
            String problem = changes && problems.isEmpty() ? roundService.problem(recording, item) : null;
            if (problem != null) {
                problems.add(problem);
            }
        }

        ImportRowStatus outcome = !problems.isEmpty() ? ImportRowStatus.INVALID
                : !repeated.isEmpty() ? ImportRowStatus.DUPLICATE
                : changes ? ImportRowStatus.VALID : ImportRowStatus.UNCHANGED;
        problems.addAll(repeated);

        String note = outcome == ImportRowStatus.VALID && result.getStatus() != RoundResultStatus.PENDING
                && item.status() != result.getStatus()
                ? "Replaces " + result.getStatus() : null;

        return new Checked(
            outcome == ImportRowStatus.VALID ? item : null,
            new ImportPreview.Row(line.row(), outcome, line.cells(), problems, note)
        );
    }

    /** Null if both cells are empty. Attendance and result are one value in the system. */
    private static RoundResultStatus status(Csv.Line line, List<String> problems) {

        String attendance = line.get("attendance").toUpperCase(Locale.ROOT);
        String result = line.get("result").toUpperCase(Locale.ROOT);

        if (!List.of("", "PRESENT", "ABSENT").contains(attendance)) {
            problems.add("attendance: Use PRESENT or ABSENT");
            return null;
        }
        if (!List.of("", "PASSED", "FAILED").contains(result)) {
            problems.add("result: Use PASSED or FAILED, or leave it empty");
            return null;
        }
        if (attendance.equals("ABSENT") && !result.isEmpty()) {
            problems.add("result: An absent candidate cannot have a result");
            return null;
        }
        if (attendance.isEmpty() && !result.isEmpty()) {
            problems.add("attendance: Add the attendance to this result");
            return null;
        }
        return !result.isEmpty() ? RoundResultStatus.valueOf(result)
                : attendance.isEmpty() ? null : RoundResultStatus.valueOf(attendance);
    }

    /** Sorting only some columns of a spreadsheet gives results to the wrong people. The name shows it. */
    private static boolean isSameName(RoundResult result, String name) {
        return name.isEmpty()
                || TextUtils.tidy(name).equalsIgnoreCase(
                    TextUtils.tidy(result.getApplication().getStudent().getUser().getName()));
    }

    private static String rollNumber(Csv.Line line) {
        return line.get("roll_number").toUpperCase(Locale.ROOT);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
