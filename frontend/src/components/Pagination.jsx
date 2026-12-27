import Button from './Button'

/** For lists that the server splits into pages. `page` starts at 0. Hidden when there is only one page. */
export default function Pagination({ page, totalPages, onChange }) {
  if (totalPages <= 1) return null

  return (
    <nav aria-label="Pages" className="flex items-center justify-between gap-4 border-t border-slate-200 px-4 py-3">
      <Button variant="secondary" disabled={page === 0} onClick={() => onChange(Math.min(page, totalPages) - 1)}>
        Previous
      </Button>
      <p className="text-sm text-slate-600 tabular-nums">
        Page {page + 1} of {totalPages}
      </p>
      <Button variant="secondary" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
        Next
      </Button>
    </nav>
  )
}
