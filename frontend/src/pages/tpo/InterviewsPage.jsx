import { useState } from 'react'
import { CalendarClock, SearchX } from 'lucide-react'
import { getAllInterviews } from '../../api/interviews'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import DateRangeFilter from '../../components/DateRangeFilter'
import EmptyState from '../../components/EmptyState'
import InterviewStatusBadge from '../../components/InterviewStatusBadge'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDateTime, isWithinDates } from '../../utils/format'
import { INTERVIEW_MODES, INTERVIEW_STATUS_OPTIONS } from '../../utils/interviews'
import { matchesSearch, optionsFrom } from '../../utils/jobs'

const COLUMNS = [
  {
    heading: 'Student',
    render: (i) => (
      <>
        <TextLink to={`/tpo/applications/${i.applicationId}`}>{i.studentName}</TextLink>
        <p className="text-xs text-slate-500">{i.rollNumber}</p>
      </>
    ),
  },
  { heading: 'Company', render: (i) => i.companyName },
  { heading: 'Job', render: (i) => i.jobTitle },
  { heading: 'Round', render: (i) => i.roundName },
  { heading: 'Date and time', render: (i) => formatDateTime(i.scheduledAt) },
  { heading: 'Mode', render: (i) => INTERVIEW_MODES[i.mode] },
  { heading: 'Status', render: (i) => <InterviewStatusBadge status={i.status} /> },
]

export default function InterviewsPage() {
  const request = useFetch(getAllInterviews)
  const [query, setQuery] = useState('')
  const [company, setCompany] = useState('')
  const [status, setStatus] = useState('')
  const [dates, setDates] = useState({ from: '', to: '' })

  return (
    <>
      <PageHeader
        title="Interview monitoring"
        description="Interviews across every company, in Indian time. Only companies can change them."
      />
      <AsyncContent request={request} label="Loading interviews">
        {(interviews) => {
          const matches = interviews.filter(
            (i) =>
              matchesSearch(i, ['studentName', 'rollNumber'], query) &&
              (!company || i.companyName === company) &&
              (!status || i.status === status) &&
              isWithinDates(i.scheduledAt, dates),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {interviews.length === 0 ? (
                <EmptyState
                  icon={CalendarClock}
                  title="No interviews yet"
                  description="Interviews appear here when companies schedule them."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search students"
                    placeholder="Search student or roll number"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={interviews.length}
                  >
                    <SelectFilter
                      label="Filter by company"
                      allLabel="All companies"
                      options={optionsFrom(interviews, (i) => i.companyName)}
                      value={company}
                      onChange={setCompany}
                    />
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
                    <DataTable label="Interviews table" columns={COLUMNS} rows={matches} />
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
