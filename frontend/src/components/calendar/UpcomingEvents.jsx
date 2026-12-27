import { useState } from 'react'
import { useAuth } from '../../hooks/useAuth'
import { useCalendar } from '../../hooks/useCalendar'
import { eventKey, isCancelled } from '../../utils/calendar'
import { addDays, todayInIndia } from '../../utils/dates'
import { formatDate, formatTime } from '../../utils/format'
import AsyncContent from '../AsyncContent'
import Card from '../Card'
import TextLink from '../TextLink'
import EventButton from './EventButton'
import EventDialog from './EventDialog'

const DAYS = 30
const SHOWN = 5

/** Now in India, in the form of the timestamps we receive, so the two can be compared as text. */
const nowInIndia = () => new Date().toLocaleString('sv-SE', { timeZone: 'Asia/Kolkata' }).replace(' ', 'T')

/** What comes next, for the calendar and the dashboards. `linkToCalendar` is for pages other than the calendar. */
export default function UpcomingEvents({ companyId, linkToCalendar = false }) {
  const { role } = useAuth()
  const [opened, setOpened] = useState(null)
  const today = todayInIndia()
  const request = useCalendar(role, today, addDays(today, DAYS), companyId)

  return (
    <Card
      title="Coming up"
      description={`The next ${SHOWN} entries within ${DAYS} days.`}
      action={
        linkToCalendar && (
          <TextLink to={`/${role.toLowerCase()}/calendar`} className="shrink-0 text-sm">
            Open calendar
          </TextLink>
        )
      }
    >
      <AsyncContent request={request} label="Loading what comes next">
        {(events) => {
          const now = nowInIndia()
          const next = events
            // Free or blocked slots are not appointments. An all-day entry counts until its day is over.
            .filter((e) => !isCancelled(e) && e.type !== 'SLOT' && (e.allDay || (e.endAt ?? e.startAt) >= now))
            .slice(0, SHOWN)
          if (next.length === 0) return <p className="text-sm text-slate-500">Nothing is planned.</p>
          return (
            <ul className="space-y-3">
              {next.map((event) => (
                <li key={eventKey(event)}>
                  <p aria-hidden="true" className="mb-1 text-xs font-medium text-slate-600">
                    {formatDate(event.startAt.slice(0, 10))}
                    {!event.allDay && `, ${formatTime(event.startAt)}`}
                  </p>
                  <EventButton event={event} compact withTime={false} onOpen={setOpened} />
                </li>
              ))}
            </ul>
          )
        }}
      </AsyncContent>
      {opened && <EventDialog role={role} event={opened} onClose={() => setOpened(null)} />}
    </Card>
  )
}
