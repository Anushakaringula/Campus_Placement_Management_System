package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CsvFile;
import com.iiitbasar.placement.dto.ImportPreview;
import com.iiitbasar.placement.dto.ImportResult;
import com.iiitbasar.placement.dto.StudentRequest;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.Degree;
import com.iiitbasar.placement.enums.ImportRowStatus;
import com.iiitbasar.placement.enums.PreDegreeQualification;
import com.iiitbasar.placement.repository.BranchRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.repository.UserRepository;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The placement office creates accounts and academic profiles of many students from a CSV file.
 *
 * It only creates. An email address or roll number that already exists is reported and left alone, so an
 * import can never change a profile, verified or not. The valid rows are saved together or not at all.
 */
@Service
public class StudentImportService {

    /** One email per student, and the mail account has a daily limit. */
    static final int MAXIMUM_ROWS = 500;

    private static final List<String> REQUIRED =
            List.of("name", "email", "roll_number", "branch", "graduation_year", "cgpa");
    private static final List<String> OPTIONAL =
            List.of("degree", "tenth_percentage", "pre_degree_qualification", "pre_degree_percentage",
                "active_backlogs", "total_backlogs", "phone_number");

    private static final List<List<String>> SAMPLES = List.of(
        List.of("Sample Student One", "sample.one@example.com", "SAMPLE001", "CSE", "2027", "8.45",
            "BTECH", "92.50", "PUC", "90.00", "0", "0", "9876543210"),
        List.of("Student Two, Sample", "sample.two@example.com", "SAMPLE002", "ECE", "2027", "7.90",
            "", "", "", "", "", "", "")
    );
    private static final Set<String> SAMPLE_EMAILS =
            SAMPLES.stream().map(sample -> sample.get(1)).collect(Collectors.toSet());

    /** The same limits as in RegisterRequest, which also needs a password. */
    record Account(
        @NotBlank(message = "Name is required")
        @Size(max = 100)
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email address")
        @Size(max = 150)
        String email
    ) {
    }

    private record Checked(Account account, StudentRequest profile, ImportPreview.Row row) {
    }

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final BranchRepository branchRepository;
    private final UserService userService;
    private final StudentService studentService;
    private final PlacementNotifier notifier;
    private final Validator validator;

    public StudentImportService(
            UserRepository userRepository,
            StudentRepository studentRepository,
            BranchRepository branchRepository,
            UserService userService,
            StudentService studentService,
            PlacementNotifier notifier,
            Validator validator) {

        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.branchRepository = branchRepository;
        this.userService = userService;
        this.studentService = studentService;
        this.notifier = notifier;
        this.validator = validator;
    }

    /** The headings with two sample rows. The import refuses the samples if they are left in the file. */
    public CsvFile template() {

        return new CsvFile("student-import-template.csv", Csv.write(printer -> {
            Csv.row(printer, columns().toArray());
            for (List<String> sample : SAMPLES) {
                Csv.row(printer, sample.toArray());
            }
        }));
    }

    @Transactional(readOnly = true)
    public ImportPreview preview(MultipartFile file) {
        byte[] content = ImportFiles.read(file);
        return preview(content, check(table(content)));
    }

    @Transactional(readOnly = true)
    public CsvFile problems(MultipartFile file) {
        byte[] content = ImportFiles.read(file);
        Csv.Table table = table(content);
        return ImportFiles.problems("student-import-problems.csv", table.columns(), preview(content, check(table)));
    }

    /** Saves the valid rows if they are still the ones in the preview. The others are skipped. */
    @Transactional
    public ImportResult confirm(Long tpoUserId, MultipartFile file, String fingerprint) {

        byte[] content = ImportFiles.read(file);
        Csv.Table table = table(content);

        // Read after the lock, so the students of an import that just finished are seen as duplicates.
        studentRepository.lockImports();
        List<Checked> rows = check(table);
        ImportFiles.requireSame(preview(content, rows), fingerprint);

        List<Checked> valid = rows.stream().filter(row -> row.row().status() == ImportRowStatus.VALID).toList();
        if (valid.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The file has no row that can be imported");
        }

        // Somebody can still register with one of the addresses meanwhile. The unique constraint
        // then refuses it, the answer is a 409 and no row is saved.
        List<Student> students = new ArrayList<>();
        for (Checked row : valid) {
            students.add(studentService.createImported(
                tpoUserId,
                userService.createAccountWithoutPassword(row.account().name(), row.account().email()),
                row.profile()
            ));
        }
        notifier.accountsCreated(students);

        return new ImportResult(valid.size(), rows.size() - valid.size());
    }


    // Checking

    private static List<String> columns() {
        List<String> all = new ArrayList<>(REQUIRED);
        all.addAll(OPTIONAL);
        return all;
    }

    private static Csv.Table table(byte[] content) {
        return Csv.read(content, REQUIRED, OPTIONAL, MAXIMUM_ROWS);
    }

    private static ImportPreview preview(byte[] content, List<Checked> rows) {
        return ImportFiles.preview(content, rows.stream().map(Checked::row).toList(), "");
    }

    private List<Checked> check(Csv.Table table) {

        // The existing records are read with two queries, not with two per row.
        Map<String, List<Integer>> byEmail = ImportFiles.rowsBy(table, StudentImportService::email);
        Map<String, List<Integer>> byRollNumber = ImportFiles.rowsBy(table, StudentImportService::rollNumber);
        Set<String> usedEmails = userRepository.findExistingEmails(byEmail.keySet());
        Set<String> usedRollNumbers = studentRepository.findExistingRollNumbers(byRollNumber.keySet());
        List<String> branches = branchRepository.findAllByOrderByName().stream()
                .map(branch -> branch.getCode()).sorted().toList();

        return table.lines().stream().map(line -> {

            Map<String, String> problems = new LinkedHashMap<>();
            if (line.problem() != null) {
                problems.put("", line.problem());
            }

            Account account = new Account(TextUtils.trimToNull(TextUtils.tidy(line.get("name"))), TextUtils.trimToNull(email(line)));
            StudentRequest profile = profile(line, branches, problems);

            validator.validate(account).forEach(violation ->
                problems.putIfAbsent(column(violation.getPropertyPath().toString()), violation.getMessage()));
            validator.validate(profile).forEach(violation ->
                problems.putIfAbsent(column(violation.getPropertyPath().toString()), violation.getMessage()));
            StudentService.pairErrors(profile).forEach((field, message) ->
                problems.putIfAbsent(column(field), message));

            List<String> texts = new ArrayList<>();
            problems.forEach((column, message) -> texts.add(column.isEmpty() ? message : column + ": " + message));
            if (SAMPLE_EMAILS.contains(email(line))) {
                texts.add("This is a sample row of the template. Delete it");
            }

            List<String> duplicates = new ArrayList<>();
            ImportFiles.addRepeated(duplicates, "Email", byEmail.get(email(line)), line.row());
            ImportFiles.addRepeated(duplicates, "Roll number", byRollNumber.get(rollNumber(line)), line.row());
            if (usedEmails.contains(email(line))) {
                duplicates.add("An account with this email address already exists. It stays as it is");
            }
            if (usedRollNumbers.contains(rollNumber(line))) {
                duplicates.add("A profile with this roll number already exists. It stays as it is");
            }

            ImportRowStatus status = !texts.isEmpty() ? ImportRowStatus.INVALID
                    : !duplicates.isEmpty() ? ImportRowStatus.DUPLICATE
                    : ImportRowStatus.VALID;
            texts.addAll(duplicates);

            return new Checked(account, profile, new ImportPreview.Row(line.row(), status, line.cells(), texts, null));
        }).toList();
    }

    /** Turns the cells into the same request that the student's own form sends. */
    private static StudentRequest profile(Csv.Line line, List<String> branches, Map<String, String> problems) {

        String branch = TextUtils.trimToNull(line.get("branch").toUpperCase(Locale.ROOT));
        if (branch != null && !branches.contains(branch)) {
            problems.put("branch", "Use one of " + String.join(", ", branches));
        }

        return new StudentRequest(
            TextUtils.trimToNull(rollNumber(line)),
            branch,
            integer(line, "graduation_year", problems),
            decimal(line, "cgpa", problems),
            choice(line, "degree", Degree.values(), problems),
            decimal(line, "tenth_percentage", problems),
            choice(line, "pre_degree_qualification", PreDegreeQualification.values(), problems),
            decimal(line, "pre_degree_percentage", problems),
            integer(line, "active_backlogs", problems),
            integer(line, "total_backlogs", problems),
            TextUtils.trimToNull(line.get("phone_number"))
        );
    }

    private static Integer integer(Csv.Line line, String column, Map<String, String> problems) {
        String text = line.get(column);
        if (text.matches("-?\\d{1,9}")) {
            return Integer.valueOf(text);
        }
        if (!text.isEmpty()) {
            problems.put(column, "Enter a whole number");
        }
        return null;
    }

    /** Short plain numbers only. "1e999999999" is a valid BigDecimal and would use all the memory. */
    private static BigDecimal decimal(Csv.Line line, String column, Map<String, String> problems) {
        String text = line.get(column);
        if (text.matches("-?\\d{1,9}(\\.\\d{1,9})?")) {
            return new BigDecimal(text);
        }
        if (!text.isEmpty()) {
            problems.put(column, "Enter a number, such as 8.45");
        }
        return null;
    }

    /** "B.Tech" and "btech" both mean BTECH. */
    private static <E extends Enum<E>> E choice(
            Csv.Line line, String column, E[] values, Map<String, String> problems) {

        String text = line.get(column).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        for (E value : values) {
            if (value.name().equals(text)) {
                return value;
            }
        }
        if (!line.get(column).isEmpty()) {
            problems.put(column, "Use one of "
                + Arrays.stream(values).map(Enum::name).collect(Collectors.joining(", ")));
        }
        return null;
    }

    private static String email(Csv.Line line) {
        return UserService.normalizeEmail(line.get("email"));
    }

    private static String rollNumber(Csv.Line line) {
        return line.get("roll_number").toUpperCase(Locale.ROOT);
    }

    /** "rollNumber" is the column "roll_number". */
    private static String column(String field) {
        return field.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
    }
}
