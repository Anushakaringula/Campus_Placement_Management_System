/** items: [label, number] pairs shown side by side. */
export default function StatList({ items }) {
  return (
    <dl className="flex flex-wrap gap-x-10 gap-y-4">
      {items.map(([label, value]) => (
        <div key={label} className="flex flex-col-reverse">
          <dt className="text-sm text-slate-600">{label}</dt>
          <dd className="text-2xl font-semibold text-slate-900 tabular-nums">{value}</dd>
        </div>
      ))}
    </dl>
  )
}
