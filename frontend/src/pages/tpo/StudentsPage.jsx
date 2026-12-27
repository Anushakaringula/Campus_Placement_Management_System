import { useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { Search, SearchX, UsersRound } from 'lucide-react'
import { getAllStudents } from '../../api/students'
import EmptyState from '../../components/EmptyState'
import ErrorState from '../../components/ErrorState'
import PageHeader from '../../components/PageHeader'
import PageLoader from '../../components/PageLoader'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import VerificationBadge from '../../components/VerificationBadge'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { getErrorMessage } from '../../utils/errors'
import { formatCgpa } from '../../utils/profile'
import { VERIFICATION_STATUSES } from '../../utils/verification'

const SEARCH_KEYS = ['name', 'email', 'rollNumber', 'branch', 'graduationYear']
const STATUS_OPTIONS = Object.entries(VERIFICATION_STATUSES).map(([key, { label }]) => [key, label])
const CELL = 'px-4 py-3 whitespace-nowrap'

function StudentsTable({ students }) {
  return (
    // Focusable so keyboard users can scroll the table sideways on small screens.
    <div className="overflow-x-auto" tabIndex={0} role="region" aria-label="Students table">
      <table className="w-full text-left text-sm">
        <thead className="border-b border-slate-200 bg-slate-50 text-xs text-slate-600">
          <tr>
            {['Student', 'Verification', 'Roll number', 'Branch', 'Graduation year', 'CGPA', 'Phone'].map((heading) => (
              <th key={heading} scope="col" className={`${CELL} font-medium ${heading === 'CGPA' ? 'text-right' : ''}`}>
                {heading}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100 text-slate-700">
          {students.map((student) => (
            <tr key={student.id} className="hover:bg-slate-50">
              <td className={CELL}>
                <TextLink to={`/tpo/students/${student.id}`}>{student.name}</TextLink>
                <p className="text-xs text-slate-500">{student.email}</p>
              </td>
              <td className={CELL}>
                <VerificationBadge status={student.verificationStatus} />
              </td>
              <td className={CELL}>{student.rollNumber}</td>
              <td className={CELL}>{student.branch}</td>
              <td className={`${CELL} tabular-nums`}>{student.graduationYear}</td>
              <td className={`${CELL} text-right tabular-nums`}>{formatCgpa(student.cgpa)}</td>
              <td className={`${CELL} tabular-nums`}>
                {student.phoneNumber || <span className="text-slate-500">Not provided</span>}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

export default function StudentsPage() {
  const { status, data: students, error, reload } = useFetch(getAllStudents)
  const [query, setQuery] = useState('')
  // Kept in the address so the dashboard can link straight to pending profiles.
  const [params, setParams] = useSearchParams()
  const verification = params.get('verification') ?? ''

  const matches = useMemo(() => {
    const term = query.trim().toLowerCase()
    return (students ?? []).filter(
      (student) =>
        (!verification || student.verificationStatus === verification) &&
        (!term || SEARCH_KEYS.some((key) => String(student[key]).toLowerCase().includes(term))),
    )
  }, [students, query, verification])

  return (
    <>
      <PageHeader
        title="Students"
        description="Open a student to review their academic details."
        action={
          <Link to="/tpo/students/import" className={buttonClass()}>
            Import students
          </Link>
        }
      />

      {status === 'loading' && <PageLoader label="Loading students" />}
      {status === 'error' && <ErrorState message={getErrorMessage(error)} onRetry={reload} />}
      {status === 'success' && (
        <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
          {students.length === 0 ? (
            <EmptyState
              icon={UsersRound}
              title="No student profiles yet"
              description="Students appear here after they create their academic profile or after you import them."
            />
          ) : (
            <>
              <div className="flex flex-wrap items-center gap-3 border-b border-slate-200 p-4">
                <div className="relative w-full sm:w-80">
                  <Search
                    className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    type="search"
                    value={query}
                    onChange={(event) => setQuery(event.target.value)}
                    aria-label="Search students"
                    placeholder="Search name, roll number or branch"
                    className="w-full rounded-md border border-slate-300 py-2 pr-3 pl-9 text-sm placeholder:text-slate-500 focus:outline-2 focus:outline-offset-0 focus:outline-navy-600"
                  />
                </div>
                <SelectFilter
                  label="Filter by verification"
                  allLabel="All profiles"
                  options={STATUS_OPTIONS}
                  value={verification}
                  onChange={(value) => setParams(value ? { verification: value } : {}, { replace: true })}
                />
                <p role="status" className="ml-auto text-sm text-slate-500 tabular-nums">
                  {matches.length} of {students.length} shown
                </p>
              </div>
              {matches.length > 0 ? (
                <StudentsTable students={matches} />
              ) : (
                <EmptyState icon={SearchX} title="No matching students" description="Try another search or filter." />
              )}
            </>
          )}
        </div>
      )}
    </>
  )
}
