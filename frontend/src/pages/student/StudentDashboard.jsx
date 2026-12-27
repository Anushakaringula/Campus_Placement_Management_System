import { getStudentDashboard } from '../../api/dashboards'
import { getOpenJobs } from '../../api/jobs'
import { getMyProfile } from '../../api/students'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import InterviewPlace from '../../components/InterviewPlace'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import UpcomingEvents from '../../components/calendar/UpcomingEvents'
import AttentionCard from '../../components/dashboard/AttentionCard'
import CountsCard from '../../components/dashboard/CountsCard'
import KeyNumbers from '../../components/dashboard/KeyNumbers'
import { useAuth } from '../../hooks/useAuth'
import { useFetch } from '../../hooks/useFetch'
import { applicationStats } from '../../utils/applications'
import { formatDateTime, plural } from '../../utils/format'
import { getProfileCompletion } from '../../utils/profile'
import VerificationNotice from './VerificationNotice'

const loadDashboard = async () => {
  const [profile, jobs, stats] = await Promise.all([getMyProfile(), getOpenJobs(), getStudentDashboard()])
  return { profile, jobs, stats }
}

function attention({ profile, stats }) {
  const { missing } = getProfileCompletion(profile)
  return [
    stats.pendingOffers > 0 && {
      text: `${plural(stats.pendingOffers, 'offer waits', 'offers wait')} for your answer.`,
      to: '/student/offers',
      action: 'Answer offers',
    },
    !profile && {
      text: 'You have not created a profile yet. You need one to apply for jobs.',
      to: '/student/profile',
      action: 'Create profile',
    },
    profile?.verificationStatus === 'REJECTED' && {
      text: 'The placement office returned your profile. Correct it and submit it again.',
      to: '/student/profile',
      action: 'Correct profile',
    },
    profile &&
      missing.length > 0 && {
        text: `Some jobs may need details that your profile does not have. Still needed: ${missing.join(', ')}.`,
        to: '/student/profile',
        action: 'Complete profile',
      },
  ]
}

const keyNumbers = ({ jobs, stats }) => [
  ['Jobs for you', jobs.filter((job) => job.eligibility.eligible).length, `of ${plural(jobs.length, 'open job')}`],
  ['My applications', stats.applications.total, `${stats.applications.shortlisted} on a shortlist now`],
  ['Upcoming interviews', stats.upcomingInterviews],
  ['Open offers', stats.pendingOffers],
]

const counts = ({ stats }) => [
  {
    title: 'Your applications',
    items: applicationStats(stats.applications),
    to: '/student/applications',
    action: 'View applications',
  },
  { title: 'Interviews', items: [['Upcoming', stats.upcomingInterviews]], to: '/student/interviews', action: 'View interviews' },
  { title: 'Offers', items: [['Waiting for your answer', stats.pendingOffers]], to: '/student/offers', action: 'View offers' },
  {
    title: 'Placement drives',
    items: [
      ['Scheduled', stats.scheduledDrives],
      ['Ongoing', stats.ongoingDrives],
    ],
    to: '/student/drives',
    action: 'View drives',
  },
]

function NextInterview({ interview }) {
  return (
    <Card title="Next interview">
      <div className="text-sm text-slate-700">
        <p className="font-medium break-words text-slate-900">
          {interview.roundName}, {interview.companyName}
        </p>
        <p className="mt-0.5">{formatDateTime(interview.scheduledAt)}</p>
        <p className="mt-0.5 break-words">
          <InterviewPlace interview={interview} />
        </p>
      </div>
    </Card>
  )
}

function ProfileCard({ profile }) {
  const { percent } = getProfileCompletion(profile)

  return (
    <Card title="Your profile" action={<TextLink to="/student/profile" className="text-sm">View profile</TextLink>}>
      <div className="flex justify-between gap-4 text-sm">
        <span className="text-slate-600">Profile completion</span>
        <span className="font-semibold text-slate-900 tabular-nums">{percent}%</span>
      </div>
      <div
        role="progressbar"
        aria-label="Profile completion"
        aria-valuenow={percent}
        aria-valuemin={0}
        aria-valuemax={100}
        className="mt-2 h-2 overflow-hidden rounded-full bg-slate-100"
      >
        <div className="h-full rounded-full bg-navy-700" style={{ width: `${percent}%` }} />
      </div>
      {profile && (
        <div className="mt-5 border-t border-slate-200 pt-4">
          <VerificationNotice profile={profile} />
        </div>
      )}
    </Card>
  )
}

export default function StudentDashboard() {
  const { user } = useAuth()
  const request = useFetch(loadDashboard)

  return (
    <>
      <PageHeader title={`Welcome, ${user.name}`} tab="Dashboard" description="Your next steps in campus recruitment." />
      <AsyncContent request={request} label="Loading dashboard">
        {(data) => (
          <div className="space-y-5">
            <AttentionCard items={attention(data)} />
            <KeyNumbers items={keyNumbers(data)} />
            <div className="grid items-start gap-5 lg:grid-cols-3">
              <div className="min-w-0 space-y-5 lg:col-span-2">
                {data.stats.nextInterview && <NextInterview interview={data.stats.nextInterview} />}
                <CountsCard rows={counts(data)} />
              </div>
              <div className="min-w-0 space-y-5">
                <UpcomingEvents linkToCalendar />
                <ProfileCard profile={data.profile} />
              </div>
            </div>
          </div>
        )}
      </AsyncContent>
    </>
  )
}
