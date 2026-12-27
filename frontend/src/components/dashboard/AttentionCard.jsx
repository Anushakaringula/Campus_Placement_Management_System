import { ArrowRight, CircleCheck } from 'lucide-react'
import { Link } from 'react-router'
import Card from '../Card'

/** items: { text, to, action }, or false for something that does not apply now. What can wait is not listed here. */
export default function AttentionCard({ items }) {
  const open = items.filter(Boolean)

  return (
    <Card title="Needs your attention">
      {open.length > 0 ? (
        <ul className="-my-3 divide-y divide-slate-100">
          {open.map(({ text, to, action }) => (
            <li key={action} className="flex flex-wrap items-center justify-between gap-x-6 gap-y-1 py-3 text-sm">
              <span className="min-w-0 break-words text-slate-800">{text}</span>
              <Link to={to} className="inline-flex items-center gap-1.5 font-medium text-navy-700 hover:underline">
                {action}
                <ArrowRight className="size-4" aria-hidden="true" />
              </Link>
            </li>
          ))}
        </ul>
      ) : (
        <p className="flex items-center gap-2 text-sm text-slate-600">
          <CircleCheck className="size-4 text-emerald-800" aria-hidden="true" />
          Nothing is waiting for you right now.
        </p>
      )}
    </Card>
  )
}
