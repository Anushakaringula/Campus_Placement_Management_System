import { getTpoDashboard } from '../../api/dashboards'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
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
import { offerStats } from '../../utils/offers'
import { slotStats } from '../../utils/slots'

const attention = ({ verification, slots }) => [
  verification.pending > 0 && {
    text: `${plural(verification.pending, 'student profile waits', 'student profiles wait')} for your review.`,
    to: '/tpo/students?verification=PENDING',
    action: 'Review profiles',
  },
  slots.pending > 0 && {
    text: `${plural(slots.pending, 'request for a drive slot waits', 'requests for a drive slot wait')} for your answer.`,
    to: '/tpo/booking-requests?status=PENDING',
    action: 'Review requests',
  },
]

const keyNumbers = ({ totalStudents, verification, placedStudents, placementPercentage, jobs, offers }) => [
  ['Student profiles', totalStudents, `${verification.verified} verified`],
  ['Students placed', placedStudents, placementPercentage === null ? 'No profiles yet' : `${placementPercentage}% of all profiles`],
  ['Open jobs', jobs.open, `${jobs.total} in total`],
  ['Accepted offers', offers.accepted, `${offers.total} released`],
]

const counts = (stats) => [
  {
    title: 'Placements',
    items: [
      ['Selections', stats.applications.selected],
      ['Students who accepted', stats.offers.studentsWithAcceptedOffer],
    ],
    to: '/tpo/analytics',
    action: 'Open analytics',
    note: `${
      stats.placedFromAcceptance
        ? 'By the placement policy, a student counts as placed after accepting an offer.'
        : 'By the placement policy, a student counts as placed when a company selects them. Two selections of one student count as one student placed.'
    } The rate covers all student profiles, not one placement season.`,
  },
  {
    title: 'Profile verification',
    items: [
      ['Pending review', stats.verification.pending],
      ['Verified', stats.verification.verified],
      ['Returned', stats.verification.rejected],
    ],
    to: '/tpo/students',
    action: 'View students',
  },
  { title: 'Companies', items: [['Registered', stats.totalCompanies]], to: '/tpo/companies', action: 'Manage companies' },
  { title: 'Job postings', items: jobStats(stats.jobs), to: '/tpo/jobs', action: 'View job postings' },
  { title: 'Applications', items: applicationStats(stats.applications), to: '/tpo/applications', action: 'Track placements' },
  { title: 'Interviews', items: interviewStats(stats.interviews), to: '/tpo/interviews', action: 'Monitor interviews' },
  { title: 'Offers', items: offerStats(stats.offers), to: '/tpo/offers', action: 'Track offers' },
  { title: 'Drive slots', items: slotStats(stats.slots), to: '/tpo/slots', action: 'Manage slots' },
  { title: 'Placement drives', items: driveStats(stats.drives), to: '/tpo/drives', action: 'Manage drives' },
]

function Branches({ branches }) {
  return (
    <Card title="Students by branch">
      {branches.length > 0 ? (
        <ul className="-my-2 divide-y divide-slate-100">
          {branches.map(({ branch, students }) => (
            <li key={branch} className="flex justify-between gap-4 py-2 text-sm">
              <span className="min-w-0 break-words text-slate-700">{branch}</span>
              <span className="font-medium text-slate-900 tabular-nums">{students}</span>
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-sm text-slate-500">Students appear here after they create their academic profile.</p>
      )}
    </Card>
  )
}

export default function TpoDashboard() {
  const { user } = useAuth()
  const request = useFetch(getTpoDashboard)

  return (
    <>
      <PageHeader title={`Welcome, ${user.name}`} tab="Dashboard" description="What needs a decision, and where recruitment stands." />
      <AsyncContent request={request} label="Loading dashboard">
        {(stats) => (
          <div className="space-y-5">
            <AttentionCard items={attention(stats)} />
            <KeyNumbers items={keyNumbers(stats)} />
            <div className="grid items-start gap-5 lg:grid-cols-3">
              <div className="min-w-0 lg:col-span-2">
                <CountsCard rows={counts(stats)} />
              </div>
              <div className="min-w-0 space-y-5">
                <UpcomingEvents linkToCalendar />
                <Branches branches={stats.studentsByBranch} />
              </div>
            </div>
          </div>
        )}
      </AsyncContent>
    </>
  )
}
