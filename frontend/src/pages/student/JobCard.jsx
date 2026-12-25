import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import TextLink from '../../components/TextLink'
import { lastDayToApply } from '../../utils/drives'
import { formatDate, formatGraduationYear, formatMinimumCgpa, formatSalary } from '../../utils/format'
import EligibilityBadge from './EligibilityBadge'
import EligibilityReasons from './EligibilityReasons'

export default function JobCard({ job }) {
  const facts = [
    ['Location', job.location],
    ['Salary', formatSalary(job.salary)],
    ['Minimum CGPA', formatMinimumCgpa(job.minimumCgpa)],
    ['Graduation year', formatGraduationYear(job.graduationYear)],
    ['Apply by', formatDate(lastDayToApply(job))],
    ...(job.drive ? [['Placement drive', formatDate(job.drive.driveDate)]] : []),
  ]

  return (
    <li className="space-y-4 p-5">
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0">
          <h2 className="text-base font-semibold break-words">
            <TextLink to={`/student/jobs/${job.id}`}>{job.title}</TextLink>
          </h2>
          <p className="mt-0.5 text-sm break-words text-slate-600">{job.companyName}</p>
        </div>
        {job.applicationStatus ? (
          <ApplicationStatusBadge status={job.applicationStatus} />
        ) : (
          <EligibilityBadge eligibility={job.eligibility} />
        )}
      </div>
      <dl className="flex flex-wrap gap-x-8 gap-y-3 text-sm">
        {facts.map(([label, value]) => (
          <div key={label} className="min-w-0">
            <dt className="text-xs text-slate-500">{label}</dt>
            <dd className="mt-0.5 break-words text-slate-900">{value}</dd>
          </div>
        ))}
      </dl>
      {!job.applicationStatus && <EligibilityReasons eligibility={job.eligibility} />}
    </li>
  )
}
