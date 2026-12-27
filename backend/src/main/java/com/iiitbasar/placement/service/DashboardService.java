package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CompanyDashboardResponse;
import com.iiitbasar.placement.dto.DriveCounts;
import com.iiitbasar.placement.dto.OfferCounts;
import com.iiitbasar.placement.dto.StudentDashboardResponse;
import com.iiitbasar.placement.dto.StudentInterviewResponse;
import com.iiitbasar.placement.dto.TpoDashboardResponse;
import com.iiitbasar.placement.enums.BookingStatus;
import com.iiitbasar.placement.enums.PlacementStart;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.CompanyRepository;
import com.iiitbasar.placement.repository.DriveBookingRequestRepository;
import com.iiitbasar.placement.repository.DriveSlotRepository;
import com.iiitbasar.placement.repository.InterviewRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.OfferRepository;
import com.iiitbasar.placement.repository.PlacementDriveRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Counts are calculated by PostgreSQL. The only row loaded is a student's next interview. */
@Service
public class DashboardService {

    private final StudentRepository studentRepository;
    private final CompanyRepository companyRepository;
    private final PlacementDriveRepository driveRepository;
    private final DriveSlotRepository slotRepository;
    private final DriveBookingRequestRepository bookingRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final OfferRepository offerRepository;
    private final EligibilityService eligibilityService;
    private final PolicyGate policyGate;
    private final Clock clock;

    public DashboardService(
            StudentRepository studentRepository,
            CompanyRepository companyRepository,
            PlacementDriveRepository driveRepository,
            DriveSlotRepository slotRepository,
            DriveBookingRequestRepository bookingRepository,
            JobRepository jobRepository,
            ApplicationRepository applicationRepository,
            InterviewRepository interviewRepository,
            OfferRepository offerRepository,
            EligibilityService eligibilityService,
            PolicyGate policyGate,
            Clock clock) {

        this.studentRepository = studentRepository;
        this.companyRepository = companyRepository;
        this.driveRepository = driveRepository;
        this.slotRepository = slotRepository;
        this.bookingRepository = bookingRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
        this.interviewRepository = interviewRepository;
        this.offerRepository = offerRepository;
        this.eligibilityService = eligibilityService;
        this.policyGate = policyGate;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public StudentDashboardResponse getStudentDashboard(Long userId) {

        DriveCounts drives = driveRepository.countAll();
        LocalDate today = eligibilityService.today();

        StudentInterviewResponse nextInterview = interviewRepository
                .findUpcomingByStudentUser(userId, startOfToday(), Limit.of(1))
                .stream()
                .findFirst()
                .map(interview -> StudentInterviewResponse.of(interview, today))
                .orElse(null);

        return new StudentDashboardResponse(
            applicationRepository.countForStudentUser(userId),
            drives.scheduled(),
            drives.ongoing(),
            interviewRepository.countForStudentUser(userId, startOfToday()).upcoming(),
            offerRepository.countPendingForStudentUser(userId, LocalDateTime.now(clock)),
            nextInterview
        );
    }

    @Transactional(readOnly = true)
    public CompanyDashboardResponse getCompanyDashboard(Long userId) {

        return new CompanyDashboardResponse(
            jobRepository.countForCompanyUser(userId, eligibilityService.today()),
            applicationRepository.countForCompanyUser(userId),
            driveRepository.countForCompanyUser(userId),
            bookingRepository.countForCompanyUser(userId, BookingStatus.PENDING),
            interviewRepository.countForCompanyUser(userId, startOfToday())
        );
    }

    /**
     * REPEATABLE_READ gives all the queries the same snapshot, so the numbers
     * agree with each other even if data changes while they run.
     *
     * "Placed" follows the placement policy, as PlacementPolicy.isPlaced() and the analytics do.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TpoDashboardResponse getTpoDashboard() {

        long students = studentRepository.count();
        OfferCounts offers = offerRepository.countAll(LocalDateTime.now(clock));
        boolean fromAcceptance =
            policyGate.current().getPlacementStartsAt() == PlacementStart.OFFER_ACCEPTANCE;
        long placed = fromAcceptance
            ? offers.studentsWithAcceptedOffer()
            : applicationRepository.countSelectedStudents();

        return new TpoDashboardResponse(
            students,
            studentRepository.countByVerification(),
            studentRepository.countByBranch(),
            companyRepository.count(),
            driveRepository.countAll(),
            slotRepository.countAll(LocalDateTime.now(clock)),
            jobRepository.countAll(eligibilityService.today()),
            applicationRepository.countAll(),
            interviewRepository.countAll(startOfToday()),
            offers,
            fromAcceptance,
            placed,
            percentage(placed, students)
        );
    }

    /** Interviews from this moment on count as upcoming. */
    private LocalDateTime startOfToday() {
        return eligibilityService.today().atStartOfDay();
    }

    /** Covers every student profile. Null without students: nothing to divide by is not the same as 0%. */
    static BigDecimal percentage(long placed, long students) {

        if (students == 0) {
            return null;
        }

        return BigDecimal.valueOf(placed * 100)
                .divide(BigDecimal.valueOf(students), 1, RoundingMode.HALF_UP);
    }
}
