package com.iiitbasar.placement.service;

import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.entity.User;

import com.iiitbasar.placement.dto.StudentRequest;
import com.iiitbasar.placement.dto.StudentResponse;
import com.iiitbasar.placement.dto.VerifyStudentRequest;

import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.repository.UserRepository;

import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.enums.VerificationStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Optional;

@Service
public class StudentService {

    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public StudentService(
            StudentRepository studentRepository,
            UserRepository userRepository,
            Clock clock) {

        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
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

        Student student = new Student();

        student.setUser(user);

        updateFields(student, request, rollNumber);

        Student savedStudent = studentRepository.save(student);

        return toStudentResponse(savedStudent);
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

        // Locked, so the TPO cannot verify the profile halfway through this edit.
        Student student = orNotFound(
            studentRepository.findByUserIdForUpdate(userId)
        );

        String rollNumber = request.rollNumber()
                .trim()
                .toUpperCase(Locale.ROOT);

        // After verification only the phone number can change.
        if (student.getVerificationStatus() == VerificationStatus.VERIFIED
                && !hasSameAcademicDetails(
                    student,
                    rollNumber,
                    request.branch().trim(),
                    request.graduationYear(),
                    request.cgpa())) {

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

        updateFields(student, request, rollNumber);

        // Saving a returned profile sends it back for review.
        if (student.getVerificationStatus() == VerificationStatus.REJECTED) {
            student.markPending();
        }

        Student updatedStudent = studentRepository.save(student);

        return toStudentResponse(updatedStudent);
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

        if (!hasSameAcademicDetails(
                student,
                reviewed.rollNumber(),
                reviewed.branch(),
                reviewed.graduationYear(),
                reviewed.cgpa())) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "The student changed this profile after you opened it. Review it again"
            );
        }

        student.markVerified(
            userRepository.getReferenceById(tpoUserId), LocalDateTime.now(clock)
        );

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

        student.markRejected(
            userRepository.getReferenceById(tpoUserId),
            LocalDateTime.now(clock),
            reason.trim()
        );

        return toStudentResponse(student);
    }


    /** BigDecimal uses compareTo, because equals() says 8.5 and 8.50 differ. */
    private boolean hasSameAcademicDetails(
            Student student,
            String rollNumber,
            String branch,
            Integer graduationYear,
            BigDecimal cgpa) {

        return student.getRollNumber().equals(rollNumber)
                && student.getBranch().equals(branch)
                && student.getGraduationYear().equals(graduationYear)
                && student.getCgpa() != null
                && student.getCgpa().compareTo(cgpa) == 0;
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
            String rollNumber) {

        student.setRollNumber(rollNumber);
        student.setBranch(request.branch().trim());
        student.setGraduationYear(request.graduationYear());
        student.setCgpa(request.cgpa());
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
            student.getGraduationYear(),
            student.getCgpa(),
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