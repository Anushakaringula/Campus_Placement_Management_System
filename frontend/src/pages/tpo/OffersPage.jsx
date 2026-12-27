import { useCallback, useEffect, useState } from 'react'
import { Handshake, SearchX } from 'lucide-react'
import { useSearchParams } from 'react-router'
import { getBranches } from '../../api/branches'
import { getAllCompanies } from '../../api/companies'
import { getOfferSummary, searchOffers } from '../../api/offers'
import AsyncContent from '../../components/AsyncContent'
import Button from '../../components/Button'
import Card from '../../components/Card'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import OfferStatusBadge from '../../components/OfferStatusBadge'
import PageHeader from '../../components/PageHeader'
import Pagination from '../../components/Pagination'
import SelectFilter from '../../components/SelectFilter'
import StatList from '../../components/StatList'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDateTime, formatSalary, formatTimestampDate } from '../../utils/format'
import { OFFER_STATUS_OPTIONS, offerStats } from '../../utils/offers'

const SEARCH_DELAY = 300
const FILTERS = ['search', 'companyId', 'branch', 'status']

/** The link carries the filters, for the "Back to offers" link. */
const columns = (filters) => [
  {
    heading: 'Student',
    render: (o) => (
      <>
        <TextLink to={`/tpo/offers/${o.id}`} state={{ filters }}>
          {o.studentName}
        </TextLink>
        <p className="text-xs text-slate-500">
          {o.rollNumber}, {o.branch}
        </p>
      </>
    ),
  },
  { heading: 'Status', render: (o) => <OfferStatusBadge status={o.status} /> },
  {
    heading: 'Offer',
    render: (o) => (
      <>
        {o.jobTitle}
        <p className="text-xs text-slate-500">{o.companyName}</p>
      </>
    ),
  },
  { heading: 'Compensation', render: (o) => formatSalary(o.annualCompensation) },
  { heading: 'Released on', render: (o) => formatTimestampDate(o.releasedAt) },
  { heading: 'Acceptance deadline', render: (o) => formatDateTime(o.acceptanceDeadline) },
]

function Summary() {
  const request = useFetch(getOfferSummary)

  return (
    <AsyncContent request={request} label="Loading offer numbers">
      {({ offers, selectedStudents }) => (
        <div className="grid items-start gap-5 lg:grid-cols-2">
          <Card title="Offers" description="A student can have more than one.">
            <StatList items={offerStats(offers)} />
          </Card>
          <Card title="Students" description="Each student counts once.">
            <StatList
              items={[
                ['Selected', selectedStudents],
                ['Accepted an offer', offers.studentsWithAcceptedOffer],
                ['Selected, nothing accepted yet', selectedStudents - offers.studentsWithAcceptedOffer],
              ]}
            />
          </Card>
        </div>
      )}
    </AsyncContent>
  )
}

/** The server filters the offers and splits them into pages. All choices are in the address. */
export default function OffersPage() {
  const [params, setParams] = useSearchParams()
  const get = (name) => params.get(name) ?? ''
  const search = get('search')
  const [query, setQuery] = useState(search)
  const page = Math.max(0, Math.trunc(Number(get('page'))) || 0)
  const isFiltered = FILTERS.some((name) => get(name))
  const companies = useFetch(getAllCompanies)
  const branches = useFetch(getBranches)

  const address = params.toString()
  const request = useFetch(
    useCallback(() => searchOffers({ ...Object.fromEntries(new URLSearchParams(address)), page }), [address, page]),
  )

  /** Every change except the page itself goes back to the first page. */
  const update = (changes) => {
    const next = { ...Object.fromEntries(params), page: '', ...changes }
    setParams(Object.fromEntries(Object.entries(next).filter(([, value]) => value)), { replace: true })
  }

  // Waits until typing stops, so a word is one request and not one per letter.
  useEffect(() => {
    if (query.trim() === search) return undefined
    const timer = setTimeout(() => update({ search: query.trim() }), SEARCH_DELAY)
    return () => clearTimeout(timer)
  })

  const clear = () => {
    setQuery('')
    setParams({}, { replace: true })
  }

  return (
    <>
      <PageHeader
        title="Offers"
        description="Offers of every company. Only the company and the student can change one."
        action={
          isFiltered && (
            <Button variant="secondary" onClick={clear}>
              Clear filters
            </Button>
          )
        }
      />
      <div className="space-y-5">
        <Summary />
        <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
          <ListToolbar
            label="Search offers"
            placeholder="Search student or roll number"
            query={query}
            onQueryChange={setQuery}
            shown={request.data?.items.length ?? 0}
            total={request.data?.totalItems ?? 0}
          >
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
              label="Filter by status"
              allLabel="All statuses"
              options={OFFER_STATUS_OPTIONS}
              value={get('status')}
              onChange={(status) => update({ status })}
            />
          </ListToolbar>
          <AsyncContent request={request} label="Loading offers">
            {({ items, totalPages }) => (
              <>
                {items.length > 0 ? (
                  <DataTable label="Offers table" columns={columns(address && `?${address}`)} rows={items} />
                ) : isFiltered || page > 0 ? (
                  <EmptyState icon={SearchX} title="No matching offers" description="Try another search or filter." />
                ) : (
                  <EmptyState
                    icon={Handshake}
                    title="No offers yet"
                    description="Offers appear here when a company releases them to selected students."
                  />
                )}
                <Pagination page={page} totalPages={totalPages} onChange={(next) => update({ page: String(next) })} />
              </>
            )}
          </AsyncContent>
        </div>
      </div>
    </>
  )
}
