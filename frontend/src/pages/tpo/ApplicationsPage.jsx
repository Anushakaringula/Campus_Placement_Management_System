import { useState } from 'react'
import { FileText, SearchX } from 'lucide-react'
import { getAllApplications } from '../../api/applications'
import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import ApplicationStatusFilter from '../../components/ApplicationStatusFilter'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import OfferStatusBadge from '../../components/OfferStatusBadge'
import PageHeader from '../../components/PageHeader'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatTimestampDate } from '../../utils/format'
import { branchKey, branchOptions, matchesSearch, optionsFrom } from '../../utils/jobs'

const COLUMNS = [
  {
    heading: 'Student',
    render: (a) => (
      <>
        <TextLink to={`/tpo/applications/${a.id}`}>{a.studentName}</TextLink>
        <p className="text-xs text-slate-500">{a.rollNumber}</p>
      </>
    ),
  },
  { heading: 'Branch', render: (a) => a.branch },
  { heading: 'Company', render: (a) => a.companyName },
  { heading: 'Job', render: (a) => a.jobTitle },
  { heading: 'Applied on', render: (a) => formatTimestampDate(a.appliedAt) },
  { heading: 'Status', render: (a) => <ApplicationStatusBadge status={a.status} /> },
  {
    heading: 'Offer',
    render: (a) =>
      a.offerStatus ? <OfferStatusBadge status={a.offerStatus} /> : a.status === 'SELECTED' ? 'Not released' : '–',
  },
]

export default function ApplicationsPage() {
  const request = useFetch(getAllApplications)
  const [query, setQuery] = useState('')
  const [company, setCompany] = useState('')
  const [branch, setBranch] = useState('')
  const [status, setStatus] = useState('')

  return (
    <>
      <PageHeader
        title="Placement tracking"
        description="Applications across every company. Only companies can change a status."
      />
      <AsyncContent request={request} label="Loading applications">
        {(applications) => {
          const matches = applications.filter(
            (a) =>
              matchesSearch(a, ['studentName', 'rollNumber', 'jobTitle', 'companyName'], query) &&
              (!company || a.companyName === company) &&
              (!branch || branchKey(a) === branch) &&
              (!status || a.status === status),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {applications.length === 0 ? (
                <EmptyState
                  icon={FileText}
                  title="No applications yet"
                  description="Applications appear here when students apply for jobs."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search applications"
                    placeholder="Search student, roll number or job"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={applications.length}
                  >
                    <SelectFilter
                      label="Filter by company"
                      allLabel="All companies"
                      options={optionsFrom(applications, (a) => a.companyName)}
                      value={company}
                      onChange={setCompany}
                    />
                    <SelectFilter
                      label="Filter by branch"
                      allLabel="All branches"
                      options={branchOptions(applications)}
                      value={branch}
                      onChange={setBranch}
                    />
                    <ApplicationStatusFilter value={status} onChange={setStatus} />
                  </ListToolbar>
                  {matches.length > 0 ? (
                    <DataTable label="Applications table" columns={COLUMNS} rows={matches} />
                  ) : (
                    <EmptyState icon={SearchX} title="No matching applications" description="Try another search or filter." />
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
