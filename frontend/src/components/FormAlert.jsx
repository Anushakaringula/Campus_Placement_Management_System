import { useEffect, useRef } from 'react'
import { CircleAlert } from 'lucide-react'

export default function FormAlert({ message }) {
  const ref = useRef(null)

  // On long forms the submit button can be far below this alert.
  useEffect(() => {
    if (message) ref.current.scrollIntoView({ block: 'nearest' })
  }, [message])

  if (!message) return null
  return (
    <div
      ref={ref}
      role="alert"
      className="flex scroll-mt-20 gap-2 rounded-md border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-800"
    >
      <CircleAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <p>{message}</p>
    </div>
  )
}
