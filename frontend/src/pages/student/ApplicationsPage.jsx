import { useState } from 'react'
import { FileText, SearchX } from 'lucide-react'
import { getMyApplications } from '../../api/applications'
import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import ApplicationStatusFilter from '../../components/ApplicationStatusFilter'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { replaceById } from '../../utils/applications'
import { formatSalary, formatTimestampDate } from '../../utils/format'
import { matchesSearch } from '../../utils/jobs'
import WithdrawButton from './WithdrawButton'

export default function ApplicationsPage() {
  const request = useFetch(getMyApplications)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')

  const columns = [
    {
      heading: 'Job',
      render: (application) => (
        <>
          <TextLink to={`/student/applications/${application.id}`}>{application.jobTitle}</TextLink>
          <p className="text-xs text-slate-500">{application.companyName}</p>
        </>
      ),
    },
    { heading: 'Status', render: (application) => <ApplicationStatusBadge status={application.status} /> },
    { heading: 'Applied on', render: (application) => formatTimestampDate(application.appliedAt) },
    { heading: 'Annual salary', render: (application) => formatSalary(application.salary) },
    {
      heading: 'Actions',
      render: (application) => (
        <div className="flex items-center gap-4">
          <TextLink
            to={`/student/applications/${application.id}`}
            aria-label={`View application for ${application.jobTitle}`}
          >
            View
          </TextLink>
          <WithdrawButton
            application={application}
            onDone={(updated) => request.setData(replaceById(request.data, updated))}
            onFailed={request.reload}
          />
        </div>
      ),
    },
  ]

  return (
    <>
      <PageHeader title="My applications" description="Applications stay here after a job closes." />
      <AsyncContent request={request} label="Loading applications">
        {(applications) => {
          const matches = applications.filter(
            (application) =>
              matchesSearch(application, ['jobTitle', 'companyName'], query) &&
              (!status || application.status === status),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {applications.length === 0 ? (
                <EmptyState
                  icon={FileText}
                  title="No applications yet"
                  description="Jobs you apply for appear here."
                  action={<TextLink to="/student/jobs" className="text-sm">Browse available jobs</TextLink>}
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search applications"
                    placeholder="Search job title or company"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={applications.length}
                  >
                    <ApplicationStatusFilter value={status} onChange={setStatus} />
                  </ListToolbar>
                  {matches.length > 0 ? (
                    <DataTable label="Applications table" columns={columns} rows={matches} />
                  ) : (
                    <EmptyState icon={SearchX} title="No matching applications" description="Try another search or status." />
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
