import { useState } from 'react'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useSearchParams } from 'react-router'
import { getAllCompanies } from '../api/companies'
import AsyncContent from '../components/AsyncContent'
import Button from '../components/Button'
import PageHeader from '../components/PageHeader'
import SelectFilter from '../components/SelectFilter'
import Agenda from '../components/calendar/Agenda'
import CalendarGrid from '../components/calendar/CalendarGrid'
import EventDialog from '../components/calendar/EventDialog'
import UpcomingEvents from '../components/calendar/UpcomingEvents'
import { useAuth } from '../hooks/useAuth'
import { useCalendar } from '../hooks/useCalendar'
import { useFetch } from '../hooks/useFetch'
import { EVENT_TYPES, eventTypesFor, isCancelled } from '../utils/calendar'
import { addDays, addMonths, isDay, monthName, todayInIndia, weekOf, weeksOf } from '../utils/dates'
import { formatDate } from '../utils/format'

const VIEWS = [
  ['month', 'Month'],
  ['week', 'Week'],
  ['agenda', 'Agenda'],
]

const DESCRIPTIONS = {
  STUDENT: 'Your deadlines, drives, rounds and interviews. All times are Indian time.',
  COMPANY: 'Your drives, rounds, interviews and deadlines, and the slots you can request. All times are Indian time.',
  TPO: 'Slots, requests, drives, rounds, interviews and deadlines. All times are Indian time.',
}

/** A phone has no room for seven columns. */
const defaultView = () => (window.matchMedia('(max-width: 640px)').matches ? 'agenda' : 'month')

const noCompanies = async () => []

/** For every role. The backend decides what each one sees. View, day and filters are in the address. */
export default function CalendarPage() {
  const { role } = useAuth()
  const [params, setParams] = useSearchParams()
  const [opened, setOpened] = useState(null)
  const companies = useFetch(role === 'TPO' ? getAllCompanies : noCompanies)

  const today = todayInIndia()
  const view = VIEWS.some(([key]) => key === params.get('view')) ? params.get('view') : defaultView()
  const day = isDay(params.get('day')) ? params.get('day') : today
  const month = day.slice(0, 7)
  const companyId = params.get('companyId') ?? ''
  const showCancelled = params.get('cancelled') === '1'
  const types = eventTypesFor(role)
  const hidden = (params.get('hide') ?? '').split(',').filter((type) => types.includes(type))

  const update = (changes) =>
    setParams(Object.fromEntries(Object.entries({ ...Object.fromEntries(params), ...changes }).filter(([, value]) => value)), {
      replace: true,
    })

  const weeks = view === 'week' ? [weekOf(day)] : weeksOf(month)
  // The agenda lists the days of the month only.
  const days = view === 'agenda' ? weeks.flat().filter((one) => one.startsWith(month)) : weeks.flat()
  const from = days[0]
  const to = days.at(-1)
  const request = useCalendar(role, from, to, companyId)

  const move = (steps) => update({ day: view === 'week' ? addDays(day, 7 * steps) : `${addMonths(month, steps)}-01` })
  const heading = view === 'week' ? `${formatDate(from)} to ${formatDate(to)}` : monthName(month)
  const unit = view === 'week' ? 'week' : 'month'

  const toggle = (type) =>
    update({ hide: (hidden.includes(type) ? hidden.filter((one) => one !== type) : [...hidden, type]).join(',') })

  return (
    <>
      <PageHeader title="Calendar" description={DESCRIPTIONS[role]} />
      <div className="grid items-start gap-5 2xl:grid-cols-[1fr_18rem]">
        <div className="min-w-0 rounded-lg border border-slate-200 bg-white shadow-xs">
          <div className="flex flex-wrap items-center gap-3 border-b border-slate-200 p-4">
            <h2 aria-live="polite" className="mr-auto text-sm font-semibold text-slate-900">
              {heading}
            </h2>
            {role === 'TPO' && (
              <SelectFilter
                label="Filter by company"
                allLabel="All companies"
                options={(companies.data ?? []).map(({ id, companyName }) => [String(id), companyName])}
                value={companyId}
                onChange={(value) => update({ companyId: value })}
              />
            )}
            <div role="group" aria-label="View" className="flex rounded-md border border-slate-300 bg-white p-0.5">
              {VIEWS.map(([key, label]) => (
                <button
                  key={key}
                  type="button"
                  aria-pressed={view === key}
                  onClick={() => update({ view: key })}
                  className={`rounded px-3 py-1.5 text-sm font-medium ${
                    view === key ? 'bg-navy-800 text-white' : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
            <div className="flex gap-2">
              <Button variant="secondary" onClick={() => update({ day: '' })}>
                Today
              </Button>
              <Button variant="secondary" aria-label={`Previous ${unit}`} onClick={() => move(-1)}>
                <ChevronLeft className="size-4" aria-hidden="true" />
              </Button>
              <Button variant="secondary" aria-label={`Next ${unit}`} onClick={() => move(1)}>
                <ChevronRight className="size-4" aria-hidden="true" />
              </Button>
            </div>
          </div>
          <fieldset className="flex flex-wrap gap-x-5 gap-y-2 border-b border-slate-200 px-4 py-3 text-sm text-slate-700">
            <legend className="sr-only">Show</legend>
            {types.map((type) => (
              <label key={type} className="flex items-center gap-2">
                <input type="checkbox" checked={!hidden.includes(type)} onChange={() => toggle(type)} className="accent-navy-800" />
                <span className="size-2.5 rounded-full" style={{ backgroundColor: EVENT_TYPES[type].color }} aria-hidden="true" />
                {EVENT_TYPES[type].label}
              </label>
            ))}
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={showCancelled}
                onChange={() => update({ cancelled: showCancelled ? '' : '1' })}
                className="accent-navy-800"
              />
              Cancelled entries
            </label>
          </fieldset>
          <div className="p-4">
            <AsyncContent request={request} label="Loading calendar">
              {(events) => {
                const shown = events.filter((e) => !hidden.includes(e.type) && (showCancelled || !isCancelled(e)))
                const eventsOn = (one) => shown.filter((e) => e.startAt.startsWith(one))
                return view === 'agenda' ? (
                  <Agenda days={days} eventsOn={eventsOn} onOpen={setOpened} />
                ) : (
                  <CalendarGrid
                    label={`Entries, ${heading}`}
                    weeks={weeks}
                    month={view === 'month' ? month : undefined}
                    eventsOn={eventsOn}
                    onOpen={setOpened}
                    onDay={(one) => update({ view: 'week', day: one })}
                  />
                )
              }}
            </AsyncContent>
            {types.includes('SLOT') && (
              <p className="mt-4 text-xs text-slate-500">
                A reserved slot appears as its booking request, and a booked slot as its placement drive.
              </p>
            )}
          </div>
        </div>
        <UpcomingEvents companyId={companyId} />
      </div>
      {opened && <EventDialog role={role} event={opened} onClose={() => setOpened(null)} />}
    </>
  )
}
