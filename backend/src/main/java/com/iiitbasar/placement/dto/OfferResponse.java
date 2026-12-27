package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Offer;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.EmploymentType;
import com.iiitbasar.placement.enums.OfferStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** The same for the student, the company and the TPO, because an offer has no internal notes. */
public record OfferResponse(
    Long id,
    Long applicationId,
    String companyName,
    String studentName,
    String rollNumber,
    String branch,
    String jobTitle,
    BigDecimal annualCompensation,
    EmploymentType employmentType,
    String workLocation,
    LocalDate joiningDate,
    LocalDateTime acceptanceDeadline,
    String additionalInstructions,
    OfferStatus status,
    LocalDateTime releasedAt,
    LocalDateTime closedAt,
    String reason
) {

    /** `now` decides whether an offer without an answer has expired. */
    public static OfferResponse of(Offer offer, LocalDateTime now) {

        Application application = offer.getApplication();
        Student student = application.getStudent();
        OfferStatus status = offer.statusAt(now);

        return new OfferResponse(
            offer.getId(),
            application.getId(),
            application.getJob().getCompany().getCompanyName(),
            student.getUser().getName(),
            student.getRollNumber(),
            student.getBranch(),
            offer.getJobTitle(),
            offer.getAnnualCompensation(),
            offer.getEmploymentType(),
            offer.getWorkLocation(),
            offer.getJoiningDate(),
            offer.getAcceptanceDeadline(),
            offer.getAdditionalInstructions(),
            status,
            offer.getReleasedAt(),
            status == OfferStatus.EXPIRED ? offer.getAcceptanceDeadline() : offer.getClosedAt(),
            offer.getReason()
        );
    }
}
