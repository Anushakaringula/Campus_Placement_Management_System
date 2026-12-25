import { CalendarDays, List } from 'lucide-react'

const VIEWS = [
  ['calendar', 'Calendar', CalendarDays],
  ['list', 'List', List],
]

/** Switches between the calendar and the list of the same slots. */
export default function ViewToggle({ value, onChange }) {
  return (
    <div role="group" aria-label="View" className="flex rounded-md border border-slate-300 bg-white p-0.5">
      {VIEWS.map(([key, label, Icon]) => (
        <button
          key={key}
          type="button"
          aria-pressed={value === key}
          onClick={() => onChange(key)}
          className={`flex items-center gap-1.5 rounded px-3 py-1.5 text-sm font-medium ${
            value === key ? 'bg-navy-800 text-white' : 'text-slate-600 hover:text-slate-900'
          }`}
        >
          <Icon className="size-4" aria-hidden="true" />
          {label}
        </button>
      ))}
    </div>
  )
}
