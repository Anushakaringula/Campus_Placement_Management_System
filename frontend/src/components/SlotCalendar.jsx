import { useState } from 'react'
import { Link } from 'react-router'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import { formatDate, formatTimeRange } from '../utils/format'
import { SLOT_STATUSES, displaySlotStatus, todayInIndia } from '../utils/slots'
import Button from './Button'
import { TONES } from './tones'

const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

const iso = (date) => date.toISOString().slice(0, 10)
const firstDay = (month) => new Date(`${month}-01T00:00:00Z`)

/** `month` is YYYY-MM. All arithmetic is in UTC, so the browser's time zone cannot shift a day. */
function addMonths(month, count) {
  const date = firstDay(month)
  date.setUTCMonth(date.getUTCMonth() + count)
  return iso(date).slice(0, 7)
}

const monthName = (month) =>
  new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(firstDay(month))

/** Weeks from Monday to Sunday as YYYY-MM-DD, including the days of other months that complete them. */
function weeksOf(month) {
  const date = firstDay(month)
  date.setUTCDate(1 - ((date.getUTCDay() + 6) % 7))
  const weeks = []
  do {
    weeks.push(
      WEEKDAYS.map(() => {
        const day = iso(date)
        date.setUTCDate(date.getUTCDate() + 1)
        return day
      }),
    )
  } while (iso(date).slice(0, 7) === month)
  return weeks
}

function SlotEntry({ slot, to }) {
  // Companies only receive available slots, which have no status field.
  const { label, tone } = SLOT_STATUSES[slot.status ? displaySlotStatus(slot) : 'AVAILABLE']
  const time = formatTimeRange(slot)
  const detail = slot.companyName ?? label

  return (
    <Link
      to={to}
      aria-label={[formatDate(slot.startAt.slice(0, 10)), time, label, slot.companyName].filter(Boolean).join(', ')}
      title={`${time}, ${label}`}
      className={`block rounded px-1.5 py-1 text-xs ring-1 ring-inset hover:underline ${TONES[tone]}`}
    >
      <span className="block font-medium tabular-nums">
        {slot.startAt.slice(11, 16)}–{slot.endAt.slice(11, 16)}
      </span>
      <span className="block truncate">{detail}</span>
    </Link>
  )
}

/** One month of slots, sorted by start. It opens at the first slot from today on. `linkTo(slot)` is where a slot leads. */
export default function SlotCalendar({ slots, linkTo }) {
  const today = todayInIndia()
  const [month, setMonth] = useState(() =>
    (slots.find((slot) => slot.startAt >= today)?.startAt ?? today).slice(0, 7),
  )

  const slotsOn = (day) => slots.filter((slot) => slot.startAt.startsWith(day))

  return (
    <div className="p-4">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h2 aria-live="polite" className="text-sm font-semibold text-slate-900">
          {monthName(month)}
        </h2>
        <div className="flex gap-2">
          <Button variant="secondary" onClick={() => setMonth(today.slice(0, 7))}>
            Today
          </Button>
          <Button variant="secondary" aria-label="Previous month" onClick={() => setMonth(addMonths(month, -1))}>
            <ChevronLeft className="size-4" aria-hidden="true" />
          </Button>
          <Button variant="secondary" aria-label="Next month" onClick={() => setMonth(addMonths(month, 1))}>
            <ChevronRight className="size-4" aria-hidden="true" />
          </Button>
        </div>
      </div>
      {/* Focusable so keyboard users can scroll it sideways on small screens. */}
      <div className="overflow-x-auto" tabIndex={0} role="region" aria-label={`Slots in ${monthName(month)}`}>
        <table className="w-full min-w-3xl table-fixed border-collapse">
          <thead>
            <tr>
              {WEEKDAYS.map((day) => (
                <th key={day} scope="col" className="border border-slate-200 bg-slate-50 px-2 py-2 text-left text-xs font-medium text-slate-600">
                  {day}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {weeksOf(month).map((week) => (
              <tr key={week[0]}>
                {week.map((day) => {
                  const inMonth = day.startsWith(month)
                  return (
                    <td key={day} className={`h-24 border border-slate-200 p-1.5 align-top ${inMonth ? '' : 'bg-slate-50'}`}>
                      <span
                        aria-current={day === today ? 'date' : undefined}
                        className={`mb-1 inline-block rounded px-1 text-xs tabular-nums ${
                          day === today ? 'bg-navy-800 font-semibold text-white' : inMonth ? 'text-slate-700' : 'text-slate-500'
                        }`}
                      >
                        {Number(day.slice(8))}
                      </span>
                      <div className="space-y-1">
                        {slotsOn(day).map((slot) => (
                          <SlotEntry key={slot.id} slot={slot} to={linkTo(slot)} />
                        ))}
                      </div>
                    </td>
                  )
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
