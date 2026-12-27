import { BriefcaseBusiness, Building2, CalendarCheck2, CalendarClock, CalendarDays, CalendarPlus, CalendarRange, ChartColumn, ClipboardList, FileText, Files, Handshake, History, LayoutDashboard, ListOrdered, Scale, UserRound, UsersRound } from 'lucide-react'

/** The groups of the sidebar for each role, in the order in which the work usually happens. */
export const NAVIGATION = {
  STUDENT: [
    {
      group: 'Overview',
      links: [
        { to: '/student/dashboard', label: 'Dashboard', icon: LayoutDashboard },
        { to: '/student/calendar', label: 'Calendar', icon: CalendarCheck2 },
      ],
    },
    {
      group: 'Opportunities',
      links: [
        { to: '/student/jobs', label: 'Available jobs', icon: BriefcaseBusiness },
        { to: '/student/drives', label: 'Placement drives', icon: CalendarDays },
      ],
    },
    {
      group: 'My recruitment',
      links: [
        { to: '/student/applications', label: 'My applications', icon: FileText },
        { to: '/student/interviews', label: 'My interviews', icon: CalendarClock },
        { to: '/student/offers', label: 'My offers', icon: Handshake },
      ],
    },
    {
      group: 'My details',
      links: [
        { to: '/student/profile', label: 'My profile', icon: UserRound },
        { to: '/student/resumes', label: 'My resumes', icon: Files },
        { to: '/student/placement-policy', label: 'Placement policy', icon: Scale },
      ],
    },
  ],
  COMPANY: [
    {
      group: 'Overview',
      links: [
        { to: '/company/dashboard', label: 'Dashboard', icon: LayoutDashboard },
        { to: '/company/calendar', label: 'Calendar', icon: CalendarCheck2 },
        { to: '/company/analytics', label: 'Analytics', icon: ChartColumn },
      ],
    },
    {
      group: 'Campus visits',
      links: [
        { to: '/company/slots', label: 'Book a drive slot', icon: CalendarPlus },
        { to: '/company/booking-requests', label: 'My booking requests', icon: ClipboardList },
        { to: '/company/drives', label: 'My placement drives', icon: CalendarDays },
      ],
    },
    {
      group: 'Hiring',
      links: [
        { to: '/company/jobs', label: 'My jobs', icon: BriefcaseBusiness },
        { to: '/company/applications', label: 'All applicants', icon: UsersRound },
        { to: '/company/interviews', label: 'My interviews', icon: CalendarClock },
        { to: '/company/offers', label: 'Offers', icon: Handshake },
      ],
    },
    {
      group: 'My company',
      links: [
        { to: '/company/profile', label: 'Company profile', icon: Building2 },
      ],
    },
  ],
  TPO: [
    {
      group: 'Overview',
      links: [
        { to: '/tpo/dashboard', label: 'Dashboard', icon: LayoutDashboard },
        { to: '/tpo/calendar', label: 'Calendar', icon: CalendarCheck2 },
      ],
    },
    {
      group: 'People',
      links: [
        { to: '/tpo/students', label: 'Students', icon: UsersRound },
        { to: '/tpo/companies', label: 'Companies', icon: Building2 },
      ],
    },
    {
      group: 'Drives',
      links: [
        { to: '/tpo/slots', label: 'Drive slots', icon: CalendarRange },
        { to: '/tpo/booking-requests', label: 'Booking requests', icon: ClipboardList },
        { to: '/tpo/drives', label: 'Placement drives', icon: CalendarDays },
      ],
    },
    {
      group: 'Recruitment',
      links: [
        { to: '/tpo/jobs', label: 'Job postings', icon: BriefcaseBusiness },
        { to: '/tpo/applications', label: 'Placement tracking', icon: FileText },
        { to: '/tpo/recruitment', label: 'Recruitment progress', icon: ListOrdered },
        { to: '/tpo/interviews', label: 'Interview monitoring', icon: CalendarClock },
        { to: '/tpo/offers', label: 'Offers', icon: Handshake },
      ],
    },
    {
      group: 'Insights',
      links: [
        { to: '/tpo/analytics', label: 'Analytics and reports', icon: ChartColumn },
      ],
    },
    {
      group: 'Administration',
      links: [
        { to: '/tpo/placement-policy', label: 'Placement policies', icon: Scale },
        { to: '/tpo/audit-logs', label: 'Audit log', icon: History },
      ],
    },
  ],
}
