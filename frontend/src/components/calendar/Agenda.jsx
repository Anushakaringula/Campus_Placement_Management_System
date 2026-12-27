import { CalendarDays } from 'lucide-react'
import { eventKey } from '../../utils/calendar'
import { todayInIndia } from '../../utils/dates'
import { formatDate } from '../../utils/format'
import EmptyState from '../EmptyState'
import EventButton from './EventButton'

/** The days that have entries, one below the other. */
export default function Agenda({ days, eventsOn, onOpen }) {
  const today = todayInIndia()
  const busy = days.filter((day) => eventsOn(day).length > 0)

  if (busy.length === 0) {
    return <EmptyState icon={CalendarDays} title="Nothing in these days" description="Try another period or show more types." />
  }

  return (
    <ol className="divide-y divide-slate-100">
      {busy.map((day) => (
        <li key={day} className="grid gap-3 py-4 sm:grid-cols-[9rem_1fr]">
          <h3 className="text-sm font-semibold text-slate-900">
            {formatDate(day)}
            {day === today && <span className="ml-2 font-normal text-slate-500">Today</span>}
          </h3>
          <div className="min-w-0 space-y-2">
            {eventsOn(day).map((event) => (
              <EventButton key={eventKey(event)} event={event} onOpen={onOpen} />
            ))}
          </div>
        </li>
      ))}
    </ol>
  )
}
