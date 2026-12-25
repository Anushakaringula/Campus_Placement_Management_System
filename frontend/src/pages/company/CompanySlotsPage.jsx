import { useState } from 'react'
import { CalendarDays, SearchX } from 'lucide-react'
import { getAvailableSlots } from '../../api/slots'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import DateRangeFilter from '../../components/DateRangeFilter'
import EmptyState from '../../components/EmptyState'
import PageHeader from '../../components/PageHeader'
import SlotCalendar from '../../components/SlotCalendar'
import TextLink from '../../components/TextLink'
import ViewToggle from '../../components/ViewToggle'
import { useFetch } from '../../hooks/useFetch'
import { formatPeriod, formatTimeRange, formatTimestampDate, isWithinDates } from '../../utils/format'

const linkTo = (slot) => `/company/slots/${slot.id}/book`

const COLUMNS = [
  { heading: 'Date', render: (slot) => formatTimestampDate(slot.startAt) },
  { heading: 'Time', render: formatTimeRange },
  {
    heading: 'Action',
    render: (slot) => (
      <TextLink to={linkTo(slot)} aria-label={`Request ${formatPeriod(slot)}`}>
        Request slot
      </TextLink>
    ),
  },
]

export default function CompanySlotsPage() {
  const request = useFetch(getAvailableSlots)
  const [view, setView] = useState('calendar')
  const [dates, setDates] = useState({ from: '', to: '' })

  return (
    <>
      <PageHeader
        title="Book a drive slot"
        description="Choose an available time to request a placement drive. All times are Indian time (IST)."
      />
      <AsyncContent request={request} label="Loading available slots">
        {(slots) => {
          const matches = slots.filter((slot) => isWithinDates(slot.startAt, dates))
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {slots.length === 0 ? (
                <EmptyState
                  icon={CalendarDays}
                  title="No available slots"
                  description="The placement office has not opened any more times yet. Please check again later."
                />
              ) : (
                <>
                  <div className="flex flex-wrap items-center gap-3 border-b border-slate-200 p-4">
                    <DateRangeFilter value={dates} onChange={setDates} />
                    <ViewToggle value={view} onChange={setView} />
                    <p role="status" className="ml-auto text-sm text-slate-500 tabular-nums">
                      {matches.length} of {slots.length} shown
                    </p>
                  </div>
                  {matches.length === 0 && (
                    <EmptyState icon={SearchX} title="No available slots in these dates" description="Try other dates." />
                  )}
                  {matches.length > 0 && view === 'list' && (
                    <DataTable label="Available slots table" columns={COLUMNS} rows={matches} />
                  )}
                  {matches.length > 0 && view === 'calendar' && (
                    <SlotCalendar key={`${dates.from},${dates.to}`} slots={matches} linkTo={linkTo} />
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
