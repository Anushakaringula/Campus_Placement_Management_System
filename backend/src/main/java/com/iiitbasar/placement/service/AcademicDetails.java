package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.StudentRequest;
import com.iiitbasar.placement.dto.VerifyStudentRequest;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.Degree;
import com.iiitbasar.placement.enums.PreDegreeQualification;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * The details that the TPO verifies. The phone number and skills are not among them.
 * equals() compares every field, so a new field is protected as soon as it is added here.
 *
 * @param branchCode null for an older profile whose branch text is not a standard branch
 */
record AcademicDetails(
    String rollNumber,
    String branchCode,
    Integer graduationYear,
    BigDecimal cgpa,
    Degree degree,
    BigDecimal tenthPercentage,
    PreDegreeQualification preDegreeQualification,
    BigDecimal preDegreePercentage,
    Integer activeBacklogs,
    Integer totalBacklogs
) {

    /** BigDecimal.equals() says 8.5 and 8.50 differ, so trailing zeros are removed first. */
    AcademicDetails {
        cgpa = normalize(cgpa);
        tenthPercentage = normalize(tenthPercentage);
        preDegreePercentage = normalize(preDegreePercentage);
    }

    static AcademicDetails of(Student student) {
        return new AcademicDetails(
            student.getRollNumber(),
            student.getStandardBranch() == null ? null : student.getStandardBranch().getCode(),
            student.getGraduationYear(),
            student.getCgpa(),
            student.getDegree(),
            student.getTenthPercentage(),
            student.getPreDegreeQualification(),
            student.getPreDegreePercentage(),
            student.getActiveBacklogs(),
            student.getTotalBacklogs()
        );
    }

    static AcademicDetails of(StudentRequest request, String rollNumber, String branchCode) {
        return new AcademicDetails(
            rollNumber,
            branchCode,
            request.graduationYear(),
            request.cgpa(),
            request.degree(),
            request.tenthPercentage(),
            request.preDegreeQualification(),
            request.preDegreePercentage(),
            request.activeBacklogs(),
            request.totalBacklogs()
        );
    }

    static AcademicDetails of(VerifyStudentRequest request, String branchCode) {
        return new AcademicDetails(
            request.rollNumber(),
            branchCode,
            request.graduationYear(),
            request.cgpa(),
            request.degree(),
            request.tenthPercentage(),
            request.preDegreeQualification(),
            request.preDegreePercentage(),
            request.activeBacklogs(),
            request.totalBacklogs()
        );
    }

    /** True if every value that is already saved stays the same. Values that were missing may be added. */
    boolean keepsAllOf(AcademicDetails saved) {
        return keeps(saved.rollNumber, rollNumber)
                && keeps(saved.branchCode, branchCode)
                && keeps(saved.graduationYear, graduationYear)
                && keeps(saved.cgpa, cgpa)
                && keeps(saved.degree, degree)
                && keeps(saved.tenthPercentage, tenthPercentage)
                && keeps(saved.preDegreeQualification, preDegreeQualification)
                && keeps(saved.preDegreePercentage, preDegreePercentage)
                && keeps(saved.activeBacklogs, activeBacklogs)
                && keeps(saved.totalBacklogs, totalBacklogs);
    }

    private static boolean keeps(Object saved, Object wanted) {
        return saved == null || Objects.equals(saved, wanted);
    }

    private static BigDecimal normalize(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros();
    }
}
