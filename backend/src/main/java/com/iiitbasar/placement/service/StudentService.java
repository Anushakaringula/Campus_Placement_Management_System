package com.iiitbasar.placement.service;

import com.iiitbasar.placement.entity.Branch;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.entity.User;

import com.iiitbasar.placement.dto.StudentRequest;
import com.iiitbasar.placement.dto.StudentResponse;
import com.iiitbasar.placement.dto.VerifyStudentRequest;

import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.repository.UserRepository;

import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.enums.VerificationStatus;

import com.iiitbasar.placement.exception.InvalidFieldsException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class StudentService {

    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final BranchService branchService;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public StudentService(
            StudentRepository studentRepository,
            UserRepository userRepository,
            BranchService branchService,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.branchService = branchService;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }

    // Create student profile

    @Transactional
    public StudentResponse createProfile(
            Long userId,
            StudentRequest request) {

        User user = userRepository.findById(userId)
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                    )
                );

        if (user.getRole() != Role.STUDENT) {

            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Only students can create student profiles"
            );
        }

        if (studentRepository.existsByUser_Id(userId)) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Student profile already exists"
            );
        }

        String rollNumber = request.rollNumber()
                .trim()
                .toUpperCase(Locale.ROOT);

        if (studentRepository.existsByRollNumber(rollNumber)) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Roll number already registered"
            );
        }

        requireCompletePairs(request);

        Student student = new Student();

        student.setUser(user);

        updateFields(student, request, rollNumber, branchService.find(request.branch(), "branch"));

        Student savedStudent = studentRepository.save(student);
        notifier.profileSubmitted(savedStudent);

        return toStudentResponse(savedStudent);
    }


    /**
     * For a row of an import that StudentImportService has checked. The profile still waits for a review,
     * like one that the student typed, and the placement office is not notified of its own import.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    Student createImported(Long tpoUserId, User user, StudentRequest request) {

        Student student = new Student();

        student.setUser(user);
        updateFields(
            student, request, request.rollNumber(), branchService.find(request.branch(), "branch")
        );
        studentRepository.save(student);

        auditService.recordCreated(
            tpoUserId, AuditAction.STUDENT_IMPORTED, student.getId(), auditLabel(student),
            AuditState.of("status", student.getVerificationStatus())
        );

        return student;
    }


    // Get own student profile

    @Transactional(readOnly = true)
    public StudentResponse getProfile(Long userId) {

        Student student = findStudent(userId);

        return toStudentResponse(student);
    }


    // Update own student profile

    @Transactional
    public StudentResponse updateProfile(
            Long userId,
            StudentRequest request) {

        requireCompletePairs(request);

        // Locked, so the TPO cannot verify the profile halfway through this edit.
        Student student = orNotFound(
            studentRepository.findByUserIdForUpdate(userId)
        );

        String rollNumber = request.rollNumber()
                .trim()
                .toUpperCase(Locale.ROOT);

        Branch branch = branchFor(student, request.branch());

        AcademicDetails saved = AcademicDetails.of(student);
        AcademicDetails wanted = AcademicDetails.of(
            request, rollNumber, branch == null ? null : branch.getCode()
        );

        boolean verified =
                student.getVerificationStatus() == VerificationStatus.VERIFIED;

        // After verification a saved value cannot change, but a missing one can be added.
        if (verified && !wanted.keepsAllOf(saved)) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Your academic details are verified and locked. "
                    + "Ask the placement office to return your profile for correction"
            );
        }

        if (studentRepository.existsByRollNumberAndIdNot(
                rollNumber, student.getId())) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Roll number already registered"
            );
        }

        updateFields(student, request, rollNumber, branch);

        // Saving a returned profile sends it back for review. So does adding a detail
        // to a verified one, because the placement office has not checked it yet.
        if (student.getVerificationStatus() == VerificationStatus.REJECTED
                || (verified && !wanted.equals(saved))) {
            VerificationStatus previous = student.getVerificationStatus();
            student.markPending();
            auditService.recordStatus(
                userId, AuditAction.STUDENT_RESUBMITTED, student.getId(), auditLabel(student),
                previous, student.getVerificationStatus()
            );
            notifier.profileResubmitted(student);
        }

        Student updatedStudent = studentRepository.save(student);

        return toStudentResponse(updatedStudent);
    }


    /** Allowed in every review state and never changes it, because nobody verifies skills. */
    @Transactional
    public StudentResponse updateSkills(Long userId, List<String> skills) {

        // Locked, so the skills cannot change while the student is applying for a job.
        Student student = orNotFound(
            studentRepository.findByUserIdForUpdate(userId)
        );

        student.setSkills(TextUtils.tidySkills(skills));

        return toStudentResponse(student);
    }


    // Get all student profiles

    @Transactional(readOnly = true)
    public List<StudentResponse> getAllStudents() {

        List<Student> students = studentRepository.findAllByOrderByIdAsc();

        List<StudentResponse> responses = new ArrayList<>();

        for (Student student : students) {

            responses.add(toStudentResponse(student));
        }

        return responses;
    }


    // TPO review

    @Transactional(readOnly = true)
    public StudentResponse getStudent(Long id) {

        return toStudentResponse(
            orNotFound(studentRepository.findById(id))
        );
    }

    @Transactional
    public StudentResponse verify(
            Long tpoUserId,
            Long id,
            VerifyStudentRequest reviewed) {

        Student student = orNotFound(studentRepository.findByIdForUpdate(id));

        if (student.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Only profiles waiting for review can be verified"
            );
        }

        // An older branch text cannot change except to a standard branch, so comparing codes is enough.
        String reviewedBranch = student.getBranch().equals(reviewed.branch())
                ? AcademicDetails.of(student).branchCode()
                : reviewed.branch();

        if (!AcademicDetails.of(reviewed, reviewedBranch)
                .equals(AcademicDetails.of(student))) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "The student changed this profile after you opened it. Review it again"
            );
        }

        student.markVerified(
            userRepository.getReferenceById(tpoUserId), LocalDateTime.now(clock)
        );

        auditService.recordStatus(
            tpoUserId, AuditAction.STUDENT_VERIFIED, id, auditLabel(student),
            VerificationStatus.PENDING, student.getVerificationStatus()
        );
        notifier.profileVerified(student);

        return toStudentResponse(student);
    }

    /** Also used to return a verified profile when the student needs to correct it. */
    @Transactional
    public StudentResponse reject(Long tpoUserId, Long id, String reason) {

        Student student = orNotFound(studentRepository.findByIdForUpdate(id));

        if (student.getVerificationStatus() == VerificationStatus.REJECTED) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This profile has already been returned to the student"
            );
        }

        AuditState before = AuditState.of("status", student.getVerificationStatus());

        student.markRejected(
            userRepository.getReferenceById(tpoUserId),
            LocalDateTime.now(clock),
            reason.trim()
        );

        auditService.recordChange(
            tpoUserId, AuditAction.STUDENT_RETURNED, id, auditLabel(student), before,
            AuditState.of("status", student.getVerificationStatus())
                .with("reason", student.getRejectionReason())
        );
        notifier.profileReturned(student);

        return toStudentResponse(student);
    }


    /** Null means that an older profile keeps its original text, which is not a standard branch. */
    private Branch branchFor(Student student, String branch) {

        if (student.getStandardBranch() == null
                && student.getBranch().equalsIgnoreCase(branch.trim())) {
            return null;
        }

        return branchService.find(branch, "branch");
    }

    private static void requireCompletePairs(StudentRequest request) {

        Map<String, String> errors = pairErrors(request);

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException("Validation failed", errors);
        }
    }

    /** Rules about two fields, which an annotation on one field cannot express. Also used by the import. */
    static Map<String, String> pairErrors(StudentRequest request) {

        Map<String, String> errors = new LinkedHashMap<>();

        if (request.preDegreeQualification() == null && request.preDegreePercentage() != null) {
            errors.put("preDegreeQualification", "Choose what this percentage is for");
        }
        if (request.preDegreeQualification() != null && request.preDegreePercentage() == null) {
            errors.put("preDegreePercentage",
                    "Add your " + request.preDegreeQualification().label() + " percentage");
        }

        if (request.activeBacklogs() == null && request.totalBacklogs() != null) {
            errors.put("activeBacklogs", "Add your active backlogs. Enter 0 if you have none");
        }
        if (request.activeBacklogs() != null && request.totalBacklogs() == null) {
            errors.put("totalBacklogs", "Add your total backlogs. Enter 0 if you never had one");
        }
        if (request.activeBacklogs() != null && request.totalBacklogs() != null
                && request.activeBacklogs() > request.totalBacklogs()) {
            errors.put("activeBacklogs",
                    "Active backlogs cannot be more than total backlogs");
        }

        return errors;
    }


    /** Academic details are left out on purpose: audit records can never be corrected or deleted. */
    private static String auditLabel(Student student) {
        return student.getUser().getName() + " (" + student.getRollNumber() + ")";
    }


    // Helper methods to find student

    private Student findStudent(Long userId) {

        return orNotFound(studentRepository.findByUser_Id(userId));
    }

    private Student orNotFound(Optional<Student> student) {

        return student.orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Student profile not found"
                    )
                );
    }


    // Helper method to update fields

    private void updateFields(
            Student student,
            StudentRequest request,
            String rollNumber,
            Branch branch) {

        student.setRollNumber(rollNumber);
        // The original text of an older profile stays until the student chooses a different branch.
        if (branch != null && !branch.getCode().equals(student.getBranch())) {
            student.setStandardBranch(branch);
        }
        student.setGraduationYear(request.graduationYear());
        student.setCgpa(request.cgpa());
        student.setDegree(request.degree());
        student.setTenthPercentage(request.tenthPercentage());
        student.setPreDegree(
            request.preDegreeQualification(), request.preDegreePercentage()
        );
        student.setBacklogs(request.activeBacklogs(), request.totalBacklogs());
        student.setPhoneNumber(request.phoneNumber());
    }


    // Convert Entity to DTO

    private StudentResponse toStudentResponse(Student student) {

        return new StudentResponse(

            student.getId(),
            student.getUser().getId(),
            student.getUser().getName(),
            student.getUser().getEmail(),
            student.getRollNumber(),
            student.getBranch(),
            student.getStandardBranch() == null
                ? null
                : student.getStandardBranch().getName(),
            student.getGraduationYear(),
            student.getCgpa(),
            student.getDegree(),
            student.getTenthPercentage(),
            student.getPreDegreeQualification(),
            student.getPreDegreePercentage(),
            student.getActiveBacklogs(),
            student.getTotalBacklogs(),
            student.getSkills().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(),
            student.getPhoneNumber(),
            student.getVerificationStatus(),
            student.getRejectionReason(),
            student.getReviewedAt(),
            student.getReviewedBy() == null
                ? null
                : student.getReviewedBy().getName()

        );
    }
}