import { useState } from 'react'
import { Link } from 'react-router'
import { BriefcaseBusiness, Plus, SearchX } from 'lucide-react'
import { getCompanyJobs } from '../../api/jobs'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import JobStatusBadge from '../../components/JobStatusBadge'
import JobStatusFilter from '../../components/JobStatusFilter'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { formatDate, formatSalary } from '../../utils/format'
import { displayStatus, matchesSearch } from '../../utils/jobs'

const COLUMNS = [
  { heading: 'Job title', render: (job) => <TextLink to={`/company/jobs/${job.id}`}>{job.title}</TextLink> },
  { heading: 'Status', render: (job) => <JobStatusBadge job={job} /> },
  { heading: 'Location', render: (job) => job.location },
  { heading: 'Annual salary', render: (job) => formatSalary(job.salary) },
  { heading: 'Deadline', render: (job) => formatDate(job.applicationDeadline) },
  { heading: 'Drive', render: (job) => (job.drive ? formatDate(job.drive.driveDate) : 'No drive') },
  {
    heading: 'Applicants',
    render: (job) =>
      job.status === 'DRAFT' ? (
        <span className="text-slate-500">Not published</span>
      ) : (
        <TextLink to={`/company/jobs/${job.id}/applicants`} aria-label={`View applicants for ${job.title}`}>
          View applicants
        </TextLink>
      ),
  },
]

export default function CompanyJobsPage() {
  const request = useFetch(getCompanyJobs)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')

  const createLink = (
    <Link to="/company/jobs/new" className={buttonClass()}>
      <Plus className="size-4" aria-hidden="true" />
      Create job
    </Link>
  )

  return (
    <>
      <PageHeader
        title="My jobs"
        description="Drafts are private. Students see a job only after you publish it."
        action={createLink}
      />
      <AsyncContent request={request} label="Loading jobs">
        {(jobs) => {
          const matches = jobs.filter(
            (job) => matchesSearch(job, ['title', 'location'], query) && (!status || displayStatus(job) === status),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {jobs.length === 0 ? (
                <EmptyState
                  icon={BriefcaseBusiness}
                  title="No jobs yet"
                  description="Create a draft, check the details, then publish it."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search jobs"
                    placeholder="Search title or location"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={jobs.length}
                  >
                    <JobStatusFilter value={status} onChange={setStatus} />
                  </ListToolbar>
                  {matches.length > 0 ? (
                    <DataTable label="Jobs table" columns={COLUMNS} rows={matches} />
                  ) : (
                    <EmptyState icon={SearchX} title="No matching jobs" description="Try another search or status." />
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
