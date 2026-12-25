/** items: [label, value] pairs. Empty values are shown as "Not provided". */
export default function DetailList({ items, stacked = false }) {
  return (
    <dl className={`grid gap-x-8 gap-y-5 ${stacked ? '' : 'sm:grid-cols-2'}`}>
      {items.map(([label, value]) => (
        <div key={label} className="min-w-0">
          <dt className="text-xs font-medium text-slate-500">{label}</dt>
          <dd className="mt-1 text-sm break-words text-slate-900">
            {value || <span className="text-slate-500">Not provided</span>}
          </dd>
        </div>
      ))}
    </dl>
  )
}
