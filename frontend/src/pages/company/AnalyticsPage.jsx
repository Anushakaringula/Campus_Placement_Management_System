import { useCallback } from 'react'
import { useSearchParams } from 'react-router'
import { getCompanyAnalytics } from '../../api/analytics'
import { getCompanyJobs } from '../../api/jobs'
import AsyncContent from '../../components/AsyncContent'
import BarChart from '../../components/BarChart'
import Button from '../../components/Button'
import DateRangeFilter from '../../components/DateRangeFilter'
import FunnelCard from '../../components/FunnelCard'
import JobStatusBadge from '../../components/JobStatusBadge'
import PageHeader from '../../components/PageHeader'
import ReportDownloads from '../../components/ReportDownloads'
import SelectFilter from '../../components/SelectFilter'
import TableCard from '../../components/TableCard'
import TextLink from '../../components/TextLink'
import KeyNumbers from '../../components/dashboard/KeyNumbers'
import { useFetch } from '../../hooks/useFetch'
import { COMPANY_REPORTS, formatRate, numberColumn } from '../../utils/analytics'
import CompanyProfileMissing from './CompanyProfileMissing'

const JOB_COLUMNS = [
  {
    heading: 'Job',
    render: (job) => (
      <>
        <TextLink to={`/company/jobs/${job.id}/applicants`}>{job.title}</TextLink>
        <p className="mt-1">
          <JobStatusBadge job={job} />
        </p>
      </>
    ),
  },
  numberColumn('Applications', 'applications'),
  numberColumn('Still meet your rules', 'eligible'),
  numberColumn('Shortlisted', 'shortlisted'),
  numberColumn('Selected', 'selected'),
  numberColumn('Selection rate', 'selectionRate', formatRate),
  numberColumn('Offers released', 'offersReleased'),
  numberColumn('Offers accepted', 'offersAccepted'),
  numberColumn('Acceptance rate', 'acceptanceRate', formatRate),
  {
    heading: 'Progress',
    render: (job) => (
      <>
        {job.rounds === 0 ? 'No rounds' : `${job.roundsFinished} of ${job.rounds} rounds finished`}
        {job.openRound && <p className="text-xs text-slate-500">Open: {job.openRound}</p>}
      </>
    ),
  },
]

const ROUND_COLUMNS = [
  {
    heading: 'Round',
    render: (round) => (
      <>
        <p className="font-medium text-slate-900">
          {round.sequenceNumber}. {round.name}
        </p>
        <p className="text-xs text-slate-500">
          {round.jobTitle}, {round.mandatory ? 'mandatory' : 'optional'}
        </p>
      </>
    ),
  },
  numberColumn('Candidates', 'candidates'),
  numberColumn('Passed', 'passed'),
  numberColumn('Failed', 'failed'),
  numberColumn('Absent', 'absent'),
  numberColumn('Qualified', 'qualificationRate', formatRate),
  numberColumn('Not qualified', 'eliminationRate', formatRate),
]

function Results({ data: { funnel, jobs, rounds } }) {
  return (
    <div className="space-y-5">
      <KeyNumbers
        items={[
          ['Shortlist rate', formatRate(funnel.shortlistRate), 'Ever shortlisted ÷ all applications'],
          ['Selection rate', formatRate(funnel.selectionRate), 'Selected ÷ all applications'],
          ['Offer acceptance', formatRate(funnel.acceptanceRate), 'Accepted ÷ accepted, declined or expired'],
          ['Offers released', funnel.offersReleased, `${funnel.offersPending} waiting for an answer`],
        ]}
      />
      <FunnelCard funnel={funnel} />
      <TableCard
        title="Jobs"
        description="Every applicant met your rules when applying. A profile or your rules can change afterwards."
        empty="You have no published job yet."
        columns={JOB_COLUMNS}
        rows={jobs}
      />
      <TableCard
        title="Rounds"
        description="Published rounds. The rates are shares of the candidates with a final result."
        empty="No results are published yet."
        columns={ROUND_COLUMNS}
        rows={rounds}
      >
        <BarChart
          label="Bar chart of the share of candidates who passed each round. The table below has the same numbers."
          horizontal
          unit="%"
          maximum={100}
          categories={rounds.map((r) => `${r.name} (${r.jobTitle})`)}
          series={[{ label: 'Qualified', values: rounds.map((r) => r.qualificationRate) }]}
        />
      </TableCard>
    </div>
  )
}

export default function AnalyticsPage() {
  const [params, setParams] = useSearchParams()
  const get = (name) => params.get(name) ?? ''
  const jobs = useFetch(getCompanyJobs)

  const address = params.toString()
  const filters = Object.fromEntries(params)
  const request = useFetch(
    useCallback(() => getCompanyAnalytics(Object.fromEntries(new URLSearchParams(address))), [address]),
  )

  const update = (changes) =>
    setParams(Object.fromEntries(Object.entries({ ...filters, ...changes }).filter(([, value]) => value)), {
      replace: true,
    })

  if (request.error?.response?.status === 404) return <CompanyProfileMissing />

  return (
    <>
      <PageHeader
        title="Analytics"
        description="Applications, rounds and offers of your own jobs."
        action={
          address && (
            <Button variant="secondary" onClick={() => setParams({}, { replace: true })}>
              Clear filters
            </Button>
          )
        }
      />
      <div className="space-y-5">
        <div className="flex flex-wrap items-center gap-3 rounded-lg border border-slate-200 bg-white p-4 shadow-xs">
          <SelectFilter
            label="Filter by job"
            allLabel="All jobs"
            options={(jobs.data ?? []).filter((job) => job.status !== 'DRAFT').map(({ id, title }) => [String(id), title])}
            value={get('jobId')}
            onChange={(jobId) => update({ jobId })}
          />
          <span className="text-sm text-slate-600">Applications received</span>
          <DateRangeFilter value={{ from: get('from'), to: get('to') }} onChange={update} />
        </div>
        <AsyncContent request={request} label="Loading analytics">
          {(data) => <Results data={data} />}
        </AsyncContent>
        <ReportDownloads role="company" reports={COMPANY_REPORTS} filters={filters} />
      </div>
    </>
  )
}
