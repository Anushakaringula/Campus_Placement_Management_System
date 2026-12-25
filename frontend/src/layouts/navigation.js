import { BriefcaseBusiness, Building2, CalendarClock, CalendarDays, CalendarPlus, CalendarRange, ClipboardList, FileText, LayoutDashboard, UserRound, UsersRound } from 'lucide-react'

export const NAVIGATION = {
  STUDENT: [
    { to: '/student/dashboard', label: 'Dashboard', icon: LayoutDashboard },
    { to: '/student/jobs', label: 'Available jobs', icon: BriefcaseBusiness },
    { to: '/student/drives', label: 'Placement drives', icon: CalendarDays },
    { to: '/student/applications', label: 'My applications', icon: FileText },
    { to: '/student/interviews', label: 'My interviews', icon: CalendarClock },
    { to: '/student/profile', label: 'My profile', icon: UserRound },
  ],
  COMPANY: [
    { to: '/company/dashboard', label: 'Dashboard', icon: LayoutDashboard },
    { to: '/company/jobs', label: 'My jobs', icon: BriefcaseBusiness },
    { to: '/company/slots', label: 'Book a drive slot', icon: CalendarPlus },
    { to: '/company/booking-requests', label: 'My booking requests', icon: ClipboardList },
    { to: '/company/drives', label: 'My placement drives', icon: CalendarDays },
    { to: '/company/applications', label: 'All applicants', icon: UsersRound },
    { to: '/company/interviews', label: 'My interviews', icon: CalendarClock },
    { to: '/company/profile', label: 'Company profile', icon: Building2 },
  ],
  TPO: [
    { to: '/tpo/dashboard', label: 'Dashboard', icon: LayoutDashboard },
    { to: '/tpo/students', label: 'Students', icon: UsersRound },
    { to: '/tpo/companies', label: 'Companies', icon: Building2 },
    { to: '/tpo/slots', label: 'Drive calendar', icon: CalendarRange },
    { to: '/tpo/booking-requests', label: 'Booking requests', icon: ClipboardList },
    { to: '/tpo/drives', label: 'Placement drives', icon: CalendarDays },
    { to: '/tpo/jobs', label: 'Job postings', icon: BriefcaseBusiness },
    { to: '/tpo/applications', label: 'Placement tracking', icon: FileText },
    { to: '/tpo/interviews', label: 'Interview monitoring', icon: CalendarClock },
  ],
}
