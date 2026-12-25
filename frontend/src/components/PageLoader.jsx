import { LoaderCircle } from 'lucide-react'

export default function PageLoader({ fullScreen = false, label = 'Loading' }) {
  return (
    <div
      role="status"
      className={`flex items-center justify-center gap-2 text-sm text-slate-500 ${fullScreen ? 'min-h-dvh' : 'py-16'}`}
    >
      <LoaderCircle className="size-5 animate-spin text-navy-700" aria-hidden="true" />
      {label}
    </div>
  )
}
