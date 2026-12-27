/** columns: [{ heading, render(row), align?, key? }]. `key` is needed if the heading is not text. Rows need an `id`. */
export default function DataTable({ label, columns, rows }) {
  const cellClass = (align) => `px-4 py-3 ${align === 'right' ? 'text-right tabular-nums' : ''}`

  return (
    // Focusable so keyboard users can scroll the table sideways on small screens.
    <div className="overflow-x-auto" tabIndex={0} role="region" aria-label={label}>
      <table className="w-full text-left text-sm whitespace-nowrap">
        <thead className="border-b border-slate-200 bg-slate-50 text-xs text-slate-600">
          <tr>
            {columns.map(({ heading, align, key = heading }) => (
              <th key={key} scope="col" className={`${cellClass(align)} font-medium`}>
                {heading}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100 text-slate-700">
          {rows.map((row) => (
            <tr key={row.id} className="hover:bg-slate-50">
              {columns.map(({ heading, align, render, key = heading }) => (
                <td key={key} className={cellClass(align)}>
                  {render(row) || <span className="text-slate-500">Not provided</span>}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
