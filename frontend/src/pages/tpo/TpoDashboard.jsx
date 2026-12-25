import { Link } from 'react-router'
import { UsersRound } from 'lucide-react'
import { getTpoDashboard } from '../../api/dashboards'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import EmptyState from '../../components/EmptyState'
import PageHeader from '../../components/PageHeader'
import StatList from '../../components/StatList'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useAuth } from '../../hooks/useAuth'
import { useFetch } from '../../hooks/useFetch'
import { applicationStats } from '../../utils/applications'
import { driveStats } from '../../utils/drives'
import { interviewStats } from '../../utils/interviews'
import { slotStats } from '../../utils/slots'

function StudentSummary({ total, branches }) {
  if (total === 0) {
    return (
      <EmptyState
        icon={UsersRound}
        title="No student profiles yet"
        description="Students appear here after they create their academic profile."
      />
    )
  }

  return (
    <>
      <p className="text-2xl font-semibold text-slate-900 tabular-nums">{total}</p>
      <p className="text-sm text-slate-600">{total === 1 ? 'profile' : 'profiles'} submitted</p>
      <h3 className="mt-5 text-xs font-medium text-slate-500">By branch</h3>
      <ul className="mt-1 divide-y divide-slate-100">
        {branches.map(({ branch, students }) => (
          <li key={branch} className="flex justify-between gap-4 py-2 text-sm">
            <span className="min-w-0 break-words text-slate-700">{branch}</span>
            <span className="font-medium text-slate-900 tabular-nums">{students}</span>
          </li>
        ))}
      </ul>
    </>
  )
}

export default function TpoDashboard() {
  const { user } = useAuth()
  const request = useFetch(getTpoDashboard)

  return (
    <>
      <PageHeader
        title={`Welcome, ${user.name}`}
        description="Overview of students, companies, jobs and placements."
        action={
          <Link to="/tpo/applications" className={buttonClass()}>
            Track placements
          </Link>
        }
      />
      <AsyncContent request={request} label="Loading dashboard">
        {(stats) => (
          <div className="grid items-start gap-5 lg:grid-cols-3">
            <Card title="Student profiles" action={<TextLink to="/tpo/students" className="text-sm">View students</TextLink>}>
              <StudentSummary total={stats.totalStudents} branches={stats.studentsByBranch} />
            </Card>
            <div className="space-y-5 lg:col-span-2">
              <Card
                title="Profile verification"
                action={
                  <TextLink to="/tpo/students?verification=PENDING" className="text-sm">Review pending</TextLink>
                }
              >
                <StatList
                  items={[
                    ['Pending review', stats.verification.pending],
                    ['Verified', stats.verification.verified],
                    ['Returned', stats.verification.rejected],
                  ]}
                />
              </Card>
              <Card title="Placements">
                <StatList
                  items={[
                    ['Students placed', stats.placedStudents],
                    ['Placement rate', `${stats.placementPercentage}%`],
                    ['Offers made', stats.applications.selected],
                  ]}
                />
                <p className="mt-4 text-xs text-slate-500">
                  A student selected by two companies counts as one student placed and two offers. The rate covers all
                  student profiles, not one placement season.
                </p>
              </Card>
              <Card
                title="Applications"
                action={<TextLink to="/tpo/applications" className="text-sm">Track placements</TextLink>}
              >
                <StatList items={applicationStats(stats.applications)} />
              </Card>
              <Card title="Interviews" action={<TextLink to="/tpo/interviews" className="text-sm">Monitor interviews</TextLink>}>
                <StatList items={interviewStats(stats.interviews)} />
              </Card>
              <Card title="Placement drives" action={<TextLink to="/tpo/drives" className="text-sm">Manage drives</TextLink>}>
                <StatList items={driveStats(stats.drives)} />
              </Card>
              <Card
                title="Drive slots"
                action={
                  <TextLink to="/tpo/booking-requests?status=PENDING" className="text-sm">Review requests</TextLink>
                }
              >
                <StatList items={slotStats(stats.slots)} />
              </Card>
              <Card title="Companies" action={<TextLink to="/tpo/companies" className="text-sm">Manage companies</TextLink>}>
                <StatList items={[['Registered', stats.totalCompanies]]} />
              </Card>
              <Card title="Job postings" action={<TextLink to="/tpo/jobs" className="text-sm">View job postings</TextLink>}>
                <StatList
                  items={[
                    ['Total', stats.jobs.total],
                    ['Published', stats.jobs.open],
                    ['Draft', stats.jobs.draft],
                    ['Expired', stats.jobs.expired],
                    ['Closed', stats.jobs.closed],
                  ]}
                />
              </Card>
            </div>
          </div>
        )}
      </AsyncContent>
    </>
  )
}
