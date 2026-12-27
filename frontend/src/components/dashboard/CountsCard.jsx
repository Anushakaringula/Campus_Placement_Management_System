import TextLink from '../TextLink'

/** All other counts, one line per subject. rows: { title, items: [label, number] pairs, to, action, note }. */
export default function CountsCard({ rows }) {
  return (
    <div className="divide-y divide-slate-200 rounded-lg border border-slate-200 bg-white shadow-xs">
      {rows.map(({ title, items, to, action, note }) => (
        <section key={title} className="px-5 py-4">
          <div className="flex flex-wrap items-baseline justify-between gap-x-4">
            <h2 className="text-sm font-semibold text-slate-900">{title}</h2>
            {to && (
              <TextLink to={to} className="text-sm">
                {action}
              </TextLink>
            )}
          </div>
          <dl className="mt-2 flex flex-wrap gap-x-6 gap-y-1 text-sm">
            {items.map(([label, value]) => (
              <div key={label} className="flex items-baseline gap-1.5">
                <dt className="text-slate-600">{label}</dt>
                <dd className="font-semibold text-slate-900 tabular-nums">{value}</dd>
              </div>
            ))}
          </dl>
          {note && <p className="mt-2 text-xs text-slate-500">{note}</p>}
        </section>
      ))}
    </div>
  )
}
