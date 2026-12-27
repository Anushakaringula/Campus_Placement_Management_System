import { Link } from 'react-router'
import { Plus } from 'lucide-react'
import { getMyCompany } from '../../api/companies'
import { getCompanyDashboard } from '../../api/dashboards'
import AsyncContent from '../../components/AsyncContent'
import PageHeader from '../../components/PageHeader'
import { buttonClass } from '../../components/buttonStyles'
import UpcomingEvents from '../../components/calendar/UpcomingEvents'
import AttentionCard from '../../components/dashboard/AttentionCard'
import CountsCard from '../../components/dashboard/CountsCard'
import KeyNumbers from '../../components/dashboard/KeyNumbers'
import { useAuth } from '../../hooks/useAuth'
import { useFetch } from '../../hooks/useFetch'
import { applicationStats } from '../../utils/applications'
import { driveStats } from '../../utils/drives'
import { plural } from '../../utils/format'
import { interviewStats } from '../../utils/interviews'
import { jobStats } from '../../utils/jobs'
import CompanyProfileMissing from './CompanyProfileMissing'

const attention = ({ jobs, applications }) => [
  applications.pending > 0 && {
    text: `${plural(applications.pending, 'new application waits', 'new applications wait')} for your first decision.`,
    to: '/company/applications',
    action: 'Review applicants',
  },
  jobs.draft > 0 && {
    text: `${plural(jobs.draft, 'job is a draft', 'jobs are drafts')}, so students cannot see ${jobs.draft === 1 ? 'it' : 'them'} yet.`,
    to: '/company/jobs',
    action: 'Finish drafts',
  },
]

const keyNumbers = ({ jobs, applications, interviews }) => [
  ['Open jobs', jobs.open, `${jobs.total} in total`],
  ['Applications', applications.total, `${applications.pending} new`],
  ['Upcoming interviews', interviews.upcoming, `${interviews.completed} completed`],
  ['Selections', applications.selected, `${applications.shortlisted} on the shortlist now`],
]

const counts = ({ jobs, applications, interviews, drives, pendingBookings }) => [
  { title: 'Your jobs', items: jobStats(jobs), to: '/company/jobs', action: 'Manage jobs' },
  { title: 'Applications', items: applicationStats(applications), to: '/company/applications', action: 'View applicants' },
  { title: 'Interviews', items: interviewStats(interviews), to: '/company/interviews', action: 'View interviews' },
  { title: 'Placement drives', items: driveStats(drives), to: '/company/drives', action: 'View drives' },
  {
    title: 'Booking requests',
    items: [['Waiting for review', pendingBookings]],
    to: '/company/slots',
    action: 'Book a drive slot',
    note: 'The placement office reviews your requests.',
  },
]

export default function CompanyDashboard() {
  const { user } = useAuth()
  const company = useFetch(getMyCompany)
  const dashboard = useFetch(getCompanyDashboard)

  if (company.error?.response?.status === 404) return <CompanyProfileMissing />

  return (
    <>
      <PageHeader
        title={`Welcome, ${user.name}`}
        tab="Dashboard"
        description={company.data?.companyName ?? 'Your jobs, applicants and campus visits.'}
        action={
          <Link to="/company/jobs/new" className={buttonClass()}>
            <Plus className="size-4" aria-hidden="true" />
            Create job
          </Link>
        }
      />
      <AsyncContent request={dashboard} label="Loading dashboard">
        {(stats) => (
          <div className="space-y-5">
            <AttentionCard items={attention(stats)} />
            <KeyNumbers items={keyNumbers(stats)} />
            <div className="grid items-start gap-5 lg:grid-cols-3">
              <div className="min-w-0 lg:col-span-2">
                <CountsCard rows={counts(stats)} />
              </div>
              <UpcomingEvents linkToCalendar />
            </div>
          </div>
        )}
      </AsyncContent>
    </>
  )
}
