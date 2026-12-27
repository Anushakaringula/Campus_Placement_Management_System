import { TriangleAlert } from 'lucide-react'
import { EVENT_TYPES, eventSubject, eventTime, eventTitle, isCancelled } from '../../utils/calendar'
import { formatDate, formatTime } from '../../utils/format'

/** One entry. In a month there is room for one line only. */
export default function EventButton({ event, compact = false, withTime = compact, onOpen }) {
  const { label, color } = EVENT_TYPES[event.type]
  const title = eventTitle(event)
  const subject = eventSubject(event)
  const cancelled = isCancelled(event)
  return (
    <button
      type="button"
      onClick={() => onOpen(event)}
      style={{ borderLeftColor: color }}
      className={`block w-full rounded border border-l-4 border-slate-200 bg-white text-left hover:bg-slate-50 ${
        compact ? 'px-1.5 py-0.5 text-xs' : 'px-3 py-2 text-sm'
      }`}
    >
      <span className="sr-only">{formatDate(event.startAt.slice(0, 10))}, </span>
      <span className="flex items-center gap-1">
        {event.conflicts.length > 0 && <TriangleAlert className="size-3.5 shrink-0 text-red-600" aria-hidden="true" />}
        {withTime && !event.allDay && <span className="shrink-0 text-slate-500 tabular-nums">{formatTime(event.startAt)}</span>}
        <span className={`truncate font-medium ${cancelled ? 'text-slate-500 line-through' : 'text-slate-900'}`}>{title}</span>
      </span>
      {cancelled && <span className="sr-only">, cancelled</span>}
      {event.conflicts.length > 0 && <span className="sr-only">, conflict</span>}
      {compact ? (
        <span className="sr-only">
          , {eventTime(event)}, {label}
          {subject && `, ${subject}`}
        </span>
      ) : (
        <>
          <span className="block text-xs text-slate-600">{eventTime(event)}</span>
          {subject && <span className="block truncate text-xs text-slate-500">{subject}</span>}
          <span className="block text-xs text-slate-500">{label}</span>
        </>
      )}
    </button>
  )
}
