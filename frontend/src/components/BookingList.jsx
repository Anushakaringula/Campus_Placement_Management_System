import { useState } from 'react'
import { ClipboardList, SearchX } from 'lucide-react'
import { useSearchParams } from 'react-router'
import { BOOKING_STATUSES } from '../utils/bookings'
import { DRIVE_MODES } from '../utils/drives'
import { formatPeriod, formatTimestampDate } from '../utils/format'
import { matchesSearch } from '../utils/jobs'
import AsyncContent from './AsyncContent'
import BookingStatusBadge from './BookingStatusBadge'
import DataTable from './DataTable'
import EmptyState from './EmptyState'
import ListToolbar from './ListToolbar'
import SelectFilter from './SelectFilter'
import TextLink from './TextLink'

const COMPANY = { heading: 'Company', render: (booking) => booking.companyName }

/** Booking requests for the TPO and for one company. The status filter is in the address, so dashboards can link to it. */
export default function BookingList({ request, basePath, showCompany = false, emptyDescription }) {
  const [query, setQuery] = useState('')
  const [params, setParams] = useSearchParams()
  const status = params.get('status') ?? ''

  const columns = [
    { heading: 'Drive title', render: (booking) => <TextLink to={`${basePath}/${booking.id}`}>{booking.driveTitle}</TextLink> },
    ...(showCompany ? [COMPANY] : []),
    { heading: 'Status', render: (booking) => <BookingStatusBadge status={booking.status} /> },
    {
      heading: 'Requested slot',
      render: (booking) => formatPeriod({ startAt: booking.requestedStartAt, endAt: booking.requestedEndAt }),
    },
    { heading: 'Mode', render: (booking) => DRIVE_MODES[booking.mode] },
    { heading: 'Requested on', render: (booking) => formatTimestampDate(booking.requestedAt) },
  ]

  return (
    <AsyncContent request={request} label="Loading booking requests">
      {(bookings) => {
        const matches = bookings.filter(
          (booking) =>
            matchesSearch(booking, ['driveTitle', 'companyName'], query) && (!status || booking.status === status),
        )
        return (
          <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
            {bookings.length === 0 ? (
              <EmptyState icon={ClipboardList} title="No booking requests yet" description={emptyDescription} />
            ) : (
              <>
                <ListToolbar
                  label="Search booking requests"
                  placeholder={showCompany ? 'Search title or company' : 'Search title'}
                  query={query}
                  onQueryChange={setQuery}
                  shown={matches.length}
                  total={bookings.length}
                >
                  <SelectFilter
                    label="Filter by status"
                    allLabel="All statuses"
                    options={Object.entries(BOOKING_STATUSES).map(([key, { label }]) => [key, label])}
                    value={status}
                    onChange={(value) => setParams(value ? { status: value } : {}, { replace: true })}
                  />
                </ListToolbar>
                {matches.length > 0 ? (
                  <DataTable label="Booking requests table" columns={columns} rows={matches} />
                ) : (
                  <EmptyState icon={SearchX} title="No matching requests" description="Try another search or status." />
                )}
              </>
            )}
          </div>
        )
      }}
    </AsyncContent>
  )
}
