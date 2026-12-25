import { useState } from 'react'
import { CalendarClock, SearchX } from 'lucide-react'
import { getCompanyInterviews } from '../../api/interviews'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import DateRangeFilter from '../../components/DateRangeFilter'
import EmptyState from '../../components/EmptyState'
import InterviewPlace from '../../components/InterviewPlace'
import InterviewStatusBadge from '../../components/InterviewStatusBadge'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { replaceById } from '../../utils/applications'
import { formatDateTime, isWithinDates } from '../../utils/format'
import { INTERVIEW_MODES, INTERVIEW_STATUS_OPTIONS } from '../../utils/interviews'
import { matchesSearch } from '../../utils/jobs'
import InterviewActions from './InterviewActions'

export default function CompanyInterviewsPage() {
  const request = useFetch(getCompanyInterviews)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [dates, setDates] = useState({ from: '', to: '' })

  const columns = [
    {
      heading: 'Student',
      render: (i) => (
        <>
          <TextLink to={`/company/applications/${i.applicationId}`}>{i.studentName}</TextLink>
          <p className="text-xs text-slate-500">{i.jobTitle}</p>
        </>
      ),
    },
    { heading: 'Round', render: (i) => i.roundName },
    { heading: 'Status', render: (i) => <InterviewStatusBadge status={i.status} /> },
    { heading: 'Date and time', render: (i) => formatDateTime(i.scheduledAt) },
    { heading: 'Mode', render: (i) => INTERVIEW_MODES[i.mode] },
    {
      heading: 'Venue or meeting link',
      render: (i) => (
        <span className="block max-w-48 truncate" title={i.venue ?? undefined}>
          <InterviewPlace interview={i} />
        </span>
      ),
    },
    {
      heading: 'Actions',
      render: (i) => (
        <InterviewActions
          interview={i}
          onDone={(updated) => request.setData(replaceById(request.data, updated))}
          onFailed={request.reload}
        />
      ),
    },
  ]

  return (
    <>
      <PageHeader
        title="My interviews"
        description="All times are Indian time. Open an applicant to schedule a round or read feedback."
      />
      <AsyncContent request={request} label="Loading interviews">
        {(interviews) => {
          const matches = interviews.filter(
            (i) =>
              matchesSearch(i, ['studentName', 'rollNumber', 'jobTitle', 'roundName'], query) &&
              (!status || i.status === status) &&
              isWithinDates(i.scheduledAt, dates),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {interviews.length === 0 ? (
                <EmptyState
                  icon={CalendarClock}
                  title="No interviews yet"
                  description="Shortlist an applicant, then schedule an interview from their page."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search interviews"
                    placeholder="Search student, job or round"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={interviews.length}
                  >
                    <SelectFilter
                      label="Filter by status"
                      allLabel="All statuses"
                      options={INTERVIEW_STATUS_OPTIONS}
                      value={status}
                      onChange={setStatus}
                    />
                    <DateRangeFilter value={dates} onChange={setDates} />
                  </ListToolbar>
                  {matches.length > 0 ? (
                    <DataTable label="Interviews table" columns={columns} rows={matches} />
                  ) : (
                    <EmptyState icon={SearchX} title="No matching interviews" description="Try another search or filter." />
                  )}
                </>
              )}
            </div>
          )
        }}
      </AsyncContent>
    </>
  )
}
