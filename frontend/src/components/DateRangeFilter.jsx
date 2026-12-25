/** value: { from, to } as YYYY-MM-DD, or empty strings for no limit. */
export default function DateRangeFilter({ value, onChange }) {
  return (
    <div className="flex flex-wrap items-center gap-3 text-sm text-slate-700">
      {[
        ['from', 'From'],
        ['to', 'To'],
      ].map(([key, label]) => (
        <label key={key} className="flex items-center gap-2">
          {label}
          <input
            type="date"
            aria-label={`${label} date`}
            value={value[key]}
            onChange={(event) => onChange({ ...value, [key]: event.target.value })}
            className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:outline-2 focus:outline-offset-0 focus:outline-navy-600"
          />
        </label>
      ))}
    </div>
  )
}
