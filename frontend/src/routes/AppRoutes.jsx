import { Route, Routes } from 'react-router'
import DashboardLayout from '../layouts/DashboardLayout'
import LandingPage from '../pages/LandingPage'
import NotFoundPage from '../pages/NotFoundPage'
import UnauthorizedPage from '../pages/UnauthorizedPage'
import ForgotPasswordPage from '../pages/auth/ForgotPasswordPage'
import LoginPage from '../pages/auth/LoginPage'
import RegisterPage from '../pages/auth/RegisterPage'
import ResetPasswordPage from '../pages/auth/ResetPasswordPage'
import ApplicantDetailsPage from '../pages/company/ApplicantDetailsPage'
import BookSlotPage from '../pages/company/BookSlotPage'
import CompanyApplicationsPage from '../pages/company/ApplicationsPage'
import CompanyBookingDetailsPage from '../pages/company/CompanyBookingDetailsPage'
import CompanyBookingsPage from '../pages/company/CompanyBookingsPage'
import CompanyDashboard from '../pages/company/CompanyDashboard'
import CompanyDriveDetailsPage from '../pages/company/CompanyDriveDetailsPage'
import CompanyDrivesPage from '../pages/company/CompanyDrivesPage'
import CompanyInterviewsPage from '../pages/company/CompanyInterviewsPage'
import CompanyJobDetailsPage from '../pages/company/CompanyJobDetailsPage'
import CompanyJobsPage from '../pages/company/CompanyJobsPage'
import CompanyProfilePage from '../pages/company/CompanyProfilePage'
import CompanySlotsPage from '../pages/company/CompanySlotsPage'
import CreateJobPage from '../pages/company/CreateJobPage'
import EditJobPage from '../pages/company/EditJobPage'
import JobApplicantsPage from '../pages/company/JobApplicantsPage'
import RescheduleInterviewPage from '../pages/company/RescheduleInterviewPage'
import ScheduleInterviewPage from '../pages/company/ScheduleInterviewPage'
import StudentApplicationDetailsPage from '../pages/student/ApplicationDetailsPage'
import StudentApplicationsPage from '../pages/student/ApplicationsPage'
import StudentDriveDetailsPage from '../pages/student/DriveDetailsPage'
import StudentDrivesPage from '../pages/student/DrivesPage'
import StudentInterviewsPage from '../pages/student/InterviewsPage'
import JobDetailsPage from '../pages/student/JobDetailsPage'
import JobsPage from '../pages/student/JobsPage'
import StudentDashboard from '../pages/student/StudentDashboard'
import StudentProfilePage from '../pages/student/StudentProfilePage'
import TpoApplicationDetailsPage from '../pages/tpo/ApplicationDetailsPage'
import TpoApplicationsPage from '../pages/tpo/ApplicationsPage'
import BookingRequestDetailsPage from '../pages/tpo/BookingRequestDetailsPage'
import BookingRequestsPage from '../pages/tpo/BookingRequestsPage'
import CompaniesPage from '../pages/tpo/CompaniesPage'
import CompanyDetailsPage from '../pages/tpo/CompanyDetailsPage'
import CreateCompanyPage from '../pages/tpo/CreateCompanyPage'
import CreateDrivePage from '../pages/tpo/CreateDrivePage'
import CreateSlotPage from '../pages/tpo/CreateSlotPage'
import TpoDriveDetailsPage from '../pages/tpo/DriveDetailsPage'
import TpoDrivesPage from '../pages/tpo/DrivesPage'
import EditDrivePage from '../pages/tpo/EditDrivePage'
import EditSlotPage from '../pages/tpo/EditSlotPage'
import TpoInterviewsPage from '../pages/tpo/InterviewsPage'
import JobPostingsPage from '../pages/tpo/JobPostingsPage'
import RescheduleDrivePage from '../pages/tpo/RescheduleDrivePage'
import SlotDetailsPage from '../pages/tpo/SlotDetailsPage'
import SlotsPage from '../pages/tpo/SlotsPage'
import StudentDetailsPage from '../pages/tpo/StudentDetailsPage'
import StudentsPage from '../pages/tpo/StudentsPage'
import TpoDashboard from '../pages/tpo/TpoDashboard'
import { ROLES } from '../utils/roles'
import { GuestRoute, ProtectedRoute, RoleRoute } from './guards'

export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<LandingPage />} />
      <Route path="/unauthorized" element={<UnauthorizedPage />} />

      <Route element={<GuestRoute />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      </Route>

      {/* Not a guest route: a link from an email must work even if this browser is signed in. */}
      <Route path="/reset-password" element={<ResetPasswordPage />} />

      <Route element={<ProtectedRoute />}>
        <Route element={<RoleRoute role={ROLES.STUDENT} />}>
          <Route element={<DashboardLayout />}>
            <Route path="/student/dashboard" element={<StudentDashboard />} />
            <Route path="/student/profile" element={<StudentProfilePage />} />
            <Route path="/student/jobs" element={<JobsPage />} />
            <Route path="/student/jobs/:id" element={<JobDetailsPage />} />
            <Route path="/student/drives" element={<StudentDrivesPage />} />
            <Route path="/student/drives/:id" element={<StudentDriveDetailsPage />} />
            <Route path="/student/applications" element={<StudentApplicationsPage />} />
            <Route path="/student/applications/:id" element={<StudentApplicationDetailsPage />} />
            <Route path="/student/interviews" element={<StudentInterviewsPage />} />
          </Route>
        </Route>

        <Route element={<RoleRoute role={ROLES.COMPANY} />}>
          <Route element={<DashboardLayout />}>
            <Route path="/company/dashboard" element={<CompanyDashboard />} />
            <Route path="/company/profile" element={<CompanyProfilePage />} />
            <Route path="/company/jobs" element={<CompanyJobsPage />} />
            <Route path="/company/jobs/new" element={<CreateJobPage />} />
            <Route path="/company/jobs/:id" element={<CompanyJobDetailsPage />} />
            <Route path="/company/jobs/:id/edit" element={<EditJobPage />} />
            <Route path="/company/jobs/:id/applicants" element={<JobApplicantsPage />} />
            <Route path="/company/slots" element={<CompanySlotsPage />} />
            <Route path="/company/slots/:id/book" element={<BookSlotPage />} />
            <Route path="/company/booking-requests" element={<CompanyBookingsPage />} />
            <Route path="/company/booking-requests/:id" element={<CompanyBookingDetailsPage />} />
            <Route path="/company/drives" element={<CompanyDrivesPage />} />
            <Route path="/company/drives/:id" element={<CompanyDriveDetailsPage />} />
            <Route path="/company/applications" element={<CompanyApplicationsPage />} />
            <Route path="/company/applications/:id" element={<ApplicantDetailsPage />} />
            <Route path="/company/applications/:id/interviews/new" element={<ScheduleInterviewPage />} />
            <Route path="/company/interviews" element={<CompanyInterviewsPage />} />
            <Route path="/company/interviews/:id/edit" element={<RescheduleInterviewPage />} />
          </Route>
        </Route>

        <Route element={<RoleRoute role={ROLES.TPO} />}>
          <Route element={<DashboardLayout />}>
            <Route path="/tpo/dashboard" element={<TpoDashboard />} />
            <Route path="/tpo/students" element={<StudentsPage />} />
            <Route path="/tpo/students/:id" element={<StudentDetailsPage />} />
            <Route path="/tpo/companies" element={<CompaniesPage />} />
            <Route path="/tpo/companies/new" element={<CreateCompanyPage />} />
            <Route path="/tpo/companies/:id" element={<CompanyDetailsPage />} />
            <Route path="/tpo/slots" element={<SlotsPage />} />
            <Route path="/tpo/slots/new" element={<CreateSlotPage />} />
            <Route path="/tpo/slots/:id" element={<SlotDetailsPage />} />
            <Route path="/tpo/slots/:id/edit" element={<EditSlotPage />} />
            <Route path="/tpo/booking-requests" element={<BookingRequestsPage />} />
            <Route path="/tpo/booking-requests/:id" element={<BookingRequestDetailsPage />} />
            <Route path="/tpo/drives" element={<TpoDrivesPage />} />
            <Route path="/tpo/drives/new" element={<CreateDrivePage />} />
            <Route path="/tpo/drives/:id" element={<TpoDriveDetailsPage />} />
            <Route path="/tpo/drives/:id/edit" element={<EditDrivePage />} />
            <Route path="/tpo/drives/:id/reschedule" element={<RescheduleDrivePage />} />
            <Route path="/tpo/jobs" element={<JobPostingsPage />} />
            <Route path="/tpo/applications" element={<TpoApplicationsPage />} />
            <Route path="/tpo/applications/:id" element={<TpoApplicationDetailsPage />} />
            <Route path="/tpo/interviews" element={<TpoInterviewsPage />} />
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}
