import { Link } from 'react-router'
import { UserRoundPlus } from 'lucide-react'
import { getStudentDashboard } from '../../api/dashboards'
import { getOpenJobs } from '../../api/jobs'
import { getMyProfile } from '../../api/students'
import AsyncContent from '../../components/AsyncContent'
import Badge from '../../components/Badge'
import Card from '../../components/Card'
import DetailList from '../../components/DetailList'
import EmptyState from '../../components/EmptyState'
import InterviewPlace from '../../components/InterviewPlace'
import ErrorState from '../../components/ErrorState'
import PageHeader from '../../components/PageHeader'
import PageLoader from '../../components/PageLoader'
import StatList from '../../components/StatList'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useAuth } from '../../hooks/useAuth'
import { useFetch } from '../../hooks/useFetch'
import { applicationStats } from '../../utils/applications'
import { getErrorMessage } from '../../utils/errors'
import { formatDateTime } from '../../utils/format'
import { formatCgpa, getProfileCompletion } from '../../utils/profile'
import VerificationNotice from './VerificationNotice'

function CompletionCard({ profile }) {
  const { completed, total, percent, missing } = getProfileCompletion(profile)
  const done = completed === total

  return (
    <Card
      title="Profile completion"
      action={<Badge tone={done ? 'success' : 'warning'}>{done ? 'Complete' : 'Incomplete'}</Badge>}
    >
      <p className="text-2xl font-semibold text-slate-900 tabular-nums">{percent}%</p>
      <div
        role="progressbar"
        aria-label="Profile completion"
        aria-valuenow={percent}
        aria-valuemin={0}
        aria-valuemax={100}
        className="mt-3 h-2 overflow-hidden rounded-full bg-slate-100"
      >
        <div className="h-full rounded-full bg-navy-700" style={{ width: `${percent}%` }} />
      </div>
      <p className="mt-3 text-sm text-slate-600">
        {done ? `All ${total} details are saved.` : `Still needed: ${missing.join(', ')}.`}
      </p>
    </Card>
  )
}

export default function StudentDashboard() {
  const { user } = useAuth()
  const { status, data: profile, error, reload } = useFetch(getMyProfile)
  const jobs = useFetch(getOpenJobs)
  const dashboard = useFetch(getStudentDashboard)

  return (
    <>
      <PageHeader
        title={`Welcome, ${user.name}`}
        description="Keep your academic details up to date for recruitment."
        action={
          profile && (
            <Link to="/student/profile" className={buttonClass('secondary')}>
              Manage profile
            </Link>
          )
        }
      />

      {status === 'loading' && <PageLoader label="Loading your profile" />}
      {status === 'error' && <ErrorState message={getErrorMessage(error)} onRetry={reload} />}
      {status === 'success' && (
        <div className="grid items-start gap-5 lg:grid-cols-3">
          <div className="space-y-5">
            <CompletionCard profile={profile} />
            {profile && (
              <Card title="Verification" action={<TextLink to="/student/profile" className="text-sm">View profile</TextLink>}>
                <VerificationNotice profile={profile} />
              </Card>
            )}
          </div>
          <div className="space-y-5 lg:col-span-2">
            <Card title="Academic profile">
              {profile ? (
                <DetailList
                  items={[
                    ['Roll number', profile.rollNumber],
                    ['Branch', profile.branch],
                    ['Graduation year', profile.graduationYear],
                    ['CGPA', formatCgpa(profile.cgpa)],
                  ]}
                />
              ) : (
                <EmptyState
                  icon={UserRoundPlus}
                  title="You have not created a profile yet"
                  description="Add your roll number, branch, graduation year and CGPA so the placement office can see you."
                  action={
                    <Link to="/student/profile" className={buttonClass()}>
                      Create profile
                    </Link>
                  }
                />
              )}
            </Card>
            <Card title="Jobs" action={<TextLink to="/student/jobs" className="text-sm">View jobs</TextLink>}>
              <AsyncContent request={jobs} label="Loading jobs">
                {(list) => (
                  <StatList
                    items={[
                      ['Available', list.length],
                      ['Eligible for you', list.filter((job) => job.eligibility.eligible).length],
                    ]}
                  />
                )}
              </AsyncContent>
            </Card>
            <Card
              title="Your applications"
              action={<TextLink to="/student/applications" className="text-sm">View applications</TextLink>}
            >
              <AsyncContent request={dashboard} label="Loading applications">
                {(stats) => <StatList items={applicationStats(stats.applications)} />}
              </AsyncContent>
            </Card>
            <Card title="Interviews" action={<TextLink to="/student/interviews" className="text-sm">View interviews</TextLink>}>
              <AsyncContent request={dashboard} label="Loading interviews">
                {({ upcomingInterviews, nextInterview }) => (
                  <>
                    <StatList items={[['Upcoming', upcomingInterviews]]} />
                    {nextInterview && (
                      <div className="mt-5 border-t border-slate-200 pt-5 text-sm text-slate-700">
                        <h3 className="text-xs font-medium text-slate-500">Next interview</h3>
                        <p className="mt-1 font-medium break-words text-slate-900">
                          {nextInterview.roundName}, {nextInterview.companyName}
                        </p>
                        <p className="mt-0.5">{formatDateTime(nextInterview.scheduledAt)}</p>
                        <p className="mt-0.5 break-words">
                          <InterviewPlace interview={nextInterview} />
                        </p>
                      </div>
                    )}
                  </>
                )}
              </AsyncContent>
            </Card>
            <Card
              title="Placement drives"
              action={<TextLink to="/student/drives" className="text-sm">View drives</TextLink>}
            >
              <AsyncContent request={dashboard} label="Loading placement drives">
                {({ scheduledDrives, ongoingDrives }) => (
                  <StatList
                    items={[
                      ['Scheduled', scheduledDrives],
                      ['Ongoing', ongoingDrives],
                    ]}
                  />
                )}
              </AsyncContent>
            </Card>
          </div>
        </div>
      )}
    </>
  )
}
