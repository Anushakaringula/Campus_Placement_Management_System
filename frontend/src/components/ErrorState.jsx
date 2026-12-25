import { CircleAlert } from 'lucide-react'
import Button from './Button'

export default function ErrorState({ message, onRetry }) {
  return (
    <div role="alert" className="rounded-lg border border-slate-200 bg-white px-6 py-10 text-center">
      <CircleAlert className="mx-auto size-6 text-red-600" aria-hidden="true" />
      <p className="mt-3 text-sm text-slate-700">{message}</p>
      {onRetry && (
        <Button variant="secondary" onClick={onRetry} className="mt-4">
          Try again
        </Button>
      )}
    </div>
  )
}
