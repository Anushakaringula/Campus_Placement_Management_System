export default function EmptyState({ icon: Icon, title, description, action }) {
  return (
    <div className="px-4 py-8 text-center">
      <Icon className="mx-auto size-6 text-slate-400" aria-hidden="true" />
      <p className="mt-3 text-sm font-medium text-slate-900">{title}</p>
      {description && <p className="mx-auto mt-1 max-w-md text-sm text-slate-500">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}
