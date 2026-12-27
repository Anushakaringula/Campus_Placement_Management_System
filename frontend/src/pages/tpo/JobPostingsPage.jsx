import { useState } from 'react'
import { BriefcaseBusiness, SearchX } from 'lucide-react'
import { getAllJobs } from '../../api/jobs'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import JobStatusBadge from '../../components/JobStatusBadge'
import JobStatusFilter from '../../components/JobStatusFilter'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import { formatDate, formatGraduationYears, formatMinimumCgpa, formatSalary } from '../../utils/format'
import { displayStatus, matchesSearch } from '../../utils/jobs'

const COLUMNS = [
  {
    heading: 'Job',
    render: (job) => (
      <>
        <p className="font-medium text-slate-900">{job.title}</p>
        <p className="text-xs text-slate-500">{job.companyName}</p>
      </>
    ),
  },
  { heading: 'Status', render: (job) => <JobStatusBadge job={job} /> },
  { heading: 'Annual salary', render: (job) => formatSalary(job.salary) },
  { heading: 'Minimum CGPA', render: (job) => formatMinimumCgpa(job.minimumCgpa) },
  { heading: 'Graduation year', render: (job) => formatGraduationYears(job.graduationYears) },
  { heading: 'Deadline', render: (job) => formatDate(job.applicationDeadline) },
  { heading: 'Drive', render: (job) => (job.drive ? formatDate(job.drive.driveDate) : 'No drive') },
]

export default function JobPostingsPage() {
  const request = useFetch(getAllJobs)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')

  return (
    <>
      <PageHeader title="Job postings" description="Jobs from every company, including drafts. This list is read-only." />
      <AsyncContent request={request} label="Loading jobs">
        {(jobs) => {
          const matches = jobs.filter(
            (job) => matchesSearch(job, ['title', 'companyName'], query) && (!status || displayStatus(job) === status),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {jobs.length === 0 ? (
                <EmptyState
                  icon={BriefcaseBusiness}
                  title="No job postings yet"
                  description="Jobs appear here when companies create them."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search jobs"
                    placeholder="Search job title or company"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={jobs.length}
                  >
                    <JobStatusFilter value={status} onChange={setStatus} />
                  </ListToolbar>
                  {matches.length > 0 ? (
                    <DataTable label="Job postings table" columns={COLUMNS} rows={matches} />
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
