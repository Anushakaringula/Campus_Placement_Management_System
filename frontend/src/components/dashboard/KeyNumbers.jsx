/** The few numbers that matter most. items: [label, value, explanation]. */
export default function KeyNumbers({ items }) {
  return (
    <dl className="grid grid-cols-2 gap-4 lg:grid-cols-4">
      {items.map(([label, value, note]) => (
        <div key={label} className="min-w-0 rounded-lg border border-slate-200 bg-white p-4 shadow-xs sm:p-5">
          <dt className="text-sm text-slate-600">{label}</dt>
          <dd className="mt-1 text-2xl font-semibold break-words text-slate-900 tabular-nums sm:text-3xl">{value}</dd>
          {note && <dd className="mt-1 text-xs text-slate-500">{note}</dd>}
        </div>
      ))}
    </dl>
  )
}
