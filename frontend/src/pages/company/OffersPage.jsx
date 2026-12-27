import { useState } from 'react'
import { Handshake, SearchX } from 'lucide-react'
import { getCompanyOffers } from '../../api/offers'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import OfferStatusBadge from '../../components/OfferStatusBadge'
import PageHeader from '../../components/PageHeader'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDateTime, formatSalary, formatTimestampDate } from '../../utils/format'
import { matchesSearch } from '../../utils/jobs'
import { OFFER_STATUS_OPTIONS } from '../../utils/offers'

const COLUMNS = [
  {
    heading: 'Student',
    render: (o) => (
      <>
        <TextLink to={`/company/offers/${o.id}`}>{o.studentName}</TextLink>
        <p className="text-xs text-slate-500">{o.rollNumber}</p>
      </>
    ),
  },
  { heading: 'Status', render: (o) => <OfferStatusBadge status={o.status} /> },
  { heading: 'Job title', render: (o) => o.jobTitle },
  { heading: 'Compensation', render: (o) => formatSalary(o.annualCompensation) },
  { heading: 'Released on', render: (o) => formatTimestampDate(o.releasedAt) },
  { heading: 'Acceptance deadline', render: (o) => formatDateTime(o.acceptanceDeadline) },
]

export default function OffersPage() {
  const request = useFetch(getCompanyOffers)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')

  return (
    <>
      <PageHeader title="Offers" description="To release an offer, open an applicant whom you have selected." />
      <AsyncContent request={request} label="Loading offers">
        {(offers) => {
          const matches = offers.filter(
            (o) => matchesSearch(o, ['studentName', 'rollNumber', 'jobTitle'], query) && (!status || o.status === status),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {offers.length === 0 ? (
                <EmptyState
                  icon={Handshake}
                  title="No offers yet"
                  description="Select an applicant first. Then you can release an offer from the applicant's page."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search offers"
                    placeholder="Search student, roll number or job"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={offers.length}
                  >
                    <SelectFilter
                      label="Filter by status"
                      allLabel="All statuses"
                      options={OFFER_STATUS_OPTIONS}
                      value={status}
                      onChange={setStatus}
                    />
                  </ListToolbar>
                  {matches.length > 0 ? (
                    <DataTable label="Offers table" columns={COLUMNS} rows={matches} />
                  ) : (
                    <EmptyState icon={SearchX} title="No matching offers" description="Try another search or status." />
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
