import { useTitle } from '../hooks/useTitle'

/** `tab` names the browser tab if it should differ from the heading. */
export default function PageHeader({ title, tab = title, description, action }) {
  useTitle(tab)

  return (
    <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
      <div className="min-w-0">
        <h1 className="text-xl font-semibold break-words text-slate-900">{title}</h1>
        {description && <div className="mt-1 text-sm text-slate-600">{description}</div>}
      </div>
      {action}
    </div>
  )
}
