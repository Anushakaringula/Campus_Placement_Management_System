import DataTable from './DataTable'

/** A titled box whose table reaches to the edges. `empty` is shown if there are no rows. */
export default function TableCard({ title, description, empty, columns, rows, children }) {
  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <div className="border-b border-slate-200 px-5 py-4">
        <h2 className="text-sm font-semibold text-slate-900">{title}</h2>
        {description && <p className="mt-0.5 text-sm text-slate-500">{description}</p>}
      </div>
      {rows.length > 0 ? (
        <>
          {children && <div className="border-b border-slate-200 p-5">{children}</div>}
          <DataTable label={`${title} table`} columns={columns} rows={rows} />
        </>
      ) : (
        <p className="px-5 py-8 text-center text-sm text-slate-500">{empty}</p>
      )}
    </section>
  )
}
