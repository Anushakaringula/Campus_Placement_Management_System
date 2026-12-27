package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.DriveBookingRequest;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.Offer;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.NotificationType;
import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.enums.RoundResultStatus;
import com.iiitbasar.placement.enums.VerificationStatus;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.iiitbasar.placement.service.DisplayTime.DATE;
import static com.iiitbasar.placement.service.DisplayTime.DATE_TIME;

/**
 * Who is told about an event, and in which words. Services call one method after a change has
 * succeeded. Nobody is notified about their own action.
 *
 * Meeting links, resume links and interview feedback never appear here, because the text is
 * also sent by email.
 */
@Component
public class PlacementNotifier {

    private final NotificationService notifications;
    private final StudentRepository studentRepository;
    private final ApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final EligibilityService eligibilityService;
    private final PolicyGate policyGate;

    public PlacementNotifier(
            NotificationService notifications,
            StudentRepository studentRepository,
            ApplicationRepository applicationRepository,
            UserRepository userRepository,
            EligibilityService eligibilityService,
            PolicyGate policyGate) {

        this.notifications = notifications;
        this.studentRepository = studentRepository;
        this.applicationRepository = applicationRepository;
        this.userRepository = userRepository;
        this.eligibilityService = eligibilityService;
        this.policyGate = policyGate;
    }

    // Student profiles

    /** The email has no password and no secret link, so it does not matter how late it is read. */
    public void accountsCreated(Collection<Student> students) {
        notifications.sendEach(
            NotificationType.ACCOUNT_CREATED,
            students.stream().collect(Collectors.toMap(student -> student.getUser().getId(), Student::getId)),
            "Your placement account was created",
            "The placement office created an account for this email address and filled in your academic profile. "
                + "To sign in for the first time, open \"Forgot password\", enter this email address and choose "
                + "a password with the link that you receive. Then check your profile."
        );
    }

    public void profileSubmitted(Student student) {
        toPlacementOffice(NotificationType.PROFILE_SUBMITTED, student.getId(),
            "New profile to verify: " + student.getUser().getName(),
            studentLabel(student) + " created an academic profile. It is waiting for your review.");
    }

    /** After a correction, or after adding a detail to a verified profile. */
    public void profileResubmitted(Student student) {
        toPlacementOffice(NotificationType.PROFILE_RESUBMITTED, student.getId(),
            "Profile to verify again: " + student.getUser().getName(),
            studentLabel(student) + " changed the academic profile. It is waiting for your review again.");
    }

    public void profileVerified(Student student) {
        toStudent(NotificationType.PROFILE_VERIFIED, student, student.getId(),
            "Your profile is verified",
            "The placement office verified your academic details. You can apply for jobs that you are eligible for.");
    }

    public void profileReturned(Student student) {
        toStudent(NotificationType.PROFILE_RETURNED, student, student.getId(),
            "Your profile needs a correction",
            "The placement office returned your profile. You cannot apply for jobs with it. Correct it and submit it again. "
                + "Reason: " + student.getRejectionReason());
    }

    // Jobs

    /** Only students who could apply right now, checked by the same rules as applying. */
    public void jobPublished(Job job) {

        PlacementPolicy policy = policyGate.current();
        Map<Long, PlacementStanding> standings = policyGate.allStandings();

        List<Long> eligible = studentRepository.findAllForEligibility(policy.isVerificationRequired()
                    ? List.of(VerificationStatus.VERIFIED)
                    : List.of(VerificationStatus.VERIFIED, VerificationStatus.PENDING))
                .stream()
                .filter(student -> eligibilityService.check(
                    student, job, policy,
                    standings.getOrDefault(student.getUser().getId(), PlacementStanding.NONE)
                ).eligible())
                .map(student -> student.getUser().getId())
                .toList();

        notifications.send(NotificationType.JOB_PUBLISHED, eligible, job.getId(),
            "New job: " + job.getTitle(),
            job.getCompany().getCompanyName() + " published a job that you are eligible for. Apply by "
                + DATE.format(lastDayToApply(job)) + ".");
    }

    private static LocalDate lastDayToApply(Job job) {

        LocalDate deadline = job.getApplicationDeadline();
        LocalDate drive = job.getDrive() == null ? null : job.getDrive().getRegistrationDeadline();

        return drive != null && drive.isBefore(deadline) ? drive : deadline;
    }

    // Placement policy

    /** The page explains the present rules, and what they mean for the student who opens it. */
    public void policyChanged(Collection<Long> studentUserIds) {
        notifications.send(NotificationType.POLICY_CHANGED, studentUserIds, PlacementPolicy.ID,
            "The placement policy changed",
            "The placement office changed the rules for applying and accepting offers. Your applications and "
                + "accepted offers stay as they are. Open the policy to see what applies to you now.");
    }

    // Applications

    public void applicationReceived(Application application) {
        toCompanyOf(application, NotificationType.APPLICATION_RECEIVED,
            "New application for " + application.getJob().getTitle(),
            studentName(application) + " applied for " + application.getJob().getTitle() + ".");
    }

    public void applicationChanged(Application application) {

        String job = jobAtCompany(application);

        switch (application.getStatus()) {
            case SHORTLISTED -> toStudentOf(application, NotificationType.APPLICATION_SHORTLISTED,
                "You are shortlisted", "You are shortlisted for " + job + ".");
            case SELECTED -> toStudentOf(application, NotificationType.APPLICATION_SELECTED,
                "You are selected", "Congratulations! You are selected for " + job + ".");
            case REJECTED -> toStudentOf(application, NotificationType.APPLICATION_REJECTED,
                "Application not successful", "Your application for " + job + " was not successful.");
            case WITHDRAWN -> toCompanyOf(application, NotificationType.APPLICATION_WITHDRAWN,
                "Application withdrawn",
                studentName(application) + " withdrew the application for " + application.getJob().getTitle()
                    + ". Interviews still scheduled for it are cancelled.");
            case APPLIED -> throw new IllegalArgumentException("Use applicationReceived");
        }
    }

    // Interviews

    public void interviewScheduled(Interview interview) {
        toStudentOf(interview, NotificationType.INTERVIEW_SCHEDULED,
            "Interview scheduled: " + interview.getRoundName(),
            interviewText(interview, "is on " + DATE_TIME.format(interview.getScheduledAt()))
                + " " + place(interview));
    }

    /** `previousTime` is mentioned only if the time changed, because a new venue uses this too. */
    public void interviewRescheduled(Interview interview, LocalDateTime previousTime) {

        String time = DATE_TIME.format(interview.getScheduledAt());

        toStudentOf(interview, NotificationType.INTERVIEW_RESCHEDULED,
            "Interview changed: " + interview.getRoundName(),
            interviewText(interview, interview.getScheduledAt().equals(previousTime)
                    ? "has new details. It is still on " + time
                    : "moved from " + DATE_TIME.format(previousTime) + " to " + time)
                + " " + place(interview));
    }

    /** Also for interviews that end because the company selected or rejected the student. */
    public void interviewCancelled(Interview interview) {
        toStudentOf(interview, NotificationType.INTERVIEW_CANCELLED,
            "Interview cancelled: " + interview.getRoundName(),
            interviewText(interview, "on " + DATE_TIME.format(interview.getScheduledAt()) + " is cancelled"));
    }

    private static String interviewText(Interview interview, String what) {
        return "Your " + interview.getRoundName() + " interview for "
                + jobAtCompany(interview.getApplication()) + " " + what + ".";
    }

    private static String place(Interview interview) {
        return place(interview.getMode(), interview.getVenue(), "interviews");
    }

    private static String place(InterviewMode mode, String venue, String page) {
        return switch (mode) {
            case ONLINE -> "It is online. Open your " + page + " for the meeting link.";
            case OFFLINE -> "Venue: " + venue + ".";
        };
    }

    // Recruitment rounds. All candidates get the same text, and a link to their own application.

    public void roundOpened(RecruitmentRound round, List<Application> candidates) {
        toCandidates(NotificationType.ROUND_OPENED, candidates,
            "You are invited: " + round.getName(),
            "You take part in " + round.getName() + " for " + jobAtCompany(round.getJob()) + ". "
                + schedule(round));
    }

    /** `previousTime` is mentioned only if the time changed, because a new venue uses this too. */
    public void roundChanged(RecruitmentRound round, LocalDateTime previousTime, List<Application> candidates) {

        String moved = previousTime.equals(round.getScheduledAt())
                ? " has new details. "
                : " is no longer on " + DATE_TIME.format(previousTime) + ". ";

        toCandidates(NotificationType.ROUND_CHANGED, candidates,
            "Round changed: " + round.getName(),
            round.getName() + " for " + jobAtCompany(round.getJob()) + moved + schedule(round));
    }

    /** `next` is null after the last round. Feedback and the results of others are never mentioned. */
    public void roundResultsPublished(RecruitmentRound round, RecruitmentRound next, List<RoundResult> results) {

        Map<RoundResultStatus, List<Application>> byStatus = results.stream().collect(Collectors.groupingBy(
            RoundResult::getStatus, Collectors.mapping(RoundResult::getApplication, Collectors.toList())
        ));

        String where = round.getName() + " for " + jobAtCompany(round.getJob());
        String goesOn = next == null
                ? "This was the last round. The company decides next."
                : "The next round is " + next.getName() + ".";
        String notPassed = round.isMandatory()
                ? "This round was mandatory, so your application has ended."
                : "This round was optional, so you stay in the process. " + goesOn;

        byStatus.forEach((status, candidates) -> {

            String result = switch (status) {
                case PASSED -> "You passed " + where + ". " + goesOn;
                case FAILED -> "You did not pass " + where + ". " + notPassed;
                case ABSENT -> "You were marked absent in " + where + ". " + notPassed;
                case PENDING, PRESENT -> throw new IllegalArgumentException("Not a final result: " + status);
            };

            toCandidates(NotificationType.ROUND_RESULT_PUBLISHED, candidates,
                "Result published: " + round.getName(), result);
        });
    }

    /** The company's reason is meant for the candidates, and the form says so. */
    public void roundCancelled(RecruitmentRound round, boolean replaced, List<Application> candidates) {
        toCandidates(NotificationType.ROUND_CANCELLED, candidates,
            "Round cancelled: " + round.getName(),
            round.getName() + " for " + jobAtCompany(round.getJob()) + " is cancelled. Reason: "
                + round.getCancelReason() + ". "
                + (replaced ? "It will be held again. You will be told the new date." : "It will not be repeated.")
                + " Your application continues.");
    }

    /** The reason of a correction is internal, so the student is told only the result and its effect. */
    public void roundResultCorrected(
            RecruitmentRound round, Application application, RoundResultStatus before, RoundResultStatus after,
            RoundCorrectionService.Effect effect) {

        toStudentOf(application, NotificationType.ROUND_RESULT_CORRECTED,
            "Result corrected: " + round.getName(),
            "Your result in " + round.getName() + " for " + jobAtCompany(round.getJob())
                + " was corrected from " + resultName(before) + " to " + resultName(after) + ". "
                + switch (effect) {
                    case NONE -> "This does not change your application.";
                    case ENDED -> "This round was mandatory, so your application has ended.";
                    case REOPENED -> "Your application is open again, and you continue in the process.";
                });
    }

    private static String resultName(RoundResultStatus status) {
        return switch (status) {
            case PASSED -> "passed";
            case FAILED -> "not passed";
            case ABSENT -> "absent";
            case PENDING, PRESENT -> throw new IllegalArgumentException("Not a final result: " + status);
        };
    }

    // Offers. The compensation is left out, because an email can be read by others. The page shows it.

    public void offerReleased(Offer offer) {
        toStudentOf(offer, NotificationType.OFFER_RELEASED,
            "You have an offer: " + offer.getJobTitle(),
            companyOf(offer) + " offers you the position " + offer.getJobTitle() + ". Accept or decline it before "
                + DATE_TIME.format(offer.getAcceptanceDeadline()) + ".");
    }

    /** The company's reason is meant for the student, and the form says so. */
    public void offerRevoked(Offer offer) {
        toStudentOf(offer, NotificationType.OFFER_REVOKED,
            "Offer revoked: " + offer.getJobTitle(),
            companyOf(offer) + " revoked the offer for " + offer.getJobTitle() + ". Reason: " + offer.getReason());
    }

    public void offerAccepted(Offer offer) {
        toCompanyOf(offer, NotificationType.OFFER_ACCEPTED,
            "Offer accepted: " + offer.getJobTitle(),
            studentLabel(offer.getApplication().getStudent()) + " accepted your offer for " + offer.getJobTitle() + ".");
    }

    public void offerDeclined(Offer offer) {
        toCompanyOf(offer, NotificationType.OFFER_DECLINED,
            "Offer declined: " + offer.getJobTitle(),
            studentLabel(offer.getApplication().getStudent()) + " declined your offer for " + offer.getJobTitle() + "."
                + (offer.getReason() == null ? "" : " Reason: " + offer.getReason()));
    }

    /** Nobody did this, so both sides are told. */
    public void offerExpired(Offer offer) {

        toStudentOf(offer, NotificationType.OFFER_EXPIRED,
            "Offer expired: " + offer.getJobTitle(),
            "You did not answer the offer of " + companyOf(offer) + " for " + offer.getJobTitle()
                + " before the deadline, so it has expired.");
        toCompanyOf(offer, NotificationType.OFFER_UNANSWERED,
            "Offer expired: " + offer.getJobTitle(),
            studentLabel(offer.getApplication().getStudent()) + " did not answer your offer for "
                + offer.getJobTitle() + " before the deadline.");
    }

    private void toStudentOf(Offer offer, NotificationType type, String title, String message) {
        toStudent(type, offer.getApplication().getStudent(), offer.getId(), title, message);
    }

    private void toCompanyOf(Offer offer, NotificationType type, String title, String message) {
        notifications.send(type, List.of(offer.getApplication().getJob().getCompany().getUser().getId()),
            offer.getId(), title, message);
    }

    private static String companyOf(Offer offer) {
        return offer.getApplication().getJob().getCompany().getCompanyName();
    }

    private static String schedule(RecruitmentRound round) {

        if (round.getScheduledAt() == null || round.getMode() == null) {
            return round.getType().usesInterviews()
                    ? "You will get your own interview time."
                    : "The date is not decided yet.";
        }

        return "It is on " + DATE_TIME.format(round.getScheduledAt()) + ". "
                + place(round.getMode(), round.getVenue(), "application");
    }

    // Booking requests

    public void slotRequested(DriveBookingRequest booking) {
        toPlacementOffice(NotificationType.BOOKING_REQUESTED, booking.getId(),
            "New booking request: " + booking.getDriveTitle(),
            booking.getCompany().getCompanyName() + " asked for the slot on "
                + DATE_TIME.format(booking.getRequestedStartAt()) + ".");
    }

    public void slotRequestWithdrawn(DriveBookingRequest booking) {
        toPlacementOffice(NotificationType.BOOKING_WITHDRAWN, booking.getId(),
            "Booking request cancelled: " + booking.getDriveTitle(),
            booking.getCompany().getCompanyName() + " cancelled its request for "
                + DATE_TIME.format(booking.getRequestedStartAt()) + ". The slot is available again.");
    }

    public void bookingApproved(DriveBookingRequest booking) {
        toCompany(NotificationType.BOOKING_APPROVED, booking,
            "Booking approved: " + booking.getDriveTitle(),
            "Your drive is scheduled for " + DATE_TIME.format(booking.getRequestedStartAt())
                + ". You can now add jobs to it.");
    }

    public void bookingRejected(DriveBookingRequest booking) {
        toCompany(NotificationType.BOOKING_REJECTED, booking,
            "Booking rejected: " + booking.getDriveTitle(),
            "Your request for " + DATE_TIME.format(booking.getRequestedStartAt())
                + " was rejected. Reason: " + booking.getRejectionReason());
    }

    // Placement drives

    /** Only for drives that the placement office created without a request. */
    public void driveScheduled(PlacementDrive drive) {
        toCompany(NotificationType.DRIVE_SCHEDULED, drive,
            "Placement drive scheduled",
            "The placement office scheduled " + drive.displayName() + " for "
                + DATE_TIME.format(drive.getStartAt()) + ". You can now add jobs to it.");
    }

    public void driveRescheduled(PlacementDrive drive) {

        String message = drive.displayName() + " of " + drive.getCompany().getCompanyName() + " is now on "
                + DATE_TIME.format(drive.getStartAt()) + ". Registration closes on "
                + DATE.format(drive.getRegistrationDeadline()) + ".";

        toCompany(NotificationType.DRIVE_RESCHEDULED, drive, "Placement drive rescheduled", message);
        toApplicants(NotificationType.APPLIED_DRIVE_RESCHEDULED, drive, "Placement drive rescheduled",
            message + " Your applications are not affected.");
    }

    /** One message for one edit, also if the title or the registration deadline changed with the venue. */
    public void driveVenueChanged(PlacementDrive drive, String previousVenue) {

        String change;
        if (drive.getVenue() == null) {
            change = "is now online. The previous venue was " + previousVenue;
        } else if (previousVenue == null) {
            change = "is no longer only online. The venue is " + drive.getVenue();
        } else {
            change = "has a new venue: " + drive.getVenue() + ". The previous venue was " + previousVenue;
        }

        String message = drive.displayName() + " of " + drive.getCompany().getCompanyName() + " " + change
                + ". The time is still " + DATE_TIME.format(drive.getStartAt()) + ". Registration closes on "
                + DATE.format(drive.getRegistrationDeadline()) + ".";

        toCompany(NotificationType.DRIVE_VENUE_CHANGED, drive, "Placement drive venue changed", message);
        toApplicants(NotificationType.APPLIED_DRIVE_VENUE_CHANGED, drive, "Placement drive venue changed",
            message + " Your applications are not affected.");
    }

    public void driveCancelled(PlacementDrive drive) {

        String message = drive.displayName() + " of " + drive.getCompany().getCompanyName() + " on "
                + (drive.getStartAt() == null
                    ? DATE.format(drive.getDriveDate())
                    : DATE_TIME.format(drive.getStartAt()))
                + " is cancelled.";

        toCompany(NotificationType.DRIVE_CANCELLED, drive, "Placement drive cancelled",
            message + " You can still process the applications you already have.");
        toApplicants(NotificationType.APPLIED_DRIVE_CANCELLED, drive, "Placement drive cancelled",
            message + " The company can still process your application.");
    }

    // Recipients

    private void toStudent(NotificationType type, Student student, Long resourceId, String title, String message) {
        notifications.send(type, List.of(student.getUser().getId()), resourceId, title, message);
    }

    private void toStudentOf(Application application, NotificationType type, String title, String message) {
        toStudent(type, application.getStudent(), application.getId(), title, message);
    }

    private void toStudentOf(Interview interview, NotificationType type, String title, String message) {
        toStudent(type, interview.getApplication().getStudent(), interview.getId(), title, message);
    }

    /** Everybody's link opens the own application, which shows the whole process. */
    private void toCandidates(
            NotificationType type, List<Application> applications, String title, String message) {

        notifications.sendEach(type, applications.stream().collect(Collectors.toMap(
            application -> application.getStudent().getUser().getId(), Application::getId
        )), title, message);
    }

    private void toCompanyOf(Application application, NotificationType type, String title, String message) {
        notifications.send(type, List.of(application.getJob().getCompany().getUser().getId()),
            application.getId(), title, message);
    }

    private void toCompany(NotificationType type, DriveBookingRequest booking, String title, String message) {
        notifications.send(type, List.of(booking.getCompany().getUser().getId()), booking.getId(), title, message);
    }

    private void toCompany(NotificationType type, PlacementDrive drive, String title, String message) {
        notifications.send(type, List.of(drive.getCompany().getUser().getId()), drive.getId(), title, message);
    }

    private void toPlacementOffice(NotificationType type, Long resourceId, String title, String message) {
        notifications.send(type, userRepository.findIdsByRole(Role.TPO), resourceId, title, message);
    }

    /** Students with an application that is still active, or was successful, in this drive. */
    private void toApplicants(NotificationType type, PlacementDrive drive, String title, String message) {
        notifications.send(
            type,
            applicationRepository.findUserIdsInDrive(drive.getId(), List.of(
                ApplicationStatus.APPLIED, ApplicationStatus.SHORTLISTED, ApplicationStatus.SELECTED)),
            drive.getId(), title, message
        );
    }

    private static String studentLabel(Student student) {
        return student.getUser().getName() + " (" + student.getRollNumber() + ")";
    }

    private static String studentName(Application application) {
        return application.getStudent().getUser().getName();
    }

    private static String jobAtCompany(Application application) {
        return jobAtCompany(application.getJob());
    }

    private static String jobAtCompany(Job job) {
        return job.getTitle() + " at " + job.getCompany().getCompanyName();
    }
}
