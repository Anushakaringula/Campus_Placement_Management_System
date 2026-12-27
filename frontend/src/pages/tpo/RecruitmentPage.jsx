import { useState } from 'react'
import { ListOrdered, SearchX } from 'lucide-react'
import { getAllRecruitment } from '../../api/rounds'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { matchesSearch, optionsFrom } from '../../utils/jobs'

const COLUMNS = [
  {
    heading: 'Job',
    render: (job) => (
      <>
        <TextLink to={`/tpo/recruitment/${job.jobId}`}>{job.jobTitle}</TextLink>
        <p className="text-xs text-slate-500">{job.companyName}</p>
      </>
    ),
  },
  { heading: 'Rounds finished', render: (job) => `${job.completedRounds} of ${job.rounds}` },
  { heading: 'Open round', render: (job) => job.currentRound ?? 'None' },
  { heading: 'Applications', align: 'right', render: (job) => String(job.applications.total) },
  { heading: 'In process', align: 'right', render: (job) => String(job.applications.shortlisted) },
  { heading: 'Selected', align: 'right', render: (job) => String(job.applications.selected) },
  { heading: 'Rejected', align: 'right', render: (job) => String(job.applications.rejected) },
]

export default function RecruitmentPage() {
  const request = useFetch(getAllRecruitment)
  const [query, setQuery] = useState('')
  const [company, setCompany] = useState('')

  return (
    <>
      <PageHeader title="Recruitment progress" description="Jobs with recruitment rounds, from every company. This list is read-only." />
      <AsyncContent request={request} label="Loading recruitment progress">
        {(jobs) => {
          const matches = jobs
            .filter((job) => matchesSearch(job, ['jobTitle', 'companyName'], query) && (!company || job.companyName === company))
            .map((job) => ({ ...job, id: job.jobId }))
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {jobs.length === 0 ? (
                <EmptyState
                  icon={ListOrdered}
                  title="No recruitment rounds yet"
                  description="Jobs appear here when a company plans rounds for them."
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
                    <SelectFilter
                      label="Filter by company"
                      allLabel="All companies"
                      options={optionsFrom(jobs, (job) => job.companyName)}
                      value={company}
                      onChange={setCompany}
                    />
                  </ListToolbar>
                  {matches.length > 0 ? (
                    <DataTable label="Recruitment progress table" columns={COLUMNS} rows={matches} />
                  ) : (
                    <EmptyState icon={SearchX} title="No matching jobs" description="Try another search or company." />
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
