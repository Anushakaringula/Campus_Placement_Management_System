import { useEffect, useId, useRef } from 'react'
import { Link } from 'react-router'
import { EVENT_TYPES, eventLink, eventStatus, eventSubject, eventTime, eventTitle } from '../../utils/calendar'
import { DRIVE_MODES } from '../../utils/drives'
import { formatDate } from '../../utils/format'
import Badge from '../Badge'
import Button from '../Button'
import DetailList from '../DetailList'
import { buttonClass } from '../buttonStyles'

/** Mount this to open it. Nothing can be changed here: the button leads to the page of the record. */
export default function EventDialog({ role, event, onClose }) {
  const ref = useRef(null)
  const id = useId()
  const [status, tone] = eventStatus(event)
  const [path, action] = eventLink(role, event)

  useEffect(() => {
    const dialog = ref.current
    dialog.showModal()
    return () => dialog.close()
  }, [])

  const details = [
    ['Date', formatDate(event.startAt.slice(0, 10))],
    ['Time', event.allDay ? eventTime(event) : `${eventTime(event)} IST`],
    event.jobTitle && event.jobTitle !== event.title && ['Job', event.jobTitle],
    event.type === 'SLOT' ? event.title && ['Note', event.title] : ['With', eventSubject(event)],
    event.mode && ['Mode', DRIVE_MODES[event.mode]],
    event.place && ['Place', event.place],
  ]

  return (
    <dialog
      ref={ref}
      aria-labelledby={id}
      onCancel={(e) => {
        e.preventDefault()
        onClose()
      }}
      className="m-auto w-full max-w-md rounded-lg border border-slate-200 bg-white p-6 text-left shadow-lg backdrop:bg-slate-900/50"
    >
      <p className="flex items-center gap-2 text-sm text-slate-600">
        <span className="size-2.5 rounded-full" style={{ backgroundColor: EVENT_TYPES[event.type].color }} aria-hidden="true" />
        {EVENT_TYPES[event.type].label}
      </p>
      <div className="mt-1 mb-4 flex flex-wrap items-center gap-3">
        <h2 id={id} className="text-base font-semibold break-words text-slate-900">
          {eventTitle(event)}
        </h2>
        <Badge tone={tone}>{status}</Badge>
      </div>
      <DetailList stacked items={details.filter(Boolean)} />
      {event.conflicts.length > 0 && (
        <div role="note" className="mt-4 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">
          <p className="font-medium">Possible conflict</p>
          <ul className="mt-1 list-disc pl-5">
            {event.conflicts.map((conflict) => (
              <li key={conflict}>{conflict}</li>
            ))}
          </ul>
        </div>
      )}
      <div className="mt-6 flex justify-end gap-3">
        <Button variant="secondary" onClick={onClose}>
          Close
        </Button>
        <Link to={path} className={buttonClass()}>
          {action}
        </Link>
      </div>
    </dialog>
  )
}
