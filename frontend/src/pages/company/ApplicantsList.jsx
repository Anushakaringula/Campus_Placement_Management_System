import { useState } from 'react'
import { Link } from 'react-router'
import { SearchX, UsersRound } from 'lucide-react'
import ApplicantResume from '../../components/ApplicantResume'
import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import ApplicationStatusFilter from '../../components/ApplicationStatusFilter'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { companyResumePath } from '../../api/resumes'
import { hasResume, replaceById } from '../../utils/applications'
import { formatTimestampDate } from '../../utils/format'
import { branchKey, branchOptions, matchesSearch } from '../../utils/jobs'
import { canReleaseOffer, OFFER_STATUSES } from '../../utils/offers'
import { formatCgpa } from '../../utils/profile'
import ApplicantActions from './ApplicantActions'

/**
 * `request` is a useFetch() result. showJob adds the job column for lists across all jobs.
 * renderBulkActions(chosen, clear) adds checkboxes for applicants who can be shortlisted or selected.
 */
export default function ApplicantsList({ request, showJob = false, renderBulkActions }) {
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [branch, setBranch] = useState('')
  const [chosen, setChosen] = useState([])

  const canChoose = (a) => a.status === 'APPLIED' || a.readyToSelect
  const chooseColumn = (shown) => {
    const choosable = shown.filter(canChoose)
    return {
      key: 'choose',
      heading: (
        <input
          type="checkbox"
          aria-label="Choose all shown applicants"
          checked={choosable.length > 0 && choosable.every((a) => chosen.includes(a.id))}
          disabled={choosable.length === 0}
          onChange={(event) => setChosen(event.target.checked ? choosable.map((a) => a.id) : [])}
          className="size-4 accent-navy-700"
        />
      ),
      render: (a) => (
        <input
          type="checkbox"
          aria-label={`Choose ${a.studentName}`}
          checked={canChoose(a) && chosen.includes(a.id)}
          disabled={!canChoose(a)}
          onChange={(event) =>
            setChosen((ids) => (event.target.checked ? [...ids, a.id] : ids.filter((id) => id !== a.id)))
          }
          className="size-4 accent-navy-700"
        />
      ),
    }
  }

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
    {
      heading: 'Status',
      render: (a) => (
        <>
          <ApplicationStatusBadge status={a.status} />
          {a.offerStatus && (
            <p className="mt-1 text-xs text-slate-600">Offer {OFFER_STATUSES[a.offerStatus].label.toLowerCase()}</p>
          )}
        </>
      ),
    },
    { heading: 'Branch', render: (a) => a.branch },
    { heading: 'CGPA', align: 'right', render: (a) => formatCgpa(a.cgpa) },
    { heading: 'Graduation year', render: (a) => a.graduationYear },
    { heading: 'Applied on', render: (a) => formatTimestampDate(a.appliedAt) },
    { heading: 'Resume', render: (a) => hasResume(a) && <ApplicantResume applicant={a} path={companyResumePath(a.id)} /> },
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
          {canReleaseOffer(a) ? (
            <Link
              to={`/company/applications/${a.id}/offers/new`}
              aria-label={`Release offer to ${a.studentName}`}
              className={buttonClass()}
            >
              Release offer
            </Link>
          ) : (
            <ApplicantActions
              applicant={a}
              onDone={(updated) => request.setData(replaceById(request.data, updated))}
              onFailed={request.reload}
            />
          )}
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
                {renderBulkActions && (
                  <div className="border-b border-slate-200 px-4 py-3">
                    {renderBulkActions(
                      // Only applicants that are visible now, so a hidden one is never changed by accident.
                      matches.filter((a) => canChoose(a) && chosen.includes(a.id)),
                      () => setChosen([]),
                    )}
                  </div>
                )}
                {matches.length > 0 ? (
                  <DataTable
                    label="Applicants table"
                    columns={renderBulkActions ? [chooseColumn(matches), ...columns] : columns}
                    rows={matches}
                  />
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
