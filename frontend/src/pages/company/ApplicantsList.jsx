import { useState } from 'react'
import { Link } from 'react-router'
import { SearchX, UsersRound } from 'lucide-react'
import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import ApplicationStatusFilter from '../../components/ApplicationStatusFilter'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import ResumeLink from '../../components/ResumeLink'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { replaceById } from '../../utils/applications'
import { formatTimestampDate } from '../../utils/format'
import { branchKey, branchOptions, matchesSearch } from '../../utils/jobs'
import { formatCgpa } from '../../utils/profile'
import ApplicantActions from './ApplicantActions'

/** `request` is a useFetch() result. showJob adds the job column for lists across all jobs. */
export default function ApplicantsList({ request, showJob = false }) {
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [branch, setBranch] = useState('')

  const columns = [
    {
      heading: 'Student',
      render: (a) => (
        <>
          <TextLink to={`/company/applications/${a.id}`}>{a.studentName}</TextLink>
          <p className="text-xs text-slate-500">{a.rollNumber}</p>
        </>
      ),
    },
    ...(showJob ? [{ heading: 'Job', render: (a) => a.jobTitle }] : []),
    { heading: 'Status', render: (a) => <ApplicationStatusBadge status={a.status} /> },
    { heading: 'Branch', render: (a) => a.branch },
    { heading: 'CGPA', align: 'right', render: (a) => formatCgpa(a.cgpa) },
    { heading: 'Graduation year', render: (a) => a.graduationYear },
    { heading: 'Applied on', render: (a) => formatTimestampDate(a.appliedAt) },
    { heading: 'Resume', render: (a) => a.resumeUrl && <ResumeLink url={a.resumeUrl} /> },
    {
      heading: 'Actions',
      render: (a) => (
        <div className="flex gap-2">
          {a.status === 'SHORTLISTED' && (
            <Link
              to={`/company/applications/${a.id}`}
              aria-label={`Interviews for ${a.studentName}`}
              className={buttonClass('secondary')}
            >
              Interviews
            </Link>
          )}
          <ApplicantActions
            applicant={a}
            onDone={(updated) => request.setData(replaceById(request.data, updated))}
            onFailed={request.reload}
          />
        </div>
      ),
    },
  ]

  return (
    <AsyncContent request={request} label="Loading applicants">
      {(applicants) => {
        const matches = applicants.filter(
          (a) =>
            matchesSearch(a, ['studentName', 'rollNumber'], query) &&
            (!status || a.status === status) &&
            (!branch || branchKey(a) === branch),
        )
        return (
          <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
            {applicants.length === 0 ? (
              <EmptyState
                icon={UsersRound}
                title="No applicants yet"
                description="Eligible students appear here after they apply."
              />
            ) : (
              <>
                <ListToolbar
                  label="Search applicants"
                  placeholder="Search name or roll number"
                  query={query}
                  onQueryChange={setQuery}
                  shown={matches.length}
                  total={applicants.length}
                >
                  <ApplicationStatusFilter value={status} onChange={setStatus} />
                  <SelectFilter
                    label="Filter by branch"
                    allLabel="All branches"
                    options={branchOptions(applicants)}
                    value={branch}
                    onChange={setBranch}
                  />
                </ListToolbar>
                {matches.length > 0 ? (
                  <DataTable label="Applicants table" columns={columns} rows={matches} />
                ) : (
                  <EmptyState icon={SearchX} title="No matching applicants" description="Try another search or filter." />
                )}
              </>
            )}
          </div>
        )
      }}
    </AsyncContent>
  )
}
