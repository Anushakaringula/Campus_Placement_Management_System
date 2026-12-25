import { useState } from 'react'
import { Link } from 'react-router'
import { CalendarDays, Plus, SearchX } from 'lucide-react'
import { getSlots } from '../../api/slots'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import DateRangeFilter from '../../components/DateRangeFilter'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import SelectFilter from '../../components/SelectFilter'
import SlotCalendar from '../../components/SlotCalendar'
import SlotStatusBadge from '../../components/SlotStatusBadge'
import TextLink from '../../components/TextLink'
import ViewToggle from '../../components/ViewToggle'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { formatTimeRange, formatTimestampDate, isWithinDates } from '../../utils/format'
import { matchesSearch } from '../../utils/jobs'
import { SLOT_STATUSES, displaySlotStatus } from '../../utils/slots'

const linkTo = (slot) => `/tpo/slots/${slot.id}`

const COLUMNS = [
  { heading: 'Date', render: (slot) => <TextLink to={linkTo(slot)}>{formatTimestampDate(slot.startAt)}</TextLink> },
  { heading: 'Time', render: formatTimeRange },
  { heading: 'Status', render: (slot) => <SlotStatusBadge slot={slot} /> },
  { heading: 'Company', render: (slot) => slot.companyName ?? 'None' },
  {
    heading: 'Notes',
    render: (slot) => {
      const text = slot.blockReason ?? slot.notes
      return text ? <span className="block max-w-72 truncate" title={text}>{text}</span> : 'None'
    },
  },
]

export default function SlotsPage() {
  const request = useFetch(getSlots)
  const [view, setView] = useState('calendar')
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [dates, setDates] = useState({ from: '', to: '' })

  return (
    <>
      <PageHeader
        title="Drive calendar"
        description="Times when a placement drive can take place. Companies request the available ones."
        action={
          <Link to="/tpo/slots/new" className={buttonClass()}>
            <Plus className="size-4" aria-hidden="true" />
            Create slot
          </Link>
        }
      />
      <AsyncContent request={request} label="Loading slots">
        {(slots) => {
          const matches = slots.filter(
            (slot) =>
              matchesSearch(slot, ['companyName'], query) &&
              (!status || displaySlotStatus(slot) === status) &&
              isWithinDates(slot.startAt, dates),
          )
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {slots.length === 0 ? (
                <EmptyState
                  icon={CalendarDays}
                  title="No slots yet"
                  description="Create a slot so that companies can request a placement drive."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search slots"
                    placeholder="Search company"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={slots.length}
                  >
                    <SelectFilter
                      label="Filter by status"
                      allLabel="All statuses"
                      options={Object.entries(SLOT_STATUSES).map(([key, { label }]) => [key, label])}
                      value={status}
                      onChange={setStatus}
                    />
                    <DateRangeFilter value={dates} onChange={setDates} />
                    <ViewToggle value={view} onChange={setView} />
                  </ListToolbar>
                  {matches.length === 0 && (
                    <EmptyState icon={SearchX} title="No matching slots" description="Try another company, status or date." />
                  )}
                  {matches.length > 0 && view === 'list' && (
                    <DataTable label="Slots table" columns={COLUMNS} rows={matches} />
                  )}
                  {/* The key opens the month of the first match again after a filter changes. */}
                  {matches.length > 0 && view === 'calendar' && (
                    <SlotCalendar key={[query, status, dates.from, dates.to].join()} slots={matches} linkTo={linkTo} />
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
