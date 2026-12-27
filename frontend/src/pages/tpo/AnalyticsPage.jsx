import { useCallback, useState } from 'react'
import { useSearchParams } from 'react-router'
import { getTpoAnalytics } from '../../api/analytics'
import { getBranches } from '../../api/branches'
import { getAllCompanies } from '../../api/companies'
import AsyncContent from '../../components/AsyncContent'
import BarChart from '../../components/BarChart'
import Button from '../../components/Button'
import Card from '../../components/Card'
import DateRangeFilter from '../../components/DateRangeFilter'
import DriveStatusBadge from '../../components/DriveStatusBadge'
import FunnelCard from '../../components/FunnelCard'
import PageHeader from '../../components/PageHeader'
import ReportDownloads from '../../components/ReportDownloads'
import SelectFilter from '../../components/SelectFilter'
import TableCard from '../../components/TableCard'
import TextLink from '../../components/TextLink'
import CountsCard from '../../components/dashboard/CountsCard'
import KeyNumbers from '../../components/dashboard/KeyNumbers'
import { useFetch } from '../../hooks/useFetch'
import { formatMonth, formatPackage, formatRate, numberColumn, TPO_REPORTS } from '../../utils/analytics'
import { formatDate, plural } from '../../utils/format'

const groupColumns = (heading) => [
  { heading, render: (g) => <span className="font-medium text-slate-900">{g.label}</span> },
  numberColumn('Students', 'students'),
  numberColumn('Verified', 'verified'),
  numberColumn('Applied', 'applicants'),
  numberColumn('Selected', 'selected'),
  numberColumn('Accepted an offer', 'accepted'),
  numberColumn('Placed', 'placed'),
  numberColumn('Placement rate', 'placementRate', formatRate),
  numberColumn('Highest package', 'highest', formatPackage),
  numberColumn('Average', 'average', formatPackage),
  numberColumn('Median', 'median', formatPackage),
]

const COMPANY_COLUMNS = [
  { heading: 'Company', render: (c) => <TextLink to={`/tpo/companies/${c.id}`}>{c.companyName}</TextLink> },
  numberColumn('Jobs', 'jobs'),
  numberColumn('Applications', 'applications'),
  numberColumn('Shortlisted', 'shortlisted'),
  numberColumn('Selected', 'selected'),
  numberColumn('Selection rate', 'selectionRate', formatRate),
  numberColumn('Offers released', 'offersReleased'),
  numberColumn('Offers accepted', 'offersAccepted'),
  numberColumn('Acceptance rate', 'acceptanceRate', formatRate),
  numberColumn('Highest accepted', 'highest', formatPackage),
]

const MONTH_COLUMNS = [
  { heading: 'Month', render: (m) => formatMonth(m.month) },
  numberColumn('Applications', 'applications'),
  numberColumn('Offers released', 'offersReleased'),
  numberColumn('Offers accepted', 'offersAccepted'),
  numberColumn('Students with a first accepted offer', 'newStudents'),
]

const DRIVE_COLUMNS = [
  {
    heading: 'Drive',
    render: (d) => (
      <>
        <TextLink to={`/tpo/drives/${d.id}`}>{d.title}</TextLink>
        <p className="text-xs text-slate-500">{d.companyName}</p>
      </>
    ),
  },
  { heading: 'Date', render: (d) => formatDate(d.driveDate) },
  { heading: 'Status', render: (d) => <DriveStatusBadge status={d.status} /> },
  numberColumn('Jobs', 'jobs'),
  numberColumn('Applications', 'applications'),
  numberColumn('Selected', 'selected'),
  numberColumn('Success rate', 'selectionRate', formatRate),
  numberColumn('Offers accepted', 'offersAccepted'),
]

const withId = (rows, field) => rows.map((row) => ({ ...row, id: row[field] }))

function Definitions({ placedFromAcceptance }) {
  const terms = [
    [
      'Placed',
      `Students who ${placedFromAcceptance ? 'accepted at least one offer' : 'were selected by at least one company'}. The placement policy decides this. Each student counts once.`,
    ],
    ['Placement rate', 'Placed students ÷ all registered student profiles that match the branch and batch filters.'],
    ['Selected', 'In student numbers each student counts once. In application numbers a student selected by two companies counts twice.'],
    ['Shortlisted', 'Applications that were ever shortlisted, also if they were rejected or withdrawn later.'],
    ['Selection and success rate', 'Selected applications ÷ all applications.'],
    ['Acceptance rate', 'Accepted offers ÷ offers that were accepted, declined or expired. Waiting and revoked offers are left out.'],
    ['Packages', 'Only accepted offers. Each student counts once, with the best accepted package.'],
    ['Eligible, not placed', 'Placed by no company, and allowed to apply by the placement policy. Follows only the branch and batch filters.'],
    ['Dates', 'Choose applications by the day they were sent. What came out of them counts, also if it happened later.'],
  ]
  return (
    <details className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <summary className="cursor-pointer px-5 py-4 text-sm font-semibold text-slate-900">How these numbers are counted</summary>
      <dl className="grid gap-x-8 gap-y-4 border-t border-slate-200 p-5 text-sm md:grid-cols-2">
        {terms.map(([term, meaning]) => (
          <div key={term}>
            <dt className="font-medium text-slate-900">{term}</dt>
            <dd className="mt-0.5 text-slate-600">{meaning}</dd>
          </div>
        ))}
      </dl>
      <p className="px-5 pb-5 text-sm">
        <TextLink to="/tpo/placement-policy">Placement policy</TextLink>
      </p>
    </details>
  )
}

function Charts({ funnel, branches, months }) {
  return (
    <>
      <div className="grid items-start gap-5 lg:grid-cols-2">
        <FunnelCard funnel={funnel} />
        <Card title="Placement rate by branch" description="Placed students as a share of all students of the branch.">
          {branches.length > 0 ? (
            <BarChart
              label="Bar chart of the placement rate of each branch. The branch table has the same numbers."
              horizontal
              unit="%"
              maximum={100}
              categories={branches.map((b) => b.label)}
              series={[{ label: 'Placed', values: branches.map((b) => b.placementRate) }]}
            />
          ) : (
            <p className="py-6 text-center text-sm text-slate-500">No student matches the filters.</p>
          )}
        </Card>
      </div>
      <TableCard
        title="Monthly trend"
        description="Each event in its own month. At most the last 24 months."
        empty="No applications match the filters."
        columns={MONTH_COLUMNS}
        rows={withId([...months].reverse(), 'month')}
      >
        <BarChart
          label="Bar chart of offers released and accepted in each month. The table below has the same numbers."
          categories={months.map((m) => formatMonth(m.month))}
          series={[
            { label: 'Offers released', values: months.map((m) => m.offersReleased) },
            { label: 'Offers accepted', values: months.map((m) => m.offersAccepted) },
          ]}
        />
      </TableCard>
    </>
  )
}

/** Everything that did not fit into the four numbers at the top. */
const details = ({ students, funnel, activity }) => [
  {
    title: 'Students',
    items: [
      ['Registered', students.students],
      ['Verified', students.verified],
      ['Selected', students.selected],
      ['Accepted an offer', students.accepted],
      ['Offers from several jobs', students.multipleOffers],
      ['Eligible, not placed', students.eligibleUnplaced],
    ],
    note: 'Each student counts once.',
  },
  {
    title: 'Accepted packages',
    items: [
      ['Highest', formatPackage(students.highest)],
      ['Average', formatPackage(students.average)],
      ['Median', formatPackage(students.median)],
    ],
    note: 'Per year. The best accepted offer of each student.',
  },
  {
    title: 'Offers',
    items: [
      ['Released', funnel.offersReleased],
      ['Waiting', funnel.offersPending],
      ['Accepted', funnel.offersAccepted],
      ['Declined', funnel.offersDeclined],
      ['Expired', funnel.offersExpired],
      ['Revoked', funnel.offersRevoked],
    ],
    note: 'A student can have more than one.',
  },
  {
    title: 'Recruitment activity',
    items: [
      ['Companies', activity.companies],
      ['Participating', activity.participatingCompanies],
      ['Published jobs', activity.jobs],
      ['Placement drives', activity.drives],
      ['Completed drives', activity.completedDrives],
    ],
    note: 'Follows only the company filter.',
  },
]

const TABLES = [
  ['branches', 'Branches'],
  ['batches', 'Batches'],
  ['companies', 'Companies'],
  ['drives', 'Drives'],
]

/** One long table at a time, so the page stays short. */
function Tables({ data: { branches, batches, companies, drives } }) {
  const [shown, setShown] = useState('branches')

  return (
    <div className="space-y-3">
      <div role="group" aria-label="Table" className="flex w-fit max-w-full flex-wrap rounded-md border border-slate-300 bg-white p-0.5">
        {TABLES.map(([key, label]) => (
          <button
            key={key}
            type="button"
            aria-pressed={shown === key}
            onClick={() => setShown(key)}
            className={`rounded px-3 py-1.5 text-sm font-medium ${
              shown === key ? 'bg-navy-800 text-white' : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            {label}
          </button>
        ))}
      </div>
      {shown === 'branches' && (
        <TableCard title="Branches" empty="No student matches the filters." columns={groupColumns('Branch')} rows={withId(branches, 'label')} />
      )}
      {shown === 'batches' && (
        <TableCard title="Graduation batches" empty="No student matches the filters." columns={groupColumns('Batch')} rows={withId(batches, 'label')} />
      )}
      {shown === 'companies' && (
        <TableCard title="Companies" empty="No company is registered yet." columns={COMPANY_COLUMNS} rows={companies} />
      )}
      {shown === 'drives' && (
        <TableCard
          title="Placement drives"
          description="The newest 20 drives that were not cancelled. The numbers come from the jobs of the drive."
          empty="There is no placement drive yet."
          columns={DRIVE_COLUMNS}
          rows={drives}
        />
      )}
    </div>
  )
}

function Results({ data }) {
  const { students, funnel } = data
  return (
    <div className="space-y-5">
      <KeyNumbers
        items={[
          ['Placed students', students.placed, `of ${plural(students.students, 'student')}`],
          ['Placement rate', formatRate(students.placementRate)],
          ['Median package', formatPackage(students.median), 'Accepted offers, per year'],
          ['Offer acceptance', formatRate(funnel.acceptanceRate), `${funnel.offersAccepted} accepted`],
        ]}
      />
      <Charts {...data} />
      <CountsCard rows={details(data)} />
      <Tables data={data} />
      <Definitions placedFromAcceptance={data.placedFromAcceptance} />
    </div>
  )
}

/** All filters are in the address, so a view can be bookmarked. The reports use the same ones. */
export default function AnalyticsPage() {
  const [params, setParams] = useSearchParams()
  const get = (name) => params.get(name) ?? ''
  const companies = useFetch(getAllCompanies)
  const branches = useFetch(getBranches)

  const address = params.toString()
  const filters = Object.fromEntries(params)
  const request = useFetch(
    useCallback(() => getTpoAnalytics(Object.fromEntries(new URLSearchParams(address))), [address]),
  )

  const update = (changes) =>
    setParams(Object.fromEntries(Object.entries({ ...filters, ...changes }).filter(([, value]) => value)), {
      replace: true,
    })

  return (
    <>
      <PageHeader
        title="Analytics and reports"
        description="Placements, packages and recruitment in numbers."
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
            label="Filter by company"
            allLabel="All companies"
            options={(companies.data ?? []).map(({ id, companyName }) => [String(id), companyName])}
            value={get('companyId')}
            onChange={(companyId) => update({ companyId })}
          />
          <SelectFilter
            label="Filter by branch"
            allLabel="All branches"
            options={(branches.data ?? []).map(({ code }) => [code, code])}
            value={get('branch')}
            onChange={(branch) => update({ branch })}
          />
          <SelectFilter
            label="Filter by batch"
            allLabel="All batches"
            options={(request.data?.graduationYears ?? []).map((year) => [String(year), String(year)])}
            value={get('graduationYear')}
            onChange={(graduationYear) => update({ graduationYear })}
          />
          <span className="text-sm text-slate-600">Applications sent</span>
          <DateRangeFilter value={{ from: get('from'), to: get('to') }} onChange={update} />
        </div>
        <AsyncContent request={request} label="Loading analytics">
          {(data) => <Results data={data} />}
        </AsyncContent>
        <ReportDownloads role="tpo" reports={TPO_REPORTS} filters={filters} />
      </div>
    </>
  )
}
