import { CalendarClock } from 'lucide-react'
import { getMyInterviews } from '../../api/interviews'
import AsyncContent from '../../components/AsyncContent'
import EmptyState from '../../components/EmptyState'
import InterviewList from '../../components/InterviewList'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'

function InterviewSection({ title, interviews, emptyTitle, emptyDescription }) {
  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <h2 className="border-b border-slate-200 px-5 py-4 text-sm font-semibold text-slate-900">{title}</h2>
      {interviews.length > 0 ? (
        <InterviewList
          interviews={interviews}
          renderSubtitle={(interview) => (
            <>
              <TextLink to={`/student/applications/${interview.applicationId}`}>{interview.jobTitle}</TextLink>,{' '}
              {interview.companyName}
            </>
          )}
        />
      ) : (
        <EmptyState icon={CalendarClock} title={emptyTitle} description={emptyDescription} />
      )}
    </section>
  )
}

export default function InterviewsPage() {
  const request = useFetch(getMyInterviews)

  return (
    <>
      <PageHeader title="My interviews" description="All times are Indian time." />
      <AsyncContent request={request} label="Loading interviews">
        {(interviews) => (
          <div className="max-w-4xl space-y-5">
            <InterviewSection
              title="Upcoming interviews"
              // The backend sends the latest first. Upcoming ones read better nearest first.
              interviews={interviews.filter((interview) => interview.upcoming).reverse()}
              emptyTitle="No upcoming interviews"
              emptyDescription="Interviews appear here when a company that shortlisted you schedules one."
            />
            <InterviewSection
              title="Past and cancelled interviews"
              interviews={interviews.filter((interview) => !interview.upcoming)}
              emptyTitle="No past interviews"
              emptyDescription="Completed and cancelled interviews are kept here."
            />
          </div>
        )}
      </AsyncContent>
    </>
  )
}
