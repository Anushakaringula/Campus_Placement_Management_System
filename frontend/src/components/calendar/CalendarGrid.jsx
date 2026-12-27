import { WEEKDAYS, todayInIndia } from '../../utils/dates'
import { eventKey } from '../../utils/calendar'
import EventButton from './EventButton'

const SHOWN_IN_MONTH = 3

/**
 * weeks: rows of seven days. With `month`, days of other months are grey and a busy day shows only its
 * first entries. Without it, every entry is shown. `onDay` shows the rest of a busy day.
 */
export default function CalendarGrid({ label, weeks, month, eventsOn, onOpen, onDay }) {
  const today = todayInIndia()

  return (
    // Focusable so keyboard users can scroll it sideways on small screens.
    <div className="overflow-x-auto" tabIndex={0} role="region" aria-label={label}>
      <table className="w-full min-w-4xl table-fixed border-collapse">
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
          {weeks.map((week) => (
            <tr key={week[0]}>
              {week.map((day) => {
                const inside = !month || day.startsWith(month)
                const events = eventsOn(day)
                const shown = month ? events.slice(0, SHOWN_IN_MONTH) : events
                return (
                  <td key={day} className={`h-28 border border-slate-200 p-1.5 align-top ${inside ? '' : 'bg-slate-50'}`}>
                    <span
                      aria-current={day === today ? 'date' : undefined}
                      className={`mb-1 inline-block rounded px-1 text-xs tabular-nums ${
                        day === today ? 'bg-navy-800 font-semibold text-white' : inside ? 'text-slate-700' : 'text-slate-500'
                      }`}
                    >
                      {Number(day.slice(8))}
                    </span>
                    <div className="space-y-1">
                      {shown.map((event) => (
                        <EventButton key={eventKey(event)} event={event} compact={Boolean(month)} onOpen={onOpen} />
                      ))}
                      {events.length > shown.length && (
                        <button
                          type="button"
                          onClick={() => onDay(day)}
                          className="px-1 text-xs font-medium text-navy-700 hover:underline"
                        >
                          {events.length - shown.length} more
                        </button>
                      )}
                    </div>
                  </td>
                )
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
