package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.ResumeFile;
import com.iiitbasar.placement.dto.ResumeResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Resume;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.ResumeRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.storage.FileStorage;
import com.iiitbasar.placement.storage.StoredFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * A student's resumes. Every change locks the student row first, so version numbers, the default and
 * the limit stay correct when requests overlap. Applying takes a shared lock on the same row, so
 * a resume cannot be deleted while it is being submitted.
 *
 * Files are read and written outside transactions. StoredFiles explains what happens after a failure.
 */
@Service
public class ResumeService {

    private static final Logger log = LoggerFactory.getLogger(ResumeService.class);

    private static final String FOLDER = "resumes";
    private static final int MAX_FILE_NAME = 150;

    /** Submitted resumes do not count, because the student cannot delete them. */
    static final int MAX_UNUSED = 10;

    private final ResumeRepository resumeRepository;
    private final StudentRepository studentRepository;
    private final ApplicationRepository applicationRepository;
    private final StoredFiles storedFiles;
    private final FileStorage storage;
    private final AuditService auditService;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public ResumeService(
            ResumeRepository resumeRepository,
            StudentRepository studentRepository,
            ApplicationRepository applicationRepository,
            StoredFiles storedFiles,
            FileStorage storage,
            AuditService auditService,
            PlatformTransactionManager transactionManager,
            Clock clock) {

        this.resumeRepository = resumeRepository;
        this.studentRepository = studentRepository;
        this.applicationRepository = applicationRepository;
        this.storedFiles = storedFiles;
        this.storage = storage;
        this.auditService = auditService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }


    // Student: userId always comes from the JWT

    @Transactional(readOnly = true)
    public List<ResumeResponse> getOwn(Long userId) {
        return resumeRepository.findResponses(userId);
    }

    /** Not @Transactional: two short transactions, with the slow file in between. */
    public ResumeResponse upload(Long userId, MultipartFile file, boolean makeDefault) {

        String fileName = checkedFileName(file.getOriginalFilename());
        byte[] content = read(file);
        PdfCheck.problem(content).ifPresent(ResumeService::refuse);
        String sha256 = sha256(content);

        String key = transaction.execute(status -> {
            requireAllowed(lockStudent(userId), sha256);
            return storedFiles.reserve(FOLDER, "pdf");
        });

        try {
            store(key, content);

            return transaction.execute(status ->
                save(userId, fileName, content.length, sha256, key, makeDefault)
            );
        } catch (RuntimeException e) {
            giveUp(key, e);
            throw e;
        }
    }

    @Transactional
    public ResumeResponse setDefault(Long userId, Long id) {

        Student student = lockStudent(userId);
        Resume resume = orNotFound(resumeRepository.findOwned(id, userId));

        if (!resume.isDefaultResume()) {
            resumeRepository.clearDefault(student.getId());
            resumeRepository.makeDefault(id);

            auditService.recordChange(
                userId, AuditAction.RESUME_MADE_DEFAULT, id, auditLabel(resume),
                AuditState.of("default", false), AuditState.of("default", true)
            );
        }

        return resumeRepository.getResponse(id);
    }

    @Transactional
    public void delete(Long userId, Long id) {

        Student student = lockStudent(userId);
        Resume resume = orNotFound(resumeRepository.findOwned(id, userId));

        if (resumeRepository.countApplications(id) > 0) {
            throw error(
                HttpStatus.CONFLICT,
                "This resume was submitted with an application, so it has to be kept"
            );
        }

        resumeRepository.delete(resume);
        resumeRepository.flush();

        if (resume.isDefaultResume() && resumeRepository.existsByStudent_Id(student.getId())) {
            throw error(
                HttpStatus.CONFLICT,
                "This is your default resume. Make another one the default first"
            );
        }

        storedFiles.release(resume.getStorageKey());

        auditService.recordChange(
            userId, AuditAction.RESUME_DELETED, id, auditLabel(resume),
            AuditState.of("status", "STORED"), AuditState.of("status", "DELETED")
        );
    }

    public ResumeFile openOwn(Long userId, Long id) {

        Resume resume = orNotFound(resumeRepository.findOwned(id, userId));

        return open(resume, resume.getFileName());
    }


    // Company and TPO: only as part of an application they can see

    public ResumeFile openForCompany(Long userId, Long applicationId) {
        return openSubmitted(applicationRepository.findByCompanyUser(applicationId, userId));
    }

    public ResumeFile openForTpo(Long applicationId) {
        return openSubmitted(applicationRepository.findWithDetails(applicationId));
    }

    /** The same answer for an unknown application, another company's, and one without an uploaded resume. */
    private ResumeFile openSubmitted(Optional<Application> application) {

        Application found = application
                .filter(a -> a.getResume() != null)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Resume not found"));

        return open(found.getResume(), submittedFileName(found));
    }

    /**
     * The name that companies and the TPO see. The student's own file name can be private, for
     * example "for-other-company.pdf", and a hundred files called "resume.pdf" help nobody.
     */
    static String submittedFileName(Application application) {
        return application.getResume() == null
                ? null
                : application.getStudent().getRollNumber() + "-resume.pdf";
    }


    // Uploading

    private ResumeResponse save(
            Long userId, String fileName, long size, String sha256, String key, boolean makeDefault) {

        Student student = lockStudent(userId);

        // Again, because another request could have finished in the meantime.
        requireAllowed(student, sha256);
        storedFiles.keep(key);

        boolean isDefault = makeDefault || !resumeRepository.existsByStudent_Id(student.getId());

        if (isDefault) {
            resumeRepository.clearDefault(student.getId());
        }

        Resume resume = resumeRepository.saveAndFlush(new Resume(
            student, fileName, size, sha256, key, isDefault, LocalDateTime.now(clock)
        ));

        // No file name: audit records can never be erased, and a name can be private.
        auditService.recordCreated(
            userId, AuditAction.RESUME_UPLOADED, resume.getId(), auditLabel(resume),
            AuditState.of("version", resume.getVersion())
                .with("sizeBytes", resume.getSizeBytes())
                .with("default", isDefault)
        );

        return resumeRepository.getResponse(resume.getId());
    }

    private void requireAllowed(Student student, String sha256) {

        // Also stops a repeated request after a lost answer from creating a second version.
        resumeRepository.findByStudent_IdAndSha256(student.getId(), sha256).ifPresent(same -> {
            throw error(
                HttpStatus.CONFLICT,
                "You already have this file. It is version " + same.getVersion()
            );
        });

        if (resumeRepository.countUnused(student.getId()) >= MAX_UNUSED) {
            throw error(
                HttpStatus.CONFLICT,
                "You have " + MAX_UNUSED + " resumes that no application uses. Delete one first"
            );
        }
    }

    private void store(String key, byte[] content) {
        try {
            storage.store(key, content);
        } catch (IOException e) {
            log.error("Resume file {} could not be stored: {}", key, e.getClass().getSimpleName());
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "The file could not be saved. Try again later");
        }
    }

    /** If this fails too, the file is deleted an hour later. The first error is the one to report. */
    private void giveUp(String key, RuntimeException cause) {
        try {
            storedFiles.giveUp(key);
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
        }
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw error(HttpStatus.BAD_REQUEST, "The upload was interrupted. Try again");
        }
    }

    /** Only for showing: no folders, no invisible characters, not too long. It is never used as a path. */
    static String checkedFileName(String original) {

        String name = original == null ? "" : original
                .replaceAll(".*[/\\\\]", "")
                .replaceAll("[\\p{Cntrl}\\p{Cf}\"]", "")
                .strip();

        if (!name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            refuse("Choose a PDF file");
        }

        String base = name.substring(0, name.length() - 4).strip();

        if (base.isEmpty()) {
            base = "resume";
        }

        int end = Math.min(base.length(), MAX_FILE_NAME - 4);

        // An emoji is two chars. Half of one cannot be saved.
        if (Character.isHighSurrogate(base.charAt(end - 1))) {
            end--;
        }

        return base.substring(0, end) + ".pdf";
    }

    private static void refuse(String problem) {
        throw new InvalidFieldsException(problem, Map.of("file", problem));
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }


    // Helpers

    private ResumeFile open(Resume resume, String fileName) {
        try {
            return new ResumeFile(fileName, resume.getSizeBytes(), storage.open(resume.getStorageKey()));
        } catch (NoSuchFileException e) {
            log.error("The file of resume {} is missing in the storage", resume.getId());
            throw error(HttpStatus.NOT_FOUND, "The file of this resume is missing. Tell the placement office");
        } catch (IOException e) {
            log.error("The file of resume {} cannot be read: {}", resume.getId(), e.getClass().getSimpleName());
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "The file cannot be read right now. Try again later");
        }
    }

    private Student lockStudent(Long userId) {
        return studentRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> error(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "Create your student profile before adding resumes"
                ));
    }

    private static Resume orNotFound(Optional<Resume> resume) {
        return resume.orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Resume not found"));
    }

    private static String auditLabel(Resume resume) {

        Student student = resume.getStudent();

        return student.getUser().getName() + " (" + student.getRollNumber() + "), version " + resume.getVersion();
    }

    private static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
