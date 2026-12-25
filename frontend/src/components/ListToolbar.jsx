import { Search } from 'lucide-react'

/** Search box, optional filters (children) and a result count above a list. */
export default function ListToolbar({ label, placeholder, query, onQueryChange, shown, total, children }) {
  return (
    <div className="flex flex-wrap items-center gap-3 border-b border-slate-200 p-4">
      <div className="relative w-full sm:w-80">
        <Search
          className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-slate-400"
          aria-hidden="true"
        />
        <input
          type="search"
          value={query}
          onChange={(event) => onQueryChange(event.target.value)}
          aria-label={label}
          placeholder={placeholder}
          className="w-full rounded-md border border-slate-300 py-2 pr-3 pl-9 text-sm placeholder:text-slate-500 focus:outline-2 focus:outline-offset-0 focus:outline-navy-600"
        />
      </div>
      {children}
      <p role="status" className="ml-auto text-sm text-slate-500 tabular-nums">
        {shown} of {total} shown
      </p>
    </div>
  )
}
