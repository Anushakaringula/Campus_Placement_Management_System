import { BriefcaseBusiness } from 'lucide-react'
import { formatDate, formatSalary } from '../utils/format'
import DataTable from './DataTable'
import EmptyState from './EmptyState'
import JobStatusBadge from './JobStatusBadge'

/** Jobs of one drive for the TPO and company. `renderTitle` lets the company link to its job. */
export default function DriveJobs({ jobs, emptyDescription, renderTitle = (job) => job.title }) {
  const columns = [
    { heading: 'Job title', render: renderTitle },
    { heading: 'Status', render: (job) => <JobStatusBadge job={job} /> },
    { heading: 'Annual salary', render: (job) => formatSalary(job.salary) },
    { heading: 'Job deadline', render: (job) => formatDate(job.applicationDeadline) },
  ]

  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <h2 className="border-b border-slate-200 px-5 py-4 text-sm font-semibold text-slate-900">Jobs in this drive</h2>
      {jobs.length > 0 ? (
        <DataTable label="Jobs in this drive" columns={columns} rows={jobs} />
      ) : (
        <EmptyState icon={BriefcaseBusiness} title="No jobs in this drive yet" description={emptyDescription} />
      )}
    </section>
  )
}
